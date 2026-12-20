package com.example.notepad.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.example.notepad.data.preferences.AppColorPalette

// 保留既有經典常數供向下相容引用（晨曦靛藍）
val BrandBlueLight = Color(0xFF2563EB)
val BrandOnBlueLight = Color(0xFFFFFFFF)
val BrandBlueContainerLight = Color(0xFFDBEAFE)
val BrandOnBlueContainerLight = Color(0xFF1E3A8A)

val BrandSlateLight = Color(0xFF475569)
val BrandSlateContainerLight = Color(0xFFE2E8F0)
val BrandOnSlateContainerLight = Color(0xFF1E293B)

val BrandAmberLight = Color(0xFFB45309)
val BrandAmberContainerLight = Color(0xFFFEF3C7)
val BrandOnAmberContainerLight = Color(0xFF78350F)

val CanvasLight = Color(0xFFF6F8FC)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEEF2F7)
val OnSurfaceLight = Color(0xFF111827)
val OnSurfaceVariantLight = Color(0xFF4B5563)
val OutlineLight = Color(0xFF94A3B8)
val OutlineVariantLight = Color(0xFFE2E8F0)

val BrandBlueDark = Color(0xFF60A5FA)
val BrandOnBlueDark = Color(0xFF0B2545)
val BrandBlueContainerDark = Color(0xFF1E3A5F)
val BrandOnBlueContainerDark = Color(0xFFDBEAFE)

val BrandSlateDark = Color(0xFF94A3B8)
val BrandSlateContainerDark = Color(0xFF263040)
val BrandOnSlateContainerDark = Color(0xFFE2E8F0)

val BrandAmberDark = Color(0xFFFBBF24)
val BrandAmberContainerDark = Color(0xFF452B07)
val BrandOnAmberContainerDark = Color(0xFFFEF3C7)

val CanvasDark = Color(0xFF0F131A)
val SurfaceDark = Color(0xFF181D26)
val SurfaceVariantDark = Color(0xFF222936)
val OnSurfaceDark = Color(0xFFF1F5F9)
val OnSurfaceVariantDark = Color(0xFF94A3B8)
val OutlineDark = Color(0xFF64748B)
val OutlineVariantDark = Color(0xFF2D3648)

// === 1. DayFlow 暖紙（預設：呼應暖金彎月與圓角紙頁圖示） ===
private val DayFlowPaperLightScheme = lightColorScheme(
    primary = Color(0xFF1F4AB8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE6FA),
    onPrimaryContainer = Color(0xFF132C70),
    secondary = Color(0xFF5C574F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEBE5D8),
    onSecondaryContainer = Color(0xFF2B2721),
    tertiary = Color(0xFFA45A05),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFDECC8),
    onTertiaryContainer = Color(0xFF573303),
    background = Color(0xFFF8F5EF),
    onBackground = Color(0xFF1C1B18),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1B18),
    surfaceVariant = Color(0xFFEFEAE0),
    onSurfaceVariant = Color(0xFF555048),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4EFE6),
    surfaceContainer = Color(0xFFEFE9DD),
    surfaceContainerHigh = Color(0xFFE8E0D1),
    surfaceContainerHighest = Color(0xFFE0D7C5),
    outline = Color(0xFF8B8478),
    outlineVariant = Color(0xFFE1D9CC)
)

private val DayFlowPaperDarkScheme = darkColorScheme(
    primary = Color(0xFF8AB4FF),
    onPrimary = Color(0xFF0B214F),
    primaryContainer = Color(0xFF1B3469),
    onPrimaryContainer = Color(0xFFE2EBFF),
    secondary = Color(0xFFB7B0A4),
    onSecondary = Color(0xFF23201B),
    secondaryContainer = Color(0xFF2E2A25),
    onSecondaryContainer = Color(0xFFEAE3D7),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF3B2300),
    tertiaryContainer = Color(0xFF4E3307),
    onTertiaryContainer = Color(0xFFFEF0C7),
    background = Color(0xFF121110),
    onBackground = Color(0xFFF3EFE8),
    surface = Color(0xFF1A1816),
    onSurface = Color(0xFFF3EFE8),
    surfaceVariant = Color(0xFF272420),
    onSurfaceVariant = Color(0xFFADA69C),
    surfaceContainerLowest = Color(0xFF100F0E),
    surfaceContainerLow = Color(0xFF1E1C19),
    surfaceContainer = Color(0xFF24211E),
    surfaceContainerHigh = Color(0xFF2C2925),
    surfaceContainerHighest = Color(0xFF35312C),
    outline = Color(0xFF767067),
    outlineVariant = Color(0xFF36322C)
)

// === 2. 晨曦靛藍（經典冷灰靛藍，升級完整多層表面色） ===
private val MorningIndigoLightScheme = lightColorScheme(
    primary = BrandBlueLight,
    onPrimary = BrandOnBlueLight,
    primaryContainer = BrandBlueContainerLight,
    onPrimaryContainer = BrandOnBlueContainerLight,
    secondary = BrandSlateLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = BrandSlateContainerLight,
    onSecondaryContainer = BrandOnSlateContainerLight,
    tertiary = BrandAmberLight,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = BrandAmberContainerLight,
    onTertiaryContainer = BrandOnAmberContainerLight,
    background = CanvasLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F5FB),
    surfaceContainer = Color(0xFFEAEFF8),
    surfaceContainerHigh = Color(0xFFE1E8F3),
    surfaceContainerHighest = Color(0xFFD7E0EE),
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight
)

private val MorningIndigoDarkScheme = darkColorScheme(
    primary = BrandBlueDark,
    onPrimary = BrandOnBlueDark,
    primaryContainer = BrandBlueContainerDark,
    onPrimaryContainer = BrandOnBlueContainerDark,
    secondary = BrandSlateDark,
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = BrandSlateContainerDark,
    onSecondaryContainer = BrandOnSlateContainerDark,
    tertiary = BrandAmberDark,
    onTertiary = Color(0xFF3B2300),
    tertiaryContainer = BrandAmberContainerDark,
    onTertiaryContainer = BrandOnAmberContainerDark,
    background = CanvasDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = Color(0xFF0C1016),
    surfaceContainerLow = Color(0xFF151A23),
    surfaceContainer = Color(0xFF1C222E),
    surfaceContainerHigh = Color(0xFF232A38),
    surfaceContainerHighest = Color(0xFF2C3445),
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark
)

// === 3. 森境抹茶 ===
private val MatchaForestLightScheme = lightColorScheme(
    primary = Color(0xFF2B6A4B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8EDE1),
    onPrimaryContainer = Color(0xFF133825),
    secondary = Color(0xFF4E6155),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2ECE5),
    onSecondaryContainer = Color(0xFF1E2D24),
    tertiary = Color(0xFFA16207),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF0C7),
    onTertiaryContainer = Color(0xFF523102),
    background = Color(0xFFF4F7F3),
    onBackground = Color(0xFF18211B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF18211B),
    surfaceVariant = Color(0xFFE7EFE8),
    onSurfaceVariant = Color(0xFF4A584F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF3EE),
    surfaceContainer = Color(0xFFE5EDE6),
    surfaceContainerHigh = Color(0xFFDCE6DE),
    surfaceContainerHighest = Color(0xFFD2DED5),
    outline = Color(0xFF7B8C81),
    outlineVariant = Color(0xFFD3DFD6)
)

private val MatchaForestDarkScheme = darkColorScheme(
    primary = Color(0xFF7CD4A4),
    onPrimary = Color(0xFF0A2E1C),
    primaryContainer = Color(0xFF1B4631),
    onPrimaryContainer = Color(0xFFD8F3E4),
    secondary = Color(0xFF9EB5A6),
    onSecondary = Color(0xFF16241B),
    secondaryContainer = Color(0xFF25342A),
    onSecondaryContainer = Color(0xFFDFECE4),
    tertiary = Color(0xFFFACC15),
    onTertiary = Color(0xFF362600),
    tertiaryContainer = Color(0xFF473607),
    onTertiaryContainer = Color(0xFFFEF9C3),
    background = Color(0xFF101512),
    onBackground = Color(0xFFECF3EE),
    surface = Color(0xFF171E19),
    onSurface = Color(0xFFECF3EE),
    surfaceVariant = Color(0xFF222C25),
    onSurfaceVariant = Color(0xFFA0B1A5),
    surfaceContainerLowest = Color(0xFF0D110E),
    surfaceContainerLow = Color(0xFF1B231D),
    surfaceContainer = Color(0xFF202A23),
    surfaceContainerHigh = Color(0xFF28332B),
    surfaceContainerHighest = Color(0xFF313E35),
    outline = Color(0xFF6B7D71),
    outlineVariant = Color(0xFF2E3B32)
)

// === 4. 暮色琥珀 ===
private val AmberDuskLightScheme = lightColorScheme(
    primary = Color(0xFFB45309),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFDE6C4),
    onPrimaryContainer = Color(0xFF5C2802),
    secondary = Color(0xFF6B5446),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEFE4DB),
    onSecondaryContainer = Color(0xFF31231B),
    tertiary = Color(0xFF2563EB),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDBEAFE),
    onTertiaryContainer = Color(0xFF1E3A8A),
    background = Color(0xFFFAF5F0),
    onBackground = Color(0xFF211914),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF211914),
    surfaceVariant = Color(0xFFF2E8DF),
    onSurfaceVariant = Color(0xFF5E5047),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5EDE5),
    surfaceContainer = Color(0xFFEFE4D9),
    surfaceContainerHigh = Color(0xFFE8D9CB),
    surfaceContainerHighest = Color(0xFFE0CEBD),
    outline = Color(0xFF938174),
    outlineVariant = Color(0xFFE4D5C7)
)

private val AmberDuskDarkScheme = darkColorScheme(
    primary = Color(0xFFFDBA74),
    onPrimary = Color(0xFF431C03),
    primaryContainer = Color(0xFF5C2C0C),
    onPrimaryContainer = Color(0xFFFFEDD5),
    secondary = Color(0xFFC2AEA1),
    onSecondary = Color(0xFF291E18),
    secondaryContainer = Color(0xFF342822),
    onSecondaryContainer = Color(0xFFF0E3DA),
    tertiary = Color(0xFF93C5FD),
    onTertiary = Color(0xFF0C2454),
    tertiaryContainer = Color(0xFF1E3A5F),
    onTertiaryContainer = Color(0xFFDBEAFE),
    background = Color(0xFF15110F),
    onBackground = Color(0xFFF6EFEA),
    surface = Color(0xFF1E1916),
    onSurface = Color(0xFFF6EFEA),
    surfaceVariant = Color(0xFF2B2420),
    onSurfaceVariant = Color(0xFFB8A89D),
    surfaceContainerLowest = Color(0xFF110D0B),
    surfaceContainerLow = Color(0xFF221D1A),
    surfaceContainer = Color(0xFF28221E),
    surfaceContainerHigh = Color(0xFF312A25),
    surfaceContainerHighest = Color(0xFF3B332D),
    outline = Color(0xFF817267),
    outlineVariant = Color(0xFF3D342E)
)

// === 5. 極簡石墨 ===
private val MinimalGraphiteLightScheme = lightColorScheme(
    primary = Color(0xFF27272A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4E4E7),
    onPrimaryContainer = Color(0xFF18181B),
    secondary = Color(0xFF52525B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEAEAEF),
    onSecondaryContainer = Color(0xFF27272A),
    tertiary = Color(0xFFA16207),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF5C3404),
    background = Color(0xFFF7F7F8),
    onBackground = Color(0xFF141417),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141417),
    surfaceVariant = Color(0xFFECECEF),
    onSurfaceVariant = Color(0xFF52525B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F2F4),
    surfaceContainer = Color(0xFFEBEBEE),
    surfaceContainerHigh = Color(0xFFE4E4E8),
    surfaceContainerHighest = Color(0xFFDCDBE0),
    outline = Color(0xFF888891),
    outlineVariant = Color(0xFFE0E0E5)
)

private val MinimalGraphiteDarkScheme = darkColorScheme(
    primary = Color(0xFFE4E4E7),
    onPrimary = Color(0xFF18181B),
    primaryContainer = Color(0xFF323238),
    onPrimaryContainer = Color(0xFFF4F4F5),
    secondary = Color(0xFFA1A1AA),
    onSecondary = Color(0xFF18181B),
    secondaryContainer = Color(0xFF27272D),
    onSecondaryContainer = Color(0xFFE4E4E7),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF3B2300),
    tertiaryContainer = Color(0xFF452B07),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF101012),
    onBackground = Color(0xFFF4F4F5),
    surface = Color(0xFF18181B),
    onSurface = Color(0xFFF4F4F5),
    surfaceVariant = Color(0xFF242429),
    onSurfaceVariant = Color(0xFFA1A1AA),
    surfaceContainerLowest = Color(0xFF0C0C0E),
    surfaceContainerLow = Color(0xFF1C1C20),
    surfaceContainer = Color(0xFF222227),
    surfaceContainerHigh = Color(0xFF2A2A30),
    surfaceContainerHighest = Color(0xFF33333A),
    outline = Color(0xFF71717A),
    outlineVariant = Color(0xFF32323A)
)

/**
 * 依據使用者選取之 [AppColorPalette] 與深淺色狀態解析完整 M3 多層表面色 [ColorScheme]
 */
fun resolveAppColorScheme(palette: AppColorPalette, darkTheme: Boolean): ColorScheme {
    return when (palette) {
        AppColorPalette.DAYFLOW_PAPER -> if (darkTheme) DayFlowPaperDarkScheme else DayFlowPaperLightScheme
        AppColorPalette.MORNING_INDIGO -> if (darkTheme) MorningIndigoDarkScheme else MorningIndigoLightScheme
        AppColorPalette.MATCHA_FOREST -> if (darkTheme) MatchaForestDarkScheme else MatchaForestLightScheme
        AppColorPalette.AMBER_DUSK -> if (darkTheme) AmberDuskDarkScheme else AmberDuskLightScheme
        AppColorPalette.MINIMAL_GRAPHITE -> if (darkTheme) MinimalGraphiteDarkScheme else MinimalGraphiteLightScheme
    }
}
