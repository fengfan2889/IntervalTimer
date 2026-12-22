package com.example.intervaltimer.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "timer_prefs")

/**
 * 配置与运行状态的持久化层（DataStore）。
 */
class TimerRepository(private val context: Context) {

    private object Keys {
        /** 运行模式：PRESET / MANUAL（不存在时默认 PRESET） */
        val MODE = stringPreferencesKey("mode")

        /** 段序列（JSON 字符串：array of {label, durationSeconds}） */
        val SEGMENTS = stringPreferencesKey("segments")

        /** 运行中的会话 ID（0 = 无运行会话） */
        val SESSION_ID = longPreferencesKey("session_id")

        /** 运行模式（持久化用） */
        val SESSION_MODE = stringPreferencesKey("session_mode")

        /** 会话当前段下标 */
        val SESSION_CURRENT_INDEX = longPreferencesKey("session_current_index")

        /** 会话状态 */
        val SESSION_STATUS = stringPreferencesKey("session_status")

        /** 当前段结束的单调时钟时刻 */
        val SESSION_END_ELAPSED = longPreferencesKey("session_end_elapsed")

        /** 当前段开始的单调时钟时刻 */
        val SESSION_START_ELAPSED = longPreferencesKey("session_start_elapsed")

        /** 暂停瞬间记录的当前段剩余秒数（仅暂停态存在） */
        val SESSION_PAUSED_REMAINING = longPreferencesKey("session_paused_remaining")
    }

    /** 已保存的运行模式 */
    val mode: Flow<RunMode> = context.dataStore.data.map { prefs ->
        prefs[Keys.MODE].let { name ->
            RunMode.entries.firstOrNull { it.name == name } ?: RunMode.PRESET
        }
    }

    /** 已保存的段序列 */
    val segments: Flow<List<TimerSegment>> = context.dataStore.data.map { prefs ->
        decodeSegments(prefs[Keys.SEGMENTS])
    }

    /** 已保存的运行会话（用于进程被杀/开机恢复，Phase 3 使用） */
    val session: Flow<TimerSession?> = context.dataStore.data.map { prefs ->
        val id = prefs[Keys.SESSION_ID] ?: 0L
        if (id == 0L) return@map null
        TimerSession(
            id = id,
            mode = prefs[Keys.SESSION_MODE]?.let { name ->
                RunMode.entries.firstOrNull { it.name == name }
            } ?: RunMode.PRESET,
            segments = decodeSegments(prefs[Keys.SEGMENTS]),
            currentIndex = (prefs[Keys.SESSION_CURRENT_INDEX] ?: 0L).toInt(),
            status = prefs[Keys.SESSION_STATUS]?.let { name ->
                TimerStatus.entries.firstOrNull { it.name == name }
            } ?: TimerStatus.IDLE,
            segmentStartedAtElapsed = prefs[Keys.SESSION_START_ELAPSED] ?: 0L,
            segmentEndAtElapsed = prefs[Keys.SESSION_END_ELAPSED],
            pausedRemainingSeconds = prefs[Keys.SESSION_PAUSED_REMAINING],
        )
    }

    /** 保存配置（模式 + 段序列）。返回生成的会话 ID。 */
    suspend fun saveConfig(mode: RunMode, segments: List<TimerSegment>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MODE] = mode.name
            prefs[Keys.SEGMENTS] = encodeSegments(segments)
        }
    }

    /** 保存运行会话状态（Phase 3 前台服务调用）。 */
    suspend fun saveSession(session: TimerSession) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SESSION_ID] = session.id
            prefs[Keys.SESSION_MODE] = session.mode.name
            prefs[Keys.SEGMENTS] = encodeSegments(session.segments)
            prefs[Keys.SESSION_CURRENT_INDEX] = session.currentIndex.toLong()
            prefs[Keys.SESSION_STATUS] = session.status.name
            prefs[Keys.SESSION_START_ELAPSED] = session.segmentStartedAtElapsed
            if (session.segmentEndAtElapsed != null) {
                prefs[Keys.SESSION_END_ELAPSED] = session.segmentEndAtElapsed
            } else {
                prefs.remove(Keys.SESSION_END_ELAPSED)
            }
            if (session.pausedRemainingSeconds != null) {
                prefs[Keys.SESSION_PAUSED_REMAINING] = session.pausedRemainingSeconds
            } else {
                prefs.remove(Keys.SESSION_PAUSED_REMAINING)
            }
        }
    }

    /** 清除运行会话（会话结束/取消时）。 */
    suspend fun clearSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.SESSION_ID)
            prefs.remove(Keys.SESSION_MODE)
            prefs.remove(Keys.SESSION_CURRENT_INDEX)
            prefs.remove(Keys.SESSION_STATUS)
            prefs.remove(Keys.SESSION_START_ELAPSED)
            prefs.remove(Keys.SESSION_END_ELAPSED)
            prefs.remove(Keys.SESSION_PAUSED_REMAINING)
        }
    }

    private fun encodeSegments(segments: List<TimerSegment>): String {
        val arr = JSONArray()
        segments.forEachIndexed { index, seg ->
            arr.put(
                JSONObject().apply {
                    put("id", seg.id)
                    put("label", seg.label)
                    put("durationSeconds", seg.durationSeconds)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeSegments(raw: String?): List<TimerSegment> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                TimerSegment(
                    id = obj.optLong("id", i.toLong()),
                    label = obj.optString("label", "段 ${i + 1}"),
                    durationSeconds = obj.optLong("durationSeconds", 60L),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
