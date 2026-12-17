package com.example.notepad.ui.screens

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.notepad.data.local.entity.TimetableSemester
import com.example.notepad.data.local.entity.TimetableSlot
import com.example.notepad.data.local.entity.TimetableState
import com.example.notepad.data.preferences.TimetablePreferences
import com.example.notepad.reminder.TimetableReminderLogic
import com.example.notepad.reminder.TimetableReminderScheduler
import com.example.notepad.reminder.TimetableReminderSettings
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
 * 待二次確認清除之課程節次群組（支援單格清除或整門多節課清除）
 */
private data class PendingCourseRemoval(
    val courseName: String,
    val slots: Set<TimetableSlot>,
    val confirmLabel: String
)

/**
 * 支援多學期切換、1～15 列動態增減與檢視／編輯鎖定模式之每週課表主畫面（置於「待辦」與「月曆」之間）
 *
 * - 支援建立並保留多學期課表（不刪除當學期即可新增下學期課表，並隨時切換、重新命名或刪除）
 * - 預設為「檢視模式」防誤觸：不能直接點擊課表修改節數、時間或課程（點已有課程僅顯示唯讀詳情）；
 *   須按下頂部「編輯」鍵後才解鎖所有編輯、多節選課與增減列操作，按「完成」即鎖回檢視模式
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
    val activeSemester = timetableState.activeSemester
    val todayWeekday = remember { TimetableLogic.currentWeekdayIndex() }
    val periodCount = timetableState.periods.size
    val canAddRow = periodCount < TimetableLogic.MAX_PERIOD_COUNT
    val canRemoveRow = periodCount > TimetableLogic.MIN_PERIOD_COUNT

    // 預設鎖定為檢視模式，需按下「編輯」鍵才能更動課表內容
    var isEditMode by remember { mutableStateOf(false) }

    var showSemesterMenu by remember { mutableStateOf(false) }
    var showAddSemesterDialog by remember { mutableStateOf(false) }
    var renamingSemester by remember { mutableStateOf<TimetableSemester?>(null) }
    var pendingDeleteSemester by remember { mutableStateOf<TimetableSemester?>(null) }

    var viewingCourse by remember { mutableStateOf<TimetableCourse?>(null) }
    var editingPeriod by remember { mutableStateOf<TimetablePeriod?>(null) }
    var editingCell by remember { mutableStateOf<Pair<TimetablePeriod, Int>?>(null) }
    var pendingCourseRemoval by remember { mutableStateOf<PendingCourseRemoval?>(null) }
    var pendingDeletePeriod by remember { mutableStateOf<TimetablePeriod?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showConfirmClearAll by remember { mutableStateOf(false) }
    var showConfirmResetPeriods by remember { mutableStateOf(false) }

    val gridBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val cardBorderColor = if (isEditMode) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    } else {
        gridBorderColor
    }
    val surfaceColor = MaterialTheme.colorScheme.surface
    var showClassReminderDialog by remember { mutableStateOf(false) }
    var classReminderSettings by remember {
        mutableStateOf(TimetableReminderScheduler.readSettings(context))
    }

    fun handleAddRow() {
        if (!isEditMode) return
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

    if (showClassReminderDialog) {
        var enabledDraft by remember(showClassReminderDialog) { mutableStateOf(classReminderSettings.enabled) }
        var leadDraft by remember(showClassReminderDialog) { mutableIntStateOf(classReminderSettings.leadMinutes) }
        val nextPreview = remember(activeSemester, leadDraft, enabledDraft) {
            if (!enabledDraft) null else TimetableReminderLogic.findNextClassOccurrence(
                semester = activeSemester,
                leadMinutes = leadDraft,
                nowMillis = System.currentTimeMillis()
            )
        }
        AlertDialog(
            onDismissRequest = { showClassReminderDialog = false },
            title = { Text("課表課前自動提醒", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("啟用上課前提醒", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = enabledDraft, onCheckedChange = { enabledDraft = it })
                    }
                    Text(
                        text = "提前提醒時間（連續多節同課僅於首節前提醒一次，勿擾時段自動靜音）：",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TimetableReminderSettings.PRESET_LEAD_MINUTES.forEach { mins ->
                            FilterChip(
                                selected = leadDraft == mins,
                                onClick = { leadDraft = mins },
                                enabled = enabledDraft,
                                label = { Text("${mins}分", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (enabledDraft) {
                        val previewText = nextPreview?.let {
                            "下一堂排程：${TimetableReminderLogic.formatOccurrenceSummary(it)}"
                        } ?: "目前學期尚無可解析時間的課程可排程"
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = AppButtonThemeDefaults.filledColors(),
                    border = AppButtonThemeDefaults.filledBorder(),
                    onClick = {
                        val saved = TimetableReminderScheduler.saveSettings(
                            context,
                            TimetableReminderSettings(enabled = enabledDraft, leadMinutes = leadDraft)
                        )
                        classReminderSettings = saved
                        showClassReminderDialog = false
                        coroutineScope.launch {
                            val next = TimetableReminderScheduler.syncSchedule(context)
                            val msg = when {
                                !saved.enabled -> "已關閉課表課前提醒"
                                next != null -> "已開啟課前 ${saved.leadMinutes} 分鐘提醒（下次：${next.courseName}）"
                                else -> "已開啟課前提醒（尚無待排程課程）"
                            }
                            showFeedback(context, msg)
                        }
                    }
                ) {
                    Text("儲存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClassReminderDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // === 第 1 排：多學期切換選單 + 「編輯 / 完成」鎖定鍵 ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左側：學期切換與管理下拉選單（檢視與編輯模式下皆可隨時切換學期）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showSemesterMenu = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.School,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = activeSemester.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 128.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "切換或管理學期",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showSemesterMenu,
                        onDismissRequest = { showSemesterMenu = false }
                    ) {
                        timetableState.semesters.forEach { semester ->
                            val isSelected = semester.id == activeSemester.id
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = semester.name,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        Text(
                                            text = "(${semester.courses.size}堂)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                leadingIcon = {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "目前學期",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.size(18.dp))
                                    }
                                },
                                onClick = {
                                    showSemesterMenu = false
                                    if (!isSelected) {
                                        coroutineScope.launch {
                                            try {
                                                timetablePreferences.selectSemester(semester.id)
                                                onTimetableChanged()
                                                showFeedback(context, "已切換至「${semester.name}」")
                                            } catch (e: Exception) {
                                                showFeedback(context, "切換學期失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                            }
                                        }
                                    }
                                }
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "新增學期課表",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showSemesterMenu = false
                                showAddSemesterDialog = true
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("重新命名目前學期") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.DriveFileRenameOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showSemesterMenu = false
                                renamingSemester = activeSemester
                            }
                        )

                        if (timetableState.semesters.size > 1) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "刪除目前學期",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showSemesterMenu = false
                                    pendingDeleteSemester = activeSemester
                                }
                            )
                        }
                    }
                }

                if (!isEditMode) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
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
            }

            // 右側：課前提醒設定鈕 + 檢視／編輯切換按鈕（未按編輯鍵時課表為唯讀鎖定狀態）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { showClassReminderDialog = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (classReminderSettings.enabled) {
                            Icons.Default.NotificationsActive
                        } else {
                            Icons.Default.NotificationsNone
                        },
                        contentDescription = "課前提醒設定",
                        tint = if (classReminderSettings.enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }

            if (isEditMode) {
                Button(
                    onClick = {
                        isEditMode = false
                        showFeedback(context, "已結束課表編輯模式")
                    },
                    colors = AppButtonThemeDefaults.filledColors(),
                    border = AppButtonThemeDefaults.filledBorder(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("完成", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            } else {
                FilledTonalButton(
                    onClick = {
                        isEditMode = true
                        showFeedback(context, "已進入編輯模式，點擊節數／時間或課程格即可修改")
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("編輯", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            }
        }

        // === 第 2 排（僅編輯模式展開）：列數調整（- 減列 / + 加列）與重設／清空選單 ===
        AnimatedVisibility(visible = isEditMode) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "編輯中・${periodCount}/${TimetableLogic.MAX_PERIOD_COUNT} 列・已排 ${timetableState.courses.size} 堂",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "點擊節數／時間或課程格修改內容",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                timetableState.periods.lastOrNull()?.let { lastPeriod ->
                                    pendingDeletePeriod = lastPeriod
                                }
                            },
                            enabled = canRemoveRow,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "減少一列",
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        FilledTonalButton(
                            onClick = { handleAddRow() },
                            enabled = canAddRow,
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("加列", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }

                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "本學期課表更多操作",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("重設本學期節數與時間") },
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
                                            text = "清空本學期課程",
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
            }
        }

        // === 主體 N×7 課表卡片（固定表頭 + 可動態增減至 15 列之垂直捲動格線） ===
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            color = surfaceColor,
            border = BorderStroke(if (isEditMode) 1.5.dp else 1.dp, cardBorderColor),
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
                        key = { period -> "${activeSemester.id}_${period.index}" }
                    ) { period ->
                        TimetablePeriodRow(
                            period = period,
                            timetableState = timetableState,
                            todayWeekday = todayWeekday,
                            isEditMode = isEditMode,
                            borderColor = gridBorderColor,
                            onPeriodClick = {
                                if (isEditMode) {
                                    editingPeriod = period
                                }
                            },
                            onCellClick = { dayOfWeek ->
                                if (isEditMode) {
                                    editingCell = period to dayOfWeek
                                } else {
                                    timetableState.getCourse(period.index, dayOfWeek)?.let { course ->
                                        viewingCourse = course
                                    }
                                }
                            }
                        )
                        if (isEditMode || period.index < timetableState.periods.lastIndex) {
                            HorizontalDivider(thickness = 0.6.dp, color = gridBorderColor)
                        }
                    }

                    // 表格底部快速新增列（僅於編輯模式顯示，檢視模式維持清爽不誤觸）
                    if (isEditMode) {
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
    }

    // --- 唯讀對話框（檢視模式點擊課程格僅顯示詳情，不可直接編輯） ---
    viewingCourse?.let { course ->
        CourseDetailReadOnlyDialog(
            timetableState = timetableState,
            course = course,
            onDismiss = { viewingCourse = null }
        )
    }

    // --- 對話框：新增下學期／新學期課表（保留既有學期不刪除） ---
    if (showAddSemesterDialog) {
        AddSemesterDialog(
            suggestedName = TimetableLogic.suggestNextSemesterName(timetableState.semesters),
            activeSemesterName = activeSemester.name,
            existingSemesters = timetableState.semesters,
            onDismiss = { showAddSemesterDialog = false },
            onCreate = { name, copyPeriods ->
                coroutineScope.launch {
                    try {
                        val created = timetablePreferences.addSemester(
                            name = name,
                            copyPeriodsFromActive = copyPeriods
                        )
                        onTimetableChanged()
                        showFeedback(context, "已新增並切換至「${created.name}」（原學期已完整保留）")
                        showAddSemesterDialog = false
                    } catch (e: Exception) {
                        showFeedback(context, e.localizedMessage ?: "新增學期失敗")
                    }
                }
            }
        )
    }

    // --- 對話框：重新命名學期 ---
    renamingSemester?.let { targetSemester ->
        RenameSemesterDialog(
            semester = targetSemester,
            existingSemesters = timetableState.semesters,
            onDismiss = { renamingSemester = null },
            onRename = { newName ->
                coroutineScope.launch {
                    try {
                        timetablePreferences.renameSemester(targetSemester.id, newName)
                        onTimetableChanged()
                        showFeedback(context, "已重新命名為「$newName」")
                        renamingSemester = null
                    } catch (e: Exception) {
                        showFeedback(context, e.localizedMessage ?: "重新命名失敗")
                    }
                }
            }
        )
    }

    // --- 二次確認：刪除指定學期 ---
    pendingDeleteSemester?.let { semesterToDelete ->
        val label = buildString {
            append("學期「${semesterToDelete.name}」")
            if (semesterToDelete.courses.isNotEmpty()) {
                append("（含 ${semesterToDelete.courses.size} 堂課程）")
            }
        }
        ConfirmDeleteDialog(
            itemName = label,
            onConfirm = {
                coroutineScope.launch {
                    try {
                        val deleted = timetablePreferences.deleteSemester(semesterToDelete.id)
                        if (deleted) {
                            onTimetableChanged()
                            showFeedback(context, "已刪除學期「${semesterToDelete.name}」")
                        } else {
                            showFeedback(context, "至少需保留一個學期課表")
                        }
                        pendingDeleteSemester = null
                    } catch (e: Exception) {
                        showFeedback(context, "刪除學期失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { pendingDeleteSemester = null }
        )
    }

    // --- 對話框：自由編輯節數與時間（僅編輯模式觸發） ---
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

    // --- 對話框：新增／編輯課程（僅編輯模式觸發，支援一門課同日與跨星期多選節次） ---
    editingCell?.let { (targetPeriod, dayOfWeek) ->
        val existingCourse = timetableState.getCourse(targetPeriod.index, dayOfWeek)
        val anchorSlot = TimetableSlot(periodIndex = targetPeriod.index, dayOfWeek = dayOfWeek)
        val originalSlots = remember(existingCourse, timetableState, anchorSlot) {
            if (existingCourse != null) {
                TimetableLogic.findRelatedSlots(timetableState, existingCourse)
            } else {
                emptySet()
            }
        }
        EditTimetableCourseDialog(
            timetableState = timetableState,
            anchorPeriod = targetPeriod,
            anchorDayOfWeek = dayOfWeek,
            existingCourse = existingCourse,
            originalSlots = originalSlots,
            onDismiss = { editingCell = null },
            onSave = { selectedSlots, name, location, note, color ->
                coroutineScope.launch {
                    try {
                        timetablePreferences.upsertCourseSlots(
                            selectedSlots = selectedSlots,
                            originalSlots = originalSlots,
                            courseName = name,
                            location = location,
                            note = note,
                            color = color,
                            groupId = existingCourse?.groupId.orEmpty()
                        )
                        onTimetableChanged()
                        val msg = if (selectedSlots.size > 1) {
                            "已將「$name」套用至 ${selectedSlots.size} 節課"
                        } else if (existingCourse == null) {
                            "已新增課程「$name」"
                        } else {
                            "已更新課程「$name」"
                        }
                        showFeedback(context, msg)
                        editingCell = null
                    } catch (e: Exception) {
                        showFeedback(context, "儲存課程失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onRequestDeleteSlots = { slotsToDelete, deleteAllForCourse ->
                if (existingCourse != null && slotsToDelete.isNotEmpty()) {
                    editingCell = null
                    val label = if (deleteAllForCourse && slotsToDelete.size > 1) {
                        "「${existingCourse.courseName}」全部 ${slotsToDelete.size} 節課"
                    } else {
                        "「${existingCourse.courseName}」（${TimetableLogic.weekdayShortLabel(dayOfWeek)} 節 ${targetPeriod.periodLabel}）"
                    }
                    pendingCourseRemoval = PendingCourseRemoval(
                        courseName = existingCourse.courseName,
                        slots = slotsToDelete,
                        confirmLabel = label
                    )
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

    // --- 二次確認：刪除單格或整門多節課程 ---
    pendingCourseRemoval?.let { removal ->
        ConfirmDeleteDialog(
            itemName = removal.confirmLabel,
            onConfirm = {
                coroutineScope.launch {
                    try {
                        timetablePreferences.removeCourseSlots(removal.slots)
                        onTimetableChanged()
                        val msg = if (removal.slots.size > 1) {
                            "已清除「${removal.courseName}」共 ${removal.slots.size} 節課"
                        } else {
                            "已清除課程「${removal.courseName}」"
                        }
                        showFeedback(context, msg)
                        pendingCourseRemoval = null
                    } catch (e: Exception) {
                        showFeedback(context, "清除課程失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { pendingCourseRemoval = null }
        )
    }

    // --- 二次確認：清空目前學期全部課程 ---
    if (showConfirmClearAll) {
        ConfirmDeleteDialog(
            itemName = "「${activeSemester.name}」全部 ${timetableState.courses.size} 堂課程（其他學期及本學期節數時間將保留）",
            onConfirm = {
                coroutineScope.launch {
                    try {
                        timetablePreferences.clearAllCourses()
                        onTimetableChanged()
                        showFeedback(context, "已清空「${activeSemester.name}」全部課程")
                        showConfirmClearAll = false
                    } catch (e: Exception) {
                        showFeedback(context, "清空失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { showConfirmClearAll = false }
        )
    }

    // --- 二次確認：重設目前學期預設節數與時間 ---
    if (showConfirmResetPeriods) {
        AlertDialog(
            onDismissRequest = { showConfirmResetPeriods = false },
            title = { Text("重設預設節數與時間", fontWeight = FontWeight.Bold) },
            text = {
                Text("確定要將「${activeSemester.name}」目前 $periodCount 列的「節數」與「時間」恢復為預設設定嗎？已排入的課程與其他學期將完整保留。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            try {
                                timetablePreferences.resetPeriodsToDefault()
                                onTimetableChanged()
                                showFeedback(context, "已恢復「${activeSemester.name}」預設節數與時間")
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

/**
 * 檢視模式唯讀課程詳情對話框（僅供檢視完整時段、教室與備註，如需修改須按下課表上方「編輯」鍵）
 */
@Composable
private fun CourseDetailReadOnlyDialog(
    timetableState: TimetableState,
    course: TimetableCourse,
    onDismiss: () -> Unit
) {
    val relatedSlots = remember(timetableState, course) {
        TimetableLogic.findRelatedSlots(timetableState, course)
    }
    val slotsSummary = remember(timetableState.periods, relatedSlots) {
        TimetableLogic.formatSelectedSlotsSummary(timetableState.periods, relatedSlots)
    }
    val headerBg = Color(course.color)
    val headerTextColor = ColorContrastUtils.bestOnBackgroundColor(headerBg)

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 課程主題色橫幅
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBg)
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = course.courseName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = headerTextColor
                        )
                        Text(
                            text = "${timetableState.activeSemester.name} · 共 ${relatedSlots.size} 節",
                            style = MaterialTheme.typography.labelSmall,
                            color = headerTextColor.copy(alpha = 0.88f)
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(18.dp)
                                .padding(top = 1.dp)
                        )
                        Text(
                            text = slotsSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (course.location.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .padding(top = 1.dp)
                            )
                            Text(
                                text = course.location,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    if (course.note.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notes,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .padding(top = 1.dp)
                            )
                            Text(
                                text = course.note,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "目前為檢視模式，若需修改或刪除課程請先點選課表上方「編輯」鍵。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = onDismiss,
                            colors = AppButtonThemeDefaults.filledColors(),
                            border = AppButtonThemeDefaults.filledBorder()
                        ) {
                            Text("關閉")
                        }
                    }
                }
            }
        }
    }
}

/**
 * 新增學期課表對話框（完整保留既有學期，並可選擇是否沿用目前學期之節數與時間）
 */
@Composable
private fun AddSemesterDialog(
    suggestedName: String,
    activeSemesterName: String,
    existingSemesters: List<TimetableSemester>,
    onDismiss: () -> Unit,
    onCreate: (name: String, copyPeriodsFromActive: Boolean) -> Unit
) {
    val context = LocalContext.current
    var semesterName by remember(suggestedName) { mutableStateOf(suggestedName) }
    var copyPeriods by remember { mutableStateOf(true) }
    var nameError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "新增學期課表",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "原有的「$activeSemesterName」與其他學期課表將完整保留不會刪除",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = semesterName,
                    onValueChange = {
                        semesterName = it
                        nameError = null
                    },
                    label = { Text("新學期名稱 *") },
                    placeholder = { Text("例如：115-2 學期、下學期、暑修") },
                    isError = nameError != null,
                    supportingText = nameError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { copyPeriods = !copyPeriods }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = copyPeriods,
                        onCheckedChange = { copyPeriods = it }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = "沿用目前學期的節數與時間設定",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "僅複製節數與時間列，課程將為全新空白",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            val validation = runCatching {
                                TimetableLogic.requireValidSemesterName(semesterName, existingSemesters)
                            }
                            validation.onSuccess { validName ->
                                onCreate(validName, copyPeriods)
                            }.onFailure { err ->
                                val msg = err.localizedMessage ?: "請輸入有效的學期名稱"
                                nameError = msg
                                showFeedback(context, msg)
                            }
                        },
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder()
                    ) {
                        Text("建立並切換")
                    }
                }
            }
        }
    }
}

/**
 * 重新命名學期課表對話框
 */
@Composable
private fun RenameSemesterDialog(
    semester: TimetableSemester,
    existingSemesters: List<TimetableSemester>,
    onDismiss: () -> Unit,
    onRename: (newName: String) -> Unit
) {
    val context = LocalContext.current
    var semesterName by remember(semester) { mutableStateOf(semester.name) }
    var nameError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "重新命名學期",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = semesterName,
                    onValueChange = {
                        semesterName = it
                        nameError = null
                    },
                    label = { Text("學期名稱 *") },
                    isError = nameError != null,
                    supportingText = nameError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            val validation = runCatching {
                                TimetableLogic.requireValidSemesterName(
                                    rawName = semesterName,
                                    existingSemesters = existingSemesters,
                                    excludeSemesterId = semester.id
                                )
                            }
                            validation.onSuccess { validName ->
                                onRename(validName)
                            }.onFailure { err ->
                                val msg = err.localizedMessage ?: "請輸入有效的學期名稱"
                                nameError = msg
                                showFeedback(context, msg)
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
 * 新增或編輯課表課程對話框（支援一門課同日與跨星期多選節次、編輯自動帶出同門課全部節次與衝突警示）
 */
@Composable
private fun EditTimetableCourseDialog(
    timetableState: TimetableState,
    anchorPeriod: TimetablePeriod,
    anchorDayOfWeek: Int,
    existingCourse: TimetableCourse?,
    originalSlots: Set<TimetableSlot>,
    onDismiss: () -> Unit,
    onSave: (
        selectedSlots: Set<TimetableSlot>,
        courseName: String,
        location: String,
        note: String,
        color: Long
    ) -> Unit,
    onRequestDeleteSlots: (slots: Set<TimetableSlot>, deleteAllForCourse: Boolean) -> Unit
) {
    val context = LocalContext.current
    val anchorSlot = remember(anchorPeriod.index, anchorDayOfWeek) {
        TimetableSlot(periodIndex = anchorPeriod.index, dayOfWeek = anchorDayOfWeek)
    }
    val initialSelected = remember(existingCourse, originalSlots, anchorSlot) {
        if (originalSlots.isNotEmpty()) originalSlots else setOf(anchorSlot)
    }

    var activeDay by remember(anchorDayOfWeek) { mutableIntStateOf(anchorDayOfWeek) }
    var selectedSlots by remember(initialSelected) { mutableStateOf(initialSelected) }
    var courseName by remember(existingCourse, anchorSlot) {
        mutableStateOf(existingCourse?.courseName ?: "")
    }
    var location by remember(existingCourse, anchorSlot) {
        mutableStateOf(existingCourse?.location ?: "")
    }
    var note by remember(existingCourse, anchorSlot) {
        mutableStateOf(existingCourse?.note ?: "")
    }
    var selectedColor by remember(existingCourse, anchorSlot) {
        mutableLongStateOf(existingCourse?.color ?: TimetableLogic.DEFAULT_COURSE_COLOR)
    }
    var nameError by remember { mutableStateOf<String?>(null) }
    var slotsError by remember { mutableStateOf<String?>(null) }
    var showDeleteChoiceMenu by remember { mutableStateOf(false) }

    val selectedSummary = remember(timetableState.periods, selectedSlots) {
        TimetableLogic.formatSelectedSlotsSummary(timetableState.periods, selectedSlots)
    }
    val conflictingCourses = remember(timetableState, selectedSlots, originalSlots) {
        TimetableLogic.findConflictingCourses(
            state = timetableState,
            selectedSlots = selectedSlots,
            excludedSlots = originalSlots
        )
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
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (existingCourse == null) "新增課程" else "編輯課程",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "已選 ${selectedSlots.size} 節 · $selectedSummary",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                // === 一門課多選節次區塊（同日與跨星期自由多選） ===
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = if (slotsError != null) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "選擇上課時段（可多選）",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "可切換星期跨天勾選",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // 週一～週五切換列（顯示各日已選節數）
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (day in 1..TimetableLogic.DAY_COUNT) {
                                val isCurrentDay = activeDay == day
                                val daySelectedCount = selectedSlots.count { it.dayOfWeek == day }
                                val dayLabel = if (daySelectedCount > 0) {
                                    "${TimetableLogic.WEEKDAY_SINGLE_CHAR_LABELS[day - 1]}($daySelectedCount)"
                                } else {
                                    TimetableLogic.WEEKDAY_SHORT_LABELS[day - 1]
                                }

                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { activeDay = day },
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        isCurrentDay -> MaterialTheme.colorScheme.primary
                                        daySelectedCount > 0 -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surface
                                    },
                                    border = if (!isCurrentDay) {
                                        BorderStroke(
                                            0.8.dp,
                                            if (daySelectedCount > 0) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            }
                                        )
                                    } else null
                                ) {
                                    Text(
                                        text = dayLabel,
                                        fontSize = 11.sp,
                                        fontWeight = if (isCurrentDay || daySelectedCount > 0) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        },
                                        color = when {
                                            isCurrentDay -> MaterialTheme.colorScheme.onPrimary
                                            daySelectedCount > 0 -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp)
                                    )
                                }
                            }
                        }

                        // 當日 1～N 節多選網格（每列 4 格）
                        val chunkedPeriods = remember(timetableState.periods) {
                            timetableState.periods.chunked(4)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            chunkedPeriods.forEach { rowPeriods ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowPeriods.forEach { period ->
                                        val slot = TimetableSlot(period.index, activeDay)
                                        val isSelected = slot in selectedSlots
                                        val occupiedByOther = slot !in originalSlots &&
                                            timetableState.getCourse(period.index, activeDay) != null

                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    slotsError = null
                                                    selectedSlots = if (isSelected) {
                                                        selectedSlots - slot
                                                    } else {
                                                        selectedSlots + slot
                                                    }
                                                },
                                            shape = RoundedCornerShape(8.dp),
                                            color = when {
                                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                                occupiedByOther -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                                                else -> MaterialTheme.colorScheme.surface
                                            },
                                            border = BorderStroke(
                                                width = if (isSelected) 1.5.dp else 0.8.dp,
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    occupiedByOther -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f)
                                                    else -> MaterialTheme.colorScheme.outlineVariant
                                                }
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 4.dp, vertical = 7.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(2.dp))
                                                }
                                                Text(
                                                    text = period.periodLabel,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = when {
                                                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                                        occupiedByOther -> MaterialTheme.colorScheme.onTertiaryContainer
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    repeat(4 - rowPeriods.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        slotsError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (conflictingCourses.isNotEmpty()) {
                            val periodLabelByIndex = remember(timetableState.periods) {
                                timetableState.periods.associate { it.index to it.periodLabel }
                            }
                            val previewList = conflictingCourses.take(3).joinToString("、") { conflict ->
                                val pLabel = periodLabelByIndex[conflict.periodIndex] ?: "${conflict.periodIndex + 1}"
                                "${TimetableLogic.weekdayShortLabel(conflict.dayOfWeek)}節$pLabel「${conflict.courseName}」"
                            }
                            val moreSuffix = if (conflictingCourses.size > 3) " 等" else ""
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "儲存將覆蓋 ${conflictingCourses.size} 節既有課程：$previewList$moreSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }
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
                        text = "課程邊框顏色",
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
                        Box {
                            TextButton(
                                onClick = {
                                    if (originalSlots.size > 1) {
                                        showDeleteChoiceMenu = true
                                    } else {
                                        onRequestDeleteSlots(setOf(anchorSlot), false)
                                    }
                                },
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

                            DropdownMenu(
                                expanded = showDeleteChoiceMenu,
                                onDismissRequest = { showDeleteChoiceMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "僅清除此格（${TimetableLogic.weekdayShortLabel(anchorDayOfWeek)} 節 ${anchorPeriod.periodLabel}）"
                                        )
                                    },
                                    onClick = {
                                        showDeleteChoiceMenu = false
                                        onRequestDeleteSlots(setOf(anchorSlot), false)
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "清除整門課（全部 ${originalSlots.size} 節）",
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    onClick = {
                                        showDeleteChoiceMenu = false
                                        onRequestDeleteSlots(originalSlots, true)
                                    }
                                )
                            }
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
                                when {
                                    trimmedName.isEmpty() -> {
                                        nameError = "課程名稱不得為空白"
                                        showFeedback(context, "課程名稱不得為空白")
                                    }
                                    selectedSlots.isEmpty() -> {
                                        slotsError = "請至少選擇一節上課時段"
                                        showFeedback(context, "請至少選擇一節上課時段")
                                    }
                                    else -> {
                                        onSave(
                                            selectedSlots,
                                            trimmedName,
                                            location.trim(),
                                            note.trim(),
                                            selectedColor
                                        )
                                    }
                                }
                            },
                            colors = AppButtonThemeDefaults.filledColors(),
                            border = AppButtonThemeDefaults.filledBorder()
                        ) {
                            Text(if (selectedSlots.size > 1) "儲存 (${selectedSlots.size}節)" else "儲存")
                        }
                    }
                }
            }
        }
    }
}
