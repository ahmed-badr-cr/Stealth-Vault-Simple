package com.stealth.vaultnotes

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultTopBar(
    context: Context,
    currentTab: Int,
    showSecretTrash: Boolean,
    selectedCount: Int,
    hasSelectableItems: Boolean,
    allVisibleSelected: Boolean,
    isGridView: Boolean,
    sortOption: SortOption,
    isDecoyMode: Boolean,
    showOverflowMenu: Boolean,
    onClearSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onExitTrash: () -> Unit,
    onToggleGridView: () -> Unit,
    onOverflowMenuChange: (Boolean) -> Unit,
    onSelectAllFromMenu: () -> Unit,
    onCycleSort: () -> Unit,
    onToggleTrashView: () -> Unit,
    onEmptyTrashClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChangePasscode: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onLockVault: () -> Unit
) {
    val isSelectionMode = selectedCount > 0
    val isTrashView = currentTab == 4 || (currentTab == 3 && showSecretTrash)
    val containerColor by animateColorAsState(
        if (isSelectionMode) AmoledPalette.AccentMuted else AmoledPalette.Chrome,
        label = "vault top bar color"
    )
    val dividerColor by animateColorAsState(
        if (isSelectionMode) AmoledPalette.Accent.copy(alpha = 0.35f) else AmoledPalette.BorderSubtle,
        label = "vault top bar divider"
    )

    Column {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = containerColor,
                titleContentColor = AmoledPalette.TextPrimary
            ),
            navigationIcon = {
                when {
                    isSelectionMode -> AmoledCircleIconButton(
                        onClick = onClearSelection,
                        modifier = Modifier.padding(start = 12.dp),
                        size = 40.dp
                    ) {
                        Icon(Icons.Default.Close, AppLanguage.text(context, "Clear selection", "إلغاء التحديد"), tint = AmoledPalette.TextPrimary)
                    }
                    isTrashView -> AmoledCircleIconButton(
                        onClick = onExitTrash,
                        modifier = Modifier.padding(start = 12.dp),
                        size = 40.dp
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, AppLanguage.text(context, "Back", "رجوع"), tint = AmoledPalette.TextPrimary)
                    }
                }
            },
            title = {
                AnimatedContent(
                    targetState = when {
                        isSelectionMode -> "selection"
                        isTrashView -> if (currentTab == 3) "hidden-trash" else "vault-trash"
                        else -> "vault"
                    },
                    label = "vault top bar title"
                ) { state ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        when (state) {
                            "selection" -> Text(
                                AppLanguage.text(context, "$selectedCount selected", "تم تحديد $selectedCount"),
                                color = AmoledPalette.Accent,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            "vault-trash", "hidden-trash" -> {
                                Icon(Icons.Default.DeleteOutline, null, tint = AmoledPalette.Danger, modifier = Modifier.size(18.dp))
                                Text(
                                    AppLanguage.text(
                                        context,
                                        if (state == "hidden-trash") "Hidden Notes Trash" else "Vault Trash (30d)",
                                        if (state == "hidden-trash") "محذوفات الملاحظات المخفية" else "محذوفات الخزنة (30 يومًا)"
                                    ),
                                    color = AmoledPalette.Danger,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            else -> {
                                Icon(Icons.Default.Lock, null, tint = AmoledPalette.Accent, modifier = Modifier.size(18.dp))
                                Text(
                                    AppLanguage.text(context, "Private Vault", "الخزنة الخاصة"),
                                    color = AmoledPalette.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            },
            actions = {
                Row(
                    modifier = Modifier.padding(end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSelectionMode) {
                        if (hasSelectableItems) {
                            AmoledCircleIconButton(onClick = onToggleSelectAll, size = 40.dp) {
                                Icon(
                                    Icons.Default.SelectAll,
                                    contentDescription = AppLanguage.text(context, "Select or deselect all", "تحديد أو إلغاء تحديد الكل"),
                                    tint = if (allVisibleSelected) AmoledPalette.Accent else AmoledPalette.TextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    } else {
                        if (currentTab in 0..4) {
                            AmoledCircleIconButton(onClick = onToggleGridView, size = 40.dp) {
                                Icon(
                                    if (isGridView) Icons.Default.ViewList else Icons.Default.GridView,
                                    contentDescription = AppLanguage.text(context, "Toggle grid or list", "تبديل الشبكة أو القائمة"),
                                    tint = AmoledPalette.TextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Box {
                            AmoledCircleIconButton(onClick = { onOverflowMenuChange(true) }, size = 40.dp) {
                                Icon(Icons.Default.MoreVert, AppLanguage.text(context, "More options", "المزيد"), tint = AmoledPalette.TextPrimary)
                            }
                            MaterialThemeMenu {
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { onOverflowMenuChange(false) },
                                    modifier = Modifier
                                        .background(AmoledPalette.CardElevated)
                                        .border(1.dp, AmoledPalette.BorderSubtle, RoundedCornerShape(16.dp))
                                ) {
                                    if ((currentTab in 0..2 || currentTab == 4) && hasSelectableItems) {
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Select all", "تحديد الكل")) },
                                            leadingIcon = { Icon(Icons.Default.SelectAll, null, tint = AmoledPalette.Accent) },
                                            onClick = { onSelectAllFromMenu(); onOverflowMenuChange(false) }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(AppLanguage.text(context, "Sort by", "الترتيب حسب"))
                                                Text(vaultSortLabel(sortOption, AppLanguage.getLanguage(context) == AppLanguage.ARABIC), color = AmoledPalette.TextSecondary, fontSize = 11.sp)
                                            }
                                        },
                                        leadingIcon = { Icon(Icons.Default.Sort, null, tint = AmoledPalette.Accent) },
                                        onClick = { onCycleSort(); onOverflowMenuChange(false) }
                                    )
                                    HorizontalDivider(color = AmoledPalette.BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                AppLanguage.text(
                                                    context,
                                                    if (currentTab == 3) if (showSecretTrash) "Back to Hidden Notes" else "Hidden Notes Trash" else if (currentTab == 4) "Back to Vault" else "Vault Trash",
                                                    if (currentTab == 3) if (showSecretTrash) "العودة إلى الملاحظات المخفية" else "سلة الملاحظات المخفية" else if (currentTab == 4) "العودة إلى الخزنة" else "سلة الخزنة"
                                                )
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Default.AutoDelete, null, tint = AmoledPalette.TextSecondary) },
                                        onClick = { onToggleTrashView(); onOverflowMenuChange(false) }
                                    )
                                    if (isTrashView) {
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Empty Trash", "إفراغ السلة"), color = AmoledPalette.Danger) },
                                            leadingIcon = { Icon(Icons.Default.DeleteForever, null, tint = AmoledPalette.Danger) },
                                            onClick = { onEmptyTrashClick(); onOverflowMenuChange(false) }
                                        )
                                    }
                                    HorizontalDivider(color = AmoledPalette.BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                                    DropdownMenuItem(
                                        text = { Text(AppLanguage.text(context, "Vault settings", "إعدادات الخزنة")) },
                                        leadingIcon = { Icon(Icons.Default.Settings, null, tint = AmoledPalette.Accent) },
                                        onClick = { onOpenSettings(); onOverflowMenuChange(false) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(AppLanguage.text(context, "Change passcode", "تغيير رمز المرور")) },
                                        leadingIcon = { Icon(Icons.Default.VpnKey, null, tint = AmoledPalette.Accent) },
                                        onClick = { onOpenChangePasscode(); onOverflowMenuChange(false) }
                                    )
                                    if (!isDecoyMode) {
                                        HorizontalDivider(color = AmoledPalette.BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Diagnostics", "التشخيص"), color = AmoledPalette.TextSecondary) },
                                            leadingIcon = { Icon(Icons.Default.Info, null, tint = AmoledPalette.TextSecondary) },
                                            onClick = { onOpenDiagnostics(); onOverflowMenuChange(false) }
                                        )
                                    }
                                }
                            }
                        }
                        AmoledCircleIconButton(
                            onClick = onLockVault,
                            size = 40.dp,
                            containerColor = AmoledPalette.DangerMuted,
                            borderColor = AmoledPalette.Danger.copy(alpha = 0.45f)
                        ) {
                            Icon(Icons.Default.Lock, AppLanguage.text(context, "Lock vault", "قفل الخزنة"), tint = AmoledPalette.Danger)
                        }
                    }
                }
            }
        )
        HorizontalDivider(color = dividerColor, thickness = 1.dp)
    }
}

@Composable
private fun MaterialThemeMenu(content: @Composable () -> Unit) = content()

@Composable
fun VaultBottomNavigationOrSelectionBar(
    context: Context,
    currentTab: Int,
    selectedCount: Int,
    isVaultTrashTab: Boolean,
    onSelectTab: (Int) -> Unit,
    onRenameSelected: () -> Unit,
    onRestoreOrMoveSelected: () -> Unit,
    onRestoreSelectedToDevice: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, AmoledPalette.Canvas.copy(alpha = 0.94f), AmoledPalette.Canvas)))
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(targetState = selectedCount > 0, label = "vault bottom bar mode") { selecting ->
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
                shape = RoundedCornerShape(26.dp),
                color = if (selecting) AmoledPalette.CardElevated else AmoledPalette.Card,
                border = BorderStroke(1.dp, if (selecting) AmoledPalette.Accent.copy(alpha = 0.35f) else AmoledPalette.Border),
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!selecting) {
                        VaultDockTab(currentTab == 0, Icons.Default.PhotoLibrary, AppLanguage.text(context, "Photos", "الصور")) { onSelectTab(0) }
                        VaultDockTab(currentTab == 1, Icons.Default.VideoLibrary, AppLanguage.text(context, "Videos", "الفيديو")) { onSelectTab(1) }
                        VaultDockTab(currentTab == 2, Icons.Default.FolderShared, AppLanguage.text(context, "Docs", "المستندات")) { onSelectTab(2) }
                        VaultDockTab(currentTab == 3, Icons.Default.Lock, AppLanguage.text(context, "Notes", "الملاحظات")) { onSelectTab(3) }
                    } else {
                        if (selectedCount == 1) VaultSelectionAction(
                            Icons.Default.DriveFileRenameOutline, AppLanguage.text(context, "Rename", "إعادة تسمية"), AmoledPalette.TextPrimary, onRenameSelected
                        )
                        VaultSelectionAction(
                            if (isVaultTrashTab) Icons.Default.Restore else Icons.Default.DriveFileMove,
                            AppLanguage.text(context, if (isVaultTrashTab) "Restore" else "Move", if (isVaultTrashTab) "استعادة" else "نقل"),
                            if (isVaultTrashTab) AmoledPalette.Accent else AmoledPalette.PinAmber,
                            onRestoreOrMoveSelected
                        )
                        VaultSelectionAction(Icons.Default.Unarchive, AppLanguage.text(context, "To Device", "للجهاز"), AmoledPalette.Accent, onRestoreSelectedToDevice)
                        VaultSelectionAction(
                            if (isVaultTrashTab) Icons.Default.DeleteForever else Icons.Default.DeleteOutline,
                            AppLanguage.text(context, if (isVaultTrashTab) "Delete" else "Trash", if (isVaultTrashTab) "حذف" else "سلة المهملات"),
                            AmoledPalette.Danger,
                            onDeleteSelected
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.VaultDockTab(selected: Boolean, icon: ImageVector, label: String, onClick: () -> Unit) {
    val background by animateColorAsState(if (selected) AmoledPalette.AccentMuted else Color.Transparent, label = "dock tab background")
    val foreground by animateColorAsState(if (selected) AmoledPalette.Accent else AmoledPalette.TextSecondary, label = "dock tab foreground")
    Column(
        modifier = Modifier.weight(1f).clip(RoundedCornerShape(21.dp)).background(background)
            .clickable(onClick = onClick).padding(vertical = 9.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, label, tint = foreground, modifier = Modifier.size(21.dp))
        Text(label, color = foreground, fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.VaultSelectionAction(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Column(
        modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(vertical = 7.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
        Text(label, color = tint, fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun VaultSearchAndSortRow(
    context: Context,
    isWideLayout: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    sortOption: SortOption,
    itemCount: Int,
    onCycleSort: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = androidx.compose.runtime.remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderColor by animateColorAsState(if (focused) AmoledPalette.Accent else AmoledPalette.Border, label = "search border")
    val iconColor by animateColorAsState(if (focused) AmoledPalette.Accent else AmoledPalette.TextSecondary, label = "search icon")
    val field: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp))
                .background(AmoledPalette.Card)
                .border(1.dp, borderColor, RoundedCornerShape(24.dp))
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = iconColor, modifier = Modifier.size(20.dp))
            BasicTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                interactionSource = interaction,
                textStyle = TextStyle(color = AmoledPalette.TextPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(AmoledPalette.Accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrect = false),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                AppLanguage.text(context, "Search inside vault...", "ابحث داخل الخزنة..."),
                                color = AmoledPalette.TextSecondary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                }
            )
            AnimatedVisibility(visible = searchQuery.isNotEmpty(), enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                IconButton(onClick = onClearSearch, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Close, AppLanguage.text(context, "Clear search", "مسح البحث"), tint = AmoledPalette.TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
    if (isWideLayout) {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { field() }
            Row(
                modifier = Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(AmoledPalette.Card)
                    .border(1.dp, AmoledPalette.Border, RoundedCornerShape(24.dp))
                    .clickable(onClick = onCycleSort).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(Icons.Default.Sort, null, tint = AmoledPalette.Accent, modifier = Modifier.size(16.dp))
                Text(vaultSortLabel(sortOption, AppLanguage.getLanguage(context) == AppLanguage.ARABIC), color = AmoledPalette.TextPrimary, fontSize = 12.sp, maxLines = 1)
                Text(itemCount.toString(), color = AmoledPalette.TextSecondary, fontSize = 11.sp)
            }
        }
    } else {
        Box(modifier.fillMaxWidth()) { field() }
    }
}

@Composable
fun VaultSubfoldersStrip(
    context: Context,
    subFolders: List<String>,
    currentSubFolder: String,
    folderCounts: Map<String, Int>,
    isMutatingOrBlocked: Boolean,
    folderDisplayName: (String) -> String,
    folderLeadingIcon: @Composable (folder: String, isSelected: Boolean) -> Unit,
    onSelectFolder: (String) -> Unit,
    onRenameSelectedFolder: (String) -> Unit,
    onDeleteSelectedFolder: (String) -> Unit,
    onCreateNewFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(subFolders, key = { it }) { folder ->
            val selected = folder == currentSubFolder
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.height(36.dp).clip(AmoledPillShape).background(if (selected) AmoledPalette.AccentMuted else AmoledPalette.Card)
                        .border(1.dp, if (selected) AmoledPalette.Accent.copy(alpha = 0.45f) else AmoledPalette.Border, AmoledPillShape)
                        .clickable(enabled = !isMutatingOrBlocked, onClick = { onSelectFolder(folder) })
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    folderLeadingIcon(folder, selected)
                    Text(folderDisplayName(folder), color = if (selected) AmoledPalette.Accent else AmoledPalette.TextSecondary, fontSize = 12.sp, maxLines = 1)
                    Text(
                        (folderCounts[folder] ?: 0).toString(),
                        color = if (selected) AmoledPalette.Accent else AmoledPalette.TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.clip(AmoledPillShape).background(AmoledPalette.SurfaceTint).padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                AnimatedVisibility(visible = selected && folder != "General", enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        AmoledCircleIconButton(
                            onClick = { if (!isMutatingOrBlocked) onRenameSelectedFolder(folder) },
                            size = 36.dp,
                            containerColor = AmoledPalette.AccentMuted,
                            borderColor = AmoledPalette.Accent.copy(alpha = 0.35f),
                            enabled = !isMutatingOrBlocked
                        ) {
                            Icon(Icons.Default.Edit, AppLanguage.text(context, "Rename folder", "إعادة تسمية المجلد"), tint = AmoledPalette.Accent, modifier = Modifier.size(16.dp))
                        }
                        AmoledCircleIconButton(
                            onClick = { if (!isMutatingOrBlocked) onDeleteSelectedFolder(folder) },
                            size = 36.dp,
                            containerColor = AmoledPalette.DangerMuted,
                            borderColor = AmoledPalette.Danger.copy(alpha = 0.35f),
                            enabled = !isMutatingOrBlocked
                        ) {
                            Icon(Icons.Default.DeleteOutline, AppLanguage.text(context, "Delete folder", "حذف المجلد"), tint = AmoledPalette.Danger, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.height(36.dp).clip(AmoledPillShape).background(AmoledPalette.AccentMuted)
                    .border(1.dp, AmoledPalette.Accent.copy(alpha = 0.45f), AmoledPillShape)
                    .clickable(enabled = !isMutatingOrBlocked, onClick = onCreateNewFolder).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Default.CreateNewFolder, null, tint = AmoledPalette.Accent, modifier = Modifier.size(16.dp))
                Text(AppLanguage.text(context, "New", "جديد"), color = AmoledPalette.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun VaultReadErrorBanner(context: Context, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AmoledPalette.DangerMuted)
            .border(1.dp, AmoledPalette.Danger.copy(alpha = 0.35f), RoundedCornerShape(16.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Icon(Icons.Default.Shield, null, tint = AmoledPalette.Danger, modifier = Modifier.size(20.dp))
        Text(
            AppLanguage.text(context, "Part of the vault storage could not be read safely. Some changes may be unavailable to protect your existing data.", "تعذّرت قراءة جزء من مساحة تخزين الخزنة بأمان. قد تتعذّر بعض التغييرات لحماية بياناتك الحالية."),
            color = AmoledPalette.TextPrimary,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        Row(
            modifier = Modifier.clip(AmoledPillShape).border(1.dp, AmoledPalette.Accent.copy(alpha = 0.45f), AmoledPillShape)
                .clickable(onClick = onRetry).padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(AppLanguage.text(context, "Retry", "إعادة المحاولة"), color = AmoledPalette.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun VaultTrashRetentionBanner(
    context: Context,
    visible: Boolean,
    onEmptyTrashClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Row(
            modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AmoledPalette.DangerMuted)
                .border(1.dp, AmoledPalette.Danger.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                .padding(start = 13.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Icon(Icons.Default.Schedule, null, tint = AmoledPalette.PinAmber, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(AppLanguage.text(context, "Trash retention", "مدة الاحتفاظ"), color = AmoledPalette.Danger, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(AppLanguage.text(context, "Items are automatically removed after 30 days.", "تُحذف العناصر تلقائيًا بعد 30 يومًا."), color = AmoledPalette.TextSecondary, fontSize = 12.sp)
            }
            Row(
                modifier = Modifier.height(38.dp).clip(AmoledPillShape).border(1.dp, AmoledPalette.Danger.copy(alpha = 0.45f), AmoledPillShape)
                    .clickable(onClick = onEmptyTrashClick).padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(AppLanguage.text(context, "Empty Trash", "إفراغ السلة"), color = AmoledPalette.Danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun VaultEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(100.dp)) {
                Box(Modifier.size(100.dp).background(Brush.radialGradient(listOf(AmoledPalette.AccentGlow, Color.Transparent))))
                Box(
                    Modifier.size(76.dp).clip(RoundedCornerShape(24.dp)).background(AmoledPalette.CardElevated)
                        .border(1.dp, AmoledPalette.BorderSubtle, RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, tint = AmoledPalette.Accent, modifier = Modifier.size(32.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(title, color = AmoledPalette.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(5.dp))
            Text(subtitle, color = AmoledPalette.TextSecondary, fontSize = 13.5.sp, textAlign = TextAlign.Center)
            if (actionLabel != null && onActionClick != null) {
                Spacer(Modifier.height(15.dp))
                Row(
                    modifier = Modifier.clip(AmoledPillShape).background(AmoledPalette.AccentMuted)
                        .border(1.dp, AmoledPalette.Accent.copy(alpha = 0.45f), AmoledPillShape)
                        .clickable(onClick = onActionClick).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(actionLabel, color = AmoledPalette.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun VaultTransferProgressOverlay(
    context: Context,
    visible: Boolean,
    progress: VaultTransferProgress?,
    preparingOperation: String?,
    preparingTotalCount: Int,
    ltrIsolate: (String) -> String
) {
    AnimatedVisibility(visible = visible, enter = fadeIn() + scaleIn(initialScale = 0.96f), exit = fadeOut() + scaleOut(targetScale = 0.96f)) {
        Box(
            modifier = Modifier.fillMaxSize().background(AmoledPalette.Canvas.copy(alpha = 0.80f))
                .clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = {}),
            contentAlignment = Alignment.Center
        ) {
            val headerTitle = when {
                progress != null && progress.operation == "EXPORT" && progress.total == 1 ->
                    AppLanguage.text(context, "Restoring file to device...", "جارٍ إخراج الملف إلى الجهاز...")
                progress != null && progress.operation == "EXPORT" ->
                    AppLanguage.text(context, "Restoring files to device...", "جارٍ إخراج الملفات إلى الجهاز...")
                progress != null && progress.operation == "IMPORT" && progress.total == 1 ->
                    AppLanguage.text(context, "Moving file into vault...", "جارٍ نقل الملف إلى الخزنة...")
                progress != null && progress.operation == "IMPORT" ->
                    AppLanguage.text(context, "Moving files into vault...", "جارٍ نقل الملفات إلى الخزنة...")
                preparingOperation == "EXPORT" && preparingTotalCount == 1 ->
                    AppLanguage.text(context, "Preparing file to restore...", "جارٍ تجهيز الملف للإخراج...")
                preparingOperation == "EXPORT" && preparingTotalCount > 1 ->
                    AppLanguage.text(context, "Preparing $preparingTotalCount files to restore...", "جارٍ تجهيز $preparingTotalCount ملفات للإخراج...")
                preparingOperation == "IMPORT" && preparingTotalCount == 1 ->
                    AppLanguage.text(context, "Preparing file...", "جارٍ تجهيز الملف...")
                preparingOperation == "IMPORT" && preparingTotalCount > 1 ->
                    AppLanguage.text(context, "Preparing $preparingTotalCount files...", "جارٍ تجهيز $preparingTotalCount ملفات...")
                else -> AppLanguage.text(context, "Background transfer in progress...", "جارٍ تنفيذ عملية النقل في الخلفية...")
            }
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).widthIn(max = 360.dp),
                shape = AmoledCardShape,
                border = BorderStroke(1.dp, AmoledPalette.Border),
                colors = CardDefaults.cardColors(containerColor = AmoledPalette.Card)
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(AmoledPalette.AccentMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if ((progress?.operation ?: preparingOperation) == "EXPORT") Icons.Default.Download else Icons.Default.Upload,
                                null,
                                tint = AmoledPalette.Accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        androidx.compose.material3.CircularProgressIndicator(color = AmoledPalette.Accent, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                        Text(headerTitle, color = AmoledPalette.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                    if (progress != null && progress.total > 1) {
                        val animatedFraction by animateFloatAsState(progress.fraction, label = "vault transfer progress")
                        LinearProgressIndicator(
                            progress = { animatedFraction },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = AmoledPalette.Accent,
                            trackColor = AmoledPalette.Border,
                            strokeCap = StrokeCap.Round
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = AmoledPalette.Accent,
                            trackColor = AmoledPalette.Border,
                            strokeCap = StrokeCap.Round
                        )
                    }
                    if (progress != null && progress.total > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            val counterText = when {
                                progress.failed > 0 -> AppLanguage.text(context, "Processed ${progress.processed} / ${progress.total}", "تمت معالجة ${ltrIsolate("${progress.processed} / ${progress.total}")}")
                                progress.operation == "EXPORT" -> AppLanguage.text(context, "Restored ${progress.completed} / ${progress.total}", "تم إخراج ${ltrIsolate("${progress.completed} / ${progress.total}")}")
                                else -> AppLanguage.text(context, "Moved ${progress.completed} / ${progress.total}", "تم نقل ${ltrIsolate("${progress.completed} / ${progress.total}")}")
                            }
                            Text(counterText, color = AmoledPalette.Accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            if (progress.total > 1) Text(ltrIsolate("${progress.percent}%"), color = AmoledPalette.TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                        val statusText = when {
                            progress.processed >= progress.total -> AppLanguage.text(context, "Finalizing...", "جارٍ إنهاء العملية...")
                            progress.total == 1 && progress.operation == "EXPORT" -> AppLanguage.text(context, "Extracting file (1 / 1)...", "جارٍ استخراج الملف الآن (${ltrIsolate("1 / 1")})...")
                            progress.total == 1 -> AppLanguage.text(context, "Moving file (1 / 1)...", "جارٍ نقل الملف الآن (${ltrIsolate("1 / 1")})...")
                            progress.operation == "EXPORT" -> AppLanguage.text(context, "Restoring file ${progress.currentItemNumber} of ${progress.total}...", "جارٍ إخراج الملف رقم ${progress.currentItemNumber} من ${progress.total}...")
                            else -> AppLanguage.text(context, "Moving file ${progress.currentItemNumber} of ${progress.total}...", "جارٍ نقل الملف رقم ${progress.currentItemNumber} من ${progress.total}...")
                        }
                        Text(statusText, color = AmoledPalette.TextSecondary, fontSize = 12.sp)
                        if (progress.failed > 0) {
                            Text(
                                AppLanguage.text(context, "${progress.failed} file(s) could not be transferred", "تعذّر إتمام ${progress.failed} ملفات حتى الآن"),
                                color = AmoledPalette.PinAmber,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
