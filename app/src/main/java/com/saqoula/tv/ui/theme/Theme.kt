package com.saqoula.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

val Gold = Color(0xFFD4AF37)
val DeepNavy = Color(0xFF0B1220)
val CardNavy = Color(0xFF14233D)
val SoftWhite = Color(0xFFF5F1E6)
val Muted = Color(0xFF9FB0C9)
val AlertRed = Color(0xFFB3261E)

private val SaqoulaColors = darkColorScheme(
    primary = Gold,
    onPrimary = DeepNavy,
    secondary = Gold,
    background = DeepNavy,
    onBackground = SoftWhite,
    surface = CardNavy,
    onSurface = SoftWhite,
)

@Composable
fun SaqoulaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SaqoulaColors,
        typography = Typography(),
        content = content,
    )
}
