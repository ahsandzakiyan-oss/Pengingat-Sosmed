package id.asjelita.pengingatsosmed;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

public final class Prefs {
    private static final String NAME = "pengaturan";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static Set<String> selectedApps(Context c) {
        Set<String> s = sp(c).getStringSet("apps", null);
        return s == null ? UsageHelper.defaultSelection() : new HashSet<>(s);
    }

    public static void setSelectedApps(Context c, Set<String> apps) {
        sp(c).edit().putStringSet("apps", new HashSet<>(apps)).apply();
    }

    /** Ingatkan setiap N menit pemakaian sosmed tanpa henti. */
    public static int intervalMin(Context c) { return sp(c).getInt("interval", 15); }
    public static void setIntervalMin(Context c, int v) { sp(c).edit().putInt("interval", v).apply(); }

    /** Batas total sosmed per hari, dalam menit. */
    public static int dailyLimitMin(Context c) { return sp(c).getInt("limit", 60); }
    public static void setDailyLimitMin(Context c, int v) { sp(c).edit().putInt("limit", v).apply(); }

    public static boolean running(Context c) { return sp(c).getBoolean("running", false); }
    public static void setRunning(Context c, boolean v) { sp(c).edit().putBoolean("running", v).apply(); }

    // Catatan pengingat yang sudah dikirim, supaya tidak berulang
    public static long lastSessionStart(Context c) { return sp(c).getLong("sessStart", 0); }
    public static int lastSessionStep(Context c) { return sp(c).getInt("sessStep", 0); }
    public static void setSessionStep(Context c, long start, int step) {
        sp(c).edit().putLong("sessStart", start).putInt("sessStep", step).apply();
    }

    public static long dailyDay(Context c) { return sp(c).getLong("dayKey", 0); }
    public static int dailyStep(Context c) { return sp(c).getInt("dayStep", 0); }
    public static void setDailyStep(Context c, long day, int step) {
        sp(c).edit().putLong("dayKey", day).putInt("dayStep", step).apply();
    }
}
