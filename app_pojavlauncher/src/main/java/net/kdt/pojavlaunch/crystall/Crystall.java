package net.kdt.pojavlaunch.crystall;

import android.content.Context;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What the parts of Crystall share: the language, the profiles and their folders. */
final class Crystall {
    /** Shown to the player as it is, so it is written in their language. */
    static class Problem extends IOException {
        Problem(String en, String de) { super(say(en, de)); }
    }

    private Crystall() {}

    static String lang() {
        return !LauncherPreferences.PREF_FORCE_ENGLISH && Locale.getDefault().getLanguage().equals("de") ? "de" : "en";
    }

    static String say(String en, String de) {
        return lang().equals("de") ? de : en;
    }

    /** One plain file or folder name, nothing that leads anywhere else. */
    static boolean isSafeName(String name) {
        return name != null && !name.isEmpty() && name.length() < 200 && !name.startsWith(".")
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0 && name.indexOf('\0') < 0;
    }

    static File[] files(File folder) {
        File[] found = folder.listFiles();
        return found == null ? new File[0] : found;
    }

    static void newestFirst(List<File> files) {
        // Dates are read once: a file that changes while it is sorted would break the comparison
        final java.util.HashMap<File, Long> dates = new java.util.HashMap<>();
        for (File f : files) dates.put(f, f.lastModified());
        Collections.sort(files, (a, b) -> Long.compare(dates.get(b), dates.get(a)));
    }

    // ---------------- profiles ----------------

    /** Installers write the same file from a process of their own, so it is read again. */
    static synchronized Map<String, MinecraftProfile> profiles() {
        LauncherProfiles.load();
        return LauncherProfiles.mainProfileJson.profiles;
    }

    static MinecraftProfile profile(String key) throws Problem {
        MinecraftProfile p = key == null ? null : profiles().get(key);
        if (p == null) throw new Problem("This profile is gone.", "Dieses Profil gibt es nicht mehr.");
        return p;
    }

    /** The key of the chosen profile; the first one if the chosen one is gone. */
    static String selected() {
        Map<String, MinecraftProfile> all = profiles();
        String key = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
        if (all.containsKey(key)) return key;
        key = keysByName(all).get(0);
        select(key);
        return key;
    }

    static void select(String key) {
        LauncherPreferences.DEFAULT_PREF.edit().putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, key).commit();
    }

    static List<String> keysByName(Map<String, MinecraftProfile> all) {
        List<String> keys = new ArrayList<>(all.keySet());
        Collections.sort(keys, (a, b) -> {
            int byName = name(all.get(a)).compareToIgnoreCase(name(all.get(b)));
            return byName != 0 ? byName : a.compareTo(b);
        });
        return keys;
    }

    static String name(MinecraftProfile p) {
        return Tools.isValidString(p.name) ? p.name : version(p);
    }

    static String version(MinecraftProfile p) {
        return p.lastVersionId == null ? "" : p.lastVersionId;
    }

    /** Pictures only: the base also knows names of its own icons. */
    static String icon(MinecraftProfile p) {
        return p.icon != null && p.icon.startsWith("data:image/") ? p.icon : "icon/grass";
    }

    static File gameDir(String key) throws Problem {
        File dir = Tools.getGameDirPath(profile(key));
        try {
            return dir.getCanonicalFile();
        } catch (IOException e) {
            return dir;
        }
    }

    // ---------------- versions ----------------

    /** What is behind latest-release and latest-snapshot, once the list of versions is loaded. */
    static JSONObject latest() throws JSONException {
        Object table = ExtraCore.getValue(ExtraConstants.RELEASE_TABLE);
        if (!(table instanceof JMinecraftVersionList) || ((JMinecraftVersionList) table).latest == null) return null;
        Map<String, String> latest = ((JMinecraftVersionList) table).latest;
        return new JSONObject().put("release", latest.get("release")).put("snapshot", latest.get("snapshot"));
    }

    static File versionJson(String id) {
        return new File(Tools.DIR_HOME_VERSION, id + "/" + id + ".json");
    }

    /** {loader, inherits}, read from the installed version's file; empty for plain Minecraft. */
    static JSONObject versionInfo(String id) throws JSONException {
        JSONObject info = new JSONObject();
        if (!isSafeName(id)) return info;
        String text = "";
        try {
            File file = versionJson(id);
            if (file.isFile()) {
                text = Tools.read(file);
                String inherits = new JSONObject(text).optString("inheritsFrom");
                if (!inherits.isEmpty()) info.put("inherits", inherits);
            }
        } catch (IOException | JSONException ignored) { /* a broken version counts as unknown */ }
        // The names say it too, for a version that is not downloaded yet
        String loader = text.contains("org.quiltmc:quilt-loader") || id.startsWith("quilt-loader-") ? "quilt"
                : text.contains("net.fabricmc:fabric-loader") || id.startsWith("fabric-loader-") ? "fabric"
                : text.contains("net.neoforged") || id.startsWith("neoforge-") ? "neoforge"
                : text.contains("net.minecraftforge") || id.contains("-forge") ? "forge" : "";
        if (!loader.isEmpty()) info.put("loader", loader);
        if (!info.has("inherits") && (loader.equals("fabric") || loader.equals("quilt"))) {
            // fabric-loader-0.17.3-1.21.11
            String[] part = id.split("-", 4);
            if (part.length == 4) info.put("inherits", part[3]);
        }
        return info;
    }

    /** The plain Minecraft version of a profile: "1.21.11". */
    static String minecraft(MinecraftProfile p) throws JSONException {
        String id = version(p);
        JSONObject latest = latest();
        if (id.equals(MinecraftProfile.LATEST_RELEASE)) return latest == null ? "" : latest.optString("release");
        if (id.equals(MinecraftProfile.LATEST_SNAPSHOT)) return latest == null ? "" : latest.optString("snapshot");
        return versionInfo(id).optString("inherits", id);
    }

    static int memoryMb(Context context) {
        return Tools.getTotalDeviceMemory(context);
    }
}
