package com.nitsutech.smartfan.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;

public class ScheduleRuleTest {

    @Test
    public void testNextTriggerOnceSameDayAndNextDay() {
        Calendar now = Calendar.getInstance();
        now.set(2026, Calendar.DECEMBER, 2, 10, 0, 0);
        now.set(Calendar.MILLISECOND, 0);

        ScheduleRule laterToday = ScheduleRule.create(
                "dev1", 10, 30, ScheduleRule.ACTION_FAN_ON, 4, ScheduleRule.DAYS_ONCE, false);
        long t1 = laterToday.nextTriggerTimeMs(now.getTimeInMillis());
        Calendar c1 = Calendar.getInstance();
        c1.setTimeInMillis(t1);
        assertEquals(2, c1.get(Calendar.DAY_OF_MONTH));
        assertEquals(10, c1.get(Calendar.HOUR_OF_DAY));
        assertEquals(30, c1.get(Calendar.MINUTE));

        ScheduleRule earlierToday = ScheduleRule.create(
                "dev1", 9, 15, ScheduleRule.ACTION_FAN_OFF, 0, ScheduleRule.DAYS_ONCE, false);
        long t2 = earlierToday.nextTriggerTimeMs(now.getTimeInMillis());
        Calendar c2 = Calendar.getInstance();
        c2.setTimeInMillis(t2);
        assertEquals(3, c2.get(Calendar.DAY_OF_MONTH));
        assertEquals(9, c2.get(Calendar.HOUR_OF_DAY));
        assertEquals(15, c2.get(Calendar.MINUTE));
    }

    @Test
    public void testNextTriggerWeekdaysSkipsWeekend() {
        // 2026-12-04 is Friday; 20:00 should roll forward to Monday 2026-12-07
        Calendar fridayNight = Calendar.getInstance();
        fridayNight.set(2026, Calendar.DECEMBER, 4, 21, 0, 0);
        fridayNight.set(Calendar.MILLISECOND, 0);

        ScheduleRule weekdays = ScheduleRule.create(
                "dev1", 8, 0, ScheduleRule.ACTION_FAN_ON, 0, ScheduleRule.DAYS_WEEKDAYS, false);
        long nextMs = weekdays.nextTriggerTimeMs(fridayNight.getTimeInMillis());
        Calendar next = Calendar.getInstance();
        next.setTimeInMillis(nextMs);

        assertEquals(Calendar.MONDAY, next.get(Calendar.DAY_OF_WEEK));
        assertEquals(7, next.get(Calendar.DAY_OF_MONTH));
        assertEquals(8, next.get(Calendar.HOUR_OF_DAY));
        assertEquals(0, next.get(Calendar.MINUTE));
        assertTrue(weekdays.isRepeating());
        assertFalse(weekdays.isDayEnabled(Calendar.SATURDAY));
        assertFalse(weekdays.isDayEnabled(Calendar.SUNDAY));
    }
}
