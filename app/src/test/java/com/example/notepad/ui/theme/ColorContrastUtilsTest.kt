package com.example.notepad.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.example.notepad.data.preferences.AppColorPalette
import com.example.notepad.data.preferences.CalendarStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 個人化主題按鍵反色、月曆樣式調色盤與文字防重色保護單元測試
 */
class ColorContrastUtilsTest {

    @Test
    fun `bestOnBackgroundColor selects dark ink for white or bright yellow and white for black or navy`() {
        assertEquals(ColorContrastUtils.DARK_INK, ColorContrastUtils.bestOnBackgroundColor(Color.White))
        assertEquals(ColorContrastUtils.DARK_INK, ColorContrastUtils.bestOnBackgroundColor(Color(0xFFFFEB3B)))
        assertEquals(ColorContrastUtils.DARK_INK, ColorContrastUtils.bestOnBackgroundColor(Color(0xFFF8BBD0)))
        assertEquals(ColorContrastUtils.DARK_INK, ColorContrastUtils.bestOnBackgroundColor(Color(0xFFF44336)))

        assertEquals(ColorContrastUtils.LIGHT_INK, ColorContrastUtils.bestOnBackgroundColor(Color(0xFF212121)))
        assertEquals(ColorContrastUtils.LIGHT_INK, ColorContrastUtils.bestOnBackgroundColor(Color(0xFF1A237E)))
        assertEquals(ColorContrastUtils.LIGHT_INK, ColorContrastUtils.bestOnBackgroundColor(Color(0xFFC62828)))
    }

    @Test
    fun `ensureReadableTextColor flips text when background matches text color`() {
        // 白字放白底 -> 自動翻轉為深墨色且對比度達 WCAG AA 4.5+
        val whiteOnWhite = ColorContrastUtils.ensureReadableTextColor(Color.White, Color.White)
        assertEquals(ColorContrastUtils.DARK_INK, whiteOnWhite)
        assertTrue(ColorContrastUtils.contrastRatio(whiteOnWhite, Color.White) >= 4.5f)

        // 紅節慶字放珊瑚紅／硃砂深紅底 -> 自動切換高對比墨色或白色且達 WCAG AA 4.5+
        val redOnCoral = ColorContrastUtils.ensureReadableTextColor(Color(0xFFD32F2F), Color(0xFFF44336))
        assertEquals(ColorContrastUtils.DARK_INK, redOnCoral)
        assertTrue(ColorContrastUtils.contrastRatio(redOnCoral, Color(0xFFF44336)) >= 4.5f)

        val redOnCrimson = ColorContrastUtils.ensureReadableTextColor(Color(0xFFD32F2F), Color(0xFFC62828))
        assertEquals(ColorContrastUtils.LIGHT_INK, redOnCrimson)
        assertTrue(ColorContrastUtils.contrastRatio(redOnCrimson, Color(0xFFC62828)) >= 4.5f)

        // 深墨字在白底已達高對比 -> 保留原本文字色不亂改
        val preserved = ColorContrastUtils.ensureReadableTextColor(Color(0xFF1E88E5), Color.White, minContrast = 3.0f)
        assertEquals(Color(0xFF1E88E5), preserved)
    }

    @Test
    fun `buildPersonalizedThemeColors keeps custom bright or dark button fill and maintains surface legibility`() {
        val lightBase = lightColorScheme()
        val (adjustedLightScheme, whiteButtonColors) = buildPersonalizedThemeColors(
            baseScheme = lightBase,
            buttonColorLong = 0xFFFFFFFFL,
            darkTheme = false
        )
        // 實心按鍵維持純白底，按鍵文字自動翻轉為深墨色並加上外框線
        assertEquals(Color.White, whiteButtonColors.containerColor)
        assertEquals(ColorContrastUtils.DARK_INK, whiteButtonColors.contentColor)
        assertTrue(whiteButtonColors.needsBorder)
        // 用於 TextButton 與表面字體之 primary 亦強制保有 >= 4.5 對比度
        assertTrue(ColorContrastUtils.contrastRatio(adjustedLightScheme.primary, adjustedLightScheme.surface) >= 4.5f)

        val darkBase = darkColorScheme()
        val (adjustedDarkScheme, blackButtonColors) = buildPersonalizedThemeColors(
            baseScheme = darkBase,
            buttonColorLong = 0xFF212121L,
            darkTheme = true
        )
        assertEquals(Color(0xFF212121), blackButtonColors.containerColor)
        assertEquals(ColorContrastUtils.LIGHT_INK, blackButtonColors.contentColor)
        assertFalse(ColorContrastUtils.contrastRatio(Color(0xFF212121), adjustedDarkScheme.surface) >= 4.5f)
        assertTrue(ColorContrastUtils.contrastRatio(adjustedDarkScheme.primary, adjustedDarkScheme.surface) >= 4.5f)
    }

    @Test
    fun `calendar theme resolver preserves readable day numbers and festival labels on same-hue selected backgrounds`() {
        val lightScheme = lightColorScheme()
        // 測試：紅色選中格遇到紅色節慶文字與週日紅字
        val redCellPalette = CalendarThemeResolver.resolvePalette(
            style = CalendarStyle.INK_WASH,
            customAccentColorLong = 0xFFD32F2FL,
            darkTheme = false,
            themeColorScheme = lightScheme
        )
        val selectedSundayInk = redCellPalette.resolveDayNumberColor(isSelected = true, dayOfWeekIndex = 0)
        val selectedFestivalInk = redCellPalette.resolveLunarLabelColor(
            isSelected = true,
            hasFestival = true,
            hasSolarTerm = false
        )
        assertTrue(ColorContrastUtils.contrastRatio(selectedSundayInk, redCellPalette.selectedBgColor) >= 4.5f)
        assertTrue(ColorContrastUtils.contrastRatio(selectedFestivalInk, redCellPalette.selectedBgColor) >= 4.5f)

        // 測試：高對比黃底選中格遇到淺色/亮字
        val yellowCellPalette = CalendarThemeResolver.resolvePalette(
            style = CalendarStyle.HIGH_CONTRAST,
            customAccentColorLong = 0xFFFFEB3BL,
            darkTheme = true,
            themeColorScheme = darkColorScheme()
        )
        val selectedSolarTermInk = yellowCellPalette.resolveLunarLabelColor(
            isSelected = true,
            hasFestival = false,
            hasSolarTerm = true
        )
        assertTrue(ColorContrastUtils.contrastRatio(selectedSolarTermInk, yellowCellPalette.selectedBgColor) >= 4.5f)

        // 驗證所有月曆樣式在深／淺色模式下的星期日「日」標題與未選中星期日數字皆維持紅色色相且達 4.5+ 對比度
        for (style in CalendarStyle.entries) {
            for (dark in listOf(false, true)) {
                val palette = CalendarThemeResolver.resolvePalette(
                    style = style,
                    customAccentColorLong = null,
                    darkTheme = dark,
                    themeColorScheme = if (dark) darkColorScheme() else lightScheme
                )
                val sundayHeader = palette.sundayHeaderColor
                val sundayNumber = palette.resolveDayNumberColor(isSelected = false, dayOfWeekIndex = 0)
                assertTrue(sundayHeader.red > sundayHeader.green && sundayHeader.red > sundayHeader.blue)
                assertTrue(sundayNumber.red > sundayNumber.green && sundayNumber.red > sundayNumber.blue)
                assertTrue(ColorContrastUtils.contrastRatio(sundayHeader, palette.cardBgColor) >= 4.5f)
                assertTrue(ColorContrastUtils.contrastRatio(sundayNumber, palette.cardBgColor) >= 4.5f)
            }
        }
    }

    @Test
    fun `hex color parser validates 6-digit and 8-digit inputs`() {
        assertEquals(0xFFFFEB3BL, ColorContrastUtils.parseHexColorOrNull("#ffeb3b"))
        assertEquals(0xFF2196F3L, ColorContrastUtils.parseHexColorOrNull("2196F3"))
        assertEquals(0x80FFFFFFL, ColorContrastUtils.parseHexColorOrNull("#80FFFFFF"))
        assertNull(ColorContrastUtils.parseHexColorOrNull("#12345"))
        assertNull(ColorContrastUtils.parseHexColorOrNull("GGGGGG"))
        assertEquals("#2196F3", ColorContrastUtils.formatHexColor(0xFF2196F3L))
    }

    @Test
    fun `all five app color palettes pass WCAG AA contrast in both light and dark themes`() {
        for (palette in AppColorPalette.entries) {
            for (dark in listOf(false, true)) {
                val scheme = resolveAppColorScheme(palette, darkTheme = dark)
                val pairs = listOf(
                    "onSurface/surface" to (scheme.onSurface to scheme.surface),
                    "onBackground/background" to (scheme.onBackground to scheme.background),
                    "onSurfaceVariant/surface" to (scheme.onSurfaceVariant to scheme.surface),
                    "onSurfaceVariant/surfaceVariant" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
                    "primary/surface" to (scheme.primary to scheme.surface),
                    "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
                    "onPrimaryContainer/primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                    "onSecondaryContainer/secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
                    "onTertiaryContainer/tertiaryContainer" to (scheme.onTertiaryContainer to scheme.tertiaryContainer),
                    "tertiary/surface" to (scheme.tertiary to scheme.surface)
                )
                pairs.forEach { (label, pair) ->
                    val ratio = ColorContrastUtils.contrastRatio(pair.first, pair.second)
                    assertTrue(
                        "${palette.name} (dark=$dark) $label contrast=$ratio < 4.5",
                        ratio >= 4.5f
                    )
                }
            }
        }
    }
}
