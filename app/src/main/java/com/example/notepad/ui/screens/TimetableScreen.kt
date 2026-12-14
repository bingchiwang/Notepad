package com.example.notepad.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.notepad.data.local.entity.TimetableCourse
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.local.entity.TimetablePeriod
import com.example.notepad.data.local.entity.TimetableState
import com.example.notepad.data.preferences.TimetablePreferences
import com.example.notepad.ui.components.AppButtonThemeDefaults
import com.example.notepad.ui.components.ColorPickerRow
import com.example.notepad.ui.components.ConfirmDeleteDialog
import com.example.notepad.ui.components.showFeedback
import com.example.notepad.ui.theme.ColorContrastUtils
import kotlinx.coroutines.launch
import java.util.Locale

private val COL_PERIOD_WIDTH = 38.dp
private val COL_TIME_WIDTH = 50.dp

/**
 * 可動態增減列數（1～15 列 × 7 欄）之每週課表主畫面（置於「待辦」與「月曆」之間）
 *
 * - 固定 7 欄：第 1 欄「節數」、第 2 欄「時間」（點擊皆可自由更改或刪除此列）、第 3～7 欄「星期一～星期五」
 * - 支援自由新增／減少節次列（預設 12 列，範圍 1～15 列），刪列前一律二次確認並自動遞補下方課程
 * - 一屏完整顯示全部 7 欄免左右滑動，表頭固定於頂部、節次內容支援流暢垂直捲動
 * - 每格課程支援自訂名稱、教室／地點、教師／備註與底色（自動套用 WCAG 高對比字色）
 */
@Composable
fun TimetableScreen(
    timetablePreferences: TimetablePreferences,
    onTimetableChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val timetableState by timetablePreferences.timetableFlow.collectAsState(
        initial = TimetableLogic.defaultState()
    )
    val todayWeekday = remember { TimetableLogic.currentWeekdayIndex() }
    val periodCount = timetableState.periods.size
    val canAddRow = periodCount < TimetableLogic.MAX_PERIOD_COUNT
    val canRemoveRow = periodCount > TimetableLogic.MIN_PERIOD_COUNT

    var editingPeriod by remember { mutableStateOf<TimetablePeriod?>(null) }
    var editingCell by remember { mutableStateOf<Pair<TimetablePeriod, Int>?>(null) }
    var pendingDeleteCourse by remember { mutableStateOf<TimetableCourse?>(null) }
    var pendingDeletePeriod by remember { mutableStateOf<TimetablePeriod?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showConfirmClearAll by remember { mutableStateOf(false) }
    var showConfirmResetPeriods by remember { mutableStateOf(false) }

    val gridBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val surfaceColor = MaterialTheme.colorScheme.surface

    fun handleAddRow() {
        if (!canAddRow) {
            showFeedback(context, "課表列數已達上限 ${TimetableLogic.MAX_PERIOD_COUNT} 列")
            return
        }
        coroutineScope.launch {
            try {
                val added = timetablePreferences.addPeriod()
                if (added) {
                    val newCount = (periodCount + 1).coerceAtMost(TimetableLogic.MAX_PERIOD_COUNT)
                    onTimetableChanged()
                    showFeedback(context, "已新增第 $newCount 列（目前 $newCount/${TimetableLogic.MAX_PERIOD_COUNT} 列）")
                    listState.animateScrollToItem(newCount)
                } else {
                    showFeedback(context, "課表列數已達上限 ${TimetableLogic.MAX_PERIOD_COUNT} 列")
                }
            } catch (e: Exception) {
                showFeedback(context, "新增列失敗: ${e.localizedMessage ?: "發生錯誤"}")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 頂部精簡狀態列與增減列控制工具列
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${periodCount}/${TimetableLogic.MAX_PERIOD_COUNT} 列",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                ) {
                    Text(
                        text = "已排 ${timetableState.courses.size} 堂",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 減少最末列按鈕
                FilledTonalIconButton(
                    onClick = {
                        timetableState.periods.lastOrNull()?.let { lastPeriod ->
                            pendingDeletePeriod = lastPeriod
                        }
                    },
                    enabled = canRemoveRow,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "減少一列",
                        modifier = Modifier.size(16.dp)
                    )
                }

                // 新增一列按鈕（上限 15 列）
                FilledTonalButton(
                    onClick = { handleAddRow() },
                    enabled = canAddRow,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("加列", style = MaterialTheme.typography.labelMedium)
                }

                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "課表更多操作",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("重設預設節數與時間") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                showConfirmResetPeriods = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "清空全部課程",
                                    color = if (timetableState.courses.isNotEmpty()) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    }
                                )
                            },
                            enabled = timetableState.courses.isNotEmpty(),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = null,
                                    tint = if (timetableState.courses.isNotEmpty()) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                showConfirmClearAll = true
                            }
                        )
                    }
                }
            }
        }

        // 主體 N×7 課表卡片（固定表頭 + 可動態增減至 15 列之垂直捲動格線）
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            color = surfaceColor,
            border = BorderStroke(1.dp, gridBorderColor),
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 固定表頭列：節數 | 時間 | 週一 | 週二 | 週三 | 週四 | 週五
                TimetableHeaderRow(
                    todayWeekday = todayWeekday,
                    borderColor = gridBorderColor
                )

                HorizontalDivider(thickness = 1.dp, color = gridBorderColor)

                // 動態列數課表主體（1～15 列，垂直捲動）
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(
                        items = timetableState.periods,
                        key = { period -> period.index }
                    ) { period ->
                        TimetablePeriodRow(
                            period = period,
                            timetableState = timetableState,
                            todayWeekday = todayWeekday,
                            borderColor = gridBorderColor,
                            onPeriodClick = { editingPeriod = period },
                            onCellClick = { dayOfWeek -> editingCell = period to dayOfWeek }
                        )
                        HorizontalDivider(thickness = 0.6.dp, color = gridBorderColor)
                    }

                    // 表格底部快速新增列或上限提示
                    item(key = "timetable_footer_row") {
                        if (canAddRow) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { handleAddRow() }
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "新增第 ${periodCount + 1} 列（上限 ${TimetableLogic.MAX_PERIOD_COUNT} 列）",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "已達最大列數上限（${TimetableLogic.MAX_PERIOD_COUNT} 列），點擊節數或時間可編輯或刪除該列",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // --- 對話框：自由編輯節數與時間（含刪除此列選項） ---
    editingPeriod?.let { targetPeriod ->
        EditTimetablePeriodDialog(
            period = targetPeriod,
            canDeleteRow = canRemoveRow,
            onDismiss = { editingPeriod = null },
            onSave = { newLabel, newTime ->
                coroutineScope.launch {
                    try {
                        timetablePreferences.updatePeriod(
                            periodIndex = targetPeriod.index,
                            periodLabel = newLabel,
                            timeLabel = newTime
                        )
                        onTimetableChanged()
                        showFeedback(context, "已更新第 ${targetPeriod.index + 1} 列節數與時間")
                        editingPeriod = null
                    } catch (e: Exception) {
                        showFeedback(context, "更新節次失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onRequestDeleteRow = {
                editingPeriod = null
                pendingDeletePeriod = targetPeriod
            }
        )
    }

    // --- 對話框：新增／編輯單一課程格 ---
    editingCell?.let { (targetPeriod, dayOfWeek) ->
        val existingCourse = timetableState.getCourse(targetPeriod.index, dayOfWeek)
        EditTimetableCourseDialog(
            period = targetPeriod,
            dayOfWeek = dayOfWeek,
            existingCourse = existingCourse,
            onDismiss = { editingCell = null },
            onSave = { name, location, note, color ->
                coroutineScope.launch {
                    try {
                        timetablePreferences.upsertCourse(
                            periodIndex = targetPeriod.index,
                            dayOfWeek = dayOfWeek,
                            courseName = name,
                            location = location,
                            note = note,
                            color = color
                        )
                        onTimetableChanged()
                        showFeedback(
                            context,
                            if (existingCourse == null) "已新增課程「$name」" else "已更新課程「$name」"
                        )
                        editingCell = null
                    } catch (e: Exception) {
                        showFeedback(context, "儲存課程失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onRequestDelete = {
                if (existingCourse != null) {
                    editingCell = null
                    pendingDeleteCourse = existingCourse
                }
            }
        )
    }

    // --- 二次確認：刪除指定課表列 ---
    pendingDeletePeriod?.let { periodToDelete ->
        val affectedCourses = TimetableLogic.countCoursesInPeriod(timetableState, periodToDelete.index)
        val itemLabel = buildString {
            append("第 ${periodToDelete.index + 1} 列（節數 ${periodToDelete.periodLabel}）")
            if (affectedCourses > 0) {
                append("，並一併清除該列 $affectedCourses 堂課程")
            }
        }
        ConfirmDeleteDialog(
            itemName = itemLabel,
            onConfirm = {
                coroutineScope.launch {
                    try {
                        val removed = timetablePreferences.removePeriod(periodToDelete.index)
                        if (removed) {
                            onTimetableChanged()
                            val remainingCount = (periodCount - 1).coerceAtLeast(TimetableLogic.MIN_PERIOD_COUNT)
                            showFeedback(
                                context,
                                "已刪除第 ${periodToDelete.index + 1} 列（目前 $remainingCount/${TimetableLogic.MAX_PERIOD_COUNT} 列）"
                            )
                        } else {
                            showFeedback(context, "至少需保留 1 列課表")
                        }
                        pendingDeletePeriod = null
                    } catch (e: Exception) {
                        showFeedback(context, "刪除列失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { pendingDeletePeriod = null }
        )
    }

    // --- 二次確認：刪除單一課程 ---
    pendingDeleteCourse?.let { courseToDelete ->
        ConfirmDeleteDialog(
            itemName = courseToDelete.courseName,
            onConfirm = {
                coroutineScope.launch {
                    try {
                        timetablePreferences.removeCourse(
                            periodIndex = courseToDelete.periodIndex,
                            dayOfWeek = courseToDelete.dayOfWeek
                        )
                        onTimetableChanged()
                        showFeedback(context, "已清除課程「${courseToDelete.courseName}」")
                        pendingDeleteCourse = null
                    } catch (e: Exception) {
                        showFeedback(context, "清除課程失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { pendingDeleteCourse = null }
        )
    }

    // --- 二次確認：清空全部課程 ---
    if (showConfirmClearAll) {
        ConfirmDeleteDialog(
            itemName = "全部 ${timetableState.courses.size} 堂課表課程（節數、時間與列數將保留）",
            onConfirm = {
                coroutineScope.launch {
                    try {
                        timetablePreferences.clearAllCourses()
                        onTimetableChanged()
                        showFeedback(context, "已清空全部課程")
                        showConfirmClearAll = false
                    } catch (e: Exception) {
                        showFeedback(context, "清空失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { showConfirmClearAll = false }
        )
    }

    // --- 二次確認：重設目前各列預設節數與時間 ---
    if (showConfirmResetPeriods) {
        AlertDialog(
            onDismissRequest = { showConfirmResetPeriods = false },
            title = { Text("重設預設節數與時間", fontWeight = FontWeight.Bold) },
            text = { Text("確定要將目前 $periodCount 列的「節數」與「時間」恢復為預設課表設定嗎？已排入的課程將完整保留。") },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            try {
                                timetablePreferences.resetPeriodsToDefault()
                                onTimetableChanged()
                                showFeedback(context, "已恢復預設節數與時間")
                                showConfirmResetPeriods = false
                            } catch (e: Exception) {
                                showFeedback(context, "重設失敗: ${e.localizedMessage ?: "發生錯誤"}")
                            }
                        }
                    },
                    colors = AppButtonThemeDefaults.filledColors(),
                    border = AppButtonThemeDefaults.filledBorder()
                ) {
                    Text("確認重設")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmResetPeriods = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun TimetableHeaderRow(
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
private fun TimetablePeriodRow(
    period: TimetablePeriod,
    timetableState: TimetableState,
    todayWeekday: Int?,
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
        // 第 1 欄：節數（點擊可自由修改或刪除此列）
        Box(
            modifier = Modifier
                .width(COL_PERIOD_WIDTH)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
                .clickable(onClick = onPeriodClick)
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

        // 第 2 欄：時間（點擊可自由修改或刪除此列）
        Box(
            modifier = Modifier
                .width(COL_TIME_WIDTH)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.16f))
                .clickable(onClick = onPeriodClick)
                .padding(horizontal = 2.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            if (startTimeLine.isEmpty()) {
                Text(
                    text = "時間",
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val emptyBg = if (isTodayColumn) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.045f)
    } else {
        Color.Transparent
    }

    Box(
        modifier = modifier
            .background(emptyBg)
            .clickable(onClick = onClick)
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        if (course != null) {
            val bgColor = Color(course.color)
            val textColor = ColorContrastUtils.bestOnBackgroundColor(bgColor)
            val needBorder = ColorContrastUtils.needsSubtleBorder(
                containerColor = bgColor,
                surfaceColor = MaterialTheme.colorScheme.surface
            )

            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(7.dp),
                color = bgColor,
                border = if (needBorder) {
                    BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                } else null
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
                        color = textColor,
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
                            color = textColor.copy(alpha = 0.88f),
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

/**
 * 編輯單一列「節數」與「時間」對話框（支援自由文字輸入、快捷時間選擇器及刪除此列）
 */
@Composable
private fun EditTimetablePeriodDialog(
    period: TimetablePeriod,
    canDeleteRow: Boolean,
    onDismiss: () -> Unit,
    onSave: (periodLabel: String, timeLabel: String) -> Unit,
    onRequestDeleteRow: () -> Unit
) {
    val context = LocalContext.current
    var periodLabel by remember(period) { mutableStateOf(period.periodLabel) }
    var timeLabel by remember(period) { mutableStateOf(period.timeLabel) }
    var periodError by remember { mutableStateOf<String?>(null) }

    val (parsedStart, parsedEnd) = remember(timeLabel) {
        TimetableLogic.formatTimeDisplayLines(timeLabel)
    }

    fun parseHourMinuteOrDefault(raw: String?, defaultHour: Int, defaultMinute: Int): Pair<Int, Int> {
        val parts = raw?.split(":") ?: return defaultHour to defaultMinute
        if (parts.size != 2) return defaultHour to defaultMinute
        val h = parts[0].trim().toIntOrNull()?.coerceIn(0, 23) ?: defaultHour
        val m = parts[1].trim().toIntOrNull()?.coerceIn(0, 59) ?: defaultMinute
        return h to m
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "編輯第 ${period.index + 1} 列節數與時間",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = periodLabel,
                    onValueChange = {
                        periodLabel = it
                        periodError = null
                    },
                    label = { Text("節數名稱（第 1 欄）") },
                    placeholder = { Text("例如：1、第1節、早自習、A") },
                    isError = periodError != null,
                    supportingText = periodError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = timeLabel,
                    onValueChange = { timeLabel = it },
                    label = { Text("上課時間（第 2 欄）") },
                    placeholder = { Text("例如：08:10-09:00") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 快速點選開始／結束時間，自動組裝 HH:mm-HH:mm
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val (h, m) = parseHourMinuteOrDefault(parsedStart, 8, 10)
                            TimePickerDialog(
                                context,
                                { _, pickedH, pickedM ->
                                    val newStart = String.format(Locale.US, "%02d:%02d", pickedH, pickedM)
                                    val endPart = parsedEnd ?: String.format(
                                        Locale.US,
                                        "%02d:%02d",
                                        (pickedH + ((pickedM + 50) / 60)) % 24,
                                        (pickedM + 50) % 60
                                    )
                                    timeLabel = "$newStart-$endPart"
                                },
                                h,
                                m,
                                true
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("選開始時間", style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = {
                            val (h, m) = parseHourMinuteOrDefault(parsedEnd, 9, 0)
                            TimePickerDialog(
                                context,
                                { _, pickedH, pickedM ->
                                    val newEnd = String.format(Locale.US, "%02d:%02d", pickedH, pickedM)
                                    val startPart = parsedStart.ifBlank { "08:10" }
                                    timeLabel = "$startPart-$newEnd"
                                },
                                h,
                                m,
                                true
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("選結束時間", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canDeleteRow) {
                        TextButton(
                            onClick = onRequestDeleteRow,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("刪除此列")
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onDismiss) {
                            Text("取消")
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = {
                                val trimmed = periodLabel.trim()
                                if (trimmed.isEmpty()) {
                                    periodError = "請輸入節數名稱"
                                    showFeedback(context, "請輸入節數名稱")
                                } else {
                                    onSave(trimmed, timeLabel.trim())
                                }
                            },
                            colors = AppButtonThemeDefaults.filledColors(),
                            border = AppButtonThemeDefaults.filledBorder()
                        ) {
                            Text("儲存")
                        }
                    }
                }
            }
        }
    }
}

/**
 * 新增或編輯單一課表課程格對話框
 */
@Composable
private fun EditTimetableCourseDialog(
    period: TimetablePeriod,
    dayOfWeek: Int,
    existingCourse: TimetableCourse?,
    onDismiss: () -> Unit,
    onSave: (courseName: String, location: String, note: String, color: Long) -> Unit,
    onRequestDelete: () -> Unit
) {
    val context = LocalContext.current
    var courseName by remember(existingCourse, period.index, dayOfWeek) {
        mutableStateOf(existingCourse?.courseName ?: "")
    }
    var location by remember(existingCourse, period.index, dayOfWeek) {
        mutableStateOf(existingCourse?.location ?: "")
    }
    var note by remember(existingCourse, period.index, dayOfWeek) {
        mutableStateOf(existingCourse?.note ?: "")
    }
    var selectedColor by remember(existingCourse, period.index, dayOfWeek) {
        mutableLongStateOf(existingCourse?.color ?: TimetableLogic.DEFAULT_COURSE_COLOR)
    }
    var nameError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (existingCourse == null) "新增課程" else "編輯課程",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val subtitle = buildString {
                        append(TimetableLogic.weekdayFullLabel(dayOfWeek))
                        append(" · 節數 ${period.periodLabel}")
                        if (period.timeLabel.isNotBlank()) {
                            append("（${period.timeLabel}）")
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = courseName,
                    onValueChange = {
                        courseName = it
                        nameError = null
                    },
                    label = { Text("課程名稱 *") },
                    placeholder = { Text("例如：微積分、英文會話") },
                    isError = nameError != null,
                    supportingText = nameError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("教室 / 地點（選填）") },
                    placeholder = { Text("例如：資工館 201") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("授課教師 / 備註（選填）") },
                    placeholder = { Text("例如：王教授、帶實驗手冊") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "課程顏色標記",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ColorPickerRow(
                        selectedColor = selectedColor,
                        onColorSelected = { selectedColor = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (existingCourse != null) {
                        TextButton(
                            onClick = onRequestDelete,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("清除")
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onDismiss) {
                            Text("取消")
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = {
                                val trimmedName = courseName.trim()
                                if (trimmedName.isEmpty()) {
                                    nameError = "課程名稱不得為空白"
                                    showFeedback(context, "課程名稱不得為空白")
                                } else {
                                    onSave(trimmedName, location.trim(), note.trim(), selectedColor)
                                }
                            },
                            colors = AppButtonThemeDefaults.filledColors(),
                            border = AppButtonThemeDefaults.filledBorder()
                        ) {
                            Text("儲存")
                        }
                    }
                }
            }
        }
    }
}
