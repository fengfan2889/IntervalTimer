package com.example.intervaltimer.service

import com.example.intervaltimer.data.TimerSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 全局共享的计时运行状态（前台服务驱动，UI/详情页观察）。
 */
object TimerServiceState {
    private val _session = MutableStateFlow<TimerSession?>(null)
    val session: StateFlow<TimerSession?> = _session.asStateFlow()

    /** 当前段剩余秒数（由服务定时刷新）。 */
    private val _remainingSeconds = MutableStateFlow(0L)
    val remainingSeconds: StateFlow<Long> = _remainingSeconds.asStateFlow()

    fun update(session: TimerSession?, remainingSeconds: Long) {
        _session.value = session
        _remainingSeconds.value = remainingSeconds
    }

    fun clear() {
        _session.value = null
        _remainingSeconds.value = 0L
    }
}
