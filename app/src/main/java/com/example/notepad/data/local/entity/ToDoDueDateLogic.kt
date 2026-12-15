package com.example.notepad.data.local.entity

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * 待辦事項截止日期常用快捷選項
 */
enum class DueDatePreset(val label: String) {
    TODAY("今天"),
    TOMORROW("明天"),
    DAY_AFTER_TOMORROW("後天"),
    THIS_WEEKEND("本週六"),
    NEXT_MONDAY("下週一"),
    IN_ONE_WEEK("7 天後")
}

/**
 * 經解析並自動去重後之單一快捷選項（供 UI 渲染與選取高亮使用）
 */
data class ResolvedDueDatePreset(
    val preset: DueDatePreset,
    val dateMillis: Long,
    val chipText: String
)

/**
 * 截止日期相對今日之緊急程度分級
 */
enum class DueDateRelativeSeverity {
    OVERDUE,
    TODAY,
    TOMORROW,
    UPCOMING
}

/**
 * 截止日期相對今日之狀態描述
 */
data class DueDateRelativeStatus(
    val label: String,
    val severity: DueDateRelativeSeverity
)

/**
 * 待辦事項截止日期快捷計算、去重、年月切換與顯示格式化純邏輯（無 Android 依賴，便於單元測試）
 */
object ToDoDueDateLogic {

    private const val MILLIS_PER_DAY = 86_400_000.0
    const val MIN_SELECTABLE_YEAR = 1900
    const val MAX_SELECTABLE_YEAR = 2100

    /**
     * 將任意時間戳正規化為指定時區之當地午夜 `00:00:00.000`
     */
    fun normalizeToMidnight(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * 依基準「今天」計算指定快捷選項對應之午夜時間戳
     */
    fun resolvePresetDateMillis(
        preset: DueDatePreset,
        todayMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = normalizeToMidnight(todayMillis, timeZone)
        }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val deltaDays = when (preset) {
            DueDatePreset.TODAY -> 0
            DueDatePreset.TOMORROW -> 1
            DueDatePreset.DAY_AFTER_TOMORROW -> 2
            DueDatePreset.THIS_WEEKEND -> {
                // 若今天已為週六，指向下週六（+7）；其餘指向即將到來的週六
                val diff = (Calendar.SATURDAY - dayOfWeek + 7) % 7
                if (diff == 0) 7 else diff
            }
            DueDatePreset.NEXT_MONDAY -> {
                val diff = (Calendar.MONDAY - dayOfWeek + 7) % 7
                if (diff == 0) 7 else diff
            }
            DueDatePreset.IN_ONE_WEEK -> 7
        }
        cal.add(Calendar.DAY_OF_YEAR, deltaDays)
        return cal.timeInMillis
    }

    /**
     * 產生今日可用之快捷選項清單，並自動剔除指向同一日期的重複選項
     * （例如週五時「明天」即為週六，自動省略重複的「本週六」；週日時自動省略重複的「下週一」）
     */
    fun buildAvailablePresets(
        todayMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ResolvedDueDatePreset> {
        val todayDayOfWeek = Calendar.getInstance(timeZone).apply {
            timeInMillis = normalizeToMidnight(todayMillis, timeZone)
        }.get(Calendar.DAY_OF_WEEK)
        val seenDates = mutableSetOf<Long>()
        return DueDatePreset.entries.mapNotNull { preset ->
            val targetMillis = resolvePresetDateMillis(preset, todayMillis, timeZone)
            if (!seenDates.add(targetMillis)) return@mapNotNull null
            val displayLabel = if (preset == DueDatePreset.THIS_WEEKEND && todayDayOfWeek == Calendar.SATURDAY) {
                "下週六"
            } else {
                preset.label
            }
            val chipText = when (preset) {
                DueDatePreset.TODAY,
                DueDatePreset.TOMORROW,
                DueDatePreset.DAY_AFTER_TOMORROW -> displayLabel
                DueDatePreset.THIS_WEEKEND,
                DueDatePreset.NEXT_MONDAY,
                DueDatePreset.IN_ONE_WEEK -> "$displayLabel ${formatShortMonthDay(targetMillis, timeZone)}"
            }
            ResolvedDueDatePreset(
                preset = preset,
                dateMillis = targetMillis,
                chipText = chipText
            )
        }
    }

    /**
     * 比對目前所選截止日是否對應某個可見快捷選項
     */
    fun findMatchingPreset(
        selectedMillis: Long?,
        availablePresets: List<ResolvedDueDatePreset>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): DueDatePreset? {
        if (selectedMillis == null) return null
        val normalized = normalizeToMidnight(selectedMillis, timeZone)
        return availablePresets.firstOrNull { it.dateMillis == normalized }?.preset
    }

    /**
     * 以日光節約時間（DST）安全方式計算兩個日期之間的天數差（`to - from`）
     */
    fun daysBetween(
        fromMillis: Long,
        toMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val fromNoon = toMiddayMillis(fromMillis, timeZone)
        val toNoon = toMiddayMillis(toMillis, timeZone)
        return ((toNoon - fromNoon) / MILLIS_PER_DAY).roundToInt()
    }

    /**
     * 格式化含中文星期之完整日期（例如 `2026年12月18日（週五）`）
     */
    fun formatDueDateWithWeekday(
        dueDateMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = dueDateMillis
        }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val weekday = RecurringTaskLogic.dayOfWeekShortName(cal.get(Calendar.DAY_OF_WEEK))
        return "${year}年${month}月${day}日（週${weekday}）"
    }

    /**
     * 格式化精簡月／日（例如 `12/19`）
     */
    fun formatShortMonthDay(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = millis
        }
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return "$month/$day"
    }

    /**
     * 產生截止日期相對今日之狀態說明與緊急程度（明日到期自動標示將觸發警示）
     */
    fun formatRelativeStatus(
        dueDateMillis: Long,
        todayMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DueDateRelativeStatus {
        val diff = daysBetween(todayMillis, dueDateMillis, timeZone)
        return when {
            diff < -1 -> DueDateRelativeStatus("已逾期 ${-diff} 天", DueDateRelativeSeverity.OVERDUE)
            diff == -1 -> DueDateRelativeStatus("昨天（已逾期 1 天）", DueDateRelativeSeverity.OVERDUE)
            diff == 0 -> DueDateRelativeStatus("今天到期", DueDateRelativeSeverity.TODAY)
            diff == 1 -> DueDateRelativeStatus("明天到期・將顯示明日警示", DueDateRelativeSeverity.TOMORROW)
            diff == 2 -> DueDateRelativeStatus("後天到期", DueDateRelativeSeverity.UPCOMING)
            else -> DueDateRelativeStatus("${diff} 天後到期", DueDateRelativeSeverity.UPCOMING)
        }
    }

    /**
     * 依月數位移計算新（年, 月），並安全限制在 [MIN_SELECTABLE_YEAR]..[MAX_SELECTABLE_YEAR]
     */
    fun shiftYearMonth(year: Int, month: Int, deltaMonths: Int): Pair<Int, Int> {
        val clampedMonth = month.coerceIn(1, 12)
        val totalMonths = year * 12 + (clampedMonth - 1) + deltaMonths
        val minTotal = MIN_SELECTABLE_YEAR * 12
        val maxTotal = MAX_SELECTABLE_YEAR * 12 + 11
        val bounded = totalMonths.coerceIn(minTotal, maxTotal)
        return (bounded / 12) to (bounded % 12 + 1)
    }

    private fun toMiddayMillis(millis: Long, timeZone: TimeZone): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
