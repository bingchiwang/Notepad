package com.example.notepad.reminder

import com.example.notepad.data.local.entity.PomodoroRecord
import com.example.notepad.data.local.entity.TimetableCourse
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.local.entity.TimetablePeriod
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.pomodoro.WeeklyStatsLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * [TimetableReminderLogic] 與 [WeeklyStatsLogic] 單元測試
 */
class TimetableReminderAndStatsLogicTest {

    @Test
    fun `parseStartHourMinute and findNextClassOccurrence skip consecutive periods and wrap across weekend`() {
        assertEquals(8 to 10, TimetableReminderLogic.parseStartHourMinute("08:10-09:00"))
        assertEquals(9 to 5, TimetableReminderLogic.parseStartHourMinute("9：05\n9：55"))
        assertNull(TimetableReminderLogic.parseStartHourMinute("25:00-26:00"))
        assertNull(TimetableReminderLogic.parseStartHourMinute("無時間"))

        val tz = TimeZone.getTimeZone("Asia/Taipei")
        val periods = listOf(
            TimetablePeriod(0, "1", "08:10-09:00"),
            TimetablePeriod(1, "2", "09:10-10:00"),
            TimetablePeriod(2, "3", "10:20-11:10")
        )
        val semester = TimetableLogic.defaultSemester(
            periods = periods,
            courses = mapOf(
                // 週一 1–2 節連堂微積分（僅應於 08:10 前提醒，不該於 09:10 再提醒）
                TimetableLogic.cellKey(0, 1) to TimetableCourse(0, 1, "微積分", location = "A101", groupId = "g-calc"),
                TimetableLogic.cellKey(1, 1) to TimetableCourse(1, 1, "微積分", location = "A101", groupId = "g-calc"),
                TimetableLogic.cellKey(2, 1) to TimetableCourse(2, 1, "英文", location = "B202")
            )
        )

        // 2026-12-14 為週一，08:02 時（提前 10 分為 08:00 已過，第 2 節連堂微積分應略過）-> 下一個應為 10:20 英文（10:10 觸發）
        val monMorning = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 14, 8, 2, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val next = TimetableReminderLogic.findNextClassOccurrence(semester, leadMinutes = 10, nowMillis = monMorning, timeZone = tz)
        assertNotNull(next)
        assertEquals("英文", next!!.courseName)
        assertEquals("10:20", next.startTimeText)
        assertEquals(10 * 60_000L, next.classStartMillis - next.triggerAtMillis)

        // 週六中午 -> 應跨週末找到下週一 08:10 微積分
        val saturday = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 19, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val afterWeekend = TimetableReminderLogic.findNextClassOccurrence(semester, leadMinutes = 15, nowMillis = saturday, timeZone = tz)
        assertNotNull(afterWeekend)
        assertEquals("微積分", afterWeekend!!.courseName)
        assertEquals(1, afterWeekend.dayOfWeek)
        assertTrue(TimetableReminderLogic.formatOccurrenceSummary(afterWeekend).contains("A101"))
    }

    @Test
    fun `weeklyStatsLogic aggregates last 7 days focus minutes and completed todos accurately`() {
        val tz = TimeZone.getTimeZone("Asia/Taipei")
        fun dayAt(dayOfMonth: Int, hour: Int): Long = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, dayOfMonth, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val now = dayAt(17, 10) // 週四，窗口為 12/11..12/17
        val records = listOf(
            PomodoroRecord(timestamp = dayAt(17, 9), durationMinutes = 25, taskTitle = "A", date = dayAt(17, 0)),
            PomodoroRecord(timestamp = dayAt(17, 8), durationMinutes = 45, taskTitle = "B", date = dayAt(17, 0)),
            PomodoroRecord(timestamp = dayAt(15, 14), durationMinutes = 30, taskTitle = "C", date = dayAt(15, 0)),
            // 12/10 超出近 7 日窗口應忽略
            PomodoroRecord(timestamp = dayAt(10, 14), durationMinutes = 60, taskTitle = "Old", date = dayAt(10, 0))
        )
        val todos = listOf(
            ToDo(id = 1, title = "已完成1", isCompleted = true, updatedAt = dayAt(16, 12)),
            ToDo(id = 2, title = "更早完成", isCompleted = true, updatedAt = dayAt(9, 12)),
            ToDo(id = 3, title = "進行中", isCompleted = false, updatedAt = dayAt(17, 9))
        )

        val summary = WeeklyStatsLogic.computeLast7Days(records, todos, now, tz)
        assertEquals(7, summary.days.size)
        assertTrue(summary.days.last().isToday)
        assertEquals(70, summary.days.last().focusMinutes)
        assertEquals(100, summary.totalFocusMinutes)
        assertEquals(3, summary.totalSessions)
        assertEquals(2, summary.activeDaysCount)
        assertEquals(70, summary.maxDayMinutes)
        assertEquals(1, summary.completedToDosLast7Days)
        assertEquals(1, summary.activeToDosCount)
        assertEquals("1 小時 40 分", WeeklyStatsLogic.formatHoursMinutes(100))
        assertEquals("45 分鐘", WeeklyStatsLogic.formatHoursMinutes(45))
    }
}
