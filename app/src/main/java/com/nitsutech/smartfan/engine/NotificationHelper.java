package com.nitsutech.smartfan.engine;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.nitsutech.smartfan.R;
import com.nitsutech.smartfan.data.FanDevice;
import com.nitsutech.smartfan.data.ScheduleRule;
import com.nitsutech.smartfan.receiver.SmartFanCommandReceiver;
import com.nitsutech.smartfan.ui.MainActivity;

/**
 * Optional local notifications for 1-minute fan restart and scheduled ON/OFF execution.
 * Disabled by default; only posts when enabled in settings or per-schedule.
 */
public final class NotificationHelper {

    public static final String CHANNEL_RESTART = "smartfan_restart";
    public static final String CHANNEL_SCHEDULE = "smartfan_schedule";

    private NotificationHelper() {
    }

    public static boolean hasNotificationPermission(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public static void ensureChannels(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel restartCh = new NotificationChannel(
                CHANNEL_RESTART,
                context.getString(R.string.notif_channel_restart),
                NotificationManager.IMPORTANCE_LOW);
        restartCh.setSound(null, null);
        nm.createNotificationChannel(restartCh);

        NotificationChannel schedCh = new NotificationChannel(
                CHANNEL_SCHEDULE,
                context.getString(R.string.notif_channel_schedule),
                NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(schedCh);
    }

    public static void showRestarting(Context context, FanDevice device) {
        if (!hasNotificationPermission(context)) {
            return;
        }
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }

        Intent openIntent = new Intent(context, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(
                context, 2001, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent cancelIntent = new Intent(context, SmartFanCommandReceiver.class);
        cancelIntent.setAction(CommandDispatcher.ACTION_COMMAND);
        cancelIntent.putExtra(CommandDispatcher.EXTRA_DEVICE, device.id);
        cancelIntent.putExtra(CommandDispatcher.EXTRA_ACTION, CommandDispatcher.CMD_FAN_RESTART_CANCEL);
        PendingIntent cancelPi = PendingIntent.getBroadcast(
                context, 2002 + Math.abs(device.id.hashCode() % 1000),
                cancelIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_RESTART)
                .setSmallIcon(R.drawable.ic_fan_blades)
                .setContentTitle(context.getString(R.string.notif_restart_title, device.name))
                .setContentText(context.getString(R.string.notif_restart_body, device.restartTargetSpeed))
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(0, context.getString(R.string.cancel), cancelPi);

        nm.notify(restartNotificationId(device.id), b.build());
    }

    public static void showRestartCompleted(Context context, FanDevice device) {
        if (!hasNotificationPermission(context)) {
            return;
        }
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        Intent openIntent = new Intent(context, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(
                context, 2001, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_RESTART)
                .setSmallIcon(R.drawable.ic_fan_blades)
                .setContentTitle(context.getString(R.string.notif_restart_done_title, device.name))
                .setContentText(context.getString(R.string.notif_restart_done_body, device.speed))
                .setContentIntent(openPi)
                .setAutoCancel(true);

        nm.notify(restartNotificationId(device.id), b.build());
    }

    public static void cancelRestartNotification(Context context, String deviceId) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && deviceId != null) {
            nm.cancel(restartNotificationId(deviceId));
        }
    }

    public static void showScheduleExecuted(Context context, FanDevice device, ScheduleRule rule, String actionLabel) {
        if (!hasNotificationPermission(context)) {
            return;
        }
        ensureChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }

        Intent openIntent = new Intent(context, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(
                context, 2001, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_SCHEDULE)
                .setSmallIcon(R.drawable.ic_timer)
                .setContentTitle(context.getString(R.string.notif_schedule_title, device.name))
                .setContentText(context.getString(R.string.notif_schedule_body, actionLabel, rule.formatTime()))
                .setContentIntent(openPi)
                .setAutoCancel(true);

        int id = 30000 + Math.abs((rule.id == null ? "" : rule.id).hashCode() % 10000);
        nm.notify(id, b.build());
    }

    private static int restartNotificationId(String deviceId) {
        return 10000 + Math.abs((deviceId == null ? "" : deviceId).hashCode() % 10000);
    }
}
