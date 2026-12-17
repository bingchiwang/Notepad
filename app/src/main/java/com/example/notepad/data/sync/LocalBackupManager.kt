package com.example.notepad.data.sync

import com.example.notepad.data.local.NoteAttachmentFileStore
import com.example.notepad.data.local.dao.CategoryDao
import com.example.notepad.data.local.dao.NoteDao
import com.example.notepad.data.local.dao.PomodoroDao
import com.example.notepad.data.local.dao.ReminderDao
import com.example.notepad.data.local.dao.SyncTombstoneDao
import com.example.notepad.data.local.dao.TimeBlockDao
import com.example.notepad.data.local.dao.ToDoDao
import com.example.notepad.data.local.entity.SyncEntityType
import com.example.notepad.data.local.entity.SyncStatus
import com.example.notepad.data.local.entity.SyncTombstone
import com.example.notepad.data.local.entity.TimetableCodec
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.data.preferences.SyncPreferences
import com.example.notepad.data.preferences.ThemePreferences
import com.example.notepad.data.preferences.TimetablePreferences
import com.example.notepad.widget.WidgetOpacityLogic
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okio.Buffer
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 本機備份還原模式
 */
enum class BackupRestoreMode {
    /** 合併還原：保留現有不重複資料，同 syncId 項目以較新 updatedAt 為準 */
    MERGE,

    /** 完整覆蓋還原：清空目前本機資料後還原至備份檔內容（並記錄刪除墓碑以避免雲端誤復原） */
    REPLACE
}

/**
 * ZIP 備份檔 `manifest.json` 摘要資訊（R8 安全顯式解析）
 */
data class BackupManifest(
    val version: Int = BACKUP_FORMAT_VERSION,
    val appVersion: String = BACKUP_APP_VERSION,
    val createdAt: Long = 0L,
    val notesCount: Int = 0,
    val categoriesCount: Int = 0,
    val todosCount: Int = 0,
    val remindersCount: Int = 0,
    val timeBlocksCount: Int = 0,
    val pomodorosCount: Int = 0,
    val imagesCount: Int = 0,
    val hasTimetable: Boolean = false,
    val hasSettings: Boolean = false,
    val widgetGlobalOpacityPercent: Int? = null
) {
    val totalRecordsCount: Int
        get() = notesCount + categoriesCount + todosCount + remindersCount + timeBlocksCount + pomodorosCount
}

/**
 * 匯入前驗證與預覽結果（供二次確認對話框顯示實際筆數）
 */
data class BackupPreview(
    val manifest: BackupManifest,
    val missingImageNames: List<String> = emptyList()
)

/**
 * 單次匯出或還原操作結果
 */
data class BackupOperationResult(
    val succeeded: Boolean,
    val message: String,
    val exportedRecordsCount: Int = 0,
    val exportedImagesCount: Int = 0,
    val restoredRecordsCount: Int = 0,
    val restoredImagesCount: Int = 0,
    val skippedOlderCount: Int = 0,
    val removedReminderIds: List<Int> = emptyList()
)

internal const val BACKUP_FORMAT_ID = "dayflow_backup"
internal const val BACKUP_FORMAT_VERSION = 1
internal const val BACKUP_APP_VERSION = "1.29.0"

/**
 * 本機離線 ZIP 全機備份與還原管理器（零新增第三方套件，純 JVM 串流介面便於單元測試）
 *
 * - ZIP 內部結構：`manifest.json`、`snapshot.json`（沿用 [GoogleDriveSyncPayloadSerializer]）與 `images/<fileName>`
 * - 支援防路徑穿越（ZIP-Slip）、項目數量與解壓總位元組上限（防 ZIP 炸彈）
 * - 還原前先完整驗證並將圖片暫存至 `.restore_staging_*`，確認無誤才寫入資料庫與正式圖檔目錄
 */
class LocalBackupManager(
    private val noteDao: NoteDao,
    private val categoryDao: CategoryDao,
    private val toDoDao: ToDoDao,
    private val reminderDao: ReminderDao,
    private val timeBlockDao: TimeBlockDao,
    private val pomodoroDao: PomodoroDao,
    private val tombstoneDao: SyncTombstoneDao,
    private val syncPreferences: SyncPreferences,
    private val themePreferences: ThemePreferences,
    private val notificationPreferences: NotificationPreferences,
    private val timetablePreferences: TimetablePreferences? = null,
    private val attachmentStore: NoteAttachmentFileStore,
    private val getGlobalWidgetOpacityPercent: () -> Int = { WidgetOpacityLogic.DEFAULT_OPACITY_PERCENT },
    private val onApplyGlobalWidgetOpacityPercent: ((Int) -> Unit)? = null,
    private val withExclusiveLock: suspend (suspend () -> Any?) -> Any? = { it() },
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { it() }
) {
    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> runLocked(block: suspend () -> T): T {
        return withExclusiveLock { block() } as T
    }

    /**
     * 將全部本機資料（含圖片附件、回收桶記事、多學期課表與外觀／通知／小工具透明度設定）匯出為 ZIP 串流
     */
    suspend fun exportBackup(
        outputStream: OutputStream,
        nowMillis: Long = System.currentTimeMillis()
    ): BackupOperationResult = withContext(Dispatchers.IO) {
        runLocked {
            try {
                val categories = categoryDao.getAllCategoriesOnce()
                val notes = noteDao.getAllNotesOnce()
                val todos = toDoDao.getAllToDosOnce()
                val reminders = reminderDao.getAllRemindersOnce()
                val timeBlocks = timeBlockDao.getAllTimeBlocksOnce()
                val pomodoros = pomodoroDao.getAllRecordsOnce()
                val personalization = themePreferences.personalizationFlow.first()
                val notifications = notificationPreferences.getSettingsOnce()
                val widgetOpacity = WidgetOpacityLogic.normalizePercent(getGlobalWidgetOpacityPercent())
                val timetable = timetablePreferences?.getTimetableOnce()
                val syncSettings = syncPreferences.getSyncSettingsOnce()

                val catIdToSyncId = categories.associate { it.id to it.syncId }
                val todoIdToSyncId = todos.associate { it.id to it.syncId }
                val documents = mutableListOf<CloudSyncDocument>()
                val imagesToPack = linkedSetOf<String>()
                var skippedMissingImages = 0

                categories.forEach { documents += SyncDocumentMapper.toDocument(it) }
                notes.forEach { note ->
                    val existingNames = mutableListOf<String>()
                    SyncDocumentMapper.extractLocalImageFileNames(note.imagePaths).forEach { fileName ->
                        if (attachmentStore.exists(fileName)) {
                            existingNames += fileName
                            imagesToPack += fileName
                        } else {
                            skippedMissingImages++
                        }
                    }
                    documents += SyncDocumentMapper.toDocument(
                        note = note,
                        categorySyncId = note.categoryId?.let { catIdToSyncId[it] },
                        overrideImageFileNames = existingNames
                    )
                }
                todos.forEach { documents += SyncDocumentMapper.toDocument(it) }
                reminders.forEach { reminder ->
                    documents += SyncDocumentMapper.toDocument(
                        reminder = reminder,
                        linkedToDoSyncId = reminder.linkedToDoId?.let { todoIdToSyncId[it] }
                    )
                }
                timeBlocks.forEach { documents += SyncDocumentMapper.toDocument(it) }
                pomodoros.forEach { documents += SyncDocumentMapper.toDocument(it) }

                val settingsTimestamp = syncSettings.settingsUpdatedAt.takeIf { it > 0L } ?: nowMillis
                documents += CloudSyncDocument(
                    entityType = SyncEntityType.SETTINGS,
                    syncId = "global",
                    updatedAt = settingsTimestamp,
                    isDeleted = false,
                    payload = SyncDocumentMapper.buildSettingsPayload(
                        personalization = personalization,
                        notificationSettings = notifications,
                        widgetGlobalOpacityPercent = widgetOpacity
                    )
                )

                val hasTimetable = timetable != null && (timetable.updatedAt > 0L || timetable.courses.isNotEmpty())
                if (timetable != null && hasTimetable) {
                    documents += CloudSyncDocument(
                        entityType = SyncEntityType.TIMETABLE,
                        syncId = "global",
                        updatedAt = timetable.updatedAt.takeIf { it > 0L } ?: nowMillis,
                        isDeleted = false,
                        payload = TimetableCodec.toCloudPayload(timetable)
                    )
                }

                val manifest = BackupManifest(
                    version = BACKUP_FORMAT_VERSION,
                    appVersion = BACKUP_APP_VERSION,
                    createdAt = nowMillis,
                    notesCount = notes.size,
                    categoriesCount = categories.size,
                    todosCount = todos.size,
                    remindersCount = reminders.size,
                    timeBlocksCount = timeBlocks.size,
                    pomodorosCount = pomodoros.size,
                    imagesCount = imagesToPack.size,
                    hasTimetable = hasTimetable,
                    hasSettings = true,
                    widgetGlobalOpacityPercent = widgetOpacity
                )

                val manifestBytes = serializeManifest(manifest).toByteArray(Charsets.UTF_8)
                val snapshotBytes = GoogleDriveSyncPayloadSerializer
                    .serializeSnapshot(documents, snapshotUpdatedAt = nowMillis)
                    .toByteArray(Charsets.UTF_8)

                var packedImages = 0
                ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
                    writeZipEntry(zos, ENTRY_MANIFEST, manifestBytes)
                    writeZipEntry(zos, ENTRY_SNAPSHOT, snapshotBytes)
                    imagesToPack.forEach { fileName ->
                        val imageFile = attachmentStore.resolveFile(fileName) ?: return@forEach
                        if (!imageFile.exists() || !imageFile.isFile) return@forEach
                        zos.putNextEntry(ZipEntry("$IMAGE_ENTRY_PREFIX$fileName"))
                        imageFile.inputStream().buffered().use { input ->
                            input.copyTo(zos)
                        }
                        zos.closeEntry()
                        packedImages++
                    }
                }

                val message = buildString {
                    append("已匯出備份：共 ${manifest.totalRecordsCount} 筆資料、$packedImages 張圖片")
                    if (skippedMissingImages > 0) {
                        append("（略過 $skippedMissingImages 張本機遺失圖檔）")
                    }
                }
                BackupOperationResult(
                    succeeded = true,
                    message = message,
                    exportedRecordsCount = manifest.totalRecordsCount,
                    exportedImagesCount = packedImages
                )
            } catch (e: Exception) {
                BackupOperationResult(
                    succeeded = false,
                    message = "匯出備份失敗：${e.localizedMessage ?: "無法寫入檔案"}"
                )
            }
        }
    }

    /**
     * 讀取並驗證 ZIP 備份檔內容（不寫入任何本機資料），回傳供二次確認對話框顯示之實際筆數摘要
     */
    suspend fun inspectBackup(inputStream: InputStream): Result<BackupPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = readArchive(inputStream = inputStream, stagingDir = null)
            BackupPreview(
                manifest = parsed.manifest,
                missingImageNames = parsed.missingImageNames
            )
        }
    }

    /**
     * 依指定模式還原 ZIP 備份檔；所有項目與安全上限於改動本機資料前完成驗證
     */
    suspend fun restoreBackup(
        inputStream: InputStream,
        mode: BackupRestoreMode,
        nowMillis: Long = System.currentTimeMillis()
    ): BackupOperationResult = withContext(Dispatchers.IO) {
        runLocked {
            val stagingDir = File(attachmentStore.ensureDirectory(), ".restore_staging_${UUID.randomUUID()}")
            val newlyInstalledImageNames = mutableListOf<String>()
            try {
                if (!stagingDir.mkdirs()) {
                    return@runLocked BackupOperationResult(
                        succeeded = false,
                        message = "還原失敗：無法建立暫存解壓目錄"
                    )
                }
                val parsed = readArchive(inputStream = inputStream, stagingDir = stagingDir)
                val activeDocs = parsed.documents.filter { !it.isDeleted }
                val categories = activeDocs.filter { it.entityType == SyncEntityType.CATEGORY }
                val notes = activeDocs.filter { it.entityType == SyncEntityType.NOTE }
                val todos = activeDocs.filter { it.entityType == SyncEntityType.TODO }
                val reminders = activeDocs.filter { it.entityType == SyncEntityType.REMINDER }
                val timeBlocks = activeDocs.filter { it.entityType == SyncEntityType.TIME_BLOCK }
                val pomodoros = activeDocs.filter { it.entityType == SyncEntityType.POMODORO }
                val settingsDoc = activeDocs.lastOrNull { it.entityType == SyncEntityType.SETTINGS }
                val timetableDoc = activeDocs.lastOrNull { it.entityType == SyncEntityType.TIMETABLE }

                var restoredRecords = 0
                var restoredImages = 0
                var skippedOlder = 0
                val removedReminderIds = mutableListOf<Int>()
                val candidateOrphanImageNames = linkedSetOf<String>()

                fun installStagedImageIfMissing(fileName: String): String? {
                    if (!NoteAttachmentFileStore.isSafeFileName(fileName)) return null
                    if (attachmentStore.exists(fileName)) {
                        return attachmentStore.resolveFile(fileName)?.absolutePath
                    }
                    val stagedFile = File(stagingDir, fileName)
                    if (!stagedFile.exists() || !stagedFile.isFile) return null
                    val targetPath = attachmentStore.writeBytesAtomically(fileName, stagedFile.readBytes())
                    if (targetPath != null) {
                        newlyInstalledImageNames += fileName
                        restoredImages++
                    }
                    return targetPath
                }

                // 先行寫入備份中所含之圖片附件，避免資料庫先指向尚未落盤之檔案
                val allReferencedNoteImages = notes.flatMapTo(linkedSetOf()) { doc ->
                    SyncDocumentMapper.extractPayloadImageFileNames(doc.payload).orEmpty()
                }
                allReferencedNoteImages.forEach { fileName ->
                    installStagedImageIfMissing(fileName)
                }

                runInTransaction {
                    when (mode) {
                        BackupRestoreMode.REPLACE -> {
                            val oldCategories = categoryDao.getAllCategoriesOnce()
                            val oldNotes = noteDao.getAllNotesOnce()
                            val oldToDos = toDoDao.getAllToDosOnce()
                            val oldReminders = reminderDao.getAllRemindersOnce()
                            val oldTimeBlocks = timeBlockDao.getAllTimeBlocksOnce()
                            val oldPomodoros = pomodoroDao.getAllRecordsOnce()
                            val oldTombstones = tombstoneDao.getAllTombstonesOnce()

                            removedReminderIds += oldReminders.map { it.id }
                            oldNotes.forEach { candidateOrphanImageNames += SyncDocumentMapper.extractLocalImageFileNames(it.imagePaths) }
                            candidateOrphanImageNames += attachmentStore.listFileNames()

                            // 依外鍵安全順序清除既有資料列
                            oldTombstones.forEach { tombstoneDao.deleteTombstone(it.entityType, it.syncId) }
                            oldReminders.forEach { reminderDao.deleteBySyncId(it.syncId) }
                            oldToDos.forEach { toDoDao.deleteBySyncId(it.syncId) }
                            oldNotes.forEach { noteDao.deleteBySyncId(it.syncId) }
                            oldCategories.forEach { categoryDao.deleteBySyncId(it.syncId) }
                            oldTimeBlocks.forEach { timeBlockDao.deleteBySyncId(it.syncId) }
                            oldPomodoros.forEach { pomodoroDao.deleteBySyncId(it.syncId) }

                            // 為未包含於備份檔中的舊項目寫入刪除墓碑，防止下次雲端自動同步誤復原
                            suspend fun recordMissingTombstones(
                                type: SyncEntityType,
                                oldIds: List<String>,
                                incomingIds: Set<String>
                            ) {
                                oldIds.forEach { oldSyncId ->
                                    if (oldSyncId !in incomingIds) {
                                        tombstoneDao.upsertTombstone(
                                            SyncTombstone(entityType = type, syncId = oldSyncId, deletedAt = nowMillis)
                                        )
                                    }
                                }
                            }
                            recordMissingTombstones(SyncEntityType.CATEGORY, oldCategories.map { it.syncId }, categories.mapTo(hashSetOf()) { it.syncId })
                            recordMissingTombstones(SyncEntityType.NOTE, oldNotes.map { it.syncId }, notes.mapTo(hashSetOf()) { it.syncId })
                            recordMissingTombstones(SyncEntityType.TODO, oldToDos.map { it.syncId }, todos.mapTo(hashSetOf()) { it.syncId })
                            recordMissingTombstones(SyncEntityType.REMINDER, oldReminders.map { it.syncId }, reminders.mapTo(hashSetOf()) { it.syncId })
                            recordMissingTombstones(SyncEntityType.TIME_BLOCK, oldTimeBlocks.map { it.syncId }, timeBlocks.mapTo(hashSetOf()) { it.syncId })
                            recordMissingTombstones(SyncEntityType.POMODORO, oldPomodoros.map { it.syncId }, pomodoros.mapTo(hashSetOf()) { it.syncId })

                            // 1. 分類
                            categories.forEach { doc ->
                                val incoming = SyncDocumentMapper.toCategory(
                                    document = doc,
                                    existingId = 0,
                                    syncStatus = SyncStatus.PENDING_UPLOAD,
                                    overrideUpdatedAt = nowMillis
                                ) ?: return@forEach
                                if (categoryDao.getCategoryByName(incoming.name) == null) {
                                    categoryDao.insertCategory(incoming)
                                    restoredRecords++
                                }
                            }
                            val catSyncIdToId = categoryDao.getAllCategoriesOnce().associate { it.syncId to it.id }

                            // 2. 記事
                            notes.forEach { doc ->
                                val resolvedPaths = SyncDocumentMapper.extractPayloadImageFileNames(doc.payload)
                                    .orEmpty()
                                    .mapNotNull { name -> attachmentStore.resolveFile(name)?.takeIf { it.exists() }?.absolutePath }
                                noteDao.insertNote(
                                    SyncDocumentMapper.toNote(
                                        document = doc,
                                        existingId = 0,
                                        catSyncIdToId = catSyncIdToId,
                                        resolvedImagePaths = resolvedPaths,
                                        syncStatus = SyncStatus.PENDING_UPLOAD,
                                        overrideUpdatedAt = nowMillis
                                    )
                                )
                                restoredRecords++
                            }

                            // 3. 待辦
                            todos.forEach { doc ->
                                val incoming = SyncDocumentMapper.toToDo(
                                    document = doc,
                                    existingId = 0,
                                    syncStatus = SyncStatus.PENDING_UPLOAD,
                                    overrideUpdatedAt = nowMillis
                                ) ?: return@forEach
                                toDoDao.insertToDo(incoming)
                                restoredRecords++
                            }
                            val todoSyncIdToId = toDoDao.getAllToDosOnce().associate { it.syncId to it.id }

                            // 4. 提醒
                            reminders.forEach { doc ->
                                val incoming = SyncDocumentMapper.toReminder(
                                    document = doc,
                                    existingId = 0,
                                    todoSyncIdToId = todoSyncIdToId,
                                    syncStatus = SyncStatus.PENDING_UPLOAD,
                                    overrideUpdatedAt = nowMillis
                                ) ?: return@forEach
                                reminderDao.insertReminder(incoming)
                                restoredRecords++
                            }

                            // 5. 時間規劃表
                            timeBlocks.forEach { doc ->
                                val incoming = SyncDocumentMapper.toTimeBlock(
                                    document = doc,
                                    existingId = 0,
                                    syncStatus = SyncStatus.PENDING_UPLOAD,
                                    overrideUpdatedAt = nowMillis
                                ) ?: return@forEach
                                timeBlockDao.insertTimeBlock(incoming)
                                restoredRecords++
                            }

                            // 6. 番茄鐘
                            pomodoros.forEach { doc ->
                                val incoming = SyncDocumentMapper.toPomodoroRecord(
                                    document = doc,
                                    existingId = 0,
                                    syncStatus = SyncStatus.PENDING_UPLOAD,
                                    overrideUpdatedAt = nowMillis
                                ) ?: return@forEach
                                pomodoroDao.insertRecord(incoming)
                                restoredRecords++
                            }
                        }

                        BackupRestoreMode.MERGE -> {
                            // 1. 分類
                            val localCategoriesBySync = categoryDao.getAllCategoriesOnce().associateBy { it.syncId }
                            categories.forEach { doc ->
                                val existing = localCategoriesBySync[doc.syncId]
                                if (existing == null) {
                                    val incoming = SyncDocumentMapper.toCategory(doc, existingId = 0, syncStatus = SyncStatus.PENDING_UPLOAD) ?: return@forEach
                                    val sameName = categoryDao.getCategoryByName(incoming.name)
                                    if (sameName == null) {
                                        categoryDao.insertCategory(incoming)
                                        tombstoneDao.deleteTombstone(SyncEntityType.CATEGORY, doc.syncId)
                                        restoredRecords++
                                    } else if (incoming.updatedAt > sameName.updatedAt) {
                                        categoryDao.updateCategory(
                                            sameName.copy(
                                                color = incoming.color,
                                                updatedAt = incoming.updatedAt,
                                                syncStatus = SyncStatus.PENDING_UPLOAD
                                            )
                                        )
                                        restoredRecords++
                                    } else {
                                        skippedOlder++
                                    }
                                } else if (doc.updatedAt > existing.updatedAt) {
                                    val incoming = SyncDocumentMapper.toCategory(doc, existingId = existing.id, syncStatus = SyncStatus.PENDING_UPLOAD) ?: return@forEach
                                    categoryDao.updateCategory(incoming)
                                    tombstoneDao.deleteTombstone(SyncEntityType.CATEGORY, doc.syncId)
                                    restoredRecords++
                                } else {
                                    skippedOlder++
                                }
                            }
                            val catSyncIdToId = categoryDao.getAllCategoriesOnce().associate { it.syncId to it.id }

                            // 2. 記事
                            val localNotesBySync = noteDao.getAllNotesOnce().associateBy { it.syncId }
                            notes.forEach { doc ->
                                val existing = localNotesBySync[doc.syncId]
                                val payloadNames = SyncDocumentMapper.extractPayloadImageFileNames(doc.payload)
                                if (existing == null) {
                                    val resolvedPaths = payloadNames.orEmpty()
                                        .mapNotNull { name -> attachmentStore.resolveFile(name)?.takeIf { it.exists() }?.absolutePath }
                                    noteDao.insertNote(
                                        SyncDocumentMapper.toNote(
                                            document = doc,
                                            existingId = 0,
                                            catSyncIdToId = catSyncIdToId,
                                            resolvedImagePaths = resolvedPaths,
                                            syncStatus = SyncStatus.PENDING_UPLOAD
                                        )
                                    )
                                    tombstoneDao.deleteTombstone(SyncEntityType.NOTE, doc.syncId)
                                    restoredRecords++
                                } else if (doc.updatedAt > existing.updatedAt) {
                                    val resolvedPaths = if (payloadNames == null) {
                                        existing.imagePaths
                                    } else {
                                        val keepSet = payloadNames.toSet()
                                        candidateOrphanImageNames += SyncDocumentMapper.extractLocalImageFileNames(existing.imagePaths)
                                            .filter { it !in keepSet }
                                        payloadNames.mapNotNull { name ->
                                            attachmentStore.resolveFile(name)?.takeIf { it.exists() }?.absolutePath
                                        }
                                    }
                                    noteDao.updateNote(
                                        SyncDocumentMapper.toNote(
                                            document = doc,
                                            existingId = existing.id,
                                            catSyncIdToId = catSyncIdToId,
                                            resolvedImagePaths = resolvedPaths,
                                            syncStatus = SyncStatus.PENDING_UPLOAD
                                        )
                                    )
                                    tombstoneDao.deleteTombstone(SyncEntityType.NOTE, doc.syncId)
                                    restoredRecords++
                                } else {
                                    skippedOlder++
                                }
                            }

                            // 3. 待辦
                            val localToDosBySync = toDoDao.getAllToDosOnce().associateBy { it.syncId }
                            todos.forEach { doc ->
                                val existing = localToDosBySync[doc.syncId]
                                if (existing == null) {
                                    val incoming = SyncDocumentMapper.toToDo(doc, existingId = 0, syncStatus = SyncStatus.PENDING_UPLOAD) ?: return@forEach
                                    toDoDao.insertToDo(incoming)
                                    tombstoneDao.deleteTombstone(SyncEntityType.TODO, doc.syncId)
                                    restoredRecords++
                                } else if (doc.updatedAt > existing.updatedAt) {
                                    val incoming = SyncDocumentMapper.toToDo(doc, existingId = existing.id, syncStatus = SyncStatus.PENDING_UPLOAD) ?: return@forEach
                                    toDoDao.updateToDo(incoming)
                                    tombstoneDao.deleteTombstone(SyncEntityType.TODO, doc.syncId)
                                    restoredRecords++
                                } else {
                                    skippedOlder++
                                }
                            }
                            val todoSyncIdToId = toDoDao.getAllToDosOnce().associate { it.syncId to it.id }

                            // 4. 提醒
                            val localRemindersBySync = reminderDao.getAllRemindersOnce().associateBy { it.syncId }
                            reminders.forEach { doc ->
                                val existing = localRemindersBySync[doc.syncId]
                                if (existing == null) {
                                    val incoming = SyncDocumentMapper.toReminder(doc, existingId = 0, todoSyncIdToId = todoSyncIdToId, syncStatus = SyncStatus.PENDING_UPLOAD) ?: return@forEach
                                    reminderDao.insertReminder(incoming)
                                    tombstoneDao.deleteTombstone(SyncEntityType.REMINDER, doc.syncId)
                                    restoredRecords++
                                } else if (doc.updatedAt > existing.updatedAt) {
                                    val incoming = SyncDocumentMapper.toReminder(doc, existingId = existing.id, todoSyncIdToId = todoSyncIdToId, syncStatus = SyncStatus.PENDING_UPLOAD) ?: return@forEach
                                    removedReminderIds += existing.id
                                    reminderDao.updateReminder(incoming)
                                    tombstoneDao.deleteTombstone(SyncEntityType.REMINDER, doc.syncId)
                                    restoredRecords++
                                } else {
                                    skippedOlder++
                                }
                            }

                            // 5. 時間規劃表
                            val localBlocksBySync = timeBlockDao.getAllTimeBlocksOnce().associateBy { it.syncId }
                            timeBlocks.forEach { doc ->
                                val existing = localBlocksBySync[doc.syncId]
                                if (existing == null) {
                                    val incoming = SyncDocumentMapper.toTimeBlock(doc, existingId = 0, syncStatus = SyncStatus.PENDING_UPLOAD) ?: return@forEach
                                    timeBlockDao.insertTimeBlock(incoming)
                                    tombstoneDao.deleteTombstone(SyncEntityType.TIME_BLOCK, doc.syncId)
                                    restoredRecords++
                                } else if (doc.updatedAt > existing.updatedAt) {
                                    val incoming = SyncDocumentMapper.toTimeBlock(doc, existingId = existing.id, syncStatus = SyncStatus.PENDING_UPLOAD) ?: return@forEach
                                    timeBlockDao.updateTimeBlock(incoming)
                                    tombstoneDao.deleteTombstone(SyncEntityType.TIME_BLOCK, doc.syncId)
                                    restoredRecords++
                                } else {
                                    skippedOlder++
                                }
                            }

                            // 6. 番茄鐘（無單獨 update 方法，以 deleteBySyncId + insertRecord 覆寫）
                            val localPomodorosBySync = pomodoroDao.getAllRecordsOnce().associateBy { it.syncId }
                            pomodoros.forEach { doc ->
                                val existing = localPomodorosBySync[doc.syncId]
                                if (existing == null) {
                                    val incoming = SyncDocumentMapper.toPomodoroRecord(doc, existingId = 0, syncStatus = SyncStatus.PENDING_UPLOAD) ?: return@forEach
                                    pomodoroDao.insertRecord(incoming)
                                    tombstoneDao.deleteTombstone(SyncEntityType.POMODORO, doc.syncId)
                                    restoredRecords++
                                } else if (doc.updatedAt > existing.updatedAt) {
                                    val incoming = SyncDocumentMapper.toPomodoroRecord(doc, existingId = existing.id, syncStatus = SyncStatus.PENDING_UPLOAD) ?: return@forEach
                                    pomodoroDao.deleteBySyncId(existing.syncId)
                                    pomodoroDao.insertRecord(incoming)
                                    tombstoneDao.deleteTombstone(SyncEntityType.POMODORO, doc.syncId)
                                    restoredRecords++
                                } else {
                                    skippedOlder++
                                }
                            }
                        }
                    }
                }

                // 還原外觀、通知與小工具全域透明度設定
                if (settingsDoc != null) {
                    val currentSync = syncPreferences.getSyncSettingsOnce()
                    val shouldApply = mode == BackupRestoreMode.REPLACE ||
                        currentSync.settingsUpdatedAt == 0L ||
                        settingsDoc.updatedAt > currentSync.settingsUpdatedAt
                    if (shouldApply) {
                        val fallbackPersonalization = themePreferences.personalizationFlow.first()
                        val fallbackNotifications = notificationPreferences.getSettingsOnce()
                        val parsedSettings = SyncDocumentMapper.parseSettingsPayload(
                            payload = settingsDoc.payload,
                            fallbackPersonalization = fallbackPersonalization,
                            fallbackNotifications = fallbackNotifications
                        )
                        themePreferences.applyPersonalization(parsedSettings.personalization)
                        notificationPreferences.applySettings(parsedSettings.notificationSettings)
                        parsedSettings.widgetGlobalOpacityPercent?.let { opacity ->
                            onApplyGlobalWidgetOpacityPercent?.invoke(opacity)
                        }
                        val effectiveTime = if (mode == BackupRestoreMode.REPLACE) nowMillis else settingsDoc.updatedAt.coerceAtLeast(1L)
                        syncPreferences.markSettingsPending(effectiveTime)
                    }
                }

                // 還原多學期課表
                if (timetableDoc != null && timetablePreferences != null) {
                    val currentTimetable = timetablePreferences.getTimetableOnce()
                    val shouldApply = mode == BackupRestoreMode.REPLACE ||
                        currentTimetable.updatedAt == 0L ||
                        timetableDoc.updatedAt > currentTimetable.updatedAt
                    if (shouldApply) {
                        val state = TimetableCodec.stateFromCloudPayload(timetableDoc.payload)
                        val effectiveTime = if (mode == BackupRestoreMode.REPLACE) nowMillis else timetableDoc.updatedAt.coerceAtLeast(1L)
                        timetablePreferences.applyRemoteTimetableState(
                            remoteState = state,
                            remoteUpdatedAt = effectiveTime,
                            syncPending = true
                        )
                    }
                }

                // 資料庫提交成功後，清理不再被任何存活記事引用之舊圖檔（含 MERGE 時因版本較舊而未採用的新寫入圖檔）
                candidateOrphanImageNames += newlyInstalledImageNames
                if (candidateOrphanImageNames.isNotEmpty()) {
                    val survivingNames = noteDao.getAllNotesOnce()
                        .flatMapTo(hashSetOf()) { SyncDocumentMapper.extractLocalImageFileNames(it.imagePaths) }
                    val unusedNewlyInstalled = newlyInstalledImageNames.count { it !in survivingNames }
                    attachmentStore.deleteByFileNames(candidateOrphanImageNames.filter { it !in survivingNames })
                    restoredImages = (restoredImages - unusedNewlyInstalled).coerceAtLeast(0)
                }

                val modeLabel = if (mode == BackupRestoreMode.REPLACE) "完整覆蓋" else "合併"
                val message = buildString {
                    append("${modeLabel}還原完成：套用 $restoredRecords 筆資料、$restoredImages 張圖片")
                    if (skippedOlder > 0) {
                        append("（保留本機較新 $skippedOlder 筆）")
                    }
                }
                BackupOperationResult(
                    succeeded = true,
                    message = message,
                    restoredRecordsCount = restoredRecords,
                    restoredImagesCount = restoredImages,
                    skippedOlderCount = skippedOlder,
                    removedReminderIds = removedReminderIds.distinct()
                )
            } catch (e: Exception) {
                // 若資料庫寫入中途失敗，回滾本次新寫入的暫存圖檔，不影響原資料
                if (newlyInstalledImageNames.isNotEmpty()) {
                    attachmentStore.deleteByFileNames(newlyInstalledImageNames)
                }
                BackupOperationResult(
                    succeeded = false,
                    message = "還原備份失敗：${e.localizedMessage ?: "檔案格式不正確或已損毀"}"
                )
            } finally {
                runCatching { stagingDir.deleteRecursively() }
            }
        }
    }

    private data class ParsedArchive(
        val manifest: BackupManifest,
        val documents: List<CloudSyncDocument>,
        val missingImageNames: List<String>
    )

    private fun readArchive(inputStream: InputStream, stagingDir: File?): ParsedArchive {
        var entryCount = 0
        var totalUncompressedBytes = 0L
        var manifestJson: String? = null
        var snapshotJson: String? = null
        val availableImages = linkedSetOf<String>()

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw IllegalArgumentException("備份檔內含過多項目（上限 $MAX_ZIP_ENTRIES 筆）")
                }
                val rawName = entry.name
                if (rawName.contains("..") || rawName.contains('\\') || rawName.startsWith('/')) {
                    throw IllegalArgumentException("偵測到不安全的壓縮路徑，已拒絕還原")
                }
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                when {
                    rawName == ENTRY_MANIFEST -> {
                        val bytes = readBoundedBytes(zis, MAX_JSON_BYTES, MAX_TOTAL_UNCOMPRESSED_BYTES - totalUncompressedBytes)
                        totalUncompressedBytes += bytes.size
                        manifestJson = bytes.toString(Charsets.UTF_8)
                    }

                    rawName == ENTRY_SNAPSHOT -> {
                        val bytes = readBoundedBytes(zis, MAX_JSON_BYTES, MAX_TOTAL_UNCOMPRESSED_BYTES - totalUncompressedBytes)
                        totalUncompressedBytes += bytes.size
                        snapshotJson = bytes.toString(Charsets.UTF_8)
                    }

                    rawName.startsWith(IMAGE_ENTRY_PREFIX) -> {
                        if (availableImages.size >= MAX_IMAGE_ENTRIES) {
                            throw IllegalArgumentException("備份檔圖片數量超過上限（$MAX_IMAGE_ENTRIES 張）")
                        }
                        val fileName = rawName.removePrefix(IMAGE_ENTRY_PREFIX)
                        if (!NoteAttachmentFileStore.isSafeFileName(fileName)) {
                            throw IllegalArgumentException("偵測到不合法的圖片檔名：$fileName")
                        }
                        val remainingTotal = MAX_TOTAL_UNCOMPRESSED_BYTES - totalUncompressedBytes
                        val limit = minOf(MAX_SINGLE_IMAGE_BYTES, remainingTotal)
                        val written = if (stagingDir != null) {
                            val target = File(stagingDir, fileName)
                            FileOutputStream(target).buffered().use { out ->
                                copyBounded(zis, out, limit)
                            }
                        } else {
                            drainBounded(zis, limit)
                        }
                        totalUncompressedBytes += written
                        if (written > 0L) {
                            availableImages += fileName
                        }
                    }

                    else -> {
                        // 忽略未知的非核心中繼檔案（仍受總大小與路徑檢核限制）
                        totalUncompressedBytes += drainBounded(zis, MAX_TOTAL_UNCOMPRESSED_BYTES - totalUncompressedBytes)
                    }
                }
                zis.closeEntry()
            }
        }

        val declaredManifest = manifestJson?.let { parseAndValidateManifest(it) }
        val rawSnapshot = snapshotJson?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("備份檔缺少 snapshot.json，請確認是否為 DayFlow 備份 ZIP")
        val documents = GoogleDriveSyncPayloadSerializer.deserializeSnapshot(rawSnapshot)
        if (documents.isEmpty() && declaredManifest == null) {
            throw IllegalArgumentException("備份檔格式不正確或無任何可還原資料")
        }

        val activeDocs = documents.filter { !it.isDeleted }
        val referencedImages = activeDocs
            .filter { it.entityType == SyncEntityType.NOTE }
            .flatMapTo(linkedSetOf()) { SyncDocumentMapper.extractPayloadImageFileNames(it.payload).orEmpty() }
        val missingImages = referencedImages.filter { it !in availableImages }
        val settingsDoc = activeDocs.lastOrNull { it.entityType == SyncEntityType.SETTINGS }
        val widgetOpacity = (settingsDoc?.payload?.get(SyncDocumentMapper.KEY_WIDGET_GLOBAL_OPACITY) as? Number)
            ?.toInt()
            ?.let { WidgetOpacityLogic.normalizePercent(it) }
            ?: declaredManifest?.widgetGlobalOpacityPercent

        // 以 snapshot.json 實際解析結果為準建立預覽計數，避免 manifest 過期或遭竄改
        val effectiveManifest = BackupManifest(
            version = declaredManifest?.version ?: BACKUP_FORMAT_VERSION,
            appVersion = declaredManifest?.appVersion ?: BACKUP_APP_VERSION,
            createdAt = declaredManifest?.createdAt?.takeIf { it > 0L }
                ?: activeDocs.maxOfOrNull { it.updatedAt }
                ?: 0L,
            notesCount = activeDocs.count { it.entityType == SyncEntityType.NOTE },
            categoriesCount = activeDocs.count { it.entityType == SyncEntityType.CATEGORY },
            todosCount = activeDocs.count { it.entityType == SyncEntityType.TODO },
            remindersCount = activeDocs.count { it.entityType == SyncEntityType.REMINDER },
            timeBlocksCount = activeDocs.count { it.entityType == SyncEntityType.TIME_BLOCK },
            pomodorosCount = activeDocs.count { it.entityType == SyncEntityType.POMODORO },
            imagesCount = availableImages.size,
            hasTimetable = activeDocs.any { it.entityType == SyncEntityType.TIMETABLE },
            hasSettings = settingsDoc != null,
            widgetGlobalOpacityPercent = widgetOpacity
        )
        return ParsedArchive(
            manifest = effectiveManifest,
            documents = documents,
            missingImageNames = missingImages
        )
    }

    private fun writeZipEntry(zos: ZipOutputStream, entryName: String, bytes: ByteArray) {
        zos.putNextEntry(ZipEntry(entryName))
        zos.write(bytes)
        zos.closeEntry()
    }

    private fun readBoundedBytes(input: InputStream, entryLimit: Long, totalRemaining: Long): ByteArray {
        val limit = minOf(entryLimit, totalRemaining)
        if (limit <= 0L) throw IllegalArgumentException("備份檔大小超過安全上限")
        val baos = ByteArrayOutputStream()
        copyBounded(input, baos, limit)
        return baos.toByteArray()
    }

    private fun copyBounded(input: InputStream, output: OutputStream, maxBytes: Long): Long {
        if (maxBytes <= 0L) throw IllegalArgumentException("備份檔大小超過安全上限")
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("備份檔解壓後超過安全大小上限")
            }
            output.write(buffer, 0, read)
        }
        return total
    }

    private fun drainBounded(input: InputStream, maxBytes: Long): Long {
        if (maxBytes <= 0L) throw IllegalArgumentException("備份檔大小超過安全上限")
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("備份檔解壓後超過安全大小上限")
            }
        }
        return total
    }

    private fun serializeManifest(manifest: BackupManifest): String {
        val buffer = Buffer()
        JsonWriter.of(buffer).use { writer ->
            writer.indent = "  "
            writer.beginObject()
            writer.name("format").value(BACKUP_FORMAT_ID)
            writer.name("version").value(manifest.version.toLong())
            writer.name("appVersion").value(manifest.appVersion)
            writer.name("createdAt").value(manifest.createdAt)
            writer.name("notesCount").value(manifest.notesCount.toLong())
            writer.name("categoriesCount").value(manifest.categoriesCount.toLong())
            writer.name("todosCount").value(manifest.todosCount.toLong())
            writer.name("remindersCount").value(manifest.remindersCount.toLong())
            writer.name("timeBlocksCount").value(manifest.timeBlocksCount.toLong())
            writer.name("pomodorosCount").value(manifest.pomodorosCount.toLong())
            writer.name("imagesCount").value(manifest.imagesCount.toLong())
            writer.name("hasTimetable").value(manifest.hasTimetable)
            writer.name("hasSettings").value(manifest.hasSettings)
            manifest.widgetGlobalOpacityPercent?.let {
                writer.name("widgetGlobalOpacityPercent").value(it.toLong())
            }
            writer.endObject()
        }
        return buffer.readUtf8()
    }

    private fun parseAndValidateManifest(json: String): BackupManifest {
        var format: String? = null
        var version = 0
        var appVersion = BACKUP_APP_VERSION
        var createdAt = 0L
        var widgetOpacity: Int? = null
        val buffer = Buffer().writeUtf8(json)
        JsonReader.of(buffer).use { reader ->
            if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
                throw IllegalArgumentException("manifest.json 格式錯誤")
            }
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "format" -> format = readStringOrNull(reader)
                    "version" -> version = readLongOrNull(reader)?.toInt() ?: 0
                    "appVersion" -> appVersion = readStringOrNull(reader) ?: BACKUP_APP_VERSION
                    "createdAt" -> createdAt = readLongOrNull(reader) ?: 0L
                    "widgetGlobalOpacityPercent" -> widgetOpacity = readLongOrNull(reader)?.toInt()
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        }
        if (format != BACKUP_FORMAT_ID) {
            throw IllegalArgumentException("非 DayFlow 備份檔案格式")
        }
        if (version !in 1..BACKUP_FORMAT_VERSION) {
            throw IllegalArgumentException("不支援的備份檔版本（v$version），請先更新 App")
        }
        return BackupManifest(
            version = version,
            appVersion = appVersion,
            createdAt = createdAt,
            widgetGlobalOpacityPercent = widgetOpacity
        )
    }

    private fun readStringOrNull(reader: JsonReader): String? {
        return if (reader.peek() == JsonReader.Token.NULL) {
            reader.nextNull<Any>()
            null
        } else {
            reader.nextString()
        }
    }

    private fun readLongOrNull(reader: JsonReader): Long? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Any>()
                null
            }

            JsonReader.Token.NUMBER -> reader.nextString().toLongOrNull()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    companion object {
        const val ENTRY_MANIFEST = "manifest.json"
        const val ENTRY_SNAPSHOT = "snapshot.json"
        const val IMAGE_ENTRY_PREFIX = "images/"

        private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 200L * 1024L * 1024L
        private const val MAX_JSON_BYTES = 20L * 1024L * 1024L
        private const val MAX_SINGLE_IMAGE_BYTES = NoteAttachmentFileStore.MAX_ATTACHMENT_BYTES
        private const val MAX_IMAGE_ENTRIES = 500
        private const val MAX_ZIP_ENTRIES = 600

        /**
         * 產生預設本機備份檔名（例如 `DayFlow_Backup_20261217_1005.zip`）
         */
        fun buildDefaultFileName(nowMillis: Long = System.currentTimeMillis()): String {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(nowMillis))
            return "DayFlow_Backup_$stamp.zip"
        }
    }
}
