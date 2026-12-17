package com.example.notepad.reminder

import com.example.notepad.data.local.entity.TimetableSemester
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * 課表課前自動提醒偏好設定
 */
data class TimetableReminderSettings(
    val enabled: Boolean = false,
    val leadMinutes: Int = DEFAULT_LEAD_MINUTES
) {
    fun normalized(): TimetableReminderSettings = copy(
        leadMinutes = leadMinutes.coerceIn(MIN_LEAD_MINUTES, MAX_LEAD_MINUTES)
    )

    companion object {
        const val MIN_LEAD_MINUTES = 1
        const val MAX_LEAD_MINUTES = 60
        const val DEFAULT_LEAD_MINUTES = 10
        val PRESET_LEAD_MINUTES = listOf(5, 10, 15, 30)
    }
}

/**
 * 下一次即將到來之課程與課前提醒觸發時刻
 */
data class UpcomingClassOccurrence(
    val courseName: String,
    val location: String,
    val dayOfWeek: Int,
    val periodIndex: Int,
    val startTimeText: String,
    val classStartMillis: Long,
    val triggerAtMillis: Long
)

/**
 * 課表課前提醒純計算邏輯（無 Android 依賴，支援跨時區單元測試）
 */
object TimetableReminderLogic {

    private val TIME_START_REGEX = Regex("(\\d{1,2})\\s*[:：]\\s*(\\d{2})")
    private val DAY_LABELS = mapOf(
        1 to "週一",
        2 to "週二",
        3 to "週三",
        4 to "週四",
        5 to "週五",
        6 to "週六",
        7 to "週日"
    )

    /**
     * 從節次時間字串解析上課起始 `(hour, minute)`（支援 `08:10-09:00`、`8:10~9:00`、`08:10\n09:00` 與全形冒號）
     */
    fun parseStartHourMinute(timeLabel: String): Pair<Int, Int>? {
        val match = TIME_START_REGEX.find(timeLabel.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    /**
     * 找出目前學期下一個課前提醒尚未過期的課程；
     * 同一天連續相鄰之同門課程（同 `groupId` 或同 `courseName`）僅於首節前提醒一次。
     */
    fun findNextClassOccurrence(
        semester: TimetableSemester,
        leadMinutes: Int,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): UpcomingClassOccurrence? {
        if (semester.courses.isEmpty() || semester.periods.isEmpty()) return null
        val safeLead = leadMinutes.coerceIn(
            TimetableReminderSettings.MIN_LEAD_MINUTES,
            TimetableReminderSettings.MAX_LEAD_MINUTES
        )
        val coursesByDay = semester.courses.values.groupBy { it.dayOfWeek }
        var earliest: UpcomingClassOccurrence? = null

        for (dayOffset in 0..7) {
            val dayCal = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val timetableDay = when (dayCal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> 1
                Calendar.TUESDAY -> 2
                Calendar.WEDNESDAY -> 3
                Calendar.THURSDAY -> 4
                Calendar.FRIDAY -> 5
                Calendar.SATURDAY -> if (semester.includeWeekend) 6 else null
                Calendar.SUNDAY -> if (semester.includeWeekend) 7 else null
                else -> null
            } ?: continue

            val sortedDayCourses = coursesByDay[timetableDay]
                ?.sortedBy { it.periodIndex }
                ?: continue
            val byPeriod = sortedDayCourses.associateBy { it.periodIndex }

            for (course in sortedDayCourses) {
                val prev = byPeriod[course.periodIndex - 1]
                val isContinuation = prev != null && (
                    (course.groupId.isNotBlank() && prev.groupId == course.groupId) ||
                        prev.courseName.equals(course.courseName, ignoreCase = true)
                    )
                if (isContinuation) continue

                val period = semester.periods.getOrNull(course.periodIndex) ?: continue
                val (hour, minute) = parseStartHourMinute(period.timeLabel) ?: continue
                val classCal = (dayCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                }
                val classStartMillis = classCal.timeInMillis
                val triggerAtMillis = classStartMillis - safeLead * 60_000L
                if (triggerAtMillis <= nowMillis) continue

                val candidate = UpcomingClassOccurrence(
                    courseName = course.courseName.trim(),
                    location = course.location.trim(),
                    dayOfWeek = timetableDay,
                    periodIndex = course.periodIndex,
                    startTimeText = String.format(Locale.US, "%02d:%02d", hour, minute),
                    classStartMillis = classStartMillis,
                    triggerAtMillis = triggerAtMillis
                )
                if (earliest == null || candidate.triggerAtMillis < earliest.triggerAtMillis) {
                    earliest = candidate
                }
            }
            if (earliest != null) return earliest
        }
        return earliest
    }

    fun formatOccurrenceSummary(occurrence: UpcomingClassOccurrence): String {
        val dayText = DAY_LABELS[occurrence.dayOfWeek] ?: ""
        return buildString {
            append("$dayText ${occurrence.startTimeText} ${occurrence.courseName}")
            if (occurrence.location.isNotBlank()) append("（${occurrence.location}）")
        }
    }
}
