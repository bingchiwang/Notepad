package com.example.notepad.data.repository

import kotlin.math.abs

/**
 * 記事內文復原／重做快照（含游標位置）
 */
data class NoteTextSnapshot(
    val text: String,
    val cursor: Int
)

/**
 * 輕量記事編輯歷程堆疊（含連續單字輸入合併與最大深度上限，避免記憶體無限制膨脹）
 */
class NoteUndoRedoHistory(
    private val maxDepth: Int = DEFAULT_MAX_DEPTH,
    private val coalesceWindowMillis: Long = DEFAULT_COALESCE_WINDOW_MILLIS
) {
    private val stack = ArrayDeque<NoteTextSnapshot>()
    private var currentIndex: Int = -1
    private var lastRecordAtMillis: Long = 0L

    val canUndo: Boolean
        get() = currentIndex > 0

    val canRedo: Boolean
        get() = currentIndex in 0 until (stack.size - 1)

    fun reset(text: String, cursor: Int = text.length) {
        stack.clear()
        stack.addLast(NoteTextSnapshot(text, cursor.coerceIn(0, text.length)))
        currentIndex = 0
        lastRecordAtMillis = 0L
    }

    /**
     * 記錄新編輯快照：
     * - 短時間內（預設 500ms）且僅單字元增減（無換行）時合併覆蓋頂端快照，使復原以語意段落為單位
     * - 執行格式套用、語音插入、核取切換或大量刪除時傳入 `forceSnapshot = true` 強制獨立成步
     */
    fun record(
        text: String,
        cursor: Int = text.length,
        nowMillis: Long = System.currentTimeMillis(),
        forceSnapshot: Boolean = false
    ) {
        val safeCursor = cursor.coerceIn(0, text.length)
        if (currentIndex < 0) {
            reset(text, safeCursor)
            lastRecordAtMillis = nowMillis
            return
        }
        val current = stack[currentIndex]
        if (current.text == text) return

        // 若正位於歷史中段，丟棄後續重做分支
        while (stack.size - 1 > currentIndex) {
            stack.removeLast()
        }

        val lengthDelta = abs(text.length - current.text.length)
        val hasNewlineChange = text.count { it == '\n' } != current.text.count { it == '\n' }
        val shouldCoalesce = !forceSnapshot &&
            currentIndex > 0 &&
            lengthDelta <= 1 &&
            !hasNewlineChange &&
            (nowMillis - lastRecordAtMillis) in 0L..coalesceWindowMillis

        val snapshot = NoteTextSnapshot(text, safeCursor)
        if (shouldCoalesce) {
            stack[currentIndex] = snapshot
        } else {
            stack.addLast(snapshot)
            currentIndex = stack.size - 1
            while (stack.size > maxDepth) {
                stack.removeFirst()
                currentIndex = (currentIndex - 1).coerceAtLeast(0)
            }
        }
        lastRecordAtMillis = nowMillis
    }

    fun undo(): NoteTextSnapshot? {
        if (!canUndo) return null
        currentIndex--
        return stack[currentIndex]
    }

    fun redo(): NoteTextSnapshot? {
        if (!canRedo) return null
        currentIndex++
        return stack[currentIndex]
    }

    companion object {
        const val DEFAULT_MAX_DEPTH = 50
        const val DEFAULT_COALESCE_WINDOW_MILLIS = 500L
    }
}

/**
 * 記事即時字數與閱讀時間統計（兼顧中文字與英文單字）
 */
data class NoteTextStats(
    val nonWhitespaceChars: Int,
    val totalChars: Int,
    val lineCount: Int,
    val checklistDone: Int,
    val checklistTotal: Int,
    val estimatedReadMinutes: Int
)

/**
 * Markdown 格式套用結果（回傳更新後文字與新選取起訖索引）
 */
data class FormattedTextResult(
    val text: String,
    val selectionStart: Int,
    val selectionEnd: Int
)

/**
 * 記事編輯器進階純邏輯（字數統計、Markdown 格式套用、純文字／Markdown 分享輸出）
 */
object NoteEditorLogic {

    private const val CHARS_PER_MINUTE = 300
    private val CHECKLIST_UNCHECKED_REGEX = Regex("^(\\s*)- \\[ \\] (.*)$")
    private val CHECKLIST_CHECKED_REGEX = Regex("^(\\s*)- \\[[xX]\\] (.*)$")
    private val HEADING_PREFIX_REGEX = Regex("^#{1,6}\\s+")
    private val QUOTE_PREFIX_REGEX = Regex("^>\\s?")
    private val INLINE_BOLD_REGEX = Regex("\\*\\*(.+?)\\*\\*")
    private val INLINE_ITALIC_REGEX = Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)")
    private val INLINE_CODE_REGEX = Regex("`([^`]+)`")

    fun computeStats(title: String, content: String): NoteTextStats {
        val combined = buildString {
            if (title.isNotEmpty()) append(title)
            if (content.isNotEmpty()) append(content)
        }
        val nonWhitespace = combined.count { !it.isWhitespace() }
        val lines = if (content.isEmpty()) 0 else content.count { it == '\n' } + 1
        var done = 0
        var total = 0
        if (content.isNotEmpty()) {
            content.lineSequence().forEach { line ->
                when {
                    CHECKLIST_CHECKED_REGEX.matches(line) -> {
                        done++
                        total++
                    }
                    CHECKLIST_UNCHECKED_REGEX.matches(line) -> {
                        total++
                    }
                }
            }
        }
        val readMinutes = if (nonWhitespace == 0) 0 else ((nonWhitespace + CHARS_PER_MINUTE - 1) / CHARS_PER_MINUTE)
        return NoteTextStats(
            nonWhitespaceChars = nonWhitespace,
            totalChars = combined.length,
            lineCount = lines,
            checklistDone = done,
            checklistTotal = total,
            estimatedReadMinutes = readMinutes
        )
    }

    /**
     * 以指定前後綴包裹選取區間；若無選取文字則插入預設占位詞並選取之（方便直接覆寫）
     */
    fun wrapSelection(
        content: String,
        selectionStart: Int,
        selectionEnd: Int,
        prefix: String,
        suffix: String = prefix,
        placeholder: String = "文字"
    ): FormattedTextResult {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, content.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, content.length)
        val selected = content.substring(start, end)
        val inner = selected.ifEmpty { placeholder }
        val updated = content.substring(0, start) + prefix + inner + suffix + content.substring(end)
        val newStart = start + prefix.length
        val newEnd = newStart + inner.length
        return FormattedTextResult(updated, newStart, newEnd)
    }

    /**
     * 切換游標所在行的 Markdown 行首前綴（例如 `## `、`- `、`> `）
     */
    fun toggleLinePrefix(
        content: String,
        cursor: Int,
        prefix: String
    ): FormattedTextResult {
        val safeCursor = cursor.coerceIn(0, content.length)
        val lineStart = content.lastIndexOf('\n', startIndex = (safeCursor - 1).coerceAtLeast(0))
            .let { if (safeCursor == 0 || it < 0) 0 else it + 1 }
        val rest = content.substring(lineStart)
        return if (rest.startsWith(prefix)) {
            val updated = content.substring(0, lineStart) + rest.removePrefix(prefix)
            val newCursor = (safeCursor - prefix.length).coerceAtLeast(lineStart)
            FormattedTextResult(updated, newCursor, newCursor)
        } else {
            val updated = content.substring(0, lineStart) + prefix + rest
            val newCursor = safeCursor + prefix.length
            FormattedTextResult(updated, newCursor, newCursor)
        }
    }

    /**
     * 切換指定行號（0-based）之 Markdown 核取方塊狀態（供預覽模式直接點擊勾選）
     */
    fun toggleChecklistAtLine(content: String, lineIndex: Int): String {
        val lines = content.split('\n').toMutableList()
        if (lineIndex !in lines.indices) return content
        val line = lines[lineIndex]
        val unchecked = CHECKLIST_UNCHECKED_REGEX.matchEntire(line)
        val checked = CHECKLIST_CHECKED_REGEX.matchEntire(line)
        lines[lineIndex] = when {
            unchecked != null -> "${unchecked.groupValues[1]}- [x] ${unchecked.groupValues[2]}"
            checked != null -> "${checked.groupValues[1]}- [ ] ${checked.groupValues[2]}"
            else -> return content
        }
        return lines.joinToString("\n")
    }

    /**
     * 產生供系統 `ACTION_SEND` 分享之 Markdown 或純文字內容
     */
    fun buildShareText(
        title: String,
        content: String,
        asMarkdown: Boolean
    ): String {
        val cleanTitle = title.trim()
        val cleanContent = content.trimEnd()
        if (asMarkdown) {
            return buildString {
                if (cleanTitle.isNotEmpty()) {
                    append("# ").append(cleanTitle)
                    if (cleanContent.isNotEmpty()) append("\n\n")
                }
                append(cleanContent)
            }
        }
        val plainBody = cleanContent.lineSequence().joinToString("\n") { rawLine ->
            var line = rawLine
            line = CHECKLIST_CHECKED_REGEX.replace(line, "$1☑ $2")
            line = CHECKLIST_UNCHECKED_REGEX.replace(line, "$1☐ $2")
            line = HEADING_PREFIX_REGEX.replaceFirst(line, "")
            line = QUOTE_PREFIX_REGEX.replaceFirst(line, "")
            line = INLINE_BOLD_REGEX.replace(line, "$1")
            line = INLINE_ITALIC_REGEX.replace(line, "$1")
            line = INLINE_CODE_REGEX.replace(line, "$1")
            line
        }
        return buildString {
            if (cleanTitle.isNotEmpty()) {
                append(cleanTitle)
                if (plainBody.isNotEmpty()) append("\n\n")
            }
            append(plainBody)
        }
    }
}
