package com.example.notepad.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notepad.data.local.entity.TimetableCourse
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.local.entity.TimetablePeriod
import com.example.notepad.data.local.entity.TimetableState
import com.example.notepad.ui.testing.UiTestTags

private val COL_PERIOD_WIDTH = 38.dp
internal val TIMETABLE_TIME_COLUMN_WIDTH = 50.dp

@Composable
internal fun TimetableHeaderRow(
    todayWeekday: Int?,
    dayCount: Int,
    isTimeColumnCollapsed: Boolean,
    timeColumnWidth: Dp,
    borderColor: Color,
    onToggleTimeColumn: () -> Unit
) {
    val timeColumnAlpha = (timeColumnWidth / TIMETABLE_TIME_COLUMN_WIDTH).coerceIn(0f, 1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 第 1 欄表頭：當時間欄折疊時可點擊此格（右側顯示「›」）快速重新展開
        Box(
            modifier = Modifier
                .width(COL_PERIOD_WIDTH)
                .fillMaxHeight()
                .background(
                    if (isTimeColumnCollapsed) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    } else {
                        Color.Transparent
                    }
                )
                .then(if (isTimeColumnCollapsed) Modifier.clickable(onClick = onToggleTimeColumn) else Modifier)
                .padding(vertical = 8.dp, horizontal = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "節數",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isTimeColumnCollapsed) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (isTimeColumnCollapsed) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "展開時間欄",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(11.dp)
                )
            }
        }

        // 第 2 欄表頭：點擊即可折疊／展開時間欄，讓週一至週五課程格獲得更多寬度
        if (timeColumnWidth > 0.dp) {
            VerticalDivider(thickness = 0.6.dp, color = borderColor)
            Box(
                modifier = Modifier
                    .width(timeColumnWidth)
                    .fillMaxHeight()
                    .testTag(UiTestTags.TIMETABLE_TIME_HEADER)
                    .semantics { contentDescription = "時間欄表頭，點擊可折疊" }
                    .clipToBounds()
                    .clickable(onClick = onToggleTimeColumn)
            ) {
                Row(
                    modifier = Modifier
                        .requiredWidth(TIMETABLE_TIME_COLUMN_WIDTH)
                        .fillMaxHeight()
                        .graphicsLayer { alpha = timeColumnAlpha }
                        .padding(vertical = 8.dp, horizontal = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "時間",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "折疊時間欄",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        val dayLabels = if (dayCount >= TimetableLogic.MAX_DAY_COUNT) {
            TimetableLogic.ALL_DAY_SINGLE_CHAR_LABELS
        } else {
            TimetableLogic.WEEKDAY_SHORT_LABELS
        }
        dayLabels.forEachIndexed { index, label ->
            val dayOfWeek = index + 1
            VerticalDivider(thickness = 0.6.dp, color = borderColor)
            HeaderCell(
                text = label,
                isHighlighted = todayWeekday == dayOfWeek,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HeaderCell(
    text: String,
    isHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(
                if (isHighlighted) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                } else {
                    Color.Transparent
                }
            )
            .padding(vertical = 8.dp, horizontal = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (isHighlighted) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TimetablePeriodRow(
    period: TimetablePeriod,
    timetableState: TimetableState,
    todayWeekday: Int?,
    isEditMode: Boolean,
    timeColumnWidth: Dp,
    borderColor: Color,
    onPeriodClick: () -> Unit,
    onCellClick: (dayOfWeek: Int) -> Unit
) {
    val (startTimeLine, endTimeLine) = remember(period.timeLabel) {
        TimetableLogic.formatTimeDisplayLines(period.timeLabel)
    }
    val timeColumnAlpha = (timeColumnWidth / TIMETABLE_TIME_COLUMN_WIDTH).coerceIn(0f, 1f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = 62.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 第 1 欄：節數（僅編輯模式可點擊修改或刪除此列）
        Box(
            modifier = Modifier
                .width(COL_PERIOD_WIDTH)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
                .then(if (isEditMode) Modifier.clickable(onClick = onPeriodClick) else Modifier)
                .padding(horizontal = 2.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = period.periodLabel,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // 第 2 欄：時間（可由表頭或頂部按鈕折疊；折疊期間仍可點擊「節數」欄編輯時間）
        if (timeColumnWidth > 0.dp) {
            VerticalDivider(thickness = 0.6.dp, color = borderColor)
            Box(
                modifier = Modifier
                    .width(timeColumnWidth)
                    .fillMaxHeight()
                    .clipToBounds()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.16f))
                    .then(if (isEditMode) Modifier.clickable(onClick = onPeriodClick) else Modifier)
            ) {
                Box(
                    modifier = Modifier
                        .requiredWidth(TIMETABLE_TIME_COLUMN_WIDTH)
                        .fillMaxHeight()
                        .graphicsLayer { alpha = timeColumnAlpha }
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (startTimeLine.isEmpty()) {
                        Text(
                            text = if (isEditMode) "時間" else "",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.outline,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = startTimeLine,
                                fontSize = 9.5.sp,
                                lineHeight = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = if (endTimeLine == null) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (endTimeLine != null) {
                                Text(
                                    text = endTimeLine,
                                    fontSize = 9.5.sp,
                                    lineHeight = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 第 3 欄起：星期一～星期五（開啟週末時延伸至星期日）
        for (dayOfWeek in 1..timetableState.dayCount) {
            VerticalDivider(thickness = 0.6.dp, color = borderColor)
            val course = timetableState.getCourse(period.index, dayOfWeek)
            val isTodayColumn = todayWeekday == dayOfWeek
            TimetableCourseCell(
                course = course,
                isTodayColumn = isTodayColumn,
                isEditMode = isEditMode,
                onClick = { onCellClick(dayOfWeek) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}

/**
 * 編輯模式下顯示於最上方及各列之間的快速插入列分隔條（點擊即於該處插入一列並下移後續課程）
 */
@Composable
internal fun TimetableInsertRowDivider(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
            .clickable(onClick = onClick)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.03f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 0.8.dp,
            color = lineColor
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "插入",
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 0.8.dp,
            color = lineColor
        )
    }
}

@Composable
private fun TimetableCourseCell(
    course: TimetableCourse?,
    isTodayColumn: Boolean,
    isEditMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val emptyBg = if (isTodayColumn) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.045f)
    } else {
        Color.Transparent
    }
    // 檢視模式下：空白格不可點擊（避免誤觸），已有課程格點擊僅開啟唯讀詳情；編輯模式下全格皆可點擊編輯
    val cellClickable = isEditMode || course != null

    Box(
        modifier = modifier
            .background(emptyBg)
            .then(if (cellClickable) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        if (course != null) {
            val accentBorderColor = Color(course.color)

            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(7.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, accentBorderColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 3.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = course.courseName,
                        fontSize = 10.5.sp,
                        lineHeight = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = course.location.ifBlank { course.note }
                    if (subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = subtitle,
                            fontSize = 8.5.sp,
                            lineHeight = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
