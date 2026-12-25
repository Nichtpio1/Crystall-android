package net.kdt.pojavlaunch.crystall;

import android.content.Context;
import android.content.SharedPreferences;

import net.kdt.pojavlaunch.Architecture;
import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The settings page: assets/crystall/settings.json says what there is, the base's preferences hold the values. */
final class Settings {
    private Settings() {}

    private static JSONArray schema(Context context) throws IOException, JSONException {
        try (InputStream in = context.getAssets().open("crystall/settings.json")) { return new JSONArray(new String(Net.read(in), Net.UTF8)); }
    }

    /** What the base takes while nobody chose anything; some of it depends on the device. */
    private static Object fallback(JSONObject item) {
        switch (item.optString("key")) {
            case "resolutionRatio": return Math.round(LauncherPreferences.PREF_SCALE_FACTOR * 100);
            case "allocation": return LauncherPreferences.PREF_RAM_ALLOCATION;
            case "sustainedPerformance": return LauncherPreferences.PREF_SUSTAINED_PERFORMANCE;
            case "alternate_surface": return LauncherPreferences.PREF_USE_ALTERNATE_SURFACE;
            case "force_vsync": return LauncherPreferences.PREF_FORCE_VSYNC;
            default: return item.opt("default");
        }
    }

    static int maxMemory(Context context) {
        int device = Crystall.memoryMb(context);
        // As in the base's own screen: the device needs some to breathe
        return Architecture.is32BitsDevice() || device < 2048 ? Math.min(1024, device) : device - (device < 3064 ? 800 : 1024);
    }

    static JSONArray all(Context context) throws IOException, JSONException {
        JSONArray groups = schema(context);
        Map<String, ?> saved = LauncherPreferences.DEFAULT_PREF.getAll();
        for (int g = 0; g < groups.length(); g++) {
            JSONArray items = groups.getJSONObject(g).getJSONArray("items");
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                if (item.optBoolean("version")) item.put("value", BuildConfig.VERSION_NAME);
                if (!item.has("key")) continue;
                Object value = saved.get(item.getString("key"));
                item.put("value", value == null ? fallback(item) : item.optString("kind").equals("choice") ? String.valueOf(value) : value);
                if (item.getString("key").equals("allocation")) item.put("max", maxMemory(context) / 8 * 8);
            }
        }
        return groups;
    }

    static void set(Context context, String key, Object value) throws IOException, JSONException {
        JSONArray groups = schema(context);
        for (int g = 0; g < groups.length(); g++) {
            JSONArray items = groups.getJSONObject(g).getJSONArray("items");
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                if (!key.equals(item.optString("key"))) continue;
                SharedPreferences.Editor edit = LauncherPreferences.DEFAULT_PREF.edit();
                if (item.optBoolean("bool")) edit.putBoolean(key, String.valueOf(value).equals("true"));
                else switch (item.getString("kind")) {
                    case "switch": edit.putBoolean(key, Boolean.TRUE.equals(value)); break;
                    case "range": edit.putInt(key, Math.max(item.getInt("min"), ((Number) value).intValue())); break;
                    default: edit.putString(key, String.valueOf(value));
                }
                edit.commit();
                LauncherPreferences.loadPreferences(context);
                return;
            }
        }
        throw new IOException("unknown setting");
    }

    /** Settings that suit this device: {resolution, memory, distance, profile}; apply writes them down. */
    static JSONObject best(Context context, boolean apply) throws IOException, JSONException {
        String key = Crystall.selected();
        MinecraftProfile profile = Crystall.profile(key);
        int device = Crystall.memoryMb(context), level = device > 7000 ? 2 : device > 5000 ? 1 : 0;
        int resolution = new int[]{70, 85, 100}[level], distance = new int[]{5, 7, 10}[level];
        // Android ends a game that takes too much, so a good part stays free
        int memory = Math.min(maxMemory(context), Architecture.is32BitsDevice() ? 700 : new int[]{1200, 2048, 3072}[level]) / 8 * 8;
        if (apply) {
            LauncherPreferences.DEFAULT_PREF.edit().putInt("resolutionRatio", resolution).putInt("allocation", memory).commit();
            LauncherPreferences.loadPreferences(context);
            Map<String, String> options = new LinkedHashMap<>();
            options.put("renderDistance", "" + distance);
            options.put("simulationDistance", "5");
            options.put("particles", "1");
            options.put("entityShadows", "false");
            options.put("mipmapLevels", level == 2 ? "4" : "2");
            writeOptions(new File(Crystall.gameDir(key), "options.txt"), options);
        }
        return new JSONObject().put("resolution", resolution).put("memory", memory).put("distance", distance).put("profile", Crystall.name(profile));
    }

    /** Changes lines of the game's options.txt and leaves the rest as it is. */
    static void writeOptions(File file, Map<String, String> changes) throws IOException {
        List<String> lines = new ArrayList<>();
        Map<String, String> open = new LinkedHashMap<>(changes);
        if (file.isFile()) for (String line : Tools.read(file).split("\r?\n")) {
            int colon = line.indexOf(':');
            String value = colon < 0 ? null : open.remove(line.substring(0, colon));
            if (!line.isEmpty()) lines.add(value == null ? line : line.substring(0, colon + 1) + value);
        }
        for (Map.Entry<String, String> e : open.entrySet()) lines.add(e.getKey() + ":" + e.getValue());
        File folder = file.getParentFile();
        if (folder != null) folder.mkdirs();
        StringBuilder text = new StringBuilder();
        for (String line : lines) text.append(line).append('\n');
        Tools.write(file.getAbsolutePath(), text.toString());
    }
}
