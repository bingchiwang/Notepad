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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val MD_H1 = Regex("^#\\s+(.*)$")
private val MD_H2 = Regex("^##\\s+(.*)$")
private val MD_H3 = Regex("^###\\s+(.*)$")
private val MD_CHECKED = Regex("^\\s*- \\[[xX]\\] (.*)$")
private val MD_UNCHECKED = Regex("^\\s*- \\[ \\] (.*)$")
private val MD_BULLET = Regex("^\\s*[-*]\\s+(.*)$")
private val MD_QUOTE = Regex("^>\\s?(.*)$")
private val MD_INLINE_TOKEN = Regex("(\\*\\*(.+?)\\*\\*|`([^`]+)`|\\*(?!\\*)(.+?)(?<!\\*)\\*)")

/**
 * 輕量 Markdown 閱讀預覽卡片（零外部套件）：
 * 支援 H1–H3 標題、可點擊核取清單、項目符號、引用區塊與行內粗體／斜體／程式碼。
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
                    val h1Match = if (rawLine.isBlank()) null else MD_H1.matchEntire(rawLine)
                    val h2Match = if (rawLine.isBlank() || h1Match != null) null else MD_H2.matchEntire(rawLine)
                    val h3Match = if (rawLine.isBlank() || h1Match != null || h2Match != null) null else MD_H3.matchEntire(rawLine)
                    val checkedMatch = if (rawLine.isBlank() || h1Match != null || h2Match != null || h3Match != null) null else MD_CHECKED.matchEntire(rawLine)
                    val uncheckedMatch = if (rawLine.isBlank() || h1Match != null || h2Match != null || h3Match != null || checkedMatch != null) null else MD_UNCHECKED.matchEntire(rawLine)
                    val checklistMatch = checkedMatch ?: uncheckedMatch
                    val bulletMatch = if (rawLine.isBlank() || h1Match != null || h2Match != null || h3Match != null || checklistMatch != null) null else MD_BULLET.matchEntire(rawLine)
                    val quoteMatch = if (rawLine.isBlank() || h1Match != null || h2Match != null || h3Match != null || checklistMatch != null || bulletMatch != null) null else MD_QUOTE.matchEntire(rawLine)
                    when {
                        rawLine.isBlank() -> Spacer(modifier = Modifier.height(4.dp))

                        h1Match != null -> {
                            val body = h1Match.groupValues[1]
                            Text(
                                text = parseInlineMarkdown(body, codeBg),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = onSurface
                            )
                        }

                        h2Match != null -> {
                            val body = h2Match.groupValues[1]
                            Text(
                                text = parseInlineMarkdown(body, codeBg),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = onSurface
                            )
                        }

                        h3Match != null -> {
                            val body = h3Match.groupValues[1]
                            Text(
                                text = parseInlineMarkdown(body, codeBg),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = onSurface
                            )
                        }

                        checklistMatch != null -> {
                            val isChecked = checkedMatch != null
                            val body = checklistMatch.groupValues[1]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleChecklistLine(index) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    contentDescription = if (isChecked) "已完成" else "未完成",
                                    tint = if (isChecked) primary else muted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = parseInlineMarkdown(body, codeBg),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (isChecked) muted else onSurface
                                )
                            }
                        }

                        bulletMatch != null -> {
                            val body = bulletMatch.groupValues[1]
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(text = "•", color = primary, fontWeight = FontWeight.Bold)
                                Text(
                                    text = parseInlineMarkdown(body, codeBg),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = onSurface
                                )
                            }
                        }

                        quoteMatch != null -> {
                            val body = quoteMatch.groupValues[1]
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
                                    text = parseInlineMarkdown(body, codeBg),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontStyle = FontStyle.Italic,
                                    color = muted
                                )
                            }
                        }

                        else -> {
                            Text(
                                text = parseInlineMarkdown(rawLine, codeBg),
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

private fun parseInlineMarkdown(text: String, codeBackground: Color): AnnotatedString {
    return buildAnnotatedString {
        var cursor = 0
        MD_INLINE_TOKEN.findAll(text).forEach { match ->
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first))
            }
            val bold = match.groups[2]?.value
            val code = match.groups[3]?.value
            val italic = match.groups[4]?.value
            when {
                bold != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
                code != null -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBackground
                    )
                ) { append(" $code ") }
                italic != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(italic) }
                else -> append(match.value)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}
