package net.kdt.pojavlaunch.crystall;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;

import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.CustomControlsActivity;
import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.fragments.GamepadMapperFragment;
import net.kdt.pojavlaunch.fragments.ProfileTypeSelectFragment;
import net.kdt.pojavlaunch.multirt.MultiRTUtils;
import net.kdt.pojavlaunch.multirt.Runtime;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceJavaFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceRendererSettingsFragment;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** What the pages can ask the app for. Every question is answered once; long work runs next to each other. */
final class Bridge {
    private static final ExecutorService POOL = Executors.newCachedThreadPool();
    private static final String RELEASES = "https://api.github.com/repos/Nichtpio1/Crystall-android/releases?per_page=5";

    private final CrystallFragment mFragment;

    Bridge(CrystallFragment fragment) {
        mFragment = fragment;
    }

    void handle(String text, CrystallFragment.Answer answer) {
        POOL.execute(() -> {
            try {
                JSONObject m = new JSONObject(text);
                if (m.optString("action").equals("pickIcon")) mFragment.pickIcon(m.getString("key"), answer);
                else answer.with(act(m.optString("action"), m), null);
            } catch (Crystall.Problem e) {
                answer.with(null, e.getMessage());
            } catch (java.net.UnknownHostException | java.net.SocketTimeoutException | java.net.ConnectException e) {
                answer.with(null, Crystall.say("No connection. Is the device online?", "Keine Verbindung. Ist das Gerät online?"));
            } catch (Exception e) {
                Log.w("Crystall", "Could not do " + text.substring(0, Math.min(120, text.length())), e);
                answer.with(null, e.getMessage() == null ? e.toString() : e.getMessage());
            }
        });
    }

    private Object act(String action, JSONObject m) throws IOException, JSONException {
        LauncherActivity activity = (LauncherActivity) mFragment.requireActivity();
        Context context = activity.getApplicationContext();
        switch (action) {
            // ---------------- start page ----------------
            case "home": {
                POOL.execute(() -> {
                    try {
                        if (QuickInstall.loadIcons()) CrystallFragment.refresh();
                    } catch (IOException | JSONException | RuntimeException ignored) { /* pictures only */ }
                });
                return Home.data(context);
            }
            case "play":
                Tools.runOnUiThread(() -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true));
                return true;
            case "selectProfile":
                Crystall.profile(m.getString("key"));
                Crystall.select(m.getString("key"));
                return true;
            case "quickInstall":
                QuickInstall.install(m.getString("key"), CrystallFragment::refresh);
                return true;
            case "runJar":
                Tools.runOnUiThread(() -> {
                    if (ProgressKeeper.hasOngoingTasks()) mFragment.run("CrystallHost.busy()");
                    else Tools.installMod(activity, false);
                });
                return true;
            case "sendLogs":
                if (!new File(Tools.DIR_GAME_HOME, "latestlog.txt").isFile())
                    throw new Crystall.Problem("There is no log yet. Start the game once.", "Es gibt noch keinen Log. Starte das Spiel einmal.");
                Tools.runOnUiThread(() -> Tools.shareLog(activity));
                return true;
            case "openURL": return openUrl(activity, m.getString("url"));
            case "checkUpdate": return update();
            case "best": {
                JSONObject best = Settings.best(context, m.optBoolean("apply"));
                return best;
            }
            case "fullscreen":
                Tools.runOnUiThread(() -> mFragment.setFullscreen(m.optBoolean("on")));
                return true;

            // ---------------- screenshots ----------------
            case "screenshots": {
                JSONArray names = new JSONArray();
                for (File f : Home.screenshots(Crystall.gameDir(Crystall.selected()))) names.put(f.getName());
                return names;
            }
            case "deleteShot": return Crystall.isSafeName(m.getString("name")) && Pages.shot(m.getString("name")).delete();
            case "shareShot": {
                File shot = Crystall.isSafeName(m.getString("name")) ? Pages.shot(m.getString("name")) : null;
                if (shot == null || !shot.isFile()) return false;
                Tools.runOnUiThread(() -> Tools.openPath(activity, shot, true));
                return true;
            }
            case "photo": return savePhoto(context, Base64.decode(m.getString("data"), Base64.DEFAULT));

            // ---------------- accounts and background ----------------
            case "accounts": return Home.accounts(context);
            case "selectAccount":
                Tools.runOnUiThread(() -> { activity.selectAccount(m.optString("id")); CrystallFragment.refresh(); });
                return true;
            case "removeAccount":
                Tools.runOnUiThread(() -> { activity.removeAccount(m.optString("id")); CrystallFragment.refresh(); });
                return true;
            case "signIn":
                Tools.runOnUiThread(() -> ExtraCore.setValue(ExtraConstants.SELECT_AUTH_METHOD, true));
                return true;
            case "background": {
                boolean live = Home.WALLPAPERS.contains(m.optString("url"));
                LauncherPreferences.DEFAULT_PREF.edit().putString("crystall_background", live ? "live" : "")
                        .putString("crystall_background_name", m.optString("url")).commit();
                mFragment.backgroundChanged();
                return true;
            }
            case "pickBackground":
                Tools.runOnUiThread(mFragment::pickBackground);
                return true;

            // ---------------- the benchmark ----------------
            case "benchState": return Benchmark.state(context);
            case "benchStart":
                Benchmark.plan(context, m.optJSONArray("tests"), m.optInt("length", 1));
                Tools.runOnUiThread(() -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true));
                return true;

            // ---------------- the PC ----------------
            case "pcLink": return PcLink.get(context).page();
            case "pcOn":
                PcLink.get(context).setOn(m.optBoolean("on"));
                return PcLink.get(context).page();
            case "pcDay":
                PcLink.get(context).setDay(m.optBoolean("on"));
                return true;
            case "pcChange":
                PcLink.get(context).change(m.getString("id"), m.optBoolean("block"));
                return true;

            // ---------------- profiles ----------------
            case "profileList": return profileList();
            case "profile": return profile(context, m.getString("key"));
            case "saveProfile": return saveProfile(m);
            case "copyProfile": return copyProfile(m.getString("key"));
            case "deleteProfile": return deleteProfile(m.getString("key"));
            case "createProfile":
                Loaders.create(activity, m);
                return true;
            case "gameVersions": return Loaders.gameVersions(m.getString("loader"));
            case "loaderVersions": return Loaders.loaderVersions(m.getString("loader"), m.getString("mc"));

            // ---------------- settings ----------------
            case "prefs": return Settings.all(context);
            case "setPref":
                Settings.set(context, m.getString("key"), m.get("value"));
                if (m.getString("key").equals("force_english")) Tools.runOnUiThread(activity::recreate);
                return true;
            case "controls":
                Tools.runOnUiThread(() -> activity.startActivity(new Intent(activity, CustomControlsActivity.class)));
                return true;
            case "moreProfiles": return open(activity, ProfileTypeSelectFragment.class);
            case "padButtons": return open(activity, GamepadMapperFragment.class);
            case "runtimes": return open(activity, LauncherPreferenceJavaFragment.class);
            case "nativeSettings": return open(activity, m.optString("page").equals("renderer") ? LauncherPreferenceRendererSettingsFragment.class : LauncherPreferenceFragment.class);
            case "permissions":
                Tools.runOnUiThread(() -> {
                    if (!activity.checkForNotificationPermission()) activity.askForNotificationPermission(null);
                    else if (!activity.checkForMicrophonePermission()) activity.askForMicrophonePermission(null);
                    else mFragment.run("CrystallHost.toast(" + CrystallFragment.literal(Crystall.say("Crystall may do both already.", "Beides ist schon erlaubt.")) + ")");
                });
                return true;

            // ---------------- mods, packs, shaders, worlds ----------------
            case "init": return Content.init();
            case "request": return Content.request(m);
            case "setKey":
                Content.setKey(m.optString("key"));
                return true;
            case "installed": return Content.installed(m.getString("profile"));
            case "worlds": return Content.worlds(m.getString("profile"));
            case "install": {
                String job = m.optString("job");
                long size = m.getJSONObject("file").optLong("size");
                Object done = Content.install(context, m, (received, expected) ->
                        mFragment.run("CrystallHost.progress(" + CrystallFragment.literal(job) + "," + received + "," + (expected > 0 ? expected : size) + ")"));
                return done;
            }
            case "remove":
                Content.remove(m.getString("profile"), m.getString("key"));
                return true;
            case "installModpack":
                // It shows its own progress; the page only wants to know that it began
                POOL.execute(() -> {
                    try {
                        Content.installModpack(activity, m);
                    } catch (Exception e) {
                        net.kdt.pojavlaunch.progresskeeper.ProgressKeeper.submitProgress(com.kdt.mcgui.ProgressLayout.INSTALL_MODPACK, -1, -1);
                        mFragment.run("CrystallHost.toast(" + CrystallFragment.literal(e.getMessage() == null ? e.toString() : e.getMessage()) + ")");
                    }
                    CrystallFragment.refresh();
                });
                return true;
            case "openFolder": {
                File game = Crystall.gameDir(m.getString("profile"));
                String type = m.optString("type");
                File folder = type.equals("mod") || type.equals("resourcepack") || type.equals("shader") || type.equals("world") ? Content.folder(game, type, null)
                        : type.equals("datapack") ? Content.folder(game, "world", null) : game;
                folder.mkdirs();
                Tools.runOnUiThread(() -> Tools.openPath(activity, folder, false));
                return true;
            }
        }
        throw new IOException("unknown action " + action);
    }

    private static boolean open(LauncherActivity activity, Class<? extends Fragment> screen) {
        Tools.runOnUiThread(() -> Tools.swapFragment(activity, screen, screen.getName(), null));
        return true;
    }

    private static boolean openUrl(Activity activity, String url) {
        if (!url.startsWith("https://")) return false;
        Tools.runOnUiThread(() -> {
            try {
                Tools.openURL(activity, url);
            } catch (android.content.ActivityNotFoundException ignored) { /* a device without a browser */ }
        });
        return true;
    }

    // ---------------- profiles ----------------

    private static JSONArray profileList() throws JSONException, IOException {
        Map<String, MinecraftProfile> all = Crystall.profiles();
        JSONArray list = new JSONArray();
        for (String key : Crystall.keysByName(all)) {
            MinecraftProfile p = all.get(key);
            list.put(Crystall.versionInfo(Crystall.version(p)).put("key", key).put("name", Crystall.name(p)).put("version", Crystall.version(p)).put("icon", Crystall.icon(p))
                    .put("mods", Home.modCount(Tools.getGameDirPath(p))));
        }
        return list;
    }

    private static JSONObject profile(Context context, String key) throws JSONException, IOException {
        MinecraftProfile p = Crystall.profile(key);
        JSONArray versions = new JSONArray().put(MinecraftProfile.LATEST_RELEASE).put(MinecraftProfile.LATEST_SNAPSHOT);
        java.util.List<String> installed = new java.util.ArrayList<>();
        for (File v : Crystall.files(new File(Tools.DIR_HOME_VERSION))) if (new File(v, v.getName() + ".json").isFile()) installed.add(v.getName());
        java.util.Collections.sort(installed);
        for (String v : installed) versions.put(v);
        JSONArray renderers = new JSONArray(), runtimes = new JSONArray(), layouts = new JSONArray();
        Tools.RenderersList list = Tools.getCompatibleRenderers(context);
        for (int i = 0; i < list.rendererIds.size(); i++) renderers.put(new JSONArray().put(list.rendererIds.get(i)).put(list.rendererDisplayNames[i]));
        for (Runtime r : MultiRTUtils.getInstalledRuntimes()) runtimes.put(new JSONArray().put(r.name).put(r.javaVersion > 0 ? "Java " + r.javaVersion + " (" + r.name + ")" : r.name));
        for (File f : Crystall.files(new File(Tools.CTRLMAP_PATH))) if (f.getName().endsWith(".json")) layouts.put(f.getName());
        String java = p.javaDir != null && p.javaDir.startsWith(Tools.LAUNCHERPROFILES_RTPREFIX) ? p.javaDir.substring(Tools.LAUNCHERPROFILES_RTPREFIX.length()) : "";
        return new JSONObject().put("name", Crystall.name(p)).put("version", Crystall.version(p)).put("icon", Crystall.icon(p)).put("versions", versions)
                .put("renderer", p.pojavRendererName == null ? "" : p.pojavRendererName).put("renderers", renderers)
                .put("java", java).put("runtimes", runtimes).put("controls", p.controlFile == null ? "" : p.controlFile).put("layouts", layouts)
                .put("args", p.javaArgs == null ? "" : p.javaArgs).put("folder", p.gameDir == null ? ".minecraft" : p.gameDir.replaceFirst("^\\./", ""));
    }

    private static String orNull(String text) {
        return text.isEmpty() ? null : text;
    }

    /** Only the parts that are named change. */
    static JSONObject saveProfile(JSONObject m) throws IOException, JSONException {
        synchronized (Crystall.class) {
            MinecraftProfile p = Crystall.profile(m.getString("key"));
            if (m.has("name")) p.name = m.getString("name");
            if (m.has("version") && !m.getString("version").isEmpty()) p.lastVersionId = m.getString("version");
            if (m.has("icon")) p.icon = orNull(m.getString("icon"));
            if (m.has("renderer")) p.pojavRendererName = orNull(m.getString("renderer"));
            if (m.has("java")) p.javaDir = m.getString("java").isEmpty() ? null : Tools.LAUNCHERPROFILES_RTPREFIX + m.getString("java");
            if (m.has("controls")) p.controlFile = orNull(m.getString("controls"));
            if (m.has("args")) p.javaArgs = orNull(m.getString("args"));
            LauncherProfiles.write();
            return new JSONObject().put("icon", Crystall.icon(p));
        }
    }

    private static boolean copyProfile(String key) throws IOException {
        synchronized (Crystall.class) {
            // Shares the game folder with the first one, as the copy is mostly for trying other settings
            MinecraftProfile copy = new MinecraftProfile(Crystall.profile(key));
            copy.name = Crystall.name(copy) + " 2";
            LauncherProfiles.insertMinecraftProfile(copy);
            LauncherProfiles.write();
        }
        return true;
    }

    private static boolean deleteProfile(String key) throws IOException {
        synchronized (Crystall.class) {
            Map<String, MinecraftProfile> all = Crystall.profiles();
            if (all.size() < 2) throw new Crystall.Problem("The last profile has to stay.", "Das letzte Profil muss bleiben.");
            all.remove(key);
            LauncherProfiles.write();
            Crystall.selected();
        }
        return true;
    }

    // ---------------- more ----------------

    /** {newer, version, notes, url} of the newest build on GitHub */
    private static JSONObject update() throws IOException, JSONException {
        JSONArray releases = (JSONArray) Net.json(RELEASES);
        JSONObject best = null;
        for (int i = 0; i < releases.length(); i++) {
            JSONObject r = releases.getJSONObject(i);
            if (r.optBoolean("draft") || !r.optString("tag_name").matches("v\\d.*")) continue;
            if (best == null || Loaders.compare(r.getString("tag_name"), best.getString("tag_name")) > 0) best = r;
        }
        if (best == null) return new JSONObject().put("newer", false);
        String version = best.getString("tag_name").substring(1);
        return new JSONObject().put("newer", Loaders.compare(version, BuildConfig.VERSION_NAME) > 0).put("version", version)
                .put("notes", best.optString("body").replaceAll("[*#`]", "").trim()).put("url", best.getString("html_url"));
    }

    /** A picture from the World Viewer goes to the photos. */
    private static boolean savePhoto(Context context, byte[] png) throws IOException {
        String name = "Crystall-" + System.currentTimeMillis() + ".png";
        if (Build.VERSION.SDK_INT < 29) {
            if (context.checkCallingOrSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) return false;
            File folder = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Crystall"), file = new File(folder, name);
            folder.mkdirs();
            try (OutputStream out = new FileOutputStream(file)) { out.write(png); }
            MediaScannerConnection.scanFile(context, new String[]{file.getPath()}, null, null);
            return true;
        }
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Crystall");
        Uri uri = context.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        if (uri == null) return false;
        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            if (out == null) return false;
            out.write(png);
        }
        return true;
    }
}
