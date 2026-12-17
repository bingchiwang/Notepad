package com.example.notepad.data.local

import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * 記事本機圖片附件檔案存取層（純 JVM 實作，無 Android 依賴，便於單元測試與同步／備份共用）
 *
 * - 僅允許單層安全檔名（阻擋路徑穿越 `..`、`/`、`\` 與控制字元）
 * - 寫入採用同目錄暫存檔＋原子更名，避免下載或還原中斷留下破損圖檔
 */
class NoteAttachmentFileStore(
    private val imageDir: File
) {
    /**
     * 確保並回傳 `note_images` 根目錄
     */
    fun ensureDirectory(): File {
        if (!imageDir.exists()) {
            imageDir.mkdirs()
        }
        return imageDir
    }

    /**
     * 將安全單層檔名解析為位於 `imageDir` 內之目標 [File]；若檔名非法或嘗試跳出目錄則回傳 null
     */
    fun resolveFile(fileName: String): File? {
        val safeName = extractSafeFileName(fileName) ?: return null
        val dir = ensureDirectory()
        val rootCanonical = runCatching { dir.canonicalPath }.getOrNull() ?: return null
        val candidate = File(dir, safeName)
        val candidateCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        return if (candidateCanonical.startsWith(rootCanonical + File.separator)) {
            candidate
        } else {
            null
        }
    }

    /**
     * 檢查指定圖片檔名是否已存在於本機目錄且為非空一般檔案
     */
    fun exists(fileName: String): Boolean {
        val file = resolveFile(fileName) ?: return false
        return file.exists() && file.isFile && file.length() > 0L
    }

    /**
     * 讀取指定圖片檔案之原始位元組（超出 [maxBytes] 或不存在時回傳 null）
     */
    fun readBytes(fileName: String, maxBytes: Long = MAX_ATTACHMENT_BYTES): ByteArray? {
        val file = resolveFile(fileName) ?: return null
        if (!file.exists() || !file.isFile || file.length() <= 0L || file.length() > maxBytes) {
            return null
        }
        return runCatching { file.readBytes() }.getOrNull()
    }

    /**
     * 以暫存檔＋更名方式原子寫入圖片位元組，成功時回傳本機絕對路徑
     */
    fun writeBytesAtomically(
        fileName: String,
        bytes: ByteArray,
        maxBytes: Long = MAX_ATTACHMENT_BYTES
    ): String? {
        if (bytes.isEmpty() || bytes.size.toLong() > maxBytes) return null
        val target = resolveFile(fileName) ?: return null
        val dir = ensureDirectory()
        val tempFile = File(dir, ".tmp_${UUID.randomUUID()}_${target.name}")
        return try {
            FileOutputStream(tempFile).use { output ->
                output.write(bytes)
                output.flush()
            }
            if (target.exists() && !target.delete()) {
                tempFile.delete()
                return null
            }
            if (!tempFile.renameTo(target)) {
                // 部分檔案系統不允許跨掛載或鎖定更名時，退回直接覆寫後刪除暫存檔
                tempFile.copyTo(target, overwrite = true)
                tempFile.delete()
            }
            target.absolutePath
        } catch (_: Exception) {
            runCatching { tempFile.delete() }
            null
        }
    }

    /**
     * 列出目前本機目錄內所有合法圖片檔名（排除隱藏暫存檔）
     */
    fun listFileNames(): List<String> {
        val dir = ensureDirectory()
        val files = dir.listFiles() ?: return emptyList()
        return files.asSequence()
            .filter { it.isFile && !it.name.startsWith(".") && isSafeFileName(it.name) }
            .map { it.name }
            .sorted()
            .toList()
    }

    /**
     * 安全刪除指定檔名集合之圖片檔案（僅限 `imageDir` 內）
     */
    fun deleteByFileNames(fileNames: Collection<String>): Int {
        var deletedCount = 0
        fileNames.distinct().forEach { name ->
            val file = resolveFile(name) ?: return@forEach
            if (runCatching { file.exists() && file.delete() }.getOrDefault(false)) {
                deletedCount++
            }
        }
        return deletedCount
    }

    companion object {
        /** 單張壓縮後圖片附件允許之最大位元組數（20 MB 安全上限） */
        const val MAX_ATTACHMENT_BYTES: Long = 20L * 1024L * 1024L

        private val SAFE_FILE_NAME_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$")

        /**
         * 檢查字串是否為合法且無路徑穿越風險的單層檔名
         */
        fun isSafeFileName(rawName: String?): Boolean {
            if (rawName.isNullOrBlank()) return false
            val trimmed = rawName.trim()
            if (trimmed == "." || trimmed == ".." || trimmed.contains("..")) return false
            if (trimmed.contains('/') || trimmed.contains('\\')) return false
            return SAFE_FILE_NAME_REGEX.matches(trimmed)
        }

        /**
         * 從完整本機路徑或檔名擷取安全的單層檔名；不合法時回傳 null
         */
        fun extractSafeFileName(rawPathOrName: String?): String? {
            if (rawPathOrName.isNullOrBlank()) return null
            val trimmed = rawPathOrName.trim()
            val lastSlash = maxOf(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'))
            val baseName = if (lastSlash >= 0) trimmed.substring(lastSlash + 1) else trimmed
            return baseName.takeIf { isSafeFileName(it) }
        }
    }
}
