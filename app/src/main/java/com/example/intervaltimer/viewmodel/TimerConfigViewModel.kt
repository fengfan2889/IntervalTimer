package com.example.intervaltimer.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.intervaltimer.data.RunMode
import com.example.intervaltimer.data.TimerRepository
import com.example.intervaltimer.data.TimerSegment
import com.example.intervaltimer.util.TimerConstants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 配置页状态。`EditableSegment` 为可编辑的段条目。
 */
data class EditableSegment(
    val id: Long,
    val label: String,
    val durationSeconds: Long,
)

/**
 * 配置页 UI 状态。
 */
data class ConfigUiState(
    val mode: RunMode = RunMode.PRESET,
    val segments: List<EditableSegment> = emptyList(),
    val loading: Boolean = true,
) {
    val totalSeconds: Long get() = segments.sumOf { it.durationSeconds }
}

class TimerConfigViewModel(
    private val repository: TimerRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConfigUiState())
    val uiState: StateFlow<ConfigUiState> = _uiState.asStateFlow()

    /** 启动信号：携带要启动的会话配置。Phase 4 详情页接入后使用。 */
    private val _startRequest = MutableStateFlow<TimerSessionBuild?>(null)
    val startRequest: StateFlow<TimerSessionBuild?> = _startRequest.asStateFlow()

    /** 启动会话需要的数据（由配置页生成）。 */
    data class TimerSessionBuild(
        val sessionId: Long,
        val mode: RunMode,
        val segments: List<TimerSegment>,
    )

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val mode = repository.mode.first()
            val segments = repository.segments.first()
            _uiState.value = ConfigUiState(
                mode = mode,
                segments = segments.map { EditableSegment(it.id, it.label, it.durationSeconds) },
                loading = false,
            )
        }
    }

    fun setMode(mode: RunMode) {
        _uiState.value = _uiState.value.copy(mode = mode)
        // 逐段手动模式至少保留一个起始段
        if (mode == RunMode.MANUAL && _uiState.value.segments.isEmpty()) {
            addSegment()
        }
    }

    fun addSegment() {
        val state = _uiState.value
        val nextId = (state.segments.maxOfOrNull { it.id } ?: 0L) + 1L
        val label = "段 ${state.segments.size + 1}"
        _uiState.value = state.copy(
            segments = state.segments + EditableSegment(nextId, label, TimerConstants.MIN_SEGMENT_SECONDS)
        )
    }

    fun removeSegment(index: Int) {
        val state = _uiState.value
        if (state.segments.size <= 1) return // 至少保留一段
        _uiState.value = state.copy(segments = state.segments.toMutableList().also { it.removeAt(index) })
    }

    fun updateLabel(index: Int, label: String) {
        val list = _uiState.value.segments.toMutableList()
        if (index !in list.indices) return
        list[index] = list[index].copy(label = label)
        _uiState.value = _uiState.value.copy(segments = list)
    }

    fun updateDuration(index: Int, seconds: Long) {
        val list = _uiState.value.segments.toMutableList()
        if (index !in list.indices) return
        list[index] = list[index].copy(
            durationSeconds = seconds.coerceIn(
                TimerConstants.MIN_SEGMENT_SECONDS,
                TimerConstants.MAX_SEGMENT_SECONDS
            )
        )
        _uiState.value = _uiState.value.copy(segments = list)
    }

    /** 保存当前配置到 DataStore。 */
    fun persist() {
        viewModelScope.launch {
            val s = _uiState.value
            repository.saveConfig(
                mode = s.mode,
                segments = s.segments.map { TimerSegment(it.id, it.label, it.durationSeconds) },
            )
        }
    }

    /** “开始”动作：持久化 + 生成启动信号（导航由 UI 层完成）。 */
    fun start() {
        persist()
        val s = _uiState.value
        if (s.segments.isEmpty()) return
        _startRequest.value = TimerSessionBuild(
            sessionId = System.currentTimeMillis(),
            mode = s.mode,
            segments = s.segments.map { TimerSegment(it.id, it.label, it.durationSeconds) },
        )
    }

    fun consumeStartRequest() {
        _startRequest.value = null
    }

    companion object {
        /** 简单工厂：接受 applicationContext 以创建 TimerRepository。 */
        class Factory(private val appContext: Context) : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(TimerConfigViewModel::class.java)) {
                    return TimerConfigViewModel(TimerRepository(appContext)) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }
}
