package com.stealth.vaultnotes

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun VaultMediaViewerTopBar(
    context: Context,
    visible: Boolean,
    activeItem: VaultFileItem?,
    pageCounterText: String?,
    trashBadgeText: String?,
    isTrashUrgent: Boolean,
    isVideo: Boolean,
    previewFailed: Boolean,
    isFullscreenLandscape: Boolean,
    showViewerMenu: Boolean,
    ltrIsolate: (String) -> String,
    onClose: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onViewerMenuChange: (Boolean) -> Unit,
    onOpenInfo: (VaultFileItem) -> Unit,
    onOpenRename: (VaultFileItem) -> Unit,
    onToggleAlbumCover: (VaultFileItem) -> Unit,
    onOpenMoveFolder: (VaultFileItem) -> Unit,
    onRestoreToDevice: (VaultFileItem) -> Unit,
    onMoveToTrash: (VaultFileItem) -> Unit,
    onRestoreFromTrash: (VaultFileItem) -> Unit,
    onPermanentDelete: (VaultFileItem) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.fillMaxWidth(),
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            AmoledPalette.Canvas.copy(alpha = 0.82f),
                            AmoledPalette.Canvas.copy(alpha = 0.42f),
                            Color.Transparent
                        )
                    )
                )
                .displayCutoutPadding()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AmoledCircleIconButton(
                    onClick = onClose,
                    size = 42.dp,
                    containerColor = AmoledPalette.Chrome.copy(alpha = 0.84f),
                    borderColor = AmoledPalette.Border
                ) {
                    androidx.compose.material3.Icon(
                        Icons.Default.Close,
                        AppLanguage.text(context, "Close", "إغلاق"),
                        tint = AmoledPalette.TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        activeItem?.originalName.orEmpty(),
                        color = AmoledPalette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        pageCounterText?.let { counter ->
                            Surface(
                                shape = AmoledPillShape,
                                color = AmoledPalette.Chrome.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, AmoledPalette.BorderSubtle)
                            ) {
                                Text(
                                    ltrIsolate(counter),
                                    color = AmoledPalette.TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        trashBadgeText?.let { badge ->
                            val tint = if (isTrashUrgent) AmoledPalette.Danger else AmoledPalette.PinAmber
                            Surface(
                                shape = AmoledPillShape,
                                color = if (isTrashUrgent) AmoledPalette.DangerMuted else AmoledPalette.PinTint,
                                border = BorderStroke(1.dp, tint.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    badge,
                                    color = tint,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isVideo && !previewFailed) {
                        AmoledCircleIconButton(
                            onClick = onToggleFullscreen,
                            size = 42.dp,
                            containerColor = if (isFullscreenLandscape) AmoledPalette.AccentMuted else AmoledPalette.Chrome.copy(alpha = 0.84f),
                            borderColor = if (isFullscreenLandscape) AmoledPalette.Accent.copy(alpha = 0.55f) else AmoledPalette.Border
                        ) {
                            androidx.compose.material3.Icon(
                                if (isFullscreenLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                AppLanguage.text(context, "Toggle Fullscreen", "تبديل وضع ملء الشاشة"),
                                tint = if (isFullscreenLandscape) AmoledPalette.Accent else AmoledPalette.TextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Box {
                        AmoledCircleIconButton(
                            onClick = { onViewerMenuChange(true) },
                            enabled = activeItem != null,
                            size = 42.dp,
                            containerColor = AmoledPalette.Chrome.copy(alpha = 0.84f),
                            borderColor = AmoledPalette.Border
                        ) {
                            androidx.compose.material3.Icon(
                                Icons.Default.MoreVert,
                                AppLanguage.text(context, "More actions", "المزيد من الإجراءات"),
                                tint = AmoledPalette.TextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        MaterialTheme(
                            shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(16.dp))
                        ) {
                            DropdownMenu(
                                expanded = showViewerMenu,
                                onDismissRequest = { onViewerMenuChange(false) },
                                modifier = Modifier
                                    .background(AmoledPalette.Card)
                                    .border(1.dp, AmoledPalette.Border, RoundedCornerShape(16.dp))
                            ) {
                                activeItem?.let { item ->
                                    DropdownMenuItem(
                                        text = { Text(AppLanguage.text(context, "File details", "تفاصيل الملف"), color = AmoledPalette.TextPrimary) },
                                        leadingIcon = { androidx.compose.material3.Icon(Icons.Default.Info, null, tint = AmoledPalette.Accent) },
                                        onClick = { onViewerMenuChange(false); onOpenInfo(item) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(AppLanguage.text(context, "Rename", "إعادة تسمية"), color = AmoledPalette.TextPrimary) },
                                        leadingIcon = { androidx.compose.material3.Icon(Icons.Default.DriveFileRenameOutline, null, tint = AmoledPalette.Accent) },
                                        onClick = { onViewerMenuChange(false); onOpenRename(item) }
                                    )
                                    if (!item.isTrashed && (item.mediaType == VaultMediaType.PHOTO || item.mediaType == VaultMediaType.VIDEO)) {
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Album cover", "غلاف الألبوم"), color = AmoledPalette.TextPrimary) },
                                            leadingIcon = { androidx.compose.material3.Icon(Icons.Default.Star, null, tint = if (item.isAlbumCover) AmoledPalette.PinAmber else AmoledPalette.TextPrimary) },
                                            onClick = { onViewerMenuChange(false); onToggleAlbumCover(item) }
                                        )
                                    }
                                    if (!item.isTrashed) {
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Move to folder", "نقل إلى مجلد"), color = AmoledPalette.TextPrimary) },
                                            leadingIcon = { androidx.compose.material3.Icon(Icons.Default.DriveFileMove, null, tint = AmoledPalette.PinAmber) },
                                            onClick = { onViewerMenuChange(false); onOpenMoveFolder(item) }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"), color = AmoledPalette.TextPrimary) },
                                        leadingIcon = { androidx.compose.material3.Icon(Icons.Default.Unarchive, null, tint = AmoledPalette.Accent) },
                                        onClick = { onViewerMenuChange(false); onRestoreToDevice(item) }
                                    )
                                    HorizontalDivider(color = AmoledPalette.Border)
                                    if (!item.isTrashed) {
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Move to trash", "نقل إلى المحذوفات"), color = AmoledPalette.Danger) },
                                            leadingIcon = { androidx.compose.material3.Icon(Icons.Default.Delete, null, tint = AmoledPalette.Danger) },
                                            onClick = { onViewerMenuChange(false); onMoveToTrash(item) }
                                        )
                                    } else {
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"), color = AmoledPalette.Success) },
                                            leadingIcon = { androidx.compose.material3.Icon(Icons.Default.Restore, null, tint = AmoledPalette.Success) },
                                            onClick = { onViewerMenuChange(false); onRestoreFromTrash(item) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Delete permanently", "حذف نهائيًا"), color = AmoledPalette.Danger) },
                                            leadingIcon = { androidx.compose.material3.Icon(Icons.Default.DeleteForever, null, tint = AmoledPalette.Danger) },
                                            onClick = { onViewerMenuChange(false); onPermanentDelete(item) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VaultPhotoBottomActionDock(
    context: Context,
    visible: Boolean,
    currentItem: VaultFileItem?,
    onOpenInfo: (VaultFileItem) -> Unit,
    onOpenRename: (VaultFileItem) -> Unit,
    onToggleAlbumCover: (VaultFileItem) -> Unit,
    onOpenMoveFolder: (VaultFileItem) -> Unit,
    onRestoreToDevice: (VaultFileItem) -> Unit,
    onMoveToTrash: (VaultFileItem) -> Unit,
    onRestoreFromTrash: (VaultFileItem) -> Unit,
    onPermanentDelete: (VaultFileItem) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && currentItem != null,
        modifier = modifier.fillMaxWidth(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, AmoledPalette.Canvas.copy(alpha = 0.72f))))
                .navigationBarsPadding()
                .padding(bottom = 16.dp, top = 20.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            val item = currentItem
            if (item != null) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = AmoledPalette.Chrome.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, AmoledPalette.Border)
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AmoledCircleIconButton(onClick = { onOpenInfo(item) }, size = 42.dp) {
                            androidx.compose.material3.Icon(Icons.Default.Info, AppLanguage.text(context, "File details", "تفاصيل الملف"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                        }
                        AmoledCircleIconButton(onClick = { onOpenRename(item) }, size = 42.dp) {
                            androidx.compose.material3.Icon(Icons.Default.DriveFileRenameOutline, AppLanguage.text(context, "Rename", "إعادة تسمية"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                        }
                        if (!item.isTrashed) {
                            AmoledCircleIconButton(
                                onClick = { onToggleAlbumCover(item) },
                                size = 42.dp,
                                containerColor = if (item.isAlbumCover) AmoledPalette.PinAmber.copy(alpha = 0.16f) else AmoledPalette.Card,
                                borderColor = if (item.isAlbumCover) AmoledPalette.PinAmber.copy(alpha = 0.45f) else AmoledPalette.Border
                            ) {
                                androidx.compose.material3.Icon(Icons.Default.Star, AppLanguage.text(context, "Album cover", "غلاف الألبوم"), tint = if (item.isAlbumCover) AmoledPalette.PinAmber else AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                            }
                            AmoledCircleIconButton(onClick = { onOpenMoveFolder(item) }, size = 42.dp) {
                                androidx.compose.material3.Icon(Icons.Default.DriveFileMove, AppLanguage.text(context, "Move to folder", "نقل إلى مجلد"), tint = AmoledPalette.PinAmber, modifier = Modifier.size(20.dp))
                            }
                        }
                        Box(Modifier.width(1.dp).height(22.dp).background(AmoledPalette.Border))
                        AmoledCircleIconButton(onClick = { onRestoreToDevice(item) }, size = 42.dp) {
                            androidx.compose.material3.Icon(Icons.Default.Unarchive, AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"), tint = AmoledPalette.Accent, modifier = Modifier.size(20.dp))
                        }
                        if (!item.isTrashed) {
                            AmoledCircleIconButton(
                                onClick = { onMoveToTrash(item) },
                                size = 42.dp,
                                containerColor = AmoledPalette.DangerMuted,
                                borderColor = AmoledPalette.Danger.copy(alpha = 0.5f)
                            ) {
                                androidx.compose.material3.Icon(Icons.Default.Delete, AppLanguage.text(context, "Move to trash", "نقل إلى المحذوفات"), tint = AmoledPalette.Danger, modifier = Modifier.size(20.dp))
                            }
                        } else {
                            AmoledCircleIconButton(
                                onClick = { onRestoreFromTrash(item) },
                                size = 42.dp,
                                containerColor = AmoledPalette.SuccessMuted,
                                borderColor = AmoledPalette.Success.copy(alpha = 0.5f)
                            ) {
                                androidx.compose.material3.Icon(Icons.Default.Restore, AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"), tint = AmoledPalette.Success, modifier = Modifier.size(20.dp))
                            }
                            AmoledCircleIconButton(
                                onClick = { onPermanentDelete(item) },
                                size = 42.dp,
                                containerColor = AmoledPalette.DangerMuted,
                                borderColor = AmoledPalette.Danger.copy(alpha = 0.5f)
                            ) {
                                androidx.compose.material3.Icon(Icons.Default.DeleteForever, AppLanguage.text(context, "Delete permanently", "حذف نهائيًا"), tint = AmoledPalette.Danger, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VaultZoomResetPill(
    context: Context,
    visible: Boolean,
    zoomScale: Float,
    ltrIsolate: (String) -> String,
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.9f),
        exit = fadeOut() + scaleOut(targetScale = 0.9f)
    ) {
        Surface(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
                .clickable(onClick = onResetZoom),
            shape = AmoledPillShape,
            color = AmoledPalette.Chrome.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, AmoledPalette.Border)
        ) {
            Row(
                Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.Icon(Icons.Default.ZoomOutMap, null, tint = AmoledPalette.Accent, modifier = Modifier.size(16.dp))
                Text(ltrIsolate(formatZoomMultiplierLabel(zoomScale)), color = AmoledPalette.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                Text(AppLanguage.text(context, "Reset", "إعادة ضبط"), color = AmoledPalette.TextSecondary, fontSize = 11.5.sp)
            }
        }
    }
}

@Composable
fun VaultMediaViewerErrorCard(
    context: Context,
    mediaType: VaultMediaType?,
    title: String,
    message: String,
    onRetry: () -> Unit,
    onRestoreToDevice: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp).widthIn(max = 360.dp),
        shape = AmoledCardShape,
        color = AmoledPalette.Card,
        border = BorderStroke(1.dp, AmoledPalette.Danger.copy(alpha = 0.35f))
    ) {
        Column(
            Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = androidx.compose.foundation.shape.CircleShape,
                color = AmoledPalette.DangerMuted,
                border = BorderStroke(1.dp, AmoledPalette.Danger.copy(alpha = 0.4f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val errorIcon = when (mediaType) {
                        VaultMediaType.PHOTO -> Icons.Default.BrokenImage
                        VaultMediaType.VIDEO -> Icons.Default.VideocamOff
                        else -> Icons.Default.ErrorOutline
                    }
                    androidx.compose.material3.Icon(errorIcon, null, tint = AmoledPalette.Danger, modifier = Modifier.size(26.dp))
                }
            }
            Text(title, color = AmoledPalette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(message, color = AmoledPalette.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onRetry,
                    shape = AmoledPillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
                ) {
                    androidx.compose.material3.Icon(Icons.Default.Refresh, null, modifier = Modifier.size(18.dp))
                    Text(AppLanguage.text(context, "Retry", "إعادة المحاولة"))
                }
                onRestoreToDevice?.let { restore ->
                    OutlinedButton(
                        onClick = restore,
                        shape = AmoledPillShape,
                        border = BorderStroke(1.dp, AmoledPalette.Border)
                    ) {
                        androidx.compose.material3.Icon(Icons.Default.Unarchive, null, tint = AmoledPalette.Accent, modifier = Modifier.size(17.dp))
                        Text(AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"))
                    }
                }
            }
        }
    }
}

@Composable
fun VaultMediaViewerLoadingOverlay(
    caption: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = AmoledPalette.Chrome.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, AmoledPalette.BorderSubtle)
    ) {
        Column(
            Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(color = AmoledPalette.Accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
            Text(caption, color = AmoledPalette.TextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}
