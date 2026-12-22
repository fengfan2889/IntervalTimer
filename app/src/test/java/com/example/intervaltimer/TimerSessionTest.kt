package com.example.intervaltimer

import com.example.intervaltimer.data.RunMode
import com.example.intervaltimer.data.TimerSegment
import com.example.intervaltimer.data.TimerSession
import com.example.intervaltimer.data.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerSessionTest {

    private val segments = listOf(
        TimerSegment(id = 1, label = "工作", durationSeconds = 25 * 60),
        TimerSegment(id = 2, label = "休息", durationSeconds = 5 * 60),
        TimerSegment(id = 3, label = "工作", durationSeconds = 25 * 60),
    )

    // ---------- currentSegment ----------

    @Test
    fun currentSegment_validIndex() {
        val s = TimerSession(id = 1, mode = RunMode.PRESET, segments = segments, currentIndex = 1)
        assertEquals("休息", s.currentSegment?.label)
    }

    @Test
    fun currentSegment_outOfRange_isNull() {
        val s = TimerSession(id = 1, mode = RunMode.PRESET, segments = segments, currentIndex = 99)
        assertNull(s.currentSegment)
    }

    @Test
    fun currentSegment_emptySegments_isNull() {
        val s = TimerSession(id = 1, mode = RunMode.PRESET, segments = emptyList())
        assertNull(s.currentSegment)
    }

    // ---------- isLastSegment ----------

    @Test
    fun isLastSegment_middle_false() {
        val s = TimerSession(id = 1, mode = RunMode.PRESET, segments = segments, currentIndex = 1)
        assertFalse(s.isLastSegment)
    }

    @Test
    fun isLastSegment_last_true() {
        val s = TimerSession(id = 1, mode = RunMode.PRESET, segments = segments, currentIndex = 2)
        assertTrue(s.isLastSegment)
    }

    // ---------- remainingSeconds ----------

    @Test
    fun remainingSeconds_running_returnsSeconds() {
        // 单调时钟：结束时刻 104s，当前 100s → 剩余 4 秒
        val s = TimerSession(
            id = 1, mode = RunMode.PRESET, segments = segments, currentIndex = 0,
            status = TimerStatus.RUNNING,
            segmentEndAtElapsed = 104_000L, // ms
        )
        assertEquals(4L, s.remainingSeconds(100_000L))
    }

    @Test
    fun remainingSeconds_running_exactEnd_zero() {
        val s = TimerSession(
            id = 1, mode = RunMode.PRESET, segments = segments, currentIndex = 0,
            status = TimerStatus.RUNNING,
            segmentEndAtElapsed = 100_000L,
        )
        assertEquals(0L, s.remainingSeconds(100_000L))
    }

    @Test
    fun remainingSeconds_running_overdue_clampsZero() {
        val s = TimerSession(
            id = 1, mode = RunMode.PRESET, segments = segments, currentIndex = 0,
            status = TimerStatus.RUNNING,
            segmentEndAtElapsed = 90_000L,
        )
        assertEquals(0L, s.remainingSeconds(100_000L))
    }

    @Test
    fun remainingSeconds_paused_returnsPausedRemaining() {
        val s = TimerSession(
            id = 1, mode = RunMode.PRESET, segments = segments, currentIndex = 0,
            status = TimerStatus.PAUSED,
            segmentEndAtElapsed = null,
            pausedRemainingSeconds = 7L,
        )
        assertEquals(7L, s.remainingSeconds(anything()))
    }

    @Test
    fun remainingSeconds_paused_legacyWithoutRemaining_fallsBackToFullDuration() {
        // 旧版本持久化没有 pausedRemainingSeconds：退化为整段时长
        val s = TimerSession(
            id = 1, mode = RunMode.PRESET, segments = segments, currentIndex = 0,
            status = TimerStatus.PAUSED,
            segmentEndAtElapsed = null,
            pausedRemainingSeconds = null,
        )
        assertEquals(25 * 60L, s.remainingSeconds(anything()))
    }

    @Test
    fun remainingSeconds_notStarted_fallsBackToFullDuration() {
        val s = TimerSession(
            id = 1, mode = RunMode.PRESET, segments = segments, currentIndex = 1,
            status = TimerStatus.IDLE,
        )
        assertEquals(5 * 60L, s.remainingSeconds(anything()))
    }

    @Test
    fun remainingSeconds_emptySegments_zero() {
        val s = TimerSession(id = 1, mode = RunMode.MANUAL, segments = emptyList(), status = TimerStatus.IDLE)
        assertEquals(0L, s.remainingSeconds(anything()))
    }

    // ---------- formatSeconds ----------

    @Test
    fun formatSeconds_basic() {
        assertEquals("00:00", TimerSession.formatSeconds(0))
        assertEquals("01:05", TimerSession.formatSeconds(65))
        assertEquals("61:01", TimerSession.formatSeconds(3661))
        assertEquals("00:00", TimerSession.formatSeconds(-3))
    }

    private fun anything(): Long = 0L // 说明：暂停/未启动分支不读取该参数
}