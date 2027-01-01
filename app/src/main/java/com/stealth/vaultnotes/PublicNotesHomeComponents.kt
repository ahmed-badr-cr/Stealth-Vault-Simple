package com.stealth.vaultnotes

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.animateColorAsState
import kotlinx.coroutines.flow.collectLatest

@Composable
fun PublicNotesTopBar(
    context: Context,
    showTrashBin: Boolean,
    isScrolledProvider: () -> Boolean,
    isGridMode: Boolean,
    activeNotesCount: Int,
    trashedNotesCount: Int,
    showOverflowMenu: Boolean,
    onExitTrash: () -> Unit,
    onToggleGridMode: () -> Unit,
    onOverflowMenuChange: (Boolean) -> Unit,
    onOpenLanguageDialog: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val isScrolled = remember { androidx.compose.runtime.mutableStateOf(isScrolledProvider()) }
    val backgroundColor by animateColorAsState(
        if (isScrolled.value) AmoledPalette.Chrome else AmoledPalette.Canvas,
        label = "publicNotesTopBarBackground"
    )
    val dividerColor by animateColorAsState(
        if (isScrolled.value) AmoledPalette.BorderSubtle else Color.Transparent,
        label = "publicNotesTopBarDivider"
    )
    val currentIsScrolledProvider = rememberUpdatedState(isScrolledProvider)
    LaunchedEffect(Unit) {
        snapshotFlow { currentIsScrolledProvider.value() }.collectLatest { scrolled ->
            isScrolled.value = scrolled
        }
    }
    val isArabic = AppLanguage.getLanguage(context) == AppLanguage.ARABIC

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(backgroundColor.value) }
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(visible = showTrashBin, enter = fadeIn(), exit = fadeOut()) {
                AmoledCircleIconButton(
                    onClick = onExitTrash,
                    size = 42.dp,
                    containerColor = AmoledPalette.CardElevated
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = AppLanguage.text(context, "Back", "رجوع"),
                        tint = AmoledPalette.TextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = showTrashBin,
                    transitionSpec = {
                        (fadeIn() + slideInVertically { it / 10 }) togetherWith fadeOut()
                    },
                    label = "publicNotesTitle"
                ) { inTrash ->
                    Text(
                        text = if (inTrash) {
                            AppLanguage.text(context, "Trash", "المحذوفات")
                        } else {
                            AppLanguage.text(context, "My Notes", "ملاحظاتي")
                        },
                        color = AmoledPalette.TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Text(
                    text = if (showTrashBin) {
                        AppLanguage.text(context, "$trashedNotesCount items", "$trashedNotesCount عناصر")
                    } else {
                        AppLanguage.text(context, "$activeNotesCount notes", "$activeNotesCount ملاحظات")
                    },
                    color = AmoledPalette.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AmoledCircleIconButton(onClick = onToggleGridMode, size = 42.dp) {
                    Icon(
                        imageVector = if (isGridMode) Icons.Default.ViewAgenda else Icons.Default.GridView,
                        contentDescription = AppLanguage.text(
                            context,
                            if (isGridMode) "Switch to list" else "Switch to grid",
                            if (isGridMode) "التبديل إلى القائمة" else "التبديل إلى الشبكة"
                        ),
                        tint = AmoledPalette.TextPrimary
                    )
                }
                Box {
                    AmoledCircleIconButton(
                        onClick = { onOverflowMenuChange(true) },
                        size = 42.dp
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = AppLanguage.text(context, "More options", "المزيد"),
                            tint = AmoledPalette.TextPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { onOverflowMenuChange(false) },
                        modifier = Modifier
                            .background(AmoledPalette.CardElevated)
                            .border(1.dp, AmoledPalette.BorderSubtle, RoundedCornerShape(14.dp))
                    ) {
                        DropdownMenuItem(
                            text = { Text(AppLanguage.text(context, "App language", "لغة التطبيق")) },
                            leadingIcon = { Icon(Icons.Default.Language, contentDescription = null) },
                            onClick = {
                                onOverflowMenuChange(false)
                                onOpenLanguageDialog()
                            }
                        )
                        HorizontalDivider(
                            color = AmoledPalette.BorderSubtle,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        DropdownMenuItem(
                            text = { Text(AppLanguage.text(context, "Export JSON", "تصدير JSON")) },
                            leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null) },
                            onClick = {
                                onOverflowMenuChange(false)
                                onExportJson()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(AppLanguage.text(context, "Import JSON", "استيراد JSON")) },
                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                            onClick = {
                                onOverflowMenuChange(false)
                                onImportJson()
                            }
                        )
                    }
                }
            }
        }
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .drawBehind { drawRect(dividerColor.value) }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PublicNotesSearchAndTabsBar(
    context: Context,
    isWideLayout: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSearchSubmit: () -> Unit,
    matchCount: Int,
    showTrashBin: Boolean,
    activeNotesCount: Int,
    trashedNotesCount: Int,
    onSelectTrashTab: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val searchBorder by animateColorAsState(
        if (isFocused) AmoledPalette.Accent else AmoledPalette.Border,
        label = "searchBorder"
    )
    val searchIconTint by animateColorAsState(
        if (isFocused) AmoledPalette.Accent else AmoledPalette.TextSecondary,
        label = "searchIconTint"
    )

    @Composable
    fun SearchField(modifier: Modifier) {
        Row(
            modifier = modifier
                .height(52.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(AmoledPalette.Card)
                .border(1.dp, searchBorder, RoundedCornerShape(28.dp))
                .padding(start = 15.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = searchIconTint)
            BasicTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                singleLine = true,
                interactionSource = interactionSource,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrect = false),
                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = AmoledPalette.TextPrimary,
                    fontSize = 14.sp
                ),
                decorationBox = { innerTextField ->
                    Box {
                        if (searchQuery.isEmpty()) {
                            Text(
                                AppLanguage.text(context, "Search notes", "ابحث في الملاحظات"),
                                color = AmoledPalette.TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                        innerTextField()
                    }
                }
            )
            if (searchQuery.isNotBlank() && matchCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(AmoledPillShape)
                        .background(AmoledPalette.AccentMuted)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("$matchCount", color = AmoledPalette.Accent, fontSize = 11.5.sp)
                }
                Spacer(Modifier.width(2.dp))
            }
            AnimatedVisibility(
                visible = searchQuery.isNotEmpty(),
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                IconButton(onClick = onClearSearch, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.Default.Clear, contentDescription = AppLanguage.text(context, "Clear search", "مسح البحث"), tint = AmoledPalette.TextSecondary)
                }
            }
        }
    }

    @Composable
    fun Tabs(modifier: Modifier) {
        Row(
            modifier = modifier
                .clip(RoundedCornerShape(16.dp))
                .background(AmoledPalette.Card)
                .border(1.dp, AmoledPalette.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                Triple(false, AppLanguage.text(context, "Notes", "الملاحظات"), activeNotesCount),
                Triple(true, AppLanguage.text(context, "Trash", "المحذوفات"), trashedNotesCount)
            ).forEach { (trash, label, count) ->
                val selected = showTrashBin == trash
                val tabBackground by animateColorAsState(
                    if (selected) AmoledPalette.AccentMuted else Color.Transparent,
                    label = "notesTabBackground$trash"
                )
                val tabText by animateColorAsState(
                    if (selected) AmoledPalette.Accent else AmoledPalette.TextSecondary,
                    label = "notesTabText$trash"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tabBackground)
                        .combinedClickable(onClick = { onSelectTrashTab(trash) })
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label,
                        color = tabText,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "$count",
                        modifier = Modifier
                            .clip(AmoledPillShape)
                            .background(if (selected) AmoledPalette.CardElevated else AmoledPalette.SurfaceTint)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        color = tabText,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }

    if (isWideLayout) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchField(Modifier.weight(1f))
            Tabs(Modifier.width(248.dp))
        }
    } else {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SearchField(Modifier.fillMaxWidth())
            Tabs(Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun PublicNotesSectionHeader(
    title: String,
    isPinnedSection: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (isPinnedSection) {
            Icon(
                Icons.Default.PushPin,
                contentDescription = null,
                tint = AmoledPalette.PinAmber,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            title,
            color = if (isPinnedSection) AmoledPalette.PinAmber else AmoledPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PublicNoteCard(
    model: PublicNoteCardModel,
    isGridMode: Boolean,
    isArabic: Boolean,
    pinnedLabel: String,
    untitledLabel: String,
    restoreContentDescription: String,
    deleteForeverContentDescription: String,
    onClick: (String) -> Unit,
    onLongClick: (String) -> Unit,
    onRestoreClick: (String) -> Unit,
    onDeleteForeverClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val pinned = !model.inTrash && model.isPinned
    val cardShape = AmoledCardShape
    val cardBackgroundColor = if (pinned) {
        AmoledPalette.PinTint.compositeOver(AmoledPalette.Card)
    } else {
        AmoledPalette.Card
    }
    val noteTextStyle = TextStyle(
        textDirection = if (model.isRtl) TextDirection.Rtl else TextDirection.Ltr
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(cardBackgroundColor)
            .then(
                if (pinned) Modifier.border(1.dp, AmoledPalette.PinBorder, cardShape)
                else Modifier.border(1.dp, AmoledPalette.BorderSubtle, cardShape)
            )
            .combinedClickable(
                onClick = { onClick(model.id) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick(model.id)
                }
            )
            .padding(14.dp)
    ) {
        if (pinned) {
            Box(
                modifier = Modifier
                    .clip(AmoledPillShape)
                    .background(AmoledPalette.PinTint)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.PushPin, contentDescription = null, tint = AmoledPalette.PinAmber, modifier = Modifier.size(12.dp))
                    Text(pinnedLabel, color = AmoledPalette.PinAmber, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = if (model.isTitleBlank) untitledLabel else model.title,
                modifier = Modifier.fillMaxWidth(),
                style = noteTextStyle,
                color = if (model.isTitleBlank) AmoledPalette.TextSecondary else AmoledPalette.TextPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (isGridMode) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (model.preview.isNotBlank()) {
                Text(
                    model.preview,
                    modifier = Modifier.fillMaxWidth(),
                    style = noteTextStyle,
                    color = AmoledPalette.TextSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    maxLines = if (isGridMode) 4 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                model.formattedTimestamp,
                color = AmoledPalette.TextMuted,
                fontSize = 11.5.sp,
                maxLines = 1
            )
            if (model.hasDrawing) {
                Icon(
                    Icons.Default.Brush,
                    contentDescription = null,
                    tint = AmoledPalette.Accent.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            if (model.inTrash) {
                Box(
                    modifier = Modifier
                        .clip(AmoledPillShape)
                        .background(if (model.isTrashUrgent) AmoledPalette.DangerMuted else AmoledPalette.PinTint)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (isArabic) "متبقي ${model.daysLeft} يوم" else "${model.daysLeft}d left",
                        color = if (model.isTrashUrgent) AmoledPalette.Danger else AmoledPalette.PinAmber,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                }
            }
        }

        if (model.inTrash) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AmoledCircleIconButton(onClick = { onRestoreClick(model.id) }, size = 42.dp) {
                    Icon(Icons.Default.RestoreFromTrash, contentDescription = restoreContentDescription, tint = AmoledPalette.Success)
                }
                Spacer(Modifier.width(8.dp))
                AmoledCircleIconButton(onClick = { onDeleteForeverClick(model.id) }, size = 42.dp) {
                    Icon(Icons.Default.DeleteForever, contentDescription = deleteForeverContentDescription, tint = AmoledPalette.Danger)
                }
            }
        }
    }
}
