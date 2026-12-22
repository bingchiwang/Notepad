package com.example.notepad.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notepad.data.repository.NoteMarkdownParser

/**
 * 輕量 Markdown 閱讀預覽卡片（零外部套件）：
 * 支援 H1–H3 標題、可點擊核取清單（含 `## - [ ]` 複合行）、項目符號、引用區塊，
 * 以及粗體／斜體／粗斜體巢狀組合與行內程式碼。
 */
@Composable
fun NoteMarkdownPreviewCard(
    content: String,
    onToggleChecklistLine: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 180.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        if (content.isBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "尚無內文可預覽，切換回編輯模式開始撰寫。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val lines = content.split('\n')
                lines.forEachIndexed { index, rawLine ->
                    if (rawLine.isBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                    } else {
                        val parsedLine = NoteMarkdownParser.parseLine(rawLine)
                        val headingStyle = when (parsedLine.headingLevel) {
                            1 -> MaterialTheme.typography.titleLarge
                            2 -> MaterialTheme.typography.titleMedium
                            3 -> MaterialTheme.typography.titleSmall
                            else -> MaterialTheme.typography.bodyMedium
                        }
                        when {
                            parsedLine.isChecklist -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onToggleChecklistLine(index) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (parsedLine.isChecked) {
                                            Icons.Default.CheckBox
                                        } else {
                                            Icons.Default.CheckBoxOutlineBlank
                                        },
                                        contentDescription = if (parsedLine.isChecked) "已完成" else "未完成",
                                        tint = if (parsedLine.isChecked) primary else muted,
                                        modifier = Modifier.size(if (parsedLine.headingLevel > 0) 20.dp else 18.dp)
                                    )
                                    Text(
                                        text = buildInlineMarkdownAnnotatedString(parsedLine.body, codeBg),
                                        style = headingStyle.copy(
                                            fontWeight = if (parsedLine.headingLevel > 0) FontWeight.Bold else headingStyle.fontWeight,
                                            textDecoration = if (parsedLine.isChecked) {
                                                TextDecoration.LineThrough
                                            } else {
                                                TextDecoration.None
                                            }
                                        ),
                                        color = if (parsedLine.isChecked) muted else onSurface
                                    )
                                }
                            }

                            parsedLine.headingLevel > 0 -> {
                                Text(
                                    text = buildInlineMarkdownAnnotatedString(parsedLine.body, codeBg),
                                    style = headingStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = onSurface
                                )
                            }

                            parsedLine.isBullet -> {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(text = "•", color = primary, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = buildInlineMarkdownAnnotatedString(parsedLine.body, codeBg),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = onSurface
                                    )
                                }
                            }

                            parsedLine.isQuote -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(codeBg.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .heightIn(min = 18.dp)
                                            .background(primary, RoundedCornerShape(2.dp))
                                    )
                                    Text(
                                        text = buildInlineMarkdownAnnotatedString(parsedLine.body, codeBg),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontStyle = FontStyle.Italic,
                                        color = muted
                                    )
                                }
                            }

                            else -> {
                                Text(
                                    text = buildInlineMarkdownAnnotatedString(parsedLine.body, codeBg),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = onSurface,
                                    lineHeight = 22.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 將單行行內 Markdown 轉為含粗體、斜體、粗斜體與程式碼樣式的 [AnnotatedString]
 */
fun buildInlineMarkdownAnnotatedString(
    text: String,
    codeBackground: Color
): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    return buildAnnotatedString {
        appendInlineMarkdown(text = text, codeBackground = codeBackground)
    }
}

/**
 * 將完整記事內容轉為供清單卡片、網格卡片、回收桶與月曆摘要使用的格式化 [AnnotatedString]：
 * 隱藏原始 `**`／`*`／`##` 語法符號，保留實際粗體、斜體、粗斜體、程式碼與核取圖示（`☐`／`☑`）。
 */
fun buildNotePreviewAnnotatedString(
    content: String,
    codeBackground: Color,
    mutedColor: Color,
    collapseLinesToSpace: Boolean = false
): AnnotatedString {
    if (content.isBlank()) return AnnotatedString("")
    return buildAnnotatedString {
        val rawLines = content.split('\n')
        var appendedAny = false
        for (rawLine in rawLines) {
            if (rawLine.isBlank()) {
                if (!collapseLinesToSpace && appendedAny) {
                    append('\n')
                }
                continue
            }
            if (appendedAny) {
                append(if (collapseLinesToSpace) ' ' else '\n')
            }
            appendedAny = true
            val parsed = NoteMarkdownParser.parseLine(rawLine)
            when {
                parsed.isChecklist -> {
                    withStyle(SpanStyle(color = mutedColor, fontWeight = FontWeight.Medium)) {
                        append(if (parsed.isChecked) "☑ " else "☐ ")
                    }
                    val baseStyle = SpanStyle(
                        fontWeight = if (parsed.headingLevel > 0) FontWeight.Bold else null,
                        color = if (parsed.isChecked) mutedColor else Color.Unspecified,
                        textDecoration = if (parsed.isChecked) TextDecoration.LineThrough else null
                    )
                    withStyle(baseStyle) {
                        appendInlineMarkdown(parsed.body, codeBackground)
                    }
                }

                parsed.headingLevel > 0 -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendInlineMarkdown(parsed.body, codeBackground)
                    }
                }

                parsed.isBullet -> {
                    append("• ")
                    appendInlineMarkdown(parsed.body, codeBackground)
                }

                parsed.isQuote -> {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = mutedColor)) {
                        appendInlineMarkdown(parsed.body, codeBackground)
                    }
                }

                else -> {
                    appendInlineMarkdown(parsed.body, codeBackground)
                }
            }
        }
    }
}

/**
 * 記事編輯區專用之無損 1:1 即時 Markdown 樣式轉換（`OffsetMapping.Identity`）：
 * - 在維持原始字串長度與游標／選取／中文輸入法（IME）100% 精準對齊前提下，
 *   於輸入當下即時呈現 **粗體**、*斜體*、***粗斜體***、行內程式碼與標題加粗效果，
 *   並淡化語法標記（`**`、`*`、`#`、`` ` ``、`- [ ]`），避免原始符號干擾閱讀。
 */
class MarkdownVisualTransformation(
    private val codeBackground: Color,
    private val syntaxMarkerColor: Color,
    private val checkedTextColor: Color,
    private val headingMarkerColor: Color
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val styled = buildAnnotatedString {
            append(raw)
            var lineStart = 0
            while (lineStart <= raw.length) {
                val nextNewline = raw.indexOf('\n', startIndex = lineStart)
                val lineEnd = if (nextNewline < 0) raw.length else nextNewline
                val line = raw.substring(lineStart, lineEnd)

                if (line.isNotEmpty()) {
                    val parsedLine = NoteMarkdownParser.parseLine(line)
                    val bodyStartInRaw = lineStart + parsedLine.contentStartIndex

                    // 行首語法前綴（`## `、`- [ ] `、`- `、`> `）淡化著色
                    if (parsedLine.contentStartIndex > 0) {
                        addStyle(
                            style = SpanStyle(
                                color = if (parsedLine.headingLevel > 0) headingMarkerColor else syntaxMarkerColor,
                                fontWeight = FontWeight.Normal,
                                fontStyle = FontStyle.Normal
                            ),
                            start = lineStart,
                            end = bodyStartInRaw
                        )
                    }

                    // 整行基準樣式（標題加粗、已完成核取項目加上刪除線、引用改斜體）
                    if (bodyStartInRaw < lineEnd) {
                        val lineBaseStyle = when {
                            parsedLine.isChecklist && parsedLine.isChecked -> SpanStyle(
                                fontWeight = if (parsedLine.headingLevel > 0) FontWeight.Bold else null,
                                color = checkedTextColor,
                                textDecoration = TextDecoration.LineThrough
                            )
                            parsedLine.headingLevel > 0 -> SpanStyle(fontWeight = FontWeight.Bold)
                            parsedLine.isQuote -> SpanStyle(
                                fontStyle = FontStyle.Italic,
                                color = checkedTextColor
                            )
                            else -> null
                        }
                        if (lineBaseStyle != null) {
                            addStyle(lineBaseStyle, start = bodyStartInRaw, end = lineEnd)
                        }
                    }

                    // 行內粗體／斜體／粗斜體／程式碼與語法標記即時套用
                    val segments = NoteMarkdownParser.parseInline(parsedLine.body)
                    for (seg in segments) {
                        val absStart = bodyStartInRaw + seg.startIndex
                        val absEnd = bodyStartInRaw + seg.endIndex
                        when {
                            seg.isSyntaxMarker -> addStyle(
                                style = SpanStyle(
                                    color = syntaxMarkerColor,
                                    fontWeight = FontWeight.Normal,
                                    fontStyle = FontStyle.Normal
                                ),
                                start = absStart,
                                end = absEnd
                            )
                            seg.isBold || seg.isItalic || seg.isCode -> addStyle(
                                style = SpanStyle(
                                    fontWeight = if (seg.isBold) FontWeight.Bold else null,
                                    fontStyle = if (seg.isItalic) FontStyle.Italic else null,
                                    fontFamily = if (seg.isCode) FontFamily.Monospace else null,
                                    background = if (seg.isCode) codeBackground else Color.Unspecified
                                ),
                                start = absStart,
                                end = absEnd
                            )
                        }
                    }
                }

                if (nextNewline < 0) break
                lineStart = nextNewline + 1
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MarkdownVisualTransformation) return false
        return codeBackground == other.codeBackground &&
            syntaxMarkerColor == other.syntaxMarkerColor &&
            checkedTextColor == other.checkedTextColor &&
            headingMarkerColor == other.headingMarkerColor
    }

    override fun hashCode(): Int {
        var result = codeBackground.hashCode()
        result = 31 * result + syntaxMarkerColor.hashCode()
        result = 31 * result + checkedTextColor.hashCode()
        result = 31 * result + headingMarkerColor.hashCode()
        return result
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    codeBackground: Color
) {
    val segments = NoteMarkdownParser.parseInline(text)
    for (seg in segments) {
        if (seg.isSyntaxMarker) continue
        val slice = text.substring(seg.startIndex, seg.endIndex)
        if (!seg.isBold && !seg.isItalic && !seg.isCode) {
            append(slice)
        } else {
            withStyle(
                SpanStyle(
                    fontWeight = if (seg.isBold) FontWeight.Bold else null,
                    fontStyle = if (seg.isItalic) FontStyle.Italic else null,
                    fontFamily = if (seg.isCode) FontFamily.Monospace else null,
                    background = if (seg.isCode) codeBackground else Color.Unspecified
                )
            ) {
                if (seg.isCode) append(" $slice ") else append(slice)
            }
        }
    }
}
