package com.example.notepad.data.local.entity

import com.example.notepad.calendar.LunarDate
import com.example.notepad.data.sync.CloudSyncDocument
import com.example.notepad.data.sync.IcsCalendarExporter
import com.example.notepad.data.sync.SyncDocumentMapper
import com.example.notepad.reminder.TimetableReminderLogic
import com.example.notepad.widget.TimetableWidgetLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

/**
 * 課表週末擴充、排程複製／範本／重疊偵測與提醒獨立重複規則（含農曆每年）單元測試
 */
class P1TimetableScheduleAndReminderTest {

    @Test
    fun `timetable weekend toggle preserves hidden courses, updates codec, widget, reminders, and ICS export`() {
        var state = TimetableLogic.defaultState()
        assertFalse(state.includeWeekend)
        assertEquals(5, state.dayCount)
        assertFalse(TimetableLogic.isValidCoordinate(0, 6, 12))

        state = TimetableLogic.setIncludeWeekend(state, true, nowMillis = 100L)
        assertTrue(state.includeWeekend)
        assertEquals(7, state.dayCount)
        state = TimetableLogic.upsertCourse(state, 0, 1, "微積分", nowMillis = 101L)
        state = TimetableLogic.upsertCourse(state, 0, 6, "週末羽球", location = "體育館", nowMillis = 102L)
        state = TimetableLogic.upsertCourse(state, 1, 7, "日文會話", nowMillis = 103L)
        assertEquals(3, state.visibleCourses.size)

        // JSON 與雲端 Payload 往返完整保留 includeWeekend 與週末課程
        val decodedJson = TimetableCodec.decodeStateFromJson(TimetableCodec.encodeStateToJson(state))
        assertTrue(decodedJson.includeWeekend)
        assertEquals("週末羽球", decodedJson.getCourse(0, 6)?.courseName)
        assertEquals("日文會話", decodedJson.getCourse(1, 7)?.courseName)

        val decodedCloud = TimetableCodec.stateFromCloudPayload(TimetableCodec.toCloudPayload(state))
        assertTrue(decodedCloud.includeWeekend)
        assertEquals("日文會話", decodedCloud.getCourse(1, 7)?.courseName)

        // 小工具與提醒／ICS 皆支援 7 天
        val widgetState = TimetableWidgetLogic.resolveWidgetState(state, todayWeekday = 6)
        assertEquals(7, widgetState.dayCount)
        assertEquals(7, widgetState.weekRows.first().cells.size)
        assertEquals(7, TimetableWidgetLogic.shiftWeekday(6, 1, 7))
        assertEquals(1, TimetableWidgetLogic.shiftWeekday(7, 1, 7))

        val taipei = TimeZone.getTimeZone("Asia/Taipei")
        val satMorning = Calendar.getInstance(taipei).apply {
            clear()
            set(2026, Calendar.DECEMBER, 19, 7, 0, 0) // 週六
        }.timeInMillis
        val nextClass = TimetableReminderLogic.findNextClassOccurrence(state.activeSemester, 10, satMorning, taipei)
        assertEquals("週末羽球", nextClass?.courseName)

        val ics = IcsCalendarExporter.exportTimetableToIcs(state.activeSemester, satMorning, weekCount = 4, timeZone = taipei)
        assertTrue(ics.contains("BYDAY=SA;COUNT=4"))
        assertTrue(ics.contains("BYDAY=SU;COUNT=4"))

        // 關閉週末：隱藏週末課程但完整保留資料，重新開啟即還原
        val hidden = TimetableLogic.setIncludeWeekend(state, false, nowMillis = 200L)
        assertEquals(1, hidden.visibleCourses.size)
        assertEquals(3, hidden.courses.size)
        val hiddenIcs = IcsCalendarExporter.exportTimetableToIcs(hidden.activeSemester, satMorning, weekCount = 4, timeZone = taipei)
        assertFalse(hiddenIcs.contains("BYDAY=SA"))

        val reopened = TimetableLogic.setIncludeWeekend(hidden, true, nowMillis = 201L)
        assertEquals(3, reopened.visibleCourses.size)
        assertEquals("週末羽球", reopened.getCourse(0, 6)?.courseName)
    }

    @Test
    fun `schedule planning detects overlaps, ignores adjacent ranges, copies previous day, and builds templates`() {
        assertTrue(SchedulePlanningLogic.isValidTimeRange("09:00", "10:00"))
        assertFalse(SchedulePlanningLogic.isValidTimeRange("10:00", "10:00"))
        assertFalse(SchedulePlanningLogic.isValidTimeRange("11:00", "09:30"))
        assertNull(SchedulePlanningLogic.parseMinutes("25:00"))

        val b1 = TimeBlock(id = 1, date = 1000L, startTime = "09:00", endTime = "10:00", title = "A", isCompleted = true)
        val b2 = TimeBlock(id = 2, date = 1000L, startTime = "10:00", endTime = "11:00", title = "B") // 相鄰不重疊
        val b3 = TimeBlock(id = 3, date = 1000L, startTime = "09:30", endTime = "10:30", title = "C") // 與 A、B 皆重疊
        val existing = listOf(b1, b2, b3)

        assertTrue(SchedulePlanningLogic.findOverlappingBlocks("11:00", "12:00", existing).isEmpty())
        assertEquals(listOf(b1, b3), SchedulePlanningLogic.findOverlappingBlocks("09:15", "09:45", existing))
        assertEquals(listOf(b1), SchedulePlanningLogic.findOverlappingBlocks("09:15", "09:45", existing, excludeBlockId = 3))
        assertEquals(setOf(1, 2, 3), SchedulePlanningLogic.findOverlappingIds(existing))
        assertTrue(SchedulePlanningLogic.findOverlappingIds(listOf(b1, b2)).isEmpty())

        val copied = SchedulePlanningLogic.buildCopiedBlocksForDate(listOf(b1), targetDateMillis = 2000L, nowMillis = 999L)
        assertEquals(1, copied.size)
        assertEquals(0, copied[0].id)
        assertEquals(2000L, copied[0].date)
        assertFalse(copied[0].isCompleted)
        assertNotEquals(b1.syncId, copied[0].syncId)
        assertEquals(SyncStatus.PENDING_UPLOAD, copied[0].syncStatus)

        assertEquals(3, SchedulePlanningLogic.BUILT_IN_TEMPLATES.size)
        val fromTemplate = SchedulePlanningLogic.buildBlocksFromTemplate(
            SchedulePlanningLogic.BUILT_IN_TEMPLATES.first(),
            targetDateMillis = 3000L
        )
        assertEquals(SchedulePlanningLogic.BUILT_IN_TEMPLATES.first().items.size, fromTemplate.size)
        assertTrue(fromTemplate.all { it.date == 3000L && !it.isCompleted })
    }

    @Test
    fun `reminder recurrence calculates solar rules and lunar yearly with leap and small-month fallbacks`() {
        val taipei = TimeZone.getTimeZone("Asia/Taipei")
        fun millisOf(y: Int, m: Int, d: Int, h: Int = 9, min: Int = 0): Long = Calendar.getInstance(taipei).apply {
            clear()
            set(y, m - 1, d, h, min, 0)
        }.timeInMillis

        val none = Reminder(title = "單次", triggerAt = millisOf(2026, 12, 17))
        assertNull(ReminderRecurrenceLogic.computeNextTriggerAt(none, timeZone = taipei))

        // 每月 31 日遇 2 月夾限 28 日
        val monthly = Reminder(
            title = "月結",
            triggerAt = millisOf(2026, 1, 31, 8, 30),
            recurrenceType = ReminderRecurrenceType.MONTHLY
        )
        assertEquals(millisOf(2026, 2, 28, 8, 30), ReminderRecurrenceLogic.computeNextTriggerAt(monthly, timeZone = taipei))

        // 每年 2/29 遇平年夾限 2/28
        val yearly = Reminder(
            title = "閏日",
            triggerAt = millisOf(2024, 2, 29, 9, 0),
            recurrenceType = ReminderRecurrenceType.YEARLY
        )
        assertEquals(millisOf(2025, 2, 28, 9, 0), ReminderRecurrenceLogic.computeNextTriggerAt(yearly, timeZone = taipei))

        // 農曆每年（2026-02-17 正月初一 -> 2027-02-06 正月初一）
        val cny2026 = Reminder(
            title = "過年",
            triggerAt = millisOf(2026, 2, 17, 9, 0),
            recurrenceType = ReminderRecurrenceType.LUNAR_YEARLY,
            lunarMonth = 1,
            lunarDay = 1
        )
        assertEquals("🔁 農曆正月初一", ReminderRecurrenceLogic.formatRuleLabel(cny2026))
        assertEquals(millisOf(2027, 2, 6, 9, 0), ReminderRecurrenceLogic.computeNextTriggerAt(cny2026, timeZone = taipei))

        // 閏月與三十小月回退（以可控假 provider 精準驗證）
        val leapSmallProvider: (Date) -> LunarDate = { date ->
            val c = Calendar.getInstance(taipei).apply { time = date }
            when {
                c.get(Calendar.YEAR) == 2026 && c.get(Calendar.MONTH) == Calendar.DECEMBER && c.get(Calendar.DAY_OF_MONTH) == 20 ->
                    LunarDate(2026, 6, 29, isLeapMonth = false)
                else -> LunarDate(2026, 5, 1, isLeapMonth = false)
            }
        }
        val leapSmallReminder = Reminder(
            title = "閏六月三十",
            triggerAt = millisOf(2026, 12, 1, 9, 0),
            recurrenceType = ReminderRecurrenceType.LUNAR_YEARLY,
            lunarMonth = 6,
            lunarDay = 30,
            lunarIsLeapMonth = true
        )
        assertEquals(
            millisOf(2026, 12, 20, 9, 0),
            ReminderRecurrenceLogic.computeNextTriggerAt(leapSmallReminder, lunarDateProvider = leapSmallProvider, timeZone = taipei)
        )
    }

    @Test
    fun `sync document mapper round-trips reminder recurrence and defaults legacy snapshots`() {
        val original = Reminder(
            id = 7,
            title = "媽媽生日",
            triggerAt = 1_800_000_000_000L,
            recurrenceType = ReminderRecurrenceType.LUNAR_YEARLY,
            lunarMonth = 8,
            lunarDay = 15,
            lunarIsLeapMonth = false
        )
        val doc = SyncDocumentMapper.toDocument(original, linkedToDoSyncId = null)
        val restored = SyncDocumentMapper.toReminder(doc, existingId = 7, todoSyncIdToId = emptyMap())!!
        assertEquals(ReminderRecurrenceType.LUNAR_YEARLY, restored.recurrenceType)
        assertEquals(8, restored.lunarMonth)
        assertEquals(15, restored.lunarDay)
        assertFalse(restored.lunarIsLeapMonth)

        // 舊版快照缺欄安全回退 NONE / null / false
        val legacyDoc = CloudSyncDocument(
            entityType = SyncEntityType.REMINDER,
            syncId = "legacy-rem",
            updatedAt = 100L,
            isDeleted = false,
            payload = mapOf("title" to "舊提醒", "triggerAt" to 200L)
        )
        val legacyRestored = SyncDocumentMapper.toReminder(legacyDoc, existingId = 0, todoSyncIdToId = emptyMap())!!
        assertEquals(ReminderRecurrenceType.NONE, legacyRestored.recurrenceType)
        assertNull(legacyRestored.lunarMonth)
        assertNull(legacyRestored.lunarDay)
        assertFalse(legacyRestored.lunarIsLeapMonth)
    }
}
