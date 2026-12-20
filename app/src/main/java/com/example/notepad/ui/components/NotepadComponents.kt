package com.example.notepad.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.Subtask
import com.example.notepad.data.local.entity.SubtaskLogic
import com.example.notepad.reminder.SnoozeOption
import com.example.notepad.ui.theme.AppRadii
import com.example.notepad.ui.theme.ColorContrastUtils
import com.example.notepad.ui.theme.LocalCustomButtonColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PresetColorItem(val name: String, val color: Color, val colorLong: Long)

val PRESET_COLORS = listOf(
    PresetColorItem("經典藍", Color(0xFF2196F3), 0xFF2196F3L),
    PresetColorItem("森林綠", Color(0xFF4CAF50), 0xFF4CAF50L),
    PresetColorItem("琥珀橙", Color(0xFFFF9800), 0xFFFF9800L),
    PresetColorItem("珊瑚紅", Color(0xFFF44336), 0xFFF44336L),
    PresetColorItem("典雅紫", Color(0xFF9C27B0), 0xFF9C27B0L),
    PresetColorItem("蒂芬妮", Color(0xFF009688), 0xFF009688L),
    PresetColorItem("明亮黃", Color(0xFFFFEB3B), 0xFFFFEB3BL),
    PresetColorItem("質感灰", Color(0xFF607D8B), 0xFF607D8BL)
)

/**
 * 預設 8 色圓點選擇列元件（選取勾勾圖示自動依據背景明度切換深淺對比色）
 */
@Composable
fun ColorPickerRow(
    selectedColor: Long,
    onColorSelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(PRESET_COLORS) { item ->
            val isSelected = item.colorLong == selectedColor
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(item.color)
                    .clickable { onColorSelected(item.colorLong) }
                    .then(
                        if (isSelected) {
                            Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    val iconColor = ColorContrastUtils.bestOnBackgroundColor(item.color)
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "已選取",
                        tint = iconColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * 色彩分類標籤元件（依據背景色彩相對明度自動計算高對比文字顏色，防止文字與底色重色）
 */
@Composable
fun ColorTag(
    text: String,
    tagColor: Color,
    modifier: Modifier = Modifier
) {
    val textColor = ColorContrastUtils.bestOnBackgroundColor(tagColor)

    Box(
        modifier = modifier
            .background(color = tagColor, shape = RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * 待辦事項優先級徽章（規範 4.2：高、中、低，具備深淺背景自動對比修正）
 */
@Composable
fun PriorityBadge(
    priority: Priority,
    modifier: Modifier = Modifier
) {
    val badgeColor = Color(priority.colorLong)
    val effectiveBg = badgeColor.copy(alpha = 0.16f).compositeOver(MaterialTheme.colorScheme.surface)
    val readableInk = ColorContrastUtils.ensureReadableAccentOnSurface(badgeColor, effectiveBg)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = badgeColor.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(readableInk)
            )
            Text(
                text = "優先級：${priority.label}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = readableInk
            )
        }
    }
}

/**
 * 待辦事項優先級選擇列（高、中、低），供新增與編輯對話框共用（遵守 DRY 原則）
 */
@Composable
fun PrioritySelectorRow(
    selectedPriority: Priority,
    onPrioritySelected: (Priority) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "優先級：",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Priority.entries.forEach { priority ->
                val isSelected = selectedPriority == priority
                val accentColor = Color(priority.colorLong)
                FilterChip(
                    selected = isSelected,
                    onClick = { onPrioritySelected(priority) },
                    modifier = Modifier.weight(1f),
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                    },
                    label = {
                        Text(
                            text = priority.label,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
            }
        }
    }
}

/**
 * 呼吸燈動態虛線邊框修飾符（用於明日到期之未完成待辦事項視覺警示）
 */
fun Modifier.breathingDashedBorder(
    color: Color = Color(0xFFFF5722),
    cornerRadius: Float = 16f,
    strokeWidth: Float = 3f
): Modifier = composed {
    val infiniteTransition = rememberInfiniteTransition(label = "breathing_dashed_border")
    
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 20f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    this.drawBehind {
        val stroke = Stroke(
            width = strokeWidth.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(8f.dp.toPx(), 8f.dp.toPx()), 
                phase = phase.dp.toPx()
            )
        )
        drawRoundRect(
            color = color.copy(alpha = alpha),
            style = stroke,
            cornerRadius = CornerRadius(cornerRadius.dp.toPx(), cornerRadius.dp.toPx())
        )
    }
}

/**
 * 上下彈跳動態警示徽章元件（顯示「⚠️ 明日到期！」提醒）
 */
@Composable
fun BouncingBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "bouncing_badge")
    val bounceOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -8f,
        animationSpec = infiniteRepeatable(
            animation = tween(400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bounce"
    )

    Surface(
        modifier = modifier.offset { 
            IntOffset(x = 0, y = bounceOffset.dp.roundToPx()) 
        },
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.error,
        contentColor = MaterialTheme.colorScheme.onError,
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Alert",
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * 待辦事項卡片元件（整合優先級徽章、子任務進度條與可展開勾選清單、明日到期呼吸燈警示與編輯／刪除操作）
 */
@Composable
fun DeadlineAlertCard(
    title: String,
    description: String,
    tag: String,
    tagColor: Color,
    isDueTomorrow: Boolean,
    modifier: Modifier = Modifier,
    priority: Priority? = null,
    isCompleted: Boolean = false,
    dueDateText: String? = null,
    recurrenceText: String? = null,
    subtasks: List<Subtask> = emptyList(),
    onToggleSubtask: ((String) -> Unit)? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val showImminentAlert = isDueTomorrow && !isCompleted
    var subtasksExpanded by remember { mutableStateOf(false) }
    val accentRailColor = priority?.let { Color(it.colorLong) } ?: tagColor

    Box(modifier = modifier) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (showImminentAlert) 10.dp else 0.dp)
                .then(
                    if (showImminentAlert) {
                        Modifier.breathingDashedBorder(
                            color = Color(0xFFFF3D00),
                            cornerRadius = 18f,
                            strokeWidth = 2.5f
                        )
                    } else Modifier
                )
                .then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
                ),
            shape = RoundedCornerShape(AppRadii.card),
            border = if (!showImminentAlert) {
                BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f))
            } else {
                null
            },
            elevation = CardDefaults.cardElevation(defaultElevation = if (isCompleted) 0.dp else 1.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isCompleted) {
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
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isCompleted) accentRailColor.copy(alpha = 0.35f) else accentRailColor
                        )
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (onCheckedChange != null) {
                            Checkbox(
                                checked = isCompleted,
                                onCheckedChange = onCheckedChange
                            )
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (isCompleted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ColorTag(text = tag, tagColor = tagColor)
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
                        if (onDelete != null) {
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

                if (description.isNotEmpty()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (priority != null || !dueDateText.isNullOrEmpty() || !recurrenceText.isNullOrEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (priority != null) {
                            PriorityBadge(priority = priority)
                        }
                        if (!recurrenceText.isNullOrEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
                            ) {
                                Text(
                                    text = recurrenceText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (!dueDateText.isNullOrEmpty()) {
                            Text(
                                text = dueDateText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (showImminentAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }

                // 子任務進度條與可展開直接勾選清單
                if (subtasks.isNotEmpty()) {
                    val progress = remember(subtasks) { SubtaskLogic.computeProgress(subtasks) }
                    val animatedFraction by animateFloatAsState(
                        targetValue = progress.fraction,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "subtask_progress"
                    )
                    val progressTint = if (progress.isAllCompleted) {
                        Color(0xFF16A34A)
                    } else {
                        MaterialTheme.colorScheme.primary
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { subtasksExpanded = !subtasksExpanded }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { animatedFraction },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = progressTint,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = progressTint.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = if (progress.isAllCompleted) {
                                        "✓ ${progress.summaryLabel}"
                                    } else {
                                        "步驟 ${progress.summaryLabel}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = progressTint,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Icon(
                                imageVector = if (subtasksExpanded) {
                                    Icons.Default.KeyboardArrowUp
                                } else {
                                    Icons.Default.KeyboardArrowDown
                                },
                                contentDescription = if (subtasksExpanded) "收合子任務" else "展開子任務",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(visible = subtasksExpanded) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    subtasks.forEach { subtask ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .then(
                                                    if (onToggleSubtask != null) {
                                                        Modifier.clickable { onToggleSubtask(subtask.id) }
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .padding(vertical = 2.dp, horizontal = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Checkbox(
                                                checked = subtask.isCompleted,
                                                onCheckedChange = if (onToggleSubtask != null) {
                                                    { onToggleSubtask(subtask.id) }
                                                } else null,
                                                modifier = Modifier.size(28.dp)
                                            )
                                            Text(
                                                text = subtask.title,
                                                style = MaterialTheme.typography.bodySmall,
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
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        if (showImminentAlert) {
            BouncingBadge(
                text = "⚠️ 明日到期！",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 16.dp)
            )
        }
    }
}

/**
 * 提醒事項卡片元件（顯示預定提醒時間、通知發送狀態、色彩標籤、快速延後 Snooze 與編輯／刪除操作）
 */
@Composable
fun ReminderCard(
    title: String,
    message: String,
    triggerTimeText: String,
    tag: String,
    tagColor: Color,
    isFired: Boolean,
    modifier: Modifier = Modifier,
    recurrenceText: String? = null,
    onSnooze: ((SnoozeOption) -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    var snoozeMenuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadii.card),
        border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isFired) 0.dp else 1.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isFired) {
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
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isFired) tagColor.copy(alpha = 0.35f) else tagColor)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isFired) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isFired) Icons.Default.Notifications else Icons.Default.NotificationsActive,
                                contentDescription = "提醒狀態",
                                tint = if (isFired) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = title.ifEmpty { "提醒" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isFired) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface
                        )
                    }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ColorTag(text = tag, tagColor = tagColor)
                    if (onSnooze != null) {
                        Box {
                            IconButton(
                                onClick = { snoozeMenuExpanded = true },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Snooze,
                                    contentDescription = "快速延後提醒",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = snoozeMenuExpanded,
                                onDismissRequest = { snoozeMenuExpanded = false }
                            ) {
                                SnoozeOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.menuLabel) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Snooze,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            snoozeMenuExpanded = false
                                            onSnooze(option)
                                        }
                                    )
                                }
                            }
                        }
                    }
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
                    if (onDelete != null) {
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

            if (message.isNotEmpty()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "⏰ 預定提醒：$triggerTimeText",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isFired) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!recurrenceText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = recurrenceText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isFired) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    }
                ) {
                    Text(
                        text = if (isFired) "已送達" else "等待提醒",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isFired) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
        }
    }
}

private data class SwipeVisual(
    val bgColor: Color,
    val fgColor: Color,
    val icon: ImageVector,
    val label: String,
    val alignment: Alignment
)

/**
 * 列表卡片共用左右滑動快捷手勢容器（DRY）：
 * 觸發動作後自動回彈至 [SwipeToDismissBoxValue.Settled]，確保刪除操作仍經由 `ConfirmDeleteDialog` 二次確認。
 */
@Composable
fun SwipeActionContainer(
    startToEndLabel: String,
    startToEndIcon: ImageVector,
    startToEndContainerColor: Color,
    startToEndContentColor: Color,
    endToStartLabel: String,
    endToStartIcon: ImageVector,
    endToStartContainerColor: Color,
    endToStartContentColor: Color,
    onStartToEnd: () -> Unit,
    onEndToStart: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val latestStartToEnd by rememberUpdatedState(onStartToEnd)
    val latestEndToStart by rememberUpdatedState(onEndToStart)
    val dismissState = rememberSwipeToDismissBoxState()

    LaunchedEffect(dismissState.currentValue) {
        when (dismissState.currentValue) {
            SwipeToDismissBoxValue.StartToEnd -> {
                latestStartToEnd()
                dismissState.reset()
            }
            SwipeToDismissBoxValue.EndToStart -> {
                latestEndToStart()
                dismissState.reset()
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        enableDismissFromStartToEnd = enabled,
        enableDismissFromEndToStart = enabled,
        backgroundContent = {
            val visual = when (dismissState.dismissDirection) {
                SwipeToDismissBoxValue.StartToEnd -> SwipeVisual(
                    bgColor = startToEndContainerColor,
                    fgColor = startToEndContentColor,
                    icon = startToEndIcon,
                    label = startToEndLabel,
                    alignment = Alignment.CenterStart
                )
                SwipeToDismissBoxValue.EndToStart -> SwipeVisual(
                    bgColor = endToStartContainerColor,
                    fgColor = endToStartContentColor,
                    icon = endToStartIcon,
                    label = endToStartLabel,
                    alignment = Alignment.CenterEnd
                )
                SwipeToDismissBoxValue.Settled -> return@SwipeToDismissBox
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(AppRadii.card))
                    .background(visual.bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = visual.alignment
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = visual.label,
                        tint = visual.fgColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = visual.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = visual.fgColor
                    )
                }
            }
        }
    ) {
        content()
    }
}

/**
 * 共用刪除二次確認對話框（遵循操作規範二.3：所有刪除行為皆需先顯示確認訊息）
 */
@Composable
fun ConfirmDeleteDialog(
    itemName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String = "確認刪除",
    message: String? = null,
    confirmText: String = "確認刪除"
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(AppRadii.dialog),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        },
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = { Text(message ?: "確定要刪除「$itemName」嗎？此操作將無法復原。") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(AppRadii.control),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            FilledTonalButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(AppRadii.control)
            ) {
                Text("取消")
            }
        }
    )
}

/**
 * 共用日期與時間格式化工具類別（遵循 DRY 原則，統一全專案時間顯示格式）
 */
object DateFormatter {
    fun formatTime(timestamp: Long): String {
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
    }

    fun formatDate(timestamp: Long): String {
        return SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(timestamp))
    }

    fun formatDateTime(timestamp: Long): String {
        return SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(timestamp))
    }

    fun formatMinutesSeconds(minutes: Int, seconds: Int): String {
        return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }

    fun formatTwoDigits(value: Int): String {
        return value.toString().padStart(2, '0')
    }
}

/**
 * 統一的即時操作提示反饋工具（遵循操作規範：儲存成功與錯誤提示）
 */
fun showFeedback(context: android.content.Context, message: String) {
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
}

/**
 * 統一套用使用者個人化按鍵配色與自動對比度保障之按鈕預設（遵循 DRY 原則）
 */
object AppButtonThemeDefaults {
    @Composable
    fun filledColors(): ButtonColors {
        val custom = LocalCustomButtonColors.current
        return ButtonDefaults.buttonColors(
            containerColor = custom.containerColor,
            contentColor = custom.contentColor
        )
    }

    @Composable
    fun filledBorder(): BorderStroke? {
        val custom = LocalCustomButtonColors.current
        return if (custom.needsBorder) {
            BorderStroke(1.dp, custom.borderColor)
        } else {
            null
        }
    }

    @Composable
    fun fabContainerColor(): Color = LocalCustomButtonColors.current.containerColor

    @Composable
    fun fabContentColor(): Color = LocalCustomButtonColors.current.contentColor
}

/**
 * 單一分段切換分頁資料項目（供 [AppSegmentedTabBar] 使用）
 */
data class SegmentedTabItem(
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int? = null
)

/**
 * 現代化圓角膠囊分段切換列（統一取代舊版方正 TabRow 與重複 Emoji，遵循 DRY 原則）
 */
@Composable
fun AppSegmentedTabBar(
    items: List<SegmentedTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = index == selectedIndex
                val pillContainer by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    animationSpec = tween(durationMillis = 180),
                    label = "segmented_pill_bg"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = 180),
                    label = "segmented_icon_tint"
                )
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = 180),
                    label = "segmented_label_color"
                )
                val badgeBg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    },
                    animationSpec = tween(durationMillis = 180),
                    label = "segmented_badge_bg"
                )
                val badgeInk by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(durationMillis = 180),
                    label = "segmented_badge_ink"
                )
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(index) },
                    shape = RoundedCornerShape(12.dp),
                    color = pillContainer,
                    border = if (isSelected) {
                        BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    } else {
                        null
                    },
                    shadowElevation = if (isSelected) 1.5.dp else 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = labelColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.badgeCount != null) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Surface(
                                shape = CircleShape,
                                color = badgeBg
                            ) {
                                Text(
                                    text = item.badgeCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeInk,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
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
 * 統一風格之空狀態引導卡片（圓形色底圖示＋標題＋說明＋選配行動按鈕）
 */
@Composable
fun AppEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(2.dp))
            OutlinedButton(
                onClick = onActionClick,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}
