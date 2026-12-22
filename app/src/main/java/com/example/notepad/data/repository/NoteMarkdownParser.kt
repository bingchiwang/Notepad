package com.example.notepad.data.repository

/**
 * 行內 Markdown 解析結果中的單一區段（對應原字串 `[startIndex, endIndex)`）
 */
data class MarkdownInlineSegment(
    val startIndex: Int,
    val endIndex: Int,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isCode: Boolean = false,
    val isSyntaxMarker: Boolean = false
)

/**
 * 已配對之粗體／斜體強調語法範圍（供編輯器智慧切換與游標狀態偵測共用）
 *
 * @property openStart 開啟星號於原字串之起始索引
 * @property openEnd 開啟星號於原字串之結束索引（開區間）
 * @property closeStart 閉合星號於原字串之起始索引
 * @property closeEnd 閉合星號於原字串之結束索引（開區間）
 * @property starCount `2` 代表粗體（`**`），`1` 代表斜體（`*`）
 */
data class InlineEmphasisMatch(
    val openStart: Int,
    val openEnd: Int,
    val closeStart: Int,
    val closeEnd: Int,
    val starCount: Int
)

/**
 * 行內 Markdown 完整解析結果（涵蓋 1:1 區段與已配對強調範圍）
 */
data class ParsedInlineMarkdown(
    val segments: List<MarkdownInlineSegment>,
    val emphasisSpans: List<InlineEmphasisMatch>
)

/**
 * 單行 Markdown 結構解析結果（支援 `## - [ ] 內容` 等「標題＋核取清單」複合語法）
 */
data class ParsedMarkdownLine(
    val headingLevel: Int,
    val isChecklist: Boolean,
    val isChecked: Boolean,
    val isBullet: Boolean,
    val isQuote: Boolean,
    val contentStartIndex: Int,
    val body: String
)

/**
 * 記事 Markdown 純 Kotlin 解析器（零外部依賴、可於 JVM 完整單元測試）
 *
 * 採用 CommonMark 風格之分隔符游程堆疊（Delimiter-Run Stack）演算法：
 * - 完整支援 `*斜體*`、`**粗體**`、`***粗斜體***`
 * - 完整支援巢狀組合（`**555*AAA*SSS**`、`*555**AAA**SSS*`、`***555*AAA**`、`***555**AAA*`）
 * - 完整支援緊鄰組合（`**555***AAA*`、`*AAA***555**`）與中文標點包夾（`這是**「重點」**測試`）
 * - 完整保護行內程式碼（`` `*非斜體*` ``）內之星號不被誤解析
 * - 支援單行「標題＋核取清單」複合行（例如 `## - [ ] **待辦**`）
 */
object NoteMarkdownParser {

    private val HEADING_LINE_REGEX = Regex("^(\\s*)(#{1,3})\\s+(.*)$")
    private val ANY_HEADING_PREFIX_REGEX = Regex("^(\\s*)(#{1,6})\\s+(.*)$")
    private val CHECKLIST_BODY_REGEX = Regex("^(\\s*)[-*]\\s+\\[([ xX])](?:\\s+(.*)|\\s*)$")
    private val BULLET_BODY_REGEX = Regex("^(\\s*)[-*]\\s+(.*)$")
    private val QUOTE_BODY_REGEX = Regex("^(\\s*)>\\s?(.*)$")

    private class DelimiterRun(
        var start: Int,
        var end: Int,
        val origLen: Int,
        val canOpen: Boolean,
        val canClose: Boolean
    ) {
        val remaining: Int
            get() = end - start
    }

    /**
     * 解析單行 Markdown 行首語法（標題層級、核取方塊、項目符號或引用區塊）
     */
    fun parseLine(rawLine: String): ParsedMarkdownLine {
        if (rawLine.isEmpty()) {
            return ParsedMarkdownLine(
                headingLevel = 0,
                isChecklist = false,
                isChecked = false,
                isBullet = false,
                isQuote = false,
                contentStartIndex = 0,
                body = ""
            )
        }

        var headingLevel = 0
        var offset = 0
        var remaining = rawLine

        // 1. 先解析 H1–H3 標題前綴（並相容 H4–H6 視同 H3 處理）
        val headingMatch = HEADING_LINE_REGEX.matchEntire(remaining)
            ?: ANY_HEADING_PREFIX_REGEX.matchEntire(remaining)
        if (headingMatch != null) {
            headingLevel = headingMatch.groupValues[2].length.coerceAtMost(3)
            val afterHeading = headingMatch.groupValues[3]
            offset = rawLine.length - afterHeading.length
            remaining = afterHeading
        }

        // 2. 接著檢查核取清單前綴（支援獨立 `- [ ]` 與複合 `## - [ ]`）
        val checklistMatch = CHECKLIST_BODY_REGEX.matchEntire(remaining)
        if (checklistMatch != null) {
            val isChecked = checklistMatch.groupValues[2].equals("x", ignoreCase = true)
            val body = checklistMatch.groupValues[3]
            val contentStart = rawLine.length - body.length
            return ParsedMarkdownLine(
                headingLevel = headingLevel,
                isChecklist = true,
                isChecked = isChecked,
                isBullet = false,
                isQuote = false,
                contentStartIndex = contentStart,
                body = body
            )
        }

        // 3. 若非標題與核取清單，檢查一般項目符號或引用區塊
        if (headingLevel == 0) {
            val bulletMatch = BULLET_BODY_REGEX.matchEntire(remaining)
            if (bulletMatch != null) {
                val body = bulletMatch.groupValues[2]
                return ParsedMarkdownLine(
                    headingLevel = 0,
                    isChecklist = false,
                    isChecked = false,
                    isBullet = true,
                    isQuote = false,
                    contentStartIndex = rawLine.length - body.length,
                    body = body
                )
            }

            val quoteMatch = QUOTE_BODY_REGEX.matchEntire(remaining)
            if (quoteMatch != null) {
                val body = quoteMatch.groupValues[2]
                return ParsedMarkdownLine(
                    headingLevel = 0,
                    isChecklist = false,
                    isChecked = false,
                    isBullet = false,
                    isQuote = true,
                    contentStartIndex = rawLine.length - body.length,
                    body = body
                )
            }
        }

        return ParsedMarkdownLine(
            headingLevel = headingLevel,
            isChecklist = false,
            isChecked = false,
            isBullet = false,
            isQuote = false,
            contentStartIndex = offset,
            body = remaining
        )
    }

    /**
     * 解析單行內文之粗體、斜體與行內程式碼，回傳連續覆蓋 `[0, text.length)` 的區段列表
     */
    fun parseInline(text: String): List<MarkdownInlineSegment> = parseInlineDetailed(text).segments

    /**
     * 解析單行內文之粗體、斜體、行內程式碼，並同時回傳所有已配對的強調語法範圍
     */
    fun parseInlineDetailed(text: String): ParsedInlineMarkdown {
        val length = text.length
        if (length == 0) {
            return ParsedInlineMarkdown(emptyList(), emptyList())
        }

        val isBold = BooleanArray(length)
        val isItalic = BooleanArray(length)
        val isCode = BooleanArray(length)
        val isMarker = BooleanArray(length)

        // 第一階段：優先配對行內程式碼 `` `...` ``，保護其中的星號不被誤拆
        var scanIndex = 0
        while (scanIndex < length) {
            if (text[scanIndex] == '`') {
                val closingIndex = text.indexOf('`', startIndex = scanIndex + 1)
                if (closingIndex > scanIndex + 1) {
                    isMarker[scanIndex] = true
                    isMarker[closingIndex] = true
                    for (pos in (scanIndex + 1) until closingIndex) {
                        isCode[pos] = true
                    }
                    scanIndex = closingIndex + 1
                    continue
                }
            }
            scanIndex++
        }

        // 第二階段：收集非程式碼區段內的連續星號游程（`*`, `**`, `***`, ...）
        val runs = mutableListOf<DelimiterRun>()
        scanIndex = 0
        while (scanIndex < length) {
            if (text[scanIndex] == '*' && !isCode[scanIndex] && !isMarker[scanIndex]) {
                val runStart = scanIndex
                while (scanIndex < length && text[scanIndex] == '*' && !isCode[scanIndex] && !isMarker[scanIndex]) {
                    scanIndex++
                }
                val runEnd = scanIndex
                val prevChar = if (runStart > 0) text[runStart - 1] else null
                val nextChar = if (runEnd < length) text[runEnd] else null
                // 以空白字元邊界判定開合資格（相容中文標點如 `這是**「重點」**測試`）
                val canOpen = nextChar != null && !nextChar.isWhitespace()
                val canClose = prevChar != null && !prevChar.isWhitespace()
                runs.add(
                    DelimiterRun(
                        start = runStart,
                        end = runEnd,
                        origLen = runEnd - runStart,
                        canOpen = canOpen,
                        canClose = canClose
                    )
                )
            } else {
                scanIndex++
            }
        }

        // 第三階段：依 CommonMark 游程堆疊與 3 的倍數規則配對粗體／斜體
        val openerStack = mutableListOf<DelimiterRun>()
        val matches = mutableListOf<InlineEmphasisMatch>()

        for (run in runs) {
            if (run.canClose) {
                while (run.remaining > 0) {
                    var matchedIndex = -1
                    for (idx in openerStack.lastIndex downTo 0) {
                        val opener = openerStack[idx]
                        if (opener.remaining <= 0) continue
                        // CommonMark Rule 9/10：避免 `**555*AAA*SSS**` 中的內層 `*` 誤關閉外層 `**`
                        if ((opener.canClose || run.canOpen) &&
                            (opener.origLen + run.origLen) % 3 == 0 &&
                            (opener.origLen % 3 != 0 || run.origLen % 3 != 0)
                        ) {
                            continue
                        }
                        if (opener.end >= run.start) continue
                        matchedIndex = idx
                        break
                    }
                    if (matchedIndex < 0) break

                    val opener = openerStack[matchedIndex]
                    val useCount = if (opener.remaining >= 2 && run.remaining >= 2) 2 else 1

                    val openMarkerStart = opener.end - useCount
                    val openMarkerEnd = opener.end
                    val closeMarkerStart = run.start
                    val closeMarkerEnd = run.start + useCount

                    for (pos in openMarkerStart until openMarkerEnd) isMarker[pos] = true
                    for (pos in closeMarkerStart until closeMarkerEnd) isMarker[pos] = true
                    for (pos in openMarkerEnd until closeMarkerStart) {
                        if (!isMarker[pos]) {
                            if (useCount == 2) isBold[pos] = true else isItalic[pos] = true
                        }
                    }

                    matches.add(
                        InlineEmphasisMatch(
                            openStart = openMarkerStart,
                            openEnd = openMarkerEnd,
                            closeStart = closeMarkerStart,
                            closeEnd = closeMarkerEnd,
                            starCount = useCount
                        )
                    )

                    opener.end -= useCount
                    run.start += useCount

                    // 清除介於此配對之間的未閉合開啟符，防止交錯重疊
                    while (openerStack.lastIndex > matchedIndex) {
                        openerStack.removeAt(openerStack.lastIndex)
                    }
                    if (opener.remaining == 0) {
                        openerStack.removeAt(matchedIndex)
                    }
                }
            }

            if (run.remaining > 0 && run.canOpen) {
                openerStack.add(run)
            }
        }

        // 第四階段：將逐字元屬性合併為連續非重疊區段
        val segments = mutableListOf<MarkdownInlineSegment>()
        var segStart = 0
        while (segStart < length) {
            val boldFlag = if (isMarker[segStart]) false else isBold[segStart]
            val italicFlag = if (isMarker[segStart]) false else isItalic[segStart]
            val codeFlag = if (isMarker[segStart]) false else isCode[segStart]
            val markerFlag = isMarker[segStart]

            var segEnd = segStart + 1
            while (segEnd < length) {
                val nextMarker = isMarker[segEnd]
                val nextBold = if (nextMarker) false else isBold[segEnd]
                val nextItalic = if (nextMarker) false else isItalic[segEnd]
                val nextCode = if (nextMarker) false else isCode[segEnd]
                if (nextMarker == markerFlag &&
                    nextBold == boldFlag &&
                    nextItalic == italicFlag &&
                    nextCode == codeFlag
                ) {
                    segEnd++
                } else {
                    break
                }
            }
            segments.add(
                MarkdownInlineSegment(
                    startIndex = segStart,
                    endIndex = segEnd,
                    isBold = boldFlag,
                    isItalic = italicFlag,
                    isCode = codeFlag,
                    isSyntaxMarker = markerFlag
                )
            )
            segStart = segEnd
        }

        return ParsedInlineMarkdown(segments = segments, emphasisSpans = matches)
    }

    /**
     * 去除單行文字中的粗體、斜體與行內程式碼語法符號，保留純文字內容
     */
    fun stripInlineMarkdown(text: String): String {
        if (text.isEmpty()) return ""
        val segments = parseInline(text)
        return buildString(text.length) {
            for (seg in segments) {
                if (!seg.isSyntaxMarker) {
                    append(text, seg.startIndex, seg.endIndex)
                }
            }
        }
    }

    /**
     * 將多行 Markdown 內文轉換為乾淨可讀的純文字（保留換行、核取方塊轉為 `☑`／`☐`、移除標題與粗斜體符號）
     */
    fun toPlainText(content: String): String {
        if (content.isEmpty()) return ""
        return content.lineSequence().joinToString("\n") { rawLine ->
            val parsed = parseLine(rawLine)
            val cleanBody = stripInlineMarkdown(parsed.body)
            when {
                parsed.isChecklist -> {
                    val indent = rawLine.takeWhile { it == ' ' || it == '\t' }
                    val checkbox = if (parsed.isChecked) "☑" else "☐"
                    if (cleanBody.isEmpty()) "$indent$checkbox" else "$indent$checkbox $cleanBody"
                }
                parsed.isBullet -> {
                    val indent = rawLine.takeWhile { it == ' ' || it == '\t' }
                    "$indent• $cleanBody"
                }
                else -> cleanBody
            }
        }
    }
}
