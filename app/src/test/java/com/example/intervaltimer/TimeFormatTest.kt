package com.example.intervaltimer

import com.example.intervaltimer.util.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatTest {

    // ---------- formatClock (MM:SS) ----------

    @Test
    fun formatClock_zero() {
        assertEquals("00:00", TimeFormat.formatClock(0))
    }

    @Test
    fun formatClock_underMinute() {
        assertEquals("00:59", TimeFormat.formatClock(59))
    }

    @Test
    fun formatClock_exactMinute() {
        assertEquals("01:00", TimeFormat.formatClock(60))
    }

    @Test
    fun formatClock_minutesAndSeconds() {
        assertEquals("01:05", TimeFormat.formatClock(65))
    }

    @Test
    fun formatClock_nearHour() {
        assertEquals("59:59", TimeFormat.formatClock(3599))
    }

    @Test
    fun formatClock_overHour_rollsToMinutes() {
        assertEquals("60:00", TimeFormat.formatClock(3600))
        assertEquals("61:01", TimeFormat.formatClock(3661))
    }

    @Test
    fun formatClock_negative_coercesToZero() {
        assertEquals("00:00", TimeFormat.formatClock(-5))
    }

    // ---------- formatDuration (中文易读) ----------

    @Test
    fun formatDuration_zero() {
        assertEquals("0秒", TimeFormat.formatDuration(0))
    }

    @Test
    fun formatDuration_onlySeconds() {
        assertEquals("25秒", TimeFormat.formatDuration(25))
    }

    @Test
    fun formatDuration_minutes() {
        assertEquals("1分", TimeFormat.formatDuration(60))
        assertEquals("1分", TimeFormat.formatDuration(65))
        assertEquals("2分", TimeFormat.formatDuration(120))
    }

    @Test
    fun formatDuration_hours() {
        assertEquals("1小时", TimeFormat.formatDuration(3600))
        assertEquals("1小时1分", TimeFormat.formatDuration(3661))
        assertEquals("2小时", TimeFormat.formatDuration(7200))
    }

    @Test
    fun formatDuration_negative_coercesToZero() {
        assertEquals("0秒", TimeFormat.formatDuration(-1))
    }
}