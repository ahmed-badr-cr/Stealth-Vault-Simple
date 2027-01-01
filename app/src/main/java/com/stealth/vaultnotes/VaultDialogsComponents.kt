package com.stealth.vaultnotes

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

@Composable
fun amoledVaultOutlinedTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = AmoledPalette.CardElevated,
    unfocusedContainerColor = AmoledPalette.CardElevated,
    focusedBorderColor = AmoledPalette.Accent,
    unfocusedBorderColor = AmoledPalette.Border,
    focusedTextColor = AmoledPalette.TextPrimary,
    unfocusedTextColor = AmoledPalette.TextPrimary,
    focusedPlaceholderColor = AmoledPalette.TextMuted,
    unfocusedPlaceholderColor = AmoledPalette.TextMuted,
    focusedLabelColor = AmoledPalette.Accent,
    unfocusedLabelColor = AmoledPalette.TextSecondary,
    cursorColor = AmoledPalette.Accent,
    errorBorderColor = AmoledPalette.Danger,
    errorLabelColor = AmoledPalette.Danger,
    errorSupportingTextColor = AmoledPalette.Danger,
    errorCursorColor = AmoledPalette.Danger
)

@Composable
fun AmoledVaultDialogShell(
    onDismissRequest: () -> Unit,
    title: String,
    icon: ImageVector,
    iconTint: Color = AmoledPalette.Accent,
    iconContainerColor: Color = AmoledPalette.AccentMuted,
    borderColor: Color = AmoledPalette.Border,
    subtitle: String? = null,
    maxWidth: Dp = 420.dp,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    leadingFooterAction: (@Composable () -> Unit)? = null,
    footerActions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).widthIn(max = maxWidth),
            shape = AmoledDialogShape,
            color = AmoledPalette.Card,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape)
                            .background(iconContainerColor)
                            .border(1.dp, iconTint.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(title, color = AmoledPalette.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        if (subtitle != null) {
                            Text(subtitle, color = AmoledPalette.TextSecondary, fontSize = 12.5.sp)
                        }
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (leadingFooterAction != null) leadingFooterAction()
                    Spacer(Modifier.weight(1f))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = footerActions
                    )
                }
            }
        }
    }
}

@Composable
fun AmoledDestructiveConfirmDialog(
    context: Context,
    title: String,
    message: String,
    confirmLabel: String,
    highlightText: String? = null,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AmoledVaultDialogShell(
        onDismissRequest = onDismiss,
        title = title,
        icon = Icons.Default.DeleteForever,
        iconTint = AmoledPalette.Danger,
        iconContainerColor = AmoledPalette.DangerMuted,
        borderColor = AmoledPalette.Danger.copy(alpha = 0.35f),
        footerActions = {
            TextButton(onClick = onDismiss) {
                Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
            }
            Button(
                onClick = onConfirm,
                shape = AmoledPillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmoledPalette.Danger,
                    contentColor = AmoledPalette.OnAccent
                )
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        }
    ) {
        if (highlightText != null) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = AmoledPalette.DangerMuted),
                border = BorderStroke(1.dp, AmoledPalette.Danger.copy(alpha = 0.25f))
            ) {
                Text(
                    highlightText,
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    color = AmoledPalette.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(message, color = AmoledPalette.TextSecondary, fontSize = 13.5.sp)
    }
}

@Composable
fun AmoledMoveToFolderDialog(
    context: Context,
    title: String,
    subFolders: List<String>,
    currentFolder: String? = null,
    folderCounts: Map<String, Int>? = null,
    folderDisplayName: (String) -> String,
    onDismiss: () -> Unit,
    onSelectFolder: (String) -> Unit
) {
    AmoledVaultDialogShell(
        onDismissRequest = onDismiss,
        title = title,
        icon = Icons.Default.DriveFileMove,
        iconTint = AmoledPalette.PinAmber,
        iconContainerColor = AmoledPalette.PinTint.copy(alpha = 0.16f),
        footerActions = {
            TextButton(onClick = onDismiss) {
                Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
            }
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(subFolders.distinct(), key = { it }) { folder ->
                val selected = folder == currentFolder
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) AmoledPalette.AccentMuted else AmoledPalette.CardElevated)
                        .border(
                            1.dp,
                            if (selected) AmoledPalette.Accent else AmoledPalette.Border,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { if (selected) onDismiss() else onSelectFolder(folder) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Folder, null, tint = if (selected) AmoledPalette.Accent else AmoledPalette.TextSecondary)
                    Text(
                        folderDisplayName(folder),
                        modifier = Modifier.weight(1f),
                        color = if (selected) AmoledPalette.Accent else AmoledPalette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    folderCounts?.get(folder)?.let { count ->
                        Box(
                            modifier = Modifier.clip(AmoledPillShape)
                                .background(AmoledPalette.Card)
                                .border(1.dp, AmoledPalette.BorderSubtle, AmoledPillShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(count.toString(), color = AmoledPalette.TextSecondary, fontSize = 11.5.sp)
                        }
                    }
                    if (selected) Icon(Icons.Default.Check, null, tint = AmoledPalette.Accent)
                }
            }
        }
    }
}

@Composable
fun AmoledFileInfoDialog(
    context: Context,
    mediaType: VaultMediaType,
    fileName: String,
    metadataRows: List<Pair<String, String>>,
    trashStatusBadge: String? = null,
    isTrashUrgent: Boolean = false,
    onDismiss: () -> Unit
) {
    val iconAndTint = when (mediaType) {
        VaultMediaType.PHOTO -> Icons.Default.Image to AmoledPalette.Accent
        VaultMediaType.VIDEO -> Icons.Default.Videocam to AmoledPalette.PinAmber
        VaultMediaType.DOCUMENT -> Icons.Default.Description to AmoledPalette.Success
    }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }
    AmoledVaultDialogShell(
        onDismissRequest = onDismiss,
        title = AppLanguage.text(context, "File details", "تفاصيل الملف"),
        icon = iconAndTint.first,
        iconTint = iconAndTint.second,
        iconContainerColor = iconAndTint.second.copy(alpha = 0.14f),
        footerActions = {
            Button(
                onClick = onDismiss,
                shape = AmoledPillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmoledPalette.Accent,
                    contentColor = AmoledPalette.OnAccent
                )
            ) { Text(AppLanguage.text(context, "Close", "إغلاق"), fontWeight = FontWeight.Bold) }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (trashStatusBadge != null) {
                val badgeColor = if (isTrashUrgent) AmoledPalette.Danger else AmoledPalette.PinAmber
                val badgeContainer = if (isTrashUrgent) AmoledPalette.DangerMuted else AmoledPalette.PinTint
                Row(
                    modifier = Modifier.clip(AmoledPillShape).background(badgeContainer)
                        .border(1.dp, badgeColor.copy(alpha = 0.35f), AmoledPillShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Schedule, null, tint = badgeColor, modifier = Modifier.size(14.dp))
                    Text(trashStatusBadge, color = badgeColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = AmoledPalette.CardElevated),
                border = BorderStroke(1.dp, AmoledPalette.Border)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(AppLanguage.text(context, "File name", "اسم الملف"), color = AmoledPalette.TextMuted, fontSize = 12.sp)
                        SelectionContainer {
                            Text(fileName, color = AmoledPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    AmoledCircleIconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            if (clipboard != null) {
                                clipboard.setPrimaryClip(ClipData.newPlainText("File name", fileName))
                                copied = true
                                Toast.makeText(context, AppLanguage.text(context, "File name copied.", "تم نسخ اسم الملف."), Toast.LENGTH_SHORT).show()
                            }
                        },
                        size = 34.dp,
                        containerColor = AmoledPalette.Card,
                        borderColor = AmoledPalette.Border
                    ) {
                        Icon(
                            if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = AppLanguage.text(context, "Copy file name", "نسخ اسم الملف"),
                            tint = AmoledPalette.Accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = AmoledPalette.CardElevated),
                border = BorderStroke(1.dp, AmoledPalette.Border)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    metadataRows.forEachIndexed { index, pair ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(pair.first, color = AmoledPalette.TextMuted, fontSize = 12.sp)
                            Text(pair.second, color = AmoledPalette.TextPrimary, fontSize = 14.sp)
                        }
                        if (index != metadataRows.lastIndex) {
                            HorizontalDivider(color = AmoledPalette.BorderSubtle, modifier = Modifier.padding(vertical = 9.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AmoledRenameFileDialog(
    context: Context,
    initialBaseName: String,
    extension: String,
    ltrIsolate: (String) -> String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var value by remember(initialBaseName) { mutableStateOf(initialBaseName) }
    var inlineError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    fun submit() {
        val error = validateVaultFileBaseName(value)
        inlineError = when (error) {
            VaultFileNameError.EMPTY -> AppLanguage.text(context, "File name cannot be empty.", "لا يمكن أن يكون اسم الملف فارغًا.")
            VaultFileNameError.TOO_LONG -> AppLanguage.text(context, "File name must be 80 characters or fewer.", "يجب ألا يزيد اسم الملف عن 80 حرفًا.")
            VaultFileNameError.RESERVED_DOT -> AppLanguage.text(context, "This file name is not allowed.", "اسم الملف هذا غير مسموح.")
            VaultFileNameError.INVALID_CHARS -> AppLanguage.text(context, "File name contains invalid characters.", "يحتوي اسم الملف على أحرف غير صالحة.")
            null -> null
        }
        if (error != null) return
        if (value.trim() == initialBaseName) onDismiss() else onRename(value.trim() + extension)
    }
    AmoledVaultDialogShell(
        onDismissRequest = onDismiss,
        title = AppLanguage.text(context, "Rename file", "إعادة تسمية الملف"),
        icon = Icons.Default.DriveFileRenameOutline,
        footerActions = {
            TextButton(onClick = onDismiss) {
                Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
            }
            Button(
                onClick = { submit() },
                shape = AmoledPillShape,
                colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
            ) { Text(AppLanguage.text(context, "Save", "حفظ"), fontWeight = FontWeight.Bold) }
        }
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it; inlineError = null },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            isError = inlineError != null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); submit() }),
            colors = amoledVaultOutlinedTextFieldColors(),
            suffix = {
                if (extension.isNotEmpty()) {
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(AmoledPalette.Card)
                            .border(1.dp, AmoledPalette.BorderSubtle, RoundedCornerShape(8.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(ltrIsolate(extension), color = AmoledPalette.TextMuted, fontSize = 12.sp)
                    }
                }
            },
            supportingText = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    inlineError?.let {
                        Text(it, color = AmoledPalette.Danger, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    } ?: Spacer(Modifier.weight(1f))
                    val count = value.trim().length
                    Text("$count / 80", color = if (count > 80) AmoledPalette.Danger else AmoledPalette.TextMuted, fontSize = 11.sp)
                }
            }
        )
    }
}

@Composable
fun AmoledFolderNameDialog(
    context: Context,
    title: String,
    placeholder: String,
    confirmLabel: String,
    initialName: String = "",
    existingFolders: List<String>,
    currentFolderName: String? = null,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var folderName by remember(initialName) { mutableStateOf(initialName) }
    var inlineError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    fun trySubmit() {
        if (isMutating) return
        if (currentFolderName == "General") {
            inlineError = AppLanguage.text(context, "The General folder cannot be renamed.", "لا يمكن إعادة تسمية المجلد العام.")
            return
        }
        when (validateVaultFolderName(folderName, existingFolders, currentFolderName)) {
            VaultFolderNameError.UNCHANGED -> onDismiss()
            VaultFolderNameError.RESERVED_GENERAL ->
                inlineError = AppLanguage.text(context, "This folder name is reserved.", "اسم هذا المجلد محجوز.")
            VaultFolderNameError.EMPTY, VaultFolderNameError.TOO_LONG, VaultFolderNameError.INVALID_CHARS ->
                inlineError = AppLanguage.text(context, "Folder name is invalid (1–40 characters).", "اسم المجلد غير صالح (من 1 إلى 40 حرفًا).")
            VaultFolderNameError.DUPLICATE ->
                inlineError = AppLanguage.text(context, "A folder with this name already exists.", "يوجد مجلد بهذا الاسم بالفعل.")
            null -> onSubmit(folderName.trim())
        }
    }
    AmoledVaultDialogShell(
        onDismissRequest = onDismiss,
        title = title,
        icon = if (currentFolderName == null) Icons.Default.CreateNewFolder else Icons.Default.Edit,
        dismissOnBackPress = !isMutating,
        dismissOnClickOutside = !isMutating,
        footerActions = {
            TextButton(enabled = !isMutating, onClick = onDismiss) {
                Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
            }
            Button(
                enabled = !isMutating,
                onClick = { trySubmit() },
                shape = AmoledPillShape,
                colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
            ) {
                if (isMutating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = AmoledPalette.OnAccent, strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                }
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        }
    ) {
        OutlinedTextField(
            value = folderName,
            onValueChange = { folderName = it; inlineError = null },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            enabled = !isMutating,
            isError = inlineError != null,
            placeholder = { Text(placeholder) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); trySubmit() }),
            colors = amoledVaultOutlinedTextFieldColors(),
            supportingText = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    inlineError?.let {
                        Text(it, color = AmoledPalette.Danger, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    } ?: Spacer(Modifier.weight(1f))
                    val count = folderName.trim().length
                    Text("$count / 40", color = if (count > 40) AmoledPalette.Danger else AmoledPalette.TextMuted, fontSize = 11.sp)
                }
            }
        )
    }
}

@Composable
fun AmoledDiagnosticsDialog(
    context: Context,
    isLoading: Boolean,
    reportText: String,
    reportFileName: String,
    storageLocation: String,
    onCopyReport: () -> Unit,
    onClearReports: () -> Unit,
    onDismiss: () -> Unit
) {
    var copiedRecently by remember { mutableStateOf(false) }
    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(1800L)
            copiedRecently = false
        }
    }
    AmoledVaultDialogShell(
        onDismissRequest = onDismiss,
        title = AppLanguage.text(context, "Diagnostics", "التشخيص"),
        icon = Icons.Default.BugReport,
        maxWidth = 460.dp,
        leadingFooterAction = {
            if (!isLoading && reportText.isNotBlank()) {
                TextButton(onClick = onClearReports) {
                    Icon(Icons.Default.DeleteOutline, null, tint = AmoledPalette.Danger, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(AppLanguage.text(context, "Clear", "مسح"), color = AmoledPalette.Danger)
                }
            }
        },
        footerActions = {
            TextButton(onClick = onDismiss) {
                Text(AppLanguage.text(context, "Close", "إغلاق"), color = AmoledPalette.TextSecondary)
            }
            if (!isLoading && reportText.isNotBlank()) {
                Button(
                    onClick = { onCopyReport(); copiedRecently = true },
                    shape = AmoledPillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
                ) {
                    Icon(
                        if (copiedRecently) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        if (copiedRecently) AppLanguage.text(context, "Copied", "تم النسخ")
                        else AppLanguage.text(context, "Copy", "نسخ"),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) {
        when {
            isLoading -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(26.dp), color = AmoledPalette.Accent)
            }
            reportText.isNotBlank() -> {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = AmoledPalette.CardElevated),
                    border = BorderStroke(1.dp, AmoledPalette.Border)
                ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(reportFileName, color = AmoledPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(storageLocation, color = AmoledPalette.TextSecondary, fontSize = 12.sp)
                    }
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    SelectionContainer {
                        Box(
                            Modifier.fillMaxWidth().heightIn(max = 380.dp).clip(RoundedCornerShape(14.dp))
                                .background(AmoledPalette.Canvas)
                                .border(1.dp, AmoledPalette.Border, RoundedCornerShape(14.dp))
                                .verticalScroll(rememberScrollState()).padding(12.dp)
                        ) {
                            Text(
                                reportText,
                                color = AmoledPalette.TextPrimary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
            else -> Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(AmoledPalette.SuccessMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.CheckCircle, null, tint = AmoledPalette.Success, modifier = Modifier.size(26.dp))
                }
                Text(
                    AppLanguage.text(context, "No diagnostic reports recorded yet.", "لا توجد تقارير تشخيص مسجّلة بعد."),
                    color = AmoledPalette.TextPrimary,
                    fontSize = 13.5.sp
                )
            }
        }
    }
}
