package com.example.notepad.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.notepad.data.local.entity.Category
import com.example.notepad.data.local.entity.Note
import com.example.notepad.data.local.entity.NoteTrashLogic
import com.example.notepad.data.repository.NoteRepository
import com.example.notepad.ui.components.AppButtonThemeDefaults
import com.example.notepad.ui.components.ColorPickerRow
import com.example.notepad.ui.components.ColorTag
import com.example.notepad.ui.components.DateFormatter
import com.example.notepad.ui.components.LocalNoteThumbnail
import com.example.notepad.ui.components.PRESET_COLORS
import com.example.notepad.ui.components.buildNotePreviewAnnotatedString
import com.example.notepad.ui.components.showFeedback
import com.example.notepad.ui.theme.AppRadii
import kotlinx.coroutines.launch

/**
 * 回收桶記事卡片元件（顯示剩餘保留天數、分類標籤，並提供「還原」與「永久刪除」快捷操作）
 */
@Composable
fun TrashedNoteCard(
    note: Note,
    categoryName: String?,
    categoryColor: Color?,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deletedAtMillis = note.deletedAt ?: note.updatedAt
    val remainingLabel = remember(deletedAtMillis) {
        NoteTrashLogic.formatRemainingLabel(deletedAtMillis)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = note.title.ifBlank { "（無標題）" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = remainingLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (note.content.isNotBlank()) {
                val codeBg = MaterialTheme.colorScheme.surfaceVariant
                val muted = MaterialTheme.colorScheme.outline
                val formattedPreview = remember(note.content, codeBg, muted) {
                    buildNotePreviewAnnotatedString(
                        content = note.content,
                        codeBackground = codeBg,
                        mutedColor = muted
                    )
                }
                Text(
                    text = formattedPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (categoryName != null && categoryColor != null) {
                        ColorTag(text = categoryName, tagColor = categoryColor)
                    }
                    Text(
                        text = "移入於 ${DateFormatter.formatDateTime(deletedAtMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onPermanentDelete,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("永久刪除")
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onRestore,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("還原記事")
                }
            }
        }
    }
}

/**
 * 單筆記事卡片元件（顯示釘選狀態、分類、修改時間與快速操作）
 */
@Composable
fun NoteCard(
    note: Note,
    categoryName: String?,
    categoryColor: Color?,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadii.card))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(AppRadii.card),
        border = BorderStroke(
            width = when {
                isSelected -> 2.dp
                note.isPinned -> 1.2.dp
                else -> 0.9.dp
            },
            color = when {
                isSelected -> MaterialTheme.colorScheme.primary
                note.isPinned -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                note.isPinned -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                else -> MaterialTheme.colorScheme.surfaceContainerLowest
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // 記事左側色條
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(note.color))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (note.isPinned) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = "已釘選",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = note.title.ifBlank { "（無標題記事）" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (note.title.isBlank()) {
                                MaterialTheme.colorScheme.outline
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }

                    if (isSelectionMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onClick() },
                            modifier = Modifier.size(30.dp)
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onTogglePin,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = if (note.isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = if (note.isPinned) "取消釘選" else "釘選記事",
                                    tint = if (note.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "刪除記事",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                if (note.content.isBlank()) {
                    Text(
                        text = if (note.imagePaths.isNotEmpty()) {
                            "（含 ${note.imagePaths.size} 張圖片附件）"
                        } else {
                            "（尚無內文）"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    val codeBg = MaterialTheme.colorScheme.surfaceVariant
                    val muted = MaterialTheme.colorScheme.outline
                    val formattedPreview = remember(note.content, codeBg, muted) {
                        buildNotePreviewAnnotatedString(
                            content = note.content,
                            codeBackground = codeBg,
                            mutedColor = muted
                        )
                    }
                    Text(
                        text = formattedPreview,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 圖片附件縮圖預覽列（最多顯示 3 張縮圖＋剩餘數量徽章）
                if (note.imagePaths.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        note.imagePaths.take(3).forEach { path ->
                            LocalNoteThumbnail(
                                imagePath = path,
                                maxLongEdgePx = 180,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        if (note.imagePaths.size > 3) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "+${note.imagePaths.size - 3}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (categoryName != null && categoryColor != null) {
                            ColorTag(text = categoryName, tagColor = categoryColor)
                        } else {
                            Text(
                                text = "未分類",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        if (note.imagePaths.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${note.imagePaths.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Text(
                        text = "修改於 ${DateFormatter.formatDateTime(note.updatedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

/**
 * 記事雙欄網格卡片元件（頂部色彩細條、多行摘要預覽、封面縮圖、釘選標記與長按多選支援）
 */
@Composable
internal fun NoteGridCard(
    note: Note,
    categoryName: String?,
    categoryColor: Color?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadii.card))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(AppRadii.card),
        border = BorderStroke(
            width = when {
                isSelected -> 2.dp
                note.isPinned -> 1.2.dp
                else -> 0.9.dp
            },
            color = when {
                isSelected -> MaterialTheme.colorScheme.primary
                note.isPinned -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                note.isPinned -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                else -> MaterialTheme.colorScheme.surfaceContainerLowest
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color(note.color))
            )
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (note.isPinned) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = "已釘選",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = note.title.ifBlank { "（無標題）" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = if (note.title.isBlank()) {
                                MaterialTheme.colorScheme.outline
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    if (isSelectionMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onClick() },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                if (note.imagePaths.isNotEmpty()) {
                    LocalNoteThumbnail(
                        imagePath = note.imagePaths.first(),
                        maxLongEdgePx = 320,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(88.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }

                if (note.content.isNotBlank()) {
                    val codeBg = MaterialTheme.colorScheme.surfaceVariant
                    val muted = MaterialTheme.colorScheme.outline
                    val formattedPreview = remember(note.content, codeBg, muted) {
                        buildNotePreviewAnnotatedString(
                            content = note.content,
                            codeBackground = codeBg,
                            mutedColor = muted
                        )
                    }
                    Text(
                        text = formattedPreview,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = if (note.imagePaths.isNotEmpty()) 3 else 5,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (categoryName != null && categoryColor != null) {
                        ColorTag(text = categoryName, tagColor = categoryColor)
                    } else {
                        Text(
                            text = "未分類",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Text(
                        text = DateFormatter.formatDate(note.updatedAt).substringAfter('/'),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

/**
 * 分類管理對話框（規範 4.3：名稱不得重複、刪除時處理所屬記事）
 */
@Composable
fun CategoryManagerDialog(
    categories: List<Category>,
    noteRepository: NoteRepository,
    onCategoryDeleted: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var newCategoryName by remember { mutableStateOf("") }
    var selectedColor by remember { mutableLongStateOf(PRESET_COLORS.first().colorLong) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var deletingCategory by remember { mutableStateOf<Category?>(null) }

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
                    text = "🏷️ 管理記事分類",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = {
                        newCategoryName = it
                        errorMessage = null
                    },
                    label = { Text("新增分類名稱 *") },
                    placeholder = { Text("例如: 工作、靈感、旅遊") },
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg ->
                        { Text(msg, color = MaterialTheme.colorScheme.error) }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ColorPickerRow(
                    selectedColor = selectedColor,
                    onColorSelected = { selectedColor = it }
                )

                Button(
                    onClick = {
                        coroutineScope.launch {
                            try {
                                noteRepository.insertCategory(newCategoryName, selectedColor)
                                showFeedback(context, "已新增分類「${newCategoryName.trim()}」")
                                newCategoryName = ""
                                errorMessage = null
                            } catch (e: Exception) {
                                val msg = e.localizedMessage ?: "新增分類失敗"
                                errorMessage = msg
                                showFeedback(context, msg)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = AppButtonThemeDefaults.filledColors(),
                    border = AppButtonThemeDefaults.filledBorder()
                ) {
                    Text("新增分類")
                }

                HorizontalDivider()

                Text(
                    text = "現有分類 (${categories.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                if (categories.isEmpty()) {
                    Text(
                        text = "尚未建立任何自訂分類",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        categories.forEach { category ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                                .size(12.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(category.color))
                                        )
                                        Text(
                                            text = category.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    Row {
                                        IconButton(
                                            onClick = { editingCategory = category },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "編輯分類",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { deletingCategory = category },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "刪除分類",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("關閉")
                    }
                }
            }
        }
    }

    // 編輯分類名稱／色彩對話框
    editingCategory?.let { cat ->
        var editName by remember(cat.id) { mutableStateOf(cat.name) }
        var editColor by remember(cat.id) { mutableLongStateOf(cat.color) }
        var editError by remember(cat.id) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { editingCategory = null },
            title = { Text("編輯分類", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = {
                            editName = it
                            editError = null
                        },
                        label = { Text("分類名稱 *") },
                        isError = editError != null,
                        supportingText = editError?.let { msg ->
                            { Text(msg, color = MaterialTheme.colorScheme.error) }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ColorPickerRow(
                        selectedColor = editColor,
                        onColorSelected = { editColor = it }
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = AppButtonThemeDefaults.filledColors(),
                    border = AppButtonThemeDefaults.filledBorder(),
                    onClick = {
                        coroutineScope.launch {
                        try {
                            noteRepository.updateCategory(
                                cat.copy(name = editName, color = editColor)
                            )
                            showFeedback(context, "分類已更新")
                            editingCategory = null
                        } catch (e: Exception) {
                            val msg = e.localizedMessage ?: "更新分類失敗"
                            editError = msg
                            showFeedback(context, msg)
                        }
                    }
                }) {
                    Text("儲存")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCategory = null }) {
                    Text("取消")
                }
            }
        )
    }

    // 刪除分類與記事歸屬處理確認對話框（規範 4.3）
    deletingCategory?.let { cat ->
        val otherCategories = remember(categories, cat.id) {
            categories.filter { it.id != cat.id }
        }
        var targetCategoryId by remember(cat.id) { mutableStateOf<Int?>(null) }

        AlertDialog(
            onDismissRequest = { deletingCategory = null },
            title = { Text("確認刪除分類「${cat.name}」", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("刪除此分類前，請選擇此分類下原有記事的處理方式：")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { targetCategoryId = null }
                    ) {
                        RadioButton(
                            selected = targetCategoryId == null,
                            onClick = { targetCategoryId = null }
                        )
                        Text("移至「未分類」（預設保留記事）", style = MaterialTheme.typography.bodyMedium)
                    }
                    otherCategories.forEach { other ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { targetCategoryId = other.id }
                        ) {
                            RadioButton(
                                selected = targetCategoryId == other.id,
                                onClick = { targetCategoryId = other.id }
                            )
                            Text("轉移至「${other.name}」", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            try {
                                noteRepository.deleteCategory(cat, targetCategoryId = targetCategoryId)
                                onCategoryDeleted(cat.id)
                                showFeedback(context, "已刪除分類，該分類下的記事已妥善重新歸類")
                                deletingCategory = null
                            } catch (e: Exception) {
                                showFeedback(context, "刪除分類失敗: ${e.localizedMessage ?: "發生錯誤"}")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("確認刪除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCategory = null }) {
                    Text("取消")
                }
            }
        )
    }
}
