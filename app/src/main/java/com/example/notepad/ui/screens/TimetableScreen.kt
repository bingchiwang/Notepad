package com.example.notepad.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.notepad.data.local.entity.TimetableCourse
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.local.entity.TimetablePeriod
import com.example.notepad.data.local.entity.TimetableSemester
import com.example.notepad.data.local.entity.TimetableSlot
import com.example.notepad.data.preferences.TimetablePreferences
import com.example.notepad.data.sync.IcsCalendarExporter
import com.example.notepad.reminder.TimetableReminderLogic
import com.example.notepad.reminder.TimetableReminderScheduler
import com.example.notepad.reminder.TimetableReminderSettings
import com.example.notepad.ui.components.AppButtonThemeDefaults
import com.example.notepad.ui.components.ConfirmDeleteDialog
import com.example.notepad.ui.components.showFeedback
import com.example.notepad.ui.testing.UiTestTags
import com.example.notepad.widget.TimetableWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 待二次確認清除之課程節次群組（支援單格清除或整門多節課清除）
 */
private data class PendingCourseRemoval(
    val courseName: String,
    val slots: Set<TimetableSlot>,
    val confirmLabel: String
)

private data class PendingIcsExport(
    val semester: TimetableSemester,
    val startDateMillis: Long,
    val weekCount: Int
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
    val isTimeColumnCollapsed by timetablePreferences.isTimeColumnCollapsedFlow.collectAsState(
        initial = false
    )
    val timeColumnWidth by animateDpAsState(
        targetValue = if (isTimeColumnCollapsed) 0.dp else TIMETABLE_TIME_COLUMN_WIDTH,
        label = "timetable_time_column_width"
    )
    val activeSemester = timetableState.activeSemester
    val visibleCourseCount = timetableState.visibleCourses.size
    val todayWeekday = remember(activeSemester.includeWeekend) {
        TimetableLogic.currentWeekdayIndex(includeWeekend = activeSemester.includeWeekend)
    }
    val periodCount = timetableState.periods.size
    val canAddRow = periodCount < TimetableLogic.MAX_PERIOD_COUNT
    val canRemoveRow = periodCount > TimetableLogic.MIN_PERIOD_COUNT

    // 預設鎖定為檢視模式，需按下「編輯」鍵才能更動課表內容（旋轉／重建保留）
    var isEditMode by rememberSaveable { mutableStateOf(false) }

    var showSemesterMenu by remember { mutableStateOf(false) }
    var showAddSemesterDialog by remember { mutableStateOf(false) }
    var renamingSemester by remember { mutableStateOf<TimetableSemester?>(null) }
    var pendingDeleteSemester by remember { mutableStateOf<TimetableSemester?>(null) }
    var exportDialogSemester by remember { mutableStateOf<TimetableSemester?>(null) }
    var pendingExportConfig by remember { mutableStateOf<PendingIcsExport?>(null) }

    val exportIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(IcsCalendarExporter.MIME_TYPE)
    ) { targetUri ->
        val config = pendingExportConfig ?: PendingIcsExport(
            semester = activeSemester,
            startDateMillis = System.currentTimeMillis(),
            weekCount = IcsCalendarExporter.DEFAULT_WEEK_COUNT
        )
        val semesterToExport = config.semester
        pendingExportConfig = null
        if (targetUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            runCatching {
                val eventCount = IcsCalendarExporter.mergeContiguousCourses(semesterToExport).size
                val icsContent = IcsCalendarExporter.exportTimetableToIcs(
                    semester = semesterToExport,
                    startDateMillis = config.startDateMillis,
                    weekCount = config.weekCount
                )
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(targetUri)?.use { output ->
                        output.write(icsContent.toByteArray(Charsets.UTF_8))
                        output.flush()
                    } ?: error("無法開啟匯出檔案輸出串流")
                }
                eventCount
            }.onSuccess { eventCount ->
                showFeedback(
                    context,
                    "已匯出「${semesterToExport.name}」課表（共 $eventCount 筆每週行程，重複 ${config.weekCount} 週）"
                )
            }.onFailure { error ->
                showFeedback(context, "匯出課表失敗: ${error.localizedMessage ?: "發生錯誤"}")
            }
        }
    }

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

    fun handleToggleTimeColumn() {
        val nextCollapsed = !isTimeColumnCollapsed
        coroutineScope.launch {
            runCatching { timetablePreferences.setTimeColumnCollapsed(nextCollapsed) }
                .onSuccess {
                    // 僅刷新桌面課表小工具同步整週欄寬，不觸發雲端同步
                    TimetableWidgetUpdater.notifyDataChanged(context)
                    showFeedback(context, if (nextCollapsed) "已折疊時間欄" else "已展開時間欄")
                }
                .onFailure { error ->
                    showFeedback(context, "切換時間欄失敗: ${error.localizedMessage ?: "發生錯誤"}")
                }
        }
    }

    fun handleInsertRow(insertIndex: Int) {
        if (!isEditMode) return
        if (!canAddRow) {
            showFeedback(context, "課表列數已達上限 ${TimetableLogic.MAX_PERIOD_COUNT} 列")
            return
        }
        val previousCount = periodCount
        val safeIndex = insertIndex.coerceIn(0, previousCount)
        coroutineScope.launch {
            try {
                val inserted = timetablePreferences.insertPeriod(safeIndex)
                if (inserted) {
                    val newCount = (previousCount + 1).coerceAtMost(TimetableLogic.MAX_PERIOD_COUNT)
                    onTimetableChanged()
                    val message = when (safeIndex) {
                        0 -> "已於最上方插入新列（目前 $newCount/${TimetableLogic.MAX_PERIOD_COUNT} 列）"
                        previousCount -> "已新增第 $newCount 列（目前 $newCount/${TimetableLogic.MAX_PERIOD_COUNT} 列）"
                        else -> "已於第 $safeIndex 與第 ${safeIndex + 1} 列之間插入新列（目前 $newCount/${TimetableLogic.MAX_PERIOD_COUNT} 列）"
                    }
                    showFeedback(context, message)
                    if (safeIndex == previousCount) {
                        listState.animateScrollToItem(newCount)
                    }
                } else {
                    showFeedback(context, "課表列數已達上限 ${TimetableLogic.MAX_PERIOD_COUNT} 列")
                }
            } catch (e: Exception) {
                showFeedback(context, "新增列失敗: ${e.localizedMessage ?: "發生錯誤"}")
            }
        }
    }

    fun handleAddRow() = handleInsertRow(periodCount)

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
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
            ) {
                Box(modifier = Modifier.weight(1f, fill = false)) {
                    Surface(
                        modifier = Modifier
                            .testTag(UiTestTags.TIMETABLE_SEMESTER_BUTTON)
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
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .widthIn(max = 128.dp)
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
                                        val semCourseCount = semester.courses.values.count {
                                            it.dayOfWeek in 1..semester.dayCount
                                        }
                                        Text(
                                            text = "(${semCourseCount}堂)",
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

                        DropdownMenuItem(
                            text = { Text("顯示週六／週日") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = if (activeSemester.includeWeekend) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (activeSemester.includeWeekend) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "已開啟",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            onClick = {
                                val nextWeekend = !activeSemester.includeWeekend
                                val weekendCourseCount = activeSemester.courses.values.count {
                                    it.dayOfWeek > TimetableLogic.DAY_COUNT
                                }
                                showSemesterMenu = false
                                coroutineScope.launch {
                                    runCatching { timetablePreferences.setIncludeWeekend(nextWeekend) }
                                        .onSuccess {
                                            onTimetableChanged()
                                            val msg = when {
                                                nextWeekend -> "已開啟「${activeSemester.name}」週六／週日欄位"
                                                weekendCourseCount > 0 ->
                                                    "已隱藏週六／週日（原有 $weekendCourseCount 堂週末課已保留，重新開啟即可顯示）"
                                                else -> "已隱藏週六／週日欄位"
                                            }
                                            showFeedback(context, msg)
                                        }
                                        .onFailure { error ->
                                            showFeedback(context, "切換週末欄位失敗: ${error.localizedMessage ?: "發生錯誤"}")
                                        }
                                }
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("匯出課表 (.ics)") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.SaveAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showSemesterMenu = false
                                when {
                                    timetableState.visibleCourses.isEmpty() -> {
                                        showFeedback(context, "目前學期尚無課程可匯出")
                                    }
                                    IcsCalendarExporter.mergeContiguousCourses(activeSemester).isEmpty() -> {
                                        showFeedback(context, "目前學期課程皆無可解析的上課時間，無法匯出")
                                    }
                                    else -> {
                                        exportDialogSemester = activeSemester
                                    }
                                }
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
                            text = "已排 $visibleCourseCount 堂",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 右側：時間欄折疊鈕 + 課前提醒設定鈕 + 檢視／編輯切換按鈕（未按編輯鍵時課表為唯讀鎖定狀態）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { handleToggleTimeColumn() },
                    modifier = Modifier
                        .size(34.dp)
                        .testTag(UiTestTags.TIMETABLE_TOGGLE_TIME_COLUMN)
                        .semantics {
                            stateDescription = if (isTimeColumnCollapsed) "時間欄已折疊" else "時間欄已展開"
                        }
                        .background(
                            color = if (isTimeColumnCollapsed) {
                                Color.Transparent
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            },
                            shape = CircleShape
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = if (isTimeColumnCollapsed) "展開時間欄" else "折疊時間欄",
                        tint = if (isTimeColumnCollapsed) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(19.dp)
                    )
                }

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
                    modifier = Modifier
                        .height(34.dp)
                        .testTag(UiTestTags.TIMETABLE_EDIT_TOGGLE)
                        .semantics { stateDescription = "課表編輯模式已開啟" }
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
                    modifier = Modifier
                        .height(34.dp)
                        .testTag(UiTestTags.TIMETABLE_EDIT_TOGGLE)
                        .semantics { stateDescription = "課表唯讀檢視模式" }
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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(UiTestTags.TIMETABLE_EDIT_STATUS_BANNER),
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
                            text = "編輯中・${periodCount}/${TimetableLogic.MAX_PERIOD_COUNT} 列・已排 $visibleCourseCount 堂",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "點擊節數／時間或課程格修改，點列間「＋插入」可插列",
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
                            modifier = Modifier
                                .height(30.dp)
                                .testTag(UiTestTags.TIMETABLE_ADD_ROW_BUTTON)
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
                // 固定表頭列：節數 | 時間（可折疊）| 週一..週五（或週一..週日）
                TimetableHeaderRow(
                    todayWeekday = todayWeekday,
                    dayCount = timetableState.dayCount,
                    isTimeColumnCollapsed = isTimeColumnCollapsed,
                    timeColumnWidth = timeColumnWidth,
                    borderColor = gridBorderColor,
                    onToggleTimeColumn = { handleToggleTimeColumn() }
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
                        if (isEditMode && canAddRow && period.index == 0) {
                            TimetableInsertRowDivider(
                                contentDescription = "在最上方插入一列",
                                onClick = { handleInsertRow(0) },
                                modifier = Modifier.testTag(UiTestTags.TIMETABLE_INSERT_TOP_ROW)
                            )
                        }
                        TimetablePeriodRow(
                            period = period,
                            timetableState = timetableState,
                            todayWeekday = todayWeekday,
                            isEditMode = isEditMode,
                            timeColumnWidth = timeColumnWidth,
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
                        when {
                            isEditMode && canAddRow && period.index < timetableState.periods.lastIndex -> {
                                TimetableInsertRowDivider(
                                    contentDescription = "在第 ${period.index + 1} 與第 ${period.index + 2} 列之間插入一列",
                                    onClick = { handleInsertRow(period.index + 1) }
                                )
                            }
                            isEditMode || period.index < timetableState.periods.lastIndex -> {
                                HorizontalDivider(thickness = 0.6.dp, color = gridBorderColor)
                            }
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

    // --- 對話框：自訂 .ics 匯出起始日與重複週數 ---
    exportDialogSemester?.let { targetSemester ->
        val mergedCount = remember(targetSemester) {
            IcsCalendarExporter.mergeContiguousCourses(targetSemester).size
        }
        ExportTimetableIcsDialog(
            semester = targetSemester,
            eventCount = mergedCount,
            onDismiss = { exportDialogSemester = null },
            onConfirm = { startMillis, weeks ->
                exportDialogSemester = null
                pendingExportConfig = PendingIcsExport(
                    semester = targetSemester,
                    startDateMillis = startMillis,
                    weekCount = weeks
                )
                exportIcsLauncher.launch(IcsCalendarExporter.buildDefaultFileName(targetSemester.name))
            }
        )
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
