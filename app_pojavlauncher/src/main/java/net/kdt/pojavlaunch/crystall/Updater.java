package net.kdt.pojavlaunch.crystall;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import net.kdt.pojavlaunch.Architecture;
import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.util.List;

/**
 * Keeps Crystall new: looks at the releases on GitHub, loads the file for this device, compares it with the checksum GitHub
 * gives for it and hands it to Android, which only takes it when the same key signed it. From Android 12 on that needs no
 * tap, so it can also happen at night while nobody uses the device.
 */
public final class Updater {
    /** The same list as a plain file: GitHub answers only 60 questions an hour for one address, and a mobile network shares one between many phones */
    private static final String LIST = "https://raw.githubusercontent.com/Nichtpio1/Crystall-android/updates/releases.json";
    private static final String RELEASES = "https://api.github.com/repos/Nichtpio1/Crystall-android/releases?per_page=5";
    private static final String PREF = "crystall_update", LOOKED = "crystall_update_looked", TOLD = "crystall_update_told", ASKED = "crystall_update_asked";
    private static final int JOB = 5201;
    private static final long HOUR = 3600000L;

    private static WeakReference<Activity> sFront = new WeakReference<>(null);

    private Updater() {}

    private static boolean isOn() { return LauncherPreferences.DEFAULT_PREF.getBoolean(PREF, true); }

    // ---------------- looking and loading ----------------

    /** {newer, version, notes, url, file, sha256, size} of the newest build on GitHub */
    static JSONObject check() throws IOException, JSONException {
        JSONArray releases;
        try {
            releases = (JSONArray) Net.json(LIST);
        } catch (IOException e) {
            releases = (JSONArray) Net.json(RELEASES);
        }
        JSONObject best = null;
        for (int i = 0; i < releases.length(); i++) {
            JSONObject r = releases.getJSONObject(i);
            if (r.optBoolean("draft") || !r.optString("tag_name").matches("v\\d.*")) continue;
            if (best == null || Loaders.compare(r.getString("tag_name"), best.getString("tag_name")) > 0) best = r;
        }
        if (best == null) return new JSONObject().put("newer", false);
        String version = best.getString("tag_name").substring(1);
        JSONObject found = new JSONObject().put("newer", Loaders.compare(version, BuildConfig.VERSION_NAME) > 0).put("version", version)
                .put("notes", best.optString("body").replaceAll("[*#`]", "").trim()).put("url", best.getString("html_url"));
        JSONArray files = best.optJSONArray("assets");
        for (int i = 0; files != null && i < files.length(); i++) {
            JSONObject file = files.getJSONObject(i);
            String digest = file.optString("digest");
            if (file.optString("name").endsWith("-" + abi() + ".apk") && digest.matches("sha256:[0-9a-f]{64}"))
                found.put("file", file.getString("browser_download_url")).put("sha256", digest.substring(7)).put("size", file.optLong("size"));
        }
        return found;
    }

    private static String abi() {
        switch (Architecture.getDeviceArchitecture()) {
            case Architecture.ARCH_ARM64: return "arm64-v8a";
            case Architecture.ARCH_ARM: return "armeabi-v7a";
            default: return "x86_64";
        }
    }

    private static File folder(Context context) { return new File(context.getCacheDir(), "update"); }

    /** The update that is loaded already, or null. Old ones go. */
    private static File ready(Context context) {
        File best = null;
        for (File file : Crystall.files(folder(context))) {
            String name = file.getName();
            boolean good = name.startsWith("crystall-") && name.endsWith(".apk") && Loaders.compare(version(file), BuildConfig.VERSION_NAME) > 0;
            if (!good) file.delete();
            else if (best == null || Loaders.compare(version(file), version(best)) > 0) best = file;
        }
        return best;
    }

    private static String version(File file) { return file.getName().substring(9, file.getName().length() - 4); }

    private static synchronized File load(Context context, JSONObject update, Net.Progress progress) throws IOException, JSONException {
        File file = new File(folder(context), "crystall-" + update.getString("version") + ".apk");
        if (!file.isFile()) Net.download(update.getString("file"), file, update.getString("sha256"), progress);
        PackageInfo info = context.getPackageManager().getPackageArchiveInfo(file.getPath(), 0);
        if (info == null || !info.packageName.equals(context.getPackageName())) {
            file.delete();
            throw new Crystall.Problem("This update does not fit this app.", "Dieses Update passt nicht zu dieser App.");
        }
        return file;
    }

    private static boolean isFree(Context context) {
        ConnectivityManager net = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        return net != null && !net.isActiveNetworkMetered();
    }

    // ---------------- while Crystall is open ----------------

    /** Crystall came to the front */
    public static void open(Activity activity) {
        sFront = new WeakReference<>(activity);
        Context context = activity.getApplicationContext();
        // Back from Android's page for allowing it. Kept in the settings, as Android may end the app when the switch changes
        long asked = LauncherPreferences.DEFAULT_PREF.getLong(ASKED, 0);
        if (asked != 0) {
            LauncherPreferences.DEFAULT_PREF.edit().remove(ASKED).apply();
            File file = ready(context);
            if (file != null && mayInstall(context) && Math.abs(System.currentTimeMillis() - asked) < HOUR / 4) {
                new Thread(() -> commit(context, file, false)).start();
                return;
            }
        }
        plan(context);
        if (!isOn()) return;
        new Thread(() -> {
            try {
                long now = System.currentTimeMillis();
                File file = ready(context);
                if (file == null || Math.abs(now - LauncherPreferences.DEFAULT_PREF.getLong(LOOKED, 0)) > 3 * HOUR) {
                    JSONObject update = check();
                    LauncherPreferences.DEFAULT_PREF.edit().putLong(LOOKED, now).apply();
                    if (!update.getBoolean("newer") || !update.has("file")) return;
                    if (isFree(context)) file = load(context, update, null);
                    tell(update.getString("version"), update.getString("notes"), file != null && version(file).equals(update.getString("version")), now);
                } else {
                    tell(version(file), "", true, now);
                }
            } catch (IOException | JSONException | RuntimeException e) {
                Log.i("Crystall", "No look for updates: " + e.getMessage());
            }
        }, "Crystall update").start();
    }

    /** Asks for each version once a day at most. */
    private static void tell(String version, String notes, boolean loaded, long now) throws JSONException {
        String told = version + " " + now / (24 * HOUR);
        if (told.equals(LauncherPreferences.DEFAULT_PREF.getString(TOLD, ""))) return;
        String script = "CrystallHost.updateOut(" + CrystallFragment.literal(new JSONObject().put("version", version).put("notes", notes).put("ready", loaded)) + ")";
        // The answer can be here before the page is
        for (int i = 0; i < 60 && sFront.get() != null; i++) {
            if (CrystallFragment.call(script)) {
                LauncherPreferences.DEFAULT_PREF.edit().putString(TOLD, told).apply();
                return;
            }
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    public static void close(Activity activity) {
        if (sFront.get() == activity) sFront.clear();
    }

    /** The player wants it now. Returns what the page shall do: "" nothing, else an address to open. */
    static String now(Activity activity) throws IOException, JSONException {
        Context context = activity.getApplicationContext();
        File file;
        try {
            JSONObject update = check();
            if (!update.getBoolean("newer")) return "";
            if (!update.has("file")) return update.getString("url");
            String text = Crystall.say("Loading Crystall ", "Lädt Crystall ") + update.getString("version");
            CrystallFragment.progress("update", 0, text);
            try {
                file = load(context, update, (received, expected) -> CrystallFragment.progress("update", expected > 0 ? (int) (received * 100 / expected) : 0, text));
            } finally {
                CrystallFragment.progress("update", -1, null);
            }
        } catch (Crystall.Problem e) {
            throw e;
        } catch (IOException e) {
            // Without the internet, but it was loaded before
            file = ready(context);
            if (file == null) throw e;
        }
        if (!mayInstall(context)) {
            LauncherPreferences.DEFAULT_PREF.edit().putLong(ASKED, System.currentTimeMillis()).commit();
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.getPackageName())));
            return "";
        }
        commit(context, file, false);
        return "";
    }

    private static boolean mayInstall(Context context) {
        return Build.VERSION.SDK_INT < 26 || context.getPackageManager().canRequestPackageInstalls();
    }

    // ---------------- Android's part ----------------

    private static void commit(Context context, File file, boolean night) {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        int id = -1;
        try {
            for (PackageInstaller.SessionInfo old : installer.getMySessions()) installer.abandonSession(old.getSessionId());
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(context.getPackageName());
            params.setSize(file.length());
            if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            id = installer.createSession(params);
            try (PackageInstaller.Session session = installer.openSession(id)) {
                try (InputStream in = new FileInputStream(file); OutputStream out = session.openWrite("crystall", 0, file.length())) {
                    Net.copy(in, out);
                    session.fsync(out);
                }
                Intent answer = new Intent(context, Receiver.class).putExtra("night", night);
                PendingIntent pending = PendingIntent.getBroadcast(context, id, answer, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
                session.commit(pending.getIntentSender());
            }
        } catch (IOException | RuntimeException e) {
            Log.w("Crystall", "The update could not be installed", e);
            if (id != -1) try { installer.abandonSession(id); } catch (RuntimeException ignored) { }
            if (!night) say(context, Crystall.say("The update could not be installed.", "Das Update konnte nicht installiert werden."));
        }
    }

    private static void say(Context context, String text) { Tools.runOnUiThread(() -> Toast.makeText(context, text, Toast.LENGTH_LONG).show()); }

    /** What Android says about the installation. When it worked, this app is ended and nobody hears of it. */
    public static final class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            boolean night = intent.getBooleanExtra("night", false);
            if (status == PackageInstaller.STATUS_SUCCESS || status == PackageInstaller.STATUS_FAILURE_ABORTED) return;
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent ask = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                Activity front = sFront.get();
                if (ask != null && front != null && !night) front.startActivity(ask);
                return;
            }
            Log.w("Crystall", "Update: " + status + " " + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            if (night) return;
            boolean key = status == PackageInstaller.STATUS_FAILURE_CONFLICT || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE;
            say(context, status == PackageInstaller.STATUS_FAILURE_STORAGE ? Crystall.say("There is not enough space for the update.", "Für das Update ist nicht genug Speicher frei.")
                    : key ? Crystall.say("This update was signed with another key. Install it from GitHub.", "Dieses Update hat eine andere Signatur. Installiere es von GitHub.")
                    : Crystall.say("The update could not be installed.", "Das Update konnte nicht installiert werden."));
        }
    }

    // ---------------- at night ----------------

    private static void plan(Context context) {
        JobScheduler jobs = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        // Before Android 12 every installation needs a tap
        if (jobs == null || Build.VERSION.SDK_INT < 31) return;
        if (!isOn()) {
            jobs.cancel(JOB);
            return;
        }
        if (jobs.getPendingJob(JOB) != null) return;
        jobs.schedule(new JobInfo.Builder(JOB, new ComponentName(context, Night.class)).setPeriodic(24 * HOUR)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setRequiresDeviceIdle(true).build());
    }

    /** Android calls it once a day, while nobody uses the device and it is in a Wi-Fi. */
    public static final class Night extends JobService {
        private volatile boolean mStopped;

        @Override
        public boolean onStartJob(JobParameters job) {
            Context context = getApplicationContext();
            new Thread(() -> {
                try {
                    if (LauncherPreferences.DEFAULT_PREF == null) LauncherPreferences.loadPreferences(context);
                    if (isOn() && mayInstall(context)) {
                        JSONObject update = check();
                        if (update.getBoolean("newer") && update.has("file")) {
                            File file = load(context, update, null);
                            if (!mStopped && sFront.get() == null && !isPlaying(context)) commit(context, file, true);
                        }
                    }
                } catch (IOException | JSONException | RuntimeException e) {
                    Log.i("Crystall", "No update tonight: " + e.getMessage());
                }
                jobFinished(job, false);
            }, "Crystall update").start();
            return true;
        }

        @Override
        public boolean onStopJob(JobParameters job) {
            mStopped = true;
            return false;
        }

        private static boolean isPlaying(Context context) {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.RunningAppProcessInfo> all = manager == null ? null : manager.getRunningAppProcesses();
            if (all != null) for (ActivityManager.RunningAppProcessInfo one : all) if (one.processName.endsWith(":game") || one.processName.endsWith(":gui_installer")) return true;
            return false;
        }
    }
}
