package com.nitsutech.smartfan.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

import com.nitsutech.smartfan.engine.CommandDispatcher;
import com.nitsutech.smartfan.engine.FanScheduler;

/**
 * Handles exact AlarmManager callbacks for 1-minute fan restart completion and scheduled rules.
 * Holds a short partial WakeLock so BLE advertising completes reliably even with the screen off.
 */
public class SmartFanAlarmReceiver extends BroadcastReceiver {

    private static final long WAKE_LOCK_TIMEOUT_MS = 6000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        String action = intent.getAction();
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wl = pm != null
                ? pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SmartFan:AlarmWakeLock")
                : null;
        if (wl != null) {
            wl.acquire(WAKE_LOCK_TIMEOUT_MS);
        }

        if (FanScheduler.ACTION_RESTART_RESUME.equals(action)) {
            String deviceId = intent.getStringExtra(FanScheduler.EXTRA_DEVICE_ID);
            CommandDispatcher.completeFanRestart(context, deviceId);
        } else if (FanScheduler.ACTION_SCHEDULE_TRIGGER.equals(action)) {
            String scheduleId = intent.getStringExtra(FanScheduler.EXTRA_SCHEDULE_ID);
            CommandDispatcher.executeScheduledRule(context, scheduleId);
        } else if (FanScheduler.ACTION_TIMER_TRIGGER.equals(action)) {
            CommandDispatcher.executeTimerTrigger(context);
        }
    }
}
