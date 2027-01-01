package com.stealth.vaultnotes

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
fun FirstRunPasscodeSetupScreen(
    context: Context,
    isWideLayout: Boolean,
    currentLanguage: String,
    isSavingPasscode: Boolean,
    onSelectLanguage: (String) -> Unit,
    onSubmitPasscode: (String) -> Unit
) {
    var passcode by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var showValidation by remember { mutableStateOf(false) }
    val passcodeFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    val isMatching = passcode.trim().isNotEmpty() && passcode.trim() == confirmation.trim()
    val isArabic = currentLanguage == AppLanguage.ARABIC
    val alternateLanguage = if (isArabic) AppLanguage.ENGLISH else AppLanguage.ARABIC

    Surface(
        modifier = Modifier.fillMaxSize()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
        color = AmoledPalette.Canvas
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                    shape = AmoledPillShape,
                    color = AmoledPalette.Card,
                    border = BorderStroke(1.dp, AmoledPalette.Border),
                    modifier = Modifier.height(40.dp).clickable { onSelectLanguage(alternateLanguage) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(Icons.Default.Language, null, tint = AmoledPalette.Accent, modifier = Modifier.size(17.dp))
                        Text(
                            text = if (isArabic) "English" else "العربية",
                            color = AmoledPalette.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))
            val formModifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()
            val formContent: @Composable () -> Unit = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(15.dp)
                ) {
                    Box(
                        modifier = Modifier.size(88.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(AmoledPalette.AccentGlow, Color.Transparent)
                                ),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.size(62.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = AmoledPalette.AccentMuted,
                            border = BorderStroke(1.dp, AmoledPalette.Accent.copy(alpha = 0.25f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.EditNote, null, tint = AmoledPalette.Accent, modifier = Modifier.size(34.dp))
                            }
                        }
                    }
                    Text(
                        text = AppLanguage.text(context, "Welcome to your notes", "أهلاً بيك في ملاحظاتك"),
                        color = AmoledPalette.TextPrimary,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = AppLanguage.text(
                            context,
                            "Create a passcode to protect your private space.",
                            "أنشئ رمز مرور لحماية مساحتك الخاصة."
                        ),
                        color = AmoledPalette.TextSecondary,
                        fontSize = 13.5.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(AmoledPalette.AccentMuted)
                            .border(1.dp, AmoledPalette.Accent.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Icon(Icons.Default.Search, null, tint = AmoledPalette.Accent)
                        Text(
                            text = AppLanguage.text(
                                context,
                                "Tip: Type your passcode in the Search bar anytime to open the private vault.",
                                "نصيحة: اكتب رمز المرور في شريط البحث في أي وقت لفتح الخزنة الخاصة."
                            ),
                            color = AmoledPalette.TextPrimary,
                            fontSize = 12.5.sp
                        )
                    }

                    OutlinedTextField(
                        value = passcode,
                        onValueChange = { passcode = it; showValidation = false },
                        modifier = Modifier.fillMaxWidth().focusRequester(passcodeFocus),
                        label = { Text(AppLanguage.text(context, "Secret passcode", "رمز المرور السري")) },
                        singleLine = true,
                        isError = showValidation && passcode.trim().isEmpty(),
                        supportingText = {
                            if (showValidation && passcode.trim().isEmpty()) {
                                Text(AppLanguage.text(context, "Enter a passcode.", "اكتب رمز المرور."), color = AmoledPalette.Danger)
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = AppLanguage.text(context, "Toggle password visibility", "إظهار أو إخفاء رمز المرور"),
                                    tint = AmoledPalette.TextSecondary
                                )
                            }
                        }
                    )
                    OutlinedTextField(
                        value = confirmation,
                        onValueChange = { confirmation = it; showValidation = false },
                        modifier = Modifier.fillMaxWidth().focusRequester(confirmFocus),
                        label = { Text(AppLanguage.text(context, "Confirm passcode", "أكد رمز المرور")) },
                        singleLine = true,
                        isError = showValidation && (confirmation.trim().isEmpty() || !isMatching),
                        supportingText = {
                            if (showValidation && confirmation.trim().isEmpty()) {
                                Text(AppLanguage.text(context, "Confirm your passcode.", "أكد رمز المرور."), color = AmoledPalette.Danger)
                            } else if (showValidation && !isMatching) {
                                Text(AppLanguage.text(context, "Passcodes do not match.", "رمزا المرور غير متطابقين."), color = AmoledPalette.Danger)
                            }
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
                        trailingIcon = {
                            AnimatedVisibility(visible = isMatching, enter = fadeIn() + scaleIn(), exit = fadeOut()) {
                                Icon(Icons.Default.CheckCircle, null, tint = AmoledPalette.Success)
                            }
                        }
                    )
                    Button(
                        onClick = {
                            showValidation = true
                            if (passcode.trim().isEmpty()) passcodeFocus.requestFocus()
                            else if (confirmation.trim().isEmpty() || !isMatching) confirmFocus.requestFocus()
                            else onSubmitPasscode(passcode.trim())
                        },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        enabled = !isSavingPasscode,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isMatching) AmoledPalette.Accent else AmoledPalette.Accent.copy(alpha = 0.42f),
                            contentColor = AmoledPalette.OnAccent,
                            disabledContainerColor = AmoledPalette.AccentMuted
                        )
                    ) {
                        if (isSavingPasscode) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = AmoledPalette.OnAccent, strokeWidth = 2.dp)
                        } else {
                            Text(AppLanguage.text(context, "Get started", "ابدأ"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (isWideLayout) {
                Surface(
                    modifier = formModifier,
                    shape = AmoledCardShape,
                    color = AmoledPalette.Card,
                    border = BorderStroke(1.dp, AmoledPalette.BorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(28.dp)) { formContent() }
                }
            } else {
                Box(modifier = formModifier.padding(horizontal = 0.dp)) { formContent() }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun PublicNotesEmptyState(
    context: Context,
    isTrash: Boolean,
    isSearching: Boolean,
    hasReadError: Boolean,
    onCreateNote: () -> Unit,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = when {
        hasReadError -> AppLanguage.text(context, "Notes unavailable", "الملاحظات غير متاحة")
        isSearching -> AppLanguage.text(context, "No matching notes", "مفيش ملاحظات مطابقة")
        isTrash -> AppLanguage.text(context, "Trash is empty", "المحذوفات فاضية")
        else -> AppLanguage.text(context, "Nothing here yet", "لسه مفيش ملاحظات")
    }
    val subtitle = when {
        hasReadError -> AppLanguage.text(context, "Your notes could not be read safely.", "تعذر قراءة ملاحظاتك بأمان.")
        isSearching -> AppLanguage.text(context, "Try another search or clear it.", "جرّب كلمة تانية أو امسح البحث.")
        isTrash -> AppLanguage.text(context, "Deleted notes will appear here.", "الملاحظات المحذوفة هتظهر هنا.")
        else -> AppLanguage.text(context, "Create a note and keep your thoughts close.", "أنشئ ملاحظة واحتفظ بأفكارك.")
    }
    Column(
        modifier = modifier.fillMaxWidth().widthIn(max = 360.dp).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(76.dp).background(
                Brush.radialGradient(listOf(AmoledPalette.AccentGlow, Color.Transparent)),
                CircleShape
            ),
            contentAlignment = Alignment.Center
        ) {
            Surface(shape = CircleShape, color = AmoledPalette.Card, border = BorderStroke(1.dp, AmoledPalette.BorderSubtle)) {
                Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.EditNote, null, tint = AmoledPalette.Accent, modifier = Modifier.size(29.dp))
                }
            }
        }
        Text(title, color = AmoledPalette.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = AmoledPalette.TextSecondary, fontSize = 13.5.sp)
        if (isSearching && !hasReadError) {
            Button(
                onClick = onClearSearch,
                shape = AmoledPillShape,
                colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.AccentMuted, contentColor = AmoledPalette.Accent),
                modifier = Modifier.height(42.dp)
            ) { Text(AppLanguage.text(context, "Clear search", "مسح البحث")) }
        } else if (!isTrash && !hasReadError) {
            Button(
                onClick = onCreateNote,
                shape = AmoledPillShape,
                colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent),
                modifier = Modifier.height(42.dp)
            ) { Text(AppLanguage.text(context, "Create note", "إنشاء ملاحظة"), fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
fun PublicTrashRetentionBanner(
    context: Context,
    visible: Boolean,
    hasTrashedNotes: Boolean,
    onEmptyTrashClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(AmoledPalette.Card)
                .border(1.dp, AmoledPalette.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.Schedule, null, tint = AmoledPalette.PinAmber, modifier = Modifier.size(19.dp))
            Text(
                AppLanguage.text(context, "Notes in Trash are deleted after 30 days", "الملاحظات في المحذوفات بتتمسح بعد ٣٠ يوم"),
                color = AmoledPalette.TextSecondary,
                fontSize = 12.5.sp,
                modifier = Modifier.weight(1f)
            )
            if (hasTrashedNotes) {
                Surface(
                    shape = AmoledPillShape,
                    color = AmoledPalette.DangerMuted,
                    border = BorderStroke(1.dp, AmoledPalette.Danger.copy(alpha = 0.45f)),
                    modifier = Modifier.height(40.dp).clickable(onClick = onEmptyTrashClick)
                ) {
                    Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(AppLanguage.text(context, "Empty Trash", "إفراغ المحذوفات"), color = AmoledPalette.Danger, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicNoteActionSheet(
    context: Context,
    note: NoteItem,
    inTrash: Boolean,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRestore: () -> Unit,
    onRequestPermanentDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AmoledPalette.Card,
        contentColor = AmoledPalette.TextPrimary,
        scrimColor = AmoledPalette.Canvas.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            Text(
                text = note.title.ifBlank { AppLanguage.text(context, "Untitled note", "ملاحظة بدون عنوان") },
                color = AmoledPalette.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Divider(color = AmoledPalette.BorderSubtle, modifier = Modifier.padding(vertical = 14.dp))
            if (inTrash) {
                ActionSheetRow(
                    title = AppLanguage.text(context, "Restore", "استعادة"),
                    icon = { Icon(Icons.Default.RestoreFromTrash, null, tint = AmoledPalette.Success) },
                    onClick = onRestore
                )
                ActionSheetRow(
                    title = AppLanguage.text(context, "Delete Permanently", "حذف نهائي"),
                    icon = { Icon(Icons.Default.DeleteForever, null, tint = AmoledPalette.Danger) },
                    onClick = onRequestPermanentDelete
                )
            } else {
                ActionSheetRow(
                    title = AppLanguage.text(context, if (note.isPinned) "Unpin" else "Pin", if (note.isPinned) "إلغاء التثبيت" else "تثبيت"),
                    icon = { Icon(Icons.Default.PushPin, null, tint = if (note.isPinned) AmoledPalette.PinAmber else AmoledPalette.TextSecondary) },
                    onClick = onTogglePin
                )
                ActionSheetRow(
                    title = AppLanguage.text(context, "Move to Trash", "نقل إلى المحذوفات"),
                    icon = { Icon(Icons.Default.DeleteOutline, null, tint = AmoledPalette.Danger) },
                    onClick = onMoveToTrash
                )
            }
        }
    }
}

@Composable
private fun ActionSheetRow(title: String, icon: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        icon()
        Text(title, color = AmoledPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun PublicPermanentDeleteDialog(
    context: Context,
    noteTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    PublicDialogShell(onDismiss) {
        DialogHeader(
            icon = { Icon(Icons.Default.DeleteForever, null, tint = AmoledPalette.Danger, modifier = Modifier.size(27.dp)) },
            iconColor = AmoledPalette.DangerMuted,
            title = AppLanguage.text(context, "Delete note permanently?", "حذف الملاحظة نهائيًا؟"),
            message = AppLanguage.text(
                context,
                "“${noteTitle.ifBlank { "Untitled note" }}” will be deleted and cannot be recovered.",
                "سيتم حذف «${noteTitle.ifBlank { "ملاحظة بدون عنوان" }}» نهائيًا ولا يمكن استعادتها."
            )
        )
        DialogButtons(
            cancel = AppLanguage.text(context, "Cancel", "إلغاء"),
            confirm = AppLanguage.text(context, "Delete", "حذف"),
            danger = true,
            onDismiss = onDismiss,
            onConfirm = onConfirm
        )
    }
}

@Composable
fun PublicEmptyTrashDialog(
    context: Context,
    trashedCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    PublicDialogShell(onDismiss) {
        DialogHeader(
            icon = { Icon(Icons.Default.DeleteSweep, null, tint = AmoledPalette.Danger, modifier = Modifier.size(27.dp)) },
            iconColor = AmoledPalette.DangerMuted,
            title = AppLanguage.text(context, "Empty Trash?", "إفراغ المحذوفات؟"),
            message = AppLanguage.text(
                context,
                "Permanently delete $trashedCount ${if (trashedCount == 1) "note" else "notes"} from Trash?",
                "حذف $trashedCount ملاحظة من المحذوفات نهائيًا؟"
            )
        )
        DialogButtons(
            cancel = AppLanguage.text(context, "Cancel", "إلغاء"),
            confirm = AppLanguage.text(context, "Empty Trash", "إفراغ المحذوفات"),
            danger = true,
            onDismiss = onDismiss,
            onConfirm = onConfirm
        )
    }
}

@Composable
fun PublicLanguageDialog(
    context: Context,
    selectedLanguage: String,
    onSelectOption: (String) -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit
) {
    PublicDialogShell(onDismiss) {
        DialogHeader(
            icon = { Icon(Icons.Default.Language, null, tint = AmoledPalette.Accent, modifier = Modifier.size(27.dp)) },
            iconColor = AmoledPalette.AccentMuted,
            title = AppLanguage.text(context, "App language", "لغة التطبيق"),
            message = AppLanguage.text(context, "Choose the language used across the app.", "اختار اللغة المستخدمة في التطبيق.")
        )
        listOf(AppLanguage.ENGLISH to "English", AppLanguage.ARABIC to "العربية").forEach { (code, label) ->
            val selected = selectedLanguage == code
            Row(
                modifier = Modifier.fillMaxWidth().height(54.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (selected) AmoledPalette.AccentMuted.copy(alpha = 0.45f) else Color.Transparent)
                    .border(
                        if (selected) 1.dp else 0.dp,
                        if (selected) AmoledPalette.Accent.copy(alpha = 0.45f) else Color.Transparent,
                        RoundedCornerShape(13.dp)
                    )
                    .clickable { onSelectOption(code) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = AmoledPalette.TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                if (selected) Icon(Icons.Default.Check, null, tint = AmoledPalette.Accent)
            }
            Spacer(Modifier.height(7.dp))
        }
        DialogButtons(
            cancel = AppLanguage.text(context, "Cancel", "إلغاء"),
            confirm = AppLanguage.text(context, "Apply", "تطبيق"),
            danger = false,
            onDismiss = onDismiss,
            onConfirm = onApply
        )
    }
}

@Composable
private fun PublicDialogShell(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 400.dp),
            shape = AmoledDialogShape,
            color = AmoledPalette.Card,
            border = BorderStroke(1.dp, AmoledPalette.Border),
            shadowElevation = 18.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content
            )
        }
    }
}

@Composable
private fun DialogHeader(
    icon: @Composable () -> Unit,
    iconColor: Color,
    title: String,
    message: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Surface(shape = CircleShape, color = iconColor, modifier = Modifier.size(58.dp)) {
            Box(contentAlignment = Alignment.Center) { icon() }
        }
        Text(title, color = AmoledPalette.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(message, color = AmoledPalette.TextSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun DialogButtons(
    cancel: String,
    confirm: String,
    danger: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(46.dp)) {
            Text(cancel, color = AmoledPalette.TextSecondary)
        }
        Button(
            onClick = onConfirm,
            modifier = Modifier.weight(1f).height(46.dp),
            shape = RoundedCornerShape(13.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (danger) AmoledPalette.Danger else AmoledPalette.Accent,
                contentColor = if (danger) Color.White else AmoledPalette.OnAccent
            )
        ) {
            Text(confirm, fontWeight = FontWeight.SemiBold)
        }
    }
}
