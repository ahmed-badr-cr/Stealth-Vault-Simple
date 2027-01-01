package com.stealth.vaultnotes

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun VaultDocumentViewerTopBar(
    context: Context,
    item: VaultFileItem,
    subtitleText: String,
    trashBadgeText: String?,
    isTrashUrgent: Boolean,
    isClosing: Boolean,
    isTextDocument: Boolean,
    showPdfNightToggle: Boolean,
    isPdfNightMode: Boolean,
    showTextControlsToggle: Boolean,
    isTextControlsExpanded: Boolean,
    showActionsMenu: Boolean,
    onClose: () -> Unit,
    onTogglePdfNightMode: () -> Unit,
    onToggleTextControls: () -> Unit,
    onActionsMenuChange: (Boolean) -> Unit,
    onOpenInfo: () -> Unit,
    onOpenRename: () -> Unit,
    onOpenMoveFolder: () -> Unit,
    onRestoreToDevice: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRestoreFromTrash: () -> Unit,
    onPermanentDelete: () -> Unit
) {
    Column(Modifier.fillMaxWidth().background(AmoledPalette.Chrome)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AmoledCircleIconButton(onClick = onClose, enabled = !isClosing, size = 40.dp) {
                Icon(Icons.Default.Close, contentDescription = AppLanguage.text(context, "Close", "إغلاق"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.originalName, color = AmoledPalette.TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(subtitleText, color = AmoledPalette.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (trashBadgeText != null) {
                        val badgeColor = if (isTrashUrgent) AmoledPalette.Danger else AmoledPalette.PinAmber
                        val badgeBackground = if (isTrashUrgent) AmoledPalette.DangerMuted else AmoledPalette.PinTint
                        Text(trashBadgeText, color = badgeColor, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.clip(AmoledPillShape).background(badgeBackground).border(1.dp, badgeColor.copy(alpha = 0.55f), AmoledPillShape).padding(horizontal = 7.dp, vertical = 2.dp))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (showPdfNightToggle) {
                    AmoledCircleIconButton(onClick = onTogglePdfNightMode, enabled = !isClosing, size = 40.dp,
                        containerColor = if (isPdfNightMode) AmoledPalette.AccentMuted else AmoledPalette.Card,
                        borderColor = if (isPdfNightMode) AmoledPalette.Accent.copy(alpha = 0.55f) else AmoledPalette.Border) {
                        Icon(if (isPdfNightMode) Icons.Default.LightMode else Icons.Default.DarkMode, contentDescription = AppLanguage.text(context, "Toggle Dark PDF mode", "تبديل الوضع الليلي لملف PDF"),
                            tint = if (isPdfNightMode) AmoledPalette.Accent else AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                    }
                }
                if (showTextControlsToggle) {
                    AmoledCircleIconButton(onClick = onToggleTextControls, enabled = !isClosing, size = 40.dp,
                        containerColor = if (isTextControlsExpanded) AmoledPalette.AccentMuted else AmoledPalette.Card,
                        borderColor = if (isTextControlsExpanded) AmoledPalette.Accent.copy(alpha = 0.55f) else AmoledPalette.Border) {
                        Icon(Icons.Default.TextFields, contentDescription = AppLanguage.text(context, "Reading controls", "أدوات القراءة"),
                            tint = if (isTextControlsExpanded) AmoledPalette.Accent else AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                    }
                }
                Box {
                    AmoledCircleIconButton(onClick = { onActionsMenuChange(true) }, enabled = !isClosing, size = 40.dp) {
                        Icon(Icons.Default.MoreVert, contentDescription = AppLanguage.text(context, "More actions", "المزيد من الإجراءات"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                    }
                    androidx.compose.material3.MaterialTheme(shapes = androidx.compose.material3.MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(16.dp))) {
                        DropdownMenu(expanded = showActionsMenu, onDismissRequest = { onActionsMenuChange(false) },
                            modifier = Modifier.background(AmoledPalette.Card).border(1.dp, AmoledPalette.Border, RoundedCornerShape(16.dp))) {
                            DropdownMenuItem(text = { Text(AppLanguage.text(context, "File details", "تفاصيل الملف"), color = AmoledPalette.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.Info, null, tint = AmoledPalette.Accent) }, onClick = { onActionsMenuChange(false); onOpenInfo() })
                            DropdownMenuItem(text = { Text(AppLanguage.text(context, "Rename", "إعادة تسمية"), color = AmoledPalette.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null, tint = AmoledPalette.Accent) }, onClick = { onActionsMenuChange(false); onOpenRename() })
                            if (!item.isTrashed) DropdownMenuItem(text = { Text(AppLanguage.text(context, "Move to folder", "نقل إلى مجلد"), color = AmoledPalette.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.DriveFileMove, null, tint = AmoledPalette.PinAmber) }, onClick = { onActionsMenuChange(false); onOpenMoveFolder() })
                            DropdownMenuItem(text = { Text(AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"), color = AmoledPalette.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.Unarchive, null, tint = AmoledPalette.Accent) }, onClick = { onActionsMenuChange(false); onRestoreToDevice() })
                            HorizontalDivider(color = AmoledPalette.Border)
                            if (!item.isTrashed) {
                                DropdownMenuItem(text = { Text(AppLanguage.text(context, "Move to trash", "نقل إلى المحذوفات"), color = AmoledPalette.Danger) },
                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = AmoledPalette.Danger) }, onClick = { onActionsMenuChange(false); onMoveToTrash() })
                            } else {
                                DropdownMenuItem(text = { Text(AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"), color = AmoledPalette.Success) },
                                    leadingIcon = { Icon(Icons.Default.Restore, null, tint = AmoledPalette.Success) }, onClick = { onActionsMenuChange(false); onRestoreFromTrash() })
                                DropdownMenuItem(text = { Text(AppLanguage.text(context, "Delete permanently", "حذف نهائيًا"), color = AmoledPalette.Danger) },
                                    leadingIcon = { Icon(Icons.Default.DeleteForever, null, tint = AmoledPalette.Danger) }, onClick = { onActionsMenuChange(false); onPermanentDelete() })
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = AmoledPalette.Border, thickness = 1.dp)
    }
}

@Composable
fun VaultTextReaderControlsBar(
    context: Context,
    visible: Boolean,
    fontSizeSp: Int,
    isMonospace: Boolean,
    canCopySafely: Boolean,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    onToggleMonospace: () -> Unit,
    onCopyText: () -> Unit
) {
    var copiedRecently by remember { mutableStateOf(false) }
    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(1800L)
            copiedRecently = false
        }
    }
    AnimatedVisibility(visible = visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column {
            Row(Modifier.fillMaxWidth().background(AmoledPalette.SurfaceTint).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Row(Modifier.fillMaxWidth().widthIn(max = 680.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.clip(AmoledPillShape).background(AmoledPalette.CardElevated).border(1.dp, AmoledPalette.Border, AmoledPillShape).padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("A−", color = if (fontSizeSp > PDF_TEXT_FONT_MIN_SP) AmoledPalette.TextPrimary else AmoledPalette.TextMuted, modifier = Modifier.clickable(enabled = fontSizeSp > PDF_TEXT_FONT_MIN_SP, onClick = onDecreaseFont).padding(4.dp))
                        Text("${fontSizeSp}sp", color = AmoledPalette.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("A+", color = if (fontSizeSp < PDF_TEXT_FONT_MAX_SP) AmoledPalette.TextPrimary else AmoledPalette.TextMuted, modifier = Modifier.clickable(enabled = fontSizeSp < PDF_TEXT_FONT_MAX_SP, onClick = onIncreaseFont).padding(4.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.clip(AmoledPillShape).background(if (isMonospace) AmoledPalette.AccentMuted else AmoledPalette.CardElevated)
                            .border(1.dp, if (isMonospace) AmoledPalette.Accent else AmoledPalette.Border, AmoledPillShape)
                            .clickable(onClick = onToggleMonospace).padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Default.Code, null, tint = if (isMonospace) AmoledPalette.Accent else AmoledPalette.TextSecondary, modifier = Modifier.size(15.dp))
                            Text(AppLanguage.text(context, "Mono", "أحادي"), color = if (isMonospace) AmoledPalette.Accent else AmoledPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(Modifier.clip(AmoledPillShape).background(AmoledPalette.CardElevated).border(1.dp, AmoledPalette.Border, AmoledPillShape)
                            .clickable(onClick = { onCopyText(); if (canCopySafely) copiedRecently = true })
                            .padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(if (copiedRecently) Icons.Default.Check else Icons.Default.ContentCopy, null,
                                tint = if (copiedRecently) AmoledPalette.Success else AmoledPalette.Accent, modifier = Modifier.size(15.dp))
                            Text(if (copiedRecently) AppLanguage.text(context, "Copied", "تم النسخ") else AppLanguage.text(context, "Copy", "نسخ"),
                                color = AmoledPalette.TextPrimary.copy(alpha = if (canCopySafely) 1f else 0.5f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            HorizontalDivider(color = AmoledPalette.BorderSubtle, thickness = 1.dp)
        }
    }
}

@Composable
fun VaultTextDocumentCanvas(
    context: Context,
    textContent: String,
    isTruncated: Boolean,
    fontSizeSp: Int,
    isMonospace: Boolean,
    modifier: Modifier = Modifier
) {
    if (textContent.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Card(Modifier.widthIn(max = 320.dp), shape = AmoledCardShape, colors = CardDefaults.cardColors(containerColor = AmoledPalette.Card),
                border = BorderStroke(1.dp, AmoledPalette.Border)) {
                Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(50)).background(AmoledPalette.AccentMuted), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Description, null, tint = AmoledPalette.Accent, modifier = Modifier.size(24.dp))
                    }
                    Text(AppLanguage.text(context, "This text file is empty.", "هذا الملف النصي فارغ."), color = AmoledPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    } else {
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.fillMaxWidth().widthIn(max = 680.dp).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 40.dp + navBarBottom),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (isTruncated) {
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = AmoledPalette.CardElevated),
                        border = BorderStroke(1.dp, AmoledPalette.PinAmber.copy(alpha = 0.4f))) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, null, tint = AmoledPalette.PinAmber, modifier = Modifier.size(16.dp))
                            Text(AppLanguage.text(context, "Showing the first 2,000,000 characters. Restore to device to view the full file.", "يتم عرض أول 2,000,000 حرف فقط. استعد الملف إلى الجهاز لعرضه بالكامل."),
                                color = AmoledPalette.TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
                SelectionContainer {
                    Text(textContent, color = AmoledPalette.TextPrimary, fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp * 1.6f).sp,
                        fontFamily = if (isMonospace) FontFamily.Monospace else FontFamily.Default)
                }
            }
        }
    }
}

@Composable
fun VaultPdfFloatingControlsBar(
    context: Context,
    currentPageIndex: Int,
    pageCount: Int,
    pdfScale: Float,
    ltrIsolate: (String) -> String,
    onOpenGoToPage: () -> Unit,
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.navigationBarsPadding().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = AmoledPillShape, color = AmoledPalette.Chrome.copy(alpha = 0.88f), border = BorderStroke(1.dp, AmoledPalette.Border),
            modifier = Modifier.clip(AmoledPillShape).clickable(enabled = pageCount > 1, onClick = onOpenGoToPage)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ltrIsolate("${(currentPageIndex + 1).coerceIn(1, pageCount)} / $pageCount"), color = AmoledPalette.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                if (pageCount > 1) Icon(Icons.Default.UnfoldMore, contentDescription = AppLanguage.text(context, "Go to page", "الانتقال إلى صفحة"), tint = AmoledPalette.Accent, modifier = Modifier.size(15.dp))
            }
        }
        AnimatedVisibility(visible = pdfScale > 1.05f, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
            Surface(shape = AmoledPillShape, color = AmoledPalette.Chrome.copy(alpha = 0.88f), border = BorderStroke(1.dp, AmoledPalette.Accent.copy(alpha = 0.45f)),
                modifier = Modifier.clip(AmoledPillShape).clickable(onClick = onResetZoom)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = AppLanguage.text(context, "Reset zoom", "إعادة ضبط التكبير"), tint = AmoledPalette.Accent, modifier = Modifier.size(15.dp))
                    Text(ltrIsolate(formatZoomMultiplierLabel(pdfScale)), color = AmoledPalette.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun VaultPdfGoToPageDialog(
    context: Context,
    currentPageIndex: Int,
    pageCount: Int,
    onDismiss: () -> Unit,
    onJumpToPage: (Int) -> Unit
) {
    var inputText by remember(currentPageIndex, pageCount) { mutableStateOf("${(currentPageIndex + 1).coerceIn(1, pageCount)}") }
    var sliderPage by remember(currentPageIndex, pageCount) { mutableFloatStateOf((currentPageIndex + 1).coerceIn(1, pageCount).toFloat()) }
    var inlineError by remember { mutableStateOf<String?>(null) }
    fun submit() {
        val target = parseTargetPdfPageIndex(inputText, pageCount)
        if (target == null) inlineError = AppLanguage.text(context, "Enter a valid page (1–$pageCount).", "أدخل رقم صفحة صحيحًا (1–$pageCount).")
        else onJumpToPage(target)
    }
    AmoledVaultDialogShell(onDismissRequest = onDismiss, title = AppLanguage.text(context, "Go to page", "الانتقال إلى صفحة"),
        icon = Icons.Default.FindInPage, subtitle = AppLanguage.text(context, "Enter a page number between 1 and $pageCount", "أدخل رقم صفحة بين 1 و$pageCount"),
        footerActions = {
            TextButton(onClick = onDismiss) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) }
            Button(onClick = ::submit, shape = AmoledPillShape, colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)) {
                Text(AppLanguage.text(context, "Go", "انتقال"), fontWeight = FontWeight.Bold)
            }
        }) {
        OutlinedTextField(value = inputText, onValueChange = { value ->
            inputText = value
            inlineError = null
            value.toIntOrNull()?.takeIf { it in 1..pageCount }?.let { sliderPage = it.toFloat() }
        }, modifier = Modifier.fillMaxWidth(), singleLine = true, isError = inlineError != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }), colors = amoledVaultOutlinedTextFieldColors(),
            supportingText = { inlineError?.let { Text(it, color = AmoledPalette.Danger) } })
        if (pageCount > 1) {
            Slider(value = sliderPage, onValueChange = { value ->
                val page = value.roundToInt().coerceIn(1, pageCount)
                sliderPage = page.toFloat()
                inputText = page.toString()
                inlineError = null
            }, valueRange = 1f..pageCount.toFloat(), colors = SliderDefaults.colors(thumbColor = AmoledPalette.Accent,
                activeTrackColor = AmoledPalette.Accent, inactiveTrackColor = AmoledPalette.Border))
        }
    }
}

@Composable
fun VaultPdfPageCard(
    context: Context,
    pageIndex: Int,
    bitmap: Bitmap?,
    isFinished: Boolean,
    isNightMode: Boolean,
    onRetryPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nightColorFilter = remember { ColorFilter.colorMatrix(ColorMatrix(pdfNightModeSoftInvertMatrixValues())) }
    when {
        bitmap != null -> Box(modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White).border(1.dp, AmoledPalette.Border, RoundedCornerShape(10.dp))) {
            Image(bitmap = bitmap.asImageBitmap(), contentDescription = AppLanguage.text(context, "PDF page ${pageIndex + 1}", "صفحة PDF رقم ${pageIndex + 1}"),
                contentScale = ContentScale.FillWidth, colorFilter = if (isNightMode) nightColorFilter else null, modifier = Modifier.fillMaxWidth())
        }
        isFinished -> Box(modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(AmoledPalette.Card)
            .border(1.dp, AmoledPalette.Danger.copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(22.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.BrokenImage, null, tint = AmoledPalette.Danger, modifier = Modifier.size(26.dp))
                Text(AppLanguage.text(context, "Could not render page ${pageIndex + 1}.", "تعذّر عرض الصفحة ${pageIndex + 1}."), color = AmoledPalette.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                OutlinedButton(onClick = onRetryPage, shape = AmoledPillShape, border = BorderStroke(1.dp, AmoledPalette.Border)) {
                    Icon(Icons.Default.Refresh, null, tint = AmoledPalette.Accent, modifier = Modifier.size(16.dp))
                    Text(AppLanguage.text(context, "Retry", "إعادة المحاولة"))
                }
            }
        }
        else -> Box(modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(10.dp)).background(AmoledPalette.Card)
            .border(1.dp, AmoledPalette.Border, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = AmoledPalette.Accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                Text(AppLanguage.text(context, "Page ${pageIndex + 1}", "صفحة ${pageIndex + 1}"), color = AmoledPalette.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun VaultDocumentErrorCard(
    context: Context,
    title: String,
    message: String,
    onRetry: (() -> Unit)? = null,
    onRestoreToDevice: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(Modifier.fillMaxWidth().widthIn(max = 360.dp), shape = AmoledCardShape, color = AmoledPalette.Card,
            border = BorderStroke(1.dp, AmoledPalette.Danger.copy(alpha = 0.35f))) {
            Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(50)).background(AmoledPalette.DangerMuted).border(1.dp, AmoledPalette.Danger.copy(alpha = 0.4f), RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Description, null, tint = AmoledPalette.Danger, modifier = Modifier.size(26.dp))
                }
                Text(title, color = AmoledPalette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(message, color = AmoledPalette.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp)
                if (onRetry != null) {
                    Button(onClick = onRetry, shape = AmoledPillShape, colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)) {
                        Text(AppLanguage.text(context, "Retry", "إعادة المحاولة"), fontWeight = FontWeight.Bold)
                    }
                }
                if (onRestoreToDevice != null) {
                    OutlinedButton(onClick = onRestoreToDevice, shape = AmoledPillShape, border = BorderStroke(1.dp, AmoledPalette.Border)) {
                        Text(AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"), color = AmoledPalette.TextPrimary)
                    }
                }
            }
        }
    }
}
