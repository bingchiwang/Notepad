package com.example.notepad.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.notepad.calendar.LunarCalendarFacade
import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.RecurringTaskLogic
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.ReminderRecurrenceLogic
import com.example.notepad.data.local.entity.SubtaskLogic
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.local.entity.ToDoFilterAndSortLogic
import com.example.notepad.data.local.entity.ToDoSortOrder
import com.example.notepad.data.repository.TaskRepository
import com.example.notepad.reminder.ReminderActionLogic
import com.example.notepad.reminder.ReminderScheduler
import com.example.notepad.ui.components.*
import kotlinx.coroutines.launch

/**
 * 雙軌任務與提醒主畫面（規範 4.2 待辦事項 & 4.4 提醒通知）
 * - 進行中 / 已完成明確隔離（已完成任務不會顯示於未完成列表）
 * - 支援優先級（高、中、低）排序與色彩徽章顯示
 * - 任務完成時自動取消尚未觸發的關聯提醒通知
 */
@Composable
fun TaskScreen(
    taskRepository: TaskRepository,
    calendarFacade: LunarCalendarFacade,
    onTaskClick: (Int) -> Unit,
    onStartPomodoro: ((String) -> Unit)? = null,
    notificationsEnabled: Boolean = true,
    openAddToDoOnLaunch: Boolean = false,
    onConsumeOpenAddToDo: () -> Unit = {},
    initialTrackOnLaunch: Int? = null,
    onConsumeInitialTrack: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val toDos by taskRepository.allToDos.collectAsState(initial = emptyList())
    val activeToDos by taskRepository.activeToDos.collectAsState(initial = emptyList())
    val completedToDos by taskRepository.completedToDos.collectAsState(initial = emptyList())
    val reminders by taskRepository.allReminders.collectAsState(initial = emptyList())

    // 0: 📋 待做事件, 1: 🔔 提醒事項（旋轉／重建保留）
    var selectedTrack by rememberSaveable { mutableIntStateOf(0) }

    // 1: 進行中（預設，確保已完成任務不顯示為未完成）, 2: 已完成, 0: 全部
    var todoFilterMode by rememberSaveable { mutableIntStateOf(1) }
    var selectedPriorityName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedPriorityFilter = selectedPriorityName?.let { name ->
        Priority.entries.firstOrNull { it.name == name }
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSortOrderName by rememberSaveable { mutableStateOf(ToDoSortOrder.PRIORITY.name) }
    val selectedSortOrder = ToDoSortOrder.fromName(selectedSortOrderName)
    var showSortMenu by remember { mutableStateOf(false) }
    val availableTags = remember(toDos) { ToDoFilterAndSortLogic.extractAvailableTags(toDos) }
    LaunchedEffect(availableTags, selectedTagFilter) {
        val currentTag = selectedTagFilter
        if (currentTag != null && currentTag !in availableTags) {
            selectedTagFilter = null
        }
    }
    val hasActiveToDoFilter = searchQuery.isNotBlank() ||
        selectedPriorityFilter != null ||
        selectedTagFilter != null
    val snackbarHostState = remember { SnackbarHostState() }

    fun handleToggleToDoCompletion(toDo: ToDo, checked: Boolean) {
        coroutineScope.launch {
            try {
                val outcome = ReminderScheduler.updateToDoCompletionAndSyncReminders(
                    context = context,
                    taskRepository = taskRepository,
                    toDo = toDo,
                    isCompleted = checked
                )
                val feedback = ReminderScheduler.formatCompletionFeedback(
                    title = toDo.title,
                    isCompleted = checked,
                    outcome = outcome
                )
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = feedback,
                    actionLabel = "復原",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    outcome.nextRecurringToDo?.let { generated ->
                        taskRepository.deleteToDo(generated)
                    }
                    taskRepository.updateToDo(toDo.copy(isCompleted = !checked))
                    val undoMsg = if (outcome.cancelledReminderCount > 0) {
                        "已復原待辦狀態（原已取消 ${outcome.cancelledReminderCount} 個關聯提醒，如需請重新設定）"
                    } else {
                        "已復原待辦狀態"
                    }
                    showFeedback(context, undoMsg)
                }
            } catch (e: Exception) {
                showFeedback(context, "狀態更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
            }
        }
    }

    var showAddToDoDialog by remember { mutableStateOf(false) }
    var showAddReminderDialog by remember { mutableStateOf(false) }

    // 來自桌面待辦／今日行程小工具「+ 新增」深度連結時，直接切換至待辦列表並開啟新增對話框
    LaunchedEffect(openAddToDoOnLaunch) {
        if (openAddToDoOnLaunch) {
            selectedTrack = 0
            todoFilterMode = 1
            showAddToDoDialog = true
            onConsumeOpenAddToDo()
        }
    }

    // 來自今日行程小工具點擊提醒項目時，直接切換至「提醒事項」分軌
    LaunchedEffect(initialTrackOnLaunch) {
        val targetTrack = initialTrackOnLaunch ?: return@LaunchedEffect
        selectedTrack = targetTrack.coerceIn(0, 1)
        onConsumeInitialTrack()
    }

    // State for editing
    var editingToDo by remember { mutableStateOf<ToDo?>(null) }
    var editingReminder by remember { mutableStateOf<Reminder?>(null) }

    // State for deletion confirmation
    var deletingToDo by remember { mutableStateOf<ToDo?>(null) }
    var deletingReminder by remember { mutableStateOf<Reminder?>(null) }

    // Android 13+ 通知權限申請
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            showFeedback(context, "通知權限尚未授權，可於右上角設定重新申請")
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ReminderScheduler.hasNotificationPermission(context)
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val filteredToDos = remember(
        activeToDos,
        completedToDos,
        toDos,
        todoFilterMode,
        selectedPriorityFilter,
        selectedTagFilter,
        searchQuery,
        selectedSortOrder
    ) {
        val statusFiltered = when (todoFilterMode) {
            1 -> activeToDos
            2 -> completedToDos
            else -> toDos
        }
        ToDoFilterAndSortLogic.filterAndSort(
            toDos = statusFiltered,
            searchQuery = searchQuery,
            priorityFilter = selectedPriorityFilter,
            tagFilter = selectedTagFilter,
            sortOrder = selectedSortOrder
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    if (selectedTrack == 0) {
                        showAddToDoDialog = true
                    } else {
                        showAddReminderDialog = true
                    }
                },
                containerColor = AppButtonThemeDefaults.fabContainerColor(),
                contentColor = AppButtonThemeDefaults.fabContentColor(),
                icon = { Icon(Icons.Default.Add, contentDescription = "新增") },
                text = { Text(if (selectedTrack == 0) "新增待辦" else "新增提醒") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // --- 現代化雙軌分段切換列（待做事件／提醒事項） ---
            AppSegmentedTabBar(
                items = listOf(
                    SegmentedTabItem(
                        label = "待做事件",
                        icon = Icons.AutoMirrored.Filled.List,
                        badgeCount = activeToDos.size
                    ),
                    SegmentedTabItem(
                        label = "提醒事項",
                        icon = Icons.Default.Notifications,
                        badgeCount = reminders.count { !it.isFired }
                    )
                ),
                selectedIndex = selectedTrack,
                onSelect = { selectedTrack = it }
            )

            // === Track 0: To-Dos ===
            if (selectedTrack == 0) {
                // 頁內關鍵字搜尋列（與記事頁一致之膠囊樣式，支援空白多關鍵字）
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜尋待辦標題、描述、標籤或子任務...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "搜尋待辦",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "清除搜尋")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // 完成狀態篩選（進行中與已完成分離）與排序切換選單
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = todoFilterMode == 1,
                                onClick = { todoFilterMode = 1 },
                                label = { Text("進行中 (${activeToDos.size})") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = todoFilterMode == 2,
                                onClick = { todoFilterMode = 2 },
                                label = { Text("已完成 (${completedToDos.size})") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = todoFilterMode == 0,
                                onClick = { todoFilterMode = 0 },
                                label = { Text("全部 (${toDos.size})") }
                            )
                        }
                    }

                    Box {
                        AssistChip(
                            onClick = { showSortMenu = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = "切換排序方式",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = selectedSortOrder.label,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            ToDoSortOrder.entries.forEach { order ->
                                val isSelected = order == selectedSortOrder
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "依${order.label}排序",
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "已選取",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        selectedSortOrderName = order.name
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                // 優先級篩選晶片（高 / 中 / 低）
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        Text(
                            text = "優先級：",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedPriorityFilter == null,
                            onClick = { selectedPriorityName = null },
                            label = { Text("不限", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    items(Priority.entries) { priority ->
                        FilterChip(
                            selected = selectedPriorityFilter == priority,
                            onClick = {
                                selectedPriorityName = if (selectedPriorityFilter == priority) null else priority.name
                            },
                            label = {
                                Text(
                                    text = priority.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selectedPriorityFilter == priority) {
                                        Color(priority.colorLong)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        )
                    }
                }

                // 標籤篩選晶片（有標籤資料時顯示）
                if (availableTags.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Text(
                                text = "標籤：",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedTagFilter == null,
                                onClick = { selectedTagFilter = null },
                                label = { Text("不限", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        items(availableTags, key = { it }) { tag ->
                            val isSelected = selectedTagFilter == tag
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedTagFilter = if (isSelected) null else tag },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                if (filteredToDos.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hasActiveToDoFilter) {
                            AppEmptyStateCard(
                                icon = Icons.Default.Search,
                                title = "找不到符合條件的待辦事項",
                                subtitle = "請嘗試調整搜尋關鍵字、優先級或標籤篩選條件。",
                                actionLabel = "清除篩選條件",
                                onActionClick = {
                                    searchQuery = ""
                                    selectedPriorityName = null
                                    selectedTagFilter = null
                                }
                            )
                        } else {
                            AppEmptyStateCard(
                                icon = Icons.AutoMirrored.Filled.List,
                                title = when (todoFilterMode) {
                                    1 -> "目前沒有進行中的待做事項"
                                    2 -> "尚未有任何已完成的任務"
                                    else -> "目前尚無任何待做事項"
                                },
                                subtitle = when (todoFilterMode) {
                                    1 -> "太棒了！點擊右下角「+ 新增待辦」可隨時建立新任務或例行重複事項。"
                                    2 -> "完成待辦任務並打勾後，將自動歸檔顯示於此處。"
                                    else -> "點擊右下角「+ 新增待辦」開始規劃您要完成的事項。"
                                }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredToDos, key = { it.id }) { toDo ->
                            val isDueTomorrow = toDo.dueDate?.let { calendarFacade.isTomorrow(it) } ?: false
                            val dueDateString = toDo.dueDate?.let {
                                "📅 到期日: ${DateFormatter.formatDate(it)}"
                            }
                            val recurrenceLabel = RecurringTaskLogic.formatRuleLabel(
                                recurrenceType = toDo.recurrenceType,
                                dayOfWeek = toDo.recurrenceDayOfWeek,
                                dayOfMonth = toDo.recurrenceDayOfMonth
                            )

                            SwipeActionContainer(
                                startToEndLabel = if (toDo.isCompleted) "恢復進行中" else "標記完成",
                                startToEndIcon = Icons.Default.CheckCircle,
                                startToEndContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                startToEndContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                endToStartLabel = "刪除",
                                endToStartIcon = Icons.Default.DeleteOutline,
                                endToStartContainerColor = MaterialTheme.colorScheme.errorContainer,
                                endToStartContentColor = MaterialTheme.colorScheme.onErrorContainer,
                                onStartToEnd = { handleToggleToDoCompletion(toDo, !toDo.isCompleted) },
                                onEndToStart = { deletingToDo = toDo },
                                modifier = Modifier.animateItem()
                            ) {
                                DeadlineAlertCard(
                                    title = toDo.title,
                                    description = toDo.description,
                                    tag = toDo.tag,
                                    tagColor = Color(toDo.color),
                                    isDueTomorrow = isDueTomorrow,
                                    priority = toDo.priority,
                                    isCompleted = toDo.isCompleted,
                                    dueDateText = dueDateString,
                                    recurrenceText = recurrenceLabel.takeIf { it.isNotEmpty() },
                                    subtasks = toDo.subtasks,
                                    onToggleSubtask = { subtaskId ->
                                        coroutineScope.launch {
                                            try {
                                                taskRepository.toggleSubtask(toDo, subtaskId)
                                            } catch (e: Exception) {
                                                showFeedback(context, "子任務更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                            }
                                        }
                                    },
                                    onClick = { onTaskClick(toDo.id) },
                                    onCheckedChange = { checked -> handleToggleToDoCompletion(toDo, checked) },
                                    onEdit = { editingToDo = toDo },
                                    onDelete = { deletingToDo = toDo }
                                )
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(72.dp))
                        }
                    }
                }
            } else {
                // === Track 1: Reminders ===
                if (!notificationsEnabled) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsOff,
                                contentDescription = "通知已關閉",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "提醒通知功能目前已關閉，不會發送新通知（可於右上角設定重新開啟）。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (reminders.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        AppEmptyStateCard(
                            icon = Icons.Default.Notifications,
                            title = "目前尚未設定任何提醒事項",
                            subtitle = "點擊右下角「+ 新增提醒」可跨年月自由選擇多天與精確通知時間。"
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(reminders, key = { it.id }) { reminder ->
                            val triggerTimeStr = DateFormatter.formatDateTime(reminder.triggerAt)

                            val reminderRecurrence = remember(reminder) {
                                ReminderRecurrenceLogic.formatRuleLabel(reminder, calendarFacade::getLunarDate)
                                    .takeIf { it.isNotEmpty() }
                            }
                            ReminderCard(
                                title = reminder.title,
                                message = reminder.message,
                                triggerTimeText = triggerTimeStr,
                                tag = reminder.tag,
                                tagColor = Color(reminder.color),
                                isFired = reminder.isFired,
                                modifier = Modifier.animateItem(),
                                recurrenceText = reminderRecurrence,
                                onSnooze = { option ->
                                    coroutineScope.launch {
                                        try {
                                            val (snoozed, scheduled) = ReminderScheduler.snoozeReminder(
                                                context = context,
                                                taskRepository = taskRepository,
                                                reminder = reminder,
                                                option = option,
                                                notificationsEnabled = notificationsEnabled
                                            )
                                            val baseMsg = ReminderActionLogic.formatSnoozeFeedback(
                                                title = snoozed.title,
                                                newTriggerAt = snoozed.triggerAt,
                                                dateTimeFormatter = DateFormatter::formatDateTime
                                            )
                                            showFeedback(
                                                context,
                                                if (scheduled) baseMsg else "$baseMsg（通知目前暫停）"
                                            )
                                        } catch (e: Exception) {
                                            showFeedback(context, "延後提醒失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                        }
                                    }
                                },
                                onEdit = { editingReminder = reminder },
                                onDelete = { deletingReminder = reminder }
                            )
                        }

                        item {
                            Spacer(modifier = Modifier.height(72.dp))
                        }
                    }
                }
            }
        }
    }

    // --- Dialog: Add New ToDo ---
    if (showAddToDoDialog) {
        AddToDoDialog(
            onDismiss = { showAddToDoDialog = false },
            onSave = { newToDo ->
                coroutineScope.launch {
                    try {
                        taskRepository.insertToDo(newToDo)
                        if (todoFilterMode == 2) {
                            todoFilterMode = 1
                        }
                        showFeedback(context, "已成功新增待辦事項")
                        showAddToDoDialog = false
                    } catch (e: Exception) {
                        showFeedback(context, "新增失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            }
        )
    }

    // --- Dialog: Add Multi-Day Reminder ---
    if (showAddReminderDialog) {
        AddMultiDayReminderDialog(
            availableToDos = toDos,
            notificationsEnabled = notificationsEnabled,
            onDismiss = { showAddReminderDialog = false },
            onSave = { reminderList ->
                coroutineScope.launch {
                    try {
                        var scheduledCount = 0
                        reminderList.forEach { reminder ->
                            val newId = taskRepository.insertReminder(reminder)
                            val scheduled = ReminderScheduler.scheduleReminder(
                                context = context,
                                reminder = reminder.copy(id = newId.toInt()),
                                notificationsEnabled = notificationsEnabled
                            )
                            if (scheduled) scheduledCount++
                        }
                        val feedback = if (notificationsEnabled) {
                            "已成功建立 ${reminderList.size} 個提醒（已排程 $scheduledCount 筆通知）"
                        } else {
                            "已保存 ${reminderList.size} 個提醒（通知功能關閉中）"
                        }
                        showFeedback(context, feedback)
                        showAddReminderDialog = false
                    } catch (e: Exception) {
                        showFeedback(context, "建立提醒失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            }
        )
    }

    // --- Dialog: Edit ToDo ---
    editingToDo?.let { todoToEdit ->
        EditToDoDialog(
            toDo = todoToEdit,
            onDismiss = { editingToDo = null },
            onSave = { updatedToDo ->
                coroutineScope.launch {
                    try {
                        taskRepository.updateToDo(updatedToDo)
                        showFeedback(context, "待辦事項已更新")
                        editingToDo = null
                    } catch (e: Exception) {
                        showFeedback(context, "更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            }
        )
    }

    // --- Dialog: Edit Reminder ---
    editingReminder?.let { reminderToEdit ->
        EditReminderDialog(
            reminder = reminderToEdit,
            notificationsEnabled = notificationsEnabled,
            onDismiss = { editingReminder = null },
            onSave = { updatedReminder ->
                coroutineScope.launch {
                    try {
                        taskRepository.updateReminder(updatedReminder)
                        ReminderScheduler.cancelReminder(context, updatedReminder.id)
                        val scheduled = ReminderScheduler.scheduleReminder(
                            context = context,
                            reminder = updatedReminder,
                            notificationsEnabled = notificationsEnabled
                        )
                        showFeedback(
                            context,
                            if (scheduled) "提醒事項已更新並重新排程" else "提醒事項已更新（通知目前暫停）"
                        )
                        editingReminder = null
                    } catch (e: Exception) {
                        showFeedback(context, "更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            }
        )
    }

    // --- Dialog: Confirm Delete ToDo ---
    deletingToDo?.let { todo ->
        ConfirmDeleteDialog(
            itemName = todo.title,
            onConfirm = {
                coroutineScope.launch {
                    try {
                        val pending = taskRepository.getPendingRemindersByToDoId(todo.id)
                        pending.forEach { ReminderScheduler.cancelReminder(context, it.id) }
                        taskRepository.deleteToDo(todo)
                        showFeedback(context, "已刪除待辦事項")
                        deletingToDo = null
                    } catch (e: Exception) {
                        showFeedback(context, "刪除失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { deletingToDo = null }
        )
    }

    // --- Dialog: Confirm Delete Reminder ---
    deletingReminder?.let { reminder ->
        ConfirmDeleteDialog(
            itemName = reminder.title.ifEmpty { "提醒" },
            onConfirm = {
                coroutineScope.launch {
                    try {
                        ReminderScheduler.cancelReminder(context, reminder.id)
                        taskRepository.deleteReminder(reminder)
                        showFeedback(context, "已刪除提醒事項")
                        deletingReminder = null
                    } catch (e: Exception) {
                        showFeedback(context, "刪除失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { deletingReminder = null }
        )
    }
}

/**
 * 待辦事項詳情頁面（顯示優先級、分開管理截止日與獨立提醒、支援完成同步取消提醒）
 */
@Composable
fun TaskDetailScreen(
    taskId: Int,
    taskRepository: TaskRepository,
    notificationsEnabled: Boolean = true,
    onNavigateBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val toDos by taskRepository.allToDos.collectAsState(initial = emptyList())
    val reminders by taskRepository.allReminders.collectAsState(initial = emptyList())
    val task = toDos.find { it.id == taskId }
    val linkedReminders = remember(reminders, taskId) {
        reminders.filter { it.linkedToDoId == taskId }
    }

    var editingTask by remember { mutableStateOf<ToDo?>(null) }
    var deletingTask by remember { mutableStateOf<ToDo?>(null) }
    var editingLinkedReminder by remember { mutableStateOf<Reminder?>(null) }
    var deletingLinkedReminder by remember { mutableStateOf<Reminder?>(null) }
    var showAddLinkedReminder by remember { mutableStateOf(false) }
    var newSubtaskTitle by remember { mutableStateOf("") }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (task != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onNavigateBack != null) {
                            IconButton(onClick = onNavigateBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                            }
                        }
                        ColorTag(text = task.tag, tagColor = Color(task.color))
                        PriorityBadge(priority = task.priority)
                    }
                    Row {
                        IconButton(onClick = { editingTask = task }) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "編輯事項",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { deletingTask = task }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "刪除事項",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Text(
                    text = task.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )

                if (task.description.isNotEmpty()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                task.dueDate?.let {
                    Text(
                        text = "📅 截止日期: ${DateFormatter.formatDate(it)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                val taskRecurrenceLabel = RecurringTaskLogic.formatRuleLabel(
                    recurrenceType = task.recurrenceType,
                    dayOfWeek = task.recurrenceDayOfWeek,
                    dayOfMonth = task.recurrenceDayOfMonth
                )
                if (taskRecurrenceLabel.isNotEmpty()) {
                    Text(
                        text = "重複規則：$taskRecurrenceLabel（勾選完成後自動產生下期）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = task.isCompleted,
                        onCheckedChange = { checked ->
                            coroutineScope.launch {
                                try {
                                    val outcome = ReminderScheduler.updateToDoCompletionAndSyncReminders(
                                        context = context,
                                        taskRepository = taskRepository,
                                        toDo = task,
                                        isCompleted = checked
                                    )
                                    val msg = ReminderScheduler.formatCompletionFeedback(
                                        title = task.title,
                                        isCompleted = checked,
                                        outcome = outcome
                                    )
                                    showFeedback(context, msg)
                                } catch (e: Exception) {
                                    showFeedback(context, "更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                }
                            }
                        }
                    )
                    Text(
                        text = if (task.isCompleted) "已完成" else "尚未完成",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                // === 任務拆解子步驟管理區段 ===
                val subtaskProgress = remember(task.subtasks) { SubtaskLogic.computeProgress(task.subtasks) }
                val progressTint = if (subtaskProgress.isAllCompleted) {
                    Color(0xFF16A34A)
                } else {
                    MaterialTheme.colorScheme.primary
                }
                fun submitNewSubtask() {
                    val draft = newSubtaskTitle.trim()
                    if (draft.isEmpty()) return
                    coroutineScope.launch {
                        try {
                            if (taskRepository.addSubtask(task, draft)) {
                                newSubtaskTitle = ""
                                showFeedback(context, "已新增子任務步驟")
                            }
                        } catch (e: Exception) {
                            showFeedback(context, "新增子任務失敗: ${e.localizedMessage ?: "發生錯誤"}")
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🧩 任務拆解步驟 (${task.subtasks.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (task.subtasks.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = progressTint.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = if (subtaskProgress.isAllCompleted) {
                                            "✓ 全部完成 (${subtaskProgress.summaryLabel})"
                                        } else {
                                            "進度 ${subtaskProgress.summaryLabel}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = progressTint,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (task.subtasks.isNotEmpty()) {
                            LinearProgressIndicator(
                                progress = { subtaskProgress.fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = progressTint,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newSubtaskTitle,
                                onValueChange = { newSubtaskTitle = it },
                                placeholder = { Text("輸入並拆解下一個步驟...") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submitNewSubtask() }),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalIconButton(
                                onClick = { submitNewSubtask() },
                                enabled = newSubtaskTitle.isNotBlank()
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "新增子步驟")
                            }
                        }

                        if (task.subtasks.isEmpty()) {
                            Text(
                                text = "尚未拆解子步驟（完成所有子步驟後仍需手動勾選主待辦結案）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                task.subtasks.forEachIndexed { index, subtask ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                coroutineScope.launch {
                                                    try {
                                                        taskRepository.toggleSubtask(task, subtask.id)
                                                    } catch (e: Exception) {
                                                        showFeedback(context, "更新子步驟失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                                    }
                                                }
                                            }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Checkbox(
                                            checked = subtask.isCompleted,
                                            onCheckedChange = {
                                                coroutineScope.launch {
                                                    try {
                                                        taskRepository.toggleSubtask(task, subtask.id)
                                                    } catch (e: Exception) {
                                                        showFeedback(context, "更新子步驟失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Text(
                                            text = subtask.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            textDecoration = if (subtask.isCompleted) {
                                                TextDecoration.LineThrough
                                            } else {
                                                TextDecoration.None
                                            },
                                            color = if (subtask.isCompleted) {
                                                MaterialTheme.colorScheme.outline
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (task.subtasks.size > 1) {
                                            IconButton(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        taskRepository.moveSubtask(task, index, index - 1)
                                                    }
                                                },
                                                enabled = index > 0,
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowUp,
                                                    contentDescription = "上移",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        taskRepository.moveSubtask(task, index, index + 1)
                                                    }
                                                },
                                                enabled = index < task.subtasks.lastIndex,
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowDown,
                                                    contentDescription = "下移",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    try {
                                                        taskRepository.removeSubtask(task, subtask.id)
                                                        showFeedback(context, "已移除子步驟")
                                                    } catch (e: Exception) {
                                                        showFeedback(context, "移除失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "刪除子步驟",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🔔 關聯提醒排程 (${linkedReminders.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    FilledTonalButton(onClick = { showAddLinkedReminder = true }) {
                        Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("設定提醒時間")
                    }
                }

                if (linkedReminders.isEmpty()) {
                    Text(
                        text = "尚未綁定提醒通知（截止日期與提醒排程可分開獨立管理）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        linkedReminders.forEach { rem ->
                            val linkedRecurrence = remember(rem) {
                                ReminderRecurrenceLogic.formatRuleLabel(rem).takeIf { it.isNotEmpty() }
                            }
                            ReminderCard(
                                title = rem.title,
                                message = rem.message,
                                triggerTimeText = DateFormatter.formatDateTime(rem.triggerAt),
                                tag = rem.tag,
                                tagColor = Color(rem.color),
                                isFired = rem.isFired,
                                recurrenceText = linkedRecurrence,
                                onSnooze = { option ->
                                    coroutineScope.launch {
                                        try {
                                            val (snoozed, scheduled) = ReminderScheduler.snoozeReminder(
                                                context = context,
                                                taskRepository = taskRepository,
                                                reminder = rem,
                                                option = option,
                                                notificationsEnabled = notificationsEnabled
                                            )
                                            val baseMsg = ReminderActionLogic.formatSnoozeFeedback(
                                                title = snoozed.title,
                                                newTriggerAt = snoozed.triggerAt,
                                                dateTimeFormatter = DateFormatter::formatDateTime
                                            )
                                            showFeedback(
                                                context,
                                                if (scheduled) baseMsg else "$baseMsg（通知目前暫停）"
                                            )
                                        } catch (e: Exception) {
                                            showFeedback(context, "延後提醒失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                        }
                                    }
                                },
                                onEdit = { editingLinkedReminder = rem },
                                onDelete = { deletingLinkedReminder = rem }
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "請於左側清單選擇待辦事項",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }

    editingTask?.let { t ->
        EditToDoDialog(
            toDo = t,
            onDismiss = { editingTask = null },
            onSave = { updated ->
                coroutineScope.launch {
                    try {
                        taskRepository.updateToDo(updated)
                        showFeedback(context, "待辦事項已更新")
                        editingTask = null
                    } catch (e: Exception) {
                        showFeedback(context, "更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            }
        )
    }

    deletingTask?.let { t ->
        ConfirmDeleteDialog(
            itemName = t.title,
            onConfirm = {
                coroutineScope.launch {
                    try {
                        val pending = taskRepository.getPendingRemindersByToDoId(t.id)
                        pending.forEach { ReminderScheduler.cancelReminder(context, it.id) }
                        taskRepository.deleteToDo(t)
                        showFeedback(context, "已刪除待辦事項")
                        deletingTask = null
                        onNavigateBack?.invoke()
                    } catch (e: Exception) {
                        showFeedback(context, "刪除失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { deletingTask = null }
        )
    }

    editingLinkedReminder?.let { remToEdit ->
        EditReminderDialog(
            reminder = remToEdit,
            notificationsEnabled = notificationsEnabled,
            onDismiss = { editingLinkedReminder = null },
            onSave = { updatedReminder ->
                coroutineScope.launch {
                    try {
                        taskRepository.updateReminder(updatedReminder)
                        ReminderScheduler.cancelReminder(context, updatedReminder.id)
                        val scheduled = ReminderScheduler.scheduleReminder(
                            context = context,
                            reminder = updatedReminder,
                            notificationsEnabled = notificationsEnabled
                        )
                        showFeedback(
                            context,
                            if (scheduled) "關聯提醒已更新並重新排程" else "關聯提醒已更新（通知目前暫停）"
                        )
                        editingLinkedReminder = null
                    } catch (e: Exception) {
                        showFeedback(context, "更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            }
        )
    }

    deletingLinkedReminder?.let { remToDelete ->
        ConfirmDeleteDialog(
            itemName = remToDelete.title.ifEmpty { "關聯提醒" },
            onConfirm = {
                coroutineScope.launch {
                    try {
                        ReminderScheduler.cancelReminder(context, remToDelete.id)
                        taskRepository.deleteReminder(remToDelete)
                        showFeedback(context, "已刪除關聯提醒")
                        deletingLinkedReminder = null
                    } catch (e: Exception) {
                        showFeedback(context, "刪除失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { deletingLinkedReminder = null }
        )
    }

    if (showAddLinkedReminder && task != null) {
        AddMultiDayReminderDialog(
            initialDateMillis = task.dueDate,
            initialTitle = task.title,
            initialLinkedToDoId = task.id,
            availableToDos = listOf(task),
            notificationsEnabled = notificationsEnabled,
            onDismiss = { showAddLinkedReminder = false },
            onSave = { reminderList ->
                coroutineScope.launch {
                    try {
                        reminderList.forEach { reminder ->
                            val newId = taskRepository.insertReminder(reminder)
                            ReminderScheduler.scheduleReminder(
                                context = context,
                                reminder = reminder.copy(id = newId.toInt()),
                                notificationsEnabled = notificationsEnabled
                            )
                        }
                        showFeedback(context, "已為此任務設定 ${reminderList.size} 筆獨立提醒")
                        showAddLinkedReminder = false
                    } catch (e: Exception) {
                        showFeedback(context, "設定失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            }
        )
    }
}
