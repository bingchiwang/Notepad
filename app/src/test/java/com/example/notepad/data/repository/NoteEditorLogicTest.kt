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

    @Test
    fun `toggleBold and toggleItalic unwrap cleanly and stack into bold-italic without star collisions`() {
        // 1. 粗體開關往返：hello world -> hello **world** -> hello world
        val bolded = NoteEditorLogic.toggleBold("hello world", 6, 11)
        assertEquals("hello **world**", bolded.text)
        assertEquals(8, bolded.selectionStart)
        assertEquals(13, bolded.selectionEnd)
        assertTrue(NoteEditorLogic.detectActiveFormats(bolded.text, bolded.selectionStart, bolded.selectionEnd).isBold)
        assertFalse(NoteEditorLogic.detectActiveFormats(bolded.text, bolded.selectionStart, bolded.selectionEnd).isItalic)

        val unbolded = NoteEditorLogic.toggleBold(bolded.text, bolded.selectionStart, bolded.selectionEnd)
        assertEquals("hello world", unbolded.text)
        assertEquals(6, unbolded.selectionStart)
        assertEquals(11, unbolded.selectionEnd)

        // 2. 斜體開關往返：不再誤變為 **world**
        val italicized = NoteEditorLogic.toggleItalic("hello world", 6, 11)
        assertEquals("hello *world*", italicized.text)
        val unitalicized = NoteEditorLogic.toggleItalic(italicized.text, italicized.selectionStart, italicized.selectionEnd)
        assertEquals("hello world", unitalicized.text)

        // 3. 粗體＋斜體自由疊加與獨立解除：world -> **world** -> ***world*** -> *world* -> world
        val bothFromBold = NoteEditorLogic.toggleItalic(bolded.text, bolded.selectionStart, bolded.selectionEnd)
        assertEquals("hello ***world***", bothFromBold.text)
        val bothFormats = NoteEditorLogic.detectActiveFormats(
            bothFromBold.text,
            bothFromBold.selectionStart,
            bothFromBold.selectionEnd
        )
        assertTrue(bothFormats.isBold)
        assertTrue(bothFormats.isItalic)

        val onlyItalic = NoteEditorLogic.toggleBold(bothFromBold.text, bothFromBold.selectionStart, bothFromBold.selectionEnd)
        assertEquals("hello *world*", onlyItalic.text)
        val backPlain = NoteEditorLogic.toggleItalic(onlyItalic.text, onlyItalic.selectionStart, onlyItalic.selectionEnd)
        assertEquals("hello world", backPlain.text)

        // 4. 反向順序疊加：world -> *world* -> ***world*** -> **world** -> world
        val bothFromItalic = NoteEditorLogic.toggleBold(italicized.text, italicized.selectionStart, italicized.selectionEnd)
        assertEquals("hello ***world***", bothFromItalic.text)
        val onlyBold = NoteEditorLogic.toggleItalic(bothFromItalic.text, bothFromItalic.selectionStart, bothFromItalic.selectionEnd)
        assertEquals("hello **world**", onlyBold.text)
        assertEquals("hello world", NoteEditorLogic.toggleBold(onlyBold.text, onlyBold.selectionStart, onlyBold.selectionEnd).text)

        // 5. 使用者連同星號一起框選 `**world**` 再點粗體也能正常解除
        val unwrapIncludedMarkers = NoteEditorLogic.toggleBold("hello **world**", 6, 15)
        assertEquals("hello world", unwrapIncludedMarkers.text)
    }

    @Test
    fun `nested bold-italic toggle splits merges and exits cursor cleanly`() {
        // 1. 於粗體中間區段加斜體並再次取消：**555AAASSS** -> **555*AAA*SSS** -> **555AAASSS**
        val nestedItalic = NoteEditorLogic.toggleItalic("**555AAASSS**", 5, 8)
        assertEquals("**555*AAA*SSS**", nestedItalic.text)
        val nestedUnitalic = NoteEditorLogic.toggleItalic(
            nestedItalic.text,
            nestedItalic.selectionStart,
            nestedItalic.selectionEnd
        )
        assertEquals("**555AAASSS**", nestedUnitalic.text)

        // 2. 於粗體中間區段解除粗體（保留斜體）後再加回粗體：精準可逆、不產生 *****
        val splitBold = NoteEditorLogic.toggleBold(
            nestedItalic.text,
            nestedItalic.selectionStart,
            nestedItalic.selectionEnd
        )
        assertEquals("**555***AAA***SSS**", splitBold.text)
        val remergedBold = NoteEditorLogic.toggleBold(
            splitBold.text,
            splitBold.selectionStart,
            splitBold.selectionEnd
        )
        assertEquals("**555*AAA*SSS**", remergedBold.text)

        // 3. 游標停在閉合星號前（`**555|**`）再點粗體應順暢移出粗體，而非插入重疊星號
        val exitedBold = NoteEditorLogic.toggleBold("**555**", 5, 5)
        assertEquals("**555**", exitedBold.text)
        assertEquals(7, exitedBold.selectionStart)
        assertEquals(7, exitedBold.selectionEnd)

        // 4. 游標緊貼閉合星號後（`*AAA*|`）再點斜體應安全併入區段，避免產生 `*AAA**斜體*` 碰撞
        val mergedCollapsed = NoteEditorLogic.toggleItalic("*AAA*", 5, 5, placeholder = "斜體")
        assertEquals("*AAA斜體*", mergedCollapsed.text)
        assertEquals(4, mergedCollapsed.selectionStart)
        assertEquals(6, mergedCollapsed.selectionEnd)
    }

    @Test
    fun `markdownParser handles bold italic bold-italic nesting adjacency code and combined heading checklist`() {
        fun visibleTextAndStyles(input: String): List<Triple<String, Boolean, Boolean>> {
            return NoteMarkdownParser.parseInline(input)
                .filterNot { it.isSyntaxMarker }
                .map { seg -> Triple(input.substring(seg.startIndex, seg.endIndex), seg.isBold, seg.isItalic) }
        }

        // 粗斜體 ***AAA***
        assertEquals(
            listOf(Triple("AAA", true, true)),
            visibleTextAndStyles("***AAA***")
        )

        // 巢狀粗體包斜體 **555*AAA*SSS**
        assertEquals(
            listOf(
                Triple("555", true, false),
                Triple("AAA", true, true),
                Triple("SSS", true, false)
            ),
            visibleTextAndStyles("**555*AAA*SSS**")
        )

        // 巢狀斜體包粗體 *555**AAA**SSS*
        assertEquals(
            listOf(
                Triple("555", false, true),
                Triple("AAA", true, true),
                Triple("SSS", false, true)
            ),
            visibleTextAndStyles("*555**AAA**SSS*")
        )

        // 緊鄰粗體與斜體 **555***AAA* 與 *AAA***555**
        assertEquals(
            listOf(Triple("555", true, false), Triple("AAA", false, true)),
            visibleTextAndStyles("**555***AAA*")
        )
        assertEquals(
            listOf(Triple("AAA", false, true), Triple("555", true, false)),
            visibleTextAndStyles("*AAA***555**")
        )

        // 中文標點包夾與行內程式碼防誤拆
        assertEquals(
            listOf(
                Triple("這是", false, false),
                Triple("「重點」", true, false),
                Triple("測試", false, false)
            ),
            visibleTextAndStyles("這是**「重點」**測試")
        )
        assertEquals("2 * 3 * 4", NoteMarkdownParser.stripInlineMarkdown("2 * 3 * 4"))
        assertEquals("*not italic*", NoteMarkdownParser.stripInlineMarkdown("`*not italic*`"))

        // 複合行 `## - [ ] **555*AAA*SSS**` 解析與勾選切換
        val parsedCombined = NoteMarkdownParser.parseLine("## - [ ] **555*AAA*SSS**")
        assertEquals(2, parsedCombined.headingLevel)
        assertTrue(parsedCombined.isChecklist)
        assertFalse(parsedCombined.isChecked)
        assertEquals("**555*AAA*SSS**", parsedCombined.body)

        val toggledCombined = NoteEditorLogic.toggleChecklistAtLine("## - [ ] **555*AAA*SSS**", 0)
        assertEquals("## - [x] **555*AAA*SSS**", toggledCombined)
        assertEquals("☐ 555AAASSS", NoteEditorLogic.toPlainPreviewText("## - [ ] **555*AAA*SSS**"))
    }
}
