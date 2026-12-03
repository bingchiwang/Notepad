package com.example.notepad.data.local.entity

import com.example.notepad.data.local.DatabaseConverters
import com.example.notepad.widget.CalendarWidgetLogic
import com.example.notepad.widget.QuickNoteWidgetLogic
import com.example.notepad.widget.ToDoWidgetLogic
import com.example.notepad.widget.WidgetCategoryFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 記事回收桶（30 天保留規則）與待辦子任務拆解邏輯／編解碼／小工具整合單元測試
 */
class SubtaskAndTrashLogicTest {

    @Test
    fun `NoteTrashLogic calculates 30-day remaining days and expiration accurately`() {
        val trashedAt = 1_700_000_000_000L
        assertFalse(NoteTrashLogic.isExpired(null, trashedAt))
        assertFalse(NoteTrashLogic.isExpired(trashedAt, trashedAt + 29 * NoteTrashLogic.MILLIS_PER_DAY))
        assertTrue(NoteTrashLogic.isExpired(trashedAt, trashedAt + 30 * NoteTrashLogic.MILLIS_PER_DAY))

        assertEquals(30, NoteTrashLogic.remainingDays(trashedAt, trashedAt + 1_000L))
        assertEquals(1, NoteTrashLogic.remainingDays(trashedAt, trashedAt + 29 * NoteTrashLogic.MILLIS_PER_DAY + 3_600_000L))
        assertEquals(0, NoteTrashLogic.remainingDays(trashedAt, trashedAt + 30 * NoteTrashLogic.MILLIS_PER_DAY))
        assertEquals("剩餘 30 天自動清除", NoteTrashLogic.formatRemainingLabel(trashedAt, trashedAt + 1_000L))
        assertEquals("即將自動永久清除", NoteTrashLogic.formatRemainingLabel(trashedAt, trashedAt + 31 * NoteTrashLogic.MILLIS_PER_DAY))
    }

    @Test
    fun `SubtaskLogic handles add toggle rename move remove progress and recurrence reset`() {
        var list = emptyList<Subtask>()
        list = SubtaskLogic.addSubtask(list, "   ") // 空白忽略
        assertTrue(list.isEmpty())

        list = SubtaskLogic.addSubtask(list, "  準備簡報  ", id = "s1")
        list = SubtaskLogic.addSubtask(list, "確認數據", id = "s2")
        list = SubtaskLogic.addSubtask(list, "寄出通知", id = "s3")
        assertEquals(listOf("準備簡報", "確認數據", "寄出通知"), list.map { it.title })

        list = SubtaskLogic.toggleSubtask(list, "s1")
        list = SubtaskLogic.toggleSubtask(list, "s3")
        val progress = SubtaskLogic.computeProgress(list)
        assertEquals(2, progress.completedCount)
        assertEquals(3, progress.totalCount)
        assertEquals("2/3", progress.summaryLabel)
        assertFalse(progress.isAllCompleted)

        list = SubtaskLogic.moveSubtask(list, 2, 0)
        assertEquals(listOf("s3", "s1", "s2"), list.map { it.id })

        list = SubtaskLogic.renameSubtask(list, "s2", "確認 Q4 數據")
        assertEquals("確認 Q4 數據", list.last().title)

        // 重複任務下期應保留步驟標題與順序、產生新 ID 並全數重置為未完成
        val nextOccurrenceSubtasks = SubtaskLogic.resetForNextOccurrence(list)
        assertEquals(list.map { it.title }, nextOccurrenceSubtasks.map { it.title })
        assertTrue(nextOccurrenceSubtasks.none { it.isCompleted })
        assertNotEquals(list.first().id, nextOccurrenceSubtasks.first().id)

        list = SubtaskLogic.removeSubtask(list, "s1")
        assertEquals(2, list.size)
    }

    @Test
    fun `SubtaskCodec and DatabaseConverters round-trip JSON and cloud payloads safely`() {
        val original = listOf(
            Subtask(id = "a1", title = "第一步驟 \"引號\"", isCompleted = true),
            Subtask(id = "a2", title = "第二步驟\n換行", isCompleted = false)
        )
        val converters = DatabaseConverters()
        val json = converters.fromSubtasks(original)
        val restored = converters.toSubtasks(json)
        assertEquals(original, restored)

        // 異常與空白 JSON 應安全退回空清單
        assertTrue(converters.toSubtasks(null).isEmpty())
        assertTrue(converters.toSubtasks("").isEmpty())
        assertTrue(converters.toSubtasks("{invalid-json").isEmpty())

        // 雲端同步 payload 雙向轉換
        val payload = SubtaskCodec.toPayloadList(original)
        assertEquals(original, SubtaskCodec.fromPayload(payload))
    }

    @Test
    fun `widgets exclude trashed notes and show subtask progress on active todos`() {
        val now = 1_763_193_600_000L // 2025-11-15
        val activeNote = Note(id = 1, title = "有效記事", createdAt = now, updatedAt = now, deletedAt = null)
        val trashedNote = Note(id = 2, title = "已進回收桶", createdAt = now, updatedAt = now, deletedAt = now)

        val quickState = QuickNoteWidgetLogic.resolveWidgetState(
            notes = listOf(activeNote, trashedNote),
            categories = emptyList(),
            requestedFilter = WidgetCategoryFilter.All
        )
        assertEquals(listOf(1), quickState.notes.map { it.id })

        val calState = CalendarWidgetLogic.resolveMonthGrid(
            year = 2025,
            month = 11,
            notes = listOf(activeNote, trashedNote),
            todos = emptyList(),
            todayMillis = now
        )
        val allVisibleNoteIds = calState.cells.flatMap { it.visibleEvents }.map { it.id }
        assertTrue(1 in allVisibleNoteIds)
        assertFalse(2 in allVisibleNoteIds)

        val todoWithSubtasks = ToDo(
            id = 10,
            title = "季度專案",
            tag = "工作",
            priority = Priority.HIGH,
            subtasks = listOf(
                Subtask(id = "1", title = "步驟一", isCompleted = true),
                Subtask(id = "2", title = "步驟二", isCompleted = true),
                Subtask(id = "3", title = "步驟三", isCompleted = false)
            )
        )
        val todoState = ToDoWidgetLogic.resolveActiveTasks(todos = listOf(todoWithSubtasks), todayMillis = now)
        assertEquals("☑ 2/3 · #工作", todoState.items.single().tagText)
    }
}
