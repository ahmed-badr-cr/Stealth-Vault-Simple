package com.stealth.vaultnotes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Shared true-black AMOLED palette for the public notes, vault, and editor surfaces.
 */
object AmoledPalette {
    val Canvas = Color(0xFF000000)
    val Chrome = Color(0xFF0A0B0E)
    val Card = Color(0xFF111318)
    val CardElevated = Color(0xFF171A21)
    val Border = Color(0xFF222733)
    val Accent = Color(0xFF38BDF8)
    val AccentMuted = Color(0xFF0C2A3B)
    val OnAccent = Color(0xFF04131C)
    val TextPrimary = Color(0xFFF4F7FA)
    val TextSecondary = Color(0xFF8E98A8)
    val TextMuted = Color(0xFF5D6675)
    val PinAmber = Color(0xFFFBBF24)
    val Danger = Color(0xFFFB7185)
    val DangerMuted = Color(0xFF2C1219)
    val Success = Color(0xFF34D399)
    val SuccessMuted = Color(0xFF0E2920)
}

val AmoledDialogShape: Shape = RoundedCornerShape(24.dp)
val AmoledCardShape: Shape = RoundedCornerShape(20.dp)
val AmoledPillShape: Shape = RoundedCornerShape(50)

private val AmoledDarkColorScheme = darkColorScheme(
    background = AmoledPalette.Canvas,
    surface = AmoledPalette.Chrome,
    surfaceVariant = AmoledPalette.Card,
    primary = AmoledPalette.Accent,
    onPrimary = AmoledPalette.OnAccent,
    primaryContainer = AmoledPalette.AccentMuted,
    onPrimaryContainer = AmoledPalette.Accent,
    secondary = AmoledPalette.Accent,
    onSecondary = AmoledPalette.OnAccent,
    secondaryContainer = AmoledPalette.AccentMuted,
    onSecondaryContainer = AmoledPalette.Accent,
    surfaceContainerLowest = AmoledPalette.Canvas,
    surfaceContainerLow = AmoledPalette.Chrome,
    surfaceContainer = AmoledPalette.Card,
    surfaceContainerHigh = AmoledPalette.CardElevated,
    surfaceContainerHighest = AmoledPalette.CardElevated,
    outline = AmoledPalette.Border,
    outlineVariant = AmoledPalette.Border,
    scrim = Color(0xCC000000),
    error = AmoledPalette.Danger,
    onBackground = AmoledPalette.TextPrimary,
    onSurface = AmoledPalette.TextPrimary,
    onSurfaceVariant = AmoledPalette.TextSecondary
)

@Composable
fun AmoledVaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AmoledDarkColorScheme,
        content = content
    )
}
