package com.stealth.vaultnotes

import android.content.Context
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultSettingsBottomSheet(
    activity: ComponentActivity,
    vaultFiles: List<VaultFileItem>,
    secretNotes: List<NoteItem>,
    isDecoyMode: Boolean,
    isDecoyConfigured: Boolean,
    formatFileSize: (Long) -> String,
    onOpenSetupDecoy: () -> Unit,
    onOpenDisableDecoy: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isArabic = AppLanguage.getLanguage(context) == AppLanguage.ARABIC
    var panicFlipEnabled by remember { mutableStateOf(VaultSettings.isPanicFlipEnabled(context)) }
    var panicShakeEnabled by remember { mutableStateOf(VaultSettings.isPanicShakeEnabled(context)) }
    var autoLockMinutes by remember { mutableIntStateOf(VaultSettings.getAutoLockMinutes(context)) }

    fun notifySettingsChanged() {
        (activity as? MainActivity)?.applyVaultSettings()
    }

    val storageStats = remember(vaultFiles, secretNotes) {
        val photos = vaultFiles.filter { !it.isTrashed && it.mediaType == VaultMediaType.PHOTO }
        val videos = vaultFiles.filter { !it.isTrashed && it.mediaType == VaultMediaType.VIDEO }
        val documents = vaultFiles.filter { !it.isTrashed && it.mediaType == VaultMediaType.DOCUMENT }
        val trash = vaultFiles.filter { it.isTrashed }
        val activeNotesCount = secretNotes.count { !it.isTrashed }
        val trashedNotesCount = secretNotes.count { it.isTrashed }
        listOf(
            photos.size to photos.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            videos.size to videos.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            documents.size to documents.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            trash.size to trash.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        ) to (activeNotesCount to trashedNotesCount)
    }
    val photoCount = storageStats.first[0].first
    val photosBytes = storageStats.first[0].second
    val videoCount = storageStats.first[1].first
    val videosBytes = storageStats.first[1].second
    val documentCount = storageStats.first[2].first
    val docsBytes = storageStats.first[2].second
    val trashCount = storageStats.first[3].first
    val trashBytes = storageStats.first[3].second
    val activeNotesCount = storageStats.second.first
    val trashedNotesCount = storageStats.second.second
    val totalMediaBytes = photosBytes + videosBytes + docsBytes + trashBytes
    val totalFilesCount = vaultFiles.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AmoledPalette.Card,
        contentColor = AmoledPalette.TextPrimary,
        scrimColor = AmoledPalette.Canvas.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = AmoledPalette.Border) }
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth().widthIn(max = 500.dp).navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(AmoledPalette.AccentMuted)
                            .border(1.dp, AmoledPalette.Accent.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Settings, null, tint = AmoledPalette.Accent, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        AppLanguage.text(context, "Vault settings", "إعدادات الخزنة"),
                        color = AmoledPalette.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    AmoledCircleIconButton(
                        onClick = onDismiss, size = 40.dp,
                        containerColor = AmoledPalette.CardElevated, borderColor = AmoledPalette.Border
                    ) {
                        Icon(Icons.Default.Close, AppLanguage.text(context, "Close", "إغلاق"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                    }
                }
                HorizontalDivider(color = AmoledPalette.BorderSubtle)
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        SettingsSectionHeader(Icons.Default.Security, AppLanguage.text(context, "Panic lock gestures", "إيماءات القفل السريع"))
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = AmoledPalette.CardElevated),
                            border = BorderStroke(1.dp, AmoledPalette.Border)
                        ) {
                            Column {
                                PanicSettingRow(
                                    icon = Icons.Default.ScreenRotation,
                                    title = AppLanguage.text(context, "Flip phone face down", "قلب الهاتف لأسفل"),
                                    subtitle = AppLanguage.text(context, "Lock vault when placed screen-down", "قفل الخزنة عند قلب الشاشة للأسفل"),
                                    checked = panicFlipEnabled,
                                    onToggle = {
                                        panicFlipEnabled = it
                                        VaultSettings.setPanicFlipEnabled(context, it)
                                        notifySettingsChanged()
                                    }
                                )
                                HorizontalDivider(color = AmoledPalette.BorderSubtle)
                                PanicSettingRow(
                                    icon = Icons.Default.Vibration,
                                    title = AppLanguage.text(context, "Hard shake", "هزّ الهاتف بقوة"),
                                    subtitle = AppLanguage.text(context, "Lock vault on two quick shakes", "قفل الخزنة عند هزّتين سريعتين"),
                                    checked = panicShakeEnabled,
                                    onToggle = {
                                        panicShakeEnabled = it
                                        VaultSettings.setPanicShakeEnabled(context, it)
                                        notifySettingsChanged()
                                    }
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = !panicFlipEnabled && !panicShakeEnabled,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(AmoledPalette.SurfaceTint).border(1.dp, AmoledPalette.BorderSubtle, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Info, null, tint = AmoledPalette.TextSecondary, modifier = Modifier.size(15.dp))
                                Text(
                                    AppLanguage.text(context, "Panic sensor is turned off while both gestures are disabled.", "حساس الطوارئ متوقف طالما الإيماءتان معطّلتان."),
                                    color = AmoledPalette.TextSecondary, fontSize = 12.sp
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsSectionHeader(Icons.Default.Timer, AppLanguage.text(context, "Inactivity auto-lock", "القفل التلقائي عند عدم الاستخدام"))
                        Text(
                            AppLanguage.text(context, "Automatically lock the vault after no touch activity.", "قفل الخزنة تلقائيًا بعد فترة بدون لمس."),
                            color = AmoledPalette.TextSecondary, fontSize = 12.sp
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VaultSettings.AUTO_LOCK_OPTIONS.forEach { option ->
                                val selected = autoLockMinutes == option
                                val background by animateColorAsState(if (selected) AmoledPalette.AccentMuted else AmoledPalette.CardElevated, label = "autoLockBackground")
                                val border by animateColorAsState(if (selected) AmoledPalette.Accent.copy(alpha = 0.55f) else AmoledPalette.Border, label = "autoLockBorder")
                                val textColor by animateColorAsState(if (selected) AmoledPalette.Accent else AmoledPalette.TextSecondary, label = "autoLockText")
                                Box(
                                    Modifier.weight(1f).height(40.dp).clip(AmoledPillShape).background(background)
                                        .border(1.dp, border, AmoledPillShape).clickable {
                                            autoLockMinutes = option
                                            VaultSettings.setAutoLockMinutes(context, option)
                                            notifySettingsChanged()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(formatAutoLockOptionLabel(option, isArabic), color = textColor, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                                }
                            }
                        }
                        Text(formatAutoLockSummary(autoLockMinutes, isArabic), color = AmoledPalette.TextSecondary, fontSize = 12.sp)
                    }

                    if (!isDecoyMode) {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            SettingsSectionHeader(Icons.Default.Shield, AppLanguage.text(context, "Decoy vault", "خزنة التمويه"))
                            Text(
                                AppLanguage.text(context, "Enter a secondary passcode in search to open an isolated decoy vault.", "أدخل رمزًا بديلًا في شريط البحث لفتح خزنة تمويه منفصلة ومعزولة."),
                                color = AmoledPalette.TextSecondary, fontSize = 12.sp
                            )
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = AmoledPalette.CardElevated),
                                border = BorderStroke(1.dp, AmoledPalette.Border)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Shield, null, tint = if (isDecoyConfigured) AmoledPalette.Success else AmoledPalette.TextSecondary, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(9.dp))
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                AppLanguage.text(context, if (isDecoyConfigured) "Decoy passcode active" else "Not configured", if (isDecoyConfigured) "رمز التمويه مفعّل" else "غير مفعّلة"),
                                                color = AmoledPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                AppLanguage.text(context, if (isDecoyConfigured) "Hidden automatically when unlocked in decoy mode." else "Create a separate empty space with its own passcode.", if (isDecoyConfigured) "تختفي الإعدادات تلقائيًا عند الدخول برمز التمويه." else "أنشئ مساحة منفصلة برمز مرور خاص بها."),
                                                color = AmoledPalette.TextSecondary, fontSize = 12.sp
                                            )
                                        }
                                        Surface(
                                            shape = AmoledPillShape,
                                            color = if (isDecoyConfigured) AmoledPalette.SuccessMuted else AmoledPalette.Card,
                                            border = BorderStroke(1.dp, if (isDecoyConfigured) AmoledPalette.Success.copy(alpha = 0.45f) else AmoledPalette.Border)
                                        ) {
                                            Text(
                                                AppLanguage.text(context, if (isDecoyConfigured) "Active" else "Off", if (isDecoyConfigured) "مفعّل" else "معطّل"),
                                                color = if (isDecoyConfigured) AmoledPalette.Success else AmoledPalette.TextSecondary,
                                                fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Button(
                                            onClick = onOpenSetupDecoy, shape = AmoledPillShape,
                                            modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
                                        ) {
                                            Text(
                                                AppLanguage.text(context, if (isDecoyConfigured) "Change decoy passcode" else "Set up decoy vault", if (isDecoyConfigured) "تغيير رمز التمويه" else "إعداد خزنة التمويه"),
                                                maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        if (isDecoyConfigured) {
                                            OutlinedButton(
                                                onClick = onOpenDisableDecoy, shape = AmoledPillShape,
                                                modifier = Modifier.heightIn(min = 42.dp),
                                                border = BorderStroke(1.dp, AmoledPalette.Danger),
                                                colors = ButtonDefaults.outlinedButtonColors(containerColor = AmoledPalette.DangerMuted, contentColor = AmoledPalette.Danger)
                                            ) {
                                                Text(AppLanguage.text(context, "Disable", "تعطيل"), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingsSectionHeader(Icons.Default.Storage, AppLanguage.text(context, "Storage breakdown", "تفاصيل المساحة"))
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = AmoledPalette.CardElevated),
                            border = BorderStroke(1.dp, AmoledPalette.Border)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(AppLanguage.text(context, "Total vault files", "إجمالي ملفات الخزنة"), color = AmoledPalette.TextSecondary, fontSize = 13.sp)
                                        Text(AppLanguage.text(context, "$totalFilesCount file(s)", "$totalFilesCount ملف"), color = AmoledPalette.TextMuted, fontSize = 12.sp)
                                    }
                                    Text(formatFileSize(totalMediaBytes), color = AmoledPalette.Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                }
                                val segments = listOf(
                                    Triple(photosBytes, AmoledPalette.Accent, AppLanguage.text(context, "Photos", "الصور")),
                                    Triple(videosBytes, AmoledPalette.PinAmber, AppLanguage.text(context, "Videos", "الفيديوهات")),
                                    Triple(docsBytes, AmoledPalette.Success, AppLanguage.text(context, "Documents", "المستندات")),
                                    Triple(trashBytes, AmoledPalette.Danger, AppLanguage.text(context, "Vault Trash", "محذوفات الخزنة"))
                                ).filter { it.first > 0L }
                                if (totalMediaBytes > 0L) {
                                    val weights = computeStorageSegmentWeights(listOf(photosBytes, videosBytes, docsBytes, trashBytes))
                                    Row(
                                        Modifier.fillMaxWidth().height(10.dp).clip(AmoledPillShape).background(AmoledPalette.Card),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        segments.forEachIndexed { index, segment ->
                                            Box(Modifier.weight(weights[index]).fillMaxHeight().clip(AmoledPillShape).background(segment.second))
                                        }
                                    }
                                } else {
                                    Box(Modifier.fillMaxWidth().height(10.dp).clip(AmoledPillShape).background(AmoledPalette.Card))
                                    Text(AppLanguage.text(context, "No files stored yet", "لا توجد ملفات محفوظة بعد"), color = AmoledPalette.TextMuted, fontSize = 12.sp)
                                }
                                listOf(
                                    Triple(AppLanguage.text(context, "Photos", "الصور"), photoCount, photosBytes) to AmoledPalette.Accent,
                                    Triple(AppLanguage.text(context, "Videos", "الفيديوهات"), videoCount, videosBytes) to AmoledPalette.PinAmber,
                                    Triple(AppLanguage.text(context, "Documents", "المستندات"), documentCount, docsBytes) to AmoledPalette.Success,
                                    Triple(AppLanguage.text(context, "Vault Trash", "محذوفات الخزنة"), trashCount, trashBytes) to AmoledPalette.Danger
                                ).forEach { (entry, color) ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
                                        Spacer(Modifier.width(8.dp))
                                        Text(entry.first, color = AmoledPalette.TextSecondary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                                        Surface(shape = AmoledPillShape, color = AmoledPalette.Card) {
                                            Text(entry.second.toString(), color = AmoledPalette.TextMuted, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(formatFileSize(entry.third), color = AmoledPalette.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                HorizontalDivider(color = AmoledPalette.BorderSubtle)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.EnhancedEncryption, null, tint = AmoledPalette.Accent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(7.dp))
                                    Text(AppLanguage.text(context, "Hidden notes", "الملاحظات المخفية"), color = AmoledPalette.TextSecondary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                                    val notesSummary = if (trashedNotesCount > 0) {
                                        AppLanguage.text(context, "$activeNotesCount active · $trashedNotesCount trash", "$activeNotesCount نشطة · $trashedNotesCount محذوفة")
                                    } else {
                                        AppLanguage.text(context, "$activeNotesCount active", "$activeNotesCount نشطة")
                                    }
                                    Text(notesSummary, color = AmoledPalette.TextSecondary, fontSize = 12.5.sp)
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
private fun SettingsSectionHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(icon, null, tint = AmoledPalette.Accent, modifier = Modifier.size(15.dp))
        Text(title, color = AmoledPalette.TextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PanicSettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable { onToggle(!checked) }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, null, tint = AmoledPalette.Accent, modifier = Modifier.size(19.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = AmoledPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = AmoledPalette.TextSecondary, fontSize = 12.sp)
        }
        Switch(
            checked = checked, onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AmoledPalette.OnAccent, checkedTrackColor = AmoledPalette.Accent,
                uncheckedThumbColor = AmoledPalette.TextSecondary, uncheckedTrackColor = AmoledPalette.Card,
                uncheckedBorderColor = AmoledPalette.Border
            )
        )
    }
}

@Composable
fun VaultChangePasscodeDialog(
    context: Context,
    currentPass: String,
    newPass: String,
    confirmPass: String,
    showPass: Boolean,
    isUpdating: Boolean,
    currentPassError: String?,
    newPassError: String?,
    confirmPassError: String?,
    onCurrentPassChange: (String) -> Unit,
    onNewPassChange: (String) -> Unit,
    onConfirmPassChange: (String) -> Unit,
    onToggleShowPass: () -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    val newPassFocus = remember { FocusRequester() }
    val confirmPassFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val toggleDescription = AppLanguage.text(context, "Show or hide passcode", "إظهار أو إخفاء رمز المرور")
    AmoledVaultDialogShell(
        onDismissRequest = onDismiss,
        title = AppLanguage.text(context, "Change passcode", "تغيير رمز المرور"),
        icon = Icons.Default.Key,
        dismissOnBackPress = !isUpdating,
        dismissOnClickOutside = !isUpdating,
        footerActions = {
            TextButton(onClick = onDismiss, enabled = !isUpdating) {
                Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
            }
            Button(
                onClick = onSubmit, enabled = !isUpdating, shape = AmoledPillShape,
                colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = AmoledPalette.OnAccent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(7.dp))
                }
                Text(AppLanguage.text(context, "Update", "تحديث"), fontWeight = FontWeight.Bold)
            }
        }
    ) {
        PasscodeOutlinedField(
            value = currentPass, label = AppLanguage.text(context, "Current passcode", "رمز المرور الحالي"),
            error = currentPassError, enabled = !isUpdating, showPassword = showPass,
            toggleDescription = toggleDescription, onValueChange = onCurrentPassChange,
            onToggleVisibility = onToggleShowPass, imeAction = ImeAction.Next,
            onNext = { newPassFocus.requestFocus() }
        )
        PasscodeOutlinedField(
            value = newPass, label = AppLanguage.text(context, "New passcode", "رمز المرور الجديد"),
            error = newPassError, enabled = !isUpdating, showPassword = showPass,
            toggleDescription = toggleDescription, onValueChange = onNewPassChange,
            onToggleVisibility = onToggleShowPass, imeAction = ImeAction.Next,
            focusRequester = newPassFocus, onNext = { confirmPassFocus.requestFocus() }
        )
        PasscodeOutlinedField(
            value = confirmPass, label = AppLanguage.text(context, "Confirm new passcode", "تأكيد رمز المرور الجديد"),
            error = confirmPassError, enabled = !isUpdating, showPassword = showPass,
            toggleDescription = toggleDescription, onValueChange = onConfirmPassChange,
            onToggleVisibility = onToggleShowPass, imeAction = ImeAction.Done,
            focusRequester = confirmPassFocus,
            onDone = { focusManager.clearFocus(); if (!isUpdating) onSubmit() },
            showMatch = doNonEmptyPasscodesMatch(newPass, confirmPass) && confirmPassError == null
        )
    }
}

@Composable
private fun PasscodeOutlinedField(
    value: String,
    label: String,
    error: String?,
    enabled: Boolean,
    showPassword: Boolean,
    toggleDescription: String,
    onValueChange: (String) -> Unit,
    onToggleVisibility: () -> Unit,
    imeAction: ImeAction,
    onNext: (() -> Unit)? = null,
    onDone: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    showMatch: Boolean = false
) {
    val modifier = if (focusRequester != null) Modifier.fillMaxWidth().focusRequester(focusRequester) else Modifier.fillMaxWidth()
    OutlinedTextField(
        value = value, onValueChange = onValueChange, modifier = modifier,
        enabled = enabled, shape = RoundedCornerShape(14.dp), singleLine = true,
        label = { Text(label) }, isError = error != null,
        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = imeAction),
        keyboardActions = KeyboardActions(onNext = { onNext?.invoke() }, onDone = { onDone?.invoke() }),
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showMatch) Icon(Icons.Default.CheckCircle, null, tint = AmoledPalette.Success, modifier = Modifier.size(20.dp))
                androidx.compose.material3.IconButton(onClick = onToggleVisibility) {
                    Icon(if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility, toggleDescription, tint = AmoledPalette.TextSecondary)
                }
            }
        },
        supportingText = if (error != null) {{ Text(error, color = AmoledPalette.Danger, fontSize = 12.sp) }} else null,
        colors = amoledVaultOutlinedTextFieldColors()
    )
}

@Composable
fun VaultSetDecoyPasscodeDialog(
    isUpdatingExisting: Boolean,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val decoyFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    var primary by remember { mutableStateOf("") }
    var decoy by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPrimary by remember { mutableStateOf(false) }
    var showDecoy by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var primaryError by remember { mutableStateOf<String?>(null) }
    var decoyError by remember { mutableStateOf<String?>(null) }
    var confirmError by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (saving) return
        when (validatePasscodeChangeInput(primary, decoy, confirm)) {
            PasscodeFormError.EMPTY_CURRENT -> {
                primaryError = AppLanguage.text(context, "Please enter the primary passcode.", "يرجى إدخال رمز المرور الرئيسي.")
                return
            }
            PasscodeFormError.EMPTY_NEW -> {
                decoyError = AppLanguage.text(context, "Please enter a decoy passcode.", "يرجى إدخال رمز خزنة التمويه.")
                return
            }
            PasscodeFormError.EMPTY_CONFIRM -> {
                confirmError = AppLanguage.text(context, "Please confirm the decoy passcode.", "يرجى تأكيد رمز التمويه.")
                return
            }
            PasscodeFormError.MISMATCH -> {
                confirmError = AppLanguage.text(context, "Decoy passcodes do not match.", "رمزا التمويه غير متطابقين.")
                return
            }
            null -> Unit
        }
        val cleanPrimary = primary.trim()
        val cleanDecoy = decoy.trim()
        saving = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { SecurityCrypto.setOrUpdateDecoyPasscode(context, cleanPrimary, cleanDecoy) }
                    .getOrDefault(PasscodeUpdateResult.FAILED)
            }
            saving = false
            when (result) {
                PasscodeUpdateResult.SUCCESS -> {
                    Toast.makeText(context, AppLanguage.text(context, "Decoy passcode saved ✅", "تم حفظ رمز التمويه بنجاح ✅"), Toast.LENGTH_SHORT).show()
                    primary = ""; decoy = ""; confirm = ""
                    primaryError = null; decoyError = null; confirmError = null
                    onSaved()
                }
                PasscodeUpdateResult.WRONG_CURRENT ->
                    primaryError = AppLanguage.text(context, "Primary passcode is incorrect.", "رمز المرور الرئيسي غير صحيح.")
                PasscodeUpdateResult.COLLIDES_WITH_OTHER ->
                    decoyError = AppLanguage.text(context, "Decoy passcode must differ from the primary passcode.", "يجب أن يختلف رمز التمويه عن رمز المرور الرئيسي.")
                PasscodeUpdateResult.INVALID_INPUT, PasscodeUpdateResult.FAILED ->
                    decoyError = AppLanguage.text(context, "Could not save decoy passcode.", "تعذّر حفظ رمز التمويه.")
            }
        }
    }

    AmoledVaultDialogShell(
        onDismissRequest = { if (!saving) onDismiss() },
        icon = Icons.Default.Shield,
        title = AppLanguage.text(
            context,
            if (isUpdatingExisting) "Change decoy passcode" else "Set up decoy vault",
            if (isUpdatingExisting) "تغيير رمز التمويه" else "إعداد خزنة التمويه"
        ),
        dismissOnBackPress = !saving,
        dismissOnClickOutside = !saving,
        footerActions = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
            }
            Button(
                onClick = ::submit, enabled = !saving, shape = AmoledPillShape,
                colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
            ) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = AmoledPalette.OnAccent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(7.dp))
                }
                Text(AppLanguage.text(context, "Save", "حفظ"), fontWeight = FontWeight.Bold)
            }
        }
    ) {
        PasscodeOutlinedField(
            value = primary, label = AppLanguage.text(context, "Primary passcode", "رمز المرور الرئيسي"),
            error = primaryError, enabled = !saving, showPassword = showPrimary,
            toggleDescription = AppLanguage.text(context, "Show or hide primary passcode", "إظهار أو إخفاء رمز المرور الرئيسي"),
            onValueChange = { primary = it; primaryError = null }, onToggleVisibility = { showPrimary = !showPrimary },
            imeAction = ImeAction.Next, onNext = { decoyFocus.requestFocus() }
        )
        PasscodeOutlinedField(
            value = decoy, label = AppLanguage.text(context, "Decoy passcode", "رمز خزنة التمويه"),
            error = decoyError, enabled = !saving, showPassword = showDecoy,
            toggleDescription = AppLanguage.text(context, "Show or hide decoy passcode", "إظهار أو إخفاء رمز خزنة التمويه"),
            onValueChange = { decoy = it; decoyError = null }, onToggleVisibility = { showDecoy = !showDecoy },
            imeAction = ImeAction.Next, focusRequester = decoyFocus, onNext = { confirmFocus.requestFocus() }
        )
        PasscodeOutlinedField(
            value = confirm, label = AppLanguage.text(context, "Confirm decoy passcode", "تأكيد رمز التمويه"),
            error = confirmError, enabled = !saving, showPassword = showConfirm,
            toggleDescription = AppLanguage.text(context, "Show or hide confirmation passcode", "إظهار أو إخفاء رمز التأكيد"),
            onValueChange = { confirm = it; confirmError = null }, onToggleVisibility = { showConfirm = !showConfirm },
            imeAction = ImeAction.Done, focusRequester = confirmFocus,
            onDone = { focusManager.clearFocus(); submit() },
            showMatch = doNonEmptyPasscodesMatch(decoy, confirm) && confirmError == null
        )
    }
}

@Composable
fun VaultDisableDecoyVaultDialog(
    onDismiss: () -> Unit,
    onDisabled: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var primary by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var wipeDecoyData by remember { mutableStateOf(false) }
    var disabling by remember { mutableStateOf(false) }
    var primaryError by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (disabling) return
        val cleanPrimary = primary.trim()
        if (cleanPrimary.isBlank()) {
            primaryError = AppLanguage.text(context, "Please enter the primary passcode.", "يرجى إدخال رمز المرور الرئيسي.")
            return
        }
        disabling = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { SecurityCrypto.disableDecoyVault(context, cleanPrimary, wipeDecoyData) }
                    .getOrDefault(PasscodeUpdateResult.FAILED)
            }
            disabling = false
            when (result) {
                PasscodeUpdateResult.SUCCESS -> {
                    Toast.makeText(
                        context,
                        if (wipeDecoyData) AppLanguage.text(context, "Decoy vault disabled and erased ✅", "تم تعطيل خزنة التمويه ومسح بياناتها ✅")
                        else AppLanguage.text(context, "Decoy passcode disabled ✅", "تم تعطيل رمز التمويه ✅"),
                        Toast.LENGTH_SHORT
                    ).show()
                    primary = ""
                    onDisabled()
                }
                PasscodeUpdateResult.WRONG_CURRENT ->
                    primaryError = AppLanguage.text(context, "Primary passcode is incorrect.", "رمز المرور الرئيسي غير صحيح.")
                else ->
                    primaryError = AppLanguage.text(context, "Unable to disable decoy vault right now.", "تعذّر تعطيل خزنة التمويه الآن.")
            }
        }
    }

    val wipeBackground by animateColorAsState(if (wipeDecoyData) AmoledPalette.DangerMuted else AmoledPalette.CardElevated, label = "wipeBackground")
    val wipeBorder by animateColorAsState(if (wipeDecoyData) AmoledPalette.Danger.copy(alpha = 0.45f) else AmoledPalette.Border, label = "wipeBorder")
    val actionColor = if (wipeDecoyData) AmoledPalette.Danger else AmoledPalette.Accent
    AmoledVaultDialogShell(
        onDismissRequest = { if (!disabling) onDismiss() },
        icon = Icons.Default.Shield,
        iconTint = if (wipeDecoyData) AmoledPalette.Danger else AmoledPalette.PinAmber,
        iconContainerColor = if (wipeDecoyData) AmoledPalette.DangerMuted else AmoledPalette.PinTint.copy(alpha = 0.16f),
        borderColor = if (wipeDecoyData) AmoledPalette.Danger.copy(alpha = 0.35f) else AmoledPalette.Border,
        title = AppLanguage.text(context, "Disable decoy vault", "تعطيل خزنة التمويه"),
        dismissOnBackPress = !disabling,
        dismissOnClickOutside = !disabling,
        footerActions = {
            TextButton(onClick = onDismiss, enabled = !disabling) {
                Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
            }
            Button(
                onClick = ::submit, enabled = !disabling, shape = AmoledPillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = actionColor,
                    contentColor = AmoledPalette.OnAccent,
                    disabledContainerColor = if (wipeDecoyData) AmoledPalette.DangerMuted else AmoledPalette.AccentMuted,
                    disabledContentColor = if (wipeDecoyData) AmoledPalette.Danger else AmoledPalette.Accent
                )
            ) {
                if (disabling) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = actionColor, strokeWidth = 2.dp)
                    Spacer(Modifier.width(7.dp))
                }
                Text(vaultDisableDecoyActionLabel(wipeDecoyData, AppLanguage.getLanguage(context) == AppLanguage.ARABIC), fontWeight = FontWeight.Bold)
            }
        }
    ) {
        PasscodeOutlinedField(
            value = primary, label = AppLanguage.text(context, "Primary passcode", "رمز المرور الرئيسي"),
            error = primaryError, enabled = !disabling, showPassword = showPass,
            toggleDescription = AppLanguage.text(context, "Show or hide primary passcode", "إظهار أو إخفاء رمز المرور الرئيسي"),
            onValueChange = { primary = it; primaryError = null }, onToggleVisibility = { showPass = !showPass },
            imeAction = ImeAction.Done, onDone = { focusManager.clearFocus(); submit() }
        )
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(wipeBackground)
                .border(1.dp, wipeBorder, RoundedCornerShape(14.dp))
                .clickable(enabled = !disabling) { wipeDecoyData = !wipeDecoyData }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.Checkbox(
                checked = wipeDecoyData, onCheckedChange = { wipeDecoyData = it }, enabled = !disabling,
                colors = androidx.compose.material3.CheckboxDefaults.colors(
                    checkedColor = AmoledPalette.Danger, checkmarkColor = AmoledPalette.OnAccent,
                    uncheckedColor = AmoledPalette.TextSecondary
                )
            )
            Text(
                AppLanguage.text(context, "Also permanently erase all files and notes in the decoy vault", "مسح جميع الملفات والملاحظات المحفوظة في خزنة التمويه نهائيًا أيضًا"),
                color = if (wipeDecoyData) AmoledPalette.TextPrimary else AmoledPalette.TextSecondary,
                fontSize = 12.5.sp, modifier = Modifier.weight(1f)
            )
        }
    }
}
