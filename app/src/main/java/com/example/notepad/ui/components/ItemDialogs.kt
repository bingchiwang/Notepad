package com.example.notepad.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.RecurrenceType
import com.example.notepad.data.local.entity.RecurringTaskLogic
import com.example.notepad.data.local.entity.Subtask
import com.example.notepad.data.local.entity.SubtaskLogic
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.local.entity.ToDoDueDateLogic
import com.example.notepad.ui.testing.UiTestTags
import java.util.Calendar

/**
 * 重複任務規則選擇區塊（DRY 共用元件：供新增與編輯待辦對話框使用）
 * 支援不重複、每天、每週（選擇星期一至日）、每月（選擇每月 1..31 日）
 */
@Composable
fun RecurrenceSelectorSection(
    recurrenceType: RecurrenceType,
    dayOfWeek: Int,
    dayOfMonth: Int,
    onRecurrenceTypeChange: (RecurrenceType) -> Unit,
    onDayOfWeekChange: (Int) -> Unit,
    onDayOfMonthChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "🔁 重複規則（完成本次時自動建立下一期）：",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(RecurrenceType.entries) { option ->
                FilterChip(
                    selected = recurrenceType == option,
                    onClick = { onRecurrenceTypeChange(option) },
                    label = { Text(option.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (recurrenceType == RecurrenceType.WEEKLY) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(RecurringTaskLogic.WEEKDAY_OPTIONS) { (calDay, shortName) ->
                    FilterChip(
                        selected = dayOfWeek == calDay,
                        onClick = { onDayOfWeekChange(calDay) },
                        label = { Text("週$shortName", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        } else if (recurrenceType == RecurrenceType.MONTHLY) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "每月固定日：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        val prev = if (dayOfMonth <= 1) 31 else dayOfMonth - 1
                        onDayOfMonthChange(prev)
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("-")
                }
                Text(
                    text = "${dayOfMonth.coerceIn(1, 31)} 日",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    onClick = {
                        val next = if (dayOfMonth >= 31) 1 else dayOfMonth + 1
                        onDayOfMonthChange(next)
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("+")
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf(1, 5, 10, 15, 20, 25, 31)) { presetDay ->
                    val label = if (presetDay == 31) "月底/31日" else "${presetDay}日"
                    FilterChip(
                        selected = dayOfMonth == presetDay,
                        onClick = { onDayOfMonthChange(presetDay) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        if (recurrenceType != RecurrenceType.NONE) {
            val summary = RecurringTaskLogic.formatRuleLabel(
                recurrenceType = recurrenceType,
                dayOfWeek = dayOfWeek,
                dayOfMonth = dayOfMonth
            )
            Text(
                text = "目前設定：$summary（未設定到期日則依完成日推算下期）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

/**
 * 共用待辦子任務編輯區段（供新增與編輯待辦對話框重用，支援新增、勾選、上下排序與刪除）
 */
@Composable
private fun SubtasksEditorSection(
    subtasks: List<Subtask>,
    onSubtasksChange: (List<Subtask>) -> Unit,
    allowToggle: Boolean = false
) {
    var draftSubtaskTitle by remember { mutableStateOf("") }

    fun submitDraft() {
        val next = SubtaskLogic.addSubtask(subtasks, draftSubtaskTitle)
        if (next.size != subtasks.size) {
            onSubtasksChange(next)
            draftSubtaskTitle = ""
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "🧩 任務拆解步驟 (${subtasks.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = draftSubtaskTitle,
                onValueChange = { draftSubtaskTitle = it },
                placeholder = { Text("輸入子任務步驟（選填）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submitDraft() }),
                modifier = Modifier.weight(1f)
            )
            FilledTonalIconButton(
                onClick = { submitDraft() },
                enabled = draftSubtaskTitle.isNotBlank()
            ) {
                Icon(Icons.Default.Add, contentDescription = "新增子任務")
            }
        }

        if (subtasks.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    subtasks.forEachIndexed { index, subtask ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (allowToggle) {
                                Checkbox(
                                    checked = subtask.isCompleted,
                                    onCheckedChange = {
                                        onSubtasksChange(SubtaskLogic.toggleSubtask(subtasks, subtask.id))
                                    },
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                Text(
                                    text = "${index + 1}.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 4.dp, end = 2.dp)
                                )
                            }

                            Text(
                                text = subtask.title,
                                style = MaterialTheme.typography.bodySmall,
                                textDecoration = if (subtask.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (subtask.isCompleted) {
                                    MaterialTheme.colorScheme.outline
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f)
                            )

                            if (subtasks.size > 1) {
                                IconButton(
                                    onClick = { onSubtasksChange(SubtaskLogic.moveSubtask(subtasks, index, index - 1)) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowUp,
                                        contentDescription = "上移步驟",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onSubtasksChange(SubtaskLogic.moveSubtask(subtasks, index, index + 1)) },
                                    enabled = index < subtasks.lastIndex,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "下移步驟",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { onSubtasksChange(SubtaskLogic.removeSubtask(subtasks, subtask.id)) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "移除子任務",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 新增待辦事項共用對話框（支援規範 4.2：非空驗證、高/中/低優先級、截止日期分離管理、重複規則與子任務拆解）
 */
@Composable
fun AddToDoDialog(
    initialDueDateMillis: Long? = null,
    initialTitle: String = "",
    dialogTitle: String = "新增待做事項",
    onDismiss: () -> Unit,
    onSave: (ToDo) -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("日常") }
    var selectedColor by remember { mutableLongStateOf(PRESET_COLORS.first().colorLong) }
    var selectedPriority by remember { mutableStateOf(Priority.MEDIUM) }
    var subtasks by remember { mutableStateOf<List<Subtask>>(emptyList()) }
    var showTitleError by remember { mutableStateOf(false) }

    val defaultCal = remember(initialDueDateMillis) {
        Calendar.getInstance().apply {
            if (initialDueDateMillis != null) {
                timeInMillis = initialDueDateMillis
            } else {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
    }

    var dueDateMillis by remember(initialDueDateMillis) {
        mutableStateOf(initialDueDateMillis?.let { ToDoDueDateLogic.normalizeToMidnight(it) })
    }

    var recurrenceType by remember { mutableStateOf(RecurrenceType.NONE) }
    var recurrenceDayOfWeek by remember { mutableIntStateOf(defaultCal.get(Calendar.DAY_OF_WEEK)) }
    var recurrenceDayOfMonth by remember { mutableIntStateOf(defaultCal.get(Calendar.DAY_OF_MONTH)) }

    fun applySuggestedDate(
        rule: RecurrenceType,
        weekDay: Int,
        monthDay: Int
    ) {
        if (rule == RecurrenceType.NONE) return
        val suggestedMillis = RecurringTaskLogic.resolveInitialDueDate(
            recurrenceType = rule,
            dayOfWeek = weekDay,
            dayOfMonth = monthDay
        ) ?: return
        dueDateMillis = ToDoDueDateLogic.normalizeToMidnight(suggestedMillis)
    }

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

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (it.isNotBlank()) showTitleError = false
                    },
                    label = { Text("任務名稱 *") },
                    placeholder = { Text("例如: 準備簡報、繳費、購買日用品") },
                    isError = showTitleError,
                    supportingText = if (showTitleError) {
                        { Text("任務名稱不得為空白", color = MaterialTheme.colorScheme.error) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(UiTestTags.TODO_TITLE_INPUT)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("詳細說明 (選填)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                PrioritySelectorRow(
                    selectedPriority = selectedPriority,
                    onPrioritySelected = { selectedPriority = it }
                )

                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("分類標籤 (如 工作/日常/學習)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 截止日期快速選擇與月曆彈窗
                ToDoDueDateSection(
                    dueDateMillis = dueDateMillis,
                    onDueDateChanged = { newMillis ->
                        dueDateMillis = newMillis
                        if (newMillis != null && recurrenceType == RecurrenceType.NONE) {
                            val pickedCal = Calendar.getInstance().apply { timeInMillis = newMillis }
                            recurrenceDayOfWeek = pickedCal.get(Calendar.DAY_OF_WEEK)
                            recurrenceDayOfMonth = pickedCal.get(Calendar.DAY_OF_MONTH)
                        }
                    }
                )

                RecurrenceSelectorSection(
                    recurrenceType = recurrenceType,
                    dayOfWeek = recurrenceDayOfWeek,
                    dayOfMonth = recurrenceDayOfMonth,
                    onRecurrenceTypeChange = { newType ->
                        recurrenceType = newType
                        if (dueDateMillis == null && newType != RecurrenceType.NONE) {
                            applySuggestedDate(newType, recurrenceDayOfWeek, recurrenceDayOfMonth)
                        }
                    },
                    onDayOfWeekChange = { newWeekDay ->
                        recurrenceDayOfWeek = newWeekDay
                        if (dueDateMillis == null && recurrenceType == RecurrenceType.WEEKLY) {
                            applySuggestedDate(recurrenceType, newWeekDay, recurrenceDayOfMonth)
                        }
                    },
                    onDayOfMonthChange = { newMonthDay ->
                        recurrenceDayOfMonth = newMonthDay
                        if (dueDateMillis == null && recurrenceType == RecurrenceType.MONTHLY) {
                            applySuggestedDate(recurrenceType, recurrenceDayOfWeek, newMonthDay)
                        }
                    }
                )

                SubtasksEditorSection(
                    subtasks = subtasks,
                    onSubtasksChange = { subtasks = it },
                    allowToggle = false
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag(UiTestTags.TODO_CANCEL_BUTTON)
                    ) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        modifier = Modifier.testTag(UiTestTags.TODO_SAVE_BUTTON),
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder(),
                        onClick = {
                            if (title.isBlank()) {
                                showTitleError = true
                            } else {
                                onSave(
                                    ToDo(
                                        title = title.trim(),
                                        description = description.trim(),
                                        dueDate = dueDateMillis,
                                        tag = tag.trim().ifEmpty { "日常" },
                                        color = selectedColor,
                                        priority = selectedPriority,
                                        recurrenceType = recurrenceType,
                                        recurrenceDayOfWeek = if (recurrenceType == RecurrenceType.WEEKLY) {
                                            recurrenceDayOfWeek
                                        } else null,
                                        recurrenceDayOfMonth = if (recurrenceType == RecurrenceType.MONTHLY) {
                                            recurrenceDayOfMonth
                                        } else null,
                                        subtasks = subtasks
                                    )
                                )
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
 * 編輯既有待辦事項對話框（支援修改名稱、優先級、說明、獨立截止日期、分類標籤與色彩標記）
 */
@Composable
fun EditToDoDialog(
    toDo: ToDo,
    onDismiss: () -> Unit,
    onSave: (ToDo) -> Unit
) {
    var title by remember { mutableStateOf(toDo.title) }
    var description by remember { mutableStateOf(toDo.description) }
    var tag by remember { mutableStateOf(toDo.tag) }
    var selectedColor by remember { mutableLongStateOf(toDo.color) }
    var selectedPriority by remember { mutableStateOf(toDo.priority) }
    var subtasks by remember { mutableStateOf(toDo.subtasks) }
    var showTitleError by remember { mutableStateOf(false) }

    val initialCal = remember(toDo.dueDate) {
        Calendar.getInstance().apply {
            if (toDo.dueDate != null) {
                timeInMillis = toDo.dueDate
            }
        }
    }

    var dueDateMillis by remember(toDo.id, toDo.dueDate) {
        mutableStateOf(toDo.dueDate?.let { ToDoDueDateLogic.normalizeToMidnight(it) })
    }

    var recurrenceType by remember { mutableStateOf(toDo.recurrenceType) }
    var recurrenceDayOfWeek by remember {
        mutableIntStateOf(toDo.recurrenceDayOfWeek ?: initialCal.get(Calendar.DAY_OF_WEEK))
    }
    var recurrenceDayOfMonth by remember {
        mutableIntStateOf(toDo.recurrenceDayOfMonth ?: initialCal.get(Calendar.DAY_OF_MONTH))
    }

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
                    text = "✏️ 編輯待做事項",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (it.isNotBlank()) showTitleError = false
                    },
                    label = { Text("事項名稱 *") },
                    isError = showTitleError,
                    supportingText = if (showTitleError) {
                        { Text("任務名稱不得為空白", color = MaterialTheme.colorScheme.error) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(UiTestTags.TODO_TITLE_INPUT)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("詳細說明") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                PrioritySelectorRow(
                    selectedPriority = selectedPriority,
                    onPrioritySelected = { selectedPriority = it }
                )

                // 截止日期快速選擇與月曆彈窗（與新增待辦共用一致體驗）
                ToDoDueDateSection(
                    dueDateMillis = dueDateMillis,
                    onDueDateChanged = { newMillis ->
                        dueDateMillis = newMillis
                        if (newMillis != null && recurrenceType == RecurrenceType.NONE) {
                            val pickedCal = Calendar.getInstance().apply { timeInMillis = newMillis }
                            recurrenceDayOfWeek = pickedCal.get(Calendar.DAY_OF_WEEK)
                            recurrenceDayOfMonth = pickedCal.get(Calendar.DAY_OF_MONTH)
                        }
                    }
                )

                RecurrenceSelectorSection(
                    recurrenceType = recurrenceType,
                    dayOfWeek = recurrenceDayOfWeek,
                    dayOfMonth = recurrenceDayOfMonth,
                    onRecurrenceTypeChange = { recurrenceType = it },
                    onDayOfWeekChange = { recurrenceDayOfWeek = it },
                    onDayOfMonthChange = { recurrenceDayOfMonth = it }
                )

                SubtasksEditorSection(
                    subtasks = subtasks,
                    onSubtasksChange = { subtasks = it },
                    allowToggle = true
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag(UiTestTags.TODO_CANCEL_BUTTON)
                    ) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        modifier = Modifier.testTag(UiTestTags.TODO_SAVE_BUTTON),
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder(),
                        onClick = {
                            if (title.isBlank()) {
                                showTitleError = true
                            } else {
                                onSave(
                                    toDo.copy(
                                        title = title.trim(),
                                        description = description.trim(),
                                        dueDate = dueDateMillis,
                                        tag = tag.trim().ifEmpty { "日常" },
                                        color = selectedColor,
                                        priority = selectedPriority,
                                        recurrenceType = recurrenceType,
                                        recurrenceDayOfWeek = if (recurrenceType == RecurrenceType.WEEKLY) {
                                            recurrenceDayOfWeek
                                        } else null,
                                        recurrenceDayOfMonth = if (recurrenceType == RecurrenceType.MONTHLY) {
                                            recurrenceDayOfMonth
                                        } else null,
                                        nextOccurrenceGenerated = if (toDo.isCompleted) {
                                            toDo.nextOccurrenceGenerated
                                        } else {
                                            false
                                        },
                                        subtasks = subtasks
                                    )
                                )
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
