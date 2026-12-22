package com.example.intervaltimer.util

import java.util.concurrent.TimeUnit

/**
 * 时间格式工具。
 */
object TimeFormat {

    /** 将秒格式化为 MM:SS（用于倒计时展示）。 */
    fun formatClock(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val mm = TimeUnit.SECONDS.toMinutes(s)
        val ss = s - TimeUnit.MINUTES.toSeconds(mm)
        return "%02d:%02d".format(mm, ss)
    }

    /** 将秒格式化为易读形式（如 25 分 / 1 小时 30 分），用于段列表。 */
    fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val h = TimeUnit.SECONDS.toHours(s)
        val m = TimeUnit.SECONDS.toMinutes(s) - TimeUnit.HOURS.toMinutes(h)
        val sec = s - TimeUnit.HOURS.toSeconds(h) - TimeUnit.MINUTES.toSeconds(m)
        return buildString {
            if (h > 0) append("${h}小时")
            if (m > 0) append("${m}分")
            if (sec > 0 && h == 0L && m == 0L) append("${sec}秒")
            if (isEmpty()) append("0秒")
        }
    }
}
