package com.example.notepad.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.notepad.data.local.NoteImageStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 共用本機記事圖片縮圖元件（非同步於 IO 執行緒以 ImageDecoder 縮放載入，避免主執行緒卡頓或 OOM）
 */
@Composable
fun LocalNoteThumbnail(
    imagePath: String,
    modifier: Modifier = Modifier,
    maxLongEdgePx: Int = 360,
    contentDescription: String? = "記事圖片附件"
) {
    val loadedState by produceState<Pair<Boolean, Bitmap?>>(
        initialValue = false to null,
        key1 = imagePath,
        key2 = maxLongEdgePx
    ) {
        val bmp = withContext(Dispatchers.IO) {
            NoteImageStorage.loadBitmap(imagePath, maxLongEdgePx = maxLongEdgePx)
        }
        value = true to bmp
    }

    val (finished, bitmap) = loadedState
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!finished) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.BrokenImage,
                    contentDescription = "圖片無法載入",
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * 記事圖片全螢幕檢視對話框（支援清晰放大瀏覽與一鍵移除附件）
 */
@Composable
fun FullScreenImagePreviewDialog(
    imagePath: String,
    onDismiss: () -> Unit,
    onRemoveRequest: (() -> Unit)? = null
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = imagePath) {
        value = withContext(Dispatchers.IO) {
            NoteImageStorage.loadBitmap(imagePath, maxLongEdgePx = 1600)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0E1117)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "圖片預覽",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                } else {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onRemoveRequest != null) {
                        IconButton(
                            onClick = onRemoveRequest,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "移除圖片",
                                tint = Color(0xFFFCA5A5)
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "關閉預覽",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}
