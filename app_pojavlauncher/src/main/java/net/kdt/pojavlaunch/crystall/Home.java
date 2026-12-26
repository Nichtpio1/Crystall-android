package net.kdt.pojavlaunch.crystall;

import android.content.Context;
import android.content.res.Configuration;
import android.content.SharedPreferences;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Everything the start page shows. */
final class Home {
    /** The live wallpapers a player can pick; the events bring their own. */
    static final List<String> WALLPAPERS = java.util.Arrays.asList("aurora", "nebula", "silk", "overworld", "winter");

    private Home() {}

    static JSONObject data(Context context) throws JSONException, Crystall.Problem {
        String key = Crystall.selected();
        Map<String, MinecraftProfile> all = Crystall.profiles();
        MinecraftProfile now = all.get(key);
        File game = Crystall.gameDir(key);
        JSONObject played = PlayTime.of(key);

        JSONArray profiles = new JSONArray();
        for (String k : Crystall.keysByName(all)) {
            MinecraftProfile p = all.get(k);
            profiles.put(new JSONObject().put("key", k).put("name", Crystall.name(p)).put("version", Crystall.version(p))
                    .put("icon", Crystall.icon(p)).put("selected", k.equals(key)).put("played", PlayTime.of(k).optLong("last")));
        }
        List<File> shots = screenshots(game);
        JSONArray pictures = new JSONArray();
        for (File shot : shots.subList(0, Math.min(8, shots.size())))
            pictures.put(new JSONObject().put("name", shot.getName()).put("thumb", "thumb?name=" + android.net.Uri.encode(shot.getName())));
        int versions = 0;
        for (File v : Crystall.files(new File(Tools.DIR_HOME_VERSION))) if (new File(v, v.getName() + ".json").isFile()) versions++;
        boolean tablet = (context.getResources().getConfiguration().screenLayout & Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE;

        JSONObject data = new JSONObject()
                .put("lang", Crystall.lang())
                .put("device", tablet ? "Tablet" : Crystall.say("phone", "Handy"))
                .put("profile", new JSONObject().put("name", Crystall.name(now)).put("version", Crystall.version(now)).put("icon", Crystall.icon(now))
                        .put("lastPlayed", played.optLong("last")).put("playTime", played.optLong("time") / 1000))
                .put("profiles", profiles)
                .put("mods", modCount(game))
                .put("shots", pictures).put("shotCount", shots.size())
                .put("quick", QuickInstall.state(context, now, game))
                .put("event", Events.now())
                .put("renderer", now.pojavRendererName == null ? "auto" : now.pojavRendererName)
                .put("memory", new JSONObject().put("allocated", LauncherPreferences.PREF_RAM_ALLOCATION).put("total", Crystall.memoryMb(context)))
                .put("java", new JSONObject().put("name", now.javaDir != null && now.javaDir.startsWith(Tools.LAUNCHERPROFILES_RTPREFIX)
                        ? now.javaDir.substring(Tools.LAUNCHERPROFILES_RTPREFIX.length()) : Crystall.say("Automatic", "Automatisch")))
                .put("can", new JSONArray().put("pc").put("benchmark"))
                .put("counts", new JSONObject().put("versions", versions).put("profiles", all.size()))
                .put("reports", Report.sent()).put("platform", "android")
                .put("build", BuildConfig.VERSION_NAME);
        JSONObject latest = Crystall.latest(), background = background(), account = account(context);
        if (latest != null) data.put("latest", latest);
        data.put("background", background == null ? JSONObject.NULL : background);
        data.put("account", account == null ? JSONObject.NULL : account);
        return data;
    }

    static int modCount(File game) {
        int count = 0;
        for (File f : Crystall.files(new File(game, "mods"))) if (f.getName().toLowerCase(Locale.ROOT).endsWith(".jar")) count++;
        return count;
    }

    static List<File> screenshots(File game) {
        List<File> shots = new ArrayList<>();
        for (File f : Crystall.files(new File(game, "screenshots"))) if (f.getName().toLowerCase(Locale.ROOT).endsWith(".png") && Crystall.isSafeName(f.getName())) shots.add(f);
        Crystall.newestFirst(shots);
        return shots;
    }

    // ---------------- accounts ----------------

    private static JSONObject describe(MinecraftAccount a) throws JSONException {
        return new JSONObject().put("name", a.isDemo() ? a.username.substring(5) : a.username).put("kind", a.isDemo() ? "demo" : "microsoft")
                .put("avatar", "face?u=" + android.net.Uri.encode(a.username));
    }

    static JSONObject account(Context context) throws JSONException {
        MinecraftAccount a = PojavProfile.getCurrentProfileContent(context, null);
        return a == null || a.isLocal() ? null : describe(a);
    }

    static JSONArray accounts(Context context) throws JSONException {
        JSONArray list = new JSONArray();
        String now = PojavProfile.getCurrentProfileName(context);
        for (MinecraftAccount a : PojavProfile.getAllProfiles())
            if (!a.isLocal()) list.put(describe(a).put("id", a.username).put("on", a.username.equals(now)));
        return list;
    }

    // ---------------- background ----------------

    static File backgroundFile() {
        return new File(Tools.DIR_DATA, "crystall/background");
    }

    /** {kind, url}: a live wallpaper, or a picture or video of one's own. During an event its scene is behind everything. */
    static JSONObject background() throws JSONException {
        SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
        String kind = prefs.getString("crystall_background", ""), name = prefs.getString("crystall_background_name", "");
        JSONObject bg = new JSONObject().put("native", true);
        if (kind.equals("live") && WALLPAPERS.contains(name)) return bg.put("kind", "live").put("url", name);
        if ((kind.equals("image") || kind.equals("video")) && backgroundFile().isFile())
            return bg.put("kind", kind).put("url", "background?" + backgroundFile().lastModified());
        return null;
    }
}
