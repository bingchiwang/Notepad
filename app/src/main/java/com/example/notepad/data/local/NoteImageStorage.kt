package com.example.notepad.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.example.notepad.data.local.entity.NoteAttachmentLogic
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * 記事本機圖片附件儲存與壓縮工具（採用 Android 12+ 原生 ImageDecoder，零第三方圖片庫依賴）
 *
 * - 從系統 Photo Picker 取得 URI 後，自動套用 EXIF 方向並依最長邊 1600px 等比壓縮為 JPEG
 * - 儲存於 App 專屬內部目錄 `filesDir/note_images/`，不受系統相簿刪除或權限失效影響
 * - 提供路徑安全檢核之清理方法，避免永久刪除記事或移除附件後殘留孤兒圖檔
 */
object NoteImageStorage {

    private const val IMAGE_DIR_NAME = "note_images"

    /**
     * 取得或建立 App 專屬之記事圖片附件目錄（`filesDir/note_images/`）
     */
    fun resolveImageDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, IMAGE_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * 從系統 Photo Picker URI 匯入並等比壓縮圖片至 App 專屬空間，回傳本機檔案絕對路徑
     */
    fun importFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            val source = ImageDecoder.createSource(context.applicationContext.contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val (targetW, targetH) = NoteAttachmentLogic.computeScaledDimensions(
                    width = info.size.width,
                    height = info.size.height,
                    maxLongEdge = NoteAttachmentLogic.MAX_IMAGE_LONG_EDGE_PX
                )
                decoder.setTargetSize(targetW, targetH)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            try {
                val targetFile = File(
                    resolveImageDir(context),
                    "note_img_${UUID.randomUUID()}.jpg"
                )
                FileOutputStream(targetFile).use { output ->
                    bitmap.compress(
                        Bitmap.CompressFormat.JPEG,
                        NoteAttachmentLogic.JPEG_QUALITY,
                        output
                    )
                }
                targetFile.absolutePath
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }

    /**
     * 依目標最大尺寸解碼本機附件縮圖或全螢幕預覽圖（避免載入超大原圖造成 OOM）
     */
    fun loadBitmap(path: String, maxLongEdgePx: Int = 400): Bitmap? {
        val file = File(path)
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val source = ImageDecoder.createSource(file)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val (targetW, targetH) = NoteAttachmentLogic.computeScaledDimensions(
                    width = info.size.width,
                    height = info.size.height,
                    maxLongEdge = maxLongEdgePx
                )
                decoder.setTargetSize(targetW, targetH)
            }
        }.getOrNull()
    }

    /**
     * 安全刪除屬於 `note_images` 目錄內之指定圖片檔案（防路徑穿越）
     */
    fun deleteFiles(context: Context, paths: Collection<String>) {
        if (paths.isEmpty()) return
        val rootCanonical = runCatching { resolveImageDir(context).canonicalPath }.getOrNull() ?: return
        paths.forEach { rawPath ->
            runCatching {
                val file = File(rawPath)
                if (file.exists() && file.canonicalPath.startsWith(rootCanonical + File.separator)) {
                    file.delete()
                }
            }
        }
    }
}
