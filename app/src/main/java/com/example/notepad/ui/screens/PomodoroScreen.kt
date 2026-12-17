package com.example.notepad.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.notepad.data.local.entity.PomodoroRecord
import com.example.notepad.data.repository.TaskRepository
import com.example.notepad.pomodoro.PomodoroController
import com.example.notepad.pomodoro.PomodoroDurations
import com.example.notepad.pomodoro.PomodoroPhase
import com.example.notepad.pomodoro.PomodoroSettings
import com.example.notepad.pomodoro.PomodoroStore
import com.example.notepad.pomodoro.PomodoroTimerLogic
import com.example.notepad.pomodoro.PomodoroTimerState
import com.example.notepad.pomodoro.PomodoroTimerStatus
import com.example.notepad.pomodoro.WeeklyProductivitySummary
import com.example.notepad.pomodoro.WeeklyStatsLogic
import com.example.notepad.reminder.ReminderScheduler
import com.example.notepad.ui.components.AppButtonThemeDefaults
import com.example.notepad.ui.components.DateFormatter
import com.example.notepad.ui.components.showFeedback
import com.example.notepad.ui.theme.ColorContrastUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 番茄鐘工作模式列舉（專注工作、短暫休息、深度休息，對應持久化 [PomodoroPhase]）
 */
enum class PomodoroMode(
    val phase: PomodoroPhase,
    val title: String,
    val minutes: Int,
    val color: Color
) {
    FOCUS(PomodoroPhase.FOCUS, "專注工作", 25, Color(0xFFE53935)),
    SHORT_BREAK(PomodoroPhase.SHORT_BREAK, "短暫休息", 5, Color(0xFF43A047)),
    LONG_BREAK(PomodoroPhase.LONG_BREAK, "深度休息", 15, Color(0xFF1E88E5));

    companion object {
        fun fromPhase(phase: PomodoroPhase): PomodoroMode {
            return entries.firstOrNull { it.phase == phase } ?: FOCUS
        }
    }
}

/**
 * 專注番茄鐘主畫面（支援背景持久計時、自訂時長、音效／震動提醒、待辦目標綁定與今日完成統計）
 */
@Composable
fun PomodoroScreen(
    taskRepository: TaskRepository,
    initialTaskTitle: String? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    // Today's midnight millis
    val todayMillis = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val todayCount by taskRepository.getTodayPomodoroCount(todayMillis)
        .collectAsState(initial = 0)
    val todayRecords by taskRepository.getPomodoroRecordsByDate(todayMillis)
        .collectAsState(initial = emptyList())
    val allToDos by taskRepository.allToDos
        .collectAsState(initial = emptyList())
    val todayTotalMinutes = remember(todayRecords) {
        todayRecords.sumOf { it.durationMinutes }
    }
    var allPomodoroRecords by remember { mutableStateOf<List<PomodoroRecord>>(emptyList()) }
    LaunchedEffect(todayRecords) {
        allPomodoroRecords = runCatching { taskRepository.getAllPomodoroRecordsOnce() }.getOrDefault(todayRecords)
    }
    val weeklySummary = remember(allPomodoroRecords, allToDos, todayMillis) {
        WeeklyStatsLogic.computeLast7Days(
            pomodoroRecords = allPomodoroRecords,
            allToDos = allToDos,
            nowMillis = System.currentTimeMillis()
        )
    }

    val timerState by PomodoroStore.stateFlow(context).collectAsState()
    val pomodoroSettings by PomodoroStore.settingsFlow(context).collectAsState()
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showSelectTaskDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember {
        mutableStateOf(ReminderScheduler.hasNotificationPermission(context))
    }

    val currentMode = PomodoroMode.fromPhase(timerState.phase)
    val isRunning = timerState.status == PomodoroTimerStatus.RUNNING
    val taskTitle = timerState.taskTitle

    // 自外部待辦或行程帶入明確任務名稱時（且非執行中），同步更新專注目標
    LaunchedEffect(initialTaskTitle) {
        val incoming = initialTaskTitle?.trim()
        if (!incoming.isNullOrEmpty() && incoming != PomodoroTimerState.DEFAULT_TASK_TITLE) {
            PomodoroController.updateTaskTitle(context, incoming, onlyWhenIdle = true)
        }
    }

    // 進入畫面或回到前景時立即同步時間、補結算過期階段並重整通知權限狀態
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nowMillis = System.currentTimeMillis()
                hasNotificationPermission = ReminderScheduler.hasNotificationPermission(context)
                coroutineScope.launch {
                    val completed = PomodoroController.reconcileAndCompleteIfExpired(context)
                    if (completed != null) {
                        showFeedback(context, PomodoroController.buildCompletionMessage(completed))
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 執行中依牆上時間 `endAtWallMillis` 平滑重算剩餘毫秒（背景／切頁／旋轉皆不漂移不重置）
    LaunchedEffect(timerState.status, timerState.endAtWallMillis) {
        nowMillis = System.currentTimeMillis()
        while (timerState.status == PomodoroTimerStatus.RUNNING) {
            val remaining = PomodoroTimerLogic.computeRemainingMillis(timerState, nowMillis)
            if (remaining <= 0L) {
                val completed = PomodoroController.reconcileAndCompleteIfExpired(context)
                if (completed != null) {
                    showFeedback(context, PomodoroController.buildCompletionMessage(completed))
                }
                break
            }
            delay(250L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val remainingMillis = PomodoroTimerLogic.computeRemainingMillis(timerState, nowMillis)
    val timeLeftSeconds = PomodoroTimerLogic.remainingSecondsCeil(remainingMillis)
    val totalSeconds = (timerState.totalDurationMillis / 1000L).coerceAtLeast(1L).toInt()
    val progress = (remainingMillis.toFloat() / timerState.totalDurationMillis.coerceAtLeast(1L).toFloat())
        .coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(targetValue = progress, label = "pomodoro_progress")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // --- Mode Selector Segmented Chips ---
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                PomodoroMode.entries.forEach { mode ->
                    val isSelected = currentMode == mode
                    val configuredMinutes = pomodoroSettings.durations.minutesFor(mode.phase)
                    FilterChip(
                        selected = isSelected,
                        onClick = { PomodoroController.selectPhase(context, mode.phase) },
                        label = {
                            Text(
                                text = "${mode.title} (${configuredMinutes}m)",
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = mode.color.copy(alpha = 0.2f),
                            selectedLabelColor = mode.color
                        )
                    )
                }
            }
        }

        // --- Custom Duration & Alert Shortcut + Permission Banner ---
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val alertSummary = when {
                    pomodoroSettings.soundEnabled && pomodoroSettings.vibrationEnabled -> "音效＋震動"
                    pomodoroSettings.soundEnabled -> "僅音效"
                    pomodoroSettings.vibrationEnabled -> "僅震動"
                    else -> "靜音橫幅"
                }
                AssistChip(
                    onClick = { showSettingsDialog = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "自訂時長與提醒（$alertSummary · 背景持續計時）",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )

                if (isRunning && !hasNotificationPermission) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "未開啟通知權限，背景倒數與結束提醒將無法顯示。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        }
                                        context.startActivity(intent)
                                    }
                                }
                            ) {
                                Text("開啟")
                            }
                        }
                    }
                }
            }
        }

        // --- Current Task Association Card ---
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showSelectTaskDialog = true },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = "🎯", fontSize = 20.sp)
                        Column {
                            Text(
                                text = "正在專注的目標",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                            Text(
                                text = taskTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    TextButton(onClick = { showSelectTaskDialog = true }) {
                        Text("變更")
                    }
                }
            }
        }

        // --- Circular Progress Timer Dial ---
        item {
            Box(
                modifier = Modifier
                    .size(240.dp)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                // Background Track
                CircularProgressIndicator(
                    progress = { 1f },
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    strokeWidth = 12.dp,
                    trackColor = Color.Transparent
                )

                // Active Progress
                CircularProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxSize(),
                    color = currentMode.color,
                    strokeWidth = 12.dp,
                    trackColor = Color.Transparent
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    val minutes = timeLeftSeconds / 60
                    val seconds = timeLeftSeconds % 60
                    Text(
                        text = DateFormatter.formatMinutesSeconds(minutes, seconds),
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when (timerState.status) {
                            PomodoroTimerStatus.RUNNING -> "背景計時中..."
                            PomodoroTimerStatus.PAUSED -> "已暫停"
                            PomodoroTimerStatus.IDLE -> "準備開始（${totalSeconds / 60} 分）"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isRunning) currentMode.color else MaterialTheme.colorScheme.outline,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // --- Timer Control Buttons ---
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Reset Button
                OutlinedIconButton(
                    onClick = { PomodoroController.reset(context) },
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "重設",
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.width(24.dp))

                // Play / Pause Button
                Button(
                    onClick = {
                        nowMillis = System.currentTimeMillis()
                        if (isRunning) {
                            PomodoroController.pause(context, nowMillis)
                        } else {
                            PomodoroController.startOrResume(context, nowMillis)
                        }
                    },
                    modifier = Modifier.height(56.dp).width(140.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = currentMode.color,
                        contentColor = ColorContrastUtils.bestOnBackgroundColor(currentMode.color)
                    ),
                    shape = RoundedCornerShape(28.dp)
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isRunning) "暫停" else "開始",
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (timerState.status) {
                            PomodoroTimerStatus.RUNNING -> "暫停"
                            PomodoroTimerStatus.PAUSED -> "繼續"
                            PomodoroTimerStatus.IDLE -> "開始"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(24.dp))

                // Skip Button
                OutlinedIconButton(
                    onClick = { PomodoroController.skip(context) },
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "跳過",
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // --- Today's Focus Stats Card ---
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "🍅 今日完成",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "$todayCount 顆番茄",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "⏱️ 專注時長",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "$todayTotalMinutes 分鐘",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // --- Last 7 Days Focus & To-Do Summary Card ---
        item {
            WeeklyProductivityCard(
                summary = weeklySummary,
                accentColor = PomodoroMode.FOCUS.color
            )
        }

        // --- Today's Sessions History ---
        if (todayRecords.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    Text(
                        text = "📜 今日專注紀錄",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            items(todayRecords, key = { it.id }) { record ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(text = "🍅", fontSize = 18.sp)
                            Column {
                                Text(
                                    text = record.taskTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "完成於 ${DateFormatter.formatTime(record.timestamp)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }

                        Text(
                            text = "+${record.durationMinutes} 分鐘",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // --- Dialog: Select or Input Focus Task ---
    if (showSelectTaskDialog) {
        var customInput by remember { mutableStateOf("") }
        val uncompletedTasks = remember(allToDos) { allToDos.filter { !it.isCompleted } }

        Dialog(onDismissRequest = { showSelectTaskDialog = false }) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "設定專注目標",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { customInput = it },
                        label = { Text("自訂專注事項") },
                        placeholder = { Text("例如: 閱讀 30 頁書、複習演算法") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (uncompletedTasks.isNotEmpty()) {
                        Text(
                            text = "或從待做清單中選取：",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(uncompletedTasks) { todo ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            PomodoroController.updateTaskTitle(context, todo.title)
                                            showSelectTaskDialog = false
                                        },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "📋 ${todo.title}",
                                        modifier = Modifier.padding(10.dp),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showSelectTaskDialog = false }) {
                            Text("取消")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            colors = AppButtonThemeDefaults.filledColors(),
                            border = AppButtonThemeDefaults.filledBorder(),
                            onClick = {
                                if (customInput.isNotBlank()) {
                                    PomodoroController.updateTaskTitle(context, customInput.trim())
                                }
                                showSelectTaskDialog = false
                            }
                        ) {
                            Text("確認")
                        }
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        PomodoroSettingsDialog(
            initialSettings = pomodoroSettings,
            onDismiss = { showSettingsDialog = false },
            onSave = { updated ->
                val wasActive = timerState.status != PomodoroTimerStatus.IDLE
                PomodoroController.updateSettings(context, updated)
                showSettingsDialog = false
                showFeedback(
                    context,
                    if (wasActive) "已儲存設定，新時長將於下次計時生效" else "已更新番茄鐘時長與提醒設定"
                )
            }
        )
    }
}

/**
 * 番茄鐘自訂時長（專注／短休／長休）與結束音效／震動設定對話框
 */
@Composable
private fun PomodoroSettingsDialog(
    initialSettings: PomodoroSettings,
    onDismiss: () -> Unit,
    onSave: (PomodoroSettings) -> Unit
) {
    var focusMinutes by remember { mutableIntStateOf(initialSettings.durations.focusMinutes) }
    var shortBreakMinutes by remember { mutableIntStateOf(initialSettings.durations.shortBreakMinutes) }
    var longBreakMinutes by remember { mutableIntStateOf(initialSettings.durations.longBreakMinutes) }
    var soundEnabled by remember { mutableStateOf(initialSettings.soundEnabled) }
    var vibrationEnabled by remember { mutableStateOf(initialSettings.vibrationEnabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = "自訂番茄鐘與提醒", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DurationStepperSection(
                    label = "專注工作",
                    minutes = focusMinutes,
                    min = PomodoroDurations.MIN_FOCUS_MINUTES,
                    max = PomodoroDurations.MAX_FOCUS_MINUTES,
                    step = 5,
                    presets = listOf(15, 25, 45, 60),
                    onValueChange = { focusMinutes = it }
                )
                DurationStepperSection(
                    label = "短暫休息",
                    minutes = shortBreakMinutes,
                    min = PomodoroDurations.MIN_BREAK_MINUTES,
                    max = PomodoroDurations.MAX_BREAK_MINUTES,
                    step = 1,
                    presets = listOf(3, 5, 10),
                    onValueChange = { shortBreakMinutes = it }
                )
                DurationStepperSection(
                    label = "深度休息",
                    minutes = longBreakMinutes,
                    min = PomodoroDurations.MIN_BREAK_MINUTES,
                    max = PomodoroDurations.MAX_BREAK_MINUTES,
                    step = 5,
                    presets = listOf(10, 15, 20, 30),
                    onValueChange = { longBreakMinutes = it }
                )

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "結束提示音效", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = soundEnabled, onCheckedChange = { soundEnabled = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "結束震動提醒", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = vibrationEnabled, onCheckedChange = { vibrationEnabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                colors = AppButtonThemeDefaults.filledColors(),
                border = AppButtonThemeDefaults.filledBorder(),
                onClick = {
                    onSave(
                        PomodoroSettings(
                            durations = PomodoroDurations(
                                focusMinutes = focusMinutes,
                                shortBreakMinutes = shortBreakMinutes,
                                longBreakMinutes = longBreakMinutes
                            ).normalized(),
                            soundEnabled = soundEnabled,
                            vibrationEnabled = vibrationEnabled
                        )
                    )
                }
            ) {
                Text("儲存")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        val defaults = PomodoroDurations()
                        focusMinutes = defaults.focusMinutes
                        shortBreakMinutes = defaults.shortBreakMinutes
                        longBreakMinutes = defaults.longBreakMinutes
                        soundEnabled = true
                        vibrationEnabled = true
                    }
                ) {
                    Text("恢復預設")
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        }
    )
}

@Composable
private fun DurationStepperSection(
    label: String,
    minutes: Int,
    min: Int,
    max: Int,
    step: Int,
    presets: List<Int>,
    onValueChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalIconButton(
                    onClick = { onValueChange((minutes - step).coerceAtLeast(min)) },
                    enabled = minutes > min,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "減少", modifier = Modifier.size(16.dp))
                }
                Text(
                    text = "$minutes 分鐘",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalIconButton(
                    onClick = { onValueChange((minutes + step).coerceAtMost(max)) },
                    enabled = minutes < max,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "增加", modifier = Modifier.size(16.dp))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { preset ->
                FilterChip(
                    selected = minutes == preset,
                    onClick = { onValueChange(preset) },
                    label = { Text("${preset}m", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * 近 7 日專注時長迷你長條圖與待辦完成摘要卡片
 */
@Composable
private fun WeeklyProductivityCard(
    summary: WeeklyProductivitySummary,
    accentColor: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "📊 近 7 日專注與完成",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${WeeklyStatsLogic.formatHoursMinutes(summary.totalFocusMinutes)} · ${summary.activeDaysCount}/7 天",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                val maxVal = summary.maxDayMinutes.coerceAtLeast(1)
                summary.days.forEach { day ->
                    val fraction = if (day.focusMinutes <= 0) {
                        0.08f
                    } else {
                        (day.focusMinutes.toFloat() / maxVal.toFloat()).coerceIn(0.18f, 1f)
                    }
                    val barColor = when {
                        day.focusMinutes <= 0 -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        day.isToday -> accentColor
                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        if (day.focusMinutes > 0) {
                            Text(
                                text = "${day.focusMinutes}m",
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .fillMaxHeight(fraction * 0.68f)
                                .background(barColor, RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (day.isToday) "今" else day.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (day.isToday) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = "共完成 ${summary.totalSessions} 顆番茄 ｜ 近 7 日完成 ${summary.completedToDosLast7Days} 項待辦（待完成 ${summary.activeToDosCount} 項）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
