package com.example.notepad.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * DayFlow 統一圓角層級（供 MaterialTheme 與共用元件遵循一致視覺語彙）
 */
object AppRadii {
    val chip = 10.dp
    val control = 14.dp
    val card = 18.dp
    val hero = 22.dp
    val dialog = 24.dp
    val sheet = 28.dp
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(AppRadii.card),
    large = RoundedCornerShape(AppRadii.hero),
    extraLarge = RoundedCornerShape(AppRadii.sheet)
)
