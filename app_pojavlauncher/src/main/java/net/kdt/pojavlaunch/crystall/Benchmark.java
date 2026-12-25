package net.kdt.pojavlaunch.crystall;

import android.content.Context;
import android.os.Build;
import android.os.PowerManager;
import android.util.Log;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Flies through a world of its own and measures each of the settings and shader packs a player chose. The flight is a mod
 * (crystall-ios, mods/crystall-bench) that is only there for the one start; a plan and its results are files between them.
 */
public final class Benchmark {
    private static final int MOST_PACKS = 8;
    /** What a test changes. The mod puts it back at the end; when the game closed in the middle, Crystall does. */
    private static final String[] KEPT = {"options.txt", "config/crystall-metal.properties", "config/iris.properties"};

    private Benchmark() {}

    private static File folder(File game) { return new File(game, ".crystall-benchmark"); }

    private static String jarFor(String mc) {
        switch (mc) {
            case "1.21.11": return "crystall-bench.jar";
            case "1.21.10": case "1.21.9": return "crystall-bench-1.21.10.jar";
            case "1.21.8": case "1.21.7": case "1.21.6": return "crystall-bench-1.21.8.jar";
            default: return null;
        }
    }

    private static void copy(File from, File to) throws IOException {
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) { Net.copy(in, out); }
    }

    private static JSONObject read(File file) {
        try {
            return new JSONObject(Tools.read(file));
        } catch (IOException | JSONException e) {
            return new JSONObject();
        }
    }

    private static void remove(File file) {
        for (File one : Crystall.files(file)) remove(one);
        file.delete();
    }

    private static void putBack(File game) {
        File before = new File(folder(game), "before");
        if (!before.exists()) return;
        if (!read(new File(folder(game), "result.json")).optString("running").isEmpty()) {
            for (String path : KEPT) {
                File old = new File(before, new File(path).getName());
                try {
                    if (old.isFile()) copy(old, new File(game, path));
                } catch (IOException e) {
                    Log.w("Crystall", "Settings before the benchmark", e);
                }
            }
        }
        remove(before);
    }

    // ---------------- the start of the game ----------------

    /** What the game has to be told, or null for a normal start */
    public static String prepareLaunch(Context context, File game) {
        File mod = new File(game, "mods/crystall-bench.jar"), plan = new File(folder(game), "plan.json"), asked = new File(folder(game), "asked");
        mod.delete();
        if (!folder(game).isDirectory()) return null;
        putBack(game);
        if (!asked.isFile()) return null;
        try {
            // An old one no longer counts: that start failed
            boolean fresh = Math.abs(System.currentTimeMillis() - asked.lastModified()) < 900000;
            String jar = jarFor(Tools.read(asked).trim());
            asked.delete();
            if (!fresh || jar == null || !plan.isFile()) return null;
            mod.getParentFile().mkdirs();
            try (InputStream in = context.getAssets().open("bench/" + jar); OutputStream out = new FileOutputStream(mod)) { Net.copy(in, out); }
            File before = new File(folder(game), "before");
            before.mkdirs();
            for (String path : KEPT) {
                File now = new File(game, path);
                if (now.isFile()) copy(now, new File(before, now.getName()));
            }
            noteHeat(context, new File(folder(game), "heat"));
            return "-Dcrystall.benchmark=" + plan.getAbsolutePath();
        } catch (IOException e) {
            Log.w("Crystall", "The benchmark could not be added", e);
            mod.delete();
            return null;
        }
    }

    /** The mod notes with every test how warm the device was: 0 cool to 3 critical */
    private static void noteHeat(Context context, File file) {
        file.delete();
        if (Build.VERSION.SDK_INT < 29) return;
        PowerManager power = (PowerManager) context.getApplicationContext().getSystemService(Context.POWER_SERVICE);
        PowerManager.OnThermalStatusChangedListener note = status -> {
            int heat = status >= PowerManager.THERMAL_STATUS_CRITICAL ? 3 : status == PowerManager.THERMAL_STATUS_SEVERE ? 2 : status == PowerManager.THERMAL_STATUS_NONE ? 0 : 1;
            try {
                Tools.write(file.getPath(), String.valueOf(heat));
            } catch (IOException ignored) { }
        };
        note.onThermalStatusChanged(power.getCurrentThermalStatus());
        power.addThermalStatusListener(note);
    }

    // ---------------- the page ----------------

    private static JSONArray settings(Context context) throws JSONException {
        int memory = Crystall.memoryMb(context), size = memory > 6700 ? 2 : memory > 4700 ? 1 : 0;
        return new JSONArray()
                .put(setting("fast", "Fast", "Schnell", new int[]{4, 5, 6}[size], false))
                .put(setting("balanced", "Balanced", "Ausgewogen", new int[]{6, 8, 9}[size], true))
                .put(setting("beautiful", "Beautiful", "Schön", new int[]{9, 12, 14}[size], true));
    }

    private static JSONObject setting(String id, String en, String de, int view, boolean fancy) throws JSONException {
        return new JSONObject().put("id", id).put("name", Crystall.say(en, de)).put("view", view).put("fancy", fancy);
    }

    private static String nameOf(String pack) { return pack.toLowerCase(Locale.ROOT).endsWith(".zip") ? pack.substring(0, pack.length() - 4) : pack; }

    /** {profile, settings, packs, problem, packProblem, report}, as Crystall for Windows wants it too */
    static JSONObject state(Context context) throws JSONException, IOException {
        String key = Crystall.selected();
        MinecraftProfile profile = Crystall.profile(key);
        File game = Crystall.gameDir(key);
        JSONObject state = new JSONObject().put("profile", Crystall.name(profile)).put("settings", settings(context)).put("playing", false);
        if (!Crystall.versionInfo(Crystall.version(profile)).optString("loader").equals("fabric") || jarFor(Crystall.minecraft(profile)) == null)
            state.put("problem", Crystall.say("The benchmark works with Fabric and Minecraft 1.21.6 to 1.21.11. “" + Crystall.name(profile) + "” is something else.",
                    "Der Benchmark geht mit Fabric und Minecraft 1.21.6 bis 1.21.11. „" + Crystall.name(profile) + "“ ist etwas anderes."));
        boolean draws = CrystallVulkan.ID.equals(profile.pojavRendererName) && CrystallVulkan.available(context);
        for (File mod : Crystall.files(new File(game, "mods"))) {
            String name = mod.getName().toLowerCase(Locale.ROOT);
            draws |= name.startsWith("iris") && name.endsWith(".jar");
        }
        List<File> all = new ArrayList<>(Arrays.asList(Crystall.files(new File(game, "shaderpacks"))));
        Collections.sort(all, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        JSONArray packs = new JSONArray();
        for (File pack : all)
            if (pack.getName().toLowerCase(Locale.ROOT).endsWith(".zip") || new File(pack, "shaders").isDirectory()) packs.put(new JSONObject().put("id", "pack:" + pack.getName()).put("name", nameOf(pack.getName())));
        if (packs.length() == 0) state.put("packProblem", Crystall.say("This profile has no shader packs yet. You can add some under Mods.", "In diesem Profil sind noch keine Shader. Unter Mods kannst du welche holen."));
        else if (!draws) state.put("packProblem", Crystall.say("Shader packs need Iris or the renderer Crystall Vulkan.", "Shader brauchen Iris oder den Renderer Crystall Vulkan."));
        state.put("packs", state.has("packProblem") ? new JSONArray() : packs);
        JSONObject report = read(new File(folder(game), "result.json"));
        if (report.optJSONArray("results") != null) state.put("report", report);
        return state;
    }

    /** Writes down what the game shall do; it has to be started afterwards. Throws what went wrong. */
    static void plan(Context context, JSONArray tests, int length) throws JSONException, IOException {
        JSONObject state = state(context);
        if (state.has("problem")) throw new IOException(state.getString("problem"));
        Set<String> wished = new HashSet<>();
        for (int i = 0; tests != null && i < tests.length(); i++) wished.add(tests.optString(i));
        JSONArray all = new JSONArray().put(new JSONObject().put("id", "own").put("name", Crystall.say("Your settings", "Deine Einstellungen")));
        JSONArray settings = state.getJSONArray("settings"), packs = state.getJSONArray("packs");
        for (int i = 0; i < settings.length(); i++) if (wished.contains(settings.getJSONObject(i).getString("id"))) all.put(settings.getJSONObject(i).put("pack", ""));
        for (int i = 0, n = 0; i < packs.length() && n < MOST_PACKS; i++) {
            JSONObject pack = packs.getJSONObject(i);
            if (!wished.contains(pack.getString("id"))) continue;
            all.put(pack.put("pack", pack.getString("id").substring(5)));
            n++;
        }
        JSONObject words = new JSONObject().put("title", "Benchmark").put("prepare", Crystall.say("Preparing the world", "Die Welt wird vorbereitet"))
                .put("use", Crystall.say("Use", "Nehmen")).put("keep", Crystall.say("Keep my settings", "Meine behalten"))
                .put("hint", Crystall.say("FPS on average / in the slowest moments", "FPS im Durchschnitt / in den langsamsten Momenten"));
        String key = Crystall.selected();
        File game = Crystall.gameDir(key), folder = folder(game);
        putBack(game);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException(folder.getPath());
        Tools.write(new File(folder, "plan.json").getPath(), new JSONObject().put("seconds", new int[]{12, 20, 40}[Math.max(0, Math.min(2, length))]).put("tests", all).put("words", words).toString());
        Tools.write(new File(folder, "asked").getPath(), Crystall.minecraft(Crystall.profile(key)));
    }
}
