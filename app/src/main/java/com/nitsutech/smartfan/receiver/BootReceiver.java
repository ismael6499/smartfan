package com.nitsutech.smartfan.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.nitsutech.smartfan.data.FanDevice;
import com.nitsutech.smartfan.data.SmartFanPrefs;
import com.nitsutech.smartfan.engine.CommandDispatcher;
import com.nitsutech.smartfan.engine.FanScheduler;

import java.util.List;

/**
 * Re-registers scheduled alarms and recovers pending restart state after device reboot or time change.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        SmartFanPrefs prefs = new SmartFanPrefs(context);
        long now = System.currentTimeMillis();
        List<FanDevice> devices = prefs.getDevices();
        boolean updated = false;
        for (FanDevice d : devices) {
            if (d.restarting) {
                if (d.restartResumeAtMs > now) {
                    FanScheduler.scheduleRestartResume(context, d.id, d.restartResumeAtMs);
                } else if (now - d.restartResumeAtMs <= 120_000L) {
                    CommandDispatcher.completeFanRestart(context, d.id);
                } else {
                    d.restarting = false;
                    d.restartResumeAtMs = 0L;
                    updated = true;
                }
            }
        }
        if (updated) {
            prefs.saveDevices(devices);
        }
        FanScheduler.rescheduleAllSchedules(context);

        long timerEndAtMs = prefs.getTimerEndAtMs();
        if (timerEndAtMs > now) {
            FanScheduler.scheduleTimer(context, timerEndAtMs);
        } else if (timerEndAtMs > 0L) {
            prefs.clearTimer();
        }
    }
}
