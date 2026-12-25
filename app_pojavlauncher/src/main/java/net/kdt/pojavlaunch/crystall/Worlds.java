package net.kdt.pojavlaunch.crystall;

import android.content.Context;
import android.net.Uri;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The files behind the World Viewer; the worlds are only read (CrystallWorldViewer.m on iPhone and iPad). */
final class Worlds {
    private static class World {
        String name, group, version, file = "";
        File path;
        long date;
        boolean icon;
    }

    private static final Pattern NUMBER = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?");
    private static final String FETCHED = "1.21.11";

    private final Context mContext;
    private List<World> mWorlds = new ArrayList<>();
    /** The small files of an Alpha dimension: folder -> region -> place -> file */
    private final Map<String, Map<String, Map<Integer, File>>> mSingle = new HashMap<>();

    Worlds(Context context) {
        mContext = context;
    }

    // ---------------- the list ----------------

    private synchronized void find() throws IOException {
        List<World> found = new ArrayList<>();
        Set<File> seen = new HashSet<>();
        Map<String, MinecraftProfile> all = Crystall.profiles();
        for (String key : Crystall.keysByName(all)) {
            MinecraftProfile p = all.get(key);
            File game = Crystall.gameDir(key), saves = new File(game, "saves");
            // Classic had one level per game folder, Indev saved a file wherever one liked
            for (File folder : new File[]{game, saves}) {
                for (File f : Crystall.files(folder)) {
                    boolean indev = f.getName().toLowerCase(Locale.ROOT).endsWith(".mclevel");
                    if (!f.isFile() || !indev && !(folder == game && f.getName().equals("level.dat")) || !seen.add(f)) continue;
                    World w = new World();
                    w.name = indev ? f.getName().substring(0, f.getName().length() - 8) : Crystall.name(p);
                    w.path = folder;
                    w.file = f.getName();
                    w.version = "";
                    w.group = Crystall.name(p);
                    w.date = f.lastModified();
                    found.add(w);
                }
            }
            for (File f : Crystall.files(saves)) {
                File level = new File(f, "level.dat");
                // Profiles may share one folder
                if (!level.isFile() || !seen.add(f)) continue;
                World w = new World();
                w.name = f.getName();
                w.path = f;
                w.version = Crystall.version(p);
                w.group = Crystall.name(p);
                w.date = level.lastModified();
                w.icon = new File(f, "icon.png").isFile();
                found.add(w);
            }
        }
        Collections.sort(found, (a, b) -> Long.compare(b.date, a.date));
        mWorlds = found;
        mSingle.clear();
    }

    private JSONObject list() throws IOException, JSONException {
        find();
        JSONArray list = new JSONArray();
        for (int i = 0; i < mWorlds.size(); i++) {
            World w = mWorlds.get(i);
            list.put(new JSONObject().put("id", "" + i).put("name", w.name).put("group", w.group).put("icon", w.icon).put("date", w.date).put("file", w.file));
        }
        return new JSONObject().put("lang", Crystall.lang()).put("worlds", list);
    }

    // ---------------- the game's own file with blocks and textures ----------------

    /** The game version in an id as one number (1.21.11: 1021011); 0 when there is none. */
    static int number(String name) {
        boolean neo = name.toLowerCase(Locale.ROOT).startsWith("neoforge");
        for (Matcher m = NUMBER.matcher(name); m.find(); ) {
            int a = small(m.group(1)), b = small(m.group(2)), c = small(m.group(3));
            if (neo && a >= 20 && a < 26) return 1000000 + a * 1000 + b;
            // 1.7 to 1.21, then the versions named after the year: 26.1 and up
            if (a == 1 && b >= 7 || a >= 26 && a < 45) return a * 1000000 + b * 1000 + (neo ? 0 : c);
        }
        return 0;
    }

    private static int small(String digits) {
        return digits == null ? 0 : digits.length() > 3 ? 999 : Integer.parseInt(digits);
    }

    private File fetched() {
        return new File(mContext.getCacheDir(), "worldview-" + FETCHED + ".jar");
    }

    /** The one of the world's profile, else the newest on the device. Before 1.13 the file describes blocks in another way. */
    private File jar(World world) {
        File best = null;
        int bestNumber = 0, own = number(world.version);
        for (File folder : Crystall.files(new File(Tools.DIR_HOME_VERSION))) {
            File jar = new File(folder, folder.getName() + ".jar");
            int number = number(folder.getName());
            if (number < 1013000 || jar.length() < 1000000) continue;
            if (number == own) return jar;
            if (number > bestNumber) {
                best = jar;
                bestNumber = number;
            }
        }
        return best == null && fetched().isFile() ? fetched() : best;
    }

    /** Whether the game may be downloaded: the same rule as for playing it */
    private boolean mayFetch() {
        MinecraftAccount a = PojavProfile.getCurrentProfileContent(mContext, null);
        return a != null && !a.isLocal();
    }

    /** Someone who only plays old versions has no file that describes its blocks: Mojang's own for 1.21.11 */
    private synchronized void fetch() throws IOException, JSONException {
        if (!mayFetch() || fetched().isFile()) return;
        JSONArray versions = ((JSONObject) Net.json("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")).getJSONArray("versions");
        for (int i = 0; i < versions.length(); i++) {
            if (!versions.getJSONObject(i).getString("id").equals(FETCHED)) continue;
            JSONObject client = ((JSONObject) Net.json(versions.getJSONObject(i).getString("url"))).getJSONObject("downloads").getJSONObject("client");
            Net.download(client.getString("url"), fetched(), client.getString("sha1"), null);
            return;
        }
    }

    // ---------------- dimensions and regions ----------------

    /** Alpha and Infdev kept every chunk in a file of its own: 1a/2/c.-q.1u.dat, all numbers with 36 digits */
    private synchronized Map<String, Map<Integer, File>> single(File folder) {
        Map<String, Map<Integer, File>> found = mSingle.get(folder.getPath());
        if (found != null) return found;
        found = new HashMap<>();
        for (File a : Crystall.files(folder)) {
            if (a.getName().length() > 2) continue;
            for (File b : Crystall.files(a)) {
                if (b.getName().length() > 2) continue;
                for (File f : Crystall.files(b)) {
                    String[] part = f.getName().split("\\.", -1);
                    if (part.length != 4 || !part[0].equals("c") || !part[3].equals("dat")) continue;
                    try {
                        int x = Integer.parseInt(part[1], 36), z = Integer.parseInt(part[2], 36);
                        String region = "r." + (x >> 5) + "." + (z >> 5) + ".single";
                        Map<Integer, File> chunks = found.get(region);
                        if (chunks == null) found.put(region, chunks = new HashMap<>());
                        chunks.put((z & 31) << 5 | (x & 31), f);
                    } catch (NumberFormatException ignored) { /* another file */ }
                }
            }
        }
        mSingle.put(folder.getPath(), found);
        return found;
    }

    /** ... which the page gets as one region file, the way later versions saved them */
    static byte[] region(Map<Integer, File> chunks) throws IOException {
        if (chunks == null) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] head = new byte[8192];
        ByteBuffer table = ByteBuffer.wrap(head);
        out.write(head);
        for (Map.Entry<Integer, File> e : chunks.entrySet()) {
            byte[] chunk = Net.read(e.getValue());
            int at = out.size() / 4096, pages = (chunk.length + 5 + 4095) / 4096;
            if (chunk.length < 18 || pages > 255) continue;
            table.putInt(e.getKey() * 4, at << 8 | pages);
            out.write(ByteBuffer.allocate(5).putInt(chunk.length + 1).put((byte) 1).array());
            out.write(chunk);
            out.write(new byte[(at + pages) * 4096 - out.size()]);
        }
        byte[] all = out.toByteArray();
        System.arraycopy(head, 0, all, 0, head.length);
        return all;
    }

    private JSONObject info(World world) throws JSONException {
        JSONArray dims = new JSONArray();
        if (!world.file.isEmpty()) return new JSONObject().put("dims", dims);
        List<String> paths = new ArrayList<>(Arrays.asList("", "DIM-1", "DIM1"));
        for (File space : Crystall.files(new File(world.path, "dimensions")))
            for (File d : Crystall.files(space)) paths.add("dimensions/" + space.getName() + "/" + d.getName());
        for (String path : paths) {
            File root = path.isEmpty() ? world.path : new File(world.path, path);
            List<String> regions = new ArrayList<>();
            // .mcr is Beta's; a world that was converted still has them, but plays from the .mca files
            for (String kind : new String[]{".mca", ".mcr"}) {
                if (!regions.isEmpty()) break;
                for (File f : Crystall.files(new File(root, "region")))
                    if (f.getName().startsWith("r.") && f.getName().endsWith(kind) && f.length() > 8192) regions.add(f.getName());
            }
            if (regions.isEmpty() && !path.startsWith("dimensions")) regions.addAll(single(root).keySet());
            if (!regions.isEmpty()) dims.put(new JSONObject().put("path", path).put("regions", new JSONArray(regions)));
        }
        return new JSONObject().put("dims", dims);
    }

    // ---------------- answers ----------------

    /** The answer to api/what, or null when there is none. JSON comes as a JSONObject, files as bytes. */
    Object answer(String what, Uri url) throws IOException, JSONException {
        if (what.equals("worlds")) return list();
        World world;
        try {
            world = mWorlds.get(Integer.parseInt(url.getQueryParameter("w")));
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            return null;
        }
        if (what.equals("info")) return info(world);
        if (what.equals("jar")) {
            File jar = jar(world);
            if (jar == null && url.getQueryParameter("get") != null) {
                fetch();
                jar = jar(world);
            }
            String from = url.getQueryParameter("at");
            if (from == null) return new JSONObject().put("size", jar == null ? 0 : jar.length()).put("key", jar == null ? "" : jar.getName()).put("fetch", mayFetch());
            return jar == null ? null : part(jar, Long.parseLong(from), Long.parseLong(url.getQueryParameter("n")));
        }
        String p = url.getQueryParameter("p");
        // Stays inside the world's folder
        if (!what.equals("file") || p == null || p.isEmpty() || p.startsWith("/") || p.contains("\\") || Arrays.asList(p.split("/")).contains("..")) return null;
        if (!world.file.isEmpty() && !p.equals(world.file)) return null;
        File file = new File(world.path, p);
        if (p.endsWith(".single")) return region(single(file.getParentFile().getParentFile()).get(file.getName()));
        return file.isFile() ? Net.read(file) : null;
    }

    private static byte[] part(File file, long at, long n) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            if (at < 0 || n < 0 || at > in.length()) return null;
            byte[] data = new byte[(int) Math.min(n, in.length() - at)];
            in.seek(at);
            in.readFully(data);
            return data;
        }
    }
}
