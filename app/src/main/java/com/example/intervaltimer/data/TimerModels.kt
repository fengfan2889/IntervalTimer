package com.example.intervaltimer.data

import java.util.concurrent.TimeUnit

/**
 * 单个倒计时段。
 *
 * @property id 段唯一标识
 * @property label 段名（如"工作"、"休息"）
 * @property durationSeconds 本段时长（秒）
 */
data class TimerSegment(
    val id: Long,
    val label: String,
    val durationSeconds: Long,
)

/**
 * 运行模式。
 */
enum class RunMode {
    /** 预设时长序列（如 25/5/25/10，按序运行） */
    PRESET,

    /** 逐段手动设置（每段结束后手动设定下一段时长） */
    MANUAL,
}

/**
 * 一次倒计时会话的当前状态（状态机）。
 */
enum class TimerStatus {
    /** 空闲/未启动 */
    IDLE,

    /** 某一段正在倒计时 */
    RUNNING,

    /** 段已归零，等待用户确认后进入下一段 */
    SEGMENT_END,

    /** 暂停 */
    PAUSED,

    /** 全部段完成 */
    FINISHED,

    /** 已取消 */
    CANCELLED,
}

/**
 * 一次倒计时会话。
 *
 * @property id 会话唯一标识
 * @property mode 运行模式
 * @property segments 预设模式下的完整段序列；逐段模式下为已配置/已完成的段记录
 * @property currentIndex 当前段下标（0-based）
 * @property status 当前状态
 * @property segmentStartedAtElapsed 当前段开始的单调时钟（SystemClock.elapsedRealtime）时刻
 * @property segmentEndAtElapsed 当前段的绝对结束时刻（单调时钟）；为空表示尚未启动/暂停中
 * @property pausedRemainingSeconds 暂停瞬间记录的当前段剩余秒数；非暂停态为 null
 */
data class TimerSession(
    val id: Long,
    val mode: RunMode,
    val segments: List<TimerSegment> = emptyList(),
    val currentIndex: Int = 0,
    val status: TimerStatus = TimerStatus.IDLE,
    val segmentStartedAtElapsed: Long = 0L,
    val segmentEndAtElapsed: Long? = null,
    val pausedRemainingSeconds: Long? = null,
) {
    /** 当前段；无段时返回 null */
    val currentSegment: TimerSegment?
        get() = segments.getOrNull(currentIndex)

    /**
     * 当前段剩余秒数。
     * - 运行中：由段结束时刻推得（单调时钟，不受跨天/系统改时间影响）
     * - 暂停/未启动：返回暂停时记录的剩余（或整段时长）
     * - 已归零：返回 0
     */
    fun remainingSeconds(nowElapsedRealtime: Long): Long {
        val end = segmentEndAtElapsed
            ?: return pausedRemainingSeconds ?: currentSegment?.durationSeconds ?: 0L
        return ((end - nowElapsedRealtime) / 1000L).coerceAtLeast(0L)
    }

    /** 是否已到最后一个段 */
    val isLastSegment: Boolean
        get() = currentIndex >= segments.size - 1

    companion object {
        fun formatSeconds(seconds: Long): String {
            val s = seconds.coerceAtLeast(0L)
            val mm = TimeUnit.SECONDS.toMinutes(s)
            val ss = s - TimeUnit.MINUTES.toSeconds(mm)
            return "%02d:%02d".format(mm, ss)
        }
    }
}

/**
 * 段结束信息（用于全屏确认页展示与跨进程传递）。
 */
data class SegmentEndInfo(
    val sessionId: Long,
    val segmentIndex: Int,
    val segmentLabel: String,
    val isLast: Boolean,
    val nextSegmentLabel: String? = null,
)
