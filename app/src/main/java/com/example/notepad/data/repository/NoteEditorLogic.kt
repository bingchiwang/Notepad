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
 * 游標／選區目前啟用中之 Markdown 格式狀態（供工具列高亮回饋）
 */
data class NoteActiveFormats(
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isHeading: Boolean = false
)

/**
 * 記事編輯器進階純邏輯（字數統計、Markdown 智慧格式切換、純文字／Markdown 分享輸出）
 */
object NoteEditorLogic {

    private const val CHARS_PER_MINUTE = 300
    private val CHECKLIST_UNCHECKED_REGEX = Regex("^(\\s*(?:#{1,6}\\s+)?)([-*]\\s+)\\[ \\](?:\\s+(.*)|\\s*)$")
    private val CHECKLIST_CHECKED_REGEX = Regex("^(\\s*(?:#{1,6}\\s+)?)([-*]\\s+)\\[[xX]](?:\\s+(.*)|\\s*)$")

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
     * 偵測游標或選取區間目前啟用中的格式（粗體、斜體、標題），供編輯器工具列即時高亮狀態
     */
    fun detectActiveFormats(
        content: String,
        selectionStart: Int,
        selectionEnd: Int
    ): NoteActiveFormats {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, content.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, content.length)
        val lineStart = findLineStart(content, start)
        val lineEnd = findLineEnd(content, start)
        val line = content.substring(lineStart, lineEnd)
        val parsedLine = NoteMarkdownParser.parseLine(line)
        val isHeading = parsedLine.headingLevel > 0

        // 跨行選取時僅檢查首行標題，粗體／斜體以每一非空行是否皆符合為準
        if (end > lineEnd) {
            val selectedLines = content.substring(start, end).split('\n').filter { it.isNotBlank() }
            if (selectedLines.isEmpty()) {
                return NoteActiveFormats(isHeading = isHeading)
            }
            val allBold = selectedLines.all { slice ->
                val segs = NoteMarkdownParser.parseInline(slice).filter { !it.isSyntaxMarker }
                segs.isNotEmpty() && segs.all { it.isBold || slice.substring(it.startIndex, it.endIndex).isBlank() }
            }
            val allItalic = selectedLines.all { slice ->
                val segs = NoteMarkdownParser.parseInline(slice).filter { !it.isSyntaxMarker }
                segs.isNotEmpty() && segs.all { it.isItalic || slice.substring(it.startIndex, it.endIndex).isBlank() }
            }
            return NoteActiveFormats(isBold = allBold, isItalic = allItalic, isHeading = isHeading)
        }

        val localStart = start - lineStart
        val localEnd = end - lineStart
        val parsed = NoteMarkdownParser.parseInlineDetailed(line)

        if (localStart == localEnd) {
            val leftStars = countStarsLeft(line, localStart)
            val rightStars = countStarsRight(line, localStart)
            val directEmpty = minOf(leftStars, rightStars)
            val inBoldSpan = parsed.emphasisSpans.any {
                it.starCount == 2 && localStart in it.openEnd..it.closeStart
            }
            val inItalicSpan = parsed.emphasisSpans.any {
                it.starCount == 1 && localStart in it.openEnd..it.closeStart
            }
            return NoteActiveFormats(
                isBold = inBoldSpan || directEmpty >= 2,
                isItalic = inItalicSpan || (directEmpty % 2 == 1),
                isHeading = isHeading
            )
        }

        val (innerStart, innerEnd) = normalizeSelectionInsideMarkers(line, localStart, localEnd)
        var hasContent = false
        var allBold = true
        var allItalic = true
        for (seg in parsed.segments) {
            if (seg.isSyntaxMarker) continue
            val overlapStart = maxOf(seg.startIndex, innerStart)
            val overlapEnd = minOf(seg.endIndex, innerEnd)
            if (overlapStart >= overlapEnd) continue
            if (line.substring(overlapStart, overlapEnd).isBlank()) continue
            hasContent = true
            if (!seg.isBold) allBold = false
            if (!seg.isItalic) allItalic = false
        }
        return NoteActiveFormats(
            isBold = hasContent && allBold,
            isItalic = hasContent && allItalic,
            isHeading = isHeading
        )
    }

    /**
     * 智慧切換粗體（`**`）：支援包覆、反套用、與斜體自由疊加（`***...***`）、巢狀拆分與防星號碰撞
     */
    fun toggleBold(
        content: String,
        selectionStart: Int,
        selectionEnd: Int,
        placeholder: String = "粗體文字"
    ): FormattedTextResult = toggleEmphasis(
        content = content,
        selectionStart = selectionStart,
        selectionEnd = selectionEnd,
        targetStars = 2,
        placeholder = placeholder
    )

    /**
     * 智慧切換斜體（`*`）：支援包覆、反套用、與粗體自由疊加（`***...***`）、巢狀拆分與防星號碰撞
     */
    fun toggleItalic(
        content: String,
        selectionStart: Int,
        selectionEnd: Int,
        placeholder: String = "斜體文字"
    ): FormattedTextResult = toggleEmphasis(
        content = content,
        selectionStart = selectionStart,
        selectionEnd = selectionEnd,
        targetStars = 1,
        placeholder = placeholder
    )

    /**
     * 以指定前後綴包裹選取區間；若前後綴為粗體 `**` 或斜體 `*`，自動採用智慧切換與防碰撞邏輯；
     * 若無選取文字則插入預設占位詞並選取之（方便直接覆寫）
     */
    fun wrapSelection(
        content: String,
        selectionStart: Int,
        selectionEnd: Int,
        prefix: String,
        suffix: String = prefix,
        placeholder: String = "文字"
    ): FormattedTextResult {
        if (prefix == "**" && suffix == "**") {
            return toggleEmphasis(content, selectionStart, selectionEnd, targetStars = 2, placeholder = placeholder)
        }
        if (prefix == "*" && suffix == "*") {
            return toggleEmphasis(content, selectionStart, selectionEnd, targetStars = 1, placeholder = placeholder)
        }
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, content.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, content.length)
        val selected = content.substring(start, end)
        val inner = selected.ifEmpty { placeholder }
        val updated = content.substring(0, start) + prefix + inner + suffix + content.substring(end)
        val newStart = start + prefix.length
        val newEnd = newStart + inner.length
        return FormattedTextResult(updated, newStart, newEnd)
    }

    private fun toggleEmphasis(
        content: String,
        selectionStart: Int,
        selectionEnd: Int,
        targetStars: Int,
        placeholder: String
    ): FormattedTextResult {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, content.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, content.length)

        // 跨行選取時逐行套用或取消格式，避免 `**第一行\n第二行**` 破壞逐行解析
        if (start < end && content.substring(start, end).contains('\n')) {
            return toggleMultilineEmphasis(content, start, end, targetStars)
        }

        val lineStart = findLineStart(content, start)
        val lineEnd = findLineEnd(content, start)
        val line = content.substring(lineStart, lineEnd)
        val localStart = start - lineStart
        val localEnd = end - lineStart
        val marker = "*".repeat(targetStars)

        // 一、游標無選取（Collapsed Cursor）
        if (localStart == localEnd) {
            val leftStars = countStarsLeft(line, localStart)
            val rightStars = countStarsRight(line, localStart)
            val directEmpty = minOf(leftStars, rightStars)
            val hasEmptyTarget = if (targetStars == 2) directEmpty >= 2 else (directEmpty % 2 == 1)
            if (hasEmptyTarget) {
                val newLine = line.substring(0, localStart - targetStars) +
                    line.substring(localStart + targetStars)
                val updated = content.substring(0, lineStart) + newLine + content.substring(lineEnd)
                val nextCursor = lineStart + localStart - targetStars
                return FormattedTextResult(updated, nextCursor, nextCursor)
            }

            val parsed = NoteMarkdownParser.parseInlineDetailed(line)
            val activeSpan = parsed.emphasisSpans.firstOrNull {
                it.starCount == targetStars && localStart in it.openEnd..it.closeStart
            }
            if (activeSpan != null) {
                // 若游標位於該格式區段尾端（緊鄰閉合星號前），將游標移出對應星號以自然結束該格式
                val betweenCursorAndClose = line.substring(localStart, activeSpan.closeStart)
                if (betweenCursorAndClose.all { it == '*' }) {
                    val exitCursor = (lineStart + localStart + targetStars).coerceAtMost(lineStart + line.length)
                    return FormattedTextResult(content, exitCursor, exitCursor)
                }
                // 若游標位於已套用文字中段，解除該層格式並維持相對游標位置
                val newLine = removeSpanMarkers(line, activeSpan)
                val updated = content.substring(0, lineStart) + newLine + content.substring(lineEnd)
                val nextCursor = (lineStart + localStart - targetStars).coerceAtLeast(lineStart)
                return FormattedTextResult(updated, nextCursor, nextCursor)
            }

            // 若游標緊接於同類型閉合星號後方，將占位詞併入前段以避免產生 `****` 或 `*a**b*` 碰撞
            val prevAdjacent = parsed.emphasisSpans.firstOrNull {
                it.starCount == targetStars && it.closeEnd == localStart
            }
            if (prevAdjacent != null) {
                val insertPos = prevAdjacent.closeStart
                val newLine = line.substring(0, insertPos) + placeholder + line.substring(insertPos)
                val updated = content.substring(0, lineStart) + newLine + content.substring(lineEnd)
                val newStart = lineStart + insertPos
                return FormattedTextResult(updated, newStart, newStart + placeholder.length)
            }

            // 若游標緊接於同類型開啟星號前方，將占位詞併入後段
            val nextAdjacent = parsed.emphasisSpans.firstOrNull {
                it.starCount == targetStars && it.openStart == localStart
            }
            if (nextAdjacent != null) {
                val insertPos = nextAdjacent.openEnd
                val newLine = line.substring(0, insertPos) + placeholder + line.substring(insertPos)
                val updated = content.substring(0, lineStart) + newLine + content.substring(lineEnd)
                val newStart = lineStart + insertPos
                return FormattedTextResult(updated, newStart, newStart + placeholder.length)
            }

            val updated = content.substring(0, start) + marker + placeholder + marker + content.substring(end)
            val newStart = start + targetStars
            return FormattedTextResult(updated, newStart, newStart + placeholder.length)
        }

        // 二、單行有選取文字：先剝除使用者一併框選的外圍對稱星號與首尾空白
        val (normStart, normEnd) = normalizeSelectionInsideMarkers(line, localStart, localEnd)
        val (innerStart, innerEnd) = trimSelectionWhitespace(line, normStart, normEnd)
        if (innerStart >= innerEnd) {
            val updated = content.substring(0, start) + marker + placeholder + marker + content.substring(end)
            val newStart = start + targetStars
            return FormattedTextResult(updated, newStart, newStart + placeholder.length)
        }

        val parsed = NoteMarkdownParser.parseInlineDetailed(line)

        // 2a. 精準對應某一層已套用區段（含 `**text**`、`*text*`、`***text***`、`***555*AAA**` 等）-> 直接反套用
        val exactSpan = parsed.emphasisSpans.firstOrNull { span ->
            span.starCount == targetStars &&
                span.openEnd <= innerStart &&
                innerEnd <= span.closeStart &&
                line.substring(span.openEnd, innerStart).all { it == '*' } &&
                line.substring(innerEnd, span.closeStart).all { it == '*' }
        }
        if (exactSpan != null) {
            val newLine = removeSpanMarkers(line, exactSpan)
            val updated = content.substring(0, lineStart) + newLine + content.substring(lineEnd)
            val newStart = lineStart + innerStart - targetStars
            val newEnd = lineStart + innerEnd - targetStars
            return FormattedTextResult(updated, newStart, newEnd)
        }

        // 2b. 選取範圍位於更外層同類型格式內部（例如 `**555AAASSS**` 選取 `AAA` 後再按粗體）-> 乾淨拆分取消局部格式
        val enclosingSpan = parsed.emphasisSpans.firstOrNull { span ->
            span.starCount == targetStars && span.openEnd <= innerStart && innerEnd <= span.closeStart
        }
        if (enclosingSpan != null) {
            return splitEnclosingSpan(
                content = content,
                lineStart = lineStart,
                lineEnd = lineEnd,
                line = line,
                span = enclosingSpan,
                innerStart = innerStart,
                innerEnd = innerEnd,
                marker = marker
            )
        }

        // 2c. 選取範圍緊鄰同類型格式邊界（含中間僅隔異類 `*` 之巢狀場景）-> 合併為乾淨區段，避免產生 `****` 或 `*****` 碰撞
        val adjacentLeft = parsed.emphasisSpans.firstOrNull { span ->
            span.starCount == targetStars &&
                span.closeEnd <= innerStart &&
                line.substring(span.closeEnd, innerStart).all { it == '*' }
        }
        val adjacentRight = parsed.emphasisSpans.firstOrNull { span ->
            span.starCount == targetStars &&
                span.openStart >= innerEnd &&
                line.substring(innerEnd, span.openStart).all { it == '*' }
        }
        if (adjacentLeft != null && adjacentRight != null) {
            val newLine = line.substring(0, adjacentLeft.closeStart) +
                line.substring(adjacentLeft.closeEnd, adjacentRight.openStart) +
                line.substring(adjacentRight.openEnd)
            val updated = content.substring(0, lineStart) + newLine + content.substring(lineEnd)
            val newStart = lineStart + innerStart - targetStars
            return FormattedTextResult(updated, newStart, newStart + (innerEnd - innerStart))
        }
        if (adjacentLeft != null) {
            val newLine = line.substring(0, adjacentLeft.closeStart) +
                line.substring(adjacentLeft.closeEnd, innerEnd) +
                marker +
                line.substring(innerEnd)
            val updated = content.substring(0, lineStart) + newLine + content.substring(lineEnd)
            val newStart = lineStart + innerStart - targetStars
            return FormattedTextResult(updated, newStart, newStart + (innerEnd - innerStart))
        }
        if (adjacentRight != null) {
            val newLine = line.substring(0, innerStart) +
                marker +
                line.substring(innerStart, adjacentRight.openStart) +
                line.substring(adjacentRight.openEnd)
            val updated = content.substring(0, lineStart) + newLine + content.substring(lineEnd)
            val newStart = lineStart + innerStart + targetStars
            return FormattedTextResult(updated, newStart, newStart + (innerEnd - innerStart))
        }

        // 2d. 標準包覆套用
        val newLine = line.substring(0, innerStart) +
            marker +
            line.substring(innerStart, innerEnd) +
            marker +
            line.substring(innerEnd)
        val updated = content.substring(0, lineStart) + newLine + content.substring(lineEnd)
        val newStart = lineStart + innerStart + targetStars
        val newEnd = lineStart + innerEnd + targetStars
        return FormattedTextResult(updated, newStart, newEnd)
    }

    private fun splitEnclosingSpan(
        content: String,
        lineStart: Int,
        lineEnd: Int,
        line: String,
        span: InlineEmphasisMatch,
        innerStart: Int,
        innerEnd: Int,
        marker: String
    ): FormattedTextResult {
        val leftPart = line.substring(span.openEnd, innerStart)
        val rightPart = line.substring(innerEnd, span.closeStart)
        val leftContentEnd = leftPart.indexOfLast { !it.isWhitespace() }
            .let { if (it < 0) span.openEnd else span.openEnd + it + 1 }
        val rightContentStart = rightPart.indexOfFirst { !it.isWhitespace() }
            .let { if (it < 0) span.closeStart else innerEnd + it }
        val hasLeftContent = leftPart.any { !it.isWhitespace() && it != '*' }
        val hasRightContent = rightPart.any { !it.isWhitespace() && it != '*' }

        val (newLine, newLocalStart, newLocalEnd) = when {
            !hasLeftContent && hasRightContent -> {
                val rebuilt = line.substring(0, span.openStart) +
                    line.substring(span.openEnd, rightContentStart) +
                    marker +
                    line.substring(rightContentStart)
                Triple(rebuilt, innerStart - marker.length, innerEnd - marker.length)
            }
            hasLeftContent && !hasRightContent -> {
                val rebuilt = line.substring(0, leftContentEnd) +
                    marker +
                    line.substring(leftContentEnd, span.closeStart) +
                    line.substring(span.closeEnd)
                Triple(rebuilt, innerStart + marker.length, innerEnd + marker.length)
            }
            hasLeftContent && hasRightContent -> {
                val rebuilt = line.substring(0, leftContentEnd) +
                    marker +
                    line.substring(leftContentEnd, rightContentStart) +
                    marker +
                    line.substring(rightContentStart)
                Triple(rebuilt, innerStart + marker.length, innerEnd + marker.length)
            }
            else -> {
                val rebuilt = removeSpanMarkers(line, span)
                Triple(rebuilt, innerStart - marker.length, innerEnd - marker.length)
            }
        }
        val updated = content.substring(0, lineStart) + newLine + content.substring(lineEnd)
        return FormattedTextResult(updated, lineStart + newLocalStart, lineStart + newLocalEnd)
    }

    private fun toggleMultilineEmphasis(
        content: String,
        start: Int,
        end: Int,
        targetStars: Int
    ): FormattedTextResult {
        val selected = content.substring(start, end)
        val lines = selected.split('\n')
        val activeState = detectActiveFormats(content, start, end)
        val shouldRemove = if (targetStars == 2) activeState.isBold else activeState.isItalic
        val marker = "*".repeat(targetStars)

        val transformed = lines.joinToString("\n") { rawLine ->
            if (rawLine.isBlank()) {
                rawLine
            } else {
                val parsedLine = NoteMarkdownParser.parseLine(rawLine)
                val prefix = rawLine.substring(0, parsedLine.contentStartIndex)
                val body = parsedLine.body
                if (body.isBlank()) {
                    rawLine
                } else {
                    val result = toggleEmphasis(body, 0, body.length, targetStars, placeholder = "")
                    val bodyActive = if (targetStars == 2) {
                        detectActiveFormats(body, 0, body.length).isBold
                    } else {
                        detectActiveFormats(body, 0, body.length).isItalic
                    }
                    when {
                        shouldRemove && bodyActive -> prefix + result.text
                        !shouldRemove && !bodyActive -> {
                            val (trimStart, trimEnd) = trimSelectionWhitespace(body, 0, body.length)
                            if (trimStart < trimEnd) {
                                prefix + body.substring(0, trimStart) + marker +
                                    body.substring(trimStart, trimEnd) + marker +
                                    body.substring(trimEnd)
                            } else {
                                rawLine
                            }
                        }
                        else -> rawLine
                    }
                }
            }
        }
        val updated = content.substring(0, start) + transformed + content.substring(end)
        return FormattedTextResult(updated, start, start + transformed.length)
    }

    private fun removeSpanMarkers(line: String, span: InlineEmphasisMatch): String {
        return line.substring(0, span.openStart) +
            line.substring(span.openEnd, span.closeStart) +
            line.substring(span.closeEnd)
    }

    private fun normalizeSelectionInsideMarkers(line: String, start: Int, end: Int): Pair<Int, Int> {
        var s = start
        var e = end
        val (trimStart, trimEnd) = trimSelectionWhitespace(line, s, e)
        if (trimStart < trimEnd) {
            val selected = line.substring(trimStart, trimEnd)
            val leadStars = selected.takeWhile { it == '*' }.length
            val trailStars = selected.takeLastWhile { it == '*' }.length
            val shared = minOf(leadStars, trailStars)
            if (shared > 0 && trimStart + shared < trimEnd - shared) {
                s = trimStart + shared
                e = trimEnd - shared
            }
        }
        return s to e
    }

    private fun trimSelectionWhitespace(line: String, start: Int, end: Int): Pair<Int, Int> {
        var s = start
        var e = end
        while (s < e && line[s].isWhitespace()) s++
        while (e > s && line[e - 1].isWhitespace()) e--
        return s to e
    }

    private fun countStarsLeft(line: String, index: Int): Int {
        var count = 0
        var pos = index - 1
        while (pos >= 0 && line[pos] == '*') {
            count++
            pos--
        }
        return count
    }

    private fun countStarsRight(line: String, index: Int): Int {
        var count = 0
        var pos = index
        while (pos < line.length && line[pos] == '*') {
            count++
            pos++
        }
        return count
    }

    private fun findLineStart(content: String, index: Int): Int {
        if (index <= 0) return 0
        val prevNewline = content.lastIndexOf('\n', startIndex = (index - 1).coerceAtLeast(0))
        return if (prevNewline < 0) 0 else prevNewline + 1
    }

    private fun findLineEnd(content: String, index: Int): Int {
        val nextNewline = content.indexOf('\n', startIndex = index.coerceIn(0, content.length))
        return if (nextNewline < 0) content.length else nextNewline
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
     * 切換指定行號（0-based）之 Markdown 核取方塊狀態（支援獨立 `- [ ]` 與複合 `## - [ ]` 行）
     */
    fun toggleChecklistAtLine(content: String, lineIndex: Int): String {
        val lines = content.split('\n').toMutableList()
        if (lineIndex !in lines.indices) return content
        val line = lines[lineIndex]
        val unchecked = CHECKLIST_UNCHECKED_REGEX.matchEntire(line)
        val checked = CHECKLIST_CHECKED_REGEX.matchEntire(line)
        lines[lineIndex] = when {
            unchecked != null -> {
                val body = unchecked.groupValues[3]
                val suffix = if (body.isNotEmpty()) " $body" else " "
                "${unchecked.groupValues[1]}${unchecked.groupValues[2]}[x]$suffix"
            }
            checked != null -> {
                val body = checked.groupValues[3]
                val suffix = if (body.isNotEmpty()) " $body" else " "
                "${checked.groupValues[1]}${checked.groupValues[2]}[ ]$suffix"
            }
            else -> return content
        }
        return lines.joinToString("\n")
    }

    /**
     * 將 Markdown 內文轉為乾淨單行／多行預覽純文字（供小工具、草稿橫幅與分享輸出共用）
     */
    fun toPlainPreviewText(content: String): String = NoteMarkdownParser.toPlainText(content)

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
        val plainBody = NoteMarkdownParser.toPlainText(cleanContent)
        return buildString {
            if (cleanTitle.isNotEmpty()) {
                append(cleanTitle)
                if (plainBody.isNotEmpty()) append("\n\n")
            }
            append(plainBody)
        }
    }
}
