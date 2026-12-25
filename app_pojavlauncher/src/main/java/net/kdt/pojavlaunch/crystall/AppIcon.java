package net.kdt.pojavlaunch.crystall;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import net.kdt.pojavlaunch.prefs.LauncherPreferences;

/** The icon on the home screen: one alias per icon in the manifest, and exactly one of them is on. */
public final class AppIcon {
    private static final String[] ALL = {"crystall", "emerald", "mono", "pixel", "newyear", "christmas", "halloween", "easter", "carnival", "valentine", "birthday", "summer"};

    private AppIcon() {}

    /** Called when the player leaves the app: the home screen may need a moment to draw it again. */
    public static void apply(Context context) {
        String wanted = LauncherPreferences.DEFAULT_PREF.getString("crystall_icon", "crystall");
        if (wanted.equals("auto")) wanted = Events.now().isEmpty() ? "crystall" : Events.now();
        if (!java.util.Arrays.asList(ALL).contains(wanted)) wanted = "crystall";
        PackageManager pm = context.getPackageManager();
        // The new one first, so that there is never none
        set(context, pm, wanted, true);
        for (String name : ALL) if (!name.equals(wanted)) set(context, pm, name, false);
    }

    private static void set(Context context, PackageManager pm, String name, boolean on) {
        ComponentName alias = new ComponentName(context, "net.kdt.pojavlaunch.Icon_" + name);
        int now = pm.getComponentEnabledSetting(alias);
        boolean isOn = now == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || now == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && name.equals("crystall");
        if (isOn != on) pm.setComponentEnabledSetting(alias, on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                : PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
    }
}
