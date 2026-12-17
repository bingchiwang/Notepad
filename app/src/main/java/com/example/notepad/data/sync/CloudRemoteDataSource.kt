package com.example.notepad.data.sync

import com.example.notepad.data.preferences.SyncSettings

/**
 * 雲端資料遠端存取抽象介面（隔離 Firebase Firestore 實體依賴以利測試）
 */
interface CloudRemoteDataSource {
    /**
     * 檢查遠端服務（例如 google-services.json 或手動連線參數）是否已就緒
     */
    fun isConfigured(settings: SyncSettings): Boolean

    /**
     * 自遠端空間下載所有同步文件（包含活躍項目與遠端刪除標記）
     */
    suspend fun fetchAllDocuments(accountId: String, settings: SyncSettings): List<CloudSyncDocument>

    /**
     * 批次上傳新增／更新／刪除標記文件至遠端空間
     */
    suspend fun upsertDocuments(
        accountId: String,
        settings: SyncSettings,
        documents: List<CloudSyncDocument>
    )

    /**
     * 列出遠端已保存之二進位附件檔名集合；回傳 null 代表此遠端後端不支援附件同步
     */
    suspend fun listBinaryFiles(
        accountId: String,
        settings: SyncSettings
    ): Set<String>? = null

    /**
     * 上傳單一二進位附件檔案至遠端專屬空間（若已存在則覆蓋）
     */
    suspend fun uploadBinaryFile(
        accountId: String,
        settings: SyncSettings,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ) = Unit

    /**
     * 自遠端下載單一二進位附件位元組；若檔案不存在則回傳 null
     */
    suspend fun downloadBinaryFile(
        accountId: String,
        settings: SyncSettings,
        fileName: String
    ): ByteArray? = null

    /**
     * 刪除遠端不再被任何記事引用之二進位附件檔案（不存在時視為成功）
     */
    suspend fun deleteBinaryFile(
        accountId: String,
        settings: SyncSettings,
        fileName: String
    ) = Unit
}
