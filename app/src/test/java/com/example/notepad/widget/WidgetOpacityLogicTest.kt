package com.example.notepad.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WidgetOpacityLogic 單元測試（驗證範圍正規化、刻度對齊、外層與內層 Alpha 換算及狀態說明）
 */
class WidgetOpacityLogicTest {

    @Test
    fun `normalizePercent and snapToStep clamp to valid 5-percent increments`() {
        assertEquals(0, WidgetOpacityLogic.normalizePercent(-20))
        assertEquals(100, WidgetOpacityLogic.normalizePercent(150))
        assertEquals(65, WidgetOpacityLogic.normalizePercent(65))

        assertEquals(0, WidgetOpacityLogic.snapToStep(-3f))
        assertEquals(0, WidgetOpacityLogic.snapToStep(2.4f))
        assertEquals(5, WidgetOpacityLogic.snapToStep(2.6f))
        assertEquals(50, WidgetOpacityLogic.snapToStep(49.2f))
        assertEquals(75, WidgetOpacityLogic.snapToStep(76.8f))
        assertEquals(100, WidgetOpacityLogic.snapToStep(102f))
    }

    @Test
    fun `surface and inner card alpha scale cleanly with soft layering and exact endpoints`() {
        // 0% 完全透明
        assertEquals(0, WidgetOpacityLogic.toSurfaceAlphaInt(0))
        assertEquals(0, WidgetOpacityLogic.toCardAlphaInt(0))

        // 100% 完全不透明
        assertEquals(255, WidgetOpacityLogic.toSurfaceAlphaInt(100))
        assertEquals(255, WidgetOpacityLogic.toCardAlphaInt(100))

        // 50% 半透明：內層卡片略低於外層底板，避免疊加後顯得過厚
        val midSurface = WidgetOpacityLogic.toSurfaceAlphaInt(50)
        val midCard = WidgetOpacityLogic.toCardAlphaInt(50)
        assertEquals(128, midSurface)
        assertTrue(midCard in 1 until midSurface)

        // 霧面磨砂紋理與高光邊框：0% 與 100% 完全隱藏，半透明區間平滑啟用並於中段達峰值
        assertEquals(0, WidgetOpacityLogic.toFrostNoiseAlphaInt(0))
        assertEquals(0, WidgetOpacityLogic.toFrostNoiseAlphaInt(100))
        assertEquals(0, WidgetOpacityLogic.toFrostRimAlphaInt(0))
        assertEquals(0, WidgetOpacityLogic.toFrostRimAlphaInt(100))
        assertTrue(WidgetOpacityLogic.toFrostNoiseAlphaInt(5) in 1 until WidgetOpacityLogic.MAX_FROST_NOISE_ALPHA)
        assertTrue(WidgetOpacityLogic.toFrostRimAlphaInt(5) in 1 until WidgetOpacityLogic.MAX_FROST_RIM_ALPHA)
        assertEquals(WidgetOpacityLogic.MAX_FROST_NOISE_ALPHA, WidgetOpacityLogic.toFrostNoiseAlphaInt(25))
        assertEquals(WidgetOpacityLogic.MAX_FROST_NOISE_ALPHA, WidgetOpacityLogic.toFrostNoiseAlphaInt(50))
        assertEquals(WidgetOpacityLogic.MAX_FROST_NOISE_ALPHA, WidgetOpacityLogic.toFrostNoiseAlphaInt(75))
        assertEquals(WidgetOpacityLogic.MAX_FROST_RIM_ALPHA, WidgetOpacityLogic.toFrostRimAlphaInt(25))
        assertEquals(WidgetOpacityLogic.MAX_FROST_RIM_ALPHA, WidgetOpacityLogic.toFrostRimAlphaInt(50))
        assertEquals(WidgetOpacityLogic.MAX_FROST_RIM_ALPHA, WidgetOpacityLogic.toFrostRimAlphaInt(75))
        assertTrue(WidgetOpacityLogic.toFrostNoiseAlphaInt(95) in 1 until WidgetOpacityLogic.MAX_FROST_NOISE_ALPHA)
        assertTrue(WidgetOpacityLogic.toFrostRimAlphaInt(95) in 1 until WidgetOpacityLogic.MAX_FROST_RIM_ALPHA)

        // withAlpha 僅替換高 8 位元 Alpha，完整保留原 RGB
        assertEquals(0x80F4F6FA.toInt(), WidgetOpacityLogic.withAlpha(0xFFF4F6FA.toInt(), 0x80))
        assertEquals(0x00262A33, WidgetOpacityLogic.withAlpha(0xFF262A33.toInt(), 0))
    }

    @Test
    fun `describeOpacity and formatSummary produce clear Traditional Chinese labels`() {
        assertEquals("0%（完全透明）", WidgetOpacityLogic.formatSummary(0))
        assertEquals("25%（輕霧高透明）", WidgetOpacityLogic.formatSummary(25))
        assertEquals("50%（柔霧半透明）", WidgetOpacityLogic.formatSummary(50))
        assertEquals("80%（濃霧微透明）", WidgetOpacityLogic.formatSummary(80))
        assertEquals("100%（完全不透明）", WidgetOpacityLogic.formatSummary(100))
    }
}
