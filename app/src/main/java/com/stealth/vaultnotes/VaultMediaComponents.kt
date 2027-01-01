package com.stealth.vaultnotes

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultMediaGridTile(
    context: Context,
    model: VaultMediaTileModel,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isArabic: Boolean,
    onClick: (String) -> Unit,
    onLongClick: (String) -> Unit,
    onOpenMenu: (String) -> Unit,
    modifier: Modifier = Modifier,
    thumbnailContent: @Composable BoxScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val tileScale by animateFloatAsState(
        targetValue = if (isSelected) 0.96f else 1f,
        label = "vault_tile_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) AmoledPalette.Accent else AmoledPalette.BorderSubtle,
        label = "vault_tile_border"
    )
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
            .clip(shape)
            .background(AmoledPalette.Card)
            .border(if (isSelected) 2.dp else 1.dp, borderColor, shape)
            .combinedClickable(
                onClick = { onClick(model.id) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick(model.id)
                }
            )
    ) {
        Box(Modifier.fillMaxSize(), content = thumbnailContent)

        if (isSelected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(AmoledPalette.Accent.copy(alpha = 0.16f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(30.dp)
                    .background(AmoledPalette.Canvas.copy(alpha = 0.82f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = AmoledPalette.Accent,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        if (model.isTrashed && !isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(AmoledPillShape)
                    .background(
                        if (model.isTrashUrgent) AmoledPalette.DangerMuted
                        else AmoledPalette.Canvas.copy(alpha = 0.82f)
                    )
                    .border(
                        1.dp,
                        if (model.isTrashUrgent) AmoledPalette.Danger else AmoledPalette.PinBorder,
                        AmoledPillShape
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isArabic) "${model.daysLeft} يوم" else "${model.daysLeft}d",
                    color = if (model.isTrashUrgent) AmoledPalette.Danger else AmoledPalette.PinAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (!isSelectionMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if ((model.isPhoto || model.isVideo) && !model.isTrashed && model.isAlbumCover) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .background(AmoledPalette.Canvas.copy(alpha = 0.78f), CircleShape)
                            .border(1.dp, AmoledPalette.PinBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = AmoledPalette.PinAmber,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                AmoledCircleIconButton(
                    onClick = { onOpenMenu(model.id) },
                    size = 34.dp,
                    containerColor = AmoledPalette.Canvas.copy(alpha = 0.78f),
                    borderColor = AmoledPalette.Border
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = AppLanguage.text(context, "Item actions", "خيارات العنصر"),
                        tint = AmoledPalette.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, AmoledPalette.Canvas.copy(alpha = 0.90f))
                    )
                )
                .padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 7.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = model.originalName,
                    color = AmoledPalette.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (model.isDocument || model.isVideo) {
                    Text(
                        text = model.formattedSize,
                        color = AmoledPalette.TextSecondary,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultMediaListRow(
    context: Context,
    model: VaultMediaTileModel,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isArabic: Boolean,
    onClick: (String) -> Unit,
    onLongClick: (String) -> Unit,
    onOpenMenu: (String) -> Unit,
    onRestoreFromTrash: (String) -> Unit,
    onDeleteForever: (String) -> Unit,
    modifier: Modifier = Modifier,
    thumbnailContent: @Composable BoxScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) AmoledPalette.AccentMuted else AmoledPalette.Card,
        label = "vault_list_container"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) AmoledPalette.Accent else AmoledPalette.BorderSubtle,
        label = "vault_list_border"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(AmoledCardShape)
            .background(containerColor)
            .border(1.dp, borderColor, AmoledCardShape)
            .combinedClickable(
                onClick = { onClick(model.id) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick(model.id)
                }
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(74.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, AmoledPalette.BorderSubtle, RoundedCornerShape(14.dp)),
            content = thumbnailContent
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = model.originalName,
                    color = AmoledPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if ((model.isPhoto || model.isVideo) && !model.isTrashed && model.isAlbumCover) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = AmoledPalette.PinAmber,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = "${model.formattedSize} • ${model.formattedDate}",
                color = AmoledPalette.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (model.isTrashed) {
                Box(
                    modifier = Modifier
                        .clip(AmoledPillShape)
                        .background(
                            if (model.isTrashUrgent) AmoledPalette.DangerMuted else AmoledPalette.PinTint
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isArabic) "متبقي ${model.daysLeft} يوم" else "${model.daysLeft}d left",
                        color = if (model.isTrashUrgent) AmoledPalette.Danger else AmoledPalette.PinAmber,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        when {
            isSelectionMode -> {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) AmoledPalette.Accent else AmoledPalette.TextMuted,
                    modifier = Modifier.size(24.dp)
                )
            }
            model.isTrashed -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmoledCircleIconButton(
                        onClick = { onRestoreFromTrash(model.id) },
                        size = 40.dp
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"),
                            tint = AmoledPalette.Accent
                        )
                    }
                    AmoledCircleIconButton(
                        onClick = { onDeleteForever(model.id) },
                        size = 40.dp,
                        containerColor = AmoledPalette.DangerMuted,
                        borderColor = AmoledPalette.Danger.copy(alpha = 0.35f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = AppLanguage.text(context, "Delete forever", "حذف نهائي"),
                            tint = AmoledPalette.Danger
                        )
                    }
                }
            }
            else -> {
                AmoledCircleIconButton(
                    onClick = { onOpenMenu(model.id) },
                    size = 40.dp,
                    containerColor = AmoledPalette.CardElevated,
                    borderColor = AmoledPalette.Border
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = AppLanguage.text(context, "Item actions", "خيارات العنصر"),
                        tint = AmoledPalette.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultMediaItemActionSheet(
    context: Context,
    model: VaultMediaTileModel,
    onDismiss: () -> Unit,
    onSetAlbumCover: () -> Unit,
    onRename: () -> Unit,
    onMoveToFolder: () -> Unit,
    onRestoreToDevice: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRestoreToVault: () -> Unit,
    onDeletePermanently: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AmoledPalette.Card,
        contentColor = AmoledPalette.TextPrimary,
        scrimColor = AmoledPalette.Canvas.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = model.originalName,
                    color = AmoledPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${model.formattedSize} • ${model.formattedDate}",
                    color = AmoledPalette.TextSecondary,
                    fontSize = 12.sp
                )
            }
            HorizontalDivider(color = AmoledPalette.BorderSubtle)

            if (!model.isTrashed) {
                if (model.isPhoto || model.isVideo) {
                    VaultMediaActionRow(
                        icon = Icons.Default.Star,
                        iconTint = AmoledPalette.PinAmber,
                        label = AppLanguage.text(
                            context,
                            if (model.isAlbumCover) "Current album cover" else "Set as album cover",
                            if (model.isAlbumCover) "غلاف الألبوم الحالي" else "تعيين كغلاف للألبوم"
                        ),
                        onClick = onSetAlbumCover
                    )
                }
                VaultMediaActionRow(
                    icon = Icons.Default.DriveFileRenameOutline,
                    iconTint = AmoledPalette.TextPrimary,
                    label = AppLanguage.text(context, "Rename", "إعادة التسمية"),
                    onClick = onRename
                )
                VaultMediaActionRow(
                    icon = Icons.Default.DriveFileMove,
                    iconTint = AmoledPalette.PinAmber,
                    label = AppLanguage.text(context, "Move to folder", "نقل إلى مجلد"),
                    onClick = onMoveToFolder
                )
                VaultMediaActionRow(
                    icon = Icons.Default.Unarchive,
                    iconTint = AmoledPalette.Accent,
                    label = AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"),
                    onClick = onRestoreToDevice
                )
                HorizontalDivider(
                    color = AmoledPalette.BorderSubtle,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                VaultMediaActionRow(
                    icon = Icons.Default.DeleteOutline,
                    iconTint = AmoledPalette.Danger,
                    label = AppLanguage.text(context, "Move to Trash", "نقل إلى السلة"),
                    onClick = onMoveToTrash
                )
            } else {
                VaultMediaActionRow(
                    icon = Icons.Default.Restore,
                    iconTint = AmoledPalette.Success,
                    label = AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"),
                    onClick = onRestoreToVault
                )
                VaultMediaActionRow(
                    icon = Icons.Default.Unarchive,
                    iconTint = AmoledPalette.Accent,
                    label = AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"),
                    onClick = onRestoreToDevice
                )
                HorizontalDivider(
                    color = AmoledPalette.BorderSubtle,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                VaultMediaActionRow(
                    icon = Icons.Default.DeleteForever,
                    iconTint = AmoledPalette.Danger,
                    label = AppLanguage.text(context, "Delete permanently", "حذف نهائي"),
                    onClick = onDeletePermanently
                )
            }
        }
    }
}

@Composable
private fun VaultMediaActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            color = AmoledPalette.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
