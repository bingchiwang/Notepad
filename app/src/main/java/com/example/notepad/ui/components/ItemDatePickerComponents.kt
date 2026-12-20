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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.notepad.data.local.entity.DueDateRelativeSeverity
import com.example.notepad.data.local.entity.ToDoDueDateLogic
import com.example.notepad.ui.testing.UiTestTags
import com.example.notepad.ui.theme.AppRadii
import com.example.notepad.ui.theme.CalendarThemeResolver
import com.example.notepad.ui.theme.LocalPersonalizationSettings
import java.util.Calendar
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
internal fun SingleDatePickerSection(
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
internal fun ToDoDueDateSection(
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
                .testTag(UiTestTags.TODO_DUE_DATE_CARD)
                .semantics {
                    stateDescription = normalizedSelected?.let {
                        ToDoDueDateLogic.formatDueDateWithWeekday(it)
                    } ?: "尚未設定到期日"
                }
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
                val customSelectedMillis = normalizedSelected?.takeIf { matchingPreset == null }
                val isCustomSelected = customSelectedMillis != null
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
                            text = if (customSelectedMillis != null) {
                                "自訂 ${ToDoDueDateLogic.formatShortMonthDay(customSelectedMillis)}"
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
 * - 沿用使用者個人化 `CalendarStyle` 與高對比配色；點選日期格先更新暫存選取並即時預覽，須按下「確定」鍵才確認套用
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
    var pendingDateMillis by rememberSaveable(selectedDateMillis) {
        mutableStateOf(selectedDateMillis?.let { ToDoDueDateLogic.normalizeToMidnight(it) })
    }
    var viewYear by rememberSaveable(selectedDateMillis) { mutableIntStateOf(initialViewCal.get(Calendar.YEAR)) }
    var viewMonth by rememberSaveable(selectedDateMillis) { mutableIntStateOf(initialViewCal.get(Calendar.MONTH) + 1) }
    var isPickingYearMonth by rememberSaveable { mutableStateOf(false) }

    val shiftMonth by rememberUpdatedState<(Int) -> Unit> { delta ->
        val (nextYear, nextMonth) = ToDoDueDateLogic.shiftYearMonth(viewYear, viewMonth, delta)
        viewYear = nextYear
        viewMonth = nextMonth
    }
    val swipeThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    var accumulatedDragX by remember { mutableFloatStateOf(0f) }
    var hasSwipedInGesture by remember { mutableStateOf(false) }
    val canConfirm = pendingDateMillis != null || selectedDateMillis != null

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(AppRadii.dialog),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 頂部標題與目前暫存選取日期摘要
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
                            text = pendingDateMillis?.let {
                                ToDoDueDateLogic.formatDueDateWithWeekday(it)
                            } ?: "尚未設定到期日",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .testTag(UiTestTags.TODO_DATE_PICKER_PREVIEW)
                                .semantics { heading() }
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
                    // 寬敞 7 欄月曆網格（支援左右滑動換月，點選日期先更新暫存並須按「確定」套用）
                    MonthCalendarGrid(
                        viewYear = viewYear,
                        viewMonth = viewMonth,
                        selectedDatesMillis = pendingDateMillis?.let { setOf(it) } ?: emptySet(),
                        onDateToggled = { clickedMillis ->
                            pendingDateMillis = ToDoDueDateLogic.normalizeToMidnight(clickedMillis)
                        },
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
                        text = "左右滑動可切換月份 · 選好後按「確定」套用",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 快捷選取列（僅更新暫存選取，仍須按下「確定」套用）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            pendingDateMillis = todayMillis
                            viewYear = todayYear
                            viewMonth = todayMonth
                            isPickingYearMonth = false
                        },
                        modifier = Modifier.testTag(UiTestTags.TODO_DATE_PICKER_TODAY_BUTTON),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("選今天")
                    }
                    if (pendingDateMillis != null) {
                        TextButton(
                            onClick = { pendingDateMillis = null },
                            modifier = Modifier.testTag(UiTestTags.TODO_DATE_PICKER_CLEAR_BUTTON),
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("清除日期")
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )

                // 底部確認列：取消 / 確定
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag(UiTestTags.TODO_DATE_PICKER_CANCEL_BUTTON)
                    ) {
                        Text("取消")
                    }
                    Button(
                        onClick = { onDateSelected(pendingDateMillis) },
                        enabled = canConfirm,
                        modifier = Modifier.testTag(UiTestTags.TODO_DATE_PICKER_CONFIRM_BUTTON),
                        shape = RoundedCornerShape(AppRadii.control),
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder()
                    ) {
                        Text("確定")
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
internal fun HourMinuteStepperRow(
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
