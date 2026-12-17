package com.example.notepad.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.notepad.calendar.LunarCalendarFacade
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.ReminderRecurrenceLogic
import com.example.notepad.data.local.entity.ReminderRecurrenceType
import com.example.notepad.data.local.entity.SchedulePlanningLogic
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.local.entity.ToDo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 新增多日提醒對話框（遵循規範 4.4：支援跨年月自由多選日期、自訂通知時間、待辦任務連動與過期時間攔截）
 */
@Composable
fun AddMultiDayReminderDialog(
    initialDateMillis: Long? = null,
    initialTitle: String = "",
    initialLinkedToDoId: Int? = null,
    availableToDos: List<ToDo> = emptyList(),
    notificationsEnabled: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (List<Reminder>) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var message by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("提醒") }
    var selectedColor by remember { mutableLongStateOf(PRESET_COLORS[2].colorLong) } // Amber
    var selectedLinkedToDoId by remember { mutableStateOf(initialLinkedToDoId) }
    var recurrenceType by remember { mutableStateOf(ReminderRecurrenceType.NONE) }
    val lunarFacade = remember { LunarCalendarFacade() }
    var validationError by remember { mutableStateOf<String?>(null) }

    var hour by remember { mutableIntStateOf(9) }
    var minute by remember { mutableIntStateOf(0) }

    val todayCal = remember { Calendar.getInstance() }
    val todayStartMillis = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val initialCal = remember(initialDateMillis) {
        Calendar.getInstance().apply {
            if (initialDateMillis != null) {
                timeInMillis = initialDateMillis
            }
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    var viewYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var viewMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH) + 1) }

    val selectedDaysMillis = remember {
        mutableStateListOf<Long>().apply {
            add(initialCal.timeInMillis)
        }
    }

    val quickTimePresets = listOf(
        "08:00" to Pair(8, 0),
        "09:00" to Pair(9, 0),
        "12:00" to Pair(12, 0),
        "14:00" to Pair(14, 0),
        "18:00" to Pair(18, 0),
        "20:00" to Pair(20, 0)
    )

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "🔔 新增多日提醒",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                if (!notificationsEnabled) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "⚠️ 全域「通知總開關」目前為關閉狀態，將僅儲存提醒紀錄而不會安排系統通知。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        validationError = null
                    },
                    label = { Text("提醒標題 *") },
                    placeholder = { Text("例如: 吃維他命、交報告、繳費") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("提醒備註 (選填)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                // 可選關聯待辦任務（規範 4.2 截止/提醒分離 & 4.4 任務完成連動取消提醒）
                val activeTasks = remember(availableToDos) { availableToDos.filter { !it.isCompleted } }
                if (activeTasks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "🔗 關聯待辦任務 (完成該任務時將自動取消通知)：",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedLinkedToDoId == null,
                                    onClick = { selectedLinkedToDoId = null },
                                    label = { Text("不關聯", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                            items(activeTasks, key = { it.id }) { task ->
                                val isLinked = selectedLinkedToDoId == task.id
                                FilterChip(
                                    selected = isLinked,
                                    onClick = {
                                        selectedLinkedToDoId = task.id
                                        if (title.isBlank()) title = task.title
                                    },
                                    label = { Text(task.title, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                // Time Selection Section
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "⏰ 提醒時間：${DateFormatter.formatMinutesSeconds(hour, minute)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(quickTimePresets) { (label, pair) ->
                            val isSelected = hour == pair.first && minute == pair.second
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    hour = pair.first
                                    minute = pair.second
                                    validationError = null
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    HourMinuteStepperRow(
                        hour = hour,
                        minute = minute,
                        onHourChanged = {
                            hour = it
                            validationError = null
                        },
                        onMinuteChanged = {
                            minute = it
                            validationError = null
                        }
                    )
                }

                HorizontalDivider()

                // Multi-Day Selection Section (Free date selection without limits)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📅 自由選擇提醒日期",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "已選 ${selectedDaysMillis.size} 天",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    if (!selectedDaysMillis.contains(todayStartMillis)) {
                                        selectedDaysMillis.add(todayStartMillis)
                                    }
                                    viewYear = todayCal.get(Calendar.YEAR)
                                    viewMonth = todayCal.get(Calendar.MONTH) + 1
                                    validationError = null
                                },
                                label = { Text("今天", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val tomorrow = Calendar.getInstance().apply {
                                        timeInMillis = todayStartMillis
                                        add(Calendar.DAY_OF_YEAR, 1)
                                    }.timeInMillis
                                    if (!selectedDaysMillis.contains(tomorrow)) {
                                        selectedDaysMillis.add(tomorrow)
                                    }
                                    validationError = null
                                },
                                label = { Text("明天", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    for (i in 0 until 7) {
                                        val c = Calendar.getInstance().apply {
                                            timeInMillis = todayStartMillis
                                            add(Calendar.DAY_OF_YEAR, i)
                                        }.timeInMillis
                                        if (!selectedDaysMillis.contains(c)) {
                                            selectedDaysMillis.add(c)
                                        }
                                    }
                                    validationError = null
                                },
                                label = { Text("未來 7 天", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    for (i in 0 until 30) {
                                        val c = Calendar.getInstance().apply {
                                            timeInMillis = todayStartMillis
                                            add(Calendar.DAY_OF_YEAR, i)
                                        }.timeInMillis
                                        if (!selectedDaysMillis.contains(c)) {
                                            selectedDaysMillis.add(c)
                                        }
                                    }
                                    validationError = null
                                },
                                label = { Text("未來 30 天", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        if (selectedDaysMillis.isNotEmpty()) {
                            item {
                                FilterChip(
                                    selected = false,
                                    onClick = { selectedDaysMillis.clear() },
                                    label = { Text("清空", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
                                )
                            }
                        }
                    }

                    MonthNavigatorHeader(
                        year = viewYear,
                        month = viewMonth,
                        onPrevYear = { viewYear -= 1 },
                        onPrevMonth = {
                            if (viewMonth == 1) {
                                viewYear -= 1
                                viewMonth = 12
                            } else {
                                viewMonth -= 1
                            }
                        },
                        onNextMonth = {
                            if (viewMonth == 12) {
                                viewYear += 1
                                viewMonth = 1
                            } else {
                                viewMonth += 1
                            }
                        },
                        onNextYear = { viewYear += 1 },
                        onTodayClick = {
                            viewYear = todayCal.get(Calendar.YEAR)
                            viewMonth = todayCal.get(Calendar.MONTH) + 1
                        }
                    )

                    MonthCalendarGrid(
                        viewYear = viewYear,
                        viewMonth = viewMonth,
                        selectedDatesMillis = selectedDaysMillis.toSet(),
                        onDateToggled = { millis ->
                            if (selectedDaysMillis.contains(millis)) {
                                selectedDaysMillis.remove(millis)
                            } else {
                                selectedDaysMillis.add(millis)
                            }
                            validationError = null
                        }
                    )

                    if (selectedDaysMillis.isNotEmpty()) {
                        Text(
                            text = "已選定日期 (點擊 ✕ 移除，點擊文字跳至該月)：",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        val dateFormat = remember { SimpleDateFormat("yyyy/MM/dd (E)", Locale.TAIWAN) }
                        val sortedDates = selectedDaysMillis.sorted()

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(sortedDates) { dateMillis ->
                                InputChip(
                                    selected = true,
                                    onClick = {
                                        val c = Calendar.getInstance().apply { timeInMillis = dateMillis }
                                        viewYear = c.get(Calendar.YEAR)
                                        viewMonth = c.get(Calendar.MONTH) + 1
                                    },
                                    label = {
                                        Text(
                                            text = dateFormat.format(Date(dateMillis)),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { selectedDaysMillis.remove(dateMillis) },
                                            modifier = Modifier.size(16.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "移除",
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "⚠️ 請點擊上方月曆自由選擇要提醒的日期",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "色彩標記：",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ColorPickerRow(
                        selectedColor = selectedColor,
                        onColorSelected = { selectedColor = it }
                    )
                }

                ReminderRecurrenceSelector(
                    selectedType = recurrenceType,
                    anchorDateMillis = selectedDaysMillis.minOrNull(),
                    lunarFacade = lunarFacade,
                    onSelect = { recurrenceType = it }
                )

                validationError?.let { errorMsg ->
                    Text(
                        text = "❌ $errorMsg",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder(),
                        onClick = {
                            val now = System.currentTimeMillis()
                            if (title.isBlank()) {
                                validationError = "請輸入提醒標題"
                                return@Button
                            }
                            if (selectedDaysMillis.isEmpty()) {
                                validationError = "請至少選擇一個提醒日期"
                                return@Button
                            }

                            val futureTriggers = selectedDaysMillis.map { dayMillis ->
                                Calendar.getInstance().apply {
                                    timeInMillis = dayMillis
                                    set(Calendar.HOUR_OF_DAY, hour)
                                    set(Calendar.MINUTE, minute)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis
                            }.filter { it > now }

                            if (futureTriggers.isEmpty()) {
                                validationError = "提醒時間已過期，請選擇未來的日期與時間（系統不安排過去的通知）"
                                return@Button
                            }

                            val reminders = futureTriggers.map { triggerAt ->
                                val lunar = if (recurrenceType == ReminderRecurrenceType.LUNAR_YEARLY) {
                                    lunarFacade.getLunarDate(Date(triggerAt))
                                } else null
                                Reminder(
                                    title = title.trim(),
                                    message = message.trim(),
                                    triggerAt = triggerAt,
                                    tag = tag.trim().ifEmpty { "提醒" },
                                    color = selectedColor,
                                    linkedToDoId = selectedLinkedToDoId,
                                    recurrenceType = recurrenceType,
                                    lunarMonth = lunar?.month,
                                    lunarDay = lunar?.day,
                                    lunarIsLeapMonth = lunar?.isLeapMonth ?: false
                                )
                            }
                            onSave(reminders)
                        }
                    ) {
                        Text("建立 ${selectedDaysMillis.size} 個提醒")
                    }
                }
            }
        }
    }
}

/**
 * 編輯既有提醒事項對話框（遵循規範 4.4：驗證未來時間並於儲存後重置觸發狀態以重新排程通知）
 */
@Composable
fun EditReminderDialog(
    reminder: Reminder,
    notificationsEnabled: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (Reminder) -> Unit
) {
    var title by remember { mutableStateOf(reminder.title) }
    var message by remember { mutableStateOf(reminder.message) }
    var tag by remember { mutableStateOf(reminder.tag) }
    var selectedColor by remember { mutableLongStateOf(reminder.color) }
    var recurrenceType by remember { mutableStateOf(reminder.recurrenceType) }
    val lunarFacade = remember { LunarCalendarFacade() }
    var validationError by remember { mutableStateOf<String?>(null) }

    val initialCal = remember(reminder.triggerAt) {
        Calendar.getInstance().apply { timeInMillis = reminder.triggerAt }
    }

    var year by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH) + 1) }
    var day by remember { mutableIntStateOf(initialCal.get(Calendar.DAY_OF_MONTH)) }
    var hour by remember { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }
    var showCalendarPicker by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "✏️ 編輯提醒事項",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                if (!notificationsEnabled) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "⚠️ 全域通知總開關已關閉，重新開啟前將不會觸發系統通知。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        validationError = null
                    },
                    label = { Text("提醒標題 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("詳細備註") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "📅 提醒日期與時間：",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "${year}年${month}月${day}日  ${DateFormatter.formatMinutesSeconds(hour, minute)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )

                    SingleDatePickerSection(
                        year = year,
                        month = month,
                        day = day,
                        showCalendarPicker = showCalendarPicker,
                        onToggleCalendarPicker = { showCalendarPicker = !showCalendarPicker },
                        onDateChanged = { newY, newM, newD ->
                            year = newY
                            month = newM
                            day = newD
                            validationError = null
                        }
                    )

                    HourMinuteStepperRow(
                        hour = hour,
                        minute = minute,
                        onHourChanged = {
                            hour = it
                            validationError = null
                        },
                        onMinuteChanged = {
                            minute = it
                            validationError = null
                        }
                    )
                }

                val previewAnchorMillis = remember(year, month, day) {
                    Calendar.getInstance().apply {
                        clear()
                        set(year, month - 1, day, 12, 0, 0)
                    }.timeInMillis
                }
                ReminderRecurrenceSelector(
                    selectedType = recurrenceType,
                    anchorDateMillis = previewAnchorMillis,
                    lunarFacade = lunarFacade,
                    onSelect = { recurrenceType = it }
                )

                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("分類標籤") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "色彩標記：",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ColorPickerRow(
                        selectedColor = selectedColor,
                        onColorSelected = { selectedColor = it }
                    )
                }

                validationError?.let { errorMsg ->
                    Text(
                        text = "❌ $errorMsg",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder(),
                        onClick = {
                            if (title.isBlank()) {
                                validationError = "提醒標題不得為空白"
                                return@Button
                            }
                            val triggerCal = Calendar.getInstance().apply {
                                set(year, month - 1, day, hour, minute, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            if (triggerCal.timeInMillis <= System.currentTimeMillis()) {
                                validationError = "提醒時間已過期，請設定未來的日期與時間（不安排過去通知）"
                                return@Button
                            }
                            val lunar = if (recurrenceType == ReminderRecurrenceType.LUNAR_YEARLY) {
                                lunarFacade.getLunarDate(triggerCal.time)
                            } else null
                            onSave(
                                reminder.copy(
                                    title = title.trim(),
                                    message = message.trim(),
                                    triggerAt = triggerCal.timeInMillis,
                                    tag = tag.trim().ifEmpty { "提醒" },
                                    color = selectedColor,
                                    isFired = false,
                                    recurrenceType = recurrenceType,
                                    lunarMonth = lunar?.month,
                                    lunarDay = lunar?.day,
                                    lunarIsLeapMonth = lunar?.isLeapMonth ?: false
                                )
                            )
                        }
                    ) {
                        Text("更新儲存")
                    }
                }
            }
        }
    }
}

/**
 * 編輯每日時間規劃區塊對話框（支援修改活動名稱、起訖時間、標籤、色彩與備註）
 */
@Composable
fun EditTimeBlockDialog(
    timeBlock: TimeBlock,
    existingBlocks: List<TimeBlock> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (TimeBlock) -> Unit
) {
    var title by remember { mutableStateOf(timeBlock.title) }
    var startTime by remember { mutableStateOf(timeBlock.startTime) }
    var endTime by remember { mutableStateOf(timeBlock.endTime) }
    var description by remember { mutableStateOf(timeBlock.description) }
    var tag by remember { mutableStateOf(timeBlock.tag) }
    var selectedColor by remember { mutableLongStateOf(timeBlock.color) }
    var showTitleError by remember { mutableStateOf(false) }
    var timeRangeError by remember { mutableStateOf<String?>(null) }
    val overlappingBlocks = remember(startTime, endTime, existingBlocks, timeBlock.id) {
        SchedulePlanningLogic.findOverlappingBlocks(
            candidateStart = startTime,
            candidateEnd = endTime,
            existingBlocks = existingBlocks,
            excludeBlockId = timeBlock.id
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "✏️ 編輯行程區塊",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (it.isNotBlank()) showTitleError = false
                    },
                    label = { Text("活動名稱 *") },
                    isError = showTitleError,
                    supportingText = if (showTitleError) {
                        { Text("活動名稱不得為空白", color = MaterialTheme.colorScheme.error) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = {
                            startTime = it
                            timeRangeError = null
                        },
                        label = { Text("開始時間") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = {
                            endTime = it
                            timeRangeError = null
                        },
                        label = { Text("結束時間") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                TimeBlockOverlapBanner(timeRangeError = timeRangeError, overlappingBlocks = overlappingBlocks)

                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("分類標籤") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "色彩標記：",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ColorPickerRow(
                        selectedColor = selectedColor,
                        onColorSelected = { selectedColor = it }
                    )
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("備註內容") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder(),
                        onClick = {
                            val cleanStart = startTime.trim()
                            val cleanEnd = endTime.trim()
                            when {
                                title.isBlank() -> showTitleError = true
                                !SchedulePlanningLogic.isValidTimeRange(cleanStart, cleanEnd) -> {
                                    timeRangeError = "請輸入有效 HH:mm 且結束時間須晚於開始時間"
                                }
                                else -> {
                                    onSave(
                                        timeBlock.copy(
                                            title = title.trim(),
                                            startTime = cleanStart,
                                            endTime = cleanEnd,
                                            description = description.trim(),
                                            tag = tag.trim().ifEmpty { "工作" },
                                            color = selectedColor
                                        )
                                    )
                                }
                            }
                        }
                    ) {
                        Text("更新儲存")
                    }
                }
            }
        }
    }
}

/**
 * 新增每日時間規劃區塊共用對話框（供時間規劃表與記事一鍵排程使用，遵循 DRY 原則）
 */
@Composable
fun AddTimeBlockDialog(
    dateMillis: Long,
    initialTitle: String = "",
    dialogTitle: String = "安排每日時間區塊",
    existingBlocks: List<TimeBlock> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (TimeBlock) -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var startTime by remember { mutableStateOf("09:00") }
    var endTime by remember { mutableStateOf("10:00") }
    var tag by remember { mutableStateOf("工作") }
    var description by remember { mutableStateOf("") }
    var selectedColor by remember { mutableLongStateOf(PRESET_COLORS[1].colorLong) }
    var showTitleError by remember { mutableStateOf(false) }
    var timeRangeError by remember { mutableStateOf<String?>(null) }
    val overlappingBlocks = remember(startTime, endTime, existingBlocks) {
        SchedulePlanningLogic.findOverlappingBlocks(
            candidateStart = startTime.trim().ifEmpty { "09:00" },
            candidateEnd = endTime.trim().ifEmpty { "10:00" },
            existingBlocks = existingBlocks
        )
    }

    val quickTags = listOf("工作", "學習", "會議", "運動", "閱讀", "休息", "生活")

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = dialogTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "📅 排程日期：${DateFormatter.formatDate(dateMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (it.isNotBlank()) showTitleError = false
                    },
                    label = { Text("活動名稱 *") },
                    isError = showTitleError,
                    supportingText = if (showTitleError) {
                        { Text("活動名稱不得為空白", color = MaterialTheme.colorScheme.error) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = {
                            startTime = it
                            timeRangeError = null
                        },
                        label = { Text("開始時間") },
                        placeholder = { Text("09:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = {
                            endTime = it
                            timeRangeError = null
                        },
                        label = { Text("結束時間") },
                        placeholder = { Text("10:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                TimeBlockOverlapBanner(timeRangeError = timeRangeError, overlappingBlocks = overlappingBlocks)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "分類標籤：",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(quickTags) { t ->
                            FilterChip(
                                selected = tag == t,
                                onClick = { tag = t },
                                label = { Text(t, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "色彩標記：",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ColorPickerRow(
                        selectedColor = selectedColor,
                        onColorSelected = { selectedColor = it }
                    )
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("備註 (選填)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder(),
                        onClick = {
                            val cleanStart = startTime.trim().ifEmpty { "09:00" }
                            val cleanEnd = endTime.trim().ifEmpty { "10:00" }
                            when {
                                title.isBlank() -> showTitleError = true
                                !SchedulePlanningLogic.isValidTimeRange(cleanStart, cleanEnd) -> {
                                    timeRangeError = "請輸入有效 HH:mm 且結束時間須晚於開始時間"
                                }
                                else -> {
                                    onSave(
                                        TimeBlock(
                                            date = dateMillis,
                                            startTime = cleanStart,
                                            endTime = cleanEnd,
                                            title = title.trim(),
                                            description = description.trim(),
                                            tag = tag.trim().ifEmpty { "日程" },
                                            color = selectedColor
                                        )
                                    )
                                }
                            }
                        }
                    ) {
                        Text("儲存")
                    }
                }
            }
        }
    }
}

/**
 * 提醒重複週期選擇區塊（支援不重複、每天、每週、每月、每年與農曆每年預覽）
 */
@Composable
private fun ReminderRecurrenceSelector(
    selectedType: ReminderRecurrenceType,
    anchorDateMillis: Long?,
    lunarFacade: LunarCalendarFacade,
    onSelect: (ReminderRecurrenceType) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "重複週期：",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ReminderRecurrenceType.entries) { type ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = { onSelect(type) },
                    label = { Text(type.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
        if (selectedType == ReminderRecurrenceType.LUNAR_YEARLY && anchorDateMillis != null) {
            val lunarLabel = remember(anchorDateMillis) {
                ReminderRecurrenceLogic.formatLunarMonthDay(lunarFacade.getLunarDate(Date(anchorDateMillis)))
            }
            Text(
                text = "將於每年農曆「$lunarLabel」提醒（閏月若當年無則改平月，三十遇小月改廿九）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * 時間規劃起訖驗證錯誤與時段重疊警示橫幅（重疊僅提示，不強制阻擋並行行程）
 */
@Composable
private fun TimeBlockOverlapBanner(
    timeRangeError: String?,
    overlappingBlocks: List<TimeBlock>
) {
    if (timeRangeError != null) {
        Text(
            text = "❌ $timeRangeError",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.SemiBold
        )
    } else if (overlappingBlocks.isNotEmpty()) {
        val summary = overlappingBlocks.take(2).joinToString("、") {
            "${it.title}（${it.startTime}-${it.endTime}）"
        }
        val extra = if (overlappingBlocks.size > 2) " 等 ${overlappingBlocks.size} 筆" else ""
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "⚠️ 與既有行程重疊：$summary$extra（仍可儲存）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}
