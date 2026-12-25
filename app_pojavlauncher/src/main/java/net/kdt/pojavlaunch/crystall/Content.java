package net.kdt.pojavlaunch.crystall;

import android.content.Context;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.modloaders.modpacks.api.ModLoader;
import net.kdt.pojavlaunch.modloaders.modpacks.api.ModrinthApi;
import net.kdt.pojavlaunch.modloaders.modpacks.api.NotificationDownloadListener;
import net.kdt.pojavlaunch.modloaders.modpacks.models.Constants;
import net.kdt.pojavlaunch.modloaders.modpacks.models.ModDetail;
import net.kdt.pojavlaunch.modloaders.modpacks.models.ModItem;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.apache.commons.io.FileUtils;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** What the page for mods, packs, shaders and worlds needs from the app (browse.js). */
final class Content {
    /** Remembers per game folder what came from the page, as on iPhone and iPad. */
    private static final String INDEX = "crystall-content.json";

    private Content() {}

    static JSONObject init() throws JSONException {
        Map<String, MinecraftProfile> all = Crystall.profiles();
        JSONArray profiles = new JSONArray();
        for (String key : Crystall.keysByName(all)) {
            MinecraftProfile p = all.get(key);
            JSONObject entry = Crystall.versionInfo(Crystall.version(p));
            profiles.put(entry.put("key", key).put("name", Crystall.name(p)).put("version", Crystall.version(p)).put("icon", Crystall.icon(p)));
        }
        JSONObject data = new JSONObject().put("lang", Crystall.lang()).put("cfKey", !curseForgeKey(null).isEmpty())
                .put("profiles", profiles).put("selected", Crystall.selected());
        JSONObject latest = Crystall.latest();
        return latest == null ? data : data.put("latest", latest);
    }

    private static String curseForgeKey(String test) {
        return test != null && !test.isEmpty() ? test : LauncherPreferences.DEFAULT_PREF.getString("crystall_curseforge_key", "");
    }

    static void setKey(String key) {
        LauncherPreferences.DEFAULT_PREF.edit().putString("crystall_curseforge_key", key).apply();
    }

    static JSONObject request(JSONObject m) throws IOException, JSONException {
        String url = m.optString("url"), source = m.optString("source"), key = curseForgeKey(m.optString("testKey"));
        boolean curseforge = source.equals("curseforge") && url.startsWith("https://api.curseforge.com/");
        if (!curseforge && !(source.equals("modrinth") && url.startsWith("https://api.modrinth.com/"))) throw new IOException("blocked address");
        if (curseforge && key.isEmpty()) return new JSONObject().put("status", 401).put("body", "");
        HttpURLConnection c = Net.open(url);
        try {
            c.setRequestProperty("Accept", "application/json");
            if (curseforge) c.setRequestProperty("x-api-key", key);
            if (m.optString("method").equalsIgnoreCase("POST")) {
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", "application/json");
                c.setDoOutput(true);
                try (OutputStream out = c.getOutputStream()) { out.write(m.optString("body").getBytes(Net.UTF8)); }
            }
            int status = c.getResponseCode();
            try (InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream()) {
                return new JSONObject().put("status", status).put("body", in == null ? "" : new String(Net.read(in), Net.UTF8));
            }
        } finally {
            c.disconnect();
        }
    }

    // ---------------- folders ----------------

    static File folder(File game, String type, String world) throws IOException {
        switch (type) {
            case "mod": return new File(game, "mods");
            case "resourcepack": return new File(game, "resourcepacks");
            case "shader": return new File(game, "shaderpacks");
            case "world": return new File(game, "saves");
            case "datapack": if (Crystall.isSafeName(world)) return new File(game, "saves/" + world + "/datapacks");
        }
        throw new IOException("unknown kind");
    }

    private static File fileOf(File game, JSONObject entry) {
        String name = entry.optString("file");
        try {
            return Crystall.isSafeName(name) ? new File(folder(game, entry.optString("type"), entry.optString("world")), name) : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static JSONObject index(File game) {
        try {
            return new JSONObject(Tools.read(new File(game, INDEX)));
        } catch (IOException | JSONException e) {
            return new JSONObject();
        }
    }

    private static void save(File game, JSONObject index) throws IOException {
        game.mkdirs();
        Tools.write(new File(game, INDEX).getAbsolutePath(), index.toString());
    }

    static synchronized JSONObject installed(String profile) throws IOException, JSONException {
        File game = Crystall.gameDir(profile);
        JSONObject index = index(game), files = new JSONObject();
        int before = index.length();
        // Forget what was deleted or renamed outside the page
        for (Iterator<String> i = index.keys(); i.hasNext(); ) {
            JSONObject entry = index.optJSONObject(i.next());
            File file = entry == null ? null : fileOf(game, entry);
            if (file == null || !file.exists()) i.remove();
        }
        if (index.length() != before) save(game, index);
        for (String sub : new String[]{"mods", "resourcepacks", "shaderpacks"}) {
            JSONArray names = new JSONArray();
            for (File f : Crystall.files(new File(game, sub))) if (!f.getName().startsWith(".")) names.put(f.getName());
            files.put(sub, names);
        }
        return new JSONObject().put("index", index).put("files", files);
    }

    static JSONArray worlds(String profile) throws IOException, JSONException {
        List<File> worlds = new ArrayList<>();
        for (File w : Crystall.files(new File(Crystall.gameDir(profile), "saves"))) if (new File(w, "level.dat").isFile()) worlds.add(new File(w, "level.dat"));
        Crystall.newestFirst(worlds);
        JSONArray list = new JSONArray();
        for (File level : worlds) {
            String name = level.getParentFile().getName();
            if (Crystall.isSafeName(name)) list.put(new JSONObject().put("folder", name).put("name", name).put("played", level.lastModified()));
        }
        return list;
    }

    // ---------------- installing ----------------

    static JSONObject install(Context context, JSONObject m, Net.Progress progress) throws IOException, JSONException {
        String type = m.getString("type"), world = m.optString("world");
        JSONObject file = m.getJSONObject("file"), meta = m.getJSONObject("meta");
        String key = meta.getString("key"), name = file.getString("filename"), url = file.getString("url");
        File game = Crystall.gameDir(m.getString("profile")), folder = folder(game, type, world);
        if (key.isEmpty() || !Crystall.isSafeName(name) || !Net.isUnder(url, "modrinth.com", "forgecdn.net", "curseforge.com"))
            throw new Crystall.Problem("This file comes from an address Crystall does not trust.", "Diese Datei kommt von einer Adresse, der Crystall nicht vertraut.");
        boolean isWorld = type.equals("world"), isDatapack = type.equals("datapack");
        if (isDatapack && !new File(game, "saves/" + world + "/level.dat").isFile())
            throw new Crystall.Problem("This world is gone.", "Diese Welt gibt es nicht mehr.");
        if (isWorld && !name.toLowerCase(Locale.ROOT).endsWith(".zip")) throw noWorld();

        String placed = name;
        if (isWorld) {
            File zip = File.createTempFile("world", ".zip", context.getCacheDir());
            try {
                Net.download(url, zip, file.optString("sha1"), progress);
                placed = unpackWorld(zip, name.substring(0, name.length() - 4), folder);
            } finally {
                zip.delete();
            }
        } else Net.download(url, new File(folder, name), file.optString("sha1"), progress);

        synchronized (Content.class) {
            JSONObject index = index(game);
            String indexKey = isDatapack ? key + "@" + world : key;
            JSONObject old = index.optJSONObject(indexKey);
            // An update replaces the old file; a world is never deleted to make room
            if (old != null && !isWorld && !old.optString("file").equals(placed)) {
                File oldFile = fileOf(game, old);
                if (oldFile != null) oldFile.delete();
            }
            JSONObject entry = new JSONObject().put("type", type).put("file", placed).put("date", System.currentTimeMillis());
            for (String part : new String[]{"source", "id", "title", "version", "versionName", "icon"}) entry.put(part, meta.optString(part));
            if (isDatapack) entry.put("world", world);
            index.put(indexKey, entry);
            save(game, index);
        }
        return new JSONObject().put("ok", true).put("file", placed);
    }

    private static Crystall.Problem noWorld() {
        return new Crystall.Problem("There is no Minecraft world in this file.", "In dieser Datei ist keine Minecraft-Welt.");
    }

    /** Unpacks a world into saves/, wherever its level.dat sits in the file. Returns the new folder's name. */
    static String unpackWorld(File zip, String fallback, File saves) throws IOException {
        try (ZipFile in = new ZipFile(zip)) {
            String root = null;
            for (Enumeration<? extends ZipEntry> e = in.entries(); e.hasMoreElements(); ) {
                String name = e.nextElement().getName().replace('\\', '/');
                if (name.startsWith("__MACOSX/") || !(name.equals("level.dat") || name.endsWith("/level.dat"))) continue;
                String here = name.substring(0, name.length() - "level.dat".length());
                if (root == null || here.split("/", -1).length < root.split("/", -1).length) root = here;
            }
            if (root == null) throw noWorld();
            String[] path = root.split("/");
            String title = (path[path.length - 1].isEmpty() ? fallback : path[path.length - 1]).replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", "_").replaceAll("^[. ]+|[. ]+$", "");
            if (title.isEmpty()) title = "World";
            File dest = new File(saves, title);
            for (int n = 2; dest.exists(); n++) dest = new File(saves, title + " (" + n + ")");
            try {
                for (Enumeration<? extends ZipEntry> e = in.entries(); e.hasMoreElements(); ) {
                    ZipEntry entry = e.nextElement();
                    String name = entry.getName().replace('\\', '/');
                    if (entry.isDirectory() || !name.startsWith(root)) continue;
                    String rest = name.substring(root.length());
                    List<String> parts = Arrays.asList(rest.split("/"));
                    // Nothing may land outside the new folder
                    if (rest.isEmpty() || rest.startsWith("/") || rest.endsWith("/") || parts.contains("..") || parts.contains("__MACOSX")) continue;
                    File out = new File(dest, rest);
                    FileUtils.forceMkdir(out.getParentFile());
                    try (InputStream data = in.getInputStream(entry); OutputStream to = new FileOutputStream(out)) { Net.copy(data, to); }
                }
            } catch (IOException e) {
                // A full storage must not leave a world with parts missing
                FileUtils.deleteDirectory(dest);
                throw e;
            }
            return dest.getName();
        } catch (java.util.zip.ZipException e) {
            throw noWorld();
        }
    }

    static synchronized void remove(String profile, String key) throws IOException {
        File game = Crystall.gameDir(profile);
        JSONObject index = index(game), entry = index.optJSONObject(key);
        if (entry == null) return;
        File file = fileOf(game, entry);
        if (file != null && file.exists()) FileUtils.forceDelete(file);
        index.remove(key);
        save(game, index);
    }

    /** Modrinth packs become a profile of their own. */
    static void installModpack(Context context, JSONObject m) throws IOException, JSONException {
        JSONObject file = m.getJSONObject("file");
        String url = file.getString("url"), title = m.getString("title");
        if (!Net.isUnder(url, "modrinth.com")) throw new Crystall.Problem("Only Modrinth packs can be installed here.", "Hier lassen sich nur Modpacks von Modrinth installieren.");
        ModItem item = new ModItem(Constants.SOURCE_MODRINTH, true, "", title, "", m.optString("icon"));
        ModDetail pack = new ModDetail(item, new String[]{m.optString("name")}, new String[]{""}, new String[]{""}, new String[]{url}, new String[]{file.isNull("sha1") || file.optString("sha1").isEmpty() ? null : file.optString("sha1")}, null);
        ModLoader loader = new ModrinthApi().installMod(pack, 0);
        if (loader != null) loader.getDownloadTask(new NotificationDownloadListener(context, loader)).run();
    }
}
