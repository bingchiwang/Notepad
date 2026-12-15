package com.example.notepad.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.notepad.data.local.entity.DueDateRelativeSeverity
import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.RecurrenceType
import com.example.notepad.data.local.entity.RecurringTaskLogic
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.Subtask
import com.example.notepad.data.local.entity.SubtaskLogic
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.local.entity.ToDoDueDateLogic
import com.example.notepad.ui.theme.CalendarThemeResolver
import com.example.notepad.ui.theme.LocalPersonalizationSettings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * 自訂月曆選擇器之年／月快速切換導覽標題列（支援上/下一年、上/下一月與一鍵返回本月）
 */
@Composable
fun MonthNavigatorHeader(
    year: Int,
    month: Int,
    onPrevYear: () -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onNextYear: () -> Unit,
    onTodayClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevYear, modifier = Modifier.size(36.dp)) {
                Text("«", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            IconButton(onClick = onPrevMonth, modifier = Modifier.size(36.dp)) {
                Text("‹", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "${year}年 ${month}月",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            AssistChip(
                onClick = onTodayClick,
                label = { Text("本月", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.height(28.dp)
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onNextMonth, modifier = Modifier.size(36.dp)) {
                Text("›", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            IconButton(onClick = onNextYear, modifier = Modifier.size(36.dp)) {
                Text("»", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }
    }
}

/**
 * 7 欄式月曆網格選擇元件（支援單日或多日彈性點選，並同步套用使用者自訂月曆樣式與高對比文字保護）
 */
@Composable
fun MonthCalendarGrid(
    viewYear: Int,
    viewMonth: Int, // 1..12
    selectedDatesMillis: Set<Long>,
    onDateToggled: (Long) -> Unit,
    modifier: Modifier = Modifier,
    cellHeight: Dp = 34.dp
) {
    val weekdays = listOf("日", "一", "二", "三", "四", "五", "六")

    val cal = remember(viewYear, viewMonth) {
        Calendar.getInstance().apply {
            set(viewYear, viewMonth - 1, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun, 2=Mon...
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val offset = firstDayOfWeek - 1 // 0..6

    val todayCal = remember { Calendar.getInstance() }
    val isTodayMonth = (todayCal.get(Calendar.YEAR) == viewYear && (todayCal.get(Calendar.MONTH) + 1) == viewMonth)
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)

    val personalization = LocalPersonalizationSettings.current
    val useDarkTheme = personalization.themeMode.shouldUseDarkTheme(isSystemInDarkTheme())
    val activeScheme = MaterialTheme.colorScheme
    val calendarPalette = remember(
        personalization.calendarStyle,
        personalization.calendarAccentColorLong,
        useDarkTheme,
        activeScheme
    ) {
        CalendarThemeResolver.resolvePalette(
            style = personalization.calendarStyle,
            customAccentColorLong = personalization.calendarAccentColorLong,
            darkTheme = useDarkTheme,
            themeColorScheme = activeScheme
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(calendarPalette.cardBgColor)
            .then(
                calendarPalette.cardBorderColor?.let {
                    Modifier.border(1.dp, it, RoundedCornerShape(12.dp))
                } ?: Modifier
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Weekday header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            weekdays.forEachIndexed { index, name ->
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = when (index) {
                        0 -> calendarPalette.sundayHeaderColor
                        6 -> calendarPalette.saturdayHeaderColor
                        else -> calendarPalette.weekdayHeaderColor
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 2.dp),
            thickness = 0.5.dp,
            color = calendarPalette.gridBorderColor
        )

        val totalCells = offset + daysInMonth
        val numRows = (totalCells + 6) / 7

        for (row in 0 until numRows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                for (col in 0 until 7) {
                    val cellIndex = row * 7 + col
                    val dayNum = cellIndex - offset + 1
                    if (dayNum in 1..daysInMonth) {
                        val dayMillis = remember(viewYear, viewMonth, dayNum) {
                            Calendar.getInstance().apply {
                                set(viewYear, viewMonth - 1, dayNum, 0, 0, 0)
                                set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                        }
                        val isSelected = selectedDatesMillis.contains(dayMillis)
                        val isToday = isTodayMonth && (dayNum == todayDay)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(cellHeight)
                                .padding(2.dp)
                                .clip(calendarPalette.cellShape)
                                .background(
                                    when {
                                        isSelected -> calendarPalette.selectedBgColor
                                        isToday -> calendarPalette.todayBgColor
                                        else -> Color.Transparent
                                    }
                                )
                                .then(
                                    if (isToday && !isSelected) {
                                        Modifier.border(1.dp, calendarPalette.todayBorderColor, calendarPalette.cellShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { onDateToggled(dayMillis) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$dayNum",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                color = calendarPalette.resolveDayNumberColor(
                                    isSelected = isSelected,
                                    dayOfWeekIndex = col
                                )
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * 依據年份與月份安全限制日數（避免跨月或跨閏年產生無效日期）
 */
private fun clampDay(year: Int, month: Int, day: Int): Int {
    val maxDays = Calendar.getInstance().apply {
        set(year, month - 1, 1)
    }.getActualMaximum(Calendar.DAY_OF_MONTH)
    return day.coerceIn(1, maxDays)
}

/**
 * 共用的年／月／日與可展開月曆調整區段（遵守 DRY 原則）
 */
@Composable
private fun SingleDatePickerSection(
    year: Int,
    month: Int,
    day: Int,
    showCalendarPicker: Boolean,
    onToggleCalendarPicker: () -> Unit,
    onDateChanged: (newYear: Int, newMonth: Int, newDay: Int) -> Unit
) {
    val todayCal = remember { Calendar.getInstance() }

    if (showCalendarPicker) {
        MonthNavigatorHeader(
            year = year,
            month = month,
            onPrevYear = {
                val newYear = year - 1
                onDateChanged(newYear, month, clampDay(newYear, month, day))
            },
            onPrevMonth = {
                val (newYear, newMonth) = if (month == 1) year - 1 to 12 else year to month - 1
                onDateChanged(newYear, newMonth, clampDay(newYear, newMonth, day))
            },
            onNextMonth = {
                val (newYear, newMonth) = if (month == 12) year + 1 to 1 else year to month + 1
                onDateChanged(newYear, newMonth, clampDay(newYear, newMonth, day))
            },
            onNextYear = {
                val newYear = year + 1
                onDateChanged(newYear, month, clampDay(newYear, month, day))
            },
            onTodayClick = {
                onDateChanged(
                    todayCal.get(Calendar.YEAR),
                    todayCal.get(Calendar.MONTH) + 1,
                    todayCal.get(Calendar.DAY_OF_MONTH)
                )
            }
        )

        val currentSelectedMillis = remember(year, month, day) {
            Calendar.getInstance().apply {
                set(year, month - 1, day, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        MonthCalendarGrid(
            viewYear = year,
            viewMonth = month,
            selectedDatesMillis = setOf(currentSelectedMillis),
            onDateToggled = { clickedMillis ->
                val cal = Calendar.getInstance().apply { timeInMillis = clickedMillis }
                onDateChanged(
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH)
                )
            }
        )
    }

    // 年 / 月 / 日 步進調整列
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 年
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("年：", style = MaterialTheme.typography.labelSmall)
            IconButton(onClick = {
                val newYear = year - 1
                onDateChanged(newYear, month, clampDay(newYear, month, day))
            }, modifier = Modifier.size(28.dp)) {
                Text("-", fontWeight = FontWeight.Bold)
            }
            Text("$year", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            IconButton(onClick = {
                val newYear = year + 1
                onDateChanged(newYear, month, clampDay(newYear, month, day))
            }, modifier = Modifier.size(28.dp)) {
                Text("+", fontWeight = FontWeight.Bold)
            }
        }

        // 月
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("月：", style = MaterialTheme.typography.labelSmall)
            IconButton(onClick = {
                val (newYear, newMonth) = if (month == 1) year - 1 to 12 else year to month - 1
                onDateChanged(newYear, newMonth, clampDay(newYear, newMonth, day))
            }, modifier = Modifier.size(28.dp)) {
                Text("-", fontWeight = FontWeight.Bold)
            }
            Text(DateFormatter.formatTwoDigits(month), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            IconButton(onClick = {
                val (newYear, newMonth) = if (month == 12) year + 1 to 1 else year to month + 1
                onDateChanged(newYear, newMonth, clampDay(newYear, newMonth, day))
            }, modifier = Modifier.size(28.dp)) {
                Text("+", fontWeight = FontWeight.Bold)
            }
        }

        // 日
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("日：", style = MaterialTheme.typography.labelSmall)
            IconButton(onClick = {
                val cal = Calendar.getInstance().apply {
                    set(year, month - 1, day)
                    add(Calendar.DAY_OF_MONTH, -1)
                }
                onDateChanged(
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH)
                )
            }, modifier = Modifier.size(28.dp)) {
                Text("-", fontWeight = FontWeight.Bold)
            }
            Text(DateFormatter.formatTwoDigits(day), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            IconButton(onClick = {
                val cal = Calendar.getInstance().apply {
                    set(year, month - 1, day)
                    add(Calendar.DAY_OF_MONTH, 1)
                }
                onDateChanged(
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH)
                )
            }, modifier = Modifier.size(28.dp)) {
                Text("+", fontWeight = FontWeight.Bold)
            }
        }
    }

    TextButton(
        onClick = onToggleCalendarPicker,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
    ) {
        Text(
            if (showCalendarPicker) "收起月曆" else "展開月曆選擇",
            style = MaterialTheme.typography.labelSmall
        )
    }
}

/**
 * 共用的待辦事項截止日期選擇區段（供新增與編輯待辦對話框共用，遵循 DRY 與最少點擊原則）
 *
 * - 頂部為可點擊日期摘要卡：顯示含星期之完整日期、相對倒數／明日警示／逾期狀態與一鍵清除鈕
 * - 下方為自動去重之快捷日期標籤列（今天／明天／後天／本週六／下週一／7 天後／自訂日期），正確高亮已選狀態且再點可取消
 * - 點擊日期卡或「自訂日期」開啟獨立寬敞月曆選擇彈窗，免於在狹窄對話框內反覆點按年／月／日加減鈕
 */
@Composable
private fun ToDoDueDateSection(
    dueDateMillis: Long?,
    onDueDateChanged: (Long?) -> Unit
) {
    val todayMillis = remember { ToDoDueDateLogic.normalizeToMidnight(System.currentTimeMillis()) }
    val normalizedSelected = remember(dueDateMillis) {
        dueDateMillis?.let { ToDoDueDateLogic.normalizeToMidnight(it) }
    }
    val availablePresets = remember(todayMillis) {
        ToDoDueDateLogic.buildAvailablePresets(todayMillis)
    }
    val matchingPreset = remember(normalizedSelected, availablePresets) {
        ToDoDueDateLogic.findMatchingPreset(normalizedSelected, availablePresets)
    }
    val relativeStatus = remember(normalizedSelected, todayMillis) {
        normalizedSelected?.let { ToDoDueDateLogic.formatRelativeStatus(it, todayMillis) }
    }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    val accentColor = when (relativeStatus?.severity) {
        DueDateRelativeSeverity.OVERDUE -> MaterialTheme.colorScheme.error
        DueDateRelativeSeverity.TOMORROW -> MaterialTheme.colorScheme.tertiary
        DueDateRelativeSeverity.TODAY,
        DueDateRelativeSeverity.UPCOMING -> MaterialTheme.colorScheme.primary
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val cardContainerColor = if (normalizedSelected != null) {
        accentColor.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    }
    val cardBorderColor = if (normalizedSelected != null) {
        accentColor.copy(alpha = 0.48f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "📅 截止日期",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "與提醒時間獨立",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 可點擊日期摘要卡
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { showDatePickerDialog = true },
            shape = RoundedCornerShape(12.dp),
            color = cardContainerColor,
            border = BorderStroke(1.dp, cardBorderColor)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    if (normalizedSelected != null) {
                        Text(
                            text = ToDoDueDateLogic.formatDueDateWithWeekday(normalizedSelected),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        relativeStatus?.let { status ->
                            Text(
                                text = status.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor
                            )
                        }
                    } else {
                        Text(
                            text = "不設到期日",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "點此開啟月曆或使用下方快捷選項",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                if (normalizedSelected != null) {
                    IconButton(
                        onClick = { onDueDateChanged(null) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "清除到期日",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "選擇日期",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // 自動去重之快捷日期標籤列（含「自訂日期」入口）
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(availablePresets, key = { it.preset.name }) { option ->
                val isSelected = normalizedSelected == option.dateMillis
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (isSelected) {
                            onDueDateChanged(null)
                        } else {
                            onDueDateChanged(option.dateMillis)
                        }
                    },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else null,
                    label = {
                        Text(
                            text = option.chipText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
            item(key = "custom_date_picker") {
                val isCustomSelected = normalizedSelected != null && matchingPreset == null
                FilterChip(
                    selected = isCustomSelected,
                    onClick = { showDatePickerDialog = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (isCustomSelected) {
                                "自訂 ${ToDoDueDateLogic.formatShortMonthDay(normalizedSelected!!)}"
                            } else {
                                "自訂日期"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCustomSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }
    }

    if (showDatePickerDialog) {
        ToDoDatePickerDialog(
            selectedDateMillis = normalizedSelected,
            onDateSelected = { pickedMillis ->
                onDueDateChanged(pickedMillis?.let { ToDoDueDateLogic.normalizeToMidnight(it) })
                showDatePickerDialog = false
            },
            onDismiss = { showDatePickerDialog = false }
        )
    }
}

/**
 * 獨立寬敞的待辦截止日期月曆選擇彈窗
 *
 * - 瀏覽月份與已選日期狀態分離（切換上下月不會誤改原已選日期）
 * - 支援左右滑動換月、點擊「YYYY年 M月」展開 3×4 月份與年份快速跳轉
 * - 沿用使用者個人化 `CalendarStyle` 與高對比配色，點選日期格立即套用並關閉
 */
@Composable
private fun ToDoDatePickerDialog(
    selectedDateMillis: Long?,
    onDateSelected: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val todayCal = remember { Calendar.getInstance() }
    val todayYear = todayCal.get(Calendar.YEAR)
    val todayMonth = todayCal.get(Calendar.MONTH) + 1
    val todayMillis = remember { ToDoDueDateLogic.normalizeToMidnight(todayCal.timeInMillis) }

    val initialViewCal = remember(selectedDateMillis) {
        Calendar.getInstance().apply {
            timeInMillis = selectedDateMillis ?: todayMillis
        }
    }
    var viewYear by remember(selectedDateMillis) { mutableIntStateOf(initialViewCal.get(Calendar.YEAR)) }
    var viewMonth by remember(selectedDateMillis) { mutableIntStateOf(initialViewCal.get(Calendar.MONTH) + 1) }
    var isPickingYearMonth by remember { mutableStateOf(false) }

    val shiftMonth by rememberUpdatedState<(Int) -> Unit> { delta ->
        val (nextYear, nextMonth) = ToDoDueDateLogic.shiftYearMonth(viewYear, viewMonth, delta)
        viewYear = nextYear
        viewMonth = nextMonth
    }
    val swipeThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    var accumulatedDragX by remember { mutableFloatStateOf(0f) }
    var hasSwipedInGesture by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 頂部標題與目前選取日期摘要
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "選擇截止日期",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = selectedDateMillis?.let {
                                ToDoDueDateLogic.formatDueDateWithWeekday(it)
                            } ?: "尚未設定到期日",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (viewYear != todayYear || viewMonth != todayMonth || isPickingYearMonth) {
                        TextButton(
                            onClick = {
                                viewYear = todayYear
                                viewMonth = todayMonth
                                isPickingYearMonth = false
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("回本月", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // 年／月導覽列（點擊年月可切換快速跳轉面板）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { shiftMonth(if (isPickingYearMonth) -12 else -1) },
                        enabled = !(viewYear == ToDoDueDateLogic.MIN_SELECTABLE_YEAR && (isPickingYearMonth || viewMonth == 1)),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = if (isPickingYearMonth) "上一年" else "上一個月"
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { isPickingYearMonth = !isPickingYearMonth },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isPickingYearMonth) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${viewYear}年 ${viewMonth}月",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isPickingYearMonth) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Icon(
                                imageVector = if (isPickingYearMonth) {
                                    Icons.Default.ArrowDropUp
                                } else {
                                    Icons.Default.ArrowDropDown
                                },
                                contentDescription = "切換年份與月份",
                                tint = if (isPickingYearMonth) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { shiftMonth(if (isPickingYearMonth) 12 else 1) },
                        enabled = !(viewYear == ToDoDueDateLogic.MAX_SELECTABLE_YEAR && (isPickingYearMonth || viewMonth == 12)),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = if (isPickingYearMonth) "下一年" else "下一個月"
                        )
                    }
                }

                if (isPickingYearMonth) {
                    // 快速年份列 + 3×4 月份網格
                    val quickYears = remember(viewYear) {
                        val start = (viewYear - 1).coerceIn(
                            ToDoDueDateLogic.MIN_SELECTABLE_YEAR,
                            ToDoDueDateLogic.MAX_SELECTABLE_YEAR - 3
                        )
                        (start..(start + 3)).toList()
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickYears.forEach { candidateYear ->
                            val isCurrentYear = candidateYear == viewYear
                            FilterChip(
                                selected = isCurrentYear,
                                onClick = { viewYear = candidateYear },
                                label = {
                                    Text(
                                        text = "$candidateYear",
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isCurrentYear) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (row in 0 until 4) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (col in 1..3) {
                                    val candidateMonth = row * 3 + col
                                    val isCurrentMonth = candidateMonth == viewMonth
                                    val isTodayThisMonth = viewYear == todayYear && candidateMonth == todayMonth
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                viewMonth = candidateMonth
                                                isPickingYearMonth = false
                                            },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCurrentMonth) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        },
                                        border = if (isTodayThisMonth && !isCurrentMonth) {
                                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                        } else null
                                    ) {
                                        Text(
                                            text = "${candidateMonth}月",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isCurrentMonth || isTodayThisMonth) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Medium
                                            },
                                            color = if (isCurrentMonth) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // 寬敞 7 欄月曆網格（支援左右滑動換月，點選日期立即套用）
                    MonthCalendarGrid(
                        viewYear = viewYear,
                        viewMonth = viewMonth,
                        selectedDatesMillis = selectedDateMillis?.let { setOf(it) } ?: emptySet(),
                        onDateToggled = { clickedMillis -> onDateSelected(clickedMillis) },
                        cellHeight = 40.dp,
                        modifier = Modifier.pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    accumulatedDragX = 0f
                                    hasSwipedInGesture = false
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    accumulatedDragX += dragAmount
                                    if (!hasSwipedInGesture && abs(accumulatedDragX) >= swipeThresholdPx) {
                                        hasSwipedInGesture = true
                                        if (accumulatedDragX < 0f) shiftMonth(1) else shiftMonth(-1)
                                    }
                                },
                                onDragEnd = {
                                    accumulatedDragX = 0f
                                    hasSwipedInGesture = false
                                },
                                onDragCancel = {
                                    accumulatedDragX = 0f
                                    hasSwipedInGesture = false
                                }
                            )
                        }
                    )
                    Text(
                        text = "點選日期立即套用 · 左右滑動可切換月份",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 底部快捷動作列
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedDateMillis != null) {
                        TextButton(
                            onClick = { onDateSelected(null) },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("清除日期")
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onDateSelected(todayMillis) }) {
                            Text("選今天")
                        }
                        TextButton(onClick = onDismiss) {
                            Text("取消")
                        }
                    }
                }
            }
        }
    }
}

/**
 * 共用的時／分步進調整列（遵守 DRY 原則）
 */
@Composable
private fun HourMinuteStepperRow(
    hour: Int,
    minute: Int,
    onHourChanged: (Int) -> Unit,
    onMinuteChanged: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("時：", style = MaterialTheme.typography.bodyMedium)
            IconButton(onClick = { onHourChanged(if (hour > 0) hour - 1 else 23) }) {
                Text("-", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            Text(
                DateFormatter.formatTwoDigits(hour),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            IconButton(onClick = { onHourChanged(if (hour < 23) hour + 1 else 0) }) {
                Text("+", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("分：", style = MaterialTheme.typography.bodyMedium)
            IconButton(onClick = { onMinuteChanged(if (minute >= 5) minute - 5 else 55) }) {
                Text("-", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            Text(
                DateFormatter.formatTwoDigits(minute),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            IconButton(onClick = { onMinuteChanged(if (minute <= 50) minute + 5 else 0) }) {
                Text("+", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
        }
    }
}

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
                    modifier = Modifier.fillMaxWidth()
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
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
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
                                Reminder(
                                    title = title.trim(),
                                    message = message.trim(),
                                    triggerAt = triggerAt,
                                    tag = tag.trim().ifEmpty { "提醒" },
                                    color = selectedColor,
                                    linkedToDoId = selectedLinkedToDoId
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
                            onSave(
                                reminder.copy(
                                    title = title.trim(),
                                    message = message.trim(),
                                    triggerAt = triggerCal.timeInMillis,
                                    tag = tag.trim().ifEmpty { "提醒" },
                                    color = selectedColor,
                                    isFired = false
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
                    modifier = Modifier.fillMaxWidth()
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
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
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

/**
 * 編輯每日時間規劃區塊對話框（支援修改活動名稱、起訖時間、標籤、色彩與備註）
 */
@Composable
fun EditTimeBlockDialog(
    timeBlock: TimeBlock,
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
                        onValueChange = { startTime = it },
                        label = { Text("開始時間") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it },
                        label = { Text("結束時間") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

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
                            if (title.isBlank()) {
                                showTitleError = true
                            } else {
                                onSave(
                                    timeBlock.copy(
                                        title = title.trim(),
                                        startTime = startTime.trim(),
                                        endTime = endTime.trim(),
                                        description = description.trim(),
                                        tag = tag.trim().ifEmpty { "工作" },
                                        color = selectedColor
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

/**
 * 新增每日時間規劃區塊共用對話框（供時間規劃表與記事一鍵排程使用，遵循 DRY 原則）
 */
@Composable
fun AddTimeBlockDialog(
    dateMillis: Long,
    initialTitle: String = "",
    dialogTitle: String = "安排每日時間區塊",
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
                        onValueChange = { startTime = it },
                        label = { Text("開始時間") },
                        placeholder = { Text("09:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it },
                        label = { Text("結束時間") },
                        placeholder = { Text("10:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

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
                            if (title.isBlank()) {
                                showTitleError = true
                            } else {
                                onSave(
                                    TimeBlock(
                                        date = dateMillis,
                                        startTime = startTime.trim().ifEmpty { "09:00" },
                                        endTime = endTime.trim().ifEmpty { "10:00" },
                                        title = title.trim(),
                                        description = description.trim(),
                                        tag = tag.trim().ifEmpty { "日程" },
                                        color = selectedColor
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
