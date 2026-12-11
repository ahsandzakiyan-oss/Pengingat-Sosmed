package id.asjelita.pengingatsosmed;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/** Layanan latar depan: cek pemakaian sosmed tiap 30 detik dan kirim pengingat. */
public class MonitorService extends Service {

    private static final String CH_STATUS = "status";
    private static final String CH_ALERT = "pengingat";
    private static final int ID_STATUS = 1;
    private static final int ID_ALERT = 2;
    private static final long TICK_MS = 30_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                check();
            } catch (Exception ignored) {
                // jangan sampai layanan berhenti karena satu kali gagal membaca data
            }
            handler.postDelayed(this, TICK_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createChannels(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = statusNotification("Memantau pemakaian sosmed…", null);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID_STATUS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(ID_STATUS, n);
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void check() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!UsageHelper.hasUsagePermission(this)) {
            nm.notify(ID_STATUS, statusNotification("Izin Akses Penggunaan belum diberikan",
                    "Buka aplikasi untuk memberi izin."));
            return;
        }
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) return; // layar mati, hemat baterai

        UsageHelper.Result r = UsageHelper.computeToday(this, Prefs.selectedApps(this));

        String title = "Sosmed hari ini: " + UsageHelper.formatDuration(r.totalMs);
        String text = r.sessionMs > 0
                ? "Sesi sekarang: " + UsageHelper.formatDuration(r.sessionMs)
                + " (" + UsageHelper.labelFor(r.currentPkg) + ")"
                : "Batas harian: " + UsageHelper.formatDuration(Prefs.dailyLimitMin(this) * 60_000L);
        nm.notify(ID_STATUS, statusNotification(title, text));

        long intervalMs = Prefs.intervalMin(this) * 60_000L;
        long limitMs = Prefs.dailyLimitMin(this) * 60_000L;

        // 1) Pengingat sesi nonstop
        if (r.sessionMs > 0) {
            int step = (int) (r.sessionMs / intervalMs);
            int lastStep = Prefs.lastSessionStart(this) == r.sessionStart ? Prefs.lastSessionStep(this) : 0;
            if (step >= 1 && step > lastStep) {
                Prefs.setSessionStep(this, r.sessionStart, step);
                alert("Sudah " + UsageHelper.formatDuration(step * intervalMs) + " nonstop di sosmed",
                        "Waktunya istirahat sebentar: letakkan HP, minum air, regangkan badan. "
                                + "Total hari ini " + UsageHelper.formatDuration(r.totalMs) + ".");
                return;
            }
        }

        // 2) Pengingat batas harian (lalu diulang tiap interval setelah lewat batas)
        if (r.totalMs >= limitMs && r.sessionMs > 0) {
            long day = UsageHelper.startOfToday();
            int step = 1 + (int) ((r.totalMs - limitMs) / intervalMs);
            int lastStep = Prefs.dailyDay(this) == day ? Prefs.dailyStep(this) : 0;
            if (step > lastStep) {
                Prefs.setDailyStep(this, day, step);
                alert("Batas harian sosmed terlewati",
                        "Hari ini sudah " + UsageHelper.formatDuration(r.totalMs)
                                + " (batas " + UsageHelper.formatDuration(limitMs) + "). Cukup dulu ya.");
            }
        }
    }

    private PendingIntent openApp() {
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification statusNotification(String title, String text) {
        Notification.Builder b = new Notification.Builder(this, CH_STATUS)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(openApp());
        if (text != null) b.setContentText(text);
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b.build();
    }

    private void alert(String title, String text) {
        Notification n = new Notification.Builder(this, CH_ALERT)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openApp())
                .build();
        getSystemService(NotificationManager.class).notify(ID_ALERT, n);
    }

    static void createChannels(Context ctx) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        NotificationChannel status = new NotificationChannel(CH_STATUS,
                "Status pemantauan", NotificationManager.IMPORTANCE_LOW);
        status.setShowBadge(false);
        NotificationChannel alert = new NotificationChannel(CH_ALERT,
                "Pengingat istirahat", NotificationManager.IMPORTANCE_HIGH);
        alert.enableVibration(true);
        alert.setVibrationPattern(new long[]{0, 400, 200, 400});
        nm.createNotificationChannel(status);
        nm.createNotificationChannel(alert);
    }
}
