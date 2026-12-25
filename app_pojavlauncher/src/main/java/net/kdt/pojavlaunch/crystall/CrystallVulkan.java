package net.kdt.pojavlaunch.crystall;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.Tools;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Crystall Vulkan draws Minecraft without OpenGL. It is a Fabric mod (crystall-ios, mods/crystall-metal) with an engine of its own
 * (libcrystallvulkan.so). The mod is in the instance while it is chosen as the renderer. Sodium, Iris and what needs them change the
 * OpenGL drawing it replaces: they wait in mods/crystall-vulkan-off and come back when another renderer is chosen.
 */
public final class CrystallVulkan {
    public static final String ID = "crystall_vulkan";
    private static final String LIBRARY = "libcrystallvulkan.so", MOD = "crystall-vulkan.jar", WAITING = "crystall-vulkan-off";
    private static final Set<String> OPENGL = new HashSet<>(Arrays.asList("sodium", "iris", "vulkanmod", "nvidium", "indium", "embeddium", "rubidium", "oculus"));
    /** For the start that is going on */
    private static boolean on;

    private CrystallVulkan() {}

    /** Vulkan 1.1, and the engine is part of this build */
    public static boolean available(Context context) {
        if (Build.VERSION.SDK_INT < 24 || !new File(Tools.NATIVE_LIB_DIR, LIBRARY).exists()) return false;
        return context.getPackageManager().hasSystemFeature("android.hardware.vulkan.version", 1 << 22 | 1 << 12);
    }

    private static String jarFor(JMinecraftVersionList.Version version) {
        if (version.mainClass == null || !version.mainClass.contains("fabricmc")) return null;
        String mc = version.inheritsFrom != null ? version.inheritsFrom : version.id;
        switch (String.valueOf(mc)) {
            case "1.21.11": return "crystall-metal.jar";
            case "1.21.10": case "1.21.9": return "crystall-metal-1.21.10.jar";
            case "1.21.8": case "1.21.7": case "1.21.6": return "crystall-metal-1.21.8.jar";
            default: return null;
        }
    }

    /** Before every start: puts the mod in or takes it out. Says which renderer draws what the mod does not. */
    public static String prepare(Context context, String renderer, File game, JMinecraftVersionList.Version version) {
        File mods = new File(game, "mods"), mod = new File(mods, MOD), waiting = new File(mods, WAITING);
        boolean chosen = ID.equals(renderer);
        String jar = chosen && available(context) ? jarFor(version) : null;
        on = jar != null;
        if (!on) {
            mod.delete();
            for (File file : Crystall.files(waiting)) {
                File back = new File(mods, file.getName());
                if (!back.exists()) file.renameTo(back);
            }
            waiting.delete();
            if (chosen) Log.i("Crystall", "Crystall Vulkan needs Minecraft 1.21.6 to 1.21.11 with Fabric. Using MobileGlues");
            return chosen ? "opengles_mobileglues" : renderer;
        }
        for (File file : needOpenGL(mods)) {
            waiting.mkdirs();
            File target = new File(waiting, file.getName());
            target.delete();
            if (file.renameTo(target)) Log.i("Crystall", file.getName() + " waits in mods/" + WAITING + " while Crystall Vulkan draws");
        }
        mods.mkdirs();
        try (InputStream in = context.getAssets().open("vulkan/" + jar); OutputStream out = new FileOutputStream(mod)) {
            Net.copy(in, out);
        } catch (IOException e) {
            Log.w("Crystall", "Crystall Vulkan could not be added", e);
            mod.delete();
            on = false;
        }
        return "opengles_mobileglues";
    }

    /** What Java has to be told, or null */
    public static String argument() { return on ? "-Dcrystall.metal.lib=" + new File(Tools.NATIVE_LIB_DIR, LIBRARY).getAbsolutePath() : null; }

    private static JSONObject about(File jar) {
        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry entry = zip.getEntry("fabric.mod.json");
            if (entry == null) return new JSONObject();
            try (InputStream in = zip.getInputStream(entry)) { return new JSONObject(Tools.read(in)); }
        } catch (IOException | JSONException e) {
            return new JSONObject();
        }
    }

    /** The mods that change the OpenGL drawing, and every mod that depends on one of them: Fabric does not start with one missing */
    private static List<File> needOpenGL(File mods) {
        java.util.ArrayList<File> off = new java.util.ArrayList<>();
        Map<File, Set<String>> names = new HashMap<>(), needs = new HashMap<>();
        Set<String> gone = new HashSet<>(OPENGL);
        for (File file : Crystall.files(mods)) {
            String lower = file.getName().toLowerCase(Locale.ROOT);
            if (!file.isFile() || !lower.endsWith(".jar") || lower.equals(MOD)) continue;
            JSONObject info = about(file);
            Set<String> own = new HashSet<>(), wants = new HashSet<>();
            own.add(info.optString("id"));
            JSONArray provides = info.optJSONArray("provides");
            for (int i = 0; provides != null && i < provides.length(); i++) own.add(provides.optString(i));
            JSONObject depends = info.optJSONObject("depends");
            if (depends != null) for (Iterator<String> i = depends.keys(); i.hasNext(); ) wants.add(i.next());
            boolean openGL = lower.contains("sodium") || lower.startsWith("iris");
            for (String id : own) openGL |= OPENGL.contains(id);
            if (openGL) {
                off.add(file);
                gone.addAll(own);
            } else {
                names.put(file, own);
                needs.put(file, wants);
            }
        }
        for (boolean again = true; again; ) {
            again = false;
            for (Iterator<File> i = names.keySet().iterator(); i.hasNext(); ) {
                File file = i.next();
                if (java.util.Collections.disjoint(needs.get(file), gone)) continue;
                off.add(file);
                gone.addAll(names.get(file));
                i.remove();
                again = true;
            }
        }
        return off;
    }
}
