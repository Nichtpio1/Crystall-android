package net.kdt.pojavlaunch.crystall;

import android.app.Activity;
import android.content.Intent;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.JavaGUILauncherActivity;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.fragments.NeoForgeInstallFragment;
import net.kdt.pojavlaunch.modloaders.FabricVersion;
import net.kdt.pojavlaunch.modloaders.FabriclikeUtils;
import net.kdt.pojavlaunch.modloaders.ForgeUtils;
import net.kdt.pojavlaunch.modloaders.ModloaderDownloadListener;
import net.kdt.pojavlaunch.modloaders.OptiFineDownloadTask;
import net.kdt.pojavlaunch.modloaders.OptiFineUtils;
import net.kdt.pojavlaunch.modloaders.modpacks.api.ModLoader;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** New profiles: the versions of the game and of the mod loaders, and installing them. */
final class Loaders {
    private Loaders() {}

    private static Crystall.Problem offline() {
        return new Crystall.Problem("The list could not be loaded. Is the device online?", "Die Liste konnte nicht geladen werden. Ist das Gerät online?");
    }

    /** Forge, NeoForge and OptiFine: the loader's versions by game version, newest first. */
    private static Map<String, List<String>> table(String loader) throws IOException {
        Map<String, List<String>> table = new LinkedHashMap<>();
        if (loader.equals("optifine")) {
            OptiFineUtils.OptiFineVersions all = OptiFineUtils.downloadOptiFineVersions();
            if (all == null) throw offline();
            for (int i = 0; i < all.minecraftVersions.size(); i++) {
                List<String> names = new ArrayList<>();
                for (OptiFineUtils.OptiFineVersion v : all.optifineVersions.get(i)) names.add(v.versionName);
                table.put(plain(all.minecraftVersions.get(i)), names);
            }
            return table;
        }
        List<String> all = loader.equals("forge") ? ForgeUtils.downloadForgeVersions() : NeoForgeInstallFragment.downloadNeoForgeVersions();
        if (all == null) throw offline();
        for (String full : all) {
            String mc, version;
            if (loader.equals("forge")) {
                int dash = full.indexOf('-');
                if (dash < 0) continue;
                mc = full.substring(0, dash);
                version = full.substring(dash + 1);
            } else {
                mc = neoForgeGame(full);
                version = full;
            }
            List<String> list = table.get(mc);
            if (list == null) table.put(mc, list = new ArrayList<>());
            list.add(version);
        }
        // Forge lists the newest first, NeoForge the oldest
        for (List<String> list : table.values()) if (list.size() > 1 && compare(list.get(0), list.get(list.size() - 1)) < 0) Collections.reverse(list);
        return table;
    }

    /** "Minecraft 1.21.0" or "Minecraft 1.21.4" -> "1.21", "1.21.4" */
    private static String plain(String title) {
        return title.replaceAll("[^0-9.]", "").replaceAll("^(\\d+\\.\\d+)\\.0$", "$1");
    }

    /** 21.4.100 is for 1.21.4, 21.0.5 for 1.21; since 26.1 the game's own number comes first: 26.1.2.3 */
    private static String neoForgeGame(String version) {
        String[] p = version.split("[.\\-+]");
        try {
            int first = Integer.parseInt(p[0]), second = Integer.parseInt(p[1]);
            if (first < 20) return p[0] + "." + p[1];
            if (first < 26) return "1." + first + (second == 0 ? "" : "." + second);
            return first + "." + second + (p.length > 3 && !p[2].equals("0") ? "." + p[2] : "");
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            return version;
        }
    }

    /** Compares the numbers in two versions. */
    static int compare(String a, String b) {
        String[] x = a.split("\\D+"), y = b.split("\\D+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long p = i < x.length && !x[i].isEmpty() ? Long.parseLong(x[i].substring(0, Math.min(15, x[i].length()))) : 0;
            long q = i < y.length && !y[i].isEmpty() ? Long.parseLong(y[i].substring(0, Math.min(15, y[i].length()))) : 0;
            if (p != q) return Long.compare(p, q);
        }
        return 0;
    }

    /** [{id, type, date}] of the game's versions this loader is there for */
    static JSONArray gameVersions(String loader) throws IOException, JSONException {
        JSONArray list = new JSONArray();
        Map<String, JMinecraftVersionList.Version> known = new LinkedHashMap<>();
        Object table = ExtraCore.getValue(ExtraConstants.RELEASE_TABLE);
        if (table instanceof JMinecraftVersionList && ((JMinecraftVersionList) table).versions != null)
            for (JMinecraftVersionList.Version v : ((JMinecraftVersionList) table).versions) known.put(v.id, v);
        if (loader.equals("vanilla")) {
            if (known.isEmpty()) throw offline();
            for (JMinecraftVersionList.Version v : known.values()) list.put(describe(v.id, v));
            return list;
        }
        if (loader.equals("fabric") || loader.equals("quilt")) {
            FabricVersion[] all = like(loader).downloadGameVersions();
            if (all == null) throw offline();
            for (FabricVersion v : all) list.put(describe(v.version, known.get(v.version)).put("type", v.stable ? "release" : "snapshot"));
            return list;
        }
        List<String> all = new ArrayList<>(table(loader).keySet());
        Collections.sort(all, (a, b) -> compare(b, a));
        for (String v : all) list.put(describe(v, known.get(v)));
        return list;
    }

    private static JSONObject describe(String id, JMinecraftVersionList.Version v) throws JSONException {
        String type = v == null || v.type == null || v.type.equals("release") ? "release" : v.type.startsWith("old") ? "old" : "snapshot";
        String date = v == null || v.releaseTime == null || v.releaseTime.length() < 10 ? "" : v.releaseTime.substring(0, 10);
        return new JSONObject().put("id", id).put("type", type).put("date", date);
    }

    private static FabriclikeUtils like(String loader) {
        return loader.equals("quilt") ? FabriclikeUtils.QUILT_UTILS : FabriclikeUtils.FABRIC_UTILS;
    }

    static JSONArray loaderVersions(String loader, String mc) throws IOException {
        JSONArray list = new JSONArray();
        if (loader.equals("fabric") || loader.equals("quilt")) {
            FabricVersion[] all = like(loader).downloadLoaderVersions(mc);
            if (all == null) throw offline();
            // The finished ones first, so the first choice is a good one
            for (FabricVersion v : all) if (isFinished(loader, v)) list.put(v.version);
            for (FabricVersion v : all) if (!isFinished(loader, v)) list.put(v.version);
            return list;
        }
        List<String> all = table(loader).get(mc);
        if (all != null) for (String v : all) list.put(v);
        return list;
    }

    private static boolean isFinished(String loader, FabricVersion v) {
        return loader.equals("quilt") ? !v.version.contains("-") : v.stable;
    }

    // ---------------- installing ----------------

    /** Passes on what went wrong instead of showing it in a window. */
    private static class Listener implements ModloaderDownloadListener {
        File file;
        Exception error;
        @Override public void onDownloadFinished(File downloadedFile) { file = downloadedFile; }
        @Override public void onDataNotAvailable() { error = new Crystall.Problem("This version is not there any more.", "Diese Version gibt es nicht mehr."); }
        @Override public void onDownloadError(Exception e) { error = e; }
        void check() throws IOException {
            if (error instanceof IOException) throw (IOException) error;
            if (error != null) throw new IOException(error);
        }
    }

    static void create(Activity activity, JSONObject m) throws IOException, JSONException {
        String loader = m.getString("loader"), mc = m.getString("mc"), version = m.optString("version"), name = m.getString("name");
        String id = mc;
        Intent installer = null;
        Listener listener = new Listener();
        if (loader.equals("optifine")) {
            OptiFineUtils.OptiFineVersion wanted = null;
            OptiFineUtils.OptiFineVersions all = OptiFineUtils.downloadOptiFineVersions();
            if (all == null) throw offline();
            for (List<OptiFineUtils.OptiFineVersion> list : all.optifineVersions)
                for (OptiFineUtils.OptiFineVersion v : list) if (v.versionName.equals(version)) wanted = v;
            if (wanted == null) throw offline();
            new OptiFineDownloadTask(wanted, listener, activity).run();
            listener.check();
            // Its installer adds the profile itself
            installer = new Intent(activity, JavaGUILauncherActivity.class);
            OptiFineUtils.addAutoInstallArgs(installer, listener.file);
            start(activity, installer);
            return;
        }
        ModLoader modLoader = null;
        if (!loader.equals("vanilla")) {
            int type = loader.equals("fabric") ? ModLoader.MOD_LOADER_FABRIC : loader.equals("quilt") ? ModLoader.MOD_LOADER_QUILT
                    : loader.equals("forge") ? ModLoader.MOD_LOADER_FORGE : ModLoader.MOD_LOADER_NEOFORGE;
            modLoader = new ModLoader(type, version, mc);
            id = modLoader.getVersionId();
            modLoader.getDownloadTask(listener).run();
            listener.check();
        }

        synchronized (Crystall.class) {
            Crystall.profiles();
            MinecraftProfile p = new MinecraftProfile();
            p.name = name;
            p.lastVersionId = id;
            if (m.optBoolean("own")) p.gameDir = "./custom_instances/" + freeFolder(name);
            String key = LauncherProfiles.getFreeProfileKey();
            LauncherProfiles.mainProfileJson.profiles.put(key, p);
            LauncherProfiles.write();
            Crystall.select(key);
        }
        // Only now: the installer corrects the version's name in the profile
        if (modLoader != null && modLoader.requiresGuiInstallation()) start(activity, modLoader.getInstallationIntent(activity, listener.file));
    }

    private static void start(Activity activity, Intent intent) {
        activity.runOnUiThread(() -> activity.startActivity(intent));
    }

    static String freeFolder(String name) {
        String plain = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "_").replaceAll("^[._]+|[._]+$", "");
        if (plain.isEmpty()) plain = "profile";
        if (plain.length() > 60) plain = plain.substring(0, 60);
        String free = plain;
        for (int n = 2; new File(Tools.DIR_GAME_HOME, "custom_instances/" + free).exists(); n++) free = plain + "_" + n;
        // Taken at once, so that the next profile gets another one
        new File(Tools.DIR_GAME_HOME, "custom_instances/" + free).mkdirs();
        return free;
    }
}
