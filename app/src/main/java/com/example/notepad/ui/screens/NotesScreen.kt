package com.example.notepad.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.notepad.data.preferences.NoteDraft
import com.example.notepad.data.preferences.NoteDraftPreferences
import com.example.notepad.data.repository.NoteRepository
import com.example.notepad.ui.components.AppButtonThemeDefaults
import com.example.notepad.ui.components.AppEmptyStateCard
import com.example.notepad.ui.components.ColorPickerRow
import com.example.notepad.ui.components.ColorTag
import com.example.notepad.ui.components.ConfirmDeleteDialog
import com.example.notepad.ui.components.DateFormatter
import com.example.notepad.ui.components.LocalNoteThumbnail
import com.example.notepad.ui.components.PRESET_COLORS
import com.example.notepad.ui.components.SwipeActionContainer
import com.example.notepad.ui.components.VoiceInputHelper
import com.example.notepad.ui.components.showFeedback
import com.example.notepad.ui.theme.AppRadii
import kotlinx.coroutines.launch

/**
 * 記事管理主畫面（遵循規範 4.1 記事管理 & 4.3 分類搜尋）
 * - 支援標題與內文全文即時搜尋（依最新修改時間排序，查無結果顯示清晰提示）
 * - 支援分類篩選、分類新增（防重複檢核）與分類刪除連動處理
 * - 釘選記事自動置頂，並支援一鍵切換釘選
 * - 偵測未保存草稿並提供一鍵恢復編輯，避免切換頁面遺失內容
 */
@Composable
fun NotesScreen(
    noteRepository: NoteRepository,
    noteDraftPreferences: NoteDraftPreferences,
    onAddNoteClick: () -> Unit,
    onNoteClick: (Int) -> Unit,
    onVoiceQuickNoteClick: ((transcript: String, categoryId: Int?) -> Unit)? = null,
    isGridView: Boolean = false,
    onToggleGridView: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    // null = 全部, -1 = 未分類, -2 = 回收桶, >0 = 特定分類 ID（旋轉／重建保留）
    var selectedCategoryFilter by rememberSaveable { mutableStateOf<Int?>(null) }
    val isTrashMode = selectedCategoryFilter == -2
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedNoteIds by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val isSelectionMode = selectedNoteIds.isNotEmpty() && !isTrashMode

    val categories by noteRepository.allCategories.collectAsState(initial = emptyList())
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val trashedNotes by noteRepository.trashedNotes.collectAsState(initial = emptyList())

    val activeDraft by noteDraftPreferences.draftFlow.collectAsState(initial = NoteDraft())

    val notesFlow = remember(searchQuery, selectedCategoryFilter) {
        if (selectedCategoryFilter == -2) {
            noteRepository.trashedNotes
        } else if (searchQuery.isNotBlank()) {
            val targetCategoryId = selectedCategoryFilter?.takeIf { it > 0 }
            noteRepository.searchNotes(searchQuery, targetCategoryId)
        } else {
            when (val categoryId = selectedCategoryFilter) {
                null -> noteRepository.allNotes
                -1 -> noteRepository.getUncategorizedNotes()
                else -> noteRepository.getNotesByCategory(categoryId)
            }
        }
    }
    val rawNotes by notesFlow.collectAsState(initial = emptyList())

    // 端側細部篩選（未分類搜尋／回收桶搜尋）
    val displayedNotes = remember(rawNotes, searchQuery, selectedCategoryFilter) {
        val trimmed = searchQuery.trim()
        when {
            selectedCategoryFilter == -2 && trimmed.isNotEmpty() -> {
                rawNotes.filter {
                    it.title.contains(trimmed, ignoreCase = true) ||
                        it.content.contains(trimmed, ignoreCase = true)
                }
            }

            trimmed.isNotEmpty() && selectedCategoryFilter == -1 -> {
                rawNotes.filter { it.categoryId == null }
            }

            else -> rawNotes
        }
    }

    var showCategoryManagerDialog by remember { mutableStateOf(false) }
    var showBatchMoveDialog by remember { mutableStateOf(false) }
    var showBatchTrashConfirm by remember { mutableStateOf(false) }
    var deletingNote by remember { mutableStateOf<Note?>(null) }
    var permanentlyDeletingNote by remember { mutableStateOf<Note?>(null) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }

    val selectedNotes = remember(displayedNotes, selectedNoteIds) {
        val idSet = selectedNoteIds.toSet()
        displayedNotes.filter { it.id in idSet }
    }

    LaunchedEffect(isTrashMode) {
        if (isTrashMode && selectedNoteIds.isNotEmpty()) {
            selectedNoteIds = emptyList()
        }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedNoteIds = emptyList()
    }

    fun toggleNoteSelection(noteId: Int) {
        selectedNoteIds = if (noteId in selectedNoteIds) {
            selectedNoteIds - noteId
        } else {
            selectedNoteIds + noteId
        }
    }

    fun showTrashUndoSnackbar(trashed: List<Note>) {
        if (trashed.isEmpty()) return
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val message = if (trashed.size == 1) {
                "已移至回收桶（${NoteTrashLogic.RETENTION_DAYS} 天內可還原）"
            } else {
                "已將 ${trashed.size} 篇記事移至回收桶"
            }
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = "復原",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                runCatching {
                    trashed.forEach { noteRepository.restoreNoteFromTrash(it) }
                }.onSuccess {
                    showFeedback(
                        context,
                        if (trashed.size == 1) "已從回收桶還原記事" else "已還原 ${trashed.size} 篇記事"
                    )
                }.onFailure { error ->
                    showFeedback(context, "還原失敗: ${error.localizedMessage ?: "發生錯誤"}")
                }
            }
        }
    }

    // 記事列表頁一鍵「語音快記」：說完直接帶入新記事編輯器
    val voiceQuickNoteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val transcript = VoiceInputHelper.extractTranscript(result) ?: return@rememberLauncherForActivityResult
        showFeedback(context, "語音辨識完成，已帶入新記事")
        val prefillCategoryId = selectedCategoryFilter?.takeIf { it > 0 }
        onVoiceQuickNoteClick?.invoke(transcript, prefillCategoryId)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (!isTrashMode && !isSelectionMode) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onVoiceQuickNoteClick != null) {
                        SmallFloatingActionButton(
                            onClick = {
                                VoiceInputHelper.launchSpeechRecognizer(
                                    context = context,
                                    launcher = voiceQuickNoteLauncher,
                                    prompt = "請說出要快速記錄的內容（繁體中文）..."
                                )
                            },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "語音快記")
                        }
                    }
                    ExtendedFloatingActionButton(
                        onClick = onAddNoteClick,
                        containerColor = AppButtonThemeDefaults.fabContainerColor(),
                        contentColor = AppButtonThemeDefaults.fabContentColor(),
                        icon = { Icon(Icons.Default.Add, contentDescription = "新增記事") },
                        text = { Text("新增記事") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // === 批次多選操作列（長按任一記事開啟）或全文搜尋列 ===
            if (isSelectionMode) {
                val allSelected = displayedNotes.isNotEmpty() && selectedNotes.size == displayedNotes.size
                val allPinned = selectedNotes.isNotEmpty() && selectedNotes.all { it.isPinned }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { selectedNoteIds = emptyList() }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "取消多選",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Text(
                                text = "已選 ${selectedNotes.size} 篇",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    selectedNoteIds = if (allSelected) {
                                        emptyList()
                                    } else {
                                        displayedNotes.map { it.id }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SelectAll,
                                    contentDescription = if (allSelected) "取消全選" else "全選",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            IconButton(
                                onClick = {
                                    val targets = selectedNotes.toList()
                                    val targetPin = !allPinned
                                    coroutineScope.launch {
                                        runCatching {
                                            targets.filter { it.isPinned != targetPin }.forEach {
                                                noteRepository.toggleNotePinned(it)
                                            }
                                        }.onSuccess {
                                            selectedNoteIds = emptyList()
                                            showFeedback(
                                                context,
                                                if (targetPin) "已批次釘選 ${targets.size} 篇記事" else "已取消 ${targets.size} 篇記事釘選"
                                            )
                                        }.onFailure { error ->
                                            showFeedback(context, "批次操作失敗: ${error.localizedMessage ?: "發生錯誤"}")
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (allPinned) Icons.Outlined.PushPin else Icons.Default.PushPin,
                                    contentDescription = if (allPinned) "批次取消釘選" else "批次釘選",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            IconButton(onClick = { showBatchMoveDialog = true }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.DriveFileMove,
                                    contentDescription = "批次移動分類",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            IconButton(onClick = { showBatchTrashConfirm = true }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "批次移至回收桶",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            } else {
                // === 4.3 全文搜尋列（現代膠囊搜尋框＋清單／雙欄網格檢視切換） ===
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(if (isTrashMode) "搜尋回收桶記事..." else "搜尋記事標題或內文...")
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "搜尋",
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
                        modifier = Modifier.weight(1f)
                    )
                    if (!isTrashMode && onToggleGridView != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isGridView) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = 0.9.dp,
                                color = if (isGridView) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
                                }
                            )
                        ) {
                            IconButton(
                                onClick = onToggleGridView,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (isGridView) {
                                        Icons.AutoMirrored.Filled.ViewList
                                    } else {
                                        Icons.Default.GridView
                                    },
                                    contentDescription = if (isGridView) "切換為清單檢視" else "切換為雙欄網格",
                                    tint = if (isGridView) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // === 4.3 分類篩選晶片與分類管理入口 ===
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilterChip(
                        selected = selectedCategoryFilter == null,
                        onClick = { selectedCategoryFilter = null },
                        label = { Text("全部") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedCategoryFilter == -1,
                        onClick = { selectedCategoryFilter = -1 },
                        label = { Text("未分類") }
                    )
                }
                items(categories, key = { it.id }) { category ->
                    FilterChip(
                        selected = selectedCategoryFilter == category.id,
                        onClick = { selectedCategoryFilter = category.id },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(category.color))
                            )
                        },
                        label = { Text(category.name) }
                    )
                }
                item {
                    FilterChip(
                        selected = isTrashMode,
                        onClick = {
                            selectedCategoryFilter = if (isTrashMode) null else -2
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "回收桶",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                if (trashedNotes.isNotEmpty()) {
                                    "回收桶 (${trashedNotes.size})"
                                } else {
                                    "回收桶"
                                }
                            )
                        }
                    )
                }
                item {
                    AssistChip(
                        onClick = { showCategoryManagerDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = "管理分類",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("管理分類") }
                    )
                }
            }

            // === 回收桶保留期限與清空提示橫幅 ===
            if (isTrashMode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "🗑️ 記事回收桶",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "移入回收桶的記事將保留 ${NoteTrashLogic.RETENTION_DAYS} 天，逾期自動永久清除。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        if (trashedNotes.isNotEmpty()) {
                            TextButton(
                                onClick = { showEmptyTrashConfirm = true },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Text("清空回收桶", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // === 4.1 未保存草稿恢復提示橫幅 ===
            if (!isTrashMode && activeDraft.hasActiveDraft) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "📝 有尚未保存的記事草稿",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = activeDraft.title.ifBlank {
                                    activeDraft.content.take(24).ifBlank { "（空白草稿）" }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    coroutineScope.launch {
                                        noteDraftPreferences.clearDraft()
                                        showFeedback(context, "已捨棄草稿")
                                    }
                                }
                            ) {
                                Text("捨棄")
                            }
                            Button(
                                onClick = {
                                    val draftNoteId = activeDraft.editingNoteId
                                    if (draftNoteId != null) {
                                        onNoteClick(draftNoteId)
                                    } else {
                                        onAddNoteClick()
                                    }
                                },
                                colors = AppButtonThemeDefaults.filledColors(),
                                border = AppButtonThemeDefaults.filledBorder(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("繼續編輯")
                            }
                        }
                    }
                }
            }

            // === 記事列表或搜尋／空狀態提示 ===
            if (displayedNotes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    if (searchQuery.isNotBlank()) {
                        AppEmptyStateCard(
                            icon = Icons.Default.Search,
                            title = "找不到符合「$searchQuery」的記事",
                            subtitle = "系統已比對所有記事標題與內文，請嘗試其他關鍵字或重設分類篩選。",
                            actionLabel = "清除搜尋條件",
                            onActionClick = {
                                searchQuery = ""
                                if (!isTrashMode) selectedCategoryFilter = null
                            }
                        )
                    } else if (isTrashMode) {
                        AppEmptyStateCard(
                            icon = Icons.Default.DeleteSweep,
                            title = "回收桶目前是空的",
                            subtitle = "刪除的記事會先保留於此 ${NoteTrashLogic.RETENTION_DAYS} 天，期間隨時可一鍵還原。",
                            actionLabel = "返回全部記事",
                            onActionClick = { selectedCategoryFilter = null }
                        )
                    } else {
                        AppEmptyStateCard(
                            icon = Icons.Default.EditNote,
                            title = "目前此區尚無記事",
                            subtitle = "點擊右下角「+ 新增記事」即可隨時記錄靈感、筆記或核取清單。"
                        )
                    }
                }
            } else {
                if (searchQuery.isNotBlank()) {
                    Text(
                        text = "🔍 找到 ${displayedNotes.size} 筆相關記事（依最新修改時間排序）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                AnimatedContent(
                    targetState = isGridView && !isTrashMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "notes_view_mode",
                    modifier = Modifier.fillMaxSize()
                ) { useGrid ->
                    if (useGrid) {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalItemSpacing = 10.dp,
                            contentPadding = PaddingValues(bottom = 84.dp)
                        ) {
                            staggeredItems(displayedNotes, key = { it.id }) { note ->
                                val category = note.categoryId?.let { categoryMap[it] }
                                val isSelected = note.id in selectedNoteIds
                                NoteGridCard(
                                    note = note,
                                    categoryName = category?.name,
                                    categoryColor = category?.color?.let { Color(it) },
                                    isSelected = isSelected,
                                    isSelectionMode = isSelectionMode,
                                    onClick = {
                                        if (isSelectionMode) {
                                            toggleNoteSelection(note.id)
                                        } else {
                                            onNoteClick(note.id)
                                        }
                                    },
                                    onLongClick = { toggleNoteSelection(note.id) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(displayedNotes, key = { it.id }) { note ->
                                val category = note.categoryId?.let { categoryMap[it] }
                                if (isTrashMode) {
                                    TrashedNoteCard(
                                        note = note,
                                        categoryName = category?.name,
                                        categoryColor = category?.color?.let { Color(it) },
                                        onRestore = {
                                            coroutineScope.launch {
                                                try {
                                                    noteRepository.restoreNoteFromTrash(note)
                                                    showFeedback(context, "已從回收桶還原記事")
                                                } catch (e: Exception) {
                                                    showFeedback(context, "還原失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                                }
                                            }
                                        },
                                        onPermanentDelete = { permanentlyDeletingNote = note },
                                        modifier = Modifier.animateItem()
                                    )
                                } else {
                                    val isSelected = note.id in selectedNoteIds
                                    fun handleTogglePin() {
                                        coroutineScope.launch {
                                            try {
                                                noteRepository.toggleNotePinned(note)
                                                showFeedback(
                                                    context,
                                                    if (!note.isPinned) "已釘選至列表前方" else "已取消釘選"
                                                )
                                            } catch (e: Exception) {
                                                showFeedback(context, "操作失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                            }
                                        }
                                    }
                                    SwipeActionContainer(
                                        startToEndLabel = if (note.isPinned) "取消釘選" else "釘選",
                                        startToEndIcon = if (note.isPinned) Icons.Outlined.PushPin else Icons.Default.PushPin,
                                        startToEndContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        startToEndContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        endToStartLabel = "回收桶",
                                        endToStartIcon = Icons.Default.DeleteOutline,
                                        endToStartContainerColor = MaterialTheme.colorScheme.errorContainer,
                                        endToStartContentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        enabled = !isSelectionMode,
                                        onStartToEnd = ::handleTogglePin,
                                        onEndToStart = { deletingNote = note },
                                        modifier = Modifier.animateItem()
                                    ) {
                                        NoteCard(
                                            note = note,
                                            categoryName = category?.name,
                                            categoryColor = category?.color?.let { Color(it) },
                                            isSelected = isSelected,
                                            isSelectionMode = isSelectionMode,
                                            onClick = {
                                                if (isSelectionMode) {
                                                    toggleNoteSelection(note.id)
                                                } else {
                                                    onNoteClick(note.id)
                                                }
                                            },
                                            onLongClick = { toggleNoteSelection(note.id) },
                                            onTogglePin = ::handleTogglePin,
                                            onDelete = { deletingNote = note }
                                        )
                                    }
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(76.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // === 移至回收桶二次確認對話框（操作規範 3） ===
    deletingNote?.let { noteToDelete ->
        val displayName = noteToDelete.title.ifBlank { "無標題記事" }
        ConfirmDeleteDialog(
            itemName = displayName,
            title = "移至回收桶",
            message = "確定要將「$displayName」移至回收桶嗎？記事將於回收桶保留 ${NoteTrashLogic.RETENTION_DAYS} 天，期間隨時可一鍵還原。",
            confirmText = "移至回收桶",
            onConfirm = {
                coroutineScope.launch {
                    try {
                        noteRepository.moveNoteToTrash(noteToDelete)
                        if (activeDraft.hasActiveDraft && activeDraft.editingNoteId == noteToDelete.id) {
                            noteDraftPreferences.clearDraft()
                        }
                        deletingNote = null
                        showTrashUndoSnackbar(listOf(noteToDelete))
                    } catch (e: Exception) {
                        showFeedback(context, "移至回收桶失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { deletingNote = null }
        )
    }

    // === 批次移至回收桶二次確認對話框 ===
    if (showBatchTrashConfirm && selectedNotes.isNotEmpty()) {
        val targets = selectedNotes.toList()
        ConfirmDeleteDialog(
            itemName = "所選 ${targets.size} 篇記事",
            title = "批次移至回收桶",
            message = "確定要將所選 ${targets.size} 篇記事移至回收桶嗎？記事將於回收桶保留 ${NoteTrashLogic.RETENTION_DAYS} 天，期間隨時可還原。",
            confirmText = "移至回收桶",
            onConfirm = {
                coroutineScope.launch {
                    runCatching {
                        targets.forEach { target ->
                            noteRepository.moveNoteToTrash(target)
                            if (activeDraft.hasActiveDraft && activeDraft.editingNoteId == target.id) {
                                noteDraftPreferences.clearDraft()
                            }
                        }
                    }.onSuccess {
                        showBatchTrashConfirm = false
                        selectedNoteIds = emptyList()
                        showTrashUndoSnackbar(targets)
                    }.onFailure { error ->
                        showFeedback(context, "批次移至回收桶失敗: ${error.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { showBatchTrashConfirm = false }
        )
    }

    // === 批次移動分類對話框 ===
    if (showBatchMoveDialog && selectedNotes.isNotEmpty()) {
        val targets = selectedNotes.toList()
        AlertDialog(
            onDismissRequest = { showBatchMoveDialog = false },
            title = { Text("移動 ${targets.size} 篇記事至分類", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showBatchMoveDialog = false
                                coroutineScope.launch {
                                    runCatching {
                                        targets.forEach { noteRepository.updateNote(it.copy(categoryId = null)) }
                                    }.onSuccess {
                                        selectedNoteIds = emptyList()
                                        showFeedback(context, "已將 ${targets.size} 篇記事移至「未分類」")
                                    }.onFailure { error ->
                                        showFeedback(context, "移動分類失敗: ${error.localizedMessage ?: "發生錯誤"}")
                                    }
                                }
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = "未分類",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                    categories.forEach { category ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    showBatchMoveDialog = false
                                    coroutineScope.launch {
                                        runCatching {
                                            targets.forEach {
                                                noteRepository.updateNote(it.copy(categoryId = category.id))
                                            }
                                        }.onSuccess {
                                            selectedNoteIds = emptyList()
                                            showFeedback(context, "已將 ${targets.size} 篇記事移至「${category.name}」")
                                        }.onFailure { error ->
                                            showFeedback(context, "移動分類失敗: ${error.localizedMessage ?: "發生錯誤"}")
                                        }
                                    }
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color(category.color))
                                )
                                Text(text = category.name, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchMoveDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // === 回收桶永久刪除單篇記事二次確認對話框 ===
    permanentlyDeletingNote?.let { noteToPurge ->
        val displayName = noteToPurge.title.ifBlank { "無標題記事" }
        ConfirmDeleteDialog(
            itemName = displayName,
            title = "永久刪除記事",
            message = "確定要永久刪除「$displayName」嗎？此操作將無法復原。",
            confirmText = "永久刪除",
            onConfirm = {
                coroutineScope.launch {
                    try {
                        noteRepository.permanentlyDeleteNote(noteToPurge)
                        showFeedback(context, "已永久刪除記事")
                        permanentlyDeletingNote = null
                    } catch (e: Exception) {
                        showFeedback(context, "刪除失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { permanentlyDeletingNote = null }
        )
    }

    // === 清空回收桶二次確認對話框 ===
    if (showEmptyTrashConfirm) {
        ConfirmDeleteDialog(
            itemName = "回收桶內全部 ${trashedNotes.size} 篇記事",
            title = "清空回收桶",
            message = "確定要永久刪除回收桶內的全部 ${trashedNotes.size} 篇記事嗎？此操作將無法復原。",
            confirmText = "全部永久刪除",
            onConfirm = {
                coroutineScope.launch {
                    try {
                        val removedCount = noteRepository.emptyTrash()
                        showFeedback(context, "已永久清空 $removedCount 篇回收桶記事")
                        showEmptyTrashConfirm = false
                    } catch (e: Exception) {
                        showFeedback(context, "清空失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { showEmptyTrashConfirm = false }
        )
    }

    // === 分類管理對話框（規範 4.3） ===
    if (showCategoryManagerDialog) {
        CategoryManagerDialog(
            categories = categories,
            noteRepository = noteRepository,
            onCategoryDeleted = { deletedCategoryId ->
                if (selectedCategoryFilter == deletedCategoryId) {
                    selectedCategoryFilter = null
                }
            },
            onDismiss = { showCategoryManagerDialog = false }
        )
    }
}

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
                Text(
                    text = note.content,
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

                Text(
                    text = note.content.ifBlank {
                        if (note.imagePaths.isNotEmpty()) "（含 ${note.imagePaths.size} 張圖片附件）" else "（尚無內文）"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (note.content.isBlank()) {
                        MaterialTheme.colorScheme.outline
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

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
private fun NoteGridCard(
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
                    Text(
                        text = note.content,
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
