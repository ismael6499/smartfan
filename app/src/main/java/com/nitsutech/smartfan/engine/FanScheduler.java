package com.nitsutech.smartfan.engine;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import com.nitsutech.smartfan.data.ScheduleRule;
import com.nitsutech.smartfan.data.SmartFanPrefs;
import com.nitsutech.smartfan.receiver.SmartFanAlarmReceiver;

import java.util.List;

/**
 * Manages AlarmManager exact alarms for 1-minute fan restarts and recurring/one-shot schedules.
 */
public final class FanScheduler {

    public static final long RESTART_DURATION_MS = 60_000L;

    public static final String ACTION_RESTART_RESUME = "com.nitsutech.smartfan.ALARM_RESTART_RESUME";
    public static final String ACTION_SCHEDULE_TRIGGER = "com.nitsutech.smartfan.ALARM_SCHEDULE_TRIGGER";
    public static final String ACTION_TIMER_TRIGGER = "com.nitsutech.smartfan.ALARM_TIMER_TRIGGER";

    public static final String EXTRA_DEVICE_ID = "device_id";
    public static final String EXTRA_SCHEDULE_ID = "schedule_id";

    private static final int TIMER_REQUEST_CODE = 77001;

    private FanScheduler() {
    }

    public static boolean canScheduleExactAlarms(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    public static Intent buildExactAlarmSettingsIntent(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + context.getPackageName()));
        }
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + context.getPackageName()));
    }

    public static void scheduleRestartResume(Context context, String deviceId, long triggerAtMs) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null || deviceId == null) {
            return;
        }
        PendingIntent pi = buildRestartPendingIntent(context, deviceId);
        setAlarm(am, triggerAtMs, pi);
    }

    public static void cancelRestartResume(Context context, String deviceId) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null || deviceId == null) {
            return;
        }
        PendingIntent pi = buildRestartPendingIntent(context, deviceId);
        am.cancel(pi);
        pi.cancel();
    }

    public static void scheduleRule(Context context, ScheduleRule rule) {
        if (rule == null || rule.id == null) {
            return;
        }
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        if (!rule.enabled) {
            cancelScheduleAlarm(context, rule.id);
            return;
        }
        long triggerAtMs = rule.nextTriggerTimeMs(System.currentTimeMillis());
        PendingIntent pi = buildSchedulePendingIntent(context, rule.id);
        setAlarm(am, triggerAtMs, pi);
    }

    public static void cancelScheduleAlarm(Context context, String scheduleId) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null || scheduleId == null) {
            return;
        }
        PendingIntent pi = buildSchedulePendingIntent(context, scheduleId);
        am.cancel(pi);
        pi.cancel();
    }

    public static void scheduleTimer(Context context, long triggerAtMs) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        PendingIntent pi = buildTimerPendingIntent(context);
        setAlarm(am, triggerAtMs, pi);
    }

    public static void cancelTimer(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = buildTimerPendingIntent(context);
        if (am != null) {
            am.cancel(pi);
        }
        pi.cancel();
    }

    public static void rescheduleAllSchedules(Context context) {
        SmartFanPrefs prefs = new SmartFanPrefs(context);
        List<ScheduleRule> list = prefs.getSchedules();
        for (ScheduleRule rule : list) {
            scheduleRule(context, rule);
        }
    }

    private static void setAlarm(AlarmManager am, long triggerAtMs, PendingIntent pi) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            }
        } catch (SecurityException se) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
        }
    }

    private static PendingIntent buildTimerPendingIntent(Context context) {
        Intent i = new Intent(context, SmartFanAlarmReceiver.class);
        i.setAction(ACTION_TIMER_TRIGGER);
        return PendingIntent.getBroadcast(
                context, TIMER_REQUEST_CODE, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent buildRestartPendingIntent(Context context, String deviceId) {
        Intent i = new Intent(context, SmartFanAlarmReceiver.class);
        i.setAction(ACTION_RESTART_RESUME);
        i.setData(Uri.parse("smartfan://restart/" + deviceId));
        i.putExtra(EXTRA_DEVICE_ID, deviceId);
        int reqCode = ("restart_" + deviceId).hashCode();
        return PendingIntent.getBroadcast(
                context, reqCode, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent buildSchedulePendingIntent(Context context, String scheduleId) {
        Intent i = new Intent(context, SmartFanAlarmReceiver.class);
        i.setAction(ACTION_SCHEDULE_TRIGGER);
        i.setData(Uri.parse("smartfan://schedule/" + scheduleId));
        i.putExtra(EXTRA_SCHEDULE_ID, scheduleId);
        int reqCode = ("schedule_" + scheduleId).hashCode();
        return PendingIntent.getBroadcast(
                context, reqCode, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
