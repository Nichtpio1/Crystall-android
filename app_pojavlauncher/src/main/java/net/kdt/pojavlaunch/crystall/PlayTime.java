package net.kdt.pojavlaunch.crystall;

import android.os.Handler;
import android.os.Looper;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;

/**
 * How long and when each profile was played. The game runs in a process of its own that may end at any moment, so it
 * writes its time down every half minute while it is on the screen.
 */
public final class PlayTime {
    private static final long STEP = 30000;
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static long since;
    private static final Runnable BEAT = new Runnable() {
        @Override public void run() {
            write();
            HANDLER.postDelayed(this, STEP);
        }
    };

    private PlayTime() {}

    /** The game came to the front. */
    public static void start() {
        HANDLER.removeCallbacks(BEAT);
        since = System.currentTimeMillis();
        HANDLER.post(BEAT);
    }

    /** The game went away. */
    public static void stop() {
        HANDLER.removeCallbacks(BEAT);
        if (since != 0) write();
        since = 0;
    }

    private static void write() {
        String key = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
        if (!Crystall.isSafeName(key)) return;
        long now = System.currentTimeMillis(), more = Math.max(0, now - since);
        since = now;
        try {
            JSONObject saved = of(key);
            File file = file(key);
            file.getParentFile().mkdirs();
            Tools.write(file.getAbsolutePath(), new JSONObject().put("last", now).put("time", saved.optLong("time") + more).toString());
        } catch (IOException | JSONException ignored) { /* only a number on the start page */ }
    }

    private static File file(String key) {
        return new File(Tools.DIR_DATA, "crystall/played/" + key + ".json");
    }

    /** {last, time}, both in milliseconds */
    static JSONObject of(String key) {
        try {
            return new JSONObject(Tools.read(file(key)));
        } catch (IOException | JSONException e) {
            return new JSONObject();
        }
    }
}
