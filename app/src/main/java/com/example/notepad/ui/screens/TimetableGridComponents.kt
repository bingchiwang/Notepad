package com.example.notepad.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notepad.data.local.entity.TimetableCourse
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.local.entity.TimetablePeriod
import com.example.notepad.data.local.entity.TimetableState

private val COL_PERIOD_WIDTH = 38.dp
private val COL_TIME_WIDTH = 50.dp

@Composable
internal fun TimetableHeaderRow(
    todayWeekday: Int?,
    borderColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HeaderCell(
            text = "節數",
            isHighlighted = false,
            modifier = Modifier.width(COL_PERIOD_WIDTH)
        )
        VerticalDivider(thickness = 0.6.dp, color = borderColor)
        HeaderCell(
            text = "時間",
            isHighlighted = false,
            modifier = Modifier.width(COL_TIME_WIDTH)
        )

        TimetableLogic.WEEKDAY_SHORT_LABELS.forEachIndexed { index, label ->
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
    borderColor: Color,
    onPeriodClick: () -> Unit,
    onCellClick: (dayOfWeek: Int) -> Unit
) {
    val (startTimeLine, endTimeLine) = remember(period.timeLabel) {
        TimetableLogic.formatTimeDisplayLines(period.timeLabel)
    }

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

        VerticalDivider(thickness = 0.6.dp, color = borderColor)

        // 第 2 欄：時間（僅編輯模式可點擊修改或刪除此列）
        Box(
            modifier = Modifier
                .width(COL_TIME_WIDTH)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.16f))
                .then(if (isEditMode) Modifier.clickable(onClick = onPeriodClick) else Modifier)
                .padding(horizontal = 2.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            if (startTimeLine.isEmpty()) {
                Text(
                    text = if (isEditMode) "時間" else "",
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.outline,
                    textAlign = TextAlign.Center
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

        // 第 3～7 欄：星期一～星期五
        for (dayOfWeek in 1..TimetableLogic.DAY_COUNT) {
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
