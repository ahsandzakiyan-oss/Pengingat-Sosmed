package id.asjelita.pengingatsosmed;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Menyalakan kembali pemantauan setelah HP dinyalakan ulang atau aplikasi diperbarui. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Prefs.running(context) && UsageHelper.hasUsagePermission(context)) {
            try {
                context.startForegroundService(new Intent(context, MonitorService.class));
            } catch (Exception ignored) {
                // Bila sistem menolak, pemantauan akan aktif lagi saat aplikasi dibuka.
            }
        }
    }
}
