package com.example.notepad.pomodoro

import com.example.notepad.data.local.entity.PomodoroRecord
import com.example.notepad.data.local.entity.ToDo
import java.util.Calendar
import java.util.TimeZone

/**
 * 單日番茄鐘專注統計
 */
data class DailyFocusStat(
    val dayStartMillis: Long,
    val shortLabel: String,
    val focusMinutes: Int,
    val sessionCount: Int,
    val isToday: Boolean
)

/**
 * 近 7 日專注與待辦完成統計摘要
 */
data class WeeklyProductivitySummary(
    val days: List<DailyFocusStat>,
    val totalFocusMinutes: Int,
    val totalSessions: Int,
    val activeDaysCount: Int,
    val maxDayMinutes: Int,
    val completedToDosLast7Days: Int,
    val activeToDosCount: Int
)

/**
 * 近 7 日專注時長與待辦完成純統計邏輯（無 Android 依賴，便於單元測試）
 */
object WeeklyStatsLogic {

    private const val DAY_COUNT = 7

    fun computeLast7Days(
        pomodoroRecords: List<PomodoroRecord>,
        allToDos: List<ToDo>,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): WeeklyProductivitySummary {
        val todayStart = PomodoroTimerLogic.startOfDayMillis(nowMillis, timeZone)
        val dayStarts = (DAY_COUNT - 1 downTo 0).map { offset ->
            Calendar.getInstance(timeZone).apply {
                timeInMillis = todayStart
                add(Calendar.DAY_OF_YEAR, -offset)
            }.timeInMillis
        }
        val windowStart = dayStarts.first()
        val windowEndExclusive = Calendar.getInstance(timeZone).apply {
            timeInMillis = todayStart
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis

        val minutesByDay = hashMapOf<Long, Int>()
        val countByDay = hashMapOf<Long, Int>()
        pomodoroRecords.forEach { record ->
            val refTime = if (record.date > 0L) record.date else record.timestamp
            if (refTime in windowStart until windowEndExclusive) {
                val bucket = PomodoroTimerLogic.startOfDayMillis(refTime, timeZone)
                minutesByDay[bucket] = (minutesByDay[bucket] ?: 0) + record.durationMinutes.coerceAtLeast(0)
                countByDay[bucket] = (countByDay[bucket] ?: 0) + 1
            }
        }

        val days = dayStarts.mapIndexed { idx, dayStart ->
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = dayStart }
            val label = when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> "一"
                Calendar.TUESDAY -> "二"
                Calendar.WEDNESDAY -> "三"
                Calendar.THURSDAY -> "四"
                Calendar.FRIDAY -> "五"
                Calendar.SATURDAY -> "六"
                else -> "日"
            }
            DailyFocusStat(
                dayStartMillis = dayStart,
                shortLabel = label,
                focusMinutes = minutesByDay[dayStart] ?: 0,
                sessionCount = countByDay[dayStart] ?: 0,
                isToday = idx == DAY_COUNT - 1
            )
        }

        val totalMinutes = days.sumOf { it.focusMinutes }
        val totalSessions = days.sumOf { it.sessionCount }
        val activeDays = days.count { it.focusMinutes > 0 }
        val maxMinutes = days.maxOfOrNull { it.focusMinutes } ?: 0
        val completedLast7 = allToDos.count { it.isCompleted && it.updatedAt >= windowStart }
        val activeToDos = allToDos.count { !it.isCompleted }

        return WeeklyProductivitySummary(
            days = days,
            totalFocusMinutes = totalMinutes,
            totalSessions = totalSessions,
            activeDaysCount = activeDays,
            maxDayMinutes = maxMinutes,
            completedToDosLast7Days = completedLast7,
            activeToDosCount = activeToDos
        )
    }

    fun formatHoursMinutes(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val minutes = safe % 60
        return when {
            hours == 0 -> "$minutes 分鐘"
            minutes == 0 -> "$hours 小時"
            else -> "$hours 小時 $minutes 分"
        }
    }
}
