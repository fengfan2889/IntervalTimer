package com.example.intervaltimer.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RestReminderLogicTest {

    @Test
    fun isInWindow_crossMidnight_insideLateNight() {
        assertTrue(RestReminderLogic.isInWindow(23 * 60, 23 * 60, 6 * 60))
        assertTrue(RestReminderLogic.isInWindow(23 * 60 + 30, 23 * 60, 6 * 60))
        assertTrue(RestReminderLogic.isInWindow(0, 23 * 60, 6 * 60))
        assertTrue(RestReminderLogic.isInWindow(5 * 60 + 59, 23 * 60, 6 * 60))
    }

    @Test
    fun isInWindow_crossMidnight_outsideWindow() {
        assertFalse(RestReminderLogic.isInWindow(6 * 60, 23 * 60, 6 * 60))
        assertFalse(RestReminderLogic.isInWindow(12 * 60, 23 * 60, 6 * 60))
        assertFalse(RestReminderLogic.isInWindow(22 * 60 + 59, 23 * 60, 6 * 60))
    }

    @Test
    fun isInWindow_normalWindow() {
        assertTrue(RestReminderLogic.isInWindow(9 * 60, 8 * 60, 18 * 60))
        assertFalse(RestReminderLogic.isInWindow(7 * 60, 8 * 60, 18 * 60))
        assertFalse(RestReminderLogic.isInWindow(18 * 60, 8 * 60, 18 * 60))
    }

    @Test
    fun nextTrigger_insideWindow_returnsNextFixedBeat() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 31, 23, 2, 10)
            set(Calendar.MILLISECOND, 0)
        }
        val next = RestReminderLogic.nextTriggerEpochMillis(
            nowMillis = cal.timeInMillis,
            startMinute = 23 * 60,
            endMinute = 6 * 60,
            intervalMinutes = 5,
        )
        val expected = Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 31, 23, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expected, next)
    }

    @Test
    fun nextTrigger_outsideWindow_returnsNextStart() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 31, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val next = RestReminderLogic.nextTriggerEpochMillis(
            nowMillis = cal.timeInMillis,
            startMinute = 23 * 60,
            endMinute = 6 * 60,
            intervalMinutes = 5,
        )
        val expected = Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 31, 23, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expected, next)
    }

    @Test
    fun windowEnd_crossMidnight_fromLateNight_isNextMorning() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 31, 23, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val end = RestReminderLogic.windowEndEpochMillis(cal.timeInMillis, 23 * 60, 6 * 60)
        val expected = Calendar.getInstance().apply {
            set(2026, Calendar.SEPTEMBER, 1, 6, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expected, end)
    }

    @Test
    fun formatMinutesOfDay_formats() {
        assertEquals("23:00", RestReminderLogic.formatMinutesOfDay(23 * 60))
        assertEquals("06:05", RestReminderLogic.formatMinutesOfDay(6 * 60 + 5))
    }
}
