package com.stealth.vaultnotes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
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
    val BorderSubtle = Color(0xFF1A1E28)
    val SurfaceTint = Color(0xFF141820)
    val AccentGlow = Color(0x1A38BDF8)
    val PinTint = Color(0x0AFBBF24)
    val PinBorder = Color(0x47FBBF24)
}

val WideLayoutBreakpoint: Dp = 520.dp
fun isWideScreenWidth(maxWidth: Dp): Boolean = maxWidth >= WideLayoutBreakpoint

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
    scrim = AmoledPalette.Canvas.copy(alpha = 0.8f),
    error = AmoledPalette.Danger,
    onError = AmoledPalette.OnAccent,
    errorContainer = AmoledPalette.DangerMuted,
    onErrorContainer = AmoledPalette.Danger,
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

 
@Composable
fun AmoledCircleIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    enabled: Boolean = true,
    containerColor: Color = AmoledPalette.Card,
    borderColor: Color = AmoledPalette.Border,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .border(1.dp, borderColor, CircleShape)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}
