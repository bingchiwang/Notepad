package com.example.notepad.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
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
import com.example.notepad.data.sync.IcsCalendarExporter
import com.example.notepad.ui.components.AppButtonThemeDefaults
import com.example.notepad.ui.components.ColorPickerRow
import com.example.notepad.ui.components.DateFormatter
import com.example.notepad.ui.components.showFeedback
import com.example.notepad.ui.theme.ColorContrastUtils
import java.util.Calendar
import java.util.Locale

/**
 * 檢視模式唯讀課程詳情對話框（僅供檢視完整時段、教室與備註，如需修改須按下課表上方「編輯」鍵）
 */
@Composable
internal fun CourseDetailReadOnlyDialog(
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
                                imageVector = Icons.AutoMirrored.Filled.Notes,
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
internal fun AddSemesterDialog(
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
internal fun RenameSemesterDialog(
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
internal fun EditTimetablePeriodDialog(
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
internal fun EditTimetableCourseDialog(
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

                        // 星期切換列（5 天或含週末 7 天，顯示各日已選節數）
                        val visibleDayCount = timetableState.dayCount
                        val useCompactLabels = visibleDayCount >= TimetableLogic.MAX_DAY_COUNT
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(if (useCompactLabels) 3.dp else 4.dp)
                        ) {
                            for (day in 1..visibleDayCount) {
                                val isCurrentDay = activeDay == day
                                val daySelectedCount = selectedSlots.count { it.dayOfWeek == day }
                                val dayLabel = when {
                                    daySelectedCount > 0 && useCompactLabels ->
                                        "${TimetableLogic.ALL_DAY_SINGLE_CHAR_LABELS[day - 1]}$daySelectedCount"
                                    daySelectedCount > 0 ->
                                        "${TimetableLogic.ALL_DAY_SINGLE_CHAR_LABELS[day - 1]}($daySelectedCount)"
                                    useCompactLabels ->
                                        TimetableLogic.ALL_DAY_SINGLE_CHAR_LABELS[day - 1]
                                    else ->
                                        TimetableLogic.ALL_DAY_SHORT_LABELS[day - 1]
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

/**
 * 匯出 `.ics` 課表前之起始日（開學日）與重複週數（1..52）自訂對話框
 */
@Composable
internal fun ExportTimetableIcsDialog(
    semester: TimetableSemester,
    eventCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (startDateMillis: Long, weekCount: Int) -> Unit
) {
    val context = LocalContext.current
    val todayMillis = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val nextMondayMillis = remember(todayMillis) {
        Calendar.getInstance().apply {
            timeInMillis = todayMillis
            do {
                add(Calendar.DAY_OF_YEAR, 1)
            } while (get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY)
        }.timeInMillis
    }

    var startDateMillis by remember(semester.id) { mutableLongStateOf(todayMillis) }
    var weekCount by remember(semester.id) { mutableIntStateOf(IcsCalendarExporter.DEFAULT_WEEK_COUNT) }
    val endDateMillis = remember(startDateMillis, weekCount) {
        Calendar.getInstance().apply {
            timeInMillis = startDateMillis
            add(Calendar.DAY_OF_YEAR, (weekCount * 7) - 1)
        }.timeInMillis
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
                    text = "匯出課表 (.ics)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "學期「${semester.name}」將匯出 $eventCount 筆每週行程（同日連堂已自動合併，各課會對齊至起始日當天或之後的首個對應星期）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "起始日（開學基準日）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = startDateMillis == todayMillis,
                        onClick = { startDateMillis = todayMillis },
                        label = { Text("今天", style = MaterialTheme.typography.labelSmall) }
                    )
                    FilterChip(
                        selected = startDateMillis == nextMondayMillis,
                        onClick = { startDateMillis = nextMondayMillis },
                        label = { Text("下週一", style = MaterialTheme.typography.labelSmall) }
                    )
                    OutlinedButton(
                        onClick = {
                            val cal = Calendar.getInstance().apply { timeInMillis = startDateMillis }
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    startDateMillis = Calendar.getInstance().apply {
                                        clear()
                                        set(y, m, d)
                                    }.timeInMillis
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = DateFormatter.formatDate(startDateMillis),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = "重複週數（${IcsCalendarExporter.MIN_WEEK_COUNT}～${IcsCalendarExporter.MAX_WEEK_COUNT} 週）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(8, 16, 18, 20).forEach { preset ->
                        FilterChip(
                            selected = weekCount == preset,
                            onClick = { weekCount = preset },
                            label = {
                                Text(
                                    text = "${preset}週",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedIconButton(
                        onClick = {
                            weekCount = (weekCount - 1).coerceAtLeast(IcsCalendarExporter.MIN_WEEK_COUNT)
                        },
                        enabled = weekCount > IcsCalendarExporter.MIN_WEEK_COUNT,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "減少一週", modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "$weekCount 週",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    OutlinedIconButton(
                        onClick = {
                            weekCount = (weekCount + 1).coerceAtMost(IcsCalendarExporter.MAX_WEEK_COUNT)
                        },
                        enabled = weekCount < IcsCalendarExporter.MAX_WEEK_COUNT,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "增加一週", modifier = Modifier.size(16.dp))
                    }
                }

                Text(
                    text = "預估涵蓋：${DateFormatter.formatDate(startDateMillis)} ～ ${DateFormatter.formatDate(endDateMillis)}（共 $weekCount 週）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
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
                        onClick = { onConfirm(startDateMillis, weekCount) },
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder()
                    ) {
                        Text("選擇儲存位置")
                    }
                }
            }
        }
    }
}
