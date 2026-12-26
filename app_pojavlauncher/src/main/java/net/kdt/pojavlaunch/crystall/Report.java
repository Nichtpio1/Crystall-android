package net.kdt.pojavlaunch.crystall;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.RequiresApi;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/**
 * Reports about how a version runs (assets/crystall/report.js, shared with Crystall for iPhone and iPad): from Home, from the
 * messages after a crash, and offered when Android says that the game or Crystall ended although nobody wanted it.
 */
public final class Report {
    /** What a report is about: the game, or Crystall itself. */
    public static final String GAME = "game", APP = "app";
    private static final String EXTRA = "crystall_report", SEEN = "crystall_exits_seen", SENT = "crystall_reports_sent";
    private static String sAsked;
    /** Kept until the player answered: Android may build the screen, and with it the page that asks, a second time. */
    private static JSONObject sTold;

    private Report() {}

    /** Shows the report in Crystall; from any process. */
    public static void open(Context context, String kind) {
        context.startActivity(new Intent(context, LauncherActivity.class).putExtra(EXTRA, kind)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    /** Crystall comes to the front. */
    public static void front(Activity activity) {
        Intent intent = activity.getIntent();
        String asked = intent == null ? null : intent.getStringExtra(EXTRA);
        if (asked != null) {
            intent.removeExtra(EXTRA);
            sAsked = asked;
        }
        // Android writes down how the game ended a moment after it is gone. A page that still loads asks by itself
        new Handler(Looper.getMainLooper()).postDelayed(() -> CrystallFragment.call("CrystallHost.crashed()"), 1200);
    }

    /** {kind, ask}: what the page should show now, or null. The same again until answered() was called. */
    static synchronized Object crashed(Context context) throws JSONException {
        if (sAsked != null) {
            sTold = new JSONObject().put("kind", sAsked).put("ask", false);
            sAsked = null;
        }
        if (sTold == null && Build.VERSION.SDK_INT >= 30) {
            String kind = lastExit(context);
            if (kind != null) sTold = new JSONObject().put("kind", kind).put("ask", true);
        }
        return sTold == null ? JSONObject.NULL : sTold;
    }

    /** The player said yes or no, or the report is open. */
    static synchronized void answered() {
        sTold = null;
        LauncherPreferences.DEFAULT_PREF.edit().putLong(SEEN, System.currentTimeMillis()).apply();
    }

    @RequiresApi(30)
    private static String lastExit(Context context) {
        try {
            SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
            // Nothing from before an update: the update itself closes Crystall, too
            long since = Math.max(prefs.getLong(SEEN, 0), context.getPackageManager().getPackageInfo(context.getPackageName(), 0).lastUpdateTime);
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(context.getPackageName(), 0, 8)) {
                if (exit.getTimestamp() <= since) break;
                String process = exit.getProcessName();
                boolean game = process.endsWith(":game");
                if (!game && !process.endsWith(":launcher") || !isCrash(exit)) continue;
                Log.i("Crystall", "It ended by itself: " + process + ", reason " + exit.getReason() + ", " + exit.getDescription());
                return game ? GAME : APP;
            }
        } catch (Exception e) {
            Log.w("Crystall", "Could not see how it ended", e);
        }
        return null;
    }

    @RequiresApi(30)
    private static boolean isCrash(ApplicationExitInfo exit) {
        // In the background Android may end every app whenever it likes
        boolean front = exit.getImportance() <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE;
        switch (exit.getReason()) {
            case ApplicationExitInfo.REASON_CRASH:
            case ApplicationExitInfo.REASON_CRASH_NATIVE:
            case ApplicationExitInfo.REASON_ANR: return true;
            case ApplicationExitInfo.REASON_LOW_MEMORY:
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return front;
            // 9: ended from outside, on many phones for its memory; 15 is Crystall closing the game
            case ApplicationExitInfo.REASON_SIGNALED: return front && exit.getStatus() == 9;
            default: return false;
        }
    }

    /** The reports this device sent, [[id, ticket], ...]: Home asks what became of them. Only this device knows the tickets. */
    static synchronized JSONArray sent() {
        try {
            return new JSONArray(LauncherPreferences.DEFAULT_PREF.getString(SENT, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    static synchronized void keep(int id, String ticket) {
        JSONArray all = sent().put(new JSONArray().put(id).put(ticket));
        while (all.length() > 20) all.remove(0);
        LauncherPreferences.DEFAULT_PREF.edit().putString(SENT, all.toString()).apply();
    }

    static synchronized void drop(int id) throws JSONException {
        JSONArray all = sent(), left = new JSONArray();
        for (int i = 0; i < all.length(); i++) if (all.getJSONArray(i).getInt(0) != id) left.put(all.getJSONArray(i));
        LauncherPreferences.DEFAULT_PREF.edit().putString(SENT, left.toString()).apply();
    }

    /** What the page puts into the form; it takes private things out of the log and shows it before anything is sent. */
    static JSONObject info(Context context, String kind) throws JSONException {
        JSONArray names = new JSONArray(), accounts = Home.accounts(context);
        for (int i = 0; i < accounts.length(); i++) names.put(accounts.getJSONObject(i).getString("id"));
        StringBuilder log = new StringBuilder();
        if (APP.equals(kind)) {
            File crash = crashFile();
            if (System.currentTimeMillis() - crash.lastModified() < 86400000L) log.append(read(crash)).append("\n\n");
        }
        if (Build.VERSION.SDK_INT >= 30 && !kind.isEmpty()) log.append(exits(context));
        log.append(read(new File(Tools.DIR_GAME_HOME, "latestlog.txt")));
        JSONObject info = new JSONObject().put("platform", "android").put("device", Build.MANUFACTURER + " " + Build.MODEL)
                .put("os", "Android " + Build.VERSION.RELEASE + ", " + Build.SUPPORTED_ABIS[0]).put("app", BuildConfig.VERSION_NAME)
                .put("log", log.toString().trim()).put("names", names);
        if (!kind.isEmpty()) info.put("crashed", true);
        if (APP.equals(kind)) info.put("game", "Crystall");
        return info;
    }

    /** Written by PojavApplication, in one of two places. */
    private static File crashFile() {
        File a = new File(Tools.DIR_GAME_HOME, "latestcrash.txt"), b = new File(Tools.DIR_DATA, "latestcrash.txt");
        return a.lastModified() >= b.lastModified() ? a : b;
    }

    /** How the last processes ended, in Android's own words. */
    @RequiresApi(30)
    private static String exits(Context context) {
        StringBuilder text = new StringBuilder();
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(context.getPackageName(), 0, 3)) {
                text.append("[Android] ").append(exit.getProcessName()).append(" ended: reason ").append(exit.getReason()).append(", status ").append(exit.getStatus())
                        .append(", memory ").append(exit.getRss() / 1024).append(" MB, ").append(exit.getDescription()).append('\n');
                // Where it hung. What a native crash looks like is not text
                if (exit.getReason() != ApplicationExitInfo.REASON_ANR || text.length() > 1000) continue;
                try (InputStream in = exit.getTraceInputStream()) {
                    if (in == null) continue;
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] part = new byte[8192];
                    for (int n; out.size() < 200000 && (n = in.read(part)) > 0; ) out.write(part, 0, n);
                    text.append(out.toString("UTF-8")).append('\n');
                }
            }
        } catch (Exception e) {
            Log.w("Crystall", "Could not read how it ended", e);
        }
        return text.append('\n').toString();
    }

    /** The beginning says which mods there are, the end what went wrong. */
    private static String read(File file) {
        final int head = 256 << 10, tail = 1536 << 10;
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            long size = in.length();
            if (size <= head + tail) return part(in, 0, (int) size);
            return part(in, 0, head) + "\n\n(...)\n\n" + part(in, size - tail, tail);
        } catch (IOException e) {
            return "";
        }
    }

    private static String part(RandomAccessFile in, long at, int length) throws IOException {
        byte[] data = new byte[length];
        in.seek(at);
        in.readFully(data);
        return new String(data, StandardCharsets.UTF_8);
    }
}
