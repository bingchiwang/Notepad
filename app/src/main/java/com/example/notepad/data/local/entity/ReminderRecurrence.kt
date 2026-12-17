package com.example.notepad.data.local.entity

import com.example.notepad.calendar.LunarCalendarFacade
import com.example.notepad.calendar.LunarDate
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

/**
 * 獨立提醒事項重複週期類型（支援國曆每天／每週／每月／每年與農曆每年生日／節日提醒）
 */
enum class ReminderRecurrenceType(val code: Int, val label: String) {
    NONE(0, "不重複"),
    DAILY(1, "每天"),
    WEEKLY(2, "每週"),
    MONTHLY(3, "每月"),
    YEARLY(4, "每年"),
    LUNAR_YEARLY(5, "農曆每年");

    companion object {
        fun fromCode(code: Int): ReminderRecurrenceType {
            return entries.firstOrNull { it.code == code } ?: NONE
        }
    }
}

/**
 * 提醒重複週期純計算邏輯（無 Android 依賴，農曆每年重用離線 [LunarCalendarFacade] 1900–2100 引擎）
 */
object ReminderRecurrenceLogic {

    private const val LUNAR_SCAN_DAYS = 820
    private val defaultLunarFacade = LunarCalendarFacade()

    /**
     * 計算重複提醒在 [afterMillis] 之後的下一次觸發時間戳；不重複或超出農曆支援範圍時回傳 `null`
     */
    fun computeNextTriggerAt(
        reminder: Reminder,
        afterMillis: Long = reminder.triggerAt,
        lunarDateProvider: (Date) -> LunarDate = defaultLunarFacade::getLunarDate,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        if (reminder.recurrenceType == ReminderRecurrenceType.NONE) return null

        val anchor = Calendar.getInstance(timeZone).apply {
            timeInMillis = reminder.triggerAt
            set(Calendar.MILLISECOND, 0)
        }
        val hour = anchor.get(Calendar.HOUR_OF_DAY)
        val minute = anchor.get(Calendar.MINUTE)
        val second = anchor.get(Calendar.SECOND)

        return when (reminder.recurrenceType) {
            ReminderRecurrenceType.NONE -> null
            ReminderRecurrenceType.DAILY -> {
                val cal = anchor.clone() as Calendar
                while (cal.timeInMillis <= afterMillis) {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                }
                cal.timeInMillis
            }
            ReminderRecurrenceType.WEEKLY -> {
                val cal = anchor.clone() as Calendar
                while (cal.timeInMillis <= afterMillis) {
                    cal.add(Calendar.WEEK_OF_YEAR, 1)
                }
                cal.timeInMillis
            }
            ReminderRecurrenceType.MONTHLY -> {
                val anchorYear = anchor.get(Calendar.YEAR)
                val anchorMonth = anchor.get(Calendar.MONTH)
                val anchorDay = anchor.get(Calendar.DAY_OF_MONTH)
                var offset = 1
                while (offset < 2400) {
                    val cal = Calendar.getInstance(timeZone).apply {
                        clear()
                        set(Calendar.YEAR, anchorYear)
                        set(Calendar.MONTH, anchorMonth)
                        set(Calendar.DAY_OF_MONTH, 1)
                        add(Calendar.MONTH, offset)
                        set(Calendar.DAY_OF_MONTH, anchorDay.coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, second)
                    }
                    if (cal.timeInMillis > afterMillis) return cal.timeInMillis
                    offset += 1
                }
                null
            }
            ReminderRecurrenceType.YEARLY -> {
                val anchorYear = anchor.get(Calendar.YEAR)
                val anchorMonth = anchor.get(Calendar.MONTH)
                val anchorDay = anchor.get(Calendar.DAY_OF_MONTH)
                var offset = 1
                while (offset < 200) {
                    val cal = Calendar.getInstance(timeZone).apply {
                        clear()
                        set(Calendar.YEAR, anchorYear + offset)
                        set(Calendar.MONTH, anchorMonth)
                        set(Calendar.DAY_OF_MONTH, 1)
                        set(Calendar.DAY_OF_MONTH, anchorDay.coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, second)
                    }
                    if (cal.timeInMillis > afterMillis) return cal.timeInMillis
                    offset += 1
                }
                null
            }
            ReminderRecurrenceType.LUNAR_YEARLY -> {
                val resolvedLunar = resolveLunarAnchor(reminder, lunarDateProvider)
                computeNextLunarYearlyTrigger(
                    targetMonth = resolvedLunar.month,
                    targetDay = resolvedLunar.day,
                    targetIsLeap = resolvedLunar.isLeapMonth,
                    hour = hour,
                    minute = minute,
                    second = second,
                    afterMillis = afterMillis,
                    lunarDateProvider = lunarDateProvider,
                    timeZone = timeZone
                )
            }
        }
    }

    /**
     * 取得農曆每年提醒的錨點農曆日期（優先使用已儲存欄位，缺漏時由 `triggerAt` 換算）
     */
    fun resolveLunarAnchor(
        reminder: Reminder,
        lunarDateProvider: (Date) -> LunarDate = defaultLunarFacade::getLunarDate
    ): LunarDate {
        val m = reminder.lunarMonth
        val d = reminder.lunarDay
        if (m != null && d != null && m in 1..12 && d in 1..30) {
            return LunarDate(year = 2000, month = m, day = d, isLeapMonth = reminder.lunarIsLeapMonth)
        }
        return lunarDateProvider(Date(reminder.triggerAt))
    }

    /**
     * 依農曆月／日／是否閏月計算下一次觸發時刻（若該年無該閏月則回退同農曆正月初／平月；若為三十遇小月則回退廿九）
     */
    private fun computeNextLunarYearlyTrigger(
        targetMonth: Int,
        targetDay: Int,
        targetIsLeap: Boolean,
        hour: Int,
        minute: Int,
        second: Int,
        afterMillis: Long,
        lunarDateProvider: (Date) -> LunarDate,
        timeZone: TimeZone
    ): Long? {
        // 以 UTC+8／本地日曆正午換算農曆，避免午夜邊界與 DST 偏移
        val scanCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = afterMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val candidatesByLunarYear = linkedMapOf<Int, MutableList<Pair<LunarDate, Long>>>()

        for (dayOffset in 0..LUNAR_SCAN_DAYS) {
            val triggerCal = (scanCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, second)
            }
            val triggerMillis = triggerCal.timeInMillis
            if (triggerMillis > afterMillis) {
                val noonCal = (scanCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, 12)
                }
                val lunar = runCatching { lunarDateProvider(noonCal.time) }.getOrNull()
                if (lunar != null && lunar.month == targetMonth && (lunar.day == targetDay || (targetDay == 30 && lunar.day == 29))) {
                    candidatesByLunarYear.getOrPut(lunar.year) { mutableListOf() }.add(lunar to triggerMillis)
                }
            }
            scanCal.add(Calendar.DAY_OF_YEAR, 1)
        }

        for (lunarYear in candidatesByLunarYear.keys.sorted()) {
            val matches = candidatesByLunarYear[lunarYear].orEmpty()
            matches.firstOrNull { (l, _) -> l.day == targetDay && l.isLeapMonth == targetIsLeap }
                ?.let { return it.second }
            if (targetIsLeap) {
                matches.firstOrNull { (l, _) -> l.day == targetDay && !l.isLeapMonth }
                    ?.let { return it.second }
            }
            if (targetDay == 30) {
                matches.firstOrNull { (l, _) -> l.day == 29 && l.isLeapMonth == targetIsLeap }
                    ?.let { return it.second }
                if (targetIsLeap) {
                    matches.firstOrNull { (l, _) -> l.day == 29 && !l.isLeapMonth }
                        ?.let { return it.second }
                }
            }
        }
        return null
    }

    /**
     * 格式化農曆月日文字（例如「正月初一」、「閏二月十五」）
     */
    fun formatLunarMonthDay(lunar: LunarDate): String {
        val leapPrefix = if (lunar.isLeapMonth) "閏" else ""
        return "$leapPrefix${lunar.getLunarMonthName()}${lunar.getLunarDayName()}"
    }

    /**
     * 產生提醒卡片顯示之重複規則標籤（不重複時回傳空字串）
     */
    fun formatRuleLabel(
        reminder: Reminder,
        lunarDateProvider: (Date) -> LunarDate = defaultLunarFacade::getLunarDate
    ): String {
        return when (reminder.recurrenceType) {
            ReminderRecurrenceType.NONE -> ""
            ReminderRecurrenceType.DAILY -> "🔁 每天"
            ReminderRecurrenceType.WEEKLY -> "🔁 每週"
            ReminderRecurrenceType.MONTHLY -> "🔁 每月"
            ReminderRecurrenceType.YEARLY -> "🔁 每年"
            ReminderRecurrenceType.LUNAR_YEARLY -> {
                val anchor = resolveLunarAnchor(reminder, lunarDateProvider)
                "🔁 農曆${formatLunarMonthDay(anchor)}"
            }
        }
    }
}
