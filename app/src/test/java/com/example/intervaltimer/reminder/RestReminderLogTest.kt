package com.example.intervaltimer.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RestReminderLogTest {

    private fun log(timestamp: Long, id: Long = timestamp): RestReminderLog =
        RestReminderLog(id = id, timestamp = timestamp, event = RestReminderLogEvent.REMINDER_SHOWN)

    @Test
    fun cap_withinLimit_sortedDescending() {
        val input = listOf(log(100), log(300), log(200))
        val result = RestReminderLogPolicy.cap(input)
        assertEquals(listOf(300L, 200L, 100L), result.map { it.timestamp })
    }

    @Test
    fun cap_overLimit_keepsNewestOnly() {
        val input = (1..205L).map { log(it) }
        val result = RestReminderLogPolicy.cap(input, max = 200)
        assertEquals(200, result.size)
        assertEquals(205L, result.first().timestamp)
        assertEquals(6L, result.last().timestamp)
        assertTrue(result.none { it.timestamp <= 5L })
    }

    @Test
    fun cap_sameTimestamp_usesIdDescending() {
        val input = listOf(
            RestReminderLog(id = 1, timestamp = 100, event = RestReminderLogEvent.ACK),
            RestReminderLog(id = 3, timestamp = 100, event = RestReminderLogEvent.SNOOZE),
            RestReminderLog(id = 2, timestamp = 100, event = RestReminderLogEvent.DISMISS),
        )
        val result = RestReminderLogPolicy.cap(input)
        assertEquals(listOf(3L, 2L, 1L), result.map { it.id })
    }

    @Test
    fun cap_emptyList_returnsEmpty() {
        assertTrue(RestReminderLogPolicy.cap(emptyList()).isEmpty())
    }

    @Test
    fun cap_nonPositiveMax_returnsEmpty() {
        assertTrue(RestReminderLogPolicy.cap(listOf(log(1)), max = 0).isEmpty())
        assertTrue(RestReminderLogPolicy.cap(listOf(log(1)), max = -1).isEmpty())
    }

    @Test
    fun cap_isIdempotent() {
        val input = (1..205L).map { log(it) }
        val once = RestReminderLogPolicy.cap(input)
        val twice = RestReminderLogPolicy.cap(once)
        assertEquals(once, twice)
    }

    @Test
    fun groupByMinute_mergesReminderAndDismissInSameMinute() {
        val base = 1_700_000_040_000L // 整分钟
        val input = listOf(
            RestReminderLog(id = 2, timestamp = base + 10_000, event = RestReminderLogEvent.DISMISS),
            RestReminderLog(
                id = 1,
                timestamp = base,
                event = RestReminderLogEvent.REMINDER_SHOWN,
                intensity = RestReminderIntensity.FULL_SCREEN_STRONG,
            ),
        )
        val groups = RestReminderLogPolicy.groupByMinute(input)
        assertEquals(1, groups.size)
        assertEquals(base, groups[0].minuteStart)
        assertEquals(listOf(RestReminderLogEvent.REMINDER_SHOWN, RestReminderLogEvent.DISMISS), groups[0].events)
        assertEquals(RestReminderIntensity.FULL_SCREEN_STRONG, groups[0].intensity)
    }

    @Test
    fun groupByMinute_separatesDifferentMinutes_newestFirst() {
        val base = 1_700_000_040_000L
        val input = listOf(
            RestReminderLog(id = 1, timestamp = base, event = RestReminderLogEvent.REMINDER_SHOWN),
            RestReminderLog(id = 2, timestamp = base + 60_000, event = RestReminderLogEvent.REMINDER_SHOWN),
        )
        val groups = RestReminderLogPolicy.groupByMinute(input)
        assertEquals(2, groups.size)
        assertEquals(base + 60_000, groups[0].minuteStart)
        assertEquals(base, groups[1].minuteStart)
    }

    @Test
    fun groupByMinute_empty_returnsEmpty() {
        assertTrue(RestReminderLogPolicy.groupByMinute(emptyList()).isEmpty())
    }
}
