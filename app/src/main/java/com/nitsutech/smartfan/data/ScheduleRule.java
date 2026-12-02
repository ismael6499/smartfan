package com.nitsutech.smartfan.data;

import java.util.Calendar;
import java.util.Locale;
import java.util.UUID;

/**
 * Scheduled ON/OFF rule executed by the phone at a specific clock time.
 */
public class ScheduleRule {

    public static final String ACTION_FAN_ON = "fan_on";
    public static final String ACTION_FAN_OFF = "fan_off";
    public static final String ACTION_LIGHT_ON = "light_on";
    public static final String ACTION_LIGHT_OFF = "light_off";
    public static final String ACTION_ALL_OFF = "all_off";

    public static final int DAYS_ONCE = 0;
    public static final int DAYS_EVERY_DAY = 0b1111111; // 127 (Sun..Sat)
    public static final int DAYS_WEEKDAYS = 0b0111110;  // 62 (Mon..Fri)

    public String id;
    public String deviceId;
    public int hour = 22;
    public int minute = 0;
    public String action = ACTION_FAN_ON;
    /** 0 = keep device's last speed, 1..6 = explicit speed when action is fan_on. */
    public int fanSpeed = 0;
    /** Bitmask indexed by (Calendar.DAY_OF_WEEK - 1): bit 0 = Sun .. bit 6 = Sat. 0 = once. */
    public int daysMask = DAYS_EVERY_DAY;
    public boolean enabled = true;
    public boolean notify = false;

    public ScheduleRule() {
    }

    public static ScheduleRule create(
            String deviceId, int hour, int minute, String action, int fanSpeed, int daysMask, boolean notify) {
        ScheduleRule r = new ScheduleRule();
        r.id = UUID.randomUUID().toString();
        r.deviceId = deviceId;
        r.hour = Math.max(0, Math.min(23, hour));
        r.minute = Math.max(0, Math.min(59, minute));
        r.action = normalizeAction(action);
        r.fanSpeed = Math.max(0, Math.min(6, fanSpeed));
        r.daysMask = daysMask & DAYS_EVERY_DAY;
        r.enabled = true;
        r.notify = notify;
        return r;
    }

    public static String normalizeAction(String raw) {
        if (ACTION_FAN_OFF.equalsIgnoreCase(raw)) return ACTION_FAN_OFF;
        if (ACTION_LIGHT_ON.equalsIgnoreCase(raw)) return ACTION_LIGHT_ON;
        if (ACTION_LIGHT_OFF.equalsIgnoreCase(raw)) return ACTION_LIGHT_OFF;
        if (ACTION_ALL_OFF.equalsIgnoreCase(raw)) return ACTION_ALL_OFF;
        return ACTION_FAN_ON;
    }

    public boolean isDayEnabled(int calendarDayOfWeek) {
        int bit = calendarDayOfWeek - 1;
        if (bit < 0 || bit > 6) {
            return false;
        }
        return (daysMask & (1 << bit)) != 0;
    }

    public boolean isRepeating() {
        return (daysMask & DAYS_EVERY_DAY) != 0;
    }

    public String formatTime() {
        return String.format(Locale.US, "%02d:%02d", hour, minute);
    }

    /**
     * Computes the next trigger epoch millis strictly after {@code nowMs}.
     */
    public long nextTriggerTimeMs(long nowMs) {
        Calendar candidate = Calendar.getInstance();
        candidate.setTimeInMillis(nowMs);
        candidate.set(Calendar.HOUR_OF_DAY, hour);
        candidate.set(Calendar.MINUTE, minute);
        candidate.set(Calendar.SECOND, 0);
        candidate.set(Calendar.MILLISECOND, 0);

        if (!isRepeating()) {
            if (candidate.getTimeInMillis() <= nowMs) {
                candidate.add(Calendar.DAY_OF_YEAR, 1);
            }
            return candidate.getTimeInMillis();
        }

        for (int offset = 0; offset <= 7; offset++) {
            Calendar probe = (Calendar) candidate.clone();
            probe.add(Calendar.DAY_OF_YEAR, offset);
            int dow = probe.get(Calendar.DAY_OF_WEEK);
            if (isDayEnabled(dow) && probe.getTimeInMillis() > nowMs) {
                return probe.getTimeInMillis();
            }
        }
        // Fallback (unreachable when daysMask != 0)
        candidate.add(Calendar.DAY_OF_YEAR, 1);
        return candidate.getTimeInMillis();
    }
}
