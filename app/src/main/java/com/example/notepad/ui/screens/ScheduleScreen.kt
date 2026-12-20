package com.example.notepad.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.notepad.data.local.entity.SchedulePlanningLogic
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.repository.TaskRepository
import com.example.notepad.ui.components.*
import com.example.notepad.ui.theme.AppRadii
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 時間規畫表主畫面（整合每日時間規畫與專注番茄鐘雙分頁，支援日期切換、進度統計、行程增刪改與一鍵連動番茄鐘專注）
 */
@Composable
fun ScheduleScreen(
    taskRepository: TaskRepository,
    initialTab: Int? = null,
    onConsumeInitialTab: () -> Unit = {},
    initialPomodoroTaskTitle: String? = null,
    onStartPomodoroForTask: ((String) -> Unit)? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // 0: ⏰ 時間規畫, 1: 🍅 番茄鐘（旋轉／重建保留）
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var pomodoroTaskTitle by rememberSaveable { mutableStateOf(initialPomodoroTaskTitle ?: "自由專注") }

    LaunchedEffect(initialTab) {
        val targetTab = initialTab ?: return@LaunchedEffect
        selectedTab = targetTab.coerceIn(0, 1)
        onConsumeInitialTab()
    }

    LaunchedEffect(initialPomodoroTaskTitle) {
        if (!initialPomodoroTaskTitle.isNullOrEmpty()) {
            pomodoroTaskTitle = initialPomodoroTaskTitle
        }
    }

    // Date state (in start-of-day millis)
    val todayStartMillis = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    var selectedDateMillis by rememberSaveable { mutableLongStateOf(todayStartMillis) }
    val isViewingToday = selectedDateMillis == todayStartMillis
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedCal = remember(selectedDateMillis) {
        Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
    }
    val year = selectedCal.get(Calendar.YEAR)
    val month = selectedCal.get(Calendar.MONTH) + 1
    val day = selectedCal.get(Calendar.DAY_OF_MONTH)
    val dayOfWeek = when (selectedCal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.SUNDAY -> "週日"
        Calendar.MONDAY -> "週一"
        Calendar.TUESDAY -> "週二"
        Calendar.WEDNESDAY -> "週三"
        Calendar.THURSDAY -> "週四"
        Calendar.FRIDAY -> "週五"
        Calendar.SATURDAY -> "週六"
        else -> ""
    }

    val timeBlocks by taskRepository.getTimeBlocksByDate(selectedDateMillis)
        .collectAsState(initial = emptyList())
    val overlappingBlockIds = remember(timeBlocks) {
        SchedulePlanningLogic.findOverlappingIds(timeBlocks)
    }

    val totalCount = timeBlocks.size
    val completedCount = timeBlocks.count { it.isCompleted }
    val progress = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "schedule_progress"
    )

    var showAddDialog by remember { mutableStateOf(false) }
    var showTemplateDialog by remember { mutableStateOf(false) }
    var editingBlock by remember { mutableStateOf<TimeBlock?>(null) }
    var deletingBlock by remember { mutableStateOf<TimeBlock?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // 時間規畫表現代化圓角分段分頁列：整合「時間規畫」與「番茄鐘」
        AppSegmentedTabBar(
            items = listOf(
                SegmentedTabItem(
                    label = "時間規畫",
                    icon = Icons.Default.Schedule,
                    badgeCount = totalCount
                ),
                SegmentedTabItem(
                    label = "番茄鐘",
                    icon = Icons.Default.Timer
                )
            ),
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        if (selectedTab == 1) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                PomodoroScreen(
                    taskRepository = taskRepository,
                    initialTaskTitle = pomodoroTaskTitle
                )
            }
        } else {
            Scaffold(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                floatingActionButton = {
                    ExtendedFloatingActionButton(
                        onClick = { showAddDialog = true },
                        containerColor = AppButtonThemeDefaults.fabContainerColor(),
                        contentColor = AppButtonThemeDefaults.fabContentColor(),
                        icon = { Icon(Icons.Default.Add, contentDescription = "新增時間段") },
                        text = { Text("安排行程") }
                    )
                }
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // --- Day Navigator Header（DayFlow 暖紙漸層摘要卡） ---
                    item {
                        val heroBrush = Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.surfaceContainerLowest,
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                            )
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            shape = RoundedCornerShape(AppRadii.hero)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(heroBrush)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = {
                                        val c = Calendar.getInstance().apply {
                                            timeInMillis = selectedDateMillis
                                            add(Calendar.DAY_OF_YEAR, -1)
                                        }
                                        selectedDateMillis = c.timeInMillis
                                    }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = "前一天",
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "${year}年${month}月${day}日 ($dayOfWeek)",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (isViewingToday) "今日時間規畫表" else "每日時間規畫表",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (!isViewingToday) {
                                            IconButton(onClick = { selectedDateMillis = todayStartMillis }) {
                                                Icon(
                                                    imageVector = Icons.Default.Today,
                                                    contentDescription = "回到今天",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        IconButton(onClick = {
                                            val c = Calendar.getInstance().apply {
                                                timeInMillis = selectedDateMillis
                                                add(Calendar.DAY_OF_YEAR, 1)
                                            }
                                            selectedDateMillis = c.timeInMillis
                                        }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = "後一天",
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }

                                // Progress summary
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "今日完成度：$completedCount / $totalCount",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                                        ) {
                                            Text(
                                                text = "${(progress * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { animatedProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                }

                                // 快速排程列：複製前一天／套用內建範本（附加至當日，不覆蓋既有行程）
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                try {
                                                    val prevDateMillis = Calendar.getInstance().apply {
                                                        timeInMillis = selectedDateMillis
                                                        add(Calendar.DAY_OF_YEAR, -1)
                                                    }.timeInMillis
                                                    val prevBlocks = taskRepository.getTimeBlocksByDate(prevDateMillis).first()
                                                    if (prevBlocks.isEmpty()) {
                                                        showFeedback(context, "前一天尚未安排任何行程可複製")
                                                    } else {
                                                        val copied = SchedulePlanningLogic.buildCopiedBlocksForDate(
                                                            sourceBlocks = prevBlocks,
                                                            targetDateMillis = selectedDateMillis
                                                        )
                                                        copied.forEach { taskRepository.insertTimeBlock(it) }
                                                        showFeedback(context, "已複製前一天共 ${copied.size} 筆行程")
                                                    }
                                                } catch (e: Exception) {
                                                    showFeedback(context, "複製行程失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(AppRadii.control),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("複製前一天", style = MaterialTheme.typography.labelMedium)
                                    }
                                    FilledTonalButton(
                                        onClick = { showTemplateDialog = true },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(AppRadii.control),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesomeMotion,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("套用範本", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }

                    // --- Time Blocks List ---
                    if (timeBlocks.isEmpty()) {
                        item {
                            AppEmptyStateCard(
                                icon = Icons.Default.Schedule,
                                title = "今日尚未安排任何時間規劃",
                                subtitle = "點擊右下角「+ 安排行程」即可規劃每日時段並一鍵啟動番茄鐘專注。"
                            )
                        }
                    } else {
                        items(timeBlocks, key = { it.id }) { block ->
                            TimeBlockCard(
                                timeBlock = block,
                                isOverlapping = block.id in overlappingBlockIds,
                                modifier = Modifier.animateItem(),
                                onCheckedChange = { checked ->
                                    coroutineScope.launch {
                                        try {
                                            val updated = block.copy(isCompleted = checked)
                                            taskRepository.updateTimeBlock(updated)
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val result = snackbarHostState.showSnackbar(
                                                message = if (checked) "已完成行程「${block.title}」" else "已將「${block.title}」標記為未完成",
                                                actionLabel = "復原",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                taskRepository.updateTimeBlock(block)
                                                showFeedback(context, "已復原行程狀態")
                                            }
                                        } catch (e: Exception) {
                                            showFeedback(context, "狀態更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                        }
                                    }
                                },
                                onEdit = {
                                    editingBlock = block
                                },
                                onDelete = {
                                    deletingBlock = block
                                },
                                onStartPomodoro = {
                                    pomodoroTaskTitle = block.title
                                    selectedTab = 1
                                    onStartPomodoroForTask?.invoke(block.title)
                                }
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(80.dp))
                    }
                }
            }
        }
    }

    // --- Dialog: Apply Schedule Template ---
    if (showTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showTemplateDialog = false },
            shape = RoundedCornerShape(AppRadii.dialog),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("套用每日時間規劃範本", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "範本行程將附加至 ${year}年${month}月${day}日（不覆蓋既有行程）：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SchedulePlanningLogic.BUILT_IN_TEMPLATES.forEach { template ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showTemplateDialog = false
                                    coroutineScope.launch {
                                        try {
                                            val created = SchedulePlanningLogic.buildBlocksFromTemplate(
                                                template = template,
                                                targetDateMillis = selectedDateMillis
                                            )
                                            created.forEach { taskRepository.insertTimeBlock(it) }
                                            showFeedback(context, "已套用「${template.name}」（新增 ${created.size} 筆行程）")
                                        } catch (e: Exception) {
                                            showFeedback(context, "套用範本失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                        }
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = template.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = template.summary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplateDialog = false }) {
                    Text("關閉")
                }
            }
        )
    }

    // --- Add Time Block Dialog ---
    if (showAddDialog) {
        AddTimeBlockDialog(
            dateMillis = selectedDateMillis,
            existingBlocks = timeBlocks,
            onDismiss = { showAddDialog = false },
            onSave = { newBlock ->
                coroutineScope.launch {
                    try {
                        taskRepository.insertTimeBlock(newBlock)
                        showFeedback(context, "已成功安排行程")
                        showAddDialog = false
                    } catch (e: Exception) {
                        showFeedback(context, "安排行程失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            }
        )
    }

    // --- Dialog: Edit Time Block ---
    editingBlock?.let { blockToEdit ->
        EditTimeBlockDialog(
            timeBlock = blockToEdit,
            existingBlocks = timeBlocks,
            onDismiss = { editingBlock = null },
            onSave = { updated ->
                coroutineScope.launch {
                    try {
                        taskRepository.updateTimeBlock(updated)
                        showFeedback(context, "行程已更新")
                        editingBlock = null
                    } catch (e: Exception) {
                        showFeedback(context, "更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            }
        )
    }

    // --- Dialog: Confirm Delete Time Block ---
    deletingBlock?.let { block ->
        ConfirmDeleteDialog(
            itemName = block.title,
            onConfirm = {
                coroutineScope.launch {
                    try {
                        taskRepository.deleteTimeBlock(block)
                        showFeedback(context, "已刪除行程")
                        deletingBlock = null
                    } catch (e: Exception) {
                        showFeedback(context, "刪除失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { deletingBlock = null }
        )
    }
}

@Composable
fun TimeBlockCard(
    timeBlock: TimeBlock,
    onCheckedChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onStartPomodoro: () -> Unit,
    modifier: Modifier = Modifier,
    isOverlapping: Boolean = false,
    onEdit: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadii.card),
        border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
        elevation = CardDefaults.cardElevation(defaultElevation = if (timeBlock.isCompleted) 0.dp else 1.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (timeBlock.isCompleted) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Checkbox
            Checkbox(
                checked = timeBlock.isCompleted,
                onCheckedChange = onCheckedChange
            )

            // Timeline bar / color strip
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        if (timeBlock.isCompleted) Color(timeBlock.color).copy(alpha = 0.35f) else Color(timeBlock.color)
                    )
            )

            // Content
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "${timeBlock.startTime} - ${timeBlock.endTime}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    ColorTag(
                        text = timeBlock.tag,
                        tagColor = Color(timeBlock.color)
                    )
                    if (isOverlapping) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = "時段重疊",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Text(
                    text = timeBlock.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (timeBlock.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (timeBlock.isCompleted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface
                )

                if (timeBlock.description.isNotEmpty()) {
                    Text(
                        text = timeBlock.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Actions: Edit, Pomodoro, Delete
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onEdit != null) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "編輯",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onStartPomodoro,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "開啟番茄鐘專注",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "刪除",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
