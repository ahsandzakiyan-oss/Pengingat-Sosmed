package id.asjelita.pengingatsosmed;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int TEAL = Color.parseColor("#0F766E");
    private static final int INK = Color.parseColor("#1F2933");
    private static final int MUTED = Color.parseColor("#5F6B76");
    private static final int[] INTERVALS = {10, 15, 20, 30, 45, 60};
    private static final int[] LIMITS = {30, 45, 60, 90, 120, 180, 240};

    private LinearLayout root;
    private TextView totalText, sessionText, breakdownText;
    private LinearLayout permissionBox;
    private Button toggleButton;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 15_000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MonitorService.createChannels(this);
        buildUi();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Bila izin baru saja diberikan dan pemantauan belum jalan, nyalakan otomatis.
        if (UsageHelper.hasUsagePermission(this) && !Prefs.running(this)
                && !getSharedPreferences("pengaturan", MODE_PRIVATE).getBoolean("pernahDimatikan", false)) {
            startMonitoring();
        }
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresher);
        super.onPause();
    }

    // ---------- Tampilan ----------

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(20));
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        c.setLayoutParams(lp);
        root.addView(c);
        return c;
    }

    private Button button(String label, boolean primary) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        if (primary) {
            bg.setColor(TEAL);
            b.setTextColor(Color.WHITE);
        } else {
            bg.setColor(Color.parseColor("#E6F2F1"));
            b.setTextColor(TEAL);
        }
        b.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        lp.topMargin = dp(12);
        b.setLayoutParams(lp);
        return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#F1F4F3"));
        scroll.setFitsSystemWindows(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(28), dp(16), dp(28));
        scroll.addView(root);

        root.addView(text("Pengingat Sosmed", 28, INK, true));
        TextView sub = text("Hitung waktu di sosmed & dapat pengingat istirahat", 15, MUTED, false);
        sub.setPadding(0, dp(4), 0, dp(18));
        root.addView(sub);

        // Ringkasan hari ini
        LinearLayout today = card();
        today.addView(text("HARI INI", 13, TEAL, true));
        totalText = text("–", 34, INK, true);
        totalText.setPadding(0, dp(6), 0, 0);
        today.addView(totalText);
        sessionText = text("", 15, MUTED, false);
        today.addView(sessionText);
        breakdownText = text("", 15, INK, false);
        breakdownText.setPadding(0, dp(10), 0, 0);
        breakdownText.setLineSpacing(dp(3), 1f);
        today.addView(breakdownText);

        // Izin
        permissionBox = card();
        permissionBox.addView(text("Langkah 1: beri izin", 18, INK, true));
        TextView pInfo = text("Aplikasi perlu izin \"Akses penggunaan\" untuk tahu berapa lama "
                + "sosmed dibuka. Di layar berikutnya pilih Pengingat Sosmed lalu aktifkan.\n\n"
                + "Kalau tombolnya abu-abu (setelan dibatasi): buka Info aplikasi → titik tiga "
                + "di kanan atas → Izinkan setelan terbatas, lalu coba lagi.", 15, MUTED, false);
        pInfo.setPadding(0, dp(6), 0, 0);
        permissionBox.addView(pInfo);
        Button grant = button("Beri izin Akses Penggunaan", true);
        grant.setOnClickListener(v -> openUsageSettings());
        permissionBox.addView(grant);
        Button info = button("Buka Info aplikasi", false);
        info.setOnClickListener(v -> openAppInfo());
        permissionBox.addView(info);

        // Pengaturan pengingat
        LinearLayout settings = card();
        settings.addView(text("Pengingat", 18, INK, true));
        settings.addView(label("Ingatkan setiap … nonstop di sosmed"));
        settings.addView(spinner(INTERVALS, Prefs.intervalMin(this), v -> Prefs.setIntervalMin(this, v)));
        settings.addView(label("Batas total sosmed per hari"));
        settings.addView(spinner(LIMITS, Prefs.dailyLimitMin(this), v -> Prefs.setDailyLimitMin(this, v)));
        toggleButton = button("", true);
        toggleButton.setOnClickListener(v -> {
            if (Prefs.running(this)) stopMonitoring(); else startMonitoring();
            refresh();
        });
        settings.addView(toggleButton);

        // Pilih aplikasi
        LinearLayout apps = card();
        apps.addView(text("Aplikasi yang dihitung", 18, INK, true));
        List<String[]> installed = UsageHelper.installedKnownApps(this);
        Set<String> selected = Prefs.selectedApps(this);
        if (installed.isEmpty()) {
            apps.addView(label("Belum ada aplikasi sosmed yang dikenali di HP ini."));
        }
        for (String[] app : installed) {
            CheckBox cb = new CheckBox(this);
            cb.setText(app[1]);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            cb.setTextColor(INK);
            cb.setChecked(selected.contains(app[0]));
            cb.setPadding(dp(4), dp(8), 0, dp(8));
            final String pkg = app[0];
            cb.setOnCheckedChangeListener((btn, checked) -> {
                Set<String> s = Prefs.selectedApps(this);
                if (checked) s.add(pkg); else s.remove(pkg);
                Prefs.setSelectedApps(this, s);
                refresh();
            });
            apps.addView(cb);
        }

        // Tips baterai Samsung
        LinearLayout tips = card();
        tips.addView(text("Supaya tidak dimatikan HP Samsung", 18, INK, true));
        TextView t = text("Info aplikasi → Baterai → pilih \"Tidak dibatasi\". "
                + "Pemantauan tetap jalan di latar dan tampil sebagai notifikasi kecil.", 15, MUTED, false);
        t.setPadding(0, dp(6), 0, 0);
        tips.addView(t);
        Button bat = button("Buka pengaturan baterai aplikasi", false);
        bat.setOnClickListener(v -> openAppInfo());
        tips.addView(bat);

        setContentView(scroll);
    }

    private TextView label(String s) {
        TextView l = text(s, 15, MUTED, false);
        l.setPadding(0, dp(14), 0, dp(4));
        return l;
    }

    private interface IntSetter { void set(int v); }

    private Spinner spinner(int[] values, int current, IntSetter setter) {
        Spinner sp = new Spinner(this);
        String[] labels = new String[values.length];
        int sel = 0;
        for (int i = 0; i < values.length; i++) {
            labels[i] = UsageHelper.formatDuration(values[i] * 60_000L);
            if (values[i] == current) sel = i;
        }
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        sp.setSelection(sel);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                setter.set(values[position]);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        return sp;
    }

    // ---------- Logika ----------

    private void refresh() {
        boolean perm = UsageHelper.hasUsagePermission(this);
        permissionBox.setVisibility(perm ? View.GONE : View.VISIBLE);
        toggleButton.setText(Prefs.running(this) ? "Hentikan pemantauan" : "Mulai pemantauan");

        if (!perm) {
            totalText.setText("–");
            sessionText.setText("Beri izin dulu supaya waktu bisa dihitung.");
            breakdownText.setText("");
            return;
        }
        UsageHelper.Result r = UsageHelper.computeToday(this, Prefs.selectedApps(this));
        totalText.setText(UsageHelper.formatDuration(r.totalMs));
        long limit = Prefs.dailyLimitMin(this) * 60_000L;
        String status = r.totalMs >= limit
                ? "Sudah melewati batas harian (" + UsageHelper.formatDuration(limit) + ")"
                : "Sisa " + UsageHelper.formatDuration(limit - r.totalMs) + " dari batas harian";
        if (!Prefs.running(this)) status += "\nPemantauan sedang mati — pengingat tidak akan muncul.";
        sessionText.setText(status);

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Long> en : r.perApp.entrySet()) {
            if (en.getValue() < 60_000L) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append("• ").append(en.getKey()).append(": ").append(UsageHelper.formatDuration(en.getValue()));
        }
        breakdownText.setText(sb.length() == 0 ? "Belum ada pemakaian sosmed hari ini." : sb.toString());
    }

    private void startMonitoring() {
        if (!UsageHelper.hasUsagePermission(this)) {
            openUsageSettings();
            return;
        }
        Prefs.setRunning(this, true);
        getSharedPreferences("pengaturan", MODE_PRIVATE).edit().putBoolean("pernahDimatikan", false).apply();
        startForegroundService(new Intent(this, MonitorService.class));
    }

    private void stopMonitoring() {
        Prefs.setRunning(this, false);
        getSharedPreferences("pengaturan", MODE_PRIVATE).edit().putBoolean("pernahDimatikan", true).apply();
        stopService(new Intent(this, MonitorService.class));
    }

    private void openUsageSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        }
    }

    private void openAppInfo() {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        i.setData(Uri.parse("package:" + getPackageName()));
        startActivity(i);
    }
}
