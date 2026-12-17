package com.example.notepad.widget

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notepad.R

/**
 * 共用的桌面小工具背景不透明度調整元件（DRY）
 *
 * 供設定中心（全域調整全部小工具）及各小工具個別設定頁重複使用，
 * 提供即時模擬桌布預覽、5% 刻度滑桿與 `0% / 25% / 50% / 75% / 100%` 快捷按鈕。
 */
@Composable
fun WidgetOpacityControlCard(
    opacityPercent: Int,
    onOpacityPreviewChanged: (Int) -> Unit,
    onOpacityCommitted: (Int) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "小工具霧面背景不透明度",
    description: String = "僅調整背景為霧面磨砂半透明，文字與按鈕維持清晰不透明（受 Android 系統限制，第三方小工具無法即時模糊後方桌布）。",
    previewTitle: String = "DayFlow 小工具",
    previewLine: String = "完成今日待辦與課表檢視",
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
) {
    val normalized = WidgetOpacityLogic.normalizePercent(opacityPercent)
    var latestSnapped by remember { mutableIntStateOf(normalized) }
    LaunchedEffect(normalized) {
        latestSnapped = normalized
    }
    val surfaceAlpha = WidgetOpacityLogic.toSurfaceAlphaInt(normalized) / 255f
    val cardAlpha = WidgetOpacityLogic.toCardAlphaInt(normalized) / 255f
    val noiseAlpha = WidgetOpacityLogic.toFrostNoiseAlphaInt(normalized) / 255f
    val rimAlpha = WidgetOpacityLogic.toFrostRimAlphaInt(normalized) / 255f
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val frostNoiseBitmap = ImageBitmap.imageResource(id = R.drawable.widget_frost_noise)
    val frostNoiseBrush = remember(frostNoiseBitmap) {
        ShaderBrush(ImageShader(frostNoiseBitmap, TileMode.Repeated, TileMode.Repeated))
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Opacity,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = WidgetOpacityLogic.formatSummary(normalized),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // 模擬漸層桌布上的即時小工具三層霧面磨砂預覽（與桌面 RemoteViews 採用相同底板、平鋪霧紋與雙層亮邊，不額外套用假桌布高斯模糊）
            val previewShape = RoundedCornerShape(14.dp)
            val isFrosted = normalized in 1..99
            val previewCardModifier = if (isFrosted) {
                val baseColors = if (isDarkSurface) {
                    listOf(Color(0xF22E3545), Color(0xEC1E232E), Color(0xF4171B24))
                } else {
                    listOf(Color(0xFCFFFFFF), Color(0xF0F3F6FC), Color(0xF6EBF0F8))
                }
                val glowColor = if (isDarkSurface) Color(0x26CBD5E1) else Color(0x4DFFFFFF)
                val outerRimColor = if (isDarkSurface) Color(0x660F172A) else Color(0x2E1E293B)
                val innerRimColor = if (isDarkSurface) Color(0x59FFFFFF) else Color(0xD9FFFFFF)
                val effectiveNoiseAlpha = (noiseAlpha * if (isDarkSurface) 0.58f else 1.0f).coerceIn(0f, 1f)
                Modifier
                    .fillMaxWidth()
                    .clip(previewShape)
                    .background(Brush.linearGradient(colors = baseColors), shape = previewShape, alpha = surfaceAlpha)
                    .drawBehind {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(glowColor, Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.14f),
                                radius = (size.maxDimension * 0.85f).coerceAtLeast(1f)
                            ),
                            alpha = surfaceAlpha
                        )
                        if (effectiveNoiseAlpha > 0f) {
                            drawRect(brush = frostNoiseBrush, alpha = effectiveNoiseAlpha)
                        }
                        if (rimAlpha > 0f) {
                            val insetPx = 0.75.dp.toPx()
                            val innerRadiusPx = 13.25.dp.toPx()
                            drawRoundRect(
                                color = innerRimColor,
                                topLeft = Offset(insetPx, insetPx),
                                size = Size(
                                    (size.width - insetPx * 2f).coerceAtLeast(0f),
                                    (size.height - insetPx * 2f).coerceAtLeast(0f)
                                ),
                                cornerRadius = CornerRadius(innerRadiusPx, innerRadiusPx),
                                alpha = rimAlpha,
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                        }
                    }
                    .border(
                        width = 0.75.dp,
                        color = outerRimColor.copy(alpha = outerRimColor.alpha * rimAlpha),
                        shape = previewShape
                    )
            } else {
                Modifier
                    .fillMaxWidth()
                    .clip(previewShape)
                    .background(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                        shape = previewShape
                    )
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = surfaceAlpha),
                        shape = previewShape
                    )
            }
            val innerCardColor = if (normalized >= WidgetOpacityLogic.MAX_OPACITY_PERCENT) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                val frostTint = if (isDarkSurface) Color(0xFF363E4F) else Color(0xFFFFFFFF)
                frostTint.copy(alpha = cardAlpha)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF3B82F6),
                                Color(0xFF8B5CF6),
                                Color(0xFFF59E0B)
                            )
                        )
                    )
                    .padding(10.dp)
            ) {
                Box(modifier = previewCardModifier) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = previewTitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = "+ 新增",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = innerCardColor
                        ) {
                            Text(
                                text = previewLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // 5% 刻度滑桿（拖曳即時更新預覽，放手才寫入並刷新桌面小工具）
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Slider(
                    value = normalized.toFloat(),
                    onValueChange = { raw ->
                        val snapped = WidgetOpacityLogic.snapToStep(raw)
                        latestSnapped = snapped
                        onOpacityPreviewChanged(snapped)
                    },
                    onValueChangeFinished = {
                        onOpacityCommitted(latestSnapped)
                    },
                    valueRange = 0f..100f,
                    steps = 19,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "0% 全透明",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "100% 不透明",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 常用一鍵百分比快捷按鈕（採精簡圓角膠囊，於 130% 特大字體下亦不折行）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                WidgetOpacityLogic.PRESET_PERCENTS.forEach { preset ->
                    val isSelected = normalized == preset
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                latestSnapped = preset
                                onOpacityPreviewChanged(preset)
                                onOpacityCommitted(preset)
                            },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 0.8.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        Text(
                            text = "$preset%",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
