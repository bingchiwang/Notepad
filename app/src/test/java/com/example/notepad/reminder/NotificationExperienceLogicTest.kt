package com.example.notepad.reminder

import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.Subtask
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.preferences.NotificationSettings
import com.example.notepad.data.preferences.QuietHoursBehavior
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * 通知體驗進階純邏輯單元測試（勿擾時段、每日摘要、豐富通知內文與設定摘要）
 */
class NotificationExperienceLogicTest {

    private val taipeiTz: TimeZone = TimeZone.getTimeZone("Asia/Taipei")

    private fun millisAt(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(taipeiTz).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `cross-midnight quiet hours matches late night and early morning boundaries accurately`() {
        val settings = NotificationSettings(
            quietHoursEnabled = true,
            quietHoursStartHour = 22,
            quietHoursStartMinute = 0,
            quietHoursEndHour = 7,
            quietHoursEndMinute = 0
        )

        assertFalse(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 8, 21, 59), settings, taipeiTz))
        assertTrue(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 8, 22, 0), settings, taipeiTz))
        assertTrue(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 9, 2, 30), settings, taipeiTz))
        assertTrue(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 9, 6, 59), settings, taipeiTz))
        assertFalse(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 9, 7, 0), settings, taipeiTz))
    }

    @Test
    fun `same-day quiet hours and disabled or equal bounds behave correctly`() {
        val afternoonQuiet = NotificationSettings(
            quietHoursEnabled = true,
            quietHoursStartHour = 13,
            quietHoursStartMinute = 0,
            quietHoursEndHour = 14,
            quietHoursEndMinute = 30
        )
        assertFalse(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 8, 12, 59), afternoonQuiet, taipeiTz))
        assertTrue(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 8, 13, 0), afternoonQuiet, taipeiTz))
        assertTrue(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 8, 14, 29), afternoonQuiet, taipeiTz))
        assertFalse(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 8, 14, 30), afternoonQuiet, taipeiTz))

        val disabled = afternoonQuiet.copy(quietHoursEnabled = false)
        assertFalse(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 8, 13, 30), disabled, taipeiTz))

        val equalBounds = afternoonQuiet.copy(quietHoursEndHour = 13, quietHoursEndMinute = 0)
        assertFalse(NotificationExperienceLogic.isWithinQuietHours(millisAt(2026, Calendar.DECEMBER, 8, 13, 0), equalBounds, taipeiTz))
    }

    @Test
    fun `calculateQuietHoursEndMillis advances to tomorrow morning when triggered before midnight`() {
        val settings = NotificationSettings(
            quietHoursEnabled = true,
            quietHoursStartHour = 22,
            quietHoursStartMinute = 0,
            quietHoursEndHour = 7,
            quietHoursEndMinute = 0,
            quietHoursBehavior = QuietHoursBehavior.DEFER
        )

        val lateNight = millisAt(2026, Calendar.DECEMBER, 8, 23, 15)
        val expectedNextMorning = millisAt(2026, Calendar.DECEMBER, 9, 7, 0)
        assertEquals(
            expectedNextMorning,
            NotificationExperienceLogic.calculateQuietHoursEndMillis(lateNight, settings, taipeiTz)
        )

        val earlyMorning = millisAt(2026, Calendar.DECEMBER, 9, 2, 10)
        assertEquals(
            expectedNextMorning,
            NotificationExperienceLogic.calculateQuietHoursEndMillis(earlyMorning, settings, taipeiTz)
        )
    }

    @Test
    fun `calculateNextDailyDigestTriggerAt schedules today when ahead and tomorrow when passed`() {
        val beforeDigest = millisAt(2026, Calendar.DECEMBER, 8, 8, 0)
        assertEquals(
            millisAt(2026, Calendar.DECEMBER, 8, 8, 30),
            NotificationExperienceLogic.calculateNextDailyDigestTriggerAt(8, 30, beforeDigest, taipeiTz)
        )

        val exactDigest = millisAt(2026, Calendar.DECEMBER, 8, 8, 30)
        assertEquals(
            millisAt(2026, Calendar.DECEMBER, 9, 8, 30),
            NotificationExperienceLogic.calculateNextDailyDigestTriggerAt(8, 30, exactDigest, taipeiTz)
        )
    }

    @Test
    fun `buildDailyDigestContent aggregates overdue, due today, and today time blocks while ignoring completed`() {
        val now = millisAt(2026, Calendar.DECEMBER, 8, 8, 30)
        val yesterday = millisAt(2026, Calendar.DECEMBER, 7, 0, 0)
        val today = millisAt(2026, Calendar.DECEMBER, 8, 0, 0)
        val tomorrow = millisAt(2026, Calendar.DECEMBER, 9, 0, 0)

        val todos = listOf(
            ToDo(
                id = 1,
                title = "繳水電費",
                dueDate = yesterday,
                priority = Priority.HIGH,
                subtasks = listOf(
                    Subtask(id = "s1", title = "查帳單", isCompleted = true),
                    Subtask(id = "s2", title = "轉帳", isCompleted = false)
                )
            ),
            ToDo(id = 2, title = "已完成逾期項目", dueDate = yesterday, isCompleted = true),
            ToDo(id = 3, title = "提交週報", dueDate = today, priority = Priority.MEDIUM),
            ToDo(id = 4, title = "明日項目", dueDate = tomorrow, priority = Priority.LOW)
        )
        val blocks = listOf(
            TimeBlock(id = 1, date = today, startTime = "09:30", endTime = "10:30", title = "站立會議"),
            TimeBlock(id = 2, date = today, startTime = "11:00", endTime = "12:00", title = "已完成行程", isCompleted = true),
            TimeBlock(id = 3, date = tomorrow, startTime = "10:00", endTime = "11:00", title = "明日會議")
        )

        val digest = NotificationExperienceLogic.buildDailyDigestContent(todos, blocks, now, taipeiTz)
        assertEquals(1, digest.overdueCount)
        assertEquals(1, digest.dueTodayCount)
        assertEquals(1, digest.todayTimeBlockCount)
        assertEquals("逾期 1 項 · 今日到期 1 項 · 今日行程 1 筆", digest.summaryText)
        assertEquals(3, digest.inboxLines.size)
        assertTrue(digest.inboxLines[0].contains("繳水電費（1/2）"))
        assertTrue(digest.inboxLines[1].contains("提交週報"))
        assertTrue(digest.inboxLines[2].contains("09:30 站立會議"))
    }

    @Test
    fun `buildDailyDigestContent falls back to encouraging copy when nothing is due`() {
        val now = millisAt(2026, Calendar.DECEMBER, 8, 8, 30)
        val digest = NotificationExperienceLogic.buildDailyDigestContent(emptyList(), emptyList(), now, taipeiTz)
        assertEquals(0, digest.overdueCount)
        assertEquals(0, digest.dueTodayCount)
        assertEquals(0, digest.todayTimeBlockCount)
        assertTrue(digest.inboxLines.isEmpty())
        assertTrue(digest.summaryText.contains("專注時光"))
    }

    @Test
    fun `buildRichReminderText appends linked todo priority and subtask progress`() {
        val linked = ToDo(
            id = 5,
            title = "簡報準備",
            priority = Priority.HIGH,
            subtasks = listOf(
                Subtask(id = "a", title = "大綱", isCompleted = true),
                Subtask(id = "b", title = "投影片", isCompleted = true),
                Subtask(id = "c", title = "排練", isCompleted = false)
            )
        )
        val rich = NotificationExperienceLogic.buildRichReminderText("下午兩點報告", linked)
        assertEquals("🔴 高優先 · 子步驟 2/3", rich.metaLine)
        assertEquals("🔴 高優先 · 子步驟 2/3 ｜ 下午兩點報告", rich.contentText)
        assertEquals("🔴 高優先 · 子步驟 2/3\n下午兩點報告", rich.bigText)

        val standalone = NotificationExperienceLogic.buildRichReminderText("記得喝水", null)
        assertNull(standalone.metaLine)
        assertEquals("記得喝水", standalone.contentText)
    }

    @Test
    fun `buildSettingsSummary reflects enabled digest, quiet hours, and exact alarm state`() {
        val settings = NotificationSettings(
            notificationsEnabled = true,
            dailyDigestEnabled = true,
            dailyDigestHour = 8,
            dailyDigestMinute = 30,
            quietHoursEnabled = true,
            quietHoursStartHour = 22,
            quietHoursStartMinute = 0,
            quietHoursEndHour = 7,
            quietHoursEndMinute = 0
        )
        assertEquals(
            "已開啟・摘要 08:30・勿擾 22:00–07:00",
            NotificationExperienceLogic.buildSettingsSummary(
                settings = settings,
                hasPermission = true,
                canScheduleExactAlarms = true
            )
        )
        assertTrue(
            NotificationExperienceLogic.buildSettingsSummary(
                settings = settings,
                hasPermission = true,
                canScheduleExactAlarms = false
            ).contains("精準鬧鐘未授權")
        )
        assertEquals(
            QuietHoursBehavior.DEFER,
            QuietHoursBehavior.fromString("defer")
        )
        assertEquals(
            QuietHoursBehavior.SILENT,
            QuietHoursBehavior.fromString("unknown_value")
        )
    }
}
