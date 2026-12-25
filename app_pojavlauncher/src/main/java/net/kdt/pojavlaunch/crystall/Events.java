package net.kdt.pojavlaunch.crystall;

import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import java.util.Calendar;
import java.util.GregorianCalendar;

/** Which event it is today; the same days as on iPhone and iPad (CrystallSnow.m). */
final class Events {
    private Events() {}

    static String now() {
        return LauncherPreferences.DEFAULT_PREF.getBoolean("crystall_events", true) ? on(new GregorianCalendar()) : "";
    }

    static String on(Calendar day) {
        int y = day.get(Calendar.YEAR), m = day.get(Calendar.MONTH) + 1, d = day.get(Calendar.DAY_OF_MONTH);
        if (m == 12 && d == 31 || m == 1 && d == 1) return "newyear";
        if (m == 12 || m == 1 && d <= 6) return "christmas";
        if (m == 10 && d >= 17 || m == 11 && d == 1) return "halloween";
        int toEaster = day.get(Calendar.DAY_OF_YEAR) - easter(y).get(Calendar.DAY_OF_YEAR);
        if (toEaster >= -9 && toEaster <= 1) return "easter";
        if (toEaster >= -52 && toEaster <= -47 && !(m == 2 && d == 14)) return "carnival";
        if (m == 2 && d >= 7 && d <= 14) return "valentine";
        if (m == 5 && d >= 15 && d <= 19) return "birthday";
        return m == 7 || m == 8 ? "summer" : "";
    }

    /** Easter Sunday by the rule of Meeus, Jones and Butcher */
    private static Calendar easter(int y) {
        int a = y % 19, b = y / 100, c = y % 100, d = b / 4, e = b % 4, g = (8 * b + 13) / 25;
        int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451, n = h + l - 7 * m + 114;
        return new GregorianCalendar(y, n / 31 - 1, n % 31 + 1);
    }
}
