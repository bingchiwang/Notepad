package com.example.notepad.search

import com.example.notepad.data.local.entity.Note
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.Subtask
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.local.entity.TimetableCourse
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.local.entity.TimetableState
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.widget.QuickNoteWidgetContract
import com.example.notepad.widget.WidgetDeepLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GlobalSearchLogic] 與 App Shortcuts 深層連結單元測試
 */
class GlobalSearchLogicTest {

    @Test
    fun `search spans all five modules excludes trashed notes matches subtasks and deduplicates timetable`() {
        val notes = listOf(
            Note(id = 1, title = "演算法筆記", content = "動態規劃整理", updatedAt = 100L),
            Note(id = 2, title = "已刪除演算法", content = "回收桶", deletedAt = 50L, updatedAt = 200L)
        )
        val todos = listOf(
            ToDo(
                id = 10,
                title = "準備期末考",
                subtasks = listOf(Subtask(id = "s1", title = "刷演算法題目")),
                updatedAt = 300L
            )
        )
        val reminders = listOf(
            Reminder(id = 20, title = "繳交演算法作業", triggerAt = 400L)
        )
        val semester = TimetableLogic.defaultSemester(
            courses = mapOf(
                TimetableLogic.cellKey(0, 1) to TimetableCourse(0, 1, "演算法", location = "資工館", groupId = "g-algo"),
                TimetableLogic.cellKey(1, 1) to TimetableCourse(1, 1, "演算法", location = "資工館", groupId = "g-algo")
            )
        )
        val timetable = TimetableState(semesters = listOf(semester), activeSemesterId = semester.id, updatedAt = 500L)
        val blocks = listOf(
            TimeBlock(id = 30, date = 600L, startTime = "14:00", endTime = "16:00", title = "演算法自習")
        )

        val all = GlobalSearchLogic.search(
            query = "演算法",
            notes = notes,
            todos = todos,
            reminders = reminders,
            timetableState = timetable,
            timeBlocks = blocks
        )
        // 5 模組各 1 筆（排除回收桶記事 id=2，且同門兩節課依 groupId 去重為 1 筆）
        assertEquals(5, all.size)
        assertTrue(all.none { it.noteId == 2 })
        assertEquals(
            setOf(
                GlobalSearchScope.NOTE,
                GlobalSearchScope.TODO,
                GlobalSearchScope.REMINDER,
                GlobalSearchScope.TIMETABLE,
                GlobalSearchScope.SCHEDULE
            ),
            all.map { it.scope }.toSet()
        )
        // 子任務命中應顯示於 snippet
        val todoHit = all.first { it.scope == GlobalSearchScope.TODO }
        assertTrue(todoHit.snippet.contains("刷演算法題目"))

        // 多關鍵字 AND 篩選與單一範圍篩選
        val multi = GlobalSearchLogic.search(query = "演算法 資工館", timetableState = timetable)
        assertEquals(1, multi.size)
        assertEquals(GlobalSearchScope.TIMETABLE, multi.first().scope)

        val onlyNotes = GlobalSearchLogic.search(query = "演算法", scope = GlobalSearchScope.NOTE, notes = notes, todos = todos)
        assertEquals(1, onlyNotes.size)
    }

    @Test
    fun `voice quick note shortcut deep link preserves autoLaunchVoice flag`() {
        val parsed = QuickNoteWidgetContract.parseWidgetDeepLink(
            action = QuickNoteWidgetContract.ACTION_CREATE_NOTE,
            autoLaunchVoice = true
        )
        assertEquals(WidgetDeepLink.CreateNote(autoLaunchVoice = true), parsed)
    }
}
