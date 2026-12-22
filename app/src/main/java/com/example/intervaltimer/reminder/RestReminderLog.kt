package com.example.intervaltimer.reminder

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.restReminderLogDataStore: DataStore<Preferences> by preferencesDataStore(name = "rest_reminder_logs")

/** 休息提醒事件类型。 */
enum class RestReminderLogEvent {
    /** 实际发出提醒（含强度） */
    REMINDER_SHOWN,

    /** 我已休息（通知栏动作） */
    ACK,

    /** 暂停今晚（通知栏动作） */
    SNOOZE,

    /** 关闭功能（通知栏动作） */
    DISABLE,

    /** 稍后（全屏页关闭） */
    DISMISS,
}

/** 一条休息提醒日志。 */
data class RestReminderLog(
    val id: Long,
    val timestamp: Long,
    val event: RestReminderLogEvent,
    val intensity: RestReminderIntensity? = null,
    val note: String = "",
)

/** 同一分钟内的提醒与用户动作合并后的一条展示记录。 */
data class RestReminderLogGroup(
    /** 该分钟起点（epoch millis，按分钟向下取整） */
    val minuteStart: Long,
    /** 该分钟内全部事件，按时间正序（早→晚） */
    val events: List<RestReminderLogEvent>,
    /** 该分钟内提醒事件的强度（若有） */
    val intensity: RestReminderIntensity? = null,
)

/** 日志容量策略与裁剪/合并纯函数（不依赖 Android，便于 JVM 单测）。 */
object RestReminderLogPolicy {
    /** 最多保留的日志条数，超出丢弃最旧。 */
    const val MAX_LOGS = 200

    /**
     * 裁剪日志：按时间倒序（新在前）保留最多 [max] 条。
     * 时间戳相同时以 id 倒序作为稳定次序，保证结果幂等。
     */
    fun cap(logs: List<RestReminderLog>, max: Int = MAX_LOGS): List<RestReminderLog> {
        if (max <= 0) return emptyList()
        val comparator = compareByDescending<RestReminderLog> { it.timestamp }.thenByDescending { it.id }
        return logs.sortedWith(comparator).take(max)
    }

    /**
     * 按分钟合并展示：同一分钟内的多条日志合并为一组。
     * 输出按分钟倒序（新在前），组内事件按时间正序（早→晚）。
     */
    fun groupByMinute(logs: List<RestReminderLog>): List<RestReminderLogGroup> {
        if (logs.isEmpty()) return emptyList()
        val sorted = logs.sortedWith(compareBy<RestReminderLog> { it.timestamp }.thenBy { it.id })
        val groups = mutableListOf<RestReminderLogGroup>()
        var currentMinute = Long.MIN_VALUE
        val events = mutableListOf<RestReminderLogEvent>()
        var intensity: RestReminderIntensity? = null

        fun flush() {
            if (events.isNotEmpty()) {
                groups.add(
                    RestReminderLogGroup(
                        minuteStart = currentMinute * 60_000L,
                        events = events.toList(),
                        intensity = intensity,
                    )
                )
                events.clear()
                intensity = null
            }
        }

        for (log in sorted) {
            val minute = log.timestamp / 60_000L
            if (minute != currentMinute) {
                flush()
                currentMinute = minute
            }
            events.add(log.event)
            if (log.event == RestReminderLogEvent.REMINDER_SHOWN && log.intensity != null) {
                intensity = log.intensity
            }
        }
        flush()
        return groups.reversed()
    }
}

/**
 * 休息提醒日志持久化（独立 DataStore，与设置 / 计时数据完全隔离）。
 */
class RestReminderLogStore(private val context: Context) {

    private object Keys {
        val LOGS = stringPreferencesKey("logs")
    }

    /** 日志流（新在前）。 */
    val logs: Flow<List<RestReminderLog>> = context.restReminderLogDataStore.data.map { prefs ->
        decodeLogs(prefs[Keys.LOGS])
    }

    /** 追加一条日志，写入后按上限裁剪。 */
    suspend fun append(log: RestReminderLog) {
        context.restReminderLogDataStore.edit { prefs ->
            val current = decodeLogs(prefs[Keys.LOGS])
            prefs[Keys.LOGS] = encodeLogs(RestReminderLogPolicy.cap(listOf(log) + current))
        }
    }

    /** 清空全部日志。 */
    suspend fun clear() {
        context.restReminderLogDataStore.edit { prefs ->
            prefs.remove(Keys.LOGS)
        }
    }

    private fun encodeLogs(logs: List<RestReminderLog>): String {
        val arr = JSONArray()
        logs.forEach { log ->
            arr.put(
                JSONObject().apply {
                    put("id", log.id)
                    put("timestamp", log.timestamp)
                    put("event", log.event.name)
                    if (log.intensity != null) put("intensity", log.intensity.name)
                    if (log.note.isNotEmpty()) put("note", log.note)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeLogs(raw: String?): List<RestReminderLog> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                RestReminderLog(
                    id = obj.optLong("id", i.toLong()),
                    timestamp = obj.optLong("timestamp", 0L),
                    event = RestReminderLogEvent.entries.firstOrNull { it.name == obj.optString("event") }
                        ?: RestReminderLogEvent.REMINDER_SHOWN,
                    intensity = if (obj.has("intensity")) {
                        RestReminderIntensity.entries.firstOrNull { it.name == obj.optString("intensity") }
                    } else {
                        null
                    },
                    note = obj.optString("note", ""),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
