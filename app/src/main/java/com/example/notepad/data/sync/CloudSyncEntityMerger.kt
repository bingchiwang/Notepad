package com.example.notepad.data.sync

import com.example.notepad.data.local.NoteAttachmentFileStore
import com.example.notepad.data.local.dao.CategoryDao
import com.example.notepad.data.local.dao.NoteDao
import com.example.notepad.data.local.dao.PomodoroDao
import com.example.notepad.data.local.dao.ReminderDao
import com.example.notepad.data.local.dao.TimeBlockDao
import com.example.notepad.data.local.dao.ToDoDao
import com.example.notepad.data.local.entity.Category
import com.example.notepad.data.local.entity.Note
import com.example.notepad.data.local.entity.PomodoroRecord
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.SyncEntityType
import com.example.notepad.data.local.entity.SyncStatus
import com.example.notepad.data.local.entity.SyncTombstone
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.local.entity.TimetableCodec
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.data.preferences.SyncPreferences
import com.example.notepad.data.preferences.SyncSettings
import com.example.notepad.data.preferences.ThemePreferences
import com.example.notepad.data.preferences.TimetablePreferences
import kotlinx.coroutines.flow.first

/**
 * 雲端同步各資料實體（分類／記事／待辦／提醒／排程／番茄鐘／設定／課表）雙向 LWW 合併引擎
 *
 * 由 [CloudSyncManager] 委派執行，維持各資料表合併演算法與主同步協調流程之單一職責分離。
 */
internal class CloudSyncEntityMerger(
    private val noteDao: NoteDao,
    private val categoryDao: CategoryDao,
    private val toDoDao: ToDoDao,
    private val reminderDao: ReminderDao,
    private val timeBlockDao: TimeBlockDao,
    private val pomodoroDao: PomodoroDao,
    private val syncPreferences: SyncPreferences,
    private val themePreferences: ThemePreferences,
    private val notificationPreferences: NotificationPreferences,
    private val onReminderSyncedFromCloud: (suspend (reminder: Reminder, isDeleted: Boolean) -> Unit)? = null,
    private val timetablePreferences: TimetablePreferences? = null,
    private val attachmentStore: NoteAttachmentFileStore? = null,
    private val getGlobalWidgetOpacityPercent: () -> Int,
    private val onApplyGlobalWidgetOpacityPercent: ((Int) -> Unit)? = null
) {
    internal data class MergeAccumulator(
        val docsToUpload: MutableList<CloudSyncDocument> = mutableListOf(),
        val syncedIdsToMark: MutableList<String> = mutableListOf(),
        val tombstonesToClear: MutableList<SyncTombstone> = mutableListOf(),
        var downloaded: Int = 0,
        var deleted: Int = 0,
        var conflicts: Int = 0
    )

    suspend fun mergeCategories(
        remoteByDocId: Map<String, CloudSyncDocument>,
        tombstoneByKey: Map<String, SyncTombstone>
    ): MergeAccumulator {
        val acc = MergeAccumulator()
        val locals = categoryDao.getAllCategoriesOnce()
        val localBySyncId = locals.associateBy { it.syncId }

        for (local in locals) {
            val docId = "${SyncEntityType.CATEGORY.value}_${local.syncId}"
            val remote = remoteByDocId[docId]
            if (remote == null) {
                if (local.syncStatus == SyncStatus.PENDING_UPLOAD) {
                    acc.docsToUpload += local.toCloudDocument()
                    acc.syncedIdsToMark += local.syncId
                } else {
                    acc.docsToUpload += local.toCloudDocument()
                }
            } else {
                val decision = SyncConflictResolver.resolveEntityConflict(
                    localUpdatedAt = local.updatedAt,
                    localSyncStatus = local.syncStatus,
                    remoteUpdatedAt = remote.updatedAt,
                    remoteIsDeleted = remote.isDeleted
                )
                when (decision) {
                    EntityConflictDecision.KEEP_LOCAL_AND_UPLOAD -> {
                        if (local.syncStatus == SyncStatus.PENDING_UPLOAD && !remote.isDeleted && local.updatedAt != remote.updatedAt) {
                            acc.conflicts++
                        }
                        acc.docsToUpload += local.toCloudDocument()
                        acc.syncedIdsToMark += local.syncId
                    }

                    EntityConflictDecision.ACCEPT_REMOTE -> {
                        if (local.syncStatus == SyncStatus.PENDING_UPLOAD) acc.conflicts++
                        val updated = remote.toCategory(existingId = local.id)
                        if (updated != null) {
                            categoryDao.updateCategory(updated)
                            acc.downloaded++
                        }
                    }

                    EntityConflictDecision.DELETE_LOCAL -> {
                        noteDao.clearCategoryFromNotes(local.id, remote.updatedAt)
                        categoryDao.deleteBySyncId(local.syncId)
                        acc.deleted++
                    }

                    EntityConflictDecision.NO_OP -> Unit
                }
            }
        }

        // 處理離線刪除墓碑
        tombstoneByKey.values.filter { it.entityType == SyncEntityType.CATEGORY }.forEach { tombstone ->
            val docId = "${SyncEntityType.CATEGORY.value}_${tombstone.syncId}"
            val remote = remoteByDocId[docId]
            when (SyncConflictResolver.resolveTombstoneConflict(tombstone.deletedAt, remote?.updatedAt, remote?.isDeleted == true)) {
                TombstoneConflictDecision.PUSH_DELETE_AND_CLEAR_TOMBSTONE -> {
                    acc.docsToUpload += CloudSyncDocument(
                        entityType = SyncEntityType.CATEGORY,
                        syncId = tombstone.syncId,
                        updatedAt = tombstone.deletedAt,
                        isDeleted = true
                    )
                    acc.tombstonesToClear += tombstone
                }

                TombstoneConflictDecision.RESURRECT_REMOTE_AND_CLEAR_TOMBSTONE -> {
                    remote?.toCategory(existingId = 0)?.let { restored ->
                        if (categoryDao.getCategoryByName(restored.name) == null) {
                            categoryDao.insertCategory(restored)
                            acc.downloaded++
                            acc.conflicts++
                        }
                    }
                    acc.tombstonesToClear += tombstone
                }
            }
        }

        // 下載僅存在於遠端的新增分類（同時保護分類名稱唯一索引）
        remoteByDocId.values
            .filter { it.entityType == SyncEntityType.CATEGORY && !it.isDeleted }
            .forEach { remote ->
                val key = "${SyncEntityType.CATEGORY.value}_${remote.syncId}"
                if (!localBySyncId.containsKey(remote.syncId) && !tombstoneByKey.containsKey(key)) {
                    val incoming = remote.toCategory(existingId = 0) ?: return@forEach
                    val sameNameLocal = categoryDao.getCategoryByName(incoming.name)
                    if (sameNameLocal == null) {
                        categoryDao.insertCategory(incoming)
                        acc.downloaded++
                    } else if (incoming.updatedAt > sameNameLocal.updatedAt) {
                        categoryDao.updateCategory(
                            sameNameLocal.copy(
                                color = incoming.color,
                                updatedAt = incoming.updatedAt,
                                syncStatus = SyncStatus.SYNCED
                            )
                        )
                        acc.conflicts++
                    }
                }
            }

        return acc
    }

    suspend fun mergeNotes(
        remoteByDocId: Map<String, CloudSyncDocument>,
        tombstoneByKey: Map<String, SyncTombstone>,
        catIdToSyncId: Map<Int, String>,
        catSyncIdToId: Map<String, Int>,
        remoteImageNames: Set<String>?,
        imagesToUpload: MutableSet<String>,
        localRemovedImageNames: MutableSet<String>,
        remoteRemovedImageNames: MutableSet<String>,
        ensureRemoteImagesDownloaded: suspend (Collection<String>) -> Unit
    ): MergeAccumulator {
        val acc = MergeAccumulator()
        val locals = noteDao.getAllNotesOnce()
        val localBySyncId = locals.associateBy { it.syncId }

        suspend fun resolveRemoteImages(
            remotePayload: Map<String, Any?>,
            fallbackLocalPaths: List<String>
        ): List<String> {
            val payloadNames = SyncDocumentMapper.extractPayloadImageFileNames(remotePayload)
            // 舊版快照未包含 imageFileNames 鍵、未掛載附件儲存或遠端後端不支援二進位同步時，保留既有本機路徑避免誤刪
            if (payloadNames == null || attachmentStore == null || remoteImageNames == null) {
                return fallbackLocalPaths
            }
            // 先完成缺失圖檔下載再寫入資料庫，避免 UI 首次繪製出現破圖
            ensureRemoteImagesDownloaded(payloadNames)
            val payloadNameSet = payloadNames.toSet()
            localRemovedImageNames += SyncDocumentMapper.extractLocalImageFileNames(fallbackLocalPaths)
                .filter { it !in payloadNameSet }
            return payloadNames.mapNotNull { attachmentStore.resolveFile(it)?.absolutePath }
        }

        for (local in locals) {
            val docId = "${SyncEntityType.NOTE.value}_${local.syncId}"
            val remote = remoteByDocId[docId]
            val catSyncId = local.categoryId?.let { catIdToSyncId[it] }
            val localImageNames = SyncDocumentMapper.extractLocalImageFileNames(local.imagePaths)

            if (remote == null) {
                acc.docsToUpload += local.toCloudDocument(catSyncId)
                imagesToUpload += localImageNames
                if (local.syncStatus == SyncStatus.PENDING_UPLOAD) acc.syncedIdsToMark += local.syncId
            } else {
                when (SyncConflictResolver.resolveEntityConflict(local.updatedAt, local.syncStatus, remote.updatedAt, remote.isDeleted)) {
                    EntityConflictDecision.KEEP_LOCAL_AND_UPLOAD -> {
                        if (local.syncStatus == SyncStatus.PENDING_UPLOAD && !remote.isDeleted && local.updatedAt != remote.updatedAt) acc.conflicts++
                        acc.docsToUpload += local.toCloudDocument(catSyncId)
                        imagesToUpload += localImageNames
                        val oldRemoteNames = SyncDocumentMapper.extractPayloadImageFileNames(remote.payload).orEmpty()
                        val localNameSet = localImageNames.toSet()
                        remoteRemovedImageNames += oldRemoteNames.filter { it !in localNameSet }
                        acc.syncedIdsToMark += local.syncId
                    }

                    EntityConflictDecision.ACCEPT_REMOTE -> {
                        if (local.syncStatus == SyncStatus.PENDING_UPLOAD) acc.conflicts++
                        val resolvedPaths = resolveRemoteImages(remote.payload, local.imagePaths)
                        val updated = remote.toNote(
                            existingId = local.id,
                            catSyncIdToId = catSyncIdToId,
                            existingImagePaths = resolvedPaths
                        )
                        noteDao.updateNote(updated)
                        acc.downloaded++
                    }

                    EntityConflictDecision.DELETE_LOCAL -> {
                        localRemovedImageNames += localImageNames
                        noteDao.deleteBySyncId(local.syncId)
                        acc.deleted++
                    }

                    EntityConflictDecision.NO_OP -> {
                        if (attachmentStore != null) {
                            val payloadNames = SyncDocumentMapper.extractPayloadImageFileNames(remote.payload)
                            if (payloadNames == null && localImageNames.isNotEmpty()) {
                                // 升級舊版雲端快照：自動補傳本機既有的記事圖片附件
                                acc.docsToUpload += local.toCloudDocument(catSyncId)
                                imagesToUpload += localImageNames
                            } else if (payloadNames != null) {
                                ensureRemoteImagesDownloaded(payloadNames)
                                if (remoteImageNames != null) {
                                    payloadNames.forEach { name ->
                                        if (name !in remoteImageNames && attachmentStore.exists(name)) {
                                            imagesToUpload += name
                                        }
                                    }
                                }
                                if (localImageNames != payloadNames) {
                                    val resolvedPaths = payloadNames.mapNotNull { attachmentStore.resolveFile(it)?.absolutePath }
                                    noteDao.updateNote(local.copy(imagePaths = resolvedPaths, syncStatus = SyncStatus.SYNCED))
                                }
                            }
                        }
                    }
                }
            }
        }

        tombstoneByKey.values.filter { it.entityType == SyncEntityType.NOTE }.forEach { tombstone ->
            val remote = remoteByDocId["${SyncEntityType.NOTE.value}_${tombstone.syncId}"]
            when (SyncConflictResolver.resolveTombstoneConflict(tombstone.deletedAt, remote?.updatedAt, remote?.isDeleted == true)) {
                TombstoneConflictDecision.PUSH_DELETE_AND_CLEAR_TOMBSTONE -> {
                    acc.docsToUpload += CloudSyncDocument(
                        entityType = SyncEntityType.NOTE,
                        syncId = tombstone.syncId,
                        updatedAt = tombstone.deletedAt,
                        isDeleted = true
                    )
                    if (remote != null) {
                        remoteRemovedImageNames += SyncDocumentMapper.extractPayloadImageFileNames(remote.payload).orEmpty()
                    }
                    acc.tombstonesToClear += tombstone
                }

                TombstoneConflictDecision.RESURRECT_REMOTE_AND_CLEAR_TOMBSTONE -> {
                    if (remote != null) {
                        val resolvedPaths = resolveRemoteImages(remote.payload, emptyList())
                        noteDao.insertNote(
                            remote.toNote(
                                existingId = 0,
                                catSyncIdToId = catSyncIdToId,
                                existingImagePaths = resolvedPaths
                            )
                        )
                        acc.downloaded++
                        acc.conflicts++
                    }
                    acc.tombstonesToClear += tombstone
                }
            }
        }

        remoteByDocId.values
            .filter { it.entityType == SyncEntityType.NOTE && !it.isDeleted }
            .forEach { remote ->
                val key = "${SyncEntityType.NOTE.value}_${remote.syncId}"
                if (!localBySyncId.containsKey(remote.syncId) && !tombstoneByKey.containsKey(key)) {
                    val resolvedPaths = resolveRemoteImages(remote.payload, emptyList())
                    noteDao.insertNote(
                        remote.toNote(
                            existingId = 0,
                            catSyncIdToId = catSyncIdToId,
                            existingImagePaths = resolvedPaths
                        )
                    )
                    acc.downloaded++
                }
            }

        return acc
    }

    suspend fun mergeToDos(
        remoteByDocId: Map<String, CloudSyncDocument>,
        tombstoneByKey: Map<String, SyncTombstone>
    ): MergeAccumulator {
        val acc = MergeAccumulator()
        val locals = toDoDao.getAllToDosOnce()
        val localBySyncId = locals.associateBy { it.syncId }

        for (local in locals) {
            val remote = remoteByDocId["${SyncEntityType.TODO.value}_${local.syncId}"]
            if (remote == null) {
                acc.docsToUpload += local.toCloudDocument()
                if (local.syncStatus == SyncStatus.PENDING_UPLOAD) acc.syncedIdsToMark += local.syncId
            } else {
                when (SyncConflictResolver.resolveEntityConflict(local.updatedAt, local.syncStatus, remote.updatedAt, remote.isDeleted)) {
                    EntityConflictDecision.KEEP_LOCAL_AND_UPLOAD -> {
                        if (local.syncStatus == SyncStatus.PENDING_UPLOAD && !remote.isDeleted && local.updatedAt != remote.updatedAt) acc.conflicts++
                        acc.docsToUpload += local.toCloudDocument()
                        acc.syncedIdsToMark += local.syncId
                    }

                    EntityConflictDecision.ACCEPT_REMOTE -> {
                        if (local.syncStatus == SyncStatus.PENDING_UPLOAD) acc.conflicts++
                        remote.toToDo(existingId = local.id)?.let {
                            toDoDao.updateToDo(it)
                            acc.downloaded++
                        }
                    }

                    EntityConflictDecision.DELETE_LOCAL -> {
                        toDoDao.deleteBySyncId(local.syncId)
                        acc.deleted++
                    }

                    EntityConflictDecision.NO_OP -> Unit
                }
            }
        }

        tombstoneByKey.values.filter { it.entityType == SyncEntityType.TODO }.forEach { tombstone ->
            val remote = remoteByDocId["${SyncEntityType.TODO.value}_${tombstone.syncId}"]
            when (SyncConflictResolver.resolveTombstoneConflict(tombstone.deletedAt, remote?.updatedAt, remote?.isDeleted == true)) {
                TombstoneConflictDecision.PUSH_DELETE_AND_CLEAR_TOMBSTONE -> {
                    acc.docsToUpload += CloudSyncDocument(
                        entityType = SyncEntityType.TODO,
                        syncId = tombstone.syncId,
                        updatedAt = tombstone.deletedAt,
                        isDeleted = true
                    )
                    acc.tombstonesToClear += tombstone
                }

                TombstoneConflictDecision.RESURRECT_REMOTE_AND_CLEAR_TOMBSTONE -> {
                    remote?.toToDo(existingId = 0)?.let {
                        toDoDao.insertToDo(it)
                        acc.downloaded++
                        acc.conflicts++
                    }
                    acc.tombstonesToClear += tombstone
                }
            }
        }

        remoteByDocId.values
            .filter { it.entityType == SyncEntityType.TODO && !it.isDeleted }
            .forEach { remote ->
                val key = "${SyncEntityType.TODO.value}_${remote.syncId}"
                if (!localBySyncId.containsKey(remote.syncId) && !tombstoneByKey.containsKey(key)) {
                    remote.toToDo(existingId = 0)?.let {
                        toDoDao.insertToDo(it)
                        acc.downloaded++
                    }
                }
            }

        return acc
    }

    suspend fun mergeReminders(
        remoteByDocId: Map<String, CloudSyncDocument>,
        tombstoneByKey: Map<String, SyncTombstone>,
        todoIdToSyncId: Map<Int, String>,
        todoSyncIdToId: Map<String, Int>
    ): MergeAccumulator {
        val acc = MergeAccumulator()
        val locals = reminderDao.getAllRemindersOnce()
        val localBySyncId = locals.associateBy { it.syncId }

        for (local in locals) {
            val remote = remoteByDocId["${SyncEntityType.REMINDER.value}_${local.syncId}"]
            val linkedSyncId = local.linkedToDoId?.let { todoIdToSyncId[it] }

            if (remote == null) {
                acc.docsToUpload += local.toCloudDocument(linkedSyncId)
                if (local.syncStatus == SyncStatus.PENDING_UPLOAD) acc.syncedIdsToMark += local.syncId
            } else {
                when (SyncConflictResolver.resolveEntityConflict(local.updatedAt, local.syncStatus, remote.updatedAt, remote.isDeleted)) {
                    EntityConflictDecision.KEEP_LOCAL_AND_UPLOAD -> {
                        if (local.syncStatus == SyncStatus.PENDING_UPLOAD && !remote.isDeleted && local.updatedAt != remote.updatedAt) acc.conflicts++
                        acc.docsToUpload += local.toCloudDocument(linkedSyncId)
                        acc.syncedIdsToMark += local.syncId
                    }

                    EntityConflictDecision.ACCEPT_REMOTE -> {
                        if (local.syncStatus == SyncStatus.PENDING_UPLOAD) acc.conflicts++
                        remote.toReminder(existingId = local.id, todoSyncIdToId = todoSyncIdToId)?.let { updated ->
                            reminderDao.updateReminder(updated)
                            onReminderSyncedFromCloud?.invoke(updated, false)
                            acc.downloaded++
                        }
                    }

                    EntityConflictDecision.DELETE_LOCAL -> {
                        onReminderSyncedFromCloud?.invoke(local, true)
                        reminderDao.deleteBySyncId(local.syncId)
                        acc.deleted++
                    }

                    EntityConflictDecision.NO_OP -> Unit
                }
            }
        }

        tombstoneByKey.values.filter { it.entityType == SyncEntityType.REMINDER }.forEach { tombstone ->
            val remote = remoteByDocId["${SyncEntityType.REMINDER.value}_${tombstone.syncId}"]
            when (SyncConflictResolver.resolveTombstoneConflict(tombstone.deletedAt, remote?.updatedAt, remote?.isDeleted == true)) {
                TombstoneConflictDecision.PUSH_DELETE_AND_CLEAR_TOMBSTONE -> {
                    acc.docsToUpload += CloudSyncDocument(
                        entityType = SyncEntityType.REMINDER,
                        syncId = tombstone.syncId,
                        updatedAt = tombstone.deletedAt,
                        isDeleted = true
                    )
                    acc.tombstonesToClear += tombstone
                }

                TombstoneConflictDecision.RESURRECT_REMOTE_AND_CLEAR_TOMBSTONE -> {
                    remote?.toReminder(existingId = 0, todoSyncIdToId = todoSyncIdToId)?.let { restored ->
                        val newId = reminderDao.insertReminder(restored).toInt()
                        onReminderSyncedFromCloud?.invoke(restored.copy(id = newId), false)
                        acc.downloaded++
                        acc.conflicts++
                    }
                    acc.tombstonesToClear += tombstone
                }
            }
        }

        remoteByDocId.values
            .filter { it.entityType == SyncEntityType.REMINDER && !it.isDeleted }
            .forEach { remote ->
                val key = "${SyncEntityType.REMINDER.value}_${remote.syncId}"
                if (!localBySyncId.containsKey(remote.syncId) && !tombstoneByKey.containsKey(key)) {
                    remote.toReminder(existingId = 0, todoSyncIdToId = todoSyncIdToId)?.let { inserted ->
                        val newId = reminderDao.insertReminder(inserted).toInt()
                        onReminderSyncedFromCloud?.invoke(inserted.copy(id = newId), false)
                        acc.downloaded++
                    }
                }
            }

        return acc
    }

    suspend fun mergeTimeBlocks(
        remoteByDocId: Map<String, CloudSyncDocument>,
        tombstoneByKey: Map<String, SyncTombstone>
    ): MergeAccumulator {
        val acc = MergeAccumulator()
        val locals = timeBlockDao.getAllTimeBlocksOnce()
        val localBySyncId = locals.associateBy { it.syncId }

        for (local in locals) {
            val remote = remoteByDocId["${SyncEntityType.TIME_BLOCK.value}_${local.syncId}"]
            if (remote == null) {
                acc.docsToUpload += local.toCloudDocument()
                if (local.syncStatus == SyncStatus.PENDING_UPLOAD) acc.syncedIdsToMark += local.syncId
            } else {
                when (SyncConflictResolver.resolveEntityConflict(local.updatedAt, local.syncStatus, remote.updatedAt, remote.isDeleted)) {
                    EntityConflictDecision.KEEP_LOCAL_AND_UPLOAD -> {
                        if (local.syncStatus == SyncStatus.PENDING_UPLOAD && !remote.isDeleted && local.updatedAt != remote.updatedAt) acc.conflicts++
                        acc.docsToUpload += local.toCloudDocument()
                        acc.syncedIdsToMark += local.syncId
                    }

                    EntityConflictDecision.ACCEPT_REMOTE -> {
                        if (local.syncStatus == SyncStatus.PENDING_UPLOAD) acc.conflicts++
                        remote.toTimeBlock(existingId = local.id)?.let {
                            timeBlockDao.updateTimeBlock(it)
                            acc.downloaded++
                        }
                    }

                    EntityConflictDecision.DELETE_LOCAL -> {
                        timeBlockDao.deleteBySyncId(local.syncId)
                        acc.deleted++
                    }

                    EntityConflictDecision.NO_OP -> Unit
                }
            }
        }

        tombstoneByKey.values.filter { it.entityType == SyncEntityType.TIME_BLOCK }.forEach { tombstone ->
            val remote = remoteByDocId["${SyncEntityType.TIME_BLOCK.value}_${tombstone.syncId}"]
            when (SyncConflictResolver.resolveTombstoneConflict(tombstone.deletedAt, remote?.updatedAt, remote?.isDeleted == true)) {
                TombstoneConflictDecision.PUSH_DELETE_AND_CLEAR_TOMBSTONE -> {
                    acc.docsToUpload += CloudSyncDocument(
                        entityType = SyncEntityType.TIME_BLOCK,
                        syncId = tombstone.syncId,
                        updatedAt = tombstone.deletedAt,
                        isDeleted = true
                    )
                    acc.tombstonesToClear += tombstone
                }

                TombstoneConflictDecision.RESURRECT_REMOTE_AND_CLEAR_TOMBSTONE -> {
                    remote?.toTimeBlock(existingId = 0)?.let {
                        timeBlockDao.insertTimeBlock(it)
                        acc.downloaded++
                        acc.conflicts++
                    }
                    acc.tombstonesToClear += tombstone
                }
            }
        }

        remoteByDocId.values
            .filter { it.entityType == SyncEntityType.TIME_BLOCK && !it.isDeleted }
            .forEach { remote ->
                val key = "${SyncEntityType.TIME_BLOCK.value}_${remote.syncId}"
                if (!localBySyncId.containsKey(remote.syncId) && !tombstoneByKey.containsKey(key)) {
                    remote.toTimeBlock(existingId = 0)?.let {
                        timeBlockDao.insertTimeBlock(it)
                        acc.downloaded++
                    }
                }
            }

        return acc
    }

    suspend fun mergePomodoros(
        remoteByDocId: Map<String, CloudSyncDocument>,
        tombstoneByKey: Map<String, SyncTombstone>
    ): MergeAccumulator {
        val acc = MergeAccumulator()
        val locals = pomodoroDao.getAllRecordsOnce()
        val localBySyncId = locals.associateBy { it.syncId }

        for (local in locals) {
            val remote = remoteByDocId["${SyncEntityType.POMODORO.value}_${local.syncId}"]
            if (remote == null) {
                acc.docsToUpload += local.toCloudDocument()
                if (local.syncStatus == SyncStatus.PENDING_UPLOAD) acc.syncedIdsToMark += local.syncId
            } else if (remote.isDeleted && local.syncStatus == SyncStatus.SYNCED) {
                pomodoroDao.deleteBySyncId(local.syncId)
                acc.deleted++
            }
        }

        remoteByDocId.values
            .filter { it.entityType == SyncEntityType.POMODORO && !it.isDeleted }
            .forEach { remote ->
                val key = "${SyncEntityType.POMODORO.value}_${remote.syncId}"
                if (!localBySyncId.containsKey(remote.syncId) && !tombstoneByKey.containsKey(key)) {
                    remote.toPomodoroRecord(existingId = 0)?.let {
                        pomodoroDao.insertRecord(it)
                        acc.downloaded++
                    }
                }
            }

        return acc
    }

    internal data class SettingsMergeOutcome(
        val docToUpload: CloudSyncDocument? = null,
        val downloaded: Boolean = false,
        val conflict: Boolean = false
    )

    suspend fun mergeSettings(
        remoteByDocId: Map<String, CloudSyncDocument>,
        settings: SyncSettings
    ): SettingsMergeOutcome {
        val localPersonalization = themePreferences.personalizationFlow.first()
        val localNotifications = notificationPreferences.getSettingsOnce()
        val localUpdatedAt = settings.settingsUpdatedAt
        val localSyncStatus = if (settings.settingsSyncPending) SyncStatus.PENDING_UPLOAD else SyncStatus.SYNCED

        val remote = remoteByDocId["${SyncEntityType.SETTINGS.value}_global"]
        if (remote == null) {
            if (settings.settingsSyncPending || localUpdatedAt > 0L) {
                val uploadTime = if (localUpdatedAt > 0L) localUpdatedAt else System.currentTimeMillis()
                return SettingsMergeOutcome(
                    docToUpload = CloudSyncDocument(
                        entityType = SyncEntityType.SETTINGS,
                        syncId = "global",
                        updatedAt = uploadTime,
                        isDeleted = false,
                        payload = SyncDocumentMapper.buildSettingsPayload(
                            personalization = localPersonalization,
                            notificationSettings = localNotifications,
                            widgetGlobalOpacityPercent = getGlobalWidgetOpacityPercent()
                        )
                    )
                )
            }
            return SettingsMergeOutcome()
        }

        return when (SyncConflictResolver.resolveEntityConflict(localUpdatedAt, localSyncStatus, remote.updatedAt, remote.isDeleted)) {
            EntityConflictDecision.KEEP_LOCAL_AND_UPLOAD -> {
                val conflict = settings.settingsSyncPending && localUpdatedAt != remote.updatedAt
                SettingsMergeOutcome(
                    docToUpload = CloudSyncDocument(
                        entityType = SyncEntityType.SETTINGS,
                        syncId = "global",
                        updatedAt = localUpdatedAt,
                        isDeleted = false,
                        payload = SyncDocumentMapper.buildSettingsPayload(
                            personalization = localPersonalization,
                            notificationSettings = localNotifications,
                            widgetGlobalOpacityPercent = getGlobalWidgetOpacityPercent()
                        )
                    ),
                    conflict = conflict
                )
            }

            EntityConflictDecision.ACCEPT_REMOTE -> {
                val parsed = SyncDocumentMapper.parseSettingsPayload(
                    payload = remote.payload,
                    fallbackPersonalization = localPersonalization,
                    fallbackNotifications = localNotifications
                )
                themePreferences.applyPersonalization(parsed.personalization)
                notificationPreferences.applySettings(parsed.notificationSettings)
                parsed.widgetGlobalOpacityPercent?.let { remoteOpacity ->
                    onApplyGlobalWidgetOpacityPercent?.invoke(remoteOpacity)
                }
                syncPreferences.markSettingsSynced(remote.updatedAt)
                SettingsMergeOutcome(downloaded = true, conflict = settings.settingsSyncPending)
            }

            EntityConflictDecision.DELETE_LOCAL,
            EntityConflictDecision.NO_OP -> SettingsMergeOutcome()
        }
    }

    suspend fun mergeTimetable(
        remoteByDocId: Map<String, CloudSyncDocument>
    ): SettingsMergeOutcome {
        val prefs = timetablePreferences ?: return SettingsMergeOutcome()
        val local = prefs.getTimetableOnce()
        val localUpdatedAt = local.updatedAt
        val localSyncStatus = if (local.syncPending) SyncStatus.PENDING_UPLOAD else SyncStatus.SYNCED

        val remote = remoteByDocId["${SyncEntityType.TIMETABLE.value}_global"]
        if (remote == null) {
            if (local.syncPending || localUpdatedAt > 0L || local.courses.isNotEmpty()) {
                val uploadTime = if (localUpdatedAt > 0L) localUpdatedAt else System.currentTimeMillis()
                return SettingsMergeOutcome(
                    docToUpload = CloudSyncDocument(
                        entityType = SyncEntityType.TIMETABLE,
                        syncId = "global",
                        updatedAt = uploadTime,
                        isDeleted = false,
                        payload = TimetableCodec.toCloudPayload(local)
                    )
                )
            }
            return SettingsMergeOutcome()
        }

        return when (SyncConflictResolver.resolveEntityConflict(localUpdatedAt, localSyncStatus, remote.updatedAt, remote.isDeleted)) {
            EntityConflictDecision.KEEP_LOCAL_AND_UPLOAD -> {
                val conflict = local.syncPending && localUpdatedAt != remote.updatedAt
                val uploadTime = if (localUpdatedAt > 0L) localUpdatedAt else System.currentTimeMillis()
                SettingsMergeOutcome(
                    docToUpload = CloudSyncDocument(
                        entityType = SyncEntityType.TIMETABLE,
                        syncId = "global",
                        updatedAt = uploadTime,
                        isDeleted = false,
                        payload = TimetableCodec.toCloudPayload(local)
                    ),
                    conflict = conflict
                )
            }

            EntityConflictDecision.ACCEPT_REMOTE -> {
                val remoteState = TimetableCodec.stateFromCloudPayload(remote.payload)
                prefs.applyRemoteTimetableState(
                    remoteState = remoteState,
                    remoteUpdatedAt = remote.updatedAt
                )
                SettingsMergeOutcome(downloaded = true, conflict = local.syncPending)
            }

            EntityConflictDecision.DELETE_LOCAL,
            EntityConflictDecision.NO_OP -> SettingsMergeOutcome()
        }
    }

    // === 實體 <-> 雲端文件序列化轉換器（委派共用 SyncDocumentMapper） ===

    private fun Category.toCloudDocument() = SyncDocumentMapper.toDocument(this)

    private fun CloudSyncDocument.toCategory(existingId: Int) = SyncDocumentMapper.toCategory(this, existingId)

    private fun Note.toCloudDocument(categorySyncId: String?) = SyncDocumentMapper.toDocument(this, categorySyncId)

    private fun CloudSyncDocument.toNote(
        existingId: Int,
        catSyncIdToId: Map<String, Int>,
        existingImagePaths: List<String> = emptyList()
    ) = SyncDocumentMapper.toNote(this, existingId, catSyncIdToId, existingImagePaths)

    private fun ToDo.toCloudDocument() = SyncDocumentMapper.toDocument(this)

    private fun CloudSyncDocument.toToDo(existingId: Int) = SyncDocumentMapper.toToDo(this, existingId)

    private fun Reminder.toCloudDocument(linkedToDoSyncId: String?) = SyncDocumentMapper.toDocument(this, linkedToDoSyncId)

    private fun CloudSyncDocument.toReminder(
        existingId: Int,
        todoSyncIdToId: Map<String, Int>
    ) = SyncDocumentMapper.toReminder(this, existingId, todoSyncIdToId)

    private fun TimeBlock.toCloudDocument() = SyncDocumentMapper.toDocument(this)

    private fun CloudSyncDocument.toTimeBlock(existingId: Int) = SyncDocumentMapper.toTimeBlock(this, existingId)

    private fun PomodoroRecord.toCloudDocument() = SyncDocumentMapper.toDocument(this)

    private fun CloudSyncDocument.toPomodoroRecord(existingId: Int) = SyncDocumentMapper.toPomodoroRecord(this, existingId)
}
