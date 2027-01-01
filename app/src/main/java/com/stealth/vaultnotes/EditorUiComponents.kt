package com.stealth.vaultnotes

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.FormatAlignRight
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatColorReset
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Dialog

@Composable
fun EditorToolbarPillButton(
    onClick: () -> Unit,
    isActive: Boolean = false,
    enabled: Boolean = true,
    minWidth: Dp = 38.dp,
    height: Dp = 38.dp,
    horizontalPadding: Dp = 0.dp,
    activeContainerColor: Color = AmoledPalette.AccentMuted,
    activeBorderColor: Color = AmoledPalette.Accent.copy(alpha = 0.35f),
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val animatedBg by animateColorAsState(
        targetValue = if (isActive) activeContainerColor else Color.Transparent,
        label = "editorToolbarBackground"
    )
    val animatedBorder by animateColorAsState(
        targetValue = if (isActive) activeBorderColor else Color.Transparent,
        label = "editorToolbarBorder"
    )
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = minWidth)
            .height(height)
            .clip(AmoledPillShape)
            .background(animatedBg)
            .border(1.dp, animatedBorder, AmoledPillShape)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorTopBar(
    context: Context,
    isPrivateNote: Boolean,
    isPinned: Boolean,
    isSaving: Boolean,
    showNoteOptions: Boolean,
    canMoveToTrash: Boolean,
    onBackClick: () -> Unit,
    onUndoClick: () -> Unit,
    onRedoClick: () -> Unit,
    onSaveClick: () -> Unit,
    onOptionsMenuChange: (Boolean) -> Unit,
    onTogglePin: () -> Unit,
    onExportPdf: () -> Unit,
    onMoveToTrash: () -> Unit
) {
    Column(Modifier.fillMaxWidth().background(AmoledPalette.Chrome)) {
        TopAppBar(
            modifier = Modifier.statusBarsPadding(),
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = AmoledPalette.Chrome),
            navigationIcon = {
                AmoledCircleIconButton(
                    size = 40.dp,
                    modifier = Modifier.padding(start = 14.dp),
                    enabled = !isSaving,
                    onClick = onBackClick
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, AppLanguage.text(context, "Back", "رجوع"),
                        tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                }
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (isPrivateNote) {
                        Row(
                            modifier = Modifier.clip(AmoledPillShape)
                                .background(AmoledPalette.AccentMuted)
                                .border(1.dp, AmoledPalette.Accent.copy(alpha = 0.28f), AmoledPillShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = AmoledPalette.Accent, modifier = Modifier.size(14.dp))
                            Text(AppLanguage.text(context, "Private", "خاصة"), fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold, color = AmoledPalette.Accent)
                        }
                    } else {
                        Text(AppLanguage.text(context, "Note", "ملاحظة"), fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold, color = AmoledPalette.TextPrimary)
                    }
                    AnimatedVisibility(visible = isPinned, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                        Box(
                            Modifier.clip(AmoledPillShape).background(AmoledPalette.PinTint)
                                .padding(horizontal = 7.dp, vertical = 5.dp)
                        ) {
                            Icon(Icons.Default.PushPin, AppLanguage.text(context, "Pinned", "مثبّتة"),
                                tint = AmoledPalette.PinAmber, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            },
            actions = {
                Row(
                    modifier = Modifier.padding(end = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AmoledCircleIconButton(onClick = onUndoClick, size = 40.dp) {
                        Icon(Icons.AutoMirrored.Filled.Undo, AppLanguage.text(context, "Undo", "تراجع"),
                            tint = AmoledPalette.TextSecondary, modifier = Modifier.size(20.dp))
                    }
                    AmoledCircleIconButton(onClick = onRedoClick, size = 40.dp) {
                        Icon(Icons.AutoMirrored.Filled.Redo, AppLanguage.text(context, "Redo", "إعادة"),
                            tint = AmoledPalette.TextSecondary, modifier = Modifier.size(20.dp))
                    }
                    AmoledCircleIconButton(
                        onClick = onSaveClick, enabled = !isSaving, size = 40.dp,
                        containerColor = AmoledPalette.AccentMuted, borderColor = AmoledPalette.Accent
                    ) {
                        AnimatedContent(targetState = isSaving, label = "editorSaveState") { saving ->
                            if (saving) {
                                CircularProgressIndicator(Modifier.size(16.dp), color = AmoledPalette.Accent, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Check, AppLanguage.text(context, "Save", "حفظ"),
                                    tint = AmoledPalette.Accent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    Box {
                        AmoledCircleIconButton(onClick = { onOptionsMenuChange(true) }, size = 40.dp) {
                            Icon(Icons.Default.MoreVert, AppLanguage.text(context, "More options", "المزيد"),
                                tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                        }
                        DropdownMenu(
                            expanded = showNoteOptions,
                            onDismissRequest = { onOptionsMenuChange(false) },
                            modifier = Modifier.background(AmoledPalette.CardElevated)
                                .border(1.dp, AmoledPalette.BorderSubtle, RoundedCornerShape(16.dp))
                        ) {
                            DropdownMenuItem(
                                text = { Text(AppLanguage.text(context, if (isPinned) "Unpin note" else "Pin note",
                                    if (isPinned) "إلغاء تثبيت الملاحظة" else "تثبيت الملاحظة"), color = AmoledPalette.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.PushPin, null, tint = if (isPinned) AmoledPalette.PinAmber else AmoledPalette.TextSecondary) },
                                onClick = { onOptionsMenuChange(false); onTogglePin() }
                            )
                            DropdownMenuItem(
                                text = { Text(AppLanguage.text(context, "Export as PDF", "تصدير PDF"), color = AmoledPalette.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, null, tint = AmoledPalette.Accent) },
                                onClick = { onOptionsMenuChange(false); onExportPdf() }
                            )
                            if (canMoveToTrash) {
                                HorizontalDivider(color = AmoledPalette.BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = { Text(AppLanguage.text(context, "Move to Trash", "نقل إلى المحذوفات"), color = AmoledPalette.Danger) },
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = AmoledPalette.Danger) },
                                    onClick = { onOptionsMenuChange(false); onMoveToTrash() }
                                )
                            }
                        }
                    }
                }
            }
        )
        HorizontalDivider(color = AmoledPalette.BorderSubtle, thickness = 0.5.dp)
    }
}

@Composable
fun EditorTitleInput(
    context: Context,
    title: String,
    textDirection: String,
    isPrivateNote: Boolean,
    onTitleChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val direction = if (isEditorRtl(textDirection)) TextDirection.Rtl else TextDirection.Ltr
    Box(
        modifier = modifier.fillMaxWidth().background(AmoledPalette.Canvas),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
            TextField(
                value = title,
                onValueChange = onTitleChange,
                singleLine = false,
                maxLines = 2,
                keyboardOptions = KeyboardOptions(autoCorrect = !isPrivateNote),
                textStyle = TextStyle(
                    fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold,
                    color = AmoledPalette.TextPrimary, textDirection = direction, textAlign = TextAlign.Start
                ),
                placeholder = {
                    Text(
                        AppLanguage.text(context, "Note title...", "عنوان الملاحظة..."),
                        fontSize = 21.sp, fontWeight = FontWeight.Bold, color = AmoledPalette.TextMuted,
                        modifier = Modifier.fillMaxWidth(),
                        style = TextStyle(textDirection = direction, textAlign = TextAlign.Start)
                    )
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                    cursorColor = AmoledPalette.Accent, focusedTextColor = AmoledPalette.TextPrimary,
                    unfocusedTextColor = AmoledPalette.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 22.dp),
                thickness = 0.5.dp, color = AmoledPalette.BorderSubtle
            )
        }
    }
}

@Composable
fun EditorColorPickerBar(
    context: Context,
    visible: Boolean,
    isTextColorMode: Boolean,
    onSelectTextColor: (String) -> Unit,
    onSelectHighlightColor: (String) -> Unit,
    onClose: () -> Unit
) {
    var lastTextMode by remember { mutableStateOf(isTextColorMode) }
    if (visible) lastTextMode = isTextColorMode
    val textPalette = listOf(
        "#F4F7FA" to AmoledPalette.TextPrimary,
        "#38BDF8" to AmoledPalette.Accent,
        "#FBBF24" to AmoledPalette.PinAmber,
        "#34D399" to AmoledPalette.Success,
        "#FB7185" to AmoledPalette.Danger,
        "#8E98A8" to AmoledPalette.TextSecondary,
        "#5D6675" to AmoledPalette.TextMuted
    )
    val highlightPalette = listOf(
        "transparent" to AmoledPalette.Card,
        "#6B4E08" to Color(0xFF85610B),
        "#0E4A6B" to Color(0xFF155E85),
        "#5E1C2B" to Color(0xFF7A2438),
        "#134E3A" to Color(0xFF1A664C),
        "#3B2667" to Color(0xFF4F348A),
        "#2E3545" to Color(0xFF3E475C)
    )
    AnimatedVisibility(visible = visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Surface(
            shape = RoundedCornerShape(20.dp), color = AmoledPalette.Card,
            border = BorderStroke(1.dp, AmoledPalette.Border),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    AppLanguage.text(context, if (lastTextMode) "Text color" else "Highlight",
                        if (lastTextMode) "لون النص" else "تمييز"),
                    color = AmoledPalette.TextSecondary, fontSize = 12.sp
                )
                (if (lastTextMode) textPalette else highlightPalette).forEach { (hex, composeColor) ->
                    Box(
                        modifier = Modifier.size(34.dp).clip(CircleShape).background(composeColor)
                            .border(1.5.dp, if (hex == "transparent") AmoledPalette.Border else Color.White.copy(alpha = 0.55f), CircleShape)
                            .clickable {
                                if (lastTextMode) onSelectTextColor(hex) else onSelectHighlightColor(hex)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (hex == "transparent") {
                            Icon(Icons.Default.FormatColorReset, AppLanguage.text(context, "Remove highlight", "إزالة التمييز"),
                                tint = AmoledPalette.TextPrimary, modifier = Modifier.size(17.dp))
                        }
                    }
                }
                AmoledCircleIconButton(onClick = onClose, size = 32.dp) {
                    Text("×", color = AmoledPalette.TextSecondary, fontSize = 20.sp)
                }
            }
        }
    }
}

@Composable
fun EditorBottomDock(
    context: Context,
    showColorPickerForText: Boolean,
    showHighlightPicker: Boolean,
    isBoldActive: Boolean,
    isItalicActive: Boolean,
    isUnderlineActive: Boolean,
    isStrikeActive: Boolean,
    fontSizeLevel: Int,
    isChecklistActive: Boolean,
    isBulletListActive: Boolean,
    isNumberedListActive: Boolean,
    alignState: Int,
    defaultAlignForDirection: Int,
    textDirection: String,
    wordCount: Int,
    charCount: Int,
    readingTimeText: String,
    onSelectTextColor: (String) -> Unit,
    onSelectHighlightColor: (String) -> Unit,
    onClosePickers: () -> Unit,
    onToggleBold: () -> Unit,
    onToggleItalic: () -> Unit,
    onToggleUnderline: () -> Unit,
    onToggleStrike: () -> Unit,
    onDecreaseFontSize: () -> Unit,
    onIncreaseFontSize: () -> Unit,
    onToggleTextColorPicker: () -> Unit,
    onToggleHighlightPicker: () -> Unit,
    onClearFormatting: () -> Unit,
    onInsertChecklist: () -> Unit,
    onToggleBulletList: () -> Unit,
    onToggleNumberedList: () -> Unit,
    onInsertImage: () -> Unit,
    onCycleAlignment: () -> Unit,
    onSetRtl: () -> Unit,
    onSetLtr: () -> Unit
) {
    val density = LocalDensity.current
    val imeVisible = isImeOpen(
        WindowInsets.ime.getBottom(density),
        WindowInsets.navigationBars.getBottom(density)
    )
    Column(
        Modifier.fillMaxWidth().background(AmoledPalette.Chrome)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    ) {
        HorizontalDivider(color = AmoledPalette.BorderSubtle, thickness = 0.5.dp)
        EditorColorPickerBar(
            context, showColorPickerForText || showHighlightPicker, showColorPickerForText,
            onSelectTextColor, onSelectHighlightColor, onClosePickers
        )
        Surface(
            shape = RoundedCornerShape(22.dp), color = AmoledPalette.Card,
            border = BorderStroke(1.dp, AmoledPalette.Border),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            val toolbarScrollState = rememberScrollState()
            Box {
                Row(
                    modifier = Modifier.horizontalScroll(toolbarScrollState).padding(horizontal = 5.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    EditorToolbarPillButton(isActive = isBoldActive, horizontalPadding = 8.dp, onClick = onToggleBold) {
                        Text("B", color = if (isBoldActive) AmoledPalette.Accent else AmoledPalette.TextPrimary,
                            fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    }
                    EditorToolbarPillButton(isActive = isItalicActive, horizontalPadding = 8.dp, onClick = onToggleItalic) {
                        Text("I", color = if (isItalicActive) AmoledPalette.Accent else AmoledPalette.TextPrimary,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    EditorToolbarPillButton(isActive = isUnderlineActive, horizontalPadding = 8.dp, onClick = onToggleUnderline) {
                        Text("U", color = if (isUnderlineActive) AmoledPalette.Accent else AmoledPalette.TextPrimary,
                            textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    EditorToolbarPillButton(isActive = isStrikeActive, horizontalPadding = 8.dp, onClick = onToggleStrike) {
                        Text("S", color = if (isStrikeActive) AmoledPalette.Accent else AmoledPalette.TextPrimary,
                            textDecoration = TextDecoration.LineThrough, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    toolbarDivider()
                    Surface(shape = AmoledPillShape, color = AmoledPalette.CardElevated,
                        border = BorderStroke(1.dp, AmoledPalette.BorderSubtle)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EditorToolbarPillButton(enabled = fontSizeLevel > 1, onClick = onDecreaseFontSize, horizontalPadding = 7.dp) {
                                Text("A-", color = if (fontSizeLevel > 1) AmoledPalette.TextPrimary else AmoledPalette.TextMuted,
                                    fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            Text("$fontSizeLevel", color = AmoledPalette.TextSecondary, fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold)
                            EditorToolbarPillButton(enabled = fontSizeLevel < 7, onClick = onIncreaseFontSize, horizontalPadding = 7.dp) {
                                Text("A+", color = if (fontSizeLevel < 7) AmoledPalette.TextPrimary else AmoledPalette.TextMuted,
                                    fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                    EditorToolbarPillButton(isActive = showColorPickerForText, onClick = onToggleTextColorPicker) {
                        Icon(Icons.Default.FormatColorText, AppLanguage.text(context, "Text color", "لون النص"),
                            tint = if (showColorPickerForText) AmoledPalette.Accent else AmoledPalette.TextPrimary)
                    }
                    EditorToolbarPillButton(
                        isActive = showHighlightPicker, activeContainerColor = AmoledPalette.PinTint,
                        activeBorderColor = AmoledPalette.PinBorder, onClick = onToggleHighlightPicker
                    ) {
                        Icon(Icons.Default.BorderColor, AppLanguage.text(context, "Highlight text", "تمييز النص"),
                            tint = if (showHighlightPicker) AmoledPalette.PinAmber else AmoledPalette.TextPrimary)
                    }
                    EditorToolbarPillButton(onClick = onClearFormatting) {
                        Icon(Icons.Default.FormatClear, AppLanguage.text(context, "Clear formatting", "مسح التنسيق"),
                            tint = AmoledPalette.TextPrimary)
                    }
                    toolbarDivider()
                    EditorToolbarPillButton(isActive = isChecklistActive, onClick = onInsertChecklist) {
                        Icon(Icons.Default.CheckBox, AppLanguage.text(context, "Checklist", "قائمة مهام"),
                            tint = if (isChecklistActive) AmoledPalette.Accent else AmoledPalette.TextPrimary)
                    }
                    EditorToolbarPillButton(isActive = isBulletListActive, onClick = onToggleBulletList) {
                        Icon(Icons.AutoMirrored.Filled.FormatListBulleted, AppLanguage.text(context, "Bullet list", "قائمة نقطية"),
                            tint = if (isBulletListActive) AmoledPalette.Accent else AmoledPalette.TextPrimary)
                    }
                    EditorToolbarPillButton(isActive = isNumberedListActive, onClick = onToggleNumberedList) {
                        Icon(Icons.Default.FormatListNumbered, AppLanguage.text(context, "Numbered list", "قائمة مرقّمة"),
                            tint = if (isNumberedListActive) AmoledPalette.Accent else AmoledPalette.TextPrimary)
                    }
                    EditorToolbarPillButton(onClick = onInsertImage) {
                        Icon(Icons.Default.Image, AppLanguage.text(context, "Insert image", "إدراج صورة"),
                            tint = AmoledPalette.TextPrimary)
                    }
                    toolbarDivider()
                    EditorToolbarPillButton(isActive = alignState != defaultAlignForDirection, onClick = onCycleAlignment) {
                        @Suppress("DEPRECATION")
                        val alignmentIcon = when (alignState) {
                            0 -> Icons.Default.FormatAlignRight
                            1 -> Icons.Default.FormatAlignCenter
                            else -> Icons.Default.FormatAlignLeft
                        }
                        Icon(alignmentIcon, AppLanguage.text(context, "Alignment", "المحاذاة"),
                            tint = if (alignState != defaultAlignForDirection) AmoledPalette.Accent else AmoledPalette.TextPrimary)
                    }
                    EditorToolbarPillButton(
                        isActive = textDirection == "rtl", horizontalPadding = 8.dp,
                        modifier = Modifier.semantics { contentDescription = AppLanguage.text(context,
                            "Right-to-left text direction", "اتجاه النص من اليمين إلى اليسار") },
                        onClick = onSetRtl
                    ) {
                        Text("RTL", color = if (textDirection == "rtl") AmoledPalette.Accent else AmoledPalette.TextSecondary,
                            fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    EditorToolbarPillButton(
                        isActive = textDirection == "ltr", horizontalPadding = 8.dp,
                        modifier = Modifier.semantics { contentDescription = AppLanguage.text(context,
                            "Left-to-right text direction", "اتجاه النص من اليسار إلى اليمين") },
                        onClick = onSetLtr
                    ) {
                        Text("LTR", color = if (textDirection == "ltr") AmoledPalette.Accent else AmoledPalette.TextSecondary,
                            fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                if (shouldShowToolbarStartFade(toolbarScrollState.value)) {
                    Box(Modifier.align(Alignment.CenterStart).width(24.dp).height(48.dp)
                        .background(Brush.horizontalGradient(listOf(AmoledPalette.Card, Color.Transparent))))
                }
                if (shouldShowToolbarEndFade(toolbarScrollState.value, toolbarScrollState.maxValue)) {
                    Box(Modifier.align(Alignment.CenterEnd).width(24.dp).height(48.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, AmoledPalette.Card))))
                }
            }
        }
        AnimatedVisibility(visible = !imeVisible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                statText(context, "Words", "الكلمات", wordCount.toString(), true)
                statDot()
                statText(context, "Characters", "الأحرف", charCount.toString(), false)
                statDot()
                statText(context, "Reading", "القراءة", readingTimeText, false)
            }
        }
    }
}

@Composable
private fun toolbarDivider() {
    Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(20.dp).background(AmoledPalette.Border))
}

@Composable
private fun statText(context: Context, en: String, ar: String, value: String, mutedValue: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(AppLanguage.text(context, en, ar), color = AmoledPalette.TextMuted, fontSize = 12.sp)
        Text(value, color = if (mutedValue) AmoledPalette.TextSecondary else AmoledPalette.TextSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun statDot() {
    Text("  ·  ", color = AmoledPalette.TextMuted, fontSize = 12.sp)
}

@Composable
fun EditorImageSourceDialog(
    context: Context,
    onDismiss: () -> Unit,
    onChooseGallery: () -> Unit,
    onTakePhoto: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = AmoledDialogShape, color = AmoledPalette.Card,
            border = BorderStroke(1.dp, AmoledPalette.Border),
            modifier = Modifier.fillMaxWidth().widthIn(max = 400.dp)
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(AppLanguage.text(context, "Insert Image", "إدراج صورة"),
                    color = AmoledPalette.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                ImageSourceOption(
                    title = AppLanguage.text(context, "Choose from Gallery", "اختيار من المعرض"),
                    subtitle = AppLanguage.text(context, "Pick an existing image", "اختر صورة من جهازك"),
                    icon = { Icon(Icons.Default.PhotoLibrary, null, tint = AmoledPalette.Success) },
                    badgeColor = AmoledPalette.SuccessMuted,
                    onClick = onChooseGallery
                )
                ImageSourceOption(
                    title = AppLanguage.text(context, "Take a New Photo", "التقاط صورة جديدة"),
                    subtitle = AppLanguage.text(context, "Capture with camera", "التقط صورة بالكاميرا"),
                    icon = { Icon(Icons.Default.PhotoCamera, null, tint = AmoledPalette.Accent) },
                    badgeColor = AmoledPalette.AccentMuted,
                    onClick = onTakePhoto
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageSourceOption(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    badgeColor: Color,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AmoledPalette.CardElevated)
            .border(1.dp, AmoledPalette.BorderSubtle, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(badgeColor), contentAlignment = Alignment.Center) {
            icon()
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = AmoledPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = AmoledPalette.TextSecondary, fontSize = 12.sp)
        }
        Icon(Icons.Default.ChevronRight, null, tint = AmoledPalette.TextMuted)
    }
}

@Composable
fun EditorPrivatePdfWarningDialog(
    context: Context,
    onDismiss: () -> Unit,
    onConfirmExport: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = AmoledDialogShape, color = AmoledPalette.Card,
            border = BorderStroke(1.dp, AmoledPalette.PinBorder),
            modifier = Modifier.fillMaxWidth().widthIn(max = 400.dp)
        ) {
            Column(
                Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(AmoledPalette.PinTint)
                        .border(1.dp, AmoledPalette.PinBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.WarningAmber, null, tint = AmoledPalette.PinAmber, modifier = Modifier.size(26.dp))
                }
                Text(
                    AppLanguage.text(context, "Export private note?", "تصدير الملاحظة الخاصة؟"),
                    color = AmoledPalette.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp
                )
                Text(
                    AppLanguage.text(
                        context,
                        "The PDF will be created outside the encrypted vault and will not be protected by the app passcode. Continue only if you want an external copy of this note.",
                        "سيتم إنشاء ملف PDF خارج الخزنة المشفّرة، ولن يكون محميًا برمز مرور التطبيق. تابع فقط إذا كنت تريد نسخة خارجية من هذه الملاحظة."
                    ),
                    color = AmoledPalette.TextSecondary
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) {
                        Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
                    }
                    Button(
                        onClick = onConfirmExport,
                        shape = AmoledPillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.PinAmber, contentColor = AmoledPalette.OnAccent),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text(AppLanguage.text(context, "Continue", "متابعة"), color = AmoledPalette.OnAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
