package com.example.intervaltimer.reminder

import java.util.Calendar

/**
 * 休息提醒时间窗口/节拍纯逻辑（便于单测）。
 */
object RestReminderLogic {

    /**
     * 当前分钟是否处于生效窗口内。支持跨日窗口（start > end）。
     */
    fun isInWindow(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        val m = minuteOfDay.coerceIn(0, 24 * 60 - 1)
        val s = startMinute.coerceIn(0, 24 * 60 - 1)
        val e = endMinute.coerceIn(0, 24 * 60 - 1)
        return if (s == e) {
            // start==end 视为全日关闭歧义；按“全天生效”不合理，这里按不生效处理由 UI 避免。
            false
        } else if (s < e) {
            m in s until e
        } else {
            // 跨日：例如 23:00-06:00
            m >= s || m < e
        }
    }

    /**
     * 计算当前/下一个窗口的“窗口结束”时间戳（epoch millis）。
     * 用于“暂停今晚/我已休息”静默到窗口结束。
     */
    fun windowEndEpochMillis(nowMillis: Long, startMinute: Int, endMinute: Int): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val s = startMinute.coerceIn(0, 24 * 60 - 1)
        val e = endMinute.coerceIn(0, 24 * 60 - 1)
        val endCal = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, e / 60)
            set(Calendar.MINUTE, e % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (s < e) {
            // 非跨日窗口：若已过结束时间则取明天结束
            if (nowMin >= e) endCal.add(Calendar.DAY_OF_YEAR, 1)
            return endCal.timeInMillis
        }
        // 跨日窗口：结束在次日（当处于晚间段）或当天凌晨段
        return if (nowMin >= s) {
            endCal.add(Calendar.DAY_OF_YEAR, 1)
            endCal.timeInMillis
        } else if (nowMin < e) {
            endCal.timeInMillis
        } else {
            // 白天非窗口段，下一个结束是明天的 end
            endCal.add(Calendar.DAY_OF_YEAR, 1)
            endCal.timeInMillis
        }
    }

    /**
     * 计算下一个节拍触发时间（epoch millis）。
     *
     * 规则：固定节拍锚定 startMinute；每 intervalMinutes 一次。
     * - 若当前不在窗口内：返回下一个窗口起始时间。
     * - 若当前在窗口内：返回下一个节拍（> nowMillis）。
     */
    fun nextTriggerEpochMillis(
        nowMillis: Long,
        startMinute: Int,
        endMinute: Int,
        intervalMinutes: Int,
    ): Long {
        val interval = intervalMinutes.coerceAtLeast(1)
        val s = startMinute.coerceIn(0, 24 * 60 - 1)
        val e = endMinute.coerceIn(0, 24 * 60 - 1)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val nowSecMs = cal.get(Calendar.SECOND) * 1000L + cal.get(Calendar.MILLISECOND)

        if (!isInWindow(nowMin, s, e)) {
            return nextWindowStartEpochMillis(nowMillis, s)
        }

        // 在窗口内：计算自起点经过的分钟数（考虑跨日）
        val minutesSinceStart = if (s <= nowMin) nowMin - s else (24 * 60 - s) + nowMin
        val k = (minutesSinceStart / interval) + 1 // 下一个节拍序号
        val candidate = windowStartEpochMillisForNow(nowMillis, s) + k * interval * 60_000L
        // 若刚好卡在毫秒边界导致不前进，兜底 +interval
        return if (candidate > nowMillis) candidate else candidate + interval * 60_000L
    }

    /**
     * 下一个窗口起始时间（epoch millis，严格 > nowMillis）。
     */
    fun nextWindowStartEpochMillis(nowMillis: Long, startMinute: Int): Long {
        val s = startMinute.coerceIn(0, 24 * 60 - 1)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val nowSecMs = cal.get(Calendar.SECOND) * 1000L + cal.get(Calendar.MILLISECOND)
        val startCal = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, s / 60)
            set(Calendar.MINUTE, s % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val candidate = startCal.timeInMillis
        return if (candidate > nowMillis) candidate else {
            startCal.add(Calendar.DAY_OF_YEAR, 1)
            startCal.timeInMillis
        }
    }

    /**
     * 当前所处窗口的起始时间戳（用于窗口内节拍计算）。
     */
    fun windowStartEpochMillisForNow(nowMillis: Long, startMinute: Int): Long {
        val s = startMinute.coerceIn(0, 24 * 60 - 1)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startCal = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, s / 60)
            set(Calendar.MINUTE, s % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // 若现在早于今天起点（说明处于跨日窗口的凌晨段），起点是昨天
        if (nowMin < s) {
            startCal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return startCal.timeInMillis
    }

    fun formatMinutesOfDay(minutes: Int): String {
        val m = ((minutes % (24 * 60)) + (24 * 60)) % (24 * 60)
        val h = m / 60
        val min = m % 60
        return "%02d:%02d".format(h, min)
    }
}
