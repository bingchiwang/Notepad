package com.example.notepad.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NoteUndoRedoHistory] 與 [NoteEditorLogic] 單元測試：
 * 驗證連續輸入合併與強制快照、復原／重做分支清除、字數與核取統計、Markdown 格式與分享輸出。
 */
class NoteEditorLogicTest {

    @Test
    fun `undoRedoHistory coalesces rapid single-char typing and respects forced snapshots`() {
        val history = NoteUndoRedoHistory(maxDepth = 5, coalesceWindowMillis = 500L)
        history.reset("")
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)

        // 500ms 內連續單字元輸入應合併為同一快照
        history.record("a", 1, nowMillis = 100L)
        history.record("ab", 2, nowMillis = 250L)
        history.record("abc", 3, nowMillis = 400L)
        assertTrue(history.canUndo)
        assertEquals("", history.undo()?.text)
        assertFalse(history.canUndo)
        assertEquals("abc", history.redo()?.text)

        // 超過視窗或強制快照會獨立成步，且新輸入會丟棄舊 redo 分支
        history.record("abc def", 7, nowMillis = 1500L, forceSnapshot = true)
        assertEquals("abc", history.undo()?.text)
        history.record("abc!", 4, nowMillis = 2500L, forceSnapshot = true)
        assertFalse(history.canRedo)
        assertNull(history.redo())
    }

    @Test
    fun `computeStats counts non-whitespace chars lines checklist progress and read time`() {
        val empty = NoteEditorLogic.computeStats("", "")
        assertEquals(0, empty.nonWhitespaceChars)
        assertEquals(0, empty.lineCount)
        assertEquals(0, empty.estimatedReadMinutes)

        val content = "## 今日重點\n- [x] 完成報表\n- [ ] 寄出信件\nHello world"
        val stats = NoteEditorLogic.computeStats("標題", content)
        assertEquals(4, stats.lineCount)
        assertEquals(1, stats.checklistDone)
        assertEquals(2, stats.checklistTotal)
        assertEquals(1, stats.estimatedReadMinutes)
        assertTrue(stats.nonWhitespaceChars > 20)
    }

    @Test
    fun `formatting checklist toggle and share export produce clean Markdown and plain text`() {
        val wrapped = NoteEditorLogic.wrapSelection("hello world", 6, 11, "**")
        assertEquals("hello **world**", wrapped.text)
        assertEquals(8, wrapped.selectionStart)
        assertEquals(13, wrapped.selectionEnd)

        val inserted = NoteEditorLogic.wrapSelection("hi ", 3, 3, "*", placeholder = "斜體")
        assertEquals("hi *斜體*", inserted.text)
        assertEquals(4, inserted.selectionStart)
        assertEquals(6, inserted.selectionEnd)

        val headed = NoteEditorLogic.toggleLinePrefix("第一行\n第二行", 5, "## ")
        assertEquals("第一行\n## 第二行", headed.text)
        val unheaded = NoteEditorLogic.toggleLinePrefix(headed.text, headed.selectionStart, "## ")
        assertEquals("第一行\n第二行", unheaded.text)

        val toggled = NoteEditorLogic.toggleChecklistAtLine("- [ ] 買牛奶\n- [x] 運動", 0)
        assertEquals("- [x] 買牛奶\n- [x] 運動", toggled)

        val md = NoteEditorLogic.buildShareText("清單", "## 標題\n**重點** `code`\n- [x] 已做\n- [ ] 未做", asMarkdown = true)
        assertTrue(md.startsWith("# 清單\n\n## 標題"))
        val plain = NoteEditorLogic.buildShareText("清單", "## 標題\n**重點** `code`\n- [x] 已做\n- [ ] 未做", asMarkdown = false)
        assertEquals("清單\n\n標題\n重點 code\n☑ 已做\n☐ 未做", plain)
    }
}
