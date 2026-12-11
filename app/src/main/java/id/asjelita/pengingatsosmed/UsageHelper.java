package id.asjelita.pengingatsosmed;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Menghitung waktu pemakaian aplikasi sosmed hari ini dari data Akses Penggunaan Android. */
public final class UsageHelper {

    /** paket, nama tampilan, dicentang secara bawaan ("1") atau tidak ("0") */
    public static final String[][] KNOWN_APPS = {
            {"com.instagram.android", "Instagram", "1"},
            {"com.zhiliaoapp.musically", "TikTok", "1"},
            {"com.ss.android.ugc.trill", "TikTok", "1"},
            {"com.zhiliaoapp.musically.go", "TikTok Lite", "1"},
            {"com.google.android.youtube", "YouTube", "1"},
            {"com.facebook.katana", "Facebook", "1"},
            {"com.facebook.lite", "Facebook Lite", "1"},
            {"com.instagram.barcelona", "Threads", "1"},
            {"com.twitter.android", "X (Twitter)", "1"},
            {"com.snapchat.android", "Snapchat", "1"},
            {"com.whatsapp", "WhatsApp", "0"},
            {"org.telegram.messenger", "Telegram", "0"},
    };

    /** Jeda maksimum (ms) antar-aplikasi sosmed yang masih dihitung satu sesi. */
    private static final long SESSION_GAP_MS = 90_000L;

    // Kode jenis event UsageEvents (ditulis sebagai angka agar aman di semua versi Android)
    private static final int RESUMED = 1;
    private static final int PAUSED = 2;
    private static final int SCREEN_OFF = 16;
    private static final int KEYGUARD_SHOWN = 17;
    private static final int STOPPED = 23;
    private static final int SHUTDOWN = 26;

    private UsageHelper() {}

    public static class Result {
        public final Map<String, Long> perApp = new LinkedHashMap<>();
        public long totalMs;
        /** Lama sesi sosmed yang sedang berlangsung (0 bila sedang tidak membuka sosmed). */
        public long sessionMs;
        public long sessionStart;
        public String currentPkg;
    }

    public static boolean hasUsagePermission(Context ctx) {
        AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
        int mode;
        if (Build.VERSION.SDK_INT >= 29) {
            mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), ctx.getPackageName());
        } else {
            mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), ctx.getPackageName());
        }
        if (mode == AppOpsManager.MODE_DEFAULT) {
            return ctx.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    public static boolean isInstalled(Context ctx, String pkg) {
        try {
            ctx.getPackageManager().getApplicationInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Aplikasi yang dikenal dan terpasang di HP. */
    public static List<String[]> installedKnownApps(Context ctx) {
        List<String[]> out = new ArrayList<>();
        for (String[] app : KNOWN_APPS) {
            if (isInstalled(ctx, app[0])) out.add(app);
        }
        return out;
    }

    public static String labelFor(String pkg) {
        for (String[] app : KNOWN_APPS) if (app[0].equals(pkg)) return app[1];
        return pkg;
    }

    public static long startOfToday() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static Result computeToday(Context ctx, Set<String> social) {
        Result r = new Result();
        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        long now = System.currentTimeMillis();
        long begin = startOfToday();
        if (usm == null) return r;

        UsageEvents events = usm.queryEvents(begin, now);
        UsageEvents.Event e = new UsageEvents.Event();

        String fg = null;        // aplikasi yang sedang di depan
        long fgStart = 0;
        long streakStart = 0;    // awal sesi sosmed beruntun
        long lastSocialEnd = 0;

        while (events != null && events.hasNextEvent()) {
            events.getNextEvent(e);
            int type = e.getEventType();
            String pkg = e.getPackageName();
            long t = e.getTimeStamp();

            if (type == RESUMED) {
                if (pkg.equals(fg)) continue;
                if (fg != null) {
                    addTime(r, social, fg, t - fgStart);
                    if (social.contains(fg)) lastSocialEnd = t;
                }
                fg = pkg;
                fgStart = t;
                if (social.contains(pkg)) {
                    if (streakStart == 0 || t - lastSocialEnd > SESSION_GAP_MS) streakStart = t;
                }
            } else if (type == PAUSED || type == STOPPED) {
                if (pkg.equals(fg)) {
                    addTime(r, social, fg, t - fgStart);
                    if (social.contains(fg)) lastSocialEnd = t;
                    fg = null;
                }
            } else if (type == SCREEN_OFF || type == KEYGUARD_SHOWN || type == SHUTDOWN) {
                if (fg != null) {
                    addTime(r, social, fg, t - fgStart);
                    if (social.contains(fg)) lastSocialEnd = t;
                    fg = null;
                }
                streakStart = 0; // layar mati = sesi selesai
            }
        }

        if (fg != null) {
            addTime(r, social, fg, now - fgStart);
            r.currentPkg = fg;
            if (social.contains(fg) && streakStart > 0) {
                r.sessionStart = streakStart;
                r.sessionMs = now - streakStart;
            }
        }
        return r;
    }

    private static void addTime(Result r, Set<String> social, String pkg, long ms) {
        if (ms <= 0 || !social.contains(pkg)) return;
        String label = labelFor(pkg);
        Long old = r.perApp.get(label);
        r.perApp.put(label, (old == null ? 0 : old) + ms);
        r.totalMs += ms;
    }

    public static String formatDuration(long ms) {
        long totalMin = ms / 60_000L;
        long h = totalMin / 60;
        long m = totalMin % 60;
        if (h > 0) return h + " jam " + m + " menit";
        return m + " menit";
    }

    public static Set<String> defaultSelection() {
        Set<String> s = new HashSet<>();
        for (String[] app : KNOWN_APPS) if ("1".equals(app[2])) s.add(app[0]);
        return s;
    }
}
