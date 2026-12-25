package net.kdt.pojavlaunch.crystall;

import android.content.Context;
import android.net.Uri;

import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The mods offered on the start page, from Modrinth. */
final class QuickInstall {
    /** slug, name, how the file starts, loaders with builds */
    private static final String[][] CATALOG = {
            {"fabric-api", "Fabric API", "fabric-api-", "fabric quilt"},
            {"sodium", "Sodium", "sodium-", "fabric quilt neoforge"},
            {"iris", "Iris Shaders", "iris-", "fabric quilt neoforge"},
            {"lithium", "Lithium", "lithium-", "fabric quilt neoforge"},
            {"modmenu", "Mod Menu", "modmenu-", "fabric quilt"},
            {"simple-voice-chat", "Simple Voice Chat", "voicechat-", "fabric quilt forge neoforge"}
    };
    /** What the performance pack installs, in this order */
    private static final List<String> PACK = Arrays.asList("fabric-api", "sodium", "lithium", "iris");
    private static final Pattern VERSION = Pattern.compile("[-_+]v?[0-9]");
    /** "installing" or what went wrong, by slug; "pack" for the pack */
    private static final Map<String, String> JOBS = new ConcurrentHashMap<>();
    private static boolean iconsAsked;

    private QuickInstall() {}

    static JSONObject state(Context context, MinecraftProfile profile, File game) throws JSONException {
        String loader = Crystall.versionInfo(Crystall.version(profile)).optString("loader");
        File[] files = Crystall.files(new File(game, "mods"));
        JSONObject icons;
        try {
            icons = new JSONObject(LauncherPreferences.DEFAULT_PREF.getString("crystall_quick_icons", "{}"));
        } catch (JSONException e) {
            icons = new JSONObject();
        }
        JSONArray mods = new JSONArray();
        boolean packDone = true, packPossible = true;
        for (String[] mod : CATALOG) {
            String job = JOBS.get(mod[0]);
            boolean supported = !loader.isEmpty() && Arrays.asList(mod[3].split(" ")).contains(loader), installed = isInstalled(mod[2], files);
            JSONObject entry = new JSONObject().put("slug", mod[0]).put("name", mod[1]).put("icon", icons.optString(mod[0]));
            if ("installing".equals(job)) entry.put("state", "installing");
            else if (installed) entry.put("state", "installed");
            else if (!supported) entry.put("state", "unsupported");
            else if (job != null) entry.put("state", "error").put("error", job);
            else entry.put("state", "available");
            if (PACK.contains(mod[0])) {
                packDone &= installed;
                packPossible &= supported || installed;
            }
            mods.put(entry);
        }
        return new JSONObject().put("loader", loader).put("mc", Crystall.minecraft(profile)).put("mods", mods)
                .put("pack", packDone ? "installed" : !packPossible ? "unsupported" : "installing".equals(JOBS.get("pack")) ? "installing" : "available");
    }

    private static boolean isInstalled(String prefix, File[] files) {
        for (File f : files) {
            String name = f.getName().toLowerCase(Locale.ROOT);
            if (!name.endsWith(".jar") || !name.startsWith(prefix)) continue;
            // Sodium Extra and other add-ons start with the same name
            String rest = name.substring(prefix.length());
            if (!rest.startsWith("extra") && !rest.startsWith("reeses")) return true;
        }
        return false;
    }

    /** The mods' pictures, asked once per start. True if there are new ones. */
    static boolean loadIcons() throws IOException, JSONException {
        if (iconsAsked) return false;
        iconsAsked = true;
        JSONArray slugs = new JSONArray();
        for (String[] mod : CATALOG) slugs.put(mod[0]);
        JSONArray found = (JSONArray) Net.json("https://api.modrinth.com/v2/projects?ids=" + Uri.encode(slugs.toString()));
        JSONObject icons = new JSONObject();
        for (int i = 0; i < found.length(); i++) {
            String icon = found.getJSONObject(i).optString("icon_url");
            if (icon.startsWith("https://")) icons.put(found.getJSONObject(i).optString("slug"), icon);
        }
        LauncherPreferences.DEFAULT_PREF.edit().putString("crystall_quick_icons", icons.toString()).apply();
        return true;
    }

    /** Installs one of the mods or the pack into the chosen profile. changed is called whenever the start page should look again. */
    static void install(String slug, Runnable changed) throws IOException, JSONException {
        String key = Crystall.selected();
        MinecraftProfile profile = Crystall.profile(key);
        File folder = new File(Crystall.gameDir(key), "mods");
        String loader = Crystall.versionInfo(Crystall.version(profile)).optString("loader"), mc = Crystall.minecraft(profile);
        if (loader.isEmpty() || mc.isEmpty()) throw new Crystall.Problem("This profile has no mod loader.", "Dieses Profil hat keinen Mod-Loader.");
        List<String> wanted = slug.equals("pack") ? PACK : Arrays.asList(slug);
        if (JOBS.containsValue("installing")) return;
        for (String s : wanted) JOBS.put(s, "installing");
        JOBS.put("pack", "installing");
        changed.run();
        Set<String> seen = new HashSet<>();
        for (String s : wanted) {
            try {
                installProject(s, loader, mc, folder, seen);
                JOBS.remove(s);
            } catch (IOException | JSONException | RuntimeException e) {
                JOBS.put(s, e.getMessage() == null ? e.toString() : e.getMessage());
            }
            changed.run();
        }
        JOBS.remove("pack");
        changed.run();
    }

    /** A project's newest file for this game, and first the mods it needs. */
    private static void installProject(String project, String loader, String mc, File folder, Set<String> seen) throws IOException, JSONException {
        if (!seen.add(project)) return;
        // Fabric mods run on Quilt too
        String loaders = loader.equals("quilt") ? "[\"quilt\",\"fabric\"]" : "[\"" + loader + "\"]";
        JSONArray versions = (JSONArray) Net.json("https://api.modrinth.com/v2/project/" + Uri.encode(project) + "/version?loaders=" + Uri.encode(loaders)
                + "&game_versions=" + Uri.encode(new JSONArray().put(mc).toString()));
        if (versions.length() == 0) throw new Crystall.Problem("Nothing for Minecraft " + mc + " yet", "Noch nichts für Minecraft " + mc);
        JSONObject best = versions.getJSONObject(0);
        for (int i = 0; i < versions.length(); i++) {
            if (!versions.getJSONObject(i).optString("version_type").equals("release")) continue;
            best = versions.getJSONObject(i);
            break;
        }
        JSONArray needs = best.optJSONArray("dependencies");
        for (int i = 0; needs != null && i < needs.length(); i++) {
            JSONObject dep = needs.getJSONObject(i);
            if (dep.optString("dependency_type").equals("required") && !dep.isNull("project_id")) installProject(dep.getString("project_id"), loader, mc, folder, seen);
        }
        JSONArray files = best.getJSONArray("files");
        JSONObject file = files.getJSONObject(0);
        for (int i = 0; i < files.length(); i++) if (files.getJSONObject(i).optBoolean("primary")) file = files.getJSONObject(i);
        String name = file.getString("filename"), url = file.getString("url");
        if (!Crystall.isSafeName(name) || !name.toLowerCase(Locale.ROOT).endsWith(".jar") || !Net.isUnder(url, "modrinth.com"))
            throw new Crystall.Problem("Modrinth sent an unexpected file.", "Modrinth hat eine unerwartete Datei geschickt.");
        // Already there, maybe an older version: keep what the player has
        for (File f : Crystall.files(folder)) if (f.getName().toLowerCase(Locale.ROOT).endsWith(".jar") && stem(f.getName()).equals(stem(name))) return;
        Net.download(url, new File(folder, name), file.getJSONObject("hashes").optString("sha1"), null);
    }

    /** "sodium-fabric-0.6.13+mc1.21.jar" -> "sodium-fabric" */
    private static String stem(String file) {
        String name = file.toLowerCase(Locale.ROOT).replaceAll("\\.jar$", "");
        Matcher m = VERSION.matcher(name);
        return m.find() ? name.substring(0, m.start()) : name;
    }
}
