package com.example.notepad.data.repository

import com.example.notepad.data.local.dao.CategoryDao
import com.example.notepad.data.local.dao.NoteDao
import com.example.notepad.data.local.dao.SyncTombstoneDao
import com.example.notepad.data.local.entity.Category
import com.example.notepad.data.local.entity.Note
import com.example.notepad.data.local.entity.NoteTrashLogic
import com.example.notepad.data.local.entity.SyncEntityType
import com.example.notepad.data.local.entity.SyncStatus
import com.example.notepad.data.local.entity.SyncTombstone
import kotlinx.coroutines.flow.Flow

/**
 * 記事與分類資料倉儲（遵循規範 4.1、4.3 及資料同步規則）
 *
 * - 優先寫入本機 Room 資料庫，並自動標記為 PENDING_UPLOAD 等待／觸發雲端同步
 * - 刪除記事或分類時記錄 SyncTombstone，確保離線刪除後連網可正確同步至雲端
 */
class NoteRepository(
    private val noteDao: NoteDao,
    private val categoryDao: CategoryDao,
    private val syncTombstoneDao: SyncTombstoneDao? = null
) {
    /** 本機資料異動通知鉤子，供雲端同步協調器即時觸發同步 */
    var onLocalDataChanged: (() -> Unit)? = null

    /** 當記事永久刪除或過期自動清除時，通知上層清理對應之本機圖片附件檔案 */
    var onNoteFilesRemoved: ((List<String>) -> Unit)? = null

    // === 記事查詢與管理 ===

    /** 所有有效記事串流（排除回收桶；釘選優先，其次依最新修改時間降冪排列） */
    val allNotes: Flow<List<Note>> = noteDao.getAllNotes()

    /** 回收桶記事串流（依移入回收桶時間降冪排列，保留 30 天後自動永久清除） */
    val trashedNotes: Flow<List<Note>> = noteDao.getTrashedNotes()

    fun getNotesByCategory(categoryId: Int): Flow<List<Note>> {
        return noteDao.getNotesByCategory(categoryId)
    }

    fun getUncategorizedNotes(): Flow<List<Note>> {
        return noteDao.getUncategorizedNotes()
    }

    fun getNoteById(id: Int): Flow<Note?> {
        return noteDao.getNoteById(id)
    }

    /**
     * 搜尋記事（規範 4.3）：
     * - 關鍵字空白時回傳一般列表（釘選優先）
     * - 有關鍵字時比對標題與內文，並依最新修改時間 (updatedAt) 降冪排序
     */
    fun searchNotes(query: String, categoryId: Int? = null): Flow<List<Note>> {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) {
            return if (categoryId != null) {
                noteDao.getNotesByCategory(categoryId)
            } else {
                noteDao.getAllNotes()
            }
        }
        return if (categoryId != null) {
            noteDao.searchNotesByCategory(trimmedQuery, categoryId)
        } else {
            noteDao.searchNotes(trimmedQuery)
        }
    }

    /**
     * 新增記事（優先寫入本機並標記為待同步）
     */
    suspend fun insertNote(note: Note): Long {
        syncTombstoneDao?.deleteTombstone(SyncEntityType.NOTE, note.syncId)
        val insertedId = noteDao.insertNote(
            note.copy(syncStatus = SyncStatus.PENDING_UPLOAD)
        )
        onLocalDataChanged?.invoke()
        return insertedId
    }

    /**
     * 更新記事（自動更新 updatedAt 並標記為待同步）
     */
    suspend fun updateNote(
        note: Note,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        noteDao.updateNote(
            note.copy(
                updatedAt = updatedAt,
                syncStatus = SyncStatus.PENDING_UPLOAD
            )
        )
        onLocalDataChanged?.invoke()
    }

    /**
     * 切換記事釘選狀態並同步更新修改時間與待同步狀態
     */
    suspend fun toggleNotePinned(
        note: Note,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        noteDao.updateNote(
            note.copy(
                isPinned = !note.isPinned,
                updatedAt = updatedAt,
                syncStatus = SyncStatus.PENDING_UPLOAD
            )
        )
        onLocalDataChanged?.invoke()
    }

    /**
     * 將記事移至回收桶（軟刪除：保留 30 天，取消釘選並標記待同步，使跨裝置同步反映回收桶狀態）
     */
    suspend fun moveNoteToTrash(
        note: Note,
        trashedAt: Long = System.currentTimeMillis()
    ) {
        noteDao.updateNote(
            note.copy(
                isPinned = false,
                deletedAt = trashedAt,
                updatedAt = trashedAt,
                syncStatus = SyncStatus.PENDING_UPLOAD
            )
        )
        onLocalDataChanged?.invoke()
    }

    /**
     * 從回收桶一鍵還原記事至正常清單（清除 deletedAt 並標記待同步）
     */
    suspend fun restoreNoteFromTrash(
        note: Note,
        restoredAt: Long = System.currentTimeMillis()
    ) {
        noteDao.updateNote(
            note.copy(
                deletedAt = null,
                updatedAt = restoredAt,
                syncStatus = SyncStatus.PENDING_UPLOAD
            )
        )
        onLocalDataChanged?.invoke()
    }

    /**
     * 永久刪除單篇記事（同步記錄刪除墓碑供雲端永久刪除，並自動清理本機附件圖檔）
     */
    suspend fun permanentlyDeleteNote(
        note: Note,
        deletedAt: Long = System.currentTimeMillis()
    ) {
        syncTombstoneDao?.upsertTombstone(
            SyncTombstone(
                entityType = SyncEntityType.NOTE,
                syncId = note.syncId,
                deletedAt = deletedAt
            )
        )
        noteDao.deleteNote(note)
        if (note.imagePaths.isNotEmpty()) {
            onNoteFilesRemoved?.invoke(note.imagePaths)
        }
        onLocalDataChanged?.invoke()
    }

    /**
     * 清空回收桶中所有記事（寫入刪除墓碑、永久移除並清理全部附件圖檔）
     * @return 實際永久清除的記事筆數
     */
    suspend fun emptyTrash(
        deletedAt: Long = System.currentTimeMillis()
    ): Int {
        val trashed = noteDao.getTrashedNotesOnce()
        if (trashed.isEmpty()) return 0
        val removedImages = mutableListOf<String>()
        trashed.forEach { note ->
            syncTombstoneDao?.upsertTombstone(
                SyncTombstone(
                    entityType = SyncEntityType.NOTE,
                    syncId = note.syncId,
                    deletedAt = deletedAt
                )
            )
            noteDao.deleteNote(note)
            removedImages.addAll(note.imagePaths)
        }
        if (removedImages.isNotEmpty()) {
            onNoteFilesRemoved?.invoke(removedImages)
        }
        onLocalDataChanged?.invoke()
        return trashed.size
    }

    /**
     * 自動清除回收桶中已超過 30 天保留期限的過期記事（同步清理對應附件圖檔）
     * @return 本次自動永久清除的記事筆數
     */
    suspend fun purgeExpiredTrashedNotes(
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val cutoff = NoteTrashLogic.expirationCutoffMillis(nowMillis)
        val expired = noteDao.getExpiredTrashedNotesOnce(cutoff)
        if (expired.isEmpty()) return 0
        val removedImages = mutableListOf<String>()
        expired.forEach { note ->
            syncTombstoneDao?.upsertTombstone(
                SyncTombstone(
                    entityType = SyncEntityType.NOTE,
                    syncId = note.syncId,
                    deletedAt = nowMillis
                )
            )
            noteDao.deleteNote(note)
            removedImages.addAll(note.imagePaths)
        }
        if (removedImages.isNotEmpty()) {
            onNoteFilesRemoved?.invoke(removedImages)
        }
        onLocalDataChanged?.invoke()
        return expired.size
    }

    /**
     * 永久刪除記事（相容舊呼叫端，委派至 [permanentlyDeleteNote]）
     */
    suspend fun deleteNote(
        note: Note,
        deletedAt: Long = System.currentTimeMillis()
    ) {
        permanentlyDeleteNote(note, deletedAt)
    }

    // === 分類查詢與管理 ===

    /** 所有分類串流 */
    val allCategories: Flow<List<Category>> = categoryDao.getAllCategories()

    fun getCategoryById(id: Int): Flow<Category?> {
        return categoryDao.getCategoryById(id)
    }

    /**
     * 新增分類（分類名稱不得空白且不得重複，並標記為待同步）
     */
    suspend fun insertCategory(
        name: String,
        color: Long = 0xFF2196F3L
    ): Long {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "分類名稱不得為空白" }

        val existing = categoryDao.getCategoryByName(trimmedName)
        require(existing == null) { "分類名稱「$trimmedName」已存在，請使用其他名稱" }

        val now = System.currentTimeMillis()
        val insertedId = categoryDao.insertCategory(
            Category(
                name = trimmedName,
                color = color,
                createdAt = now,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING_UPLOAD
            )
        )
        onLocalDataChanged?.invoke()
        return insertedId
    }

    /**
     * 更新分類名稱與色彩（檢查名稱不可重複並標記待同步）
     */
    suspend fun updateCategory(
        category: Category,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        val trimmedName = category.name.trim()
        require(trimmedName.isNotEmpty()) { "分類名稱不得為空白" }

        val existing = categoryDao.getCategoryByName(trimmedName)
        require(existing == null || existing.id == category.id) {
            "分類名稱「$trimmedName」已存在，請使用其他名稱"
        }

        categoryDao.updateCategory(
            category.copy(
                name = trimmedName,
                updatedAt = updatedAt,
                syncStatus = SyncStatus.PENDING_UPLOAD
            )
        )
        onLocalDataChanged?.invoke()
    }

    /**
     * 刪除分類並處理該分類下的記事，同時寫入分類刪除墓碑供雲端同步
     */
    suspend fun deleteCategory(
        category: Category,
        targetCategoryId: Int? = null,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        if (targetCategoryId != null) {
            require(targetCategoryId != category.id) { "目標分類不能與即將刪除的分類相同" }
            noteDao.reassignNotesCategory(category.id, targetCategoryId, updatedAt)
        } else {
            noteDao.clearCategoryFromNotes(category.id, updatedAt)
        }
        syncTombstoneDao?.upsertTombstone(
            SyncTombstone(
                entityType = SyncEntityType.CATEGORY,
                syncId = category.syncId,
                deletedAt = updatedAt
            )
        )
        categoryDao.deleteCategory(category)
        onLocalDataChanged?.invoke()
    }
}
