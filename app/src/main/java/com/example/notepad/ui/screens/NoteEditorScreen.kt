package com.example.notepad.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.notepad.data.local.NoteImageStorage
import com.example.notepad.data.local.entity.Note
import com.example.notepad.data.local.entity.NoteAttachmentLogic
import com.example.notepad.data.local.entity.RecurringTaskLogic
import com.example.notepad.data.preferences.NoteDraft
import com.example.notepad.data.preferences.NoteDraftPreferences
import com.example.notepad.data.repository.NoteChecklistLogic
import com.example.notepad.data.repository.NoteEditorLogic
import com.example.notepad.data.repository.NoteRepository
import com.example.notepad.data.repository.NoteUndoRedoHistory
import com.example.notepad.data.repository.TaskRepository
import com.example.notepad.ui.components.AddTimeBlockDialog
import com.example.notepad.ui.components.AddToDoDialog
import com.example.notepad.ui.components.AppButtonThemeDefaults
import com.example.notepad.ui.testing.UiTestTags
import com.example.notepad.ui.components.ColorPickerRow
import com.example.notepad.ui.components.ConfirmDeleteDialog
import com.example.notepad.ui.components.DateFormatter
import com.example.notepad.ui.components.FullScreenImagePreviewDialog
import com.example.notepad.ui.components.LocalNoteThumbnail
import com.example.notepad.ui.components.MarkdownVisualTransformation
import com.example.notepad.ui.components.NoteMarkdownPreviewCard
import com.example.notepad.ui.components.PRESET_COLORS
import com.example.notepad.ui.components.VoiceInputHelper
import com.example.notepad.ui.components.buildInlineMarkdownAnnotatedString
import com.example.notepad.ui.components.showFeedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 記事新增與編輯畫面（遵循規範 4.1 記事管理規範）
 * - 標題及內文均允許為空白
 * - 修改後自動更新修改時間 (updatedAt)
 * - 自動保存尚未儲存的內容至 DataStore 草稿，切換頁面或重開 App 皆不會遺失
 * - 支援 Markdown 風格核取方塊清單（`- [ ]` / `- [x]`）互動勾選、Enter 自動延續、
 *   以及選取文字／清單項目一鍵轉為待辦事項（ToDo）或排入今日時間規劃（TimeBlock）
 */
@Composable
fun NoteEditorScreen(
    noteId: Int?,
    noteRepository: NoteRepository,
    noteDraftPreferences: NoteDraftPreferences,
    taskRepository: TaskRepository? = null,
    onNavigateBack: () -> Unit,
    initialCategoryId: Int? = null,
    initialCreatedAtMillis: Long? = null,
    initialTitle: String? = null,
    initialContent: String? = null,
    initialImagePaths: List<String> = emptyList(),
    autoLaunchVoice: Boolean = false
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val categories by noteRepository.allCategories.collectAsState(initial = emptyList())

    var loadedNote by remember { mutableStateOf<Note?>(null) }
    var isInitialized by remember { mutableStateOf(false) }
    var restoredFromDraft by remember { mutableStateOf(false) }
    var hasSavedOrDiscarded by remember { mutableStateOf(false) }

    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var contentFieldValue by remember { mutableStateOf(TextFieldValue("")) }
    var selectedCategoryId by remember { mutableStateOf<Int?>(null) }
    var selectedColor by remember { mutableLongStateOf(PRESET_COLORS.first().colorLong) }
    var isPinned by remember { mutableStateOf(false) }
    var imagePaths by remember { mutableStateOf<List<String>>(emptyList()) }

    var baselineTitle by remember { mutableStateOf("") }
    var baselineContent by remember { mutableStateOf("") }
    var baselineCategoryId by remember { mutableStateOf<Int?>(null) }
    var baselineColor by remember { mutableLongStateOf(PRESET_COLORS.first().colorLong) }
    var baselinePinned by remember { mutableStateOf(false) }
    var baselineImagePaths by remember { mutableStateOf<List<String>>(emptyList()) }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSelectionMenu by remember { mutableStateOf(false) }
    var pendingConvertToDoTitle by remember { mutableStateOf<String?>(null) }
    var pendingConvertTimeBlockTitle by remember { mutableStateOf<String?>(null) }
    var isImportingImages by remember { mutableStateOf(false) }
    var previewImagePath by remember { mutableStateOf<String?>(null) }
    var pendingRemoveImagePath by remember { mutableStateOf<String?>(null) }
    var isPreviewMode by remember { mutableStateOf(false) }
    var showShareMenu by remember { mutableStateOf(false) }
    var hasAutoLaunchedVoice by remember { mutableStateOf(false) }
    val undoRedoHistory = remember(noteId) { NoteUndoRedoHistory() }
    var canUndo by remember(noteId) { mutableStateOf(false) }
    var canRedo by remember(noteId) { mutableStateOf(false) }

    fun refreshHistoryFlags() {
        canUndo = undoRedoHistory.canUndo
        canRedo = undoRedoHistory.canRedo
    }

    fun applyContentEdit(newFieldValue: TextFieldValue, forceSnapshot: Boolean = false) {
        content = newFieldValue.text
        contentFieldValue = newFieldValue
        undoRedoHistory.record(newFieldValue.text, newFieldValue.selection.end, forceSnapshot = forceSnapshot)
        refreshHistoryFlags()
    }

    // 系統 Photo Picker（Android 12+ 原生多圖挑選，免申請相簿儲存權限）
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(
            maxItems = NoteAttachmentLogic.MAX_ATTACHMENTS_PER_NOTE
        )
    ) { selectedUris ->
        if (selectedUris.isEmpty()) return@rememberLauncherForActivityResult
        val remainingSlots = (NoteAttachmentLogic.MAX_ATTACHMENTS_PER_NOTE - imagePaths.size).coerceAtLeast(0)
        if (remainingSlots <= 0) {
            showFeedback(context, "單篇記事最多可附加 ${NoteAttachmentLogic.MAX_ATTACHMENTS_PER_NOTE} 張圖片")
            return@rememberLauncherForActivityResult
        }
        val urisToImport = selectedUris.take(remainingSlots)
        coroutineScope.launch {
            isImportingImages = true
            try {
                val importedPaths = withContext(Dispatchers.IO) {
                    urisToImport.mapNotNull { uri -> NoteImageStorage.importFromUri(context, uri) }
                }
                if (importedPaths.isNotEmpty()) {
                    imagePaths = NoteAttachmentLogic.normalizeAttachmentPaths(imagePaths + importedPaths)
                    val trimmedNote = if (selectedUris.size > remainingSlots) {
                        "（已達單篇 ${NoteAttachmentLogic.MAX_ATTACHMENTS_PER_NOTE} 張上限）"
                    } else ""
                    showFeedback(context, "已附加 ${importedPaths.size} 張圖片$trimmedNote")
                } else {
                    showFeedback(context, "匯入圖片失敗，請重試")
                }
            } finally {
                isImportingImages = false
            }
        }
    }

    // 系統語音轉文字（RecognizerIntent，預設繁體中文插入至游標處）
    val voiceInputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val transcript = VoiceInputHelper.extractTranscript(result) ?: return@rememberLauncherForActivityResult
        val (updatedText, newCursor) = NoteAttachmentLogic.insertVoiceTranscript(
            content = contentFieldValue.text,
            selectionStart = contentFieldValue.selection.start,
            selectionEnd = contentFieldValue.selection.end,
            transcript = transcript
        )
        applyContentEdit(TextFieldValue(updatedText, TextRange(newCursor)), forceSnapshot = true)
        showFeedback(context, "已插入語音辨識文字")
    }

    // 載入既有記事或恢復草稿
    LaunchedEffect(noteId) {
        val existingNote = if (noteId != null) {
            noteRepository.getNoteById(noteId).first()
        } else null
        loadedNote = existingNote

        if (existingNote != null) {
            baselineTitle = existingNote.title
            baselineContent = existingNote.content
            baselineCategoryId = existingNote.categoryId
            baselineColor = existingNote.color
            baselinePinned = existingNote.isPinned
            baselineImagePaths = existingNote.imagePaths
        }

        val draft = noteDraftPreferences.getDraftOnce()
        val hasIncomingSeed = !initialTitle.isNullOrBlank() ||
            !initialContent.isNullOrBlank() ||
            initialImagePaths.isNotEmpty() ||
            autoLaunchVoice
        val matchesCurrentDraft = draft.hasActiveDraft && draft.editingNoteId == noteId && !hasIncomingSeed

        if (matchesCurrentDraft) {
            title = draft.title
            content = draft.content
            contentFieldValue = TextFieldValue(draft.content, TextRange(draft.content.length))
            selectedCategoryId = draft.categoryId
            selectedColor = draft.color
            isPinned = draft.isPinned
            imagePaths = draft.imagePaths
            restoredFromDraft = true
        } else if (existingNote != null) {
            title = existingNote.title
            content = existingNote.content
            contentFieldValue = TextFieldValue(existingNote.content, TextRange(existingNote.content.length))
            selectedCategoryId = existingNote.categoryId
            selectedColor = existingNote.color
            isPinned = existingNote.isPinned
            imagePaths = existingNote.imagePaths
        } else {
            if (initialCategoryId != null) {
                // 從指定分類的小工具或篩選列點擊新增時，預帶對應分類標籤
                selectedCategoryId = initialCategoryId
                baselineCategoryId = initialCategoryId
            }
            if (!initialTitle.isNullOrBlank()) {
                title = initialTitle.trim()
            }
            if (!initialContent.isNullOrBlank()) {
                content = initialContent
                contentFieldValue = TextFieldValue(initialContent, TextRange(initialContent.length))
            }
            if (initialImagePaths.isNotEmpty()) {
                imagePaths = NoteAttachmentLogic.normalizeAttachmentPaths(initialImagePaths)
            }
        }

        undoRedoHistory.reset(contentFieldValue.text, contentFieldValue.selection.end)
        refreshHistoryFlags()
        isInitialized = true
    }

    LaunchedEffect(isInitialized, autoLaunchVoice) {
        if (isInitialized && autoLaunchVoice && !hasAutoLaunchedVoice) {
            hasAutoLaunchedVoice = true
            VoiceInputHelper.launchSpeechRecognizer(
                context = context,
                launcher = voiceInputLauncher,
                prompt = "請說出要記錄的語音快記（繁體中文）..."
            )
        }
    }

    val hasUnsavedChanges = isInitialized && (
        title != baselineTitle ||
            content != baselineContent ||
            selectedCategoryId != baselineCategoryId ||
            selectedColor != baselineColor ||
            isPinned != baselinePinned ||
            imagePaths != baselineImagePaths
        )

    // 即時自動保存草稿，防止切換頁面或背景回收造成資料遺失
    LaunchedEffect(isInitialized, title, content, selectedCategoryId, selectedColor, isPinned, imagePaths) {
        if (!isInitialized || hasSavedOrDiscarded) return@LaunchedEffect
        delay(120L)
        if (hasUnsavedChanges) {
            noteDraftPreferences.saveDraft(
                NoteDraft(
                    hasActiveDraft = true,
                    editingNoteId = noteId,
                    title = title,
                    content = content,
                    categoryId = selectedCategoryId,
                    color = selectedColor,
                    isPinned = isPinned,
                    imagePaths = imagePaths
                )
            )
        } else if (restoredFromDraft) {
            noteDraftPreferences.clearDraft()
            restoredFromDraft = false
        }
    }

    val checklistItems = remember(content) {
        NoteChecklistLogic.parseChecklistItems(content)
    }
    val selectedTextTitle = remember(contentFieldValue) {
        if (contentFieldValue.selection.collapsed) {
            ""
        } else {
            NoteChecklistLogic.extractActionableTitle(
                content = contentFieldValue.text,
                selectionStart = contentFieldValue.selection.start,
                selectionEnd = contentFieldValue.selection.end
            )
        }
    }
    val cursorLineTitle = remember(contentFieldValue) {
        NoteChecklistLogic.extractActionableTitle(
            content = contentFieldValue.text,
            selectionStart = contentFieldValue.selection.start,
            selectionEnd = contentFieldValue.selection.end
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // === 編輯器頂部工具列 ===
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                if (hasUnsavedChanges && !hasSavedOrDiscarded) {
                                    noteDraftPreferences.saveDraft(
                                        NoteDraft(
                                            hasActiveDraft = true,
                                            editingNoteId = noteId,
                                            title = title,
                                            content = content,
                                            categoryId = selectedCategoryId,
                                            color = selectedColor,
                                            isPinned = isPinned,
                                            imagePaths = imagePaths
                                        )
                                    )
                                    showFeedback(context, "已自動暫存未保存草稿")
                                }
                                onNavigateBack()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                    Text(
                        text = if (noteId == null) "新增記事" else "編輯記事",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box {
                        IconButton(onClick = {
                            if (title.isBlank() && content.isBlank()) {
                                showFeedback(context, "記事目前為空白，無法分享")
                            } else {
                                showShareMenu = true
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "分享記事",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = showShareMenu,
                            onDismissRequest = { showShareMenu = false }
                        ) {
                            fun share(asMarkdown: Boolean) {
                                showShareMenu = false
                                val body = NoteEditorLogic.buildShareText(title, content, asMarkdown = asMarkdown)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    if (title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, title.trim())
                                    putExtra(Intent.EXTRA_TEXT, body)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "分享記事"))
                                }.onFailure {
                                    showFeedback(context, "找不到可接收分享的應用程式")
                                }
                            }
                            DropdownMenuItem(
                                text = { Text("分享純文字") },
                                onClick = { share(asMarkdown = false) }
                            )
                            DropdownMenuItem(
                                text = { Text("分享 Markdown") },
                                onClick = { share(asMarkdown = true) }
                            )
                        }
                    }

                    IconButton(onClick = { isPinned = !isPinned }) {
                        Icon(
                            imageVector = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (isPinned) "取消釘選" else "釘選記事",
                            tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    }

                    if (loadedNote != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "刪除記事",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (hasUnsavedChanges) {
                        TextButton(
                            onClick = {
                                coroutineScope.launch {
                                    hasSavedOrDiscarded = true
                                    val unsavedImages = NoteAttachmentLogic.findOrphanedPaths(
                                        previousPaths = imagePaths,
                                        currentPaths = baselineImagePaths
                                    )
                                    if (unsavedImages.isNotEmpty()) {
                                        withContext(Dispatchers.IO) {
                                            NoteImageStorage.deleteFiles(context, unsavedImages)
                                        }
                                    }
                                    noteDraftPreferences.clearDraft()
                                    showFeedback(context, "已捨棄未保存內容")
                                    onNavigateBack()
                                }
                            }
                        ) {
                            Text("捨棄")
                        }
                    }

                    Button(
                        modifier = Modifier.testTag(UiTestTags.NOTE_EDITOR_SAVE_BUTTON),
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder(),
                        onClick = {
                            coroutineScope.launch {
                                try {
                                    hasSavedOrDiscarded = true
                                    val now = System.currentTimeMillis()
                                    val existing = loadedNote
                                    val normalizedImages = NoteAttachmentLogic.normalizeAttachmentPaths(imagePaths)
                                    val removedBaselineImages = NoteAttachmentLogic.findOrphanedPaths(
                                        previousPaths = baselineImagePaths,
                                        currentPaths = normalizedImages
                                    )
                                    if (existing != null) {
                                        noteRepository.updateNote(
                                            existing.copy(
                                                title = title,
                                                content = content,
                                                isPinned = isPinned,
                                                categoryId = selectedCategoryId,
                                                color = selectedColor,
                                                imagePaths = normalizedImages
                                            ),
                                            updatedAt = now
                                        )
                                    } else {
                                        noteRepository.insertNote(
                                            Note(
                                                title = title,
                                                content = content,
                                                isPinned = isPinned,
                                                categoryId = selectedCategoryId,
                                                color = selectedColor,
                                                imagePaths = normalizedImages,
                                                createdAt = initialCreatedAtMillis ?: now,
                                                updatedAt = now
                                            )
                                        )
                                    }
                                    if (removedBaselineImages.isNotEmpty()) {
                                        withContext(Dispatchers.IO) {
                                            NoteImageStorage.deleteFiles(context, removedBaselineImages)
                                        }
                                    }
                                    noteDraftPreferences.clearDraft()
                                    showFeedback(context, "記事儲存成功")
                                    onNavigateBack()
                                } catch (e: Exception) {
                                    hasSavedOrDiscarded = false
                                    showFeedback(context, "儲存記事失敗: ${e.localizedMessage ?: "發生錯誤"}")
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("儲存")
                    }
                }
            }

            if (restoredFromDraft) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "📝 已自動還原您先前尚未保存的草稿內容",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // === 主內容編輯捲動區 ===
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                loadedNote?.let { existing ->
                    Text(
                        text = "最後修改時間：${DateFormatter.formatDateTime(existing.updatedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                // 所屬分類選擇
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "所屬分類：",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedCategoryId == null,
                                onClick = { selectedCategoryId = null },
                                label = { Text("未分類") }
                            )
                        }
                        items(categories, key = { it.id }) { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(cat.color))
                                    )
                                },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }

                // 色彩標記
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

                // 標題輸入（允許為空白）
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("記事標題（可留白）") },
                    placeholder = { Text("輸入標題...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(UiTestTags.NOTE_EDITOR_TITLE_INPUT)
                )

                // === 編輯器快捷工具列（復原／預覽／格式高亮切換／核取方塊／語音／圖片／轉待辦排程） ===
                val activeFormats = remember(contentFieldValue) {
                    NoteEditorLogic.detectActiveFormats(
                        content = contentFieldValue.text,
                        selectionStart = contentFieldValue.selection.start,
                        selectionEnd = contentFieldValue.selection.end
                    )
                }
                val activeFormatColors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
                val inactiveFormatColors = IconButtonDefaults.filledTonalIconButtonColors()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            IconButton(
                                onClick = {
                                    undoRedoHistory.undo()?.let { snap ->
                                        content = snap.text
                                        contentFieldValue = TextFieldValue(snap.text, TextRange(snap.cursor))
                                        refreshHistoryFlags()
                                    }
                                },
                                enabled = canUndo && !isPreviewMode,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = "復原",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        item {
                            IconButton(
                                onClick = {
                                    undoRedoHistory.redo()?.let { snap ->
                                        content = snap.text
                                        contentFieldValue = TextFieldValue(snap.text, TextRange(snap.cursor))
                                        refreshHistoryFlags()
                                    }
                                },
                                enabled = canRedo && !isPreviewMode,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Redo,
                                    contentDescription = "重做",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        item {
                            FilledTonalButton(
                                onClick = { isPreviewMode = !isPreviewMode },
                                modifier = Modifier
                                    .testTag(UiTestTags.NOTE_EDITOR_PREVIEW_TOGGLE)
                                    .semantics {
                                        stateDescription = if (isPreviewMode) "目前為預覽模式" else "目前為編輯模式"
                                    },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPreviewMode) Icons.Default.Edit else Icons.Default.Visibility,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isPreviewMode) "編輯" else "預覽", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        item {
                            FilledTonalIconButton(
                                onClick = {
                                    val formatted = NoteEditorLogic.toggleLinePrefix(
                                        content = contentFieldValue.text,
                                        cursor = contentFieldValue.selection.start,
                                        prefix = "## "
                                    )
                                    applyContentEdit(
                                        TextFieldValue(formatted.text, TextRange(formatted.selectionStart, formatted.selectionEnd)),
                                        forceSnapshot = true
                                    )
                                },
                                enabled = !isPreviewMode,
                                colors = if (!isPreviewMode && activeFormats.isHeading) activeFormatColors else inactiveFormatColors,
                                modifier = Modifier
                                    .size(34.dp)
                                    .semantics {
                                        stateDescription = if (activeFormats.isHeading) "已套用標題" else "未套用標題"
                                    }
                            ) {
                                Icon(Icons.Default.Title, contentDescription = "標題", modifier = Modifier.size(18.dp))
                            }
                        }

                        item {
                            FilledTonalIconButton(
                                onClick = {
                                    val formatted = NoteEditorLogic.toggleBold(
                                        content = contentFieldValue.text,
                                        selectionStart = contentFieldValue.selection.start,
                                        selectionEnd = contentFieldValue.selection.end
                                    )
                                    applyContentEdit(
                                        TextFieldValue(formatted.text, TextRange(formatted.selectionStart, formatted.selectionEnd)),
                                        forceSnapshot = true
                                    )
                                },
                                enabled = !isPreviewMode,
                                colors = if (!isPreviewMode && activeFormats.isBold) activeFormatColors else inactiveFormatColors,
                                modifier = Modifier
                                    .size(34.dp)
                                    .semantics {
                                        stateDescription = if (activeFormats.isBold) "已套用粗體" else "未套用粗體"
                                    }
                            ) {
                                Icon(Icons.Default.FormatBold, contentDescription = "粗體", modifier = Modifier.size(18.dp))
                            }
                        }

                        item {
                            FilledTonalIconButton(
                                onClick = {
                                    val formatted = NoteEditorLogic.toggleItalic(
                                        content = contentFieldValue.text,
                                        selectionStart = contentFieldValue.selection.start,
                                        selectionEnd = contentFieldValue.selection.end
                                    )
                                    applyContentEdit(
                                        TextFieldValue(formatted.text, TextRange(formatted.selectionStart, formatted.selectionEnd)),
                                        forceSnapshot = true
                                    )
                                },
                                enabled = !isPreviewMode,
                                colors = if (!isPreviewMode && activeFormats.isItalic) activeFormatColors else inactiveFormatColors,
                                modifier = Modifier
                                    .size(34.dp)
                                    .semantics {
                                        stateDescription = if (activeFormats.isItalic) "已套用斜體" else "未套用斜體"
                                    }
                            ) {
                                Icon(Icons.Default.FormatItalic, contentDescription = "斜體", modifier = Modifier.size(18.dp))
                            }
                        }

                        item {
                            FilledTonalButton(
                                onClick = {
                                    val (updatedText, newCursor) = NoteChecklistLogic.insertChecklistItem(
                                        content = contentFieldValue.text,
                                        selectionStart = contentFieldValue.selection.start,
                                        selectionEnd = contentFieldValue.selection.end
                                    )
                                    applyContentEdit(TextFieldValue(updatedText, TextRange(newCursor)), forceSnapshot = true)
                                },
                                enabled = !isPreviewMode,
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckBox,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("核取項目", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        item {
                            FilledTonalButton(
                                onClick = {
                                    VoiceInputHelper.launchSpeechRecognizer(
                                        context = context,
                                        launcher = voiceInputLauncher,
                                        prompt = "請說出要插入記事的內容（繁體中文）..."
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("語音輸入", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        item {
                            FilledTonalButton(
                                onClick = {
                                    if (imagePaths.size >= NoteAttachmentLogic.MAX_ATTACHMENTS_PER_NOTE) {
                                        showFeedback(context, "單篇記事最多可附加 ${NoteAttachmentLogic.MAX_ATTACHMENTS_PER_NOTE} 張圖片")
                                    } else {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                },
                                enabled = !isImportingImages,
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                if (isImportingImages) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AddPhotoAlternate,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (imagePaths.isEmpty()) "附加圖片" else "圖片 (${imagePaths.size})",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        if (taskRepository != null) {
                            item {
                                Box {
                                    OutlinedButton(
                                        onClick = {
                                            if (cursorLineTitle.isBlank()) {
                                                showFeedback(context, "請先選取文字或將游標移至要轉換的文字行")
                                            } else {
                                                showSelectionMenu = true
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("轉待辦 / 排程", style = MaterialTheme.typography.labelMedium)
                                    }
                                    DropdownMenu(
                                        expanded = showSelectionMenu,
                                        onDismissRequest = { showSelectionMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("轉換為待辦事項 (ToDo)") },
                                            leadingIcon = {
                                                Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null)
                                            },
                                            onClick = {
                                                showSelectionMenu = false
                                                pendingConvertToDoTitle = cursorLineTitle
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("排入今日時間規劃 (TimeBlock)") },
                                            leadingIcon = {
                                                Icon(Icons.Default.Schedule, contentDescription = null)
                                            },
                                            onClick = {
                                                showSelectionMenu = false
                                                pendingConvertTimeBlockTitle = cursorLineTitle
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 選取文字時自動顯示高顯眼一鍵轉換快捷列
                AnimatedVisibility(visible = taskRepository != null && selectedTextTitle.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "已選取文字：「$selectedTextTitle」",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { pendingConvertToDoTitle = selectedTextTitle },
                                    colors = AppButtonThemeDefaults.filledColors(),
                                    border = AppButtonThemeDefaults.filledBorder(),
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.FormatListBulleted,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("一鍵轉待辦", style = MaterialTheme.typography.labelMedium)
                                }
                                FilledTonalButton(
                                    onClick = { pendingConvertTimeBlockTitle = selectedTextTitle },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("排入今日規劃", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // 內文輸入或 Markdown 閱讀預覽（支援 `- [ ]` 換行自動延續與游標／選區追蹤）
                if (isPreviewMode) {
                    NoteMarkdownPreviewCard(
                        content = content,
                        onToggleChecklistLine = { lineIndex ->
                            val toggled = NoteEditorLogic.toggleChecklistAtLine(content, lineIndex)
                            if (toggled != content) {
                                applyContentEdit(
                                    TextFieldValue(toggled, TextRange(toggled.length)),
                                    forceSnapshot = true
                                )
                            }
                        }
                    )
                } else {
                    val codeBgColor = MaterialTheme.colorScheme.surfaceVariant
                    val markerColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f)
                    val checkedColor = MaterialTheme.colorScheme.onSurfaceVariant
                    val headingMarkerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    val markdownVisualTransformation = remember(
                        codeBgColor,
                        markerColor,
                        checkedColor,
                        headingMarkerColor
                    ) {
                        MarkdownVisualTransformation(
                            codeBackground = codeBgColor,
                            syntaxMarkerColor = markerColor,
                            checkedTextColor = checkedColor,
                            headingMarkerColor = headingMarkerColor
                        )
                    }
                    OutlinedTextField(
                        value = contentFieldValue,
                        onValueChange = { incoming ->
                            val autoContinued = NoteChecklistLogic.handleEnterAutoContinue(
                                oldContent = contentFieldValue.text,
                                newContent = incoming.text,
                                newCursor = incoming.selection.start
                            )
                            if (autoContinued != null) {
                                val (nextText, nextCursor) = autoContinued
                                applyContentEdit(
                                    TextFieldValue(nextText, TextRange(nextCursor)),
                                    forceSnapshot = true
                                )
                            } else {
                                applyContentEdit(incoming, forceSnapshot = false)
                            }
                        },
                        visualTransformation = markdownVisualTransformation,
                        label = { Text("記事內容（可留白，支援 Markdown 與 - [ ] 核取清單）") },
                        placeholder = { Text("寫下您的筆記、想法，或輸入 - [ ] 建立核取清單...") },
                        minLines = 7,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(UiTestTags.NOTE_EDITOR_CONTENT_INPUT)
                    )
                }

                // 即時字數、行數、核取進度與閱讀時間統計列
                val noteStats = remember(title, content) {
                    NoteEditorLogic.computeStats(title, content)
                }
                val statsLabel = buildString {
                    append("字數 ${noteStats.nonWhitespaceChars} 字 · ${noteStats.lineCount} 行")
                    if (noteStats.checklistTotal > 0) {
                        append(" · 核取 ${noteStats.checklistDone}/${noteStats.checklistTotal}")
                    }
                    if (noteStats.estimatedReadMinutes > 0) {
                        append(" · 約 ${noteStats.estimatedReadMinutes} 分鐘閱讀")
                    }
                }
                Text(
                    text = statsLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )

                // === 記事圖片附件縮圖牆（點擊放大預覽、右上角移除） ===
                if (imagePaths.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🖼️ 圖片附件 (${imagePaths.size}/${NoteAttachmentLogic.MAX_ATTACHMENTS_PER_NOTE})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "點擊縮圖可放大檢視",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(imagePaths, key = { it }) { path ->
                                    Box(
                                        modifier = Modifier
                                            .size(92.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { previewImagePath = path }
                                    ) {
                                        LocalNoteThumbnail(
                                            imagePath = path,
                                            maxLongEdgePx = 320,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        IconButton(
                                            onClick = { pendingRemoveImagePath = path },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.62f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "移除圖片",
                                                tint = Color.White,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // === 互動式核取方塊清單卡片（可即時勾選並同步回 Markdown 內文）===
                if (checklistItems.isNotEmpty()) {
                    val completedCount = checklistItems.count { it.isChecked }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "☑ 記事內嵌待辦清單",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "$completedCount / ${checklistItems.size} 已完成",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            checklistItems.forEach { item ->
                                var itemMenuExpanded by remember(item.lineIndex) { mutableStateOf(false) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            val toggled = NoteChecklistLogic.toggleChecklistLine(
                                                content = content,
                                                lineIndex = item.lineIndex
                                            )
                                            content = toggled
                                            val clampedCursor = contentFieldValue.selection.start
                                                .coerceIn(0, toggled.length)
                                            contentFieldValue = TextFieldValue(toggled, TextRange(clampedCursor))
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = item.isChecked,
                                        onCheckedChange = {
                                            val toggled = NoteChecklistLogic.toggleChecklistLine(
                                                content = content,
                                                lineIndex = item.lineIndex
                                            )
                                            content = toggled
                                            val clampedCursor = contentFieldValue.selection.start
                                                .coerceIn(0, toggled.length)
                                            contentFieldValue = TextFieldValue(toggled, TextRange(clampedCursor))
                                        }
                                    )
                                    val checklistCodeBg = MaterialTheme.colorScheme.surfaceVariant
                                    Text(
                                        text = if (item.text.isEmpty()) {
                                            AnnotatedString("（空白待辦項目）")
                                        } else {
                                            buildInlineMarkdownAnnotatedString(item.text, checklistCodeBg)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        textDecoration = if (item.isChecked) {
                                            TextDecoration.LineThrough
                                        } else {
                                            TextDecoration.None
                                        },
                                        color = if (item.isChecked) {
                                            MaterialTheme.colorScheme.outline
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (taskRepository != null && item.text.isNotBlank()) {
                                        Box {
                                            IconButton(
                                                onClick = { itemMenuExpanded = true },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.MoreVert,
                                                    contentDescription = "轉換項目動作",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = itemMenuExpanded,
                                                onDismissRequest = { itemMenuExpanded = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("轉為待辦事項 (ToDo)") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.AutoMirrored.Filled.FormatListBulleted,
                                                            contentDescription = null
                                                        )
                                                    },
                                                    onClick = {
                                                        itemMenuExpanded = false
                                                        pendingConvertToDoTitle = item.text
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("排入今日時間規劃") },
                                                    leadingIcon = {
                                                        Icon(Icons.Default.Schedule, contentDescription = null)
                                                    },
                                                    onClick = {
                                                        itemMenuExpanded = false
                                                        pendingConvertTimeBlockTitle = item.text
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    pendingConvertToDoTitle?.let { todoTitle ->
        if (taskRepository != null) {
            AddToDoDialog(
                initialTitle = todoTitle,
                dialogTitle = "從記事轉換為待辦事項",
                onDismiss = { pendingConvertToDoTitle = null },
                onSave = { newToDo ->
                    coroutineScope.launch {
                        try {
                            taskRepository.insertToDo(newToDo)
                            showFeedback(context, "已將「${newToDo.title}」加入待辦事項")
                            pendingConvertToDoTitle = null
                        } catch (e: Exception) {
                            showFeedback(context, "轉換待辦失敗: ${e.localizedMessage ?: "發生錯誤"}")
                        }
                    }
                }
            )
        }
    }

    pendingConvertTimeBlockTitle?.let { blockTitle ->
        if (taskRepository != null) {
            val todayMillis = remember { RecurringTaskLogic.normalizeStartOfDay(System.currentTimeMillis()) }
            AddTimeBlockDialog(
                dateMillis = todayMillis,
                initialTitle = blockTitle,
                dialogTitle = "排入今日時間規劃",
                onDismiss = { pendingConvertTimeBlockTitle = null },
                onSave = { newBlock ->
                    coroutineScope.launch {
                        try {
                            taskRepository.insertTimeBlock(newBlock)
                            showFeedback(context, "已將「${newBlock.title}」排入今日時間規劃")
                            pendingConvertTimeBlockTitle = null
                        } catch (e: Exception) {
                            showFeedback(context, "排入規劃失敗: ${e.localizedMessage ?: "發生錯誤"}")
                        }
                    }
                }
            )
        }
    }

    previewImagePath?.let { pathToView ->
        FullScreenImagePreviewDialog(
            imagePath = pathToView,
            onDismiss = { previewImagePath = null },
            onRemoveRequest = {
                previewImagePath = null
                pendingRemoveImagePath = pathToView
            }
        )
    }

    pendingRemoveImagePath?.let { pathToRemove ->
        ConfirmDeleteDialog(
            itemName = "此圖片附件",
            title = "移除圖片附件",
            message = "確定要從這篇記事移除此圖片附件嗎？",
            confirmText = "確認移除",
            onConfirm = {
                imagePaths = imagePaths.filterNot { it == pathToRemove }
                // 若為尚未儲存過之新匯入圖片，立即刪除避免殘留孤兒檔案
                if (pathToRemove !in baselineImagePaths) {
                    coroutineScope.launch(Dispatchers.IO) {
                        NoteImageStorage.deleteFiles(context, listOf(pathToRemove))
                    }
                }
                showFeedback(context, "已移除圖片附件")
                pendingRemoveImagePath = null
            },
            onDismiss = { pendingRemoveImagePath = null }
        )
    }

    if (showDeleteConfirm) {
        loadedNote?.let { targetNote ->
            val displayName = targetNote.title.ifBlank { "無標題記事" }
            ConfirmDeleteDialog(
                itemName = displayName,
                title = "移至回收桶",
                message = "確定要將「$displayName」移至回收桶嗎？記事將於回收桶保留 30 天，期間隨時可一鍵還原。",
                confirmText = "移至回收桶",
                onConfirm = {
                    coroutineScope.launch {
                        try {
                            hasSavedOrDiscarded = true
                            noteRepository.moveNoteToTrash(targetNote)
                            noteDraftPreferences.clearDraft()
                            showFeedback(context, "已移至回收桶（30 天內可還原）")
                            showDeleteConfirm = false
                            onNavigateBack()
                        } catch (e: Exception) {
                            hasSavedOrDiscarded = false
                            showFeedback(context, "移至回收桶失敗: ${e.localizedMessage ?: "發生錯誤"}")
                        }
                    }
                },
                onDismiss = { showDeleteConfirm = false }
            )
        }
    }
}
