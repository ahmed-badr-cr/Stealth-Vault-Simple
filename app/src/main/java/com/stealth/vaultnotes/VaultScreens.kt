package com.stealth.vaultnotes

import android.app.Activity
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.BroadcastReceiver
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.LruCache
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap

// عقد مخصص يعتمد حصرياً على Storage Access Framework (Intent.ACTION_OPEN_DOCUMENT)
// لضمان صلاحية قراءة وحذف الملف الأصلي من المعرض دون استخدام Photo Picker نهائياً

private fun ltrIsolate(text: String): String = "\u2066$text\u2069"

private fun displayFolderName(context: Context, folder: String): String =
    if (folder == "General") AppLanguage.text(context, "General", "عام") else folder

private fun isReservedGeneralFolderName(name: String): Boolean =
    name.equals("General", ignoreCase = true) || name == "العام" || name == "عام"

private fun formatVaultFileSize(bytes: Long): String = when {
    bytes < 1024L -> "${bytes.coerceAtLeast(0L)} B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}

private fun splitFileNameAndExtension(originalName: String): Pair<String, String> {
    val lastDot = originalName.lastIndexOf('.')
    if (lastDot > 0 && lastDot < originalName.lastIndex) {
        val ext = originalName.substring(lastDot)
        if (ext.length in 2..11 && ext.drop(1).all { it.isLetterOrDigit() }) return originalName.substring(0, lastDot) to ext
    }
    return originalName to ""
}

@Composable
private fun amoledOutlinedTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = AmoledPalette.CardElevated, unfocusedContainerColor = AmoledPalette.CardElevated,
    focusedBorderColor = AmoledPalette.Accent, unfocusedBorderColor = AmoledPalette.Border,
    focusedTextColor = AmoledPalette.TextPrimary, unfocusedTextColor = AmoledPalette.TextPrimary,
    focusedPlaceholderColor = AmoledPalette.TextMuted, unfocusedPlaceholderColor = AmoledPalette.TextMuted,
    focusedLabelColor = AmoledPalette.Accent, unfocusedLabelColor = AmoledPalette.TextSecondary,
    cursorColor = AmoledPalette.Accent
)

@Composable
private fun AmoledVaultEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(24.dp))
                .background(AmoledPalette.CardElevated)
                .border(1.dp, AmoledPalette.Border, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = AmoledPalette.Accent, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(message, color = AmoledPalette.TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

class SafOpenMultipleDocumentsContract : ActivityResultContract<Array<String>, List<Uri>>() {
    override fun createIntent(context: Context, input: Array<String>): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (input.size == 1) input[0] else "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, input)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> {
        if (resultCode != Activity.RESULT_OK || intent == null) return emptyList()
        val uris = LinkedHashSet<Uri>()
        intent.data?.let { uris.add(it) }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { uris.add(it) }
            }
        }
        return uris.toList()
    }
}


@Composable
private fun AmoledVaultDockTab(
    modifier: Modifier,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(21.dp)
    val backgroundColor by animateColorAsState(
        targetValue = if (selected) AmoledPalette.AccentMuted else Color.Transparent,
        label = "vault dock tab background"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) AmoledPalette.Accent.copy(alpha = 0.35f) else Color.Transparent,
        label = "vault dock tab border"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) AmoledPalette.Accent else AmoledPalette.TextSecondary,
        label = "vault dock tab content"
    )

    Column(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .then(Modifier.border(BorderStroke(1.dp, borderColor), shape))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AmoledVaultBottomDock(
    currentTab: Int,
    onSelectTab: (Int) -> Unit,
    context: Context
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AmoledPalette.Canvas)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = AmoledPalette.Card,
            border = BorderStroke(1.dp, AmoledPalette.Border),
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AmoledVaultDockTab(Modifier.weight(1f), currentTab == 0, Icons.Default.PhotoLibrary, AppLanguage.text(context, "Photos", "الصور")) { onSelectTab(0) }
                AmoledVaultDockTab(Modifier.weight(1f), currentTab == 1, Icons.Default.VideoLibrary, AppLanguage.text(context, "Videos", "الفيديو")) { onSelectTab(1) }
                AmoledVaultDockTab(Modifier.weight(1f), currentTab == 2, Icons.Default.FolderShared, AppLanguage.text(context, "Docs", "المستندات")) { onSelectTab(2) }
                AmoledVaultDockTab(Modifier.weight(1f), currentTab == 3, Icons.Default.EnhancedEncryption, AppLanguage.text(context, "Notes", "الملاحظات")) { onSelectTab(3) }
            }
        }
    }
}


@Composable
private fun VaultRenameFileDialog(item: VaultFileItem, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    val context = LocalContext.current
    var value by remember(item.id) { mutableStateOf(splitFileNameAndExtension(item.originalName).first) }
    val extension = remember(item.originalName) { splitFileNameAndExtension(item.originalName).second }
    AlertDialog(onDismissRequest = onDismiss, shape = AmoledDialogShape, containerColor = AmoledPalette.Card, tonalElevation = 0.dp,
        title = { Text(AppLanguage.text(context, "Rename file", "إعادة تسمية الملف"), color = AmoledPalette.TextPrimary) },
        text = { OutlinedTextField(value = value, onValueChange = { value = it }, singleLine = true,
            suffix = { if (extension.isNotEmpty()) Text(ltrIsolate(extension), color = AmoledPalette.TextMuted) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), colors = amoledOutlinedTextFieldColors()) },
        confirmButton = { TextButton(onClick = {
            val clean = value.trim()
            val invalid = clean.isBlank() || clean.length > 80 || clean == "." || clean == ".." ||
                clean.any { it in charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\u0000') }
            if (invalid) Toast.makeText(context, AppLanguage.text(context, "Invalid file name.", "اسم الملف غير صالح."), Toast.LENGTH_SHORT).show()
            else if (clean == splitFileNameAndExtension(item.originalName).first) onDismiss()
            else onRename(clean + extension)
        }) { Text(AppLanguage.text(context, "Save", "حفظ"), color = AmoledPalette.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(AppLanguage.text(context, "Cancel", "إلغاء")) } })
}

@Composable
private fun VaultFileInfoDialog(item: VaultFileItem, dateFormatter: SimpleDateFormat, extraDetails: List<Pair<String, String>>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val media = when (item.mediaType) {
        VaultMediaType.PHOTO -> AppLanguage.text(context, "Photo", "صورة")
        VaultMediaType.VIDEO -> AppLanguage.text(context, "Video", "فيديو")
        VaultMediaType.DOCUMENT -> AppLanguage.text(context, "Document", "مستند")
    }
    val rows = buildList {
        add(AppLanguage.text(context, "File name", "اسم الملف") to item.originalName)
        add(AppLanguage.text(context, "Type", "النوع") to "$media • ${item.mimeType}")
        add(AppLanguage.text(context, "Folder", "المجلد") to displayFolderName(context, item.subFolder))
        add(AppLanguage.text(context, "Size", "الحجم") to formatVaultFileSize(item.sizeBytes))
        add(AppLanguage.text(context, "Added", "تاريخ الإضافة") to dateFormatter.format(Date(item.addedAt)))
        if (item.isTrashed) add(AppLanguage.text(context, "Status", "الحالة") to
            AppLanguage.text(context, "In Trash (${daysRemainingInTrash(item.trashedAt)}d left)", "في المحذوفات (متبقي ${daysRemainingInTrash(item.trashedAt)} يوم)"))
        addAll(extraDetails)
    }
    AlertDialog(onDismissRequest = onDismiss, shape = AmoledDialogShape, containerColor = AmoledPalette.Card, tonalElevation = 0.dp,
        title = { Text(AppLanguage.text(context, "File details", "تفاصيل الملف"), color = AmoledPalette.TextPrimary) },
        text = { Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEachIndexed { index, pair ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(pair.first, color = AmoledPalette.TextMuted, fontSize = 12.sp)
                    Text(pair.second, color = AmoledPalette.TextPrimary, fontSize = 14.sp)
                }
                if (index != rows.lastIndex) HorizontalDivider(color = AmoledPalette.Border)
            }
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(AppLanguage.text(context, "Close", "إغلاق"), color = AmoledPalette.Accent) } })
}

@Composable
private fun VaultMoveFileToFolderDialog(item: VaultFileItem, subFolders: List<String>, onDismiss: () -> Unit, onSelectFolder: (String) -> Unit) {
    val context = LocalContext.current
    AlertDialog(onDismissRequest = onDismiss, shape = AmoledDialogShape, containerColor = AmoledPalette.Card, tonalElevation = 0.dp,
        title = { Text(AppLanguage.text(context, "Move to folder", "نقل إلى مجلد"), color = AmoledPalette.TextPrimary) },
        text = { LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
            items(subFolders.distinct(), key = { it }) { folder ->
                val selected = folder == item.subFolder
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .then(if (selected) Modifier.border(1.dp, AmoledPalette.Accent, RoundedCornerShape(12.dp)) else Modifier)
                    .clickable { if (selected) onDismiss() else onSelectFolder(folder) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Folder, null, tint = if (selected) AmoledPalette.Accent else AmoledPalette.TextSecondary)
                    Spacer(Modifier.width(12.dp))
                    Text(displayFolderName(context, folder), color = if (selected) AmoledPalette.Accent else AmoledPalette.TextPrimary, modifier = Modifier.weight(1f))
                    if (selected) Icon(Icons.Default.Check, null, tint = AmoledPalette.Accent)
                }
            }
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) } })
}

@Composable
private fun VaultPermanentDeleteConfirmDialog(itemName: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(onDismissRequest = onDismiss, shape = AmoledDialogShape, containerColor = AmoledPalette.Card, tonalElevation = 0.dp,
        title = { Text(AppLanguage.text(context, "Delete permanently?", "حذف نهائي؟"), color = AmoledPalette.TextPrimary) },
        text = { Text(AppLanguage.text(context, "“$itemName” will be permanently deleted and cannot be recovered.", "سيتم حذف «$itemName» نهائيًا ولن يمكن استعادته."), color = AmoledPalette.TextSecondary) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(AppLanguage.text(context, "Delete permanently", "حذف نهائيًا"), color = AmoledPalette.Danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) } })
}

@Composable
private fun VaultSettingsDialog(
    activity: ComponentActivity,
    vaultFiles: List<VaultFileItem>,
    secretNotes: List<NoteItem>,
    isDecoyMode: Boolean,
    isDecoyConfigured: Boolean,
    onOpenSetupDecoy: () -> Unit,
    onOpenDisableDecoy: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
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

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = AmoledDialogShape,
        containerColor = AmoledPalette.Card,
        tonalElevation = 0.dp,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = AmoledPalette.Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    AppLanguage.text(context, "Vault settings", "إعدادات الخزنة"),
                    color = AmoledPalette.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        AppLanguage.text(context, "Panic lock gestures", "إيماءات القفل السريع"),
                        color = AmoledPalette.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AmoledPalette.CardElevated)
                            .border(1.dp, AmoledPalette.Border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(AppLanguage.text(context, "Flip phone face down", "قلب الهاتف لأسفل"), color = AmoledPalette.TextPrimary, fontSize = 13.sp)
                                Text(AppLanguage.text(context, "Lock vault when placed screen-down", "قفل الخزنة عند قلب الشاشة للأسفل"), color = AmoledPalette.TextMuted, fontSize = 11.sp)
                            }
                            Switch(
                                checked = panicFlipEnabled,
                                onCheckedChange = { checked ->
                                    panicFlipEnabled = checked
                                    VaultSettings.setPanicFlipEnabled(context, checked)
                                    notifySettingsChanged()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = AmoledPalette.OnAccent,
                                    checkedTrackColor = AmoledPalette.Accent,
                                    uncheckedThumbColor = AmoledPalette.TextSecondary,
                                    uncheckedTrackColor = AmoledPalette.Card,
                                    uncheckedBorderColor = AmoledPalette.Border
                                )
                            )
                        }
                        HorizontalDivider(color = AmoledPalette.Border, thickness = 1.dp)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(AppLanguage.text(context, "Hard shake", "هزّ الهاتف بقوة"), color = AmoledPalette.TextPrimary, fontSize = 13.sp)
                                Text(AppLanguage.text(context, "Lock vault on two quick shakes", "قفل الخزنة عند هزّتين سريعتين"), color = AmoledPalette.TextMuted, fontSize = 11.sp)
                            }
                            Switch(
                                checked = panicShakeEnabled,
                                onCheckedChange = { checked ->
                                    panicShakeEnabled = checked
                                    VaultSettings.setPanicShakeEnabled(context, checked)
                                    notifySettingsChanged()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = AmoledPalette.OnAccent,
                                    checkedTrackColor = AmoledPalette.Accent,
                                    uncheckedThumbColor = AmoledPalette.TextSecondary,
                                    uncheckedTrackColor = AmoledPalette.Card,
                                    uncheckedBorderColor = AmoledPalette.Border
                                )
                            )
                        }
                    }
                    if (!panicFlipEnabled && !panicShakeEnabled) {
                        Text(
                            AppLanguage.text(context, "Panic sensor is turned off while both gestures are disabled.", "حساس الطوارئ متوقف طالما الإيماءتان معطّلتان."),
                            color = AmoledPalette.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        AppLanguage.text(context, "Inactivity auto-lock", "القفل التلقائي عند عدم الاستخدام"),
                        color = AmoledPalette.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        AppLanguage.text(context, "Automatically lock the vault after no touch activity.", "قفل الخزنة تلقائيًا بعد فترة بدون لمس."),
                        color = AmoledPalette.TextMuted,
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VaultSettings.AUTO_LOCK_OPTIONS.forEach { option ->
                            val selected = autoLockMinutes == option
                            val pillShape = RoundedCornerShape(50)
                            val label = when (option) {
                                0 -> AppLanguage.text(context, "Off", "معطّل")
                                1 -> AppLanguage.text(context, "1m", "1 د")
                                3 -> AppLanguage.text(context, "3m", "3 د")
                                5 -> AppLanguage.text(context, "5m", "5 د")
                                else -> option.toString()
                            }
                            Box(
                                modifier = Modifier.weight(1f).height(38.dp)
                                    .clip(pillShape)
                                    .background(if (selected) AmoledPalette.AccentMuted else AmoledPalette.CardElevated)
                                    .border(
                                        1.dp,
                                        if (selected) AmoledPalette.Accent.copy(alpha = 0.55f) else AmoledPalette.Border,
                                        pillShape
                                    )
                                    .clickable {
                                        autoLockMinutes = option
                                        VaultSettings.setAutoLockMinutes(context, option)
                                        notifySettingsChanged()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    color = if (selected) AmoledPalette.Accent else AmoledPalette.TextSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }


                if (!isDecoyMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(AppLanguage.text(context, "Decoy vault", "خزنة التمويه"), color = AmoledPalette.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(AppLanguage.text(context, "Enter a secondary passcode in search to open an isolated decoy vault.", "أدخل رمزًا بديلًا في شريط البحث لفتح خزنة تمويه منفصلة ومعزولة."), color = AmoledPalette.TextMuted, fontSize = 11.sp)
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AmoledPalette.CardElevated)
                                .border(1.dp, AmoledPalette.Border, RoundedCornerShape(14.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = if (isDecoyConfigured) AmoledPalette.Accent else AmoledPalette.TextSecondary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(9.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(AppLanguage.text(context, if (isDecoyConfigured) "Decoy passcode active" else "Not configured", if (isDecoyConfigured) "رمز التمويه مفعّل" else "غير مفعّلة"), color = AmoledPalette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(AppLanguage.text(context, if (isDecoyConfigured) "Hidden automatically when unlocked in decoy mode." else "Create a separate empty space with its own passcode.", if (isDecoyConfigured) "تختفي الإعدادات تلقائيًا عند الدخول برمز التمويه." else "أنشئ مساحة منفصلة برمز مرور خاص بها."), color = AmoledPalette.TextMuted, fontSize = 11.sp)
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = onOpenSetupDecoy, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
                                ) {
                                    Text(AppLanguage.text(context, if (isDecoyConfigured) "Change decoy passcode" else "Set up decoy vault", if (isDecoyConfigured) "تغيير رمز التمويه" else "إعداد خزنة التمويه"), fontSize = 12.sp)
                                }
                                if (isDecoyConfigured) {
                                    OutlinedButton(
                                        onClick = onOpenDisableDecoy, shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, AmoledPalette.Danger.copy(alpha = 0.45f)),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = AmoledPalette.DangerMuted, contentColor = AmoledPalette.Danger)
                                    ) { Text(AppLanguage.text(context, "Disable", "تعطيل"), fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        AppLanguage.text(context, "Storage breakdown", "تفاصيل المساحة"),
                        color = AmoledPalette.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AmoledPalette.CardElevated)
                            .border(1.dp, AmoledPalette.Border, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(AppLanguage.text(context, "Total vault files", "إجمالي ملفات الخزنة"), color = AmoledPalette.TextSecondary, fontSize = 12.sp)
                                Text(
                                    AppLanguage.text(context, "$totalFilesCount file(s)", "$totalFilesCount ملف"),
                                    color = AmoledPalette.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Text(formatVaultFileSize(totalMediaBytes), color = AmoledPalette.Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(AmoledPalette.Card)
                        ) {
                            if (totalMediaBytes > 0L) {
                                Row(Modifier.fillMaxSize()) {
                                    listOf(
                                        Triple(photosBytes, AmoledPalette.Accent, "Photos"),
                                        Triple(videosBytes, AmoledPalette.PinAmber, "Videos"),
                                        Triple(docsBytes, AmoledPalette.Success, "Documents"),
                                        Triple(trashBytes, AmoledPalette.Danger, "Vault Trash")
                                    ).filter { it.first > 0L }.forEach { segment ->
                                        Box(
                                            modifier = Modifier.weight(
                                                (segment.first.toFloat() / totalMediaBytes.toFloat()).coerceAtLeast(0.03f)
                                            ).fillMaxHeight().background(segment.second)
                                        )
                                    }
                                }
                            }
                        }

                        listOf(
                            Triple(AppLanguage.text(context, "Photos", "الصور"), photoCount, photosBytes) to AmoledPalette.Accent,
                            Triple(AppLanguage.text(context, "Videos", "الفيديوهات"), videoCount, videosBytes) to AmoledPalette.PinAmber,
                            Triple(AppLanguage.text(context, "Documents", "المستندات"), documentCount, docsBytes) to AmoledPalette.Success,
                            Triple(AppLanguage.text(context, "Vault Trash", "محذوفات الخزنة"), trashCount, trashBytes) to AmoledPalette.Danger
                        ).forEach { (entry, color) ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                                Spacer(Modifier.width(8.dp))
                                Text(entry.first, color = AmoledPalette.TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text(entry.second.toString(), color = AmoledPalette.TextMuted, fontSize = 11.sp)
                                Spacer(Modifier.width(8.dp))
                                Text(formatVaultFileSize(entry.third), color = AmoledPalette.TextPrimary, fontSize = 11.sp)
                            }
                        }

                        HorizontalDivider(color = AmoledPalette.Border, thickness = 1.dp)
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.EnhancedEncryption, contentDescription = null, tint = AmoledPalette.TextSecondary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                AppLanguage.text(context, "Hidden notes", "الملاحظات المخفية"),
                                color = AmoledPalette.TextSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            val notesSummary = if (trashedNotesCount > 0) {
                                AppLanguage.text(context, "$activeNotesCount active · $trashedNotesCount trash", "$activeNotesCount نشطة · $trashedNotesCount محذوفة")
                            } else {
                                AppLanguage.text(context, "$activeNotesCount active", "$activeNotesCount نشطة")
                            }
                            Text(notesSummary, color = AmoledPalette.TextMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    AppLanguage.text(context, "Close", "إغلاق"),
                    color = AmoledPalette.Accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SecretVaultScreen(
    activity: ComponentActivity,
    printContext: Context,
    onExitVault: () -> Unit,
    onPickerStateChange: (Boolean) -> Unit,
    vaultMode: VaultMode = SecurityCrypto.getActiveVaultMode()
) {
    val context = LocalContext.current
    val isDecoyMode = vaultMode == VaultMode.DECOY
    val scope = rememberCoroutineScope()
    val currentLanguage = AppLanguage.getLanguage(context)
    val dateFormatter = remember(currentLanguage) { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.forLanguageTag(currentLanguage)) }

    var currentTab by remember { mutableIntStateOf(0) }
    var vaultFiles by remember { mutableStateOf<MutableList<VaultFileItem>>(mutableListOf()) }
    var secretNotes by remember { mutableStateOf<MutableList<NoteItem>>(mutableListOf()) }
    var isLoadingVault by remember { mutableStateOf(true) }
    var hasVaultReadError by remember(vaultMode) { mutableStateOf(StorageRepository.hasVaultStorageReadError(vaultMode)) }
    var isDecoyConfigured by remember(vaultMode) { mutableStateOf(!isDecoyMode && SecurityCrypto.isDecoyPasscodeConfigured(context)) }
    var showSetDecoyDialog by remember { mutableStateOf(false) }
    var showDisableDecoyDialog by remember { mutableStateOf(false) }
    val vaultFilesMutex = remember { Mutex() }
    val secretNotesMutex = remember { Mutex() }
    val snackbarHostState = remember { SnackbarHostState() }
    var searchQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(SortOption.DATE_DESC) }
    val vaultViewPrefs = remember { context.getSharedPreferences("vault_view_preferences", Context.MODE_PRIVATE) }
    val restoreLocationPrefs = remember { context.getSharedPreferences("vault_restore_preferences", Context.MODE_PRIVATE) }
    val restoreTreeUriKey = if (isDecoyMode) "decoy_restore_tree_uri" else "last_restore_tree_uri"
    val otherRestoreTreeUriKey = if (isDecoyMode) "last_restore_tree_uri" else "decoy_restore_tree_uri"
    val gridViewPrefKey = if (isDecoyMode) "decoy_grid_view" else "grid_view"
    var isGridView by remember(gridViewPrefKey) { mutableStateOf(vaultViewPrefs.getBoolean(gridViewPrefKey, false)) }
    var currentSubFolder by remember { mutableStateOf("General") }
    var showSecretTrash by remember { mutableStateOf(false) }
    var showVaultOverflowMenu by remember { mutableStateOf(false) }
    var showVaultSettingsDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showRenameFolderDialog by remember { mutableStateOf(false) }
    var folderBeingRenamed by remember { mutableStateOf("") }
    var isFolderMutating by remember { mutableStateOf(false) }
    var fileBeingRenamed by remember { mutableStateOf<VaultFileItem?>(null) }
    var showMoveFolderDialog by remember { mutableStateOf(false) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }
    var showChangePasscodeDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var isUpdatingPasscode by remember { mutableStateOf(false) }
    var isDiagnosticsLoading by remember { mutableStateOf(false) }
    var diagnosticReportText by remember { mutableStateOf("") }
    var diagnosticReportFileName by remember { mutableStateOf("") }
    var diagnosticStorageLocation by remember { mutableStateOf("") }
    val globalTransferProgress by VaultTransferManager.progressFlow.collectAsState()
    val activeTransferProgress = globalTransferProgress.visibleForMode(vaultMode)
    var isPreparingTransfer by remember(vaultMode) { mutableStateOf(false) }
    var preparingOperation by remember(vaultMode) { mutableStateOf<String?>(null) }
    var preparingTotalCount by remember(vaultMode) { mutableIntStateOf(0) }
    var hasFallbackActiveTransfer by remember(vaultMode) { mutableStateOf(false) }
    var hadActiveTransfer by remember(vaultMode) { mutableStateOf(false) }
    val isTransferBusy = isPreparingTransfer || activeTransferProgress != null || hasFallbackActiveTransfer
    LaunchedEffect(activeTransferProgress?.transferId) {
        if (activeTransferProgress != null) {
            hadActiveTransfer = true
            hasFallbackActiveTransfer = false
        }
    }
    val newPassFocus = remember { FocusRequester() }
    val confirmPassFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    fun resetChangePasscodeDialog() {
        currentPass = ""; newPass = ""; confirmPass = ""; showPass = false; showChangePasscodeDialog = false
    }
    fun submitPasscodeChange() {
        if (isUpdatingPasscode) return
        val cleanCurrent = currentPass.trim()
        val cleanNew = newPass.trim()
        when {
            cleanCurrent.isBlank() || cleanNew.isBlank() || confirmPass.isBlank() ->
                Toast.makeText(context, AppLanguage.text(context, "Please fill in all fields.", "يرجى ملء جميع الحقول."), Toast.LENGTH_SHORT).show()
            cleanNew != confirmPass.trim() ->
                Toast.makeText(context, AppLanguage.text(context, "New passcodes do not match.", "رمزا المرور الجديدان غير متطابقين."), Toast.LENGTH_SHORT).show()
            else -> {
                isUpdatingPasscode = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { SecurityCrypto.changeActiveSessionPasscode(context, cleanCurrent, cleanNew) }
                            .getOrDefault(PasscodeUpdateResult.FAILED)
                    }
                    isUpdatingPasscode = false
                    when (result) {
                        PasscodeUpdateResult.SUCCESS -> {
                            resetChangePasscodeDialog()
                            Toast.makeText(context, AppLanguage.text(context, "Passcode updated successfully ✅", "تم تغيير رمز المرور بنجاح ✅"), Toast.LENGTH_SHORT).show()
                        }
                        PasscodeUpdateResult.WRONG_CURRENT ->
                            Toast.makeText(context, AppLanguage.text(context, "Current passcode is incorrect.", "رمز المرور الحالي غير صحيح."), Toast.LENGTH_LONG).show()
                        PasscodeUpdateResult.COLLIDES_WITH_OTHER -> {
                            val message = if (!isDecoyMode) AppLanguage.text(context, "New passcode cannot match the decoy passcode.", "لا يمكن أن يتطابق رمز المرور الجديد مع رمز خزنة التمويه.")
                                else AppLanguage.text(context, "Please choose a different passcode.", "يرجى اختيار رمز مرور مختلف.")
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                        PasscodeUpdateResult.INVALID_INPUT, PasscodeUpdateResult.FAILED ->
                            Toast.makeText(context, AppLanguage.text(context, "Could not update passcode.", "تعذّر تحديث رمز المرور."), Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    var savedSubFolders by remember { mutableStateOf(mutableListOf("General")) }
    suspend fun reloadVaultData(type: VaultMediaType) {
        vaultFilesMutex.withLock { vaultFiles = withContext(Dispatchers.IO) { StorageRepository.loadVaultFiles(context, vaultMode) } }
        secretNotesMutex.withLock { secretNotes = withContext(Dispatchers.IO) { StorageRepository.loadSecretNotes(context, vaultMode) } }
        val loadedFolders = withContext(Dispatchers.IO) { StorageRepository.loadVaultFolders(context, type, vaultMode) }
        val activeType = when (currentTab) { 0 -> VaultMediaType.PHOTO; 1 -> VaultMediaType.VIDEO; else -> VaultMediaType.DOCUMENT }
        if (currentTab in 0..2 && activeType == type) {
            savedSubFolders = loadedFolders
        }
        hasVaultReadError = StorageRepository.hasVaultStorageReadError(vaultMode)
        isLoadingVault = false
    }
    suspend fun saveVaultFilesMutation(change: (List<VaultFileItem>) -> List<VaultFileItem>): Boolean = vaultFilesMutex.withLock {
        val updated = change(vaultFiles.toList()).toMutableList()
        val ok = withContext(Dispatchers.IO) { StorageRepository.saveVaultFiles(context, updated, vaultMode) }
        hasVaultReadError = StorageRepository.hasVaultStorageReadError(vaultMode)
        if (ok) vaultFiles = updated
        ok
    }
    suspend fun saveSecretNotesMutation(change: (List<NoteItem>) -> List<NoteItem>): Boolean = secretNotesMutex.withLock {
        val updated = change(secretNotes.toList()).toMutableList()
        val ok = withContext(Dispatchers.IO) { StorageRepository.saveSecretNotes(context, updated, vaultMode) }
        hasVaultReadError = StorageRepository.hasVaultStorageReadError(vaultMode)
        if (ok) secretNotes = updated
        ok
    }
    fun moveSecretNoteToTrash(note: NoteItem, onMoved: (() -> Unit)? = null) {
        scope.launch {
            val ok = saveSecretNotesMutation { it.map { n -> if (n.id == note.id) n.copy(isTrashed = true, trashedAt = System.currentTimeMillis()) else n } }
            if (!ok) { Toast.makeText(context, AppLanguage.text(context, "Could not update hidden notes.", "تعذّر تحديث الملاحظات المخفية."), Toast.LENGTH_LONG).show(); return@launch }
            onMoved?.invoke()
            val result = snackbarHostState.showSnackbar(AppLanguage.text(context, "Moved to Trash (30 days)", "نُقلت إلى المحذوفات (30 يومًا)"), AppLanguage.text(context, "Undo", "تراجع"), withDismissAction = true, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) saveSecretNotesMutation { it.map { n -> if (n.id == note.id) n.copy(isTrashed = false, trashedAt = null) else n } }
        }
    }

    val selectedIds = remember { mutableStateListOf<String>() }
    var activeViewerIndex by remember { mutableStateOf<Int?>(null) }
    var activePdfItem by remember { mutableStateOf<VaultFileItem?>(null) }
    var editingSecretNote by remember { mutableStateOf<NoteItem?>(null) }
    var pendingRestoreItems by remember { mutableStateOf<List<VaultFileItem>>(emptyList()) }
    var pendingPermanentDeleteFiles by remember { mutableStateOf<List<VaultFileItem>>(emptyList()) }
    var pendingPermanentDeleteSecretNote by remember { mutableStateOf<NoteItem?>(null) }

    DisposableEffect(context, vaultMode) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                // The service may finish at the same moment the UI is being locked or after switching modes.
                // Never touch the encrypted index from this callback after lock or for another vault mode.
                if (!SecurityCrypto.isVaultSessionUnlocked() || SecurityCrypto.getActiveVaultMode() != vaultMode) return
                val finishedModeName = intent?.getStringExtra(VaultTransferService.EXTRA_VAULT_MODE)
                val finishedMode = finishedModeName?.let { runCatching { VaultMode.valueOf(it) }.getOrNull() }
                if (finishedMode != null && finishedMode != vaultMode) return
                val succeeded = intent?.getBooleanExtra("success", false) == true
                val operation = intent?.getStringExtra("operation").orEmpty()
                val originalsRemaining = intent?.getIntExtra("originalsRemaining", 0) ?: 0
                val completedCount = intent?.getIntExtra(VaultTransferService.EXTRA_COMPLETED_COUNT, -1) ?: -1
                val totalCount = intent?.getIntExtra(VaultTransferService.EXTRA_TOTAL_COUNT, -1) ?: -1
                scope.launch {
                    withContext(Dispatchers.IO) {
                        runCatching { VaultTransferManager.recoverPending(context) }
                    }
                    if (!SecurityCrypto.isVaultSessionUnlocked() || SecurityCrypto.getActiveVaultMode() != vaultMode) return@launch
                    vaultFilesMutex.withLock { vaultFiles = withContext(Dispatchers.IO) { StorageRepository.loadVaultFiles(context, vaultMode) } }
                    hasVaultReadError = StorageRepository.hasVaultStorageReadError(vaultMode)
                    hasFallbackActiveTransfer = false
                    hadActiveTransfer = false
                    selectedIds.clear()
                    val message = when {
                        operation == "IMPORT" && originalsRemaining > 0 && succeeded -> AppLanguage.text(context, "Files were copied into the vault, but $originalsRemaining original file(s) could not be deleted automatically. Please remove them manually.", "تم نسخ الملفات إلى الخزنة، لكن تعذّر حذف $originalsRemaining ملفًا أصليًا تلقائيًا من الجهاز. يُرجى حذفها يدويًا.")
                        operation == "IMPORT" && originalsRemaining > 0 -> AppLanguage.text(context, "Import finished with incomplete items, and $originalsRemaining original file(s) could not be deleted automatically.", "انتهى الاستيراد مع وجود ملفات لم تكتمل، وتعذّر حذف $originalsRemaining ملفًا أصليًا تلقائيًا.")
                        operation == "EXPORT" && totalCount == 1 && completedCount >= 0 && succeeded -> AppLanguage.text(context, "File restored to device.", "تم إخراج الملف إلى الجهاز بنجاح.")
                        operation == "EXPORT" && totalCount > 1 && completedCount >= 0 && succeeded -> AppLanguage.text(context, "Restored $completedCount of $totalCount files to device.", "تم إخراج $completedCount من $totalCount ملفات إلى الجهاز بنجاح.")
                        operation == "EXPORT" && totalCount > 0 && completedCount >= 0 && !succeeded -> AppLanguage.text(context, "Restored $completedCount of $totalCount files; remaining items were kept in the vault.", "تم إخراج $completedCount من $totalCount ملفات؛ الملفات المتبقية ما زالت محفوظة داخل الخزنة.")
                        operation == "IMPORT" && originalsRemaining == 0 && totalCount == 1 && completedCount >= 0 && succeeded -> AppLanguage.text(context, "File moved to vault.", "تم نقل الملف إلى الخزنة بنجاح.")
                        operation == "IMPORT" && originalsRemaining == 0 && totalCount > 1 && completedCount >= 0 && succeeded -> AppLanguage.text(context, "Moved $completedCount of $totalCount files to vault.", "تم نقل $completedCount من $totalCount ملفات إلى الخزنة بنجاح.")
                        else -> if (AppLanguage.getLanguage(context) == AppLanguage.ARABIC) { if (succeeded) "اكتملت عملية نقل الملفات في الخلفية." else "انتهت عملية النقل مع وجود ملفات لم تكتمل؛ النسخ الأصلية المحفوظة داخل الخزنة لم تُحذف." } else { if (succeeded) "The background file transfer is complete." else "The transfer ended with incomplete items; remaining vault originals were kept." }
                    }
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            android.content.IntentFilter(VaultTransferService.ACTION_FINISHED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    DisposableEffect(Unit) {
        val lockCallback: () -> Unit = { VaultThumbnailCache.clear() }
        SecurityCrypto.onSessionLockedCallback = lockCallback
        onDispose {
            if (SecurityCrypto.onSessionLockedCallback === lockCallback) {
                SecurityCrypto.onSessionLockedCallback = null
            }
        }
    }
    LaunchedEffect(Unit) {
        if (SecurityCrypto.hasActiveTransfers(vaultMode) && VaultTransferManager.progressFlow.value.visibleForMode(vaultMode) == null) {
            hasFallbackActiveTransfer = true
            hadActiveTransfer = true
        }
        reloadVaultData(VaultMediaType.PHOTO)
        currentSubFolder = "General"
    }
    DisposableEffect(activity, vaultMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val active = SecurityCrypto.hasActiveTransfers(vaultMode)
                val liveModeProgress = VaultTransferManager.progressFlow.value.visibleForMode(vaultMode)
                hasFallbackActiveTransfer = active && liveModeProgress == null
                if (active) {
                    hadActiveTransfer = true
                } else if (!isPreparingTransfer && hadActiveTransfer) {
                    hadActiveTransfer = false
                    if (SecurityCrypto.isVaultSessionUnlocked() && SecurityCrypto.getActiveVaultMode() == vaultMode) {
                        scope.launch {
                            vaultFilesMutex.withLock { vaultFiles = withContext(Dispatchers.IO) { StorageRepository.loadVaultFiles(context, vaultMode) } }
                            hasVaultReadError = StorageRepository.hasVaultStorageReadError(vaultMode)
                        }
                    }
                }
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(currentTab) {
        selectedIds.clear()
        if (currentTab in 0..2) {
            val folderType = when (currentTab) {
                0 -> VaultMediaType.PHOTO
                1 -> VaultMediaType.VIDEO
                else -> VaultMediaType.DOCUMENT
            }
            val loadedFolders = withContext(Dispatchers.IO) { StorageRepository.loadVaultFolders(context, folderType, vaultMode) }
            val activeType = when (currentTab) { 0 -> VaultMediaType.PHOTO; 1 -> VaultMediaType.VIDEO; else -> VaultMediaType.DOCUMENT }
            if (currentTab in 0..2 && activeType == folderType) {
                savedSubFolders = loadedFolders
                currentSubFolder = "General"
            }
        }
    }

    BackHandler(enabled = activeViewerIndex == null && activePdfItem == null && editingSecretNote == null) {
        if (isTransferBusy) return@BackHandler
        when {
            selectedIds.isNotEmpty() -> selectedIds.clear()
            currentTab == 4 -> currentTab = 0
            currentTab == 3 && showSecretTrash -> showSecretTrash = false
            currentTab in 0..2 && currentSubFolder != "General" -> currentSubFolder = "General"
            searchQuery.isNotEmpty() -> searchQuery = ""
            else -> {
                VaultThumbnailCache.clear()
                SecurityCrypto.lockVaultSession(context)
                onExitVault()
            }
        }
    }

// Background import is deliberately independent from this Compose screen's lifecycle.
    val safImportLauncher = rememberLauncherForActivityResult(SafOpenMultipleDocumentsContract()) { uris: List<Uri> ->
        onPickerStateChange(false)
        if (uris.isNotEmpty()) {
            val targetType = when (currentTab) {
                0 -> VaultMediaType.PHOTO
                1 -> VaultMediaType.VIDEO
                else -> VaultMediaType.DOCUMENT
            }
            val targetFolder = currentSubFolder
            isPreparingTransfer = true
            preparingOperation = "IMPORT"
            preparingTotalCount = uris.size
            scope.launch {
                try {
                    val persistableUris = withContext(Dispatchers.IO) {
                        uris.filter { uri ->
                            try {
                                context.contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                )
                                true
                            } catch (_: Exception) {
                                try {
                                    context.contentResolver.takePersistableUriPermission(
                                        uri,
                                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    )
                                    true
                                } catch (_: Exception) {
                                    false
                                }
                            }
                        }
                    }
                    if (persistableUris.isEmpty()) {
                        Toast.makeText(
                            context,
                            AppLanguage.text(context, "The selected provider did not grant background file access. No files were moved.", "مصدر الملفات لم يمنح صلاحية الوصول في الخلفية. لم يتم نقل أي ملفات."),
                            Toast.LENGTH_LONG
                        ).show()
                        return@launch
                    }
                    if (!SecurityCrypto.isVaultSessionUnlocked() || SecurityCrypto.getActiveVaultMode() != vaultMode) {
                        withContext(Dispatchers.IO) {
                            persistableUris.forEach { VaultTransferManager.releaseImportUriPermission(context, it) }
                        }
                        return@launch
                    }
                    preparingTotalCount = persistableUris.size
                    val started = VaultTransferManager.startImport(context, persistableUris, targetType, targetFolder)
                    if (!started) {
                        withContext(Dispatchers.IO) {
                            persistableUris.forEach { VaultTransferManager.releaseImportUriPermission(context, it) }
                        }
                        Toast.makeText(
                            context,
                            AppLanguage.text(context, "Could not start background import. Originals were kept.", "تعذّر بدء الاستيراد في الخلفية. تم الاحتفاظ بالملفات الأصلية."),
                            Toast.LENGTH_LONG
                        ).show()
                    } else if (persistableUris.size < uris.size) {
                        Toast.makeText(
                            context,
                            AppLanguage.text(context, "Some selected files could not receive persistent access and were skipped.", "تعذّر منح صلاحية دائمة لبعض الملفات المحددة، لذلك تم تخطيها."),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } finally {
                    isPreparingTransfer = false
                    preparingOperation = null
                    preparingTotalCount = 0
                }
            }
        }
    }

    // Background export continues independently after the vault UI is locked.
    val safRestoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
        onPickerStateChange(false)
        val itemsToRestore = pendingRestoreItems
        pendingRestoreItems = emptyList()
        if (treeUri != null && itemsToRestore.isNotEmpty()) {
            val grantFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            isPreparingTransfer = true
            preparingOperation = "EXPORT"
            preparingTotalCount = itemsToRestore.size
            scope.launch {
                try {
                    val persisted = withContext(Dispatchers.IO) {
                        try {
                            context.contentResolver.takePersistableUriPermission(treeUri, grantFlags)
                            true
                        } catch (_: Exception) {
                            false
                        }
                    }
                    if (!persisted) {
                        Toast.makeText(
                            context,
                            AppLanguage.text(context, "The destination did not grant persistent access. Files remain in the vault.", "المجلد المحدد لم يمنح صلاحية دائمة. الملفات ما زالت داخل الخزنة."),
                            Toast.LENGTH_LONG
                        ).show()
                        return@launch
                    }
                    if (!SecurityCrypto.isVaultSessionUnlocked() || SecurityCrypto.getActiveVaultMode() != vaultMode) {
                        return@launch
                    }
                    val started = VaultTransferManager.startExport(context, itemsToRestore, treeUri)
                    if (!started) {
                        Toast.makeText(
                            context,
                            AppLanguage.text(context, "Could not start background export. Files remain in the vault.", "تعذّر بدء الإخراج في الخلفية. الملفات ما زالت داخل الخزنة."),
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        withContext(Dispatchers.IO) {
                            val previousUri = restoreLocationPrefs.getString(restoreTreeUriKey, null)
                            val otherModeUri = restoreLocationPrefs.getString(otherRestoreTreeUriKey, null)
                            restoreLocationPrefs.edit().putString(restoreTreeUriKey, treeUri.toString()).apply()
                            if (!previousUri.isNullOrBlank() && previousUri != treeUri.toString() && previousUri != otherModeUri) {
                                runCatching {
                                    context.contentResolver.releasePersistableUriPermission(Uri.parse(previousUri), grantFlags)
                                }
                            }
                        }
                    }
                } finally {
                    isPreparingTransfer = false
                    preparingOperation = null
                    preparingTotalCount = 0
                }
            }
        }
    }

    fun launchImportPicker(mimeTypes: Array<String>) {
        if (isTransferBusy) {
            onPickerStateChange(false)
            return
        }
        onPickerStateChange(true)
        runCatching { safImportLauncher.launch(mimeTypes) }.onFailure {
            onPickerStateChange(false)
            Toast.makeText(context, AppLanguage.text(context, "Could not open file picker.", "تعذّر فتح منتقي الملفات."), Toast.LENGTH_SHORT).show()
        }
    }

    fun launchRestorePicker() {
        if (isTransferBusy) {
            onPickerStateChange(false)
            pendingRestoreItems = emptyList()
            return
        }
        val savedUri = restoreLocationPrefs.getString(restoreTreeUriKey, null)
        val initialUri = savedUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        runCatching { safRestoreLauncher.launch(initialUri) }.onFailure {
            onPickerStateChange(false)
            pendingRestoreItems = emptyList()
            Toast.makeText(context, AppLanguage.text(context, "Could not open destination folder picker.", "تعذّر فتح منتقي مجلد الاستعادة."), Toast.LENGTH_SHORT).show()
        }
    }

    val currentMediaType = when (currentTab) { 0 -> VaultMediaType.PHOTO; 1 -> VaultMediaType.VIDEO; else -> VaultMediaType.DOCUMENT }
    fun foldersForMediaType(type: VaultMediaType): List<String> =
        (listOf("General") + (if (currentTab in 0..2 && type == currentMediaType) savedSubFolders else emptyList()) +
            vaultFiles.filter { !it.isTrashed && it.mediaType == type }.map { it.subFolder }).filter { it.isNotBlank() }.distinct()
    fun renameVaultItem(item: VaultFileItem, newName: String, onUpdated: ((VaultFileItem) -> Unit)? = null) {
        scope.launch {
            val saved = saveVaultFilesMutation { list -> list.map { if (it.id == item.id) it.copy(originalName = newName) else it } }
            val updated = vaultFiles.firstOrNull { it.id == item.id }
            if (saved && updated != null) { onUpdated?.invoke(updated); Toast.makeText(context, AppLanguage.text(context, "File renamed ✅", "تمت إعادة تسمية الملف ✅"), Toast.LENGTH_SHORT).show() }
            else Toast.makeText(context, AppLanguage.text(context, "Could not rename file.", "تعذّرت إعادة تسمية الملف."), Toast.LENGTH_LONG).show()
        }
    }
    fun toggleVaultAlbumCover(item: VaultFileItem) {
        scope.launch {
            val saved = saveVaultFilesMutation { list -> list.map {
                when { it.id == item.id -> it.copy(isAlbumCover = !item.isAlbumCover)
                    !item.isTrashed && it.mediaType == item.mediaType && it.subFolder == item.subFolder -> it.copy(isAlbumCover = false)
                    else -> it }
            } }
            Toast.makeText(context, if (saved) AppLanguage.text(context, "Album cover updated.", "تم تحديث غلاف الألبوم.") else AppLanguage.text(context, "Could not update album cover.", "تعذّر تحديث غلاف الألبوم."), Toast.LENGTH_SHORT).show()
        }
    }
    fun moveVaultItemToFolder(item: VaultFileItem, targetFolder: String, onUpdated: ((VaultFileItem) -> Unit)? = null) {
        scope.launch {
            val saved = saveVaultFilesMutation { list ->
                list.map {
                    if (it.id == item.id) it.copy(subFolder = targetFolder, isAlbumCover = if (targetFolder == it.subFolder) it.isAlbumCover else false)
                    else it
                }
            }
            val updated = vaultFiles.firstOrNull { it.id == item.id }
            if (saved && updated != null) { onUpdated?.invoke(updated); Toast.makeText(context, AppLanguage.text(context, "File moved to folder.", "تم نقل الملف إلى المجلد."), Toast.LENGTH_SHORT).show() }
            else Toast.makeText(context, AppLanguage.text(context, "Could not move file.", "تعذّر نقل الملف."), Toast.LENGTH_LONG).show()
        }
    }
    fun moveVaultItemToTrash(item: VaultFileItem, onCompleted: (() -> Unit)? = null) {
        scope.launch {
            val saved = saveVaultFilesMutation { list -> list.map { if (it.id == item.id) it.copy(isTrashed = true, trashedAt = System.currentTimeMillis(), isAlbumCover = false) else it } }
            if (saved) { onCompleted?.invoke(); Toast.makeText(context, AppLanguage.text(context, "Moved to Trash (30 days)", "نُقل إلى المحذوفات (30 يومًا)"), Toast.LENGTH_SHORT).show() }
            else Toast.makeText(context, AppLanguage.text(context, "Could not move file to Trash.", "تعذّر نقل الملف إلى المحذوفات."), Toast.LENGTH_LONG).show()
        }
    }
    fun restoreVaultItemFromTrash(item: VaultFileItem, onUpdated: ((VaultFileItem) -> Unit)? = null) {
        scope.launch {
            val saved = saveVaultFilesMutation { list -> list.map { if (it.id == item.id) it.copy(isTrashed = false, trashedAt = null, isAlbumCover = false) else it } }
            val updated = vaultFiles.firstOrNull { it.id == item.id }
            if (saved && updated != null) { onUpdated?.invoke(updated); Toast.makeText(context, AppLanguage.text(context, "File restored to vault.", "تمت استعادة الملف إلى الخزنة."), Toast.LENGTH_SHORT).show() }
            else Toast.makeText(context, AppLanguage.text(context, "Could not restore file.", "تعذّرت استعادة الملف."), Toast.LENGTH_LONG).show()
        }
    }
    fun permanentlyDeleteVaultItem(item: VaultFileItem, onCompleted: (() -> Unit)? = null) {
        scope.launch {
            val saved = saveVaultFilesMutation { list -> list.filterNot { it.id == item.id } }
            if (!saved) { Toast.makeText(context, AppLanguage.text(context, "Could not delete file.", "تعذّر حذف الملف."), Toast.LENGTH_LONG).show(); return@launch }
            VaultThumbnailCache.evictItem(item.id)
            val deleted = withContext(Dispatchers.IO) { deleteSafeVaultBlob(context, item.encryptedFileName, vaultMode) }
            if (!deleted) {
                CrashReportManager.recordEvent(context, "Vault permanent-delete cleanup failed for 1 item")
                Toast.makeText(context, AppLanguage.text(context, "File was removed from the vault index but could not be physically deleted.", "تمت إزالة الملف من فهرس الخزنة، لكن تعذّر حذفه فعليًا."), Toast.LENGTH_LONG).show()
            } else Toast.makeText(context, AppLanguage.text(context, "File permanently deleted.", "تم حذف الملف نهائيًا."), Toast.LENGTH_SHORT).show()
            onCompleted?.invoke()
        }
    }
    fun startRestoreItemToDevice(item: VaultFileItem) {
        pendingRestoreItems = listOf(item)
        onPickerStateChange(true)
        launchRestorePicker()
    }

    fileBeingRenamed?.let { target ->
        VaultRenameFileDialog(item = target, onDismiss = { fileBeingRenamed = null }, onRename = { newName ->
            renameVaultItem(target, newName)
            selectedIds.clear()
            fileBeingRenamed = null
        })
    }

    editingSecretNote?.let { secretNote ->
        key(secretNote.id) {
            NoteEditorScreen(
                activity = activity,
                printContext = printContext,
                note = secretNote,
                onSave = { saved ->
                    val finalNote = saved.copy(isSecret = true)
                    val ok = saveSecretNotesMutation { latest -> latest.toMutableList().apply { val index = indexOfFirst { it.id == saved.id }; if (index >= 0) this[index] = finalNote else add(0, finalNote) } }
                    if (!ok) throw IllegalStateException("Private note save failed")
                },
                onMoveToTrash = if (secretNotes.any { it.id == secretNote.id }) { { moveSecretNoteToTrash(secretNote) { editingSecretNote = null } } } else null,
                onBack = { editingSecretNote = null },
                isPrivateNote = true,
                discardIfEmpty = secretNote.id !in secretNotes.map { it.id },
                onPickerStateChange = onPickerStateChange
            )
        }
        return
    }

    activePdfItem?.let { pdfItem ->
        InAppPdfViewer(
            item = pdfItem, dateFormatter = dateFormatter, subFolders = foldersForMediaType(pdfItem.mediaType),
            onRenameItem = { item, name -> renameVaultItem(item, name) { activePdfItem = it } },
            onMoveItemToFolder = { item, folder -> moveVaultItemToFolder(item, folder) { activePdfItem = it } },
            onRestoreItemToDevice = { startRestoreItemToDevice(it) },
            onMoveItemToTrash = { item -> moveVaultItemToTrash(item) { activePdfItem = null } },
            onRestoreItemFromTrash = { item -> restoreVaultItemFromTrash(item) { activePdfItem = it } },
            onPermanentDeleteItem = { item -> permanentlyDeleteVaultItem(item) { activePdfItem = null } },
            onClose = { SecurityCrypto.clearDecryptedTempCache(context); activePdfItem = null }
        )
        return
    }

    // Keep swipe navigation inside the currently selected media type and folder.
    // The trash viewer intentionally contains both photos and videos.
    val allVaultMediaList = remember(vaultFiles, currentTab, currentSubFolder, searchQuery, sortOption) {
        val base = if (currentTab == 4) {
            vaultFiles.filter {
                it.isTrashed &&
                    (it.mediaType == VaultMediaType.PHOTO || it.mediaType == VaultMediaType.VIDEO)
            }
        } else {
            vaultFiles.filter {
                !it.isTrashed &&
                    it.mediaType == currentMediaType &&
                    it.subFolder == currentSubFolder
            }
        }
        val searched = if (searchQuery.isBlank()) base else base.filter { it.originalName.contains(searchQuery, ignoreCase = true) }
        when (sortOption) {
            SortOption.DATE_DESC -> searched.sortedByDescending { it.addedAt }
            SortOption.NAME_ASC -> searched.sortedBy { it.originalName.lowercase(Locale.ROOT) }
            SortOption.SIZE_DESC -> searched.sortedByDescending { it.sizeBytes }
        }
    }

    val filteredFiles = remember(vaultFiles, currentTab, currentSubFolder, searchQuery, sortOption) {
        val base = if (currentTab == 4) vaultFiles.filter { it.isTrashed }
        else vaultFiles.filter { !it.isTrashed && it.mediaType == currentMediaType && it.subFolder == currentSubFolder }
        val searched = if (searchQuery.isBlank()) base else base.filter { it.originalName.contains(searchQuery, ignoreCase = true) }
        when (sortOption) {
            SortOption.DATE_DESC -> searched.sortedByDescending { it.addedAt }
            SortOption.NAME_ASC -> searched.sortedBy { it.originalName.lowercase(Locale.ROOT) }
            SortOption.SIZE_DESC -> searched.sortedByDescending { it.sizeBytes }
        }
    }

    LaunchedEffect(activeViewerIndex, allVaultMediaList.isEmpty()) {
        if (activeViewerIndex != null && allVaultMediaList.isEmpty()) {
            activeViewerIndex = null
        }
    }

    activeViewerIndex?.let { startIndex ->
        if (allVaultMediaList.isNotEmpty()) {
            InAppMediaPagerViewer(
                items = allVaultMediaList,
                initialIndex = startIndex.coerceIn(0, allVaultMediaList.lastIndex),
                dateFormatter = dateFormatter,
                subFolders = foldersForMediaType(currentMediaType),
                onRenameItem = { item, name -> renameVaultItem(item, name) },
                onToggleAlbumCover = { toggleVaultAlbumCover(it) },
                onMoveItemToFolder = { item, folder -> moveVaultItemToFolder(item, folder) },
                onRestoreItemToDevice = { startRestoreItemToDevice(it) },
                onMoveItemToTrash = { moveVaultItemToTrash(it) },
                onRestoreItemFromTrash = { restoreVaultItemFromTrash(it) },
                onPermanentDeleteItem = { permanentlyDeleteVaultItem(it) },
                onClose = {
                    SecurityCrypto.clearDecryptedTempCache(context)
                    activeViewerIndex = null
                }
            )
            return
        }
    }

    val subFolders = remember(vaultFiles, currentMediaType, savedSubFolders) {
        val set = linkedSetOf(savedSubFolders.firstOrNull() ?: "General")
        set.addAll(savedSubFolders)
        vaultFiles.filter { !it.isTrashed && it.mediaType == currentMediaType }.forEach { set.add(it.subFolder) }
        set.toList()
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = AmoledPalette.Canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) { data -> Snackbar(data, containerColor = AmoledPalette.CardElevated, contentColor = AmoledPalette.TextPrimary, actionColor = AmoledPalette.Accent, shape = RoundedCornerShape(16.dp)) } },
        topBar = {
            Column {
                TopAppBar(
                    modifier = Modifier.statusBarsPadding(),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (selectedIds.isNotEmpty()) AmoledPalette.AccentMuted else AmoledPalette.Chrome,
                        titleContentColor = AmoledPalette.TextPrimary
                    ),
                    navigationIcon = {
                        if (selectedIds.isNotEmpty()) {
                            AmoledCircleIconButton(onClick = { selectedIds.clear() }, modifier = Modifier.padding(start = 8.dp), size = 38.dp) {
                                Icon(Icons.Default.Close, contentDescription = AppLanguage.text(context, "Clear selection", "إلغاء التحديد"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                            }
                        }
                    },
                    title = {
                        val headerTitle = when {
                            selectedIds.isNotEmpty() -> AppLanguage.text(context, "${selectedIds.size} selected", "تم تحديد ${selectedIds.size}")
                            currentTab == 4 -> AppLanguage.text(context, "Vault Trash (30d)", "محذوفات الخزنة (30 يومًا)")
                            currentTab == 3 && showSecretTrash -> AppLanguage.text(context, "Hidden Notes Trash", "محذوفات الملاحظات المخفية")
                            else -> AppLanguage.text(context, "Private Vault 🔒", "الخزنة الخاصة 🔒")
                        }
                        Text(
                            headerTitle,
                            color = if (selectedIds.isNotEmpty()) AmoledPalette.Accent else if (currentTab == 4 || (currentTab == 3 && showSecretTrash)) AmoledPalette.Danger else AmoledPalette.Accent,
                            fontWeight = if (selectedIds.isNotEmpty()) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        if (selectedIds.isNotEmpty()) {
                            Row(modifier = Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (selectedIds.size == 1) {
                                AmoledCircleIconButton(onClick = { fileBeingRenamed = vaultFiles.firstOrNull { it.id == selectedIds.first() } }, size = 36.dp) {
                                    Icon(Icons.Default.DriveFileRenameOutline, contentDescription = AppLanguage.text(context, "Rename file", "إعادة تسمية الملف"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(19.dp))
                                }
                            }
                            if (filteredFiles.isNotEmpty()) {
                                val allVisibleSelected = filteredFiles.all { it.id in selectedIds }
                                AmoledCircleIconButton(onClick = {
                                    if (allVisibleSelected) {
                                        selectedIds.removeAll(filteredFiles.map { it.id }.toSet())
                                    } else {
                                        filteredFiles.forEach { item ->
                                            if (item.id !in selectedIds) selectedIds.add(item.id)
                                        }
                                    }
                                }, size = 36.dp) {
                                    Icon(Icons.Default.SelectAll, contentDescription = if (allVisibleSelected) AppLanguage.text(context, "Deselect all visible", "إلغاء تحديد الكل") else AppLanguage.text(context, "Select all visible", "تحديد الكل"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(19.dp))
                                }
                            }
                            if (currentTab == 4) {
                                AmoledCircleIconButton(onClick = {
                                    val selectedSnapshot = selectedIds.toSet()
                                    scope.launch {
                                        val saved = saveVaultFilesMutation { latest -> latest.map { if (it.id in selectedSnapshot) it.copy(isTrashed = false, trashedAt = null, isAlbumCover = false) else it } }
                                        if (saved) {
                                            selectedIds.clear()
                                            Toast.makeText(context, AppLanguage.text(context, "Restored to vault ✅", "تمت الاستعادة إلى الخزنة ✅"), Toast.LENGTH_SHORT).show()
                                        } else Toast.makeText(context, AppLanguage.text(context, "Could not restore files to vault.", "تعذّرت استعادة الملفات إلى الخزنة."), Toast.LENGTH_LONG).show()
                                    }
                                }, size = 36.dp) {
                                    Icon(Icons.Default.Restore, contentDescription = AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"), tint = AmoledPalette.Accent, modifier = Modifier.size(19.dp))
                                }
                            } else {
                                AmoledCircleIconButton(onClick = { showMoveFolderDialog = true }, size = 36.dp) {
                                    Icon(Icons.Default.DriveFileMove, contentDescription = AppLanguage.text(context, "Move to folder", "نقل إلى مجلد"), tint = AmoledPalette.PinAmber, modifier = Modifier.size(19.dp))
                                }
                            }
                            AmoledCircleIconButton(onClick = {
                                pendingRestoreItems = vaultFiles.filter { it.id in selectedIds }
                                onPickerStateChange(true)
                                launchRestorePicker()
                            }, size = 36.dp) {
                                Icon(Icons.Default.Unarchive, contentDescription = AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"), tint = AmoledPalette.Accent, modifier = Modifier.size(19.dp))
                            }
                            AmoledCircleIconButton(onClick = {
                                if (currentTab == 4) {
                                    pendingPermanentDeleteFiles = vaultFiles.filter { it.id in selectedIds }
                                } else {
                                    val selectedSnapshot = selectedIds.toSet()
                                    scope.launch {
                                        val saved = saveVaultFilesMutation { latest -> latest.map { if (it.id in selectedSnapshot) it.copy(isTrashed = true, trashedAt = System.currentTimeMillis(), isAlbumCover = false) else it } }
                                        if (saved) { selectedIds.clear() }
                                        else Toast.makeText(context, AppLanguage.text(context, "Could not update vault.", "تعذّر تحديث الخزنة."), Toast.LENGTH_LONG).show()
                                    }
                                }
                            }, size = 36.dp, containerColor = AmoledPalette.DangerMuted, borderColor = AmoledPalette.Danger.copy(alpha = 0.45f)) {
                                Icon(
                                    if (currentTab == 4) Icons.Default.DeleteForever else Icons.Default.Delete,
                                    contentDescription = if (currentTab == 4) AppLanguage.text(context, "Delete permanently", "حذف نهائي") else AppLanguage.text(context, "Move to trash", "نقل إلى سلة المحذوفات"),
                                    tint = AmoledPalette.Danger,
                                    modifier = Modifier.size(19.dp))
                            }
                            }
                        } else {
                            Row(modifier = Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (currentTab in 0..2 || currentTab == 4) {
                                AmoledCircleIconButton(onClick = { isGridView = !isGridView; vaultViewPrefs.edit().putBoolean(gridViewPrefKey, isGridView).apply() }, size = 38.dp) {
                                    Icon(if (isGridView) Icons.Default.ViewList else Icons.Default.GridView,
                                        contentDescription = if (isGridView) AppLanguage.text(context, "List view", "عرض القائمة") else AppLanguage.text(context, "Grid view", "عرض الشبكة"),
                                        tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
Box {
                                AmoledCircleIconButton(onClick = { showVaultOverflowMenu = true }, size = 38.dp) {
                                    Icon(Icons.Default.MoreVert, contentDescription = AppLanguage.text(context, "More options", "المزيد"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                                }
                                MaterialTheme(shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(16.dp))) {
                                    DropdownMenu(
                                        expanded = showVaultOverflowMenu,
                                        onDismissRequest = { showVaultOverflowMenu = false },
                                        modifier = Modifier.background(AmoledPalette.Card).border(1.dp, AmoledPalette.Border, RoundedCornerShape(16.dp))
                                    ) {
                                        if ((currentTab in 0..2 || currentTab == 4) && filteredFiles.isNotEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text(AppLanguage.text(context, "Select all", "تحديد الكل")) },
                                                leadingIcon = { Icon(Icons.Default.SelectAll, null, tint = AmoledPalette.Accent) },
                                                onClick = { selectedIds.addAll(filteredFiles.map { it.id }); showVaultOverflowMenu = false }
                                            )
                                        }
                                        val sortLabel = when (sortOption) {
                                            SortOption.DATE_DESC -> AppLanguage.text(context, "Date Added", "تاريخ الإضافة")
                                            SortOption.NAME_ASC -> AppLanguage.text(context, "Name", "الاسم")
                                            SortOption.SIZE_DESC -> AppLanguage.text(context, "Size", "الحجم")
                                        }
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Sort by: $sortLabel", "الترتيب حسب: $sortLabel")) },
                                            leadingIcon = { Icon(Icons.Default.Sort, null, tint = AmoledPalette.TextSecondary) },
                                            onClick = {
                                                sortOption = when (sortOption) {
                                                    SortOption.DATE_DESC -> SortOption.NAME_ASC
                                                    SortOption.NAME_ASC -> SortOption.SIZE_DESC
                                                    SortOption.SIZE_DESC -> SortOption.DATE_DESC
                                                }
                                                val label = when (sortOption) {
                                                    SortOption.DATE_DESC -> AppLanguage.text(context, "Date Added", "تاريخ الإضافة")
                                                    SortOption.NAME_ASC -> AppLanguage.text(context, "Name", "الاسم")
                                                    SortOption.SIZE_DESC -> AppLanguage.text(context, "Size", "الحجم")
                                                }
                                                Toast.makeText(context, AppLanguage.text(context, "Sorted by: $label", "الترتيب حسب: $label"), Toast.LENGTH_SHORT).show()
                                                showVaultOverflowMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (currentTab == 3) {
                                                        AppLanguage.text(context, if (showSecretTrash) "Back to Hidden Notes" else "Hidden Notes Trash", if (showSecretTrash) "العودة إلى الملاحظات المخفية" else "سلة الملاحظات المخفية")
                                                    } else {
                                                        AppLanguage.text(context, if (currentTab == 4) "Back to Vault" else "Vault Trash", if (currentTab == 4) "العودة إلى الخزنة" else "سلة الخزنة")
                                                    }
                                                )
                                            },
                                            leadingIcon = { Icon(Icons.Default.AutoDelete, null, tint = AmoledPalette.TextSecondary) },
                                            onClick = {
                                                if (currentTab == 3) showSecretTrash = !showSecretTrash
                                                else currentTab = if (currentTab == 4) 0 else 4
                                                showVaultOverflowMenu = false
                                            }
                                        )
                                        if (currentTab == 4 || (currentTab == 3 && showSecretTrash)) {
                                            DropdownMenuItem(
                                                text = { Text(AppLanguage.text(context, "Empty Trash", "إفراغ السلة"), color = AmoledPalette.Danger) },
                                                leadingIcon = { Icon(Icons.Default.DeleteForever, null, tint = AmoledPalette.Danger) },
                                                onClick = { showEmptyTrashDialog = true; showVaultOverflowMenu = false }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Vault settings", "إعدادات الخزنة"), color = AmoledPalette.TextPrimary) },
                                            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null, tint = AmoledPalette.Accent) },
                                            onClick = { showVaultOverflowMenu = false; showVaultSettingsDialog = true }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(AppLanguage.text(context, "Change passcode", "تغيير رمز المرور"), color = AmoledPalette.TextPrimary) },
                                            leadingIcon = { Icon(Icons.Default.VpnKey, contentDescription = null, tint = AmoledPalette.Accent) },
                                            onClick = { showVaultOverflowMenu = false; showChangePasscodeDialog = true }
                                        )
                                        if (!isDecoyMode) {
                                            HorizontalDivider(color = AmoledPalette.Border, thickness = 1.dp)
                                            DropdownMenuItem(
                                                text = { Text(AppLanguage.text(context, "Diagnostics", "التشخيص"), color = AmoledPalette.TextSecondary) },
                                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = AmoledPalette.TextSecondary) },
                                                onClick = { showVaultOverflowMenu = false; showDiagnosticsDialog = true }
                                            )
                                        }
                                    }
                                }
                            }
                            AmoledCircleIconButton(
                                onClick = { VaultThumbnailCache.clear(); SecurityCrypto.lockVaultSession(context); onExitVault() },
                                size = 38.dp,
                                containerColor = AmoledPalette.DangerMuted,
                                borderColor = AmoledPalette.Danger.copy(alpha = 0.45f)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = AppLanguage.text(context, "Lock vault", "قفل الخزنة"), tint = AmoledPalette.Danger, modifier = Modifier.size(20.dp))
                            }
                            }
                        }
                    }
                )
                HorizontalDivider(
                    color = if (selectedIds.isNotEmpty()) AmoledPalette.Accent.copy(alpha = 0.35f) else AmoledPalette.Border,
                    thickness = 1.dp
                )
            }
        },
        bottomBar = {
            AmoledVaultBottomDock(
                currentTab = currentTab,
                onSelectTab = { currentTab = it },
                context = context
            )
        },
        floatingActionButton = {
            if (currentTab in 0..3 && !(currentTab == 3 && showSecretTrash) && !isLoadingVault && !hasVaultReadError && !isTransferBusy) {
                FloatingActionButton(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = AmoledPalette.Accent,
                    contentColor = AmoledPalette.OnAccent,
                    onClick = {
                        when (currentTab) {
                            0 -> launchImportPicker(arrayOf("image/*"))
                            1 -> launchImportPicker(arrayOf("video/*"))
                            2 -> launchImportPicker(arrayOf("application/pdf", "text/plain"))
                            3 -> editingSecretNote = NoteItem(
                                isSecret = true,
                                textDirection = if (currentLanguage == AppLanguage.ARABIC) "rtl" else "ltr"
                            )
                        }
                    }
                ) { Icon(Icons.Default.Add, contentDescription = AppLanguage.text(context, "Add to vault", "إضافة إلى الخزنة")) }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                if (isLoadingVault && vaultFiles.isEmpty() && secretNotes.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AmoledPalette.Accent) }
                } else {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    placeholder = { Text(AppLanguage.text(context, "Search inside vault...", "ابحث داخل الخزنة..."), color = AmoledPalette.TextSecondary) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = AmoledPalette.TextSecondary) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = AppLanguage.text(context, "Clear", "مسح"), tint = AmoledPalette.TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrect = false),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AmoledPalette.Accent,
                        unfocusedBorderColor = AmoledPalette.Border,
                        focusedContainerColor = AmoledPalette.CardElevated,
                        unfocusedContainerColor = AmoledPalette.CardElevated,
                        focusedTextColor = AmoledPalette.TextPrimary,
                        unfocusedTextColor = AmoledPalette.TextPrimary
                    )
                )
                Spacer(Modifier.height(10.dp))

                if (hasVaultReadError) Card(Modifier.fillMaxWidth().padding(vertical = 8.dp), shape = AmoledCardShape, border = BorderStroke(1.dp, AmoledPalette.Danger.copy(alpha = 0.45f)), colors = CardDefaults.cardColors(containerColor = AmoledPalette.DangerMuted)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, null, tint = AmoledPalette.Danger); Spacer(Modifier.width(8.dp))
                        Text(AppLanguage.text(context, "Part of the vault storage could not be read safely. Some changes may be unavailable to protect your existing data.", "تعذّرت قراءة جزء من مساحة تخزين الخزنة بأمان. قد تتعذّر بعض التغييرات لحماية بياناتك الحالية."), color = AmoledPalette.TextPrimary, modifier = Modifier.weight(1f), fontSize = 13.sp)
                        TextButton(onClick = { if (SecurityCrypto.isVaultSessionUnlocked()) scope.launch { reloadVaultData(currentMediaType) } }) { Text(AppLanguage.text(context, "Retry", "إعادة المحاولة"), color = AmoledPalette.Accent) }
                    }
                }

                if ((currentTab == 4 && filteredFiles.isNotEmpty()) ||
                    (currentTab == 3 && showSecretTrash && secretNotes.any { it.isTrashed })
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(AmoledPalette.DangerMuted, RoundedCornerShape(16.dp))
                            .border(1.dp, AmoledPalette.Danger.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                AppLanguage.text(context, "Trash retention", "مدة الاحتفاظ"),
                                color = AmoledPalette.Danger,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                AppLanguage.text(context, "Items are automatically removed after 30 days.", "تُحذف العناصر تلقائيًا بعد 30 يومًا."),
                                color = AmoledPalette.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        TextButton(onClick = { showEmptyTrashDialog = true }) {
                            Text(
                                AppLanguage.text(context, "Empty Trash", "إفراغ السلة"),
                                color = AmoledPalette.Danger,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // شريط الألبومات والمجلدات الفرعية مع عرض غلاف الألبوم الحقيقي
                if (currentTab in 0..2) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        items(subFolders, key = { it }) { folder ->
                            val isSelected = folder == currentSubFolder
                            val coverItem = if (currentTab == 0) {
                                vaultFiles.firstOrNull { !it.isTrashed && it.mediaType == VaultMediaType.PHOTO && it.subFolder == folder && it.isAlbumCover }
                                    ?: vaultFiles.firstOrNull { !it.isTrashed && it.mediaType == VaultMediaType.PHOTO && it.subFolder == folder }
                            } else null
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = isSelected,
                                    shape = RoundedCornerShape(50),
                                    onClick = {
                                        currentSubFolder = folder
                                        selectedIds.clear()
                                    },
                                    label = { Text(displayFolderName(context, folder)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = AmoledPalette.Card,
                                        labelColor = AmoledPalette.TextSecondary,
                                        selectedContainerColor = AmoledPalette.AccentMuted,
                                        selectedLabelColor = AmoledPalette.Accent,
                                        iconColor = AmoledPalette.TextSecondary,
                                        selectedLeadingIconColor = AmoledPalette.Accent
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = AmoledPalette.Border,
                                        selectedBorderColor = AmoledPalette.Accent.copy(alpha = 0.5f)
                                    ),
                                    leadingIcon = {
                                        if (coverItem != null) {
                                            VaultFolderCoverIcon(item = coverItem)
                                        } else {
                                            Icon(Icons.Default.Folder, null, tint = if (isSelected) AmoledPalette.Accent else AmoledPalette.TextSecondary)
                                        }
                                    }
                                )
                                if (isSelected && folder != "General") {
                                    AmoledCircleIconButton(onClick = { if (!isLoadingVault && !hasVaultReadError && !isFolderMutating) { folderBeingRenamed = folder; showRenameFolderDialog = true } }, size = 32.dp, containerColor = AmoledPalette.AccentMuted, borderColor = AmoledPalette.Accent.copy(alpha = 0.45f)) {
                                        Icon(Icons.Default.Edit, contentDescription = AppLanguage.text(context, "Rename folder", "إعادة تسمية المجلد"), tint = AmoledPalette.Accent, modifier = Modifier.size(16.dp))
                                    }
                                    AmoledCircleIconButton(onClick = {
                                        val targetMediaType = currentMediaType
                                        if (!isLoadingVault && !hasVaultReadError && !isFolderMutating) {
                                            val hasActiveFiles = vaultFiles.any { !it.isTrashed && it.mediaType == targetMediaType && it.subFolder == folder }
                                            if (hasActiveFiles) {
                                                Toast.makeText(context, AppLanguage.text(context, "Move or delete active files in '${displayFolderName(context, folder)}' first.", "انقل الملفات النشطة في '${displayFolderName(context, folder)}' أو احذفها أولًا."), Toast.LENGTH_SHORT).show()
                                            } else {
                                                val foldersSnapshot = savedSubFolders.toList()
                                                isFolderMutating = true
                                                scope.launch {
                                                    try {
                                                        val filesSaved = saveVaultFilesMutation { latest -> latest.map { if (it.isTrashed && it.mediaType == targetMediaType && it.subFolder == folder) it.copy(subFolder = "General") else it } }
                                                        if (!filesSaved) {
                                                            Toast.makeText(context, AppLanguage.text(context, "Could not update files before deleting the folder.", "تعذّر تحديث الملفات قبل حذف المجلد."), Toast.LENGTH_LONG).show()
                                                            return@launch
                                                        }
                                                        val updatedFolders = foldersSnapshot.filterNot { it.equals(folder, ignoreCase = true) }
                                                        val saved = withContext(Dispatchers.IO) { StorageRepository.saveVaultFolders(context, targetMediaType, updatedFolders, vaultMode) }
                                                        if (saved) {
                                                            if (currentTab in 0..2 && currentMediaType == targetMediaType) {
                                                                savedSubFolders = updatedFolders.toMutableList()
                                                                currentSubFolder = "General"
                                                            }
                                                        } else Toast.makeText(context, AppLanguage.text(context, "Could not delete folder.", "تعذّر حذف المجلد."), Toast.LENGTH_LONG).show()
                                                    } finally {
                                                        isFolderMutating = false
                                                    }
                                                }
                                            }
                                        }
                                    }, size = 32.dp, containerColor = AmoledPalette.DangerMuted, borderColor = AmoledPalette.Danger.copy(alpha = 0.45f)) {
                                        Icon(Icons.Default.Close, contentDescription = AppLanguage.text(context, "Delete folder", "حذف المجلد"), tint = AmoledPalette.Danger, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        item {
                            Row(modifier = Modifier.height(32.dp).clip(RoundedCornerShape(50)).background(AmoledPalette.AccentMuted).border(1.dp, AmoledPalette.Accent.copy(alpha = 0.45f), RoundedCornerShape(50)).clickable(enabled = !isLoadingVault && !hasVaultReadError && !isFolderMutating, role = Role.Button, onClick = { showNewFolderDialog = true }).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Default.CreateNewFolder, contentDescription = AppLanguage.text(context, "New album / subfolder", "ألبوم / مجلد فرعي جديد"), tint = AmoledPalette.Accent, modifier = Modifier.size(16.dp))
                                Text(AppLanguage.text(context, "New", "جديد"), color = AmoledPalette.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                // قسم النوتس السرية المشفرة (Hidden Notes)
                if (currentTab == 3) {
                    val displayedSecretNotes = remember(secretNotes, showSecretTrash, searchQuery, sortOption) {
                        val filtered = secretNotes.filter {
                            it.isTrashed == showSecretTrash &&
                                (searchQuery.isBlank() || it.title.contains(searchQuery, true) || it.plainTextPreview.contains(searchQuery, true))
                        }
                        val comparator = when (sortOption) {
                            SortOption.DATE_DESC -> compareByDescending<NoteItem> { it.isPinned }.thenByDescending { it.updatedAt }
                            SortOption.NAME_ASC -> compareByDescending<NoteItem> { it.isPinned }.thenBy { it.title.lowercase(Locale.ROOT) }
                            SortOption.SIZE_DESC -> compareByDescending<NoteItem> { it.isPinned }.thenByDescending { it.htmlContent.length }
                        }
                        filtered.sortedWith(comparator)
                    }

                    if (displayedSecretNotes.isEmpty()) {
                        AmoledVaultEmptyState(
                            icon = when {
                                searchQuery.isNotBlank() -> Icons.Default.SearchOff
                                showSecretTrash -> Icons.Default.DeleteOutline
                                else -> Icons.Default.NoteAdd
                            },
                            message = when {
                                searchQuery.isNotBlank() -> AppLanguage.text(context, "No matching hidden notes found.", "لم يتم العثور على ملاحظات مخفية مطابقة.")
                                showSecretTrash -> AppLanguage.text(context, "Hidden notes trash is empty", "سلة محذوفات الملاحظات المخفية فارغة")
                                else -> AppLanguage.text(context, "No hidden notes yet. Tap + to create one.", "لا توجد ملاحظات مخفية بعد. اضغط + لإنشاء واحدة.")
                            }
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(displayedSecretNotes, key = { it.id }) { note ->
                                Card(
                                    shape = AmoledCardShape,
                                    border = BorderStroke(1.dp, AmoledPalette.Border),
                                    colors = CardDefaults.cardColors(containerColor = AmoledPalette.Card),
                                    modifier = Modifier.fillMaxWidth().clip(AmoledCardShape)
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(
                                            Modifier.weight(1f).combinedClickable(
                                                onClick = { if (!showSecretTrash) editingSecretNote = note },
                                                onLongClick = {
                                                    if (showSecretTrash) {
                                                        scope.launch {
                                                            val saved = saveSecretNotesMutation { latest -> latest.map { if (it.id == note.id) it.copy(isTrashed = false, trashedAt = null) else it } }
                                                            if (saved) Toast.makeText(context, AppLanguage.text(context, "Hidden note restored.", "تمت استعادة الملاحظة المخفية."), Toast.LENGTH_SHORT).show()
                                                            else Toast.makeText(context, AppLanguage.text(context, "Could not restore hidden note.", "تعذّرت استعادة الملاحظة المخفية."), Toast.LENGTH_LONG).show()
                                                        }
                                                    } else moveSecretNoteToTrash(note)
                                                }
                                            )
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    note.title.ifBlank { AppLanguage.text(context, "Untitled", "بلا عنوان") },
                                                    color = AmoledPalette.TextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 16.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (note.isPinned && !showSecretTrash) {
                                                    Row(
                                                        modifier = Modifier.clip(RoundedCornerShape(50))
                                                            .background(AmoledPalette.PinAmber.copy(alpha = 0.12f))
                                                            .padding(horizontal = 9.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Default.PushPin, AppLanguage.text(context, "Pinned", "مثبّتة"), tint = AmoledPalette.PinAmber, modifier = Modifier.size(13.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(AppLanguage.text(context, "Pinned", "مثبّتة"), color = AmoledPalette.PinAmber, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            val cardPreview = remember(note.id, note.updatedAt, note.plainTextPreview) {
                                                buildNoteCardPreview(note.plainTextPreview)
                                            }
                                            Text(
                                                cardPreview.ifBlank { AppLanguage.text(context, "Empty note...", "ملاحظة فارغة...") },
                                                color = AmoledPalette.TextSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                fontSize = 14.sp
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                val daysLeft = daysRemainingInTrash(note.trashedAt)
                                                val formattedDate = remember(note.updatedAt, currentLanguage) {
                                                    dateFormatter.format(Date(note.updatedAt))
                                                }
                                                Text(
                                                    formattedDate + if (showSecretTrash) AppLanguage.text(context, " • ${daysLeft}d left", " • متبقي $daysLeft يوم") else "",
                                                    color = AmoledPalette.TextSecondary,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (showSecretTrash) {
                                                    Spacer(Modifier.width(8.dp))
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Row(
                                                            modifier = Modifier.clip(RoundedCornerShape(50))
                                                                .background(AmoledPalette.SuccessMuted)
                                                                .border(1.dp, AmoledPalette.Success.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                                .clickable {
                                                                    scope.launch {
                                                                        val saved = saveSecretNotesMutation { latest -> latest.map { if (it.id == note.id) it.copy(isTrashed = false, trashedAt = null) else it } }
                                                                        if (saved) Toast.makeText(context, AppLanguage.text(context, "Hidden note restored.", "تمت استعادة الملاحظة المخفية."), Toast.LENGTH_SHORT).show()
                                                                        else Toast.makeText(context, AppLanguage.text(context, "Could not restore hidden note.", "تعذّرت استعادة الملاحظة المخفية."), Toast.LENGTH_LONG).show()
                                                                    }
                                                                }
                                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(Icons.Default.Restore, null, tint = AmoledPalette.Success, modifier = Modifier.size(13.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text(AppLanguage.text(context, "Restore", "استعادة"), color = AmoledPalette.Success, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                                        }
                                                        AmoledCircleIconButton(onClick = { pendingPermanentDeleteSecretNote = note }, size = 36.dp, containerColor = AmoledPalette.DangerMuted, borderColor = AmoledPalette.Danger.copy(alpha = 0.35f)) {
                                                            Icon(Icons.Default.DeleteForever, AppLanguage.text(context, "Delete permanently", "حذف نهائي"), tint = AmoledPalette.Danger, modifier = Modifier.size(18.dp))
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
                } else {
                    // عرض الصور والفيديوهات والمستندات وسلة المهملات
                    if (filteredFiles.isEmpty()) {
                        AmoledVaultEmptyState(
                            icon = when {
                                searchQuery.isNotBlank() -> Icons.Default.SearchOff
                                currentTab == 4 -> Icons.Default.DeleteOutline
                                currentTab == 0 -> Icons.Default.PhotoLibrary
                                currentTab == 1 -> Icons.Default.VideoLibrary
                                else -> Icons.Default.Description
                            },
                            message = when {
                                searchQuery.isNotBlank() -> AppLanguage.text(context, "No matching files found.", "لم يتم العثور على ملفات مطابقة.")
                                currentTab == 4 -> AppLanguage.text(context, "Vault trash is empty", "سلة محذوفات الخزنة فارغة")
                                else -> AppLanguage.text(context, "No files in '${displayFolderName(context, currentSubFolder)}' yet.", "لا توجد ملفات في '${displayFolderName(context, currentSubFolder)}' بعد.")
                            }
                        )
                    } else {
                        if (isGridView) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 4.dp, top = 4.dp, end = 4.dp, bottom = 88.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                gridItems(filteredFiles, key = { it.id }) { item ->
                                    val isSelected = item.id in selectedIds
                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        border = androidx.compose.foundation.BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) AmoledPalette.Accent else AmoledPalette.Border),
                                        colors = CardDefaults.cardColors(containerColor = AmoledPalette.Card),
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).combinedClickable(
                                            onClick = {
                                                if (selectedIds.isNotEmpty()) {
                                                    if (isSelected) selectedIds.remove(item.id) else selectedIds.add(item.id)
                                                } else {
                                                    when (item.mediaType) {
                                                        VaultMediaType.PHOTO, VaultMediaType.VIDEO -> {
                                                            val mediaIndex = allVaultMediaList.indexOfFirst { it.id == item.id }
                                                            if (mediaIndex >= 0) activeViewerIndex = mediaIndex
                                                        }
                                                        VaultMediaType.DOCUMENT -> activePdfItem = item
                                                    }
                                                }
                                            },
                                            onLongClick = {
                                                if (isSelected) selectedIds.remove(item.id) else selectedIds.add(item.id)
                                            }
                                        )
                                    ) {
                                        Box(Modifier.fillMaxSize()) {
                                            when (item.mediaType) {
                                                VaultMediaType.PHOTO -> VaultPhotoThumbnail(item = item, modifier = Modifier.fillMaxSize(), clipShape = RectangleShape, showBorder = false)
                                                VaultMediaType.VIDEO -> VaultVideoThumbnail(item = item, modifier = Modifier.fillMaxSize(), durationAtTop = true, hideDurationBadge = isSelected, clipShape = RectangleShape, showBorder = false)
                                                VaultMediaType.DOCUMENT -> VaultDocumentThumbnail(item = item, modifier = Modifier.fillMaxSize(), clipShape = RectangleShape, showBorder = false)
                                            }
                                            if (isSelected) {
                                                Icon(Icons.Default.CheckCircle, AppLanguage.text(context, "Selected", "محدد"), tint = AmoledPalette.Accent,
                                                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(26.dp).clip(CircleShape).background(AmoledPalette.Canvas.copy(alpha = 0.78f)))
                                            }
                                            Column(
                                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                                    .background(Brush.verticalGradient(listOf(Color.Transparent, AmoledPalette.Canvas.copy(alpha = 0.88f))))
                                                     .padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 7.dp)
                                            ) {
                                                Text(item.originalName, color = AmoledPalette.TextPrimary, fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Row(
                                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                    if (item.mediaType == VaultMediaType.PHOTO && !item.isTrashed) {
                                                        AmoledCircleIconButton(onClick = {
                                                            scope.launch {
                                                                 val saved = saveVaultFilesMutation { latest -> latest.map { file -> if (file.mediaType == item.mediaType && file.subFolder == item.subFolder && !file.isTrashed) file.copy(isAlbumCover = file.id == item.id) else file } }
                                                                if (saved) { }
                                                                else Toast.makeText(context, AppLanguage.text(context, "Could not update vault.", "تعذّر تحديث الخزنة."), Toast.LENGTH_LONG).show()
                                                            }
                                                        }, size = 32.dp, containerColor = AmoledPalette.Canvas.copy(alpha = 0.78f), borderColor = AmoledPalette.Border) {
                                                            Icon(Icons.Default.Star, AppLanguage.text(context, "Album cover", "غلاف الألبوم"),
                                                                tint = if (item.isAlbumCover) AmoledPalette.PinAmber else AmoledPalette.TextPrimary,
                                                                modifier = Modifier.size(17.dp))
                                                        }
                                                    }
                                                    if (item.isTrashed) {
                                                        AmoledCircleIconButton(onClick = {
                                                            scope.launch {
                                                                 val saved = saveVaultFilesMutation { latest -> latest.map { file -> if (file.id == item.id) file.copy(isTrashed = false, trashedAt = null, isAlbumCover = false) else file } }
                                                                if (saved) { }
                                                                else Toast.makeText(context, AppLanguage.text(context, "Could not restore file.", "تعذّرت استعادة الملف."), Toast.LENGTH_LONG).show()
                                                            }
                                                        }, size = 32.dp, containerColor = AmoledPalette.Canvas.copy(alpha = 0.78f), borderColor = AmoledPalette.Border) {
                                                            Icon(Icons.Default.Restore, AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"), tint = AmoledPalette.Accent,
                                                                modifier = Modifier.size(17.dp))
                                                        }
                                                        AmoledCircleIconButton(onClick = {
                                                            pendingPermanentDeleteFiles = listOf(item)
                                                        }, size = 32.dp, containerColor = AmoledPalette.Canvas.copy(alpha = 0.78f), borderColor = AmoledPalette.Border) {
                                                            Icon(Icons.Default.DeleteForever, AppLanguage.text(context, "Delete permanently", "حذف نهائي"), tint = AmoledPalette.Danger,
                                                                modifier = Modifier.size(17.dp))
                                                        }
                                                    } else {
                                                        AmoledCircleIconButton(onClick = {
                                                            pendingRestoreItems = listOf(item)
                                                            onPickerStateChange(true)
                                                            launchRestorePicker()
                                                        }, size = 32.dp, containerColor = AmoledPalette.Canvas.copy(alpha = 0.78f), borderColor = AmoledPalette.Border) {
                                                            Icon(Icons.Default.Unarchive, AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"), tint = AmoledPalette.Accent,
                                                                modifier = Modifier.size(17.dp))
                                                        }
                                                    }
                                                }
                                        }
                                    }
                                }
                            }
                        } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredFiles, key = { it.id }) { item ->
                                val isSelected = item.id in selectedIds
                                Card(
                                    shape = AmoledCardShape,
                                    border = BorderStroke(1.dp, if (isSelected) AmoledPalette.Accent else AmoledPalette.Border),
                                    colors = CardDefaults.cardColors(containerColor = if (isSelected) AmoledPalette.AccentMuted else AmoledPalette.Card),
                                    modifier = Modifier.fillMaxWidth().clip(AmoledCardShape).combinedClickable(
                                        onClick = {
                                            if (selectedIds.isNotEmpty()) {
                                                if (isSelected) selectedIds.remove(item.id) else selectedIds.add(item.id)
                                            } else {
                                                when (item.mediaType) {
                                                    VaultMediaType.PHOTO, VaultMediaType.VIDEO -> {
                                                        val mediaIndex = allVaultMediaList.indexOfFirst { it.id == item.id }
                                                        if (mediaIndex >= 0) activeViewerIndex = mediaIndex
                                                    }
                                                    VaultMediaType.DOCUMENT -> activePdfItem = item
                                                }
                                            }
                                        },
                                        onLongClick = {
                                            if (isSelected) selectedIds.remove(item.id) else selectedIds.add(item.id)
                                        }
                                    )
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            when (item.mediaType) {
                                                VaultMediaType.PHOTO -> VaultPhotoThumbnail(item = item)
                                                VaultMediaType.VIDEO -> VaultVideoThumbnail(item = item)
                                                VaultMediaType.DOCUMENT -> VaultDocumentThumbnail(item = item)
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column {
                                                Text(item.originalName, color = AmoledPalette.TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                val formattedSize = formatVaultFileSize(item.sizeBytes)
                                                val dateStr = dateFormatter.format(Date(item.addedAt))
                                                val trashInfo = if (item.isTrashed) AppLanguage.text(context, " • ${daysRemainingInTrash(item.trashedAt)}d left", " • متبقي ${daysRemainingInTrash(item.trashedAt)} يوم") else ""
                                                Text("$formattedSize • $dateStr$trashInfo", color = AmoledPalette.TextSecondary, fontSize = 12.sp)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (item.mediaType == VaultMediaType.PHOTO && !item.isTrashed) {
                                                AmoledCircleIconButton(onClick = {
                                                    scope.launch {
                                                                 val saved = saveVaultFilesMutation { latest -> latest.map { file -> if (file.mediaType == item.mediaType && file.subFolder == item.subFolder && !file.isTrashed) file.copy(isAlbumCover = file.id == item.id) else file } }
                                                        if (saved) {
                                                            Toast.makeText(context, AppLanguage.text(context, "Album cover set 🖼️", "تم تعيين غلاف الألبوم 🖼️"), Toast.LENGTH_SHORT).show()
                                                        } else Toast.makeText(context, AppLanguage.text(context, "Could not update album cover.", "تعذّر تحديث غلاف الألبوم."), Toast.LENGTH_LONG).show()
                                                    }
                                                }, size = 34.dp, containerColor = AmoledPalette.CardElevated, borderColor = AmoledPalette.Border) {
                                                    Icon(Icons.Default.Star, AppLanguage.text(context, "Album cover", "غلاف الألبوم"), tint = if (item.isAlbumCover) AmoledPalette.PinAmber else AmoledPalette.TextSecondary, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            if (item.isTrashed) {
                                                AmoledCircleIconButton(onClick = {
                                                    scope.launch {
                                                                 val saved = saveVaultFilesMutation { latest -> latest.map { file -> if (file.id == item.id) file.copy(isTrashed = false, trashedAt = null, isAlbumCover = false) else file } }
                                                        if (saved) { }
                                                        else Toast.makeText(context, AppLanguage.text(context, "Could not restore file.", "تعذّرت استعادة الملف."), Toast.LENGTH_LONG).show()
                                                    }
                                                }, size = 34.dp, containerColor = AmoledPalette.CardElevated, borderColor = AmoledPalette.Border) { Icon(Icons.Default.Restore, AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"), tint = AmoledPalette.Accent, modifier = Modifier.size(18.dp)) }
                                                AmoledCircleIconButton(onClick = {
                                                    pendingPermanentDeleteFiles = listOf(item)
                                                }, size = 34.dp, containerColor = AmoledPalette.DangerMuted, borderColor = AmoledPalette.Danger.copy(alpha = 0.35f)) { Icon(Icons.Default.DeleteForever, AppLanguage.text(context, "Delete permanently", "حذف نهائي"), tint = AmoledPalette.Danger, modifier = Modifier.size(18.dp)) }
                                            } else {
                                                // زر إلغاء الإخفاء واسترجاع الملف للهاتف
                                                AmoledCircleIconButton(onClick = {
                                                    pendingRestoreItems = listOf(item)
                                                    onPickerStateChange(true)
                                                    launchRestorePicker()
                                                }, size = 34.dp, containerColor = AmoledPalette.CardElevated, borderColor = AmoledPalette.Border) { Icon(Icons.Default.Unarchive, AppLanguage.text(context, "Unhide / Restore to device", "إلغاء الإخفاء / استعادة إلى الجهاز"), tint = AmoledPalette.Accent, modifier = Modifier.size(18.dp)) }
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
            }
        }
    }

    if (isTransferBusy) {
        val progress = activeTransferProgress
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
            else ->
                AppLanguage.text(context, "Background transfer in progress...", "جارٍ تنفيذ عملية النقل في الخلفية...")
        }
        Box(
            modifier = Modifier.fillMaxSize().background(AmoledPalette.Canvas.copy(alpha = 0.80f)).clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}
            ),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).widthIn(max = 360.dp),
                shape = AmoledCardShape,
                border = BorderStroke(1.dp, AmoledPalette.Border),
                colors = CardDefaults.cardColors(containerColor = AmoledPalette.Card)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = AmoledPalette.Accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            headerTitle,
                            color = AmoledPalette.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                    }
                    if (progress != null && progress.total > 1) {
                        val animatedFraction by animateFloatAsState(
                            targetValue = progress.fraction,
                            label = "vault_transfer_progress"
                        )
                        LinearProgressIndicator(
                            progress = { animatedFraction },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = AmoledPalette.Accent,
                            trackColor = AmoledPalette.Border
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = AmoledPalette.Accent,
                            trackColor = AmoledPalette.Border
                        )
                    }
                    if (progress != null && progress.total > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val counterText = when {
                                progress.failed > 0 ->
                                    AppLanguage.text(
                                        context,
                                        "Processed ${progress.processed} / ${progress.total}",
                                        "تمت معالجة ${ltrIsolate("${progress.processed} / ${progress.total}")}"
                                    )
                                progress.operation == "EXPORT" ->
                                    AppLanguage.text(
                                        context,
                                        "Restored ${progress.completed} / ${progress.total}",
                                        "تم إخراج ${ltrIsolate("${progress.completed} / ${progress.total}")}"
                                    )
                                else ->
                                    AppLanguage.text(
                                        context,
                                        "Moved ${progress.completed} / ${progress.total}",
                                        "تم نقل ${ltrIsolate("${progress.completed} / ${progress.total}")}"
                                    )
                            }
                            Text(
                                counterText,
                                color = AmoledPalette.Accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            if (progress.total > 1) {
                                Text(
                                    ltrIsolate("${progress.percent}%"),
                                    color = AmoledPalette.TextSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        val statusText = when {
                            progress.processed >= progress.total ->
                                AppLanguage.text(context, "Finalizing...", "جارٍ إنهاء العملية...")
                            progress.total == 1 && progress.operation == "EXPORT" ->
                                AppLanguage.text(context, "Extracting file (1 / 1)...", "جارٍ استخراج الملف الآن (${ltrIsolate("1 / 1")})...")
                            progress.total == 1 ->
                                AppLanguage.text(context, "Moving file (1 / 1)...", "جارٍ نقل الملف الآن (${ltrIsolate("1 / 1")})...")
                            progress.operation == "EXPORT" ->
                                AppLanguage.text(
                                    context,
                                    "Restoring file ${progress.currentItemNumber} of ${progress.total}...",
                                    "جارٍ إخراج الملف رقم ${progress.currentItemNumber} من ${progress.total}..."
                                )
                            else ->
                                AppLanguage.text(
                                    context,
                                    "Moving file ${progress.currentItemNumber} of ${progress.total}...",
                                    "جارٍ نقل الملف رقم ${progress.currentItemNumber} من ${progress.total}..."
                                )
                        }
                        Text(
                            statusText,
                            color = AmoledPalette.TextSecondary,
                            fontSize = 12.sp
                        )
                        if (progress.failed > 0) {
                            Text(
                                AppLanguage.text(
                                    context,
                                    "${progress.failed} file(s) could not be transferred",
                                    "تعذّر إتمام ${progress.failed} ملفات حتى الآن"
                                ),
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

    if (pendingPermanentDeleteFiles.isNotEmpty()) {
        val files = pendingPermanentDeleteFiles
        AlertDialog(
            onDismissRequest = { pendingPermanentDeleteFiles = emptyList() },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = { Text(AppLanguage.text(context, "Delete permanently?", "حذف نهائي؟"), color = AmoledPalette.TextPrimary) },
            text = { Text(if (files.size == 1) AppLanguage.text(context, "Permanently delete '${files.first().originalName}'? This cannot be undone.", "هل تريد حذف '${files.first().originalName}' نهائيًا؟ لا يمكن التراجع عن هذا الإجراء.") else AppLanguage.text(context, "Permanently delete ${files.size} file(s)? This cannot be undone.", "هل تريد حذف ${files.size} ملفًا نهائيًا؟ لا يمكن التراجع عن هذا الإجراء."), color = AmoledPalette.TextSecondary) },
            confirmButton = {
                Button(onClick = {
                    val targets = pendingPermanentDeleteFiles
                    pendingPermanentDeleteFiles = emptyList()
                    scope.launch {
                        val targetIds = targets.map { it.id }.toSet()
                        val saved = saveVaultFilesMutation { latest -> latest.filterNot { it.id in targetIds } }
                        if (saved) {
                            selectedIds.removeAll(targetIds)
                            targetIds.forEach { VaultThumbnailCache.evictItem(it) }
                            val failures = withContext(Dispatchers.IO) { targets.count { !deleteSafeVaultBlob(context, it.encryptedFileName, vaultMode) } }
                            if (failures > 0) {
                                CrashReportManager.recordEvent(context, "Vault permanent-delete cleanup failed for $failures item(s)")
                                Toast.makeText(context, AppLanguage.text(context, "$failures file(s) were removed from the vault index but could not be physically deleted.", "تمت إزالة $failures ملفًا من فهرس الخزنة، لكن تعذّر حذفها فعليًا."), Toast.LENGTH_LONG).show()
                            } else Toast.makeText(context, AppLanguage.text(context, "File(s) permanently deleted.", "تم حذف الملفات نهائيًا."), Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(context, AppLanguage.text(context, "Could not delete file(s).", "تعذّر حذف الملفات."), Toast.LENGTH_LONG).show()
                    }
                }, shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Danger, contentColor = AmoledPalette.OnAccent)) {
                    Text(AppLanguage.text(context, "Delete permanently", "حذف نهائي"))
                }
            },
            dismissButton = { TextButton(onClick = { pendingPermanentDeleteFiles = emptyList() }) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) } }
        )
    }

    if (pendingPermanentDeleteSecretNote != null) {
        AlertDialog(
            onDismissRequest = { pendingPermanentDeleteSecretNote = null },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = { Text(AppLanguage.text(context, "Delete private note permanently?", "حذف الملاحظة الخاصة نهائيًا؟"), color = AmoledPalette.TextPrimary) },
            text = { Text(AppLanguage.text(context, "This private note will be permanently deleted and cannot be recovered.", "سيتم حذف هذه الملاحظة الخاصة نهائيًا ولن يمكن استعادتها."), color = AmoledPalette.TextSecondary) },
            confirmButton = {
                Button(onClick = {
                    val target = pendingPermanentDeleteSecretNote!!
                    pendingPermanentDeleteSecretNote = null
                    scope.launch {
                        val saved = saveSecretNotesMutation { latest -> latest.filterNot { it.id == target.id } }
                        if (saved) { Toast.makeText(context, AppLanguage.text(context, "Private note permanently deleted.", "تم حذف الملاحظة الخاصة نهائيًا."), Toast.LENGTH_SHORT).show() }
                        else Toast.makeText(context, AppLanguage.text(context, "Could not delete hidden note.", "تعذّر حذف الملاحظة المخفية."), Toast.LENGTH_LONG).show()
                    }
                }, shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Danger, contentColor = AmoledPalette.OnAccent)) {
                    Text(AppLanguage.text(context, "Delete permanently", "حذف نهائي"))
                }
            },
            dismissButton = { TextButton(onClick = { pendingPermanentDeleteSecretNote = null }) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) } }
        )
    }

    if (showChangePasscodeDialog) {
        AlertDialog(
            onDismissRequest = { if (!isUpdatingPasscode) resetChangePasscodeDialog() },
            shape = AmoledDialogShape, containerColor = AmoledPalette.Card, tonalElevation = 0.dp,
            title = { Text(AppLanguage.text(context, "Change passcode", "تغيير رمز المرور"), color = AmoledPalette.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = currentPass, onValueChange = { currentPass = it },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true,
                        label = { Text(AppLanguage.text(context, "Current passcode", "رمز المرور الحالي")) },
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { newPassFocus.requestFocus() }),
                        trailingIcon = {
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = AppLanguage.text(context, "Toggle passcode visibility", "إظهار أو إخفاء رمز المرور"),
                                    tint = AmoledPalette.TextSecondary)
                            }
                        },
                        colors = amoledOutlinedTextFieldColors()
                    )
                    OutlinedTextField(
                        value = newPass, onValueChange = { newPass = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(newPassFocus), shape = RoundedCornerShape(14.dp), singleLine = true,
                        label = { Text(AppLanguage.text(context, "New passcode", "رمز المرور الجديد")) },
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { confirmPassFocus.requestFocus() }),
                        colors = amoledOutlinedTextFieldColors()
                    )
                    OutlinedTextField(
                        value = confirmPass, onValueChange = { confirmPass = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(confirmPassFocus), shape = RoundedCornerShape(14.dp), singleLine = true,
                        label = { Text(AppLanguage.text(context, "Confirm new passcode", "تأكيد رمز المرور الجديد")) },
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); submitPasscodeChange() }),
                        colors = amoledOutlinedTextFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { submitPasscodeChange() },
                    enabled = !isUpdatingPasscode, shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent, disabledContainerColor = AmoledPalette.AccentMuted, disabledContentColor = AmoledPalette.Accent)
                ) {
                    if (isUpdatingPasscode) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AmoledPalette.Accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(AppLanguage.text(context, "Update", "تحديث"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!isUpdatingPasscode) resetChangePasscodeDialog() }, enabled = !isUpdatingPasscode) {
                    Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
                }
            }
        )
    }

    if (!isDecoyMode && showDiagnosticsDialog) {
        LaunchedEffect(showDiagnosticsDialog) {
            isDiagnosticsLoading = true
            val report = withContext(Dispatchers.IO) {
                CrashReportManager.consumePendingReportNotice(context)
                Triple(CrashReportManager.getLatestReportText(context),
                    CrashReportManager.getLatestReportFileName(context),
                    CrashReportManager.getStorageLocationDescription())
            }
            diagnosticReportText = report.first
            diagnosticReportFileName = report.second
            diagnosticStorageLocation = report.third
            isDiagnosticsLoading = false
        }
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            shape = AmoledDialogShape, containerColor = AmoledPalette.Card, tonalElevation = 0.dp,
            title = { Text(AppLanguage.text(context, "Diagnostics", "التشخيص"), color = AmoledPalette.TextPrimary) },
            text = {
                when {
                    isDiagnosticsLoading -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AmoledPalette.Accent, modifier = Modifier.size(24.dp))
                    }
                    diagnosticReportText.isNotBlank() -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(diagnosticReportFileName, color = AmoledPalette.TextMuted, fontSize = 11.sp)
                        Text(diagnosticStorageLocation, color = AmoledPalette.TextMuted, fontSize = 11.sp)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            SelectionContainer {
                                Box(Modifier.fillMaxWidth().heightIn(max = 300.dp).clip(RoundedCornerShape(12.dp))
                                    .background(AmoledPalette.CardElevated).border(1.dp, AmoledPalette.Border, RoundedCornerShape(12.dp))
                                    .verticalScroll(rememberScrollState()).padding(10.dp)) {
                                    Text(diagnosticReportText, color = AmoledPalette.TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                    else -> Text(AppLanguage.text(context, "No diagnostic reports recorded yet.", "لا توجد تقارير تشخيص مسجّلة بعد."),
                        color = AmoledPalette.TextSecondary)
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isDiagnosticsLoading && diagnosticReportText.isNotBlank()) {
                    Button(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        if (clipboard != null) {
                            clipboard.setPrimaryClip(ClipData.newPlainText("Diagnostics", diagnosticReportText))
                            Toast.makeText(context, AppLanguage.text(context, "Diagnostic report copied.", "تم نسخ تقرير التشخيص."), Toast.LENGTH_SHORT).show()
                        }
                    }, shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)) {
                        Text(AppLanguage.text(context, "Copy", "نسخ"), fontWeight = FontWeight.Bold)
                    }
                }
                if (!isDiagnosticsLoading && diagnosticReportText.isNotBlank()) TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { CrashReportManager.clearReports(context) }; diagnosticReportText = ""; diagnosticReportFileName = ""; Toast.makeText(context, AppLanguage.text(context, "Diagnostic reports cleared.", "تم مسح تقارير التشخيص."), Toast.LENGTH_SHORT).show() } }) { Text(AppLanguage.text(context, "Clear", "مسح"), color = AmoledPalette.Danger) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiagnosticsDialog = false }) {
                    Text(AppLanguage.text(context, "Close", "إغلاق"), color = AmoledPalette.TextSecondary)
                }
            }
        )
    }

    if (showRenameFolderDialog) {
        var renamedFolder by remember(folderBeingRenamed) { mutableStateOf(folderBeingRenamed) }
        AlertDialog(
            onDismissRequest = { if (!isFolderMutating) showRenameFolderDialog = false },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = { Text(AppLanguage.text(context, "Rename folder", "إعادة تسمية المجلد"), color = AmoledPalette.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renamedFolder,
                    onValueChange = { renamedFolder = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true,
                    placeholder = { Text(AppLanguage.text(context, "New folder name...", "اسم المجلد الجديد...")) },
                    colors = amoledOutlinedTextFieldColors()
                )
            },
            confirmButton = {
                Button(
                    enabled = !isFolderMutating,
                    onClick = {
                    if (isLoadingVault || hasVaultReadError || isFolderMutating) return@Button
                    val targetMediaType = currentMediaType
                    val oldFolderName = folderBeingRenamed
                    val newName = renamedFolder.trim()
                    if (oldFolderName == "General") {
                        Toast.makeText(context, AppLanguage.text(context, "The General folder cannot be renamed.", "لا يمكن إعادة تسمية المجلد العام."), Toast.LENGTH_SHORT).show()
                    } else if (isReservedGeneralFolderName(newName)) {
                        Toast.makeText(context, AppLanguage.text(context, "This folder name is reserved.", "اسم هذا المجلد محجوز."), Toast.LENGTH_SHORT).show()
                    } else if (newName.isBlank() || newName.length > 40 || newName.any { it == '/' || it == '\\' }) {
                        Toast.makeText(context, AppLanguage.text(context, "Folder name is invalid (1–40 characters).", "اسم المجلد غير صالح (من 1 إلى 40 حرفًا)."), Toast.LENGTH_SHORT).show()
                    } else if (newName.equals(oldFolderName, ignoreCase = true)) {
                        showRenameFolderDialog = false
                    } else if (subFolders.any { it.equals(newName, ignoreCase = true) }) {
                        Toast.makeText(context, AppLanguage.text(context, "A folder with this name already exists.", "يوجد مجلد بهذا الاسم بالفعل."), Toast.LENGTH_SHORT).show()
                    } else {
                        val foldersSnapshot = savedSubFolders.toList()
                        val updatedFolders = foldersSnapshot.map { if (it == oldFolderName) newName else it }
                        isFolderMutating = true
                        scope.launch {
                            try {
                                val foldersSaved = withContext(Dispatchers.IO) { StorageRepository.saveVaultFolders(context, targetMediaType, updatedFolders, vaultMode) }
                                if (foldersSaved) {
                                    val filesSaved = saveVaultFilesMutation { latest -> latest.map { if (it.mediaType == targetMediaType && it.subFolder == oldFolderName) it.copy(subFolder = newName) else it } }
                                    if (filesSaved) {
                                        if (currentTab in 0..2 && currentMediaType == targetMediaType) { savedSubFolders = updatedFolders.toMutableList(); if (currentSubFolder == oldFolderName) currentSubFolder = newName }
                                        Toast.makeText(context, AppLanguage.text(context, "Folder renamed.", "تمت إعادة تسمية المجلد."), Toast.LENGTH_SHORT).show()
                                        showRenameFolderDialog = false
                                    } else {
                                        val rollbackOk = withContext(Dispatchers.IO) { StorageRepository.saveVaultFolders(context, targetMediaType, foldersSnapshot, vaultMode) }
                                        Toast.makeText(context, if (rollbackOk) AppLanguage.text(context, "Could not rename folder. Files were kept unchanged.", "تعذّرت إعادة تسمية المجلد. لم يتم تغيير الملفات.") else AppLanguage.text(context, "Folder list could not be fully rolled back. Your files remain in their original folder.", "تعذّر التراجع عن قائمة المجلدات بالكامل. ما زالت ملفاتك في مجلدها الأصلي."), Toast.LENGTH_LONG).show()
                                    }
                                } else Toast.makeText(context, AppLanguage.text(context, "Could not rename folder safely.", "تعذّرت إعادة تسمية المجلد بأمان."), Toast.LENGTH_LONG).show()
                            } finally {
                                isFolderMutating = false
                            }
                        }
                    }
                },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
                ) { Text(AppLanguage.text(context, "Rename", "إعادة تسمية"), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(enabled = !isFolderMutating, onClick = { showRenameFolderDialog = false }) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) }
            }
        )
    }

    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isFolderMutating) showNewFolderDialog = false },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = { Text(AppLanguage.text(context, "Create Subfolder / Album", "إنشاء مجلد فرعي / ألبوم"), color = AmoledPalette.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text(AppLanguage.text(context, "Folder or album name...", "اسم المجلد أو الألبوم...")) },
                    singleLine = true,
                    colors = amoledOutlinedTextFieldColors()
                )
            },
            confirmButton = {
                Button(
                    enabled = !isFolderMutating,
                    onClick = {
                    if (isLoadingVault || hasVaultReadError || isFolderMutating) return@Button
                    val targetMediaType = currentMediaType
                    val name = folderName.trim()
                    if (isReservedGeneralFolderName(name)) {
                        Toast.makeText(context, AppLanguage.text(context, "This folder name is reserved.", "اسم هذا المجلد محجوز."), Toast.LENGTH_SHORT).show()
                    } else if (name.isNotBlank() && name.length <= 40 && name.none { it == '/' || it == '\\' }) {
                        if (subFolders.any { it.equals(name, ignoreCase = true) }) {
                            Toast.makeText(context, AppLanguage.text(context, "A folder with this name already exists.", "يوجد مجلد بهذا الاسم بالفعل."), Toast.LENGTH_SHORT).show()
                        } else {
                            val updatedFolders = (savedSubFolders.toList() + name).distinct()
                            isFolderMutating = true
                            scope.launch {
                                try {
                                    val saved = withContext(Dispatchers.IO) { StorageRepository.saveVaultFolders(context, targetMediaType, updatedFolders, vaultMode) }
                                    if (saved) { if (currentTab in 0..2 && currentMediaType == targetMediaType) { savedSubFolders = updatedFolders.toMutableList(); currentSubFolder = name }; showNewFolderDialog = false }
                                    else Toast.makeText(context, AppLanguage.text(context, "Could not save folder.", "تعذّر حفظ المجلد."), Toast.LENGTH_LONG).show()
                                } finally {
                                    isFolderMutating = false
                                }
                            }
                        }
                    } else Toast.makeText(context, AppLanguage.text(context, "Folder name is invalid (1–40 characters).", "اسم المجلد غير صالح (من 1 إلى 40 حرفًا)."), Toast.LENGTH_SHORT).show()
                },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
                ) { Text(AppLanguage.text(context, "Create", "إنشاء"), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(enabled = !isFolderMutating, onClick = { showNewFolderDialog = false }) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) }
            }
        )
    }

    if (showMoveFolderDialog) {
        AlertDialog(
            onDismissRequest = { showMoveFolderDialog = false },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = { Text(AppLanguage.text(context, "Move ${selectedIds.size} file(s) to folder", "نقل ${selectedIds.size} ملفًا إلى مجلد"), color = AmoledPalette.TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    subFolders.forEach { targetFolder ->
                        TextButton(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AmoledPalette.CardElevated),
                            onClick = {
                                val selectedSnapshot = selectedIds.toSet()
                                scope.launch {
                                    val saved = saveVaultFilesMutation { latest -> latest.map { if (it.id in selectedSnapshot) it.copy(subFolder = targetFolder, isAlbumCover = false) else it } }
                                    if (saved) {
                                        selectedIds.clear()
                                        currentSubFolder = targetFolder
                                        Toast.makeText(context, AppLanguage.text(context, "Moved to '${displayFolderName(context, targetFolder)}'", "تم النقل إلى '${displayFolderName(context, targetFolder)}'"), Toast.LENGTH_SHORT).show()
                                    } else Toast.makeText(context, AppLanguage.text(context, "Could not move files to folder.", "تعذّر نقل الملفات إلى المجلد."), Toast.LENGTH_LONG).show()
                                }
                                showMoveFolderDialog = false
                            }
                        ) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = AmoledPalette.Accent)
                            Spacer(Modifier.width(8.dp))
                            Text(displayFolderName(context, targetFolder), color = AmoledPalette.TextPrimary, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoveFolderDialog = false }) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) }
            }
        )
    }

    if (showVaultSettingsDialog) {
        VaultSettingsDialog(
            activity = activity,
            vaultFiles = vaultFiles,
            secretNotes = secretNotes,
            isDecoyMode = isDecoyMode,
            isDecoyConfigured = isDecoyConfigured,
            onOpenSetupDecoy = { showVaultSettingsDialog = false; showSetDecoyDialog = true },
            onOpenDisableDecoy = { showVaultSettingsDialog = false; showDisableDecoyDialog = true },
            onDismiss = { showVaultSettingsDialog = false }
        )
    }

    if (!isDecoyMode && showSetDecoyDialog) {
        SetDecoyPasscodeDialog(
            isUpdatingExisting = isDecoyConfigured,
            onDismiss = { showSetDecoyDialog = false },
            onSaved = { isDecoyConfigured = SecurityCrypto.isDecoyPasscodeConfigured(context); showSetDecoyDialog = false }
        )
    }
    if (!isDecoyMode && showDisableDecoyDialog) {
        DisableDecoyVaultDialog(
            onDismiss = { showDisableDecoyDialog = false },
            onDisabled = { isDecoyConfigured = SecurityCrypto.isDecoyPasscodeConfigured(context); showDisableDecoyDialog = false }
        )
    }
    if (showEmptyTrashDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = { Text(AppLanguage.text(context, "Empty Trash Permanently?", "إفراغ سلة المحذوفات نهائيًا؟"), color = AmoledPalette.TextPrimary) },
            text = { Text(AppLanguage.text(context, "All items in this trash view will be permanently erased.", "سيتم حذف جميع العناصر في سلة المحذوفات هذه نهائيًا."), color = AmoledPalette.TextSecondary) },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Danger, contentColor = AmoledPalette.OnAccent),
                    onClick = {
                        if (currentTab == 3 && showSecretTrash) {
                            scope.launch {
                                val saved = saveSecretNotesMutation { latest -> latest.filterNot { it.isTrashed } }
                                if (saved) { Toast.makeText(context, AppLanguage.text(context, "Private notes trash emptied.", "تم إفراغ محذوفات الملاحظات الخاصة."), Toast.LENGTH_SHORT).show() }
                                else Toast.makeText(context, AppLanguage.text(context, "Could not empty private notes trash. Your notes were kept.", "تعذّر إفراغ محذوفات الملاحظات الخاصة. تم الاحتفاظ بملاحظاتك."), Toast.LENGTH_LONG).show()
                            }
                        } else if (currentTab == 4) {
                            scope.launch {
                                var removedTrashedFiles = emptyList<VaultFileItem>()
                                val saved = saveVaultFilesMutation { latest ->
                                    removedTrashedFiles = latest.filter { it.isTrashed }
                                    latest.filterNot { it.isTrashed }
                                }
                                if (saved) {
                                    val removedIds = removedTrashedFiles.map { it.id }.toSet()
                                    selectedIds.removeAll(removedIds)
                                    removedIds.forEach { VaultThumbnailCache.evictItem(it) }
                                    val cleanupFailures = withContext(Dispatchers.IO) { removedTrashedFiles.count { !deleteSafeVaultBlob(context, it.encryptedFileName, vaultMode) } }
                                    if (cleanupFailures == 0) Toast.makeText(context, AppLanguage.text(context, "Vault trash emptied.", "تم إفراغ محذوفات الخزنة."), Toast.LENGTH_SHORT).show()
                                    else {
                                        CrashReportManager.recordEvent(context, "Vault trash cleanup failed for $cleanupFailures item(s)")
                                        Toast.makeText(context, AppLanguage.text(context, "Trash emptied, but $cleanupFailures stored file(s) could not be physically removed.", "تم إفراغ سلة المحذوفات، لكن تعذّر حذف $cleanupFailures ملفًا مخزنًا فعليًا."), Toast.LENGTH_LONG).show()
                                    }
                                } else Toast.makeText(context, AppLanguage.text(context, "Could not empty vault trash. Your files were kept.", "تعذّر إفراغ محذوفات الخزنة. تم الاحتفاظ بملفاتك."), Toast.LENGTH_LONG).show()
                            }
                        }
                        showEmptyTrashDialog = false
                    }
                ) { Text(AppLanguage.text(context, "Delete All", "حذف الكل"), color = AmoledPalette.OnAccent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashDialog = false }) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) }
            }
        )
    }
}

private suspend fun decryptViewerPreview(context: Context, item: VaultFileItem): File? {
    var createdPreview: File? = null
    return try {
        withContext(Dispatchers.IO) {
            createdPreview = SecurityCrypto.decryptFileToTempCache(context, item)
            createdPreview
        }
    } catch (cancelled: CancellationException) {
        // A blocking decrypt may finish after Compose has cancelled its viewer.
        // Clean up the file produced by that abandoned operation before propagating cancellation.
        withContext(NonCancellable + Dispatchers.IO) {
            SecurityCrypto.deletePreviewIfTemporary(context, createdPreview)
        }
        throw cancelled
    }
}

private fun readTextPrefix(file: File, maxChars: Int): String {
    if (maxChars <= 0) return ""
    return file.bufferedReader(Charsets.UTF_8).use { reader ->
        val buffer = CharArray(8192)
        buildString {
            while (length < maxChars) {
                val count = reader.read(buffer, 0, minOf(buffer.size, maxChars - length))
                if (count <= 0) break
                append(buffer, 0, count)
            }
        }
    }
}

private fun daysRemainingInTrash(trashedAt: Long?): Long {
    if (trashedAt == null) return 30L
    val remainingMs = TimeUnit.DAYS.toMillis(30L) - (System.currentTimeMillis() - trashedAt)
    val dayMs = TimeUnit.DAYS.toMillis(1)
    if (remainingMs <= 0L) return 0L
    return ((remainingMs + dayMs - 1L) / dayMs).coerceIn(1L, 30L)
}

@Composable
private fun VaultFolderCoverIcon(item: VaultFileItem) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = item.id) {
        value = withContext(Dispatchers.IO) { decodeVaultSampledBitmap(context, item, 96) }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(22.dp).clip(CircleShape)
        )
    } else {
        Icon(Icons.Default.Album, null, tint = AmoledPalette.PinAmber, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun VaultPhotoThumbnail(item: VaultFileItem, modifier: Modifier = Modifier.size(104.dp), clipShape: Shape = RoundedCornerShape(12.dp), showBorder: Boolean = true) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = item.id) {
        value = withContext(Dispatchers.IO) { decodeVaultSampledBitmap(context, item, 480) }
    }
    if (bitmap != null) {
        Image(bitmap = bitmap!!.asImageBitmap(), contentDescription = item.originalName,
            contentScale = ContentScale.Crop, modifier = modifier.clip(clipShape).then(if (showBorder) Modifier.border(1.dp, AmoledPalette.Border, clipShape) else Modifier))
    } else {
        Box(modifier.clip(clipShape).then(if (showBorder) Modifier.border(1.dp, AmoledPalette.Border, clipShape) else Modifier).background(AmoledPalette.CardElevated),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Image, null, tint = AmoledPalette.Accent, modifier = Modifier.size(38.dp))
        }
    }
}

@Composable
private fun VaultVideoThumbnail(
    item: VaultFileItem,
    modifier: Modifier = Modifier.size(104.dp),
    durationAtTop: Boolean = false,
    hideDurationBadge: Boolean = false,
    clipShape: Shape = RoundedCornerShape(12.dp),
    showBorder: Boolean = true
) {
    val context = LocalContext.current
    val preview by produceState<Pair<Bitmap?, Long?>>(initialValue = null to null, key1 = item.id) {
        value = withContext(Dispatchers.IO) { decodeVaultVideoThumbnail(context, item, 480) }
    }
    val bitmap = preview.first
    val duration = preview.second
    Box(
        modifier.clip(clipShape)
            .background(AmoledPalette.CardElevated)
            .then(if (showBorder) Modifier.border(1.dp, AmoledPalette.Border, clipShape) else Modifier)
    ) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), contentDescription = item.originalName,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(
            modifier = Modifier.align(Alignment.Center).size(38.dp).clip(CircleShape)
                .background(AmoledPalette.Canvas.copy(alpha = 0.72f))
                .border(1.dp, AmoledPalette.Border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayArrow,
                contentDescription = AppLanguage.text(context, "Play video", "تشغيل الفيديو"),
                tint = AmoledPalette.TextPrimary,
                modifier = Modifier.size(22.dp))
        }
        if (!hideDurationBadge && duration != null && duration > 0L) {
            val totalSeconds = duration / 1000L
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            val durationText = if (hours > 0L) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
                else String.format(Locale.US, "%02d:%02d", minutes, seconds)
            Text(durationText, color = AmoledPalette.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(if (durationAtTop) Alignment.TopStart else Alignment.BottomEnd)
                    .padding(6.dp).clip(RoundedCornerShape(50))
                    .background(AmoledPalette.Canvas.copy(alpha = 0.78f))
                    .border(1.dp, AmoledPalette.Border, RoundedCornerShape(50))
                    .padding(horizontal = 7.dp, vertical = 2.dp))
        }
    }
}

@Composable
private fun VaultDocumentThumbnail(item: VaultFileItem, modifier: Modifier = Modifier.size(104.dp), clipShape: Shape = RoundedCornerShape(12.dp), showBorder: Boolean = true) {
    val context = LocalContext.current
    val isTextDocument = item.mimeType.startsWith("text/") || item.originalName.endsWith(".txt", ignoreCase = true)
    if (isTextDocument) {
        val snippet by produceState<String?>(initialValue = null, key1 = item.id) {
            value = withContext(Dispatchers.IO) {
                val cacheKey = "txt_${item.id}"
                VaultThumbnailCache.getTextSnippet(cacheKey)?.let { return@withContext it }
                val sessionGen = SecurityCrypto.getSessionGeneration()
                var temp: File? = null
                try {
                    temp = SecurityCrypto.decryptFileToTempCache(context, item)
                    temp?.takeIf { it.exists() }?.let { readTextPrefix(it, 220) }?.also { text ->
                        VaultThumbnailCache.putTextSnippet(cacheKey, text, sessionGen)
                    }
                } catch (_: Exception) { null } finally { SecurityCrypto.deletePreviewIfTemporary(context, temp) }
            }
        }
        Box(modifier.clip(clipShape).background(AmoledPalette.CardElevated).then(if (showBorder) Modifier.border(1.dp, AmoledPalette.Border, clipShape) else Modifier).padding(7.dp)) {
            Text(snippet?.ifBlank { AppLanguage.text(context, "Empty text file", "ملف نصي فارغ") } ?: AppLanguage.text(context, "Text document", "مستند نصي"), color = AmoledPalette.TextPrimary,
                fontSize = 9.sp, lineHeight = 12.sp, maxLines = 8, overflow = TextOverflow.Ellipsis)
        }
    } else {
        val bitmap by produceState<Bitmap?>(initialValue = null, key1 = item.id) {
            value = withContext(Dispatchers.IO) { decodeVaultPdfThumbnail(context, item, 480) }
        }
        if (bitmap != null) {
            Image(bitmap!!.asImageBitmap(), contentDescription = AppLanguage.text(context, "First page of ${item.originalName}", "الصفحة الأولى من ${item.originalName}"),
                contentScale = ContentScale.Crop, modifier = modifier.clip(clipShape).then(if (showBorder) Modifier.border(1.dp, AmoledPalette.Border, clipShape) else Modifier))
        } else {
            Box(modifier.clip(clipShape).then(if (showBorder) Modifier.border(1.dp, AmoledPalette.Border, clipShape) else Modifier).background(AmoledPalette.CardElevated),
                contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.PictureAsPdf,
                    AppLanguage.text(context, "PDF document", "ملف PDF"),
                    tint = AmoledPalette.Accent,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
    }
}
private fun decodeVaultVideoThumbnail(context: Context, item: VaultFileItem, targetSize: Int): Pair<Bitmap?, Long?> {
    val cacheKey = "video_${item.id}_$targetSize"
    VaultThumbnailCache.get(cacheKey)?.let { cached -> return cached to VaultThumbnailCache.getDuration(cacheKey) }
    val sessionGen = SecurityCrypto.getSessionGeneration()
    var decryptedFile: File? = null
    val retriever = MediaMetadataRetriever()
    return try {
        decryptedFile = SecurityCrypto.decryptFileToTempCache(context, item)
        if (decryptedFile == null || !decryptedFile.exists()) {
            null to null
        } else {
            retriever.setDataSource(decryptedFile.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()

            // Ask the decoder for a thumbnail-sized frame on Android 8.1+ instead
            // of allocating a full-resolution 4K/8K bitmap and scaling it afterward.
            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val videoWidth = if (rotation % 180 != 0) rawHeight else rawWidth
            val videoHeight = if (rotation % 180 != 0) rawWidth else rawHeight
            fun extractFrame(timeUs: Long): Bitmap? {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 &&
                    videoWidth != null && videoHeight != null &&
                    videoWidth > 0 && videoHeight > 0
                ) {
                    val scale = minOf(1f, targetSize.toFloat() / maxOf(videoWidth, videoHeight).toFloat())
                    val width = (videoWidth * scale).toInt().coerceAtLeast(1)
                    val height = (videoHeight * scale).toInt().coerceAtLeast(1)
                    val scaled = runCatching {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            width,
                            height
                        )
                    }.getOrNull()
                    if (scaled != null) return scaled
                }
                // Android 8.0 and unusual files without dimensions use the compatible path.
                return retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }

            val frame = extractFrame(1_000_000L)
                ?: extractFrame(0L)
                ?: return null to duration
            val largestDimension = maxOf(frame.width, frame.height)
            val bitmap = if (largestDimension <= targetSize) frame else {
                val scale = targetSize.toFloat() / largestDimension.toFloat()
                Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * scale).toInt().coerceAtLeast(1),
                    (frame.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== frame) frame.recycle() }
            }
            VaultThumbnailCache.put(cacheKey, bitmap, sessionGen)
            if (duration != null) VaultThumbnailCache.putDuration(cacheKey, duration, sessionGen)
            bitmap to duration
        }
    } catch (e: Exception) {
        CrashReportManager.recordEvent(context, "Vault video thumbnail decode failed", e)
        null to null
    } catch (_: OutOfMemoryError) {
        null to null
    } finally {
        try { retriever.release() } catch (_: Exception) {}
        SecurityCrypto.deletePreviewIfTemporary(context, decryptedFile)
    }
}
private fun decodeVaultPdfThumbnail(context: Context, item: VaultFileItem, targetSize: Int): Bitmap? {
    val cacheKey = "pdf_${item.id}_$targetSize"
    VaultThumbnailCache.get(cacheKey)?.let { return it }
    val sessionGen = SecurityCrypto.getSessionGeneration()
    var decryptedFile: File? = null
    var descriptor: ParcelFileDescriptor? = null
    var renderer: PdfRenderer? = null
    return try {
        decryptedFile = SecurityCrypto.decryptFileToTempCache(context, item)
        if (decryptedFile == null || !decryptedFile.exists()) null else {
            descriptor = ParcelFileDescriptor.open(decryptedFile, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(descriptor)
            if (renderer.pageCount <= 0) null else renderer.openPage(0).use { page ->
                if (page.width <= 0 || page.height <= 0) return@use null
                val scale = targetSize.toFloat() / maxOf(page.width, page.height).toFloat()
                val width = (page.width * scale).toInt().coerceAtLeast(1)
                val height = (page.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    VaultThumbnailCache.put(cacheKey, bitmap, sessionGen)
                }
            }
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    } finally {
        try { renderer?.close() } catch (_: Exception) {}
        try { descriptor?.close() } catch (_: Exception) {}
        SecurityCrypto.deletePreviewIfTemporary(context, decryptedFile)
    }
}

/**
 * Decodes a sampled image and applies its EXIF orientation for display only.
 * The encrypted/original file is never rewritten, so importing and restoring
 * images remain byte-for-byte unchanged.
 */
private fun decodeExifOrientedBitmap(file: File, targetSize: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > targetSize || bounds.outHeight / sample > targetSize) {
        sample *= 2
    }
    val decoded = BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sample }
    ) ?: return null

    return try {
        val orientation = runCatching {
            android.media.ExifInterface(file.absolutePath).getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)

        val matrix = android.graphics.Matrix()
        when (orientation) {
            android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            android.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            android.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return decoded
        }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            .also { if (it !== decoded) decoded.recycle() }
    } catch (_: Exception) {
        decoded
    }
}

private object VaultThumbnailCache {
    private val durationCache = ConcurrentHashMap<String, Long>()
    private val textSnippetCache = LruCache<String, String>(256)
    private val maxSizeKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L)
        .toInt().coerceIn(8 * 1024, 48 * 1024)
    private val cache = object : LruCache<String, Bitmap>(maxSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    private fun isSessionValid(expectedGen: Long): Boolean =
        SecurityCrypto.isVaultSessionUnlocked() && SecurityCrypto.getSessionGeneration() == expectedGen

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bitmap: Bitmap, expectedGen: Long) {
        if (!bitmap.isRecycled && isSessionValid(expectedGen)) cache.put(key, bitmap)
    }
    fun getDuration(key: String): Long? = durationCache[key]
    fun putDuration(key: String, durationMs: Long, expectedGen: Long) {
        if (isSessionValid(expectedGen)) durationCache[key] = durationMs
    }
    fun getTextSnippet(key: String): String? = textSnippetCache.get(key)
    fun putTextSnippet(key: String, snippet: String, expectedGen: Long) {
        if (isSessionValid(expectedGen)) textSnippetCache.put(key, snippet)
    }
    fun evictItem(itemId: String) {
        val marker = "_${itemId}"
        cache.snapshot().keys.filter { it.contains(marker) }.forEach { cache.remove(it) }
        durationCache.keys.filter { it.contains(marker) }.forEach { durationCache.remove(it) }
        textSnippetCache.remove("txt_$itemId")
    }
    fun clear() {
        cache.evictAll()
        durationCache.clear()
        textSnippetCache.evictAll()
    }
}


@Composable
private fun SetDecoyPasscodeDialog(isUpdatingExisting: Boolean, onDismiss: () -> Unit, onSaved: () -> Unit) {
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

    fun dismissAndClear() {
        if (saving) return
        primary = ""; decoy = ""; confirm = ""
        showPrimary = false; showDecoy = false; showConfirm = false
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = { dismissAndClear() },
        shape = AmoledDialogShape, containerColor = AmoledPalette.Card, tonalElevation = 0.dp,
        title = { Text(AppLanguage.text(context, if (isUpdatingExisting) "Change decoy passcode" else "Set up decoy vault", if (isUpdatingExisting) "تغيير رمز التمويه" else "إعداد خزنة التمويه"), color = AmoledPalette.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = primary, onValueChange = { primary = it }, modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp), singleLine = true,
                    label = { Text(AppLanguage.text(context, "Primary passcode", "رمز المرور الرئيسي")) },
                    visualTransformation = if (showPrimary) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { decoyFocus.requestFocus() }),
                    trailingIcon = { IconButton(onClick = { showPrimary = !showPrimary }) { Icon(if (showPrimary) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null, tint = AmoledPalette.TextSecondary) } },
                    colors = amoledOutlinedTextFieldColors()
                )
                OutlinedTextField(
                    value = decoy, onValueChange = { decoy = it }, modifier = Modifier.fillMaxWidth().focusRequester(decoyFocus),
                    shape = RoundedCornerShape(14.dp), singleLine = true,
                    label = { Text(AppLanguage.text(context, "Decoy passcode", "رمز خزنة التمويه")) },
                    visualTransformation = if (showDecoy) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { confirmFocus.requestFocus() }),
                    trailingIcon = { IconButton(onClick = { showDecoy = !showDecoy }) { Icon(if (showDecoy) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null, tint = AmoledPalette.TextSecondary) } },
                    colors = amoledOutlinedTextFieldColors()
                )
                OutlinedTextField(
                    value = confirm, onValueChange = { confirm = it }, modifier = Modifier.fillMaxWidth().focusRequester(confirmFocus),
                    shape = RoundedCornerShape(14.dp), singleLine = true,
                    label = { Text(AppLanguage.text(context, "Confirm decoy passcode", "تأكيد رمز التمويه")) },
                    visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    trailingIcon = { IconButton(onClick = { showConfirm = !showConfirm }) { Icon(if (showConfirm) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null, tint = AmoledPalette.TextSecondary) } },
                    colors = amoledOutlinedTextFieldColors()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanPrimary = primary.trim()
                    val cleanDecoy = decoy.trim()
                    when {
                        cleanPrimary.isBlank() || cleanDecoy.isBlank() || confirm.isBlank() ->
                            Toast.makeText(context, AppLanguage.text(context, "Please fill in all fields.", "يرجى ملء جميع الحقول."), Toast.LENGTH_SHORT).show()
                        cleanDecoy != confirm.trim() ->
                            Toast.makeText(context, AppLanguage.text(context, "Decoy passcodes do not match.", "رمزا التمويه غير متطابقين."), Toast.LENGTH_SHORT).show()
                        else -> {
                            saving = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching { SecurityCrypto.setOrUpdateDecoyPasscode(context, cleanPrimary, cleanDecoy) }.getOrDefault(PasscodeUpdateResult.FAILED)
                                }
                                saving = false
                                when (result) {
                                    PasscodeUpdateResult.SUCCESS -> {
                                        Toast.makeText(context, AppLanguage.text(context, "Decoy passcode saved ✅", "تم حفظ رمز التمويه بنجاح ✅"), Toast.LENGTH_SHORT).show()
                                        primary = ""; decoy = ""; confirm = ""
                                        onSaved()
                                    }
                                    PasscodeUpdateResult.WRONG_CURRENT ->
                                        Toast.makeText(context, AppLanguage.text(context, "Primary passcode is incorrect.", "رمز المرور الرئيسي غير صحيح."), Toast.LENGTH_LONG).show()
                                    PasscodeUpdateResult.COLLIDES_WITH_OTHER ->
                                        Toast.makeText(context, AppLanguage.text(context, "Decoy passcode must differ from the primary passcode.", "يجب أن يختلف رمز التمويه عن رمز المرور الرئيسي."), Toast.LENGTH_LONG).show()
                                    PasscodeUpdateResult.INVALID_INPUT, PasscodeUpdateResult.FAILED ->
                                        Toast.makeText(context, AppLanguage.text(context, "Could not save decoy passcode.", "تعذّر حفظ رمز التمويه."), Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                },
                enabled = !saving, shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent, disabledContainerColor = AmoledPalette.AccentMuted, disabledContentColor = AmoledPalette.Accent)
            ) {
                if (saving) { CircularProgressIndicator(Modifier.size(18.dp), color = AmoledPalette.Accent, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                Text(AppLanguage.text(context, "Save", "حفظ"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = { dismissAndClear() }, enabled = !saving) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) } }
    )
}

@Composable
private fun DisableDecoyVaultDialog(onDismiss: () -> Unit, onDisabled: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var primary by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var wipeDecoyData by remember { mutableStateOf(false) }
    var disabling by remember { mutableStateOf(false) }

    fun dismissAndClear() {
        if (disabling) return
        primary = ""; showPass = false; wipeDecoyData = false
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = { dismissAndClear() },
        shape = AmoledDialogShape, containerColor = AmoledPalette.Card, tonalElevation = 0.dp,
        title = { Text(AppLanguage.text(context, "Disable decoy vault", "تعطيل خزنة التمويه"), color = AmoledPalette.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = primary, onValueChange = { primary = it }, modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp), singleLine = true,
                    label = { Text(AppLanguage.text(context, "Primary passcode", "رمز المرور الرئيسي")) },
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    trailingIcon = { IconButton(onClick = { showPass = !showPass }) { Icon(if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null, tint = AmoledPalette.TextSecondary) } },
                    colors = amoledOutlinedTextFieldColors()
                )
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !disabling) { wipeDecoyData = !wipeDecoyData }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = wipeDecoyData, onCheckedChange = { wipeDecoyData = it }, enabled = !disabling,
                        colors = CheckboxDefaults.colors(checkedColor = AmoledPalette.Danger, checkmarkColor = AmoledPalette.OnAccent, uncheckedColor = AmoledPalette.TextSecondary)
                    )
                    Text(AppLanguage.text(context, "Also permanently erase all files and notes in the decoy vault", "مسح جميع الملفات والملاحظات المحفوظة في خزنة التمويه نهائيًا أيضًا"), color = AmoledPalette.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanPrimary = primary.trim()
                    if (cleanPrimary.isBlank()) {
                        Toast.makeText(context, AppLanguage.text(context, "Please enter the primary passcode.", "يرجى إدخال رمز المرور الرئيسي."), Toast.LENGTH_SHORT).show()
                    } else {
                        disabling = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching { SecurityCrypto.disableDecoyVault(context, cleanPrimary, wipeDecoyData) }.getOrDefault(PasscodeUpdateResult.FAILED)
                            }
                            disabling = false
                            when (result) {
                                PasscodeUpdateResult.SUCCESS -> {
                                    Toast.makeText(context, if (wipeDecoyData) AppLanguage.text(context, "Decoy vault disabled and erased ✅", "تم تعطيل خزنة التمويه ومسح بياناتها ✅") else AppLanguage.text(context, "Decoy passcode disabled ✅", "تم تعطيل رمز التمويه ✅"), Toast.LENGTH_SHORT).show()
                                    primary = ""
                                    onDisabled()
                                }
                                PasscodeUpdateResult.WRONG_CURRENT ->
                                    Toast.makeText(context, AppLanguage.text(context, "Primary passcode is incorrect.", "رمز المرور الرئيسي غير صحيح."), Toast.LENGTH_LONG).show()
                                else ->
                                    Toast.makeText(context, AppLanguage.text(context, "Unable to disable decoy vault right now.", "تعذّر تعطيل خزنة التمويه الآن."), Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                },
                enabled = !disabling, shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (wipeDecoyData) AmoledPalette.Danger else AmoledPalette.Accent,
                    contentColor = AmoledPalette.OnAccent,
                    disabledContainerColor = AmoledPalette.AccentMuted,
                    disabledContentColor = AmoledPalette.Accent
                )
            ) {
                if (disabling) { CircularProgressIndicator(Modifier.size(18.dp), color = AmoledPalette.Accent, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                Text(AppLanguage.text(context, "Disable", "تعطيل"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = { dismissAndClear() }, enabled = !disabling) { Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary) } }
    )
}

private fun deleteSafeVaultBlob(context: Context, encryptedFileName: String, mode: VaultMode = SecurityCrypto.getActiveVaultMode()): Boolean {
    val blob = StorageRepository.resolveSafeBlobFile(context, encryptedFileName, mode) ?: return false
    return !blob.exists() || blob.delete() || !blob.exists()
}

private fun decodeVaultSampledBitmap(context: Context, item: VaultFileItem, targetSize: Int): Bitmap? {
    val cacheKey = "photo_${item.id}_$targetSize"
    VaultThumbnailCache.get(cacheKey)?.let { return it }
    val sessionGen = SecurityCrypto.getSessionGeneration()
    var decryptedFile: File? = null
    return try {
        decryptedFile = SecurityCrypto.decryptFileToTempCache(context, item)
        if (decryptedFile == null || !decryptedFile.exists()) {
            null
        } else {
            decodeExifOrientedBitmap(decryptedFile, targetSize)?.also {
                VaultThumbnailCache.put(cacheKey, it, sessionGen)
            }
        }
    } catch (e: Exception) {
        CrashReportManager.recordEvent(context, "Vault photo thumbnail decode failed", e)
        null
    } catch (_: OutOfMemoryError) {
        null
    } finally {
        SecurityCrypto.deletePreviewIfTemporary(context, decryptedFile)
    }
}

// عارض الوسائط المدمج: مشغل فيديو واحد فقط، مع فك تشفير الصفحة الحالية دون الصفحات المجاورة
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InAppMediaPagerViewer(
    items: List<VaultFileItem>,
    initialIndex: Int,
    dateFormatter: SimpleDateFormat,
    subFolders: List<String>,
    onRenameItem: (VaultFileItem, String) -> Unit,
    onToggleAlbumCover: (VaultFileItem) -> Unit,
    onMoveItemToFolder: (VaultFileItem, String) -> Unit,
    onRestoreItemToDevice: (VaultFileItem) -> Unit,
    onMoveItemToTrash: (VaultFileItem) -> Unit,
    onRestoreItemFromTrash: (VaultFileItem) -> Unit,
    onPermanentDeleteItem: (VaultFileItem) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    var isFullscreenLandscape by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { items.size })
    val currentItem = items.getOrNull(pagerState.currentPage)
    var activePreview by remember { mutableStateOf<Pair<String, File>?>(null) }
    var previewFailed by remember { mutableStateOf(false) }
    var playerLoadStartedAt by remember { mutableLongStateOf(0L) }
    var photoScale by remember { mutableFloatStateOf(1f) }
    var photoOffset by remember { mutableStateOf(Offset.Zero) }
    var photoContainerSize by remember { mutableStateOf(IntSize.Zero) }
    var showViewerMenu by remember { mutableStateOf(false) }
    var showPhotoControls by remember { mutableStateOf(true) }
    var infoItem by remember { mutableStateOf<VaultFileItem?>(null) }
    var renameItem by remember { mutableStateOf<VaultFileItem?>(null) }
    var moveFolderItem by remember { mutableStateOf<VaultFileItem?>(null) }
    var permanentDeleteItem by remember { mutableStateOf<VaultFileItem?>(null) }

    // This is the only ExoPlayer instance owned by the media viewer.
    val exoPlayer = remember(context) {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()
    }
    val latestPreview = rememberUpdatedState(activePreview?.second)
    val currentItemState = rememberUpdatedState(currentItem)
    val lifecycleOwner = context as? LifecycleOwner

    fun pausePlaybackIfNeeded() {
        if (exoPlayer.playWhenReady || exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) exoPlayer.pause()
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    LaunchedEffect(currentItem?.id) {
        photoScale = 1f
        photoOffset = Offset.Zero
    }

    fun exitViewer() {
        runCatching { exoPlayer.pause(); exoPlayer.stop(); exoPlayer.clearMediaItems() }
        isFullscreenLandscape = false
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        CrashReportManager.clearViewerState(context)
        onClose()
    }

    BackHandler(onBack = { exitViewer() })
    LaunchedEffect(items.size) {
        if (items.isEmpty()) exitViewer()
    }

    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val stateName = when (playbackState) {
                    Player.STATE_IDLE -> "IDLE"
                    Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_READY -> "READY"
                    Player.STATE_ENDED -> "ENDED"
                    else -> "UNKNOWN"
                }
                val item = currentItemState.value
                CrashReportManager.recordEvent(
                    context,
                    "Video state=${stateName} page=${pagerState.currentPage} item=${item?.id?.take(8) ?: "none"} positionMs=${exoPlayer.currentPosition} playWhenReady=${exoPlayer.playWhenReady} readyAfterMs=${if (playbackState == Player.STATE_READY && playerLoadStartedAt > 0L) SystemClock.elapsedRealtime() - playerLoadStartedAt else -1}"
                )
            }

            override fun onPlayerError(error: PlaybackException) {
                previewFailed = true
                val item = currentItemState.value
                CrashReportManager.recordEvent(
                    context,
                    "Video player error page=${pagerState.currentPage} item=${item?.id?.take(8) ?: "none"} code=${error.errorCodeName} message=${error.message}",
                    error
                )
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val item = currentItemState.value
                CrashReportManager.recordEvent(
                    context,
                    "Video isPlaying=${isPlaying} page=${pagerState.currentPage} item=${item?.id?.take(8) ?: "none"} positionMs=${exoPlayer.currentPosition}"
                )
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            // Release the decoder before deleting the file it may still be reading.
            runCatching { exoPlayer.stop() }
            runCatching { exoPlayer.clearMediaItems() }
            exoPlayer.release()
            val previewToDelete = latestPreview.value
            if (previewToDelete != null) {
                Thread({
                    SecurityCrypto.deletePreviewIfTemporary(context, previewToDelete)
                }, "media-preview-cleanup").apply {
                    isDaemon = true
                    start()
                }
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            CrashReportManager.clearViewerState(context)
        }
    }


    LaunchedEffect(currentItem?.id, currentItem?.mediaType) {
        if (isFullscreenLandscape && currentItem?.mediaType != VaultMediaType.VIDEO) {
            isFullscreenLandscape = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(currentItem?.id) {
        // Detach and stop the previous media source before its decrypted file is removed.
        exoPlayer.pause()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        playerLoadStartedAt = 0L

        val previousPreview = activePreview?.second
        activePreview = null
        previewFailed = false
        if (previousPreview != null) {
            withContext(Dispatchers.IO) {
                SecurityCrypto.deletePreviewIfTemporary(context, previousPreview)
            }
        }

        if (currentItem != null) {
            val decryptStartedAt = SystemClock.elapsedRealtime()
            val preview = decryptViewerPreview(context, currentItem)
            CrashReportManager.recordEvent(
                context,
                "Preview decryption finished page=${pagerState.currentPage} mediaType=${currentItem.mediaType.name} item=${currentItem.id.take(8)} durationMs=${SystemClock.elapsedRealtime() - decryptStartedAt} success=${preview != null}"
            )

            if (preview == null && items.getOrNull(pagerState.currentPage)?.id == currentItem.id) {
                previewFailed = true
            }
            if (preview != null) {
                // LaunchedEffect is cancelled when the page changes. Never publish a stale result.
                if (items.getOrNull(pagerState.currentPage)?.id == currentItem.id) {
                    activePreview = currentItem.id to preview
                    if (currentItem.mediaType == VaultMediaType.VIDEO) {
                        playerLoadStartedAt = SystemClock.elapsedRealtime()
                        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(preview)))
                        CrashReportManager.recordEvent(
                            context,
                            "Video prepare requested page=${pagerState.currentPage} item=${currentItem.id.take(8)}"
                        )
                        val prepareCallStartedAt = SystemClock.elapsedRealtime()
                        exoPlayer.prepare()
                        CrashReportManager.recordEvent(
                            context,
                            "Video prepare() returned page=${pagerState.currentPage} item=${currentItem.id.take(8)} callDurationMs=${SystemClock.elapsedRealtime() - prepareCallStartedAt}"
                        )
                        val isResumed = lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != false
                        exoPlayer.playWhenReady = isResumed
                    }
                } else {
                    withContext(Dispatchers.IO) {
                        SecurityCrypto.deletePreviewIfTemporary(context, preview)
                    }
                }
            }
        }
    }

    LaunchedEffect(pagerState.currentPage, items.size) {
        val item = items.getOrNull(pagerState.currentPage)
        if (item != null) {
            CrashReportManager.setViewerState(
                context = context,
                page = pagerState.currentPage,
                mediaType = item.mediaType.name,
                itemId = item.id
            )
        }
    }

    val currentPreviewFile = activePreview?.takeIf { it.first == currentItem?.id }?.second

    val currentBitmap by produceState<Bitmap?>(initialValue = null, currentPreviewFile, currentItem?.id) {
        value = if (currentItem?.mediaType == VaultMediaType.PHOTO && currentPreviewFile != null) {
            withContext(Dispatchers.IO) {
                try {
                    decodeExifOrientedBitmap(currentPreviewFile, 2048)
                } catch (e: Exception) {
                    CrashReportManager.recordEvent(context, "Vault viewer photo decode failed", e)
                    null
                } catch (_: OutOfMemoryError) {
                    null
                }
            }.also { decoded ->
                if (decoded == null) previewFailed = true
            }
        } else null
    }

    Box(Modifier.fillMaxSize().background(AmoledPalette.Canvas)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = photoScale <= 1.01f
        ) { page ->
            val item = items.getOrNull(page) ?: return@HorizontalPager
            val isCurrentPage = pagerState.currentPage == page
            val pagePreviewFile = activePreview?.takeIf { it.first == item.id }?.second

            if (!isCurrentPage) {
                // Pager may compose adjacent pages, but they do not decrypt or allocate decoders.
                Box(Modifier.fillMaxSize().background(AmoledPalette.Canvas))
            } else if (pagePreviewFile == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (previewFailed) {
                        Text(
                            AppLanguage.text(context, "Unable to load this media preview. Try again or restore the file.", "تعذّر تحميل معاينة هذا الملف. حاول مرة أخرى أو استعد الملف."),
                            color = AmoledPalette.TextPrimary,
                            modifier = Modifier.padding(24.dp)
                        )
                    } else {
                        CircularProgressIndicator(color = AmoledPalette.Accent)
                    }
                }
            } else if (item.mediaType == VaultMediaType.PHOTO) {
                Box(Modifier.fillMaxSize().onSizeChanged { photoContainerSize = it }.clipToBounds(), contentAlignment = Alignment.Center) {
                    if (currentBitmap != null) {
                        Image(
                            bitmap = currentBitmap!!.asImageBitmap(),
                            contentDescription = item.originalName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                                .graphicsLayer {
                                    scaleX = photoScale
                                    scaleY = photoScale
                                    translationX = photoOffset.x
                                    translationY = photoOffset.y
                                }
                                .pointerInput(item.id) {
                                    detectTapGestures(
                                        onTap = { showPhotoControls = !showPhotoControls },
                                        onDoubleTap = {
                                            if (photoScale > 1.05f) { photoScale = 1f; photoOffset = Offset.Zero }
                                            else { photoScale = 2.5f; photoOffset = Offset.Zero }
                                        }
                                    )
                                }
                                .pointerInput(item.id) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        do {
                                            val event = awaitPointerEvent()
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()
                                            val isMultiTouch = event.changes.size > 1
                                            if (isMultiTouch || photoScale > 1.01f) {
                                                val newScale = (photoScale * zoomChange).coerceIn(1f, 5f)
                                                if (newScale <= 1.01f) {
                                                    photoScale = 1f
                                                    photoOffset = Offset.Zero
                                                } else {
                                                    val maxX = (photoContainerSize.width * (newScale - 1f)) / 2f
                                                    val maxY = (photoContainerSize.height * (newScale - 1f)) / 2f
                                                    photoScale = newScale
                                                    photoOffset = Offset(
                                                        (photoOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                                        (photoOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                                    )
                                                }
                                                if (isMultiTouch || (photoScale > 1.01f && panChange != Offset.Zero)) {
                                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                                }
                                            }
                                        } while (event.changes.any { it.pressed })
                                    }
                                }
                        )
                    } else if (previewFailed) {
                        Text(
                            AppLanguage.text(context, "Unable to decode this photo preview.", "تعذّر فك ترميز معاينة هذه الصورة."),
                            color = AmoledPalette.TextPrimary,
                            modifier = Modifier.padding(24.dp)
                        )
                    } else {
                        CircularProgressIndicator(color = AmoledPalette.Accent)
                    }
                }
            } else if (item.mediaType == VaultMediaType.VIDEO) {
                if (previewFailed) {
                    Box(
                        Modifier.fillMaxSize().background(AmoledPalette.Canvas),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            AppLanguage.text(context, "Unable to play this video. The file may be corrupted or unsupported.", "تعذّر تشغيل هذا الفيديو. قد يكون الملف تالفًا أو بترميز غير مدعوم."),
                            color = AmoledPalette.TextPrimary,
                            modifier = Modifier.padding(24.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Box(Modifier.fillMaxSize()) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = true
                                    setShowFastForwardButton(true)
                                    setShowRewindButton(true)
                                }
                            },
                            update = { playerView ->
                                if (playerView.player !== exoPlayer) playerView.player = exoPlayer
                            },
                            onRelease = { playerView ->
                                if (playerView.player === exoPlayer) playerView.player = null
                            }
                        )

                    }
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AmoledPalette.Accent)
                }
            }
        }
        val active = currentItem
        Row(
            modifier = Modifier.align(Alignment.TopEnd).displayCutoutPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (active?.mediaType == VaultMediaType.VIDEO && !previewFailed) {
                AmoledCircleIconButton(onClick = {
                    isFullscreenLandscape = !isFullscreenLandscape
                    activity?.requestedOrientation = if (isFullscreenLandscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }, size = 42.dp, containerColor = AmoledPalette.Chrome.copy(alpha = 0.82f), borderColor = AmoledPalette.Border) {
                    Icon(if (isFullscreenLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        AppLanguage.text(context, "Toggle Fullscreen", "تبديل وضع ملء الشاشة"),
                        tint = AmoledPalette.TextPrimary, modifier = Modifier.size(22.dp))
                }
            }
            Box {
                AmoledCircleIconButton(onClick = { showViewerMenu = true }, enabled = active != null, size = 42.dp,
                    containerColor = AmoledPalette.Chrome.copy(alpha = 0.82f), borderColor = AmoledPalette.Border) {
                    Icon(Icons.Default.MoreVert, AppLanguage.text(context, "More actions", "المزيد من الإجراءات"),
                        tint = AmoledPalette.TextPrimary, modifier = Modifier.size(22.dp))
                }
                DropdownMenu(expanded = showViewerMenu, onDismissRequest = { showViewerMenu = false },
                    modifier = Modifier.background(AmoledPalette.Card).border(1.dp, AmoledPalette.Border, RoundedCornerShape(16.dp))) {
                    active?.let { item ->
                        DropdownMenuItem(text = { Text(AppLanguage.text(context, "File details", "تفاصيل الملف"), color = AmoledPalette.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Info, null, tint = AmoledPalette.Accent) },
                            onClick = { showViewerMenu = false; pausePlaybackIfNeeded(); infoItem = item })
                        DropdownMenuItem(text = { Text(AppLanguage.text(context, "Rename", "إعادة تسمية"), color = AmoledPalette.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null, tint = AmoledPalette.Accent) },
                            onClick = { showViewerMenu = false; pausePlaybackIfNeeded(); renameItem = item })
                        if (!item.isTrashed && item.mediaType == VaultMediaType.PHOTO) DropdownMenuItem(
                            text = { Text(AppLanguage.text(context, "Album cover", "غلاف الألبوم"), color = AmoledPalette.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Star, null, tint = if (item.isAlbumCover) AmoledPalette.PinAmber else AmoledPalette.TextPrimary) },
                            onClick = { showViewerMenu = false; onToggleAlbumCover(item) })
                        if (!item.isTrashed) DropdownMenuItem(text = { Text(AppLanguage.text(context, "Move to folder", "نقل إلى مجلد"), color = AmoledPalette.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.DriveFileMove, null, tint = AmoledPalette.PinAmber) },
                            onClick = { showViewerMenu = false; pausePlaybackIfNeeded(); moveFolderItem = item })
                        DropdownMenuItem(text = { Text(AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"), color = AmoledPalette.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Unarchive, null, tint = AmoledPalette.Accent) },
                            onClick = { showViewerMenu = false; exitViewer(); onRestoreItemToDevice(item) })
                        HorizontalDivider(color = AmoledPalette.Border, thickness = 1.dp)
                        if (!item.isTrashed) DropdownMenuItem(text = { Text(AppLanguage.text(context, "Move to trash", "نقل إلى المحذوفات"), color = AmoledPalette.Danger) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = AmoledPalette.Danger) },
                            onClick = {
                                showViewerMenu = false
                                pausePlaybackIfNeeded()
                                onMoveItemToTrash(item)
                            })
                        if (item.isTrashed) {
                            DropdownMenuItem(text = { Text(AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"), color = AmoledPalette.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.Restore, null, tint = AmoledPalette.Accent) },
                                onClick = { showViewerMenu = false; pausePlaybackIfNeeded(); onRestoreItemFromTrash(item) })
                            DropdownMenuItem(text = { Text(AppLanguage.text(context, "Delete permanently", "حذف نهائيًا"), color = AmoledPalette.Danger) },
                                leadingIcon = { Icon(Icons.Default.DeleteForever, null, tint = AmoledPalette.Danger) },
                                onClick = { showViewerMenu = false; pausePlaybackIfNeeded(); permanentDeleteItem = item })
                        }
                    }
                }
            }
        }
        if (currentItem?.mediaType == VaultMediaType.PHOTO && showPhotoControls && photoScale <= 1.01f) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
                shape = RoundedCornerShape(28.dp),
                color = AmoledPalette.Chrome.copy(alpha = 0.84f),
                border = BorderStroke(1.dp, AmoledPalette.Border)
            ) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AmoledCircleIconButton(onClick = { pausePlaybackIfNeeded(); infoItem = currentItem }, size = 38.dp) {
                        Icon(Icons.Default.Info, AppLanguage.text(context, "File details", "تفاصيل الملف"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(19.dp))
                    }
                    AmoledCircleIconButton(onClick = { pausePlaybackIfNeeded(); renameItem = currentItem }, size = 38.dp) {
                        Icon(Icons.Default.DriveFileRenameOutline, AppLanguage.text(context, "Rename", "إعادة تسمية"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(19.dp))
                    }
                    if (currentItem?.isTrashed == false) {
                        AmoledCircleIconButton(onClick = { currentItem?.let(onToggleAlbumCover) }, size = 38.dp) {
                            Icon(Icons.Default.Star, AppLanguage.text(context, "Album cover", "غلاف الألبوم"), tint = if (currentItem?.isAlbumCover == true) AmoledPalette.PinAmber else AmoledPalette.TextPrimary, modifier = Modifier.size(19.dp))
                        }
                        AmoledCircleIconButton(onClick = { pausePlaybackIfNeeded(); moveFolderItem = currentItem }, size = 38.dp) {
                            Icon(Icons.Default.DriveFileMove, AppLanguage.text(context, "Move to folder", "نقل إلى مجلد"), tint = AmoledPalette.PinAmber, modifier = Modifier.size(19.dp))
                        }
                    }
                    AmoledCircleIconButton(onClick = { val item = currentItem ?: return@AmoledCircleIconButton; exitViewer(); onRestoreItemToDevice(item) }, size = 38.dp) {
                        Icon(Icons.Default.Unarchive, AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"), tint = AmoledPalette.Accent, modifier = Modifier.size(19.dp))
                    }
                    if (currentItem?.isTrashed == false) {
                        AmoledCircleIconButton(onClick = { currentItem?.let(onMoveItemToTrash) }, size = 38.dp,
                            containerColor = AmoledPalette.Danger.copy(alpha = 0.14f), borderColor = AmoledPalette.Danger.copy(alpha = 0.55f)) {
                            Icon(Icons.Default.Delete, AppLanguage.text(context, "Move to trash", "نقل إلى المحذوفات"), tint = AmoledPalette.Danger, modifier = Modifier.size(19.dp))
                        }
                    } else {
                        AmoledCircleIconButton(onClick = { currentItem?.let(onRestoreItemFromTrash) }, size = 38.dp) {
                            Icon(Icons.Default.Restore, AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"), tint = AmoledPalette.Accent, modifier = Modifier.size(19.dp))
                        }
                        AmoledCircleIconButton(onClick = { permanentDeleteItem = currentItem }, size = 38.dp,
                            containerColor = AmoledPalette.Danger.copy(alpha = 0.14f), borderColor = AmoledPalette.Danger.copy(alpha = 0.55f)) {
                            Icon(Icons.Default.DeleteForever, AppLanguage.text(context, "Delete permanently", "حذف نهائيًا"), tint = AmoledPalette.Danger, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
        infoItem?.let { target ->
            val details = buildList {
                if (target.mediaType == VaultMediaType.PHOTO && currentBitmap != null) {
                    add(AppLanguage.text(context, "Resolution", "الدقة") to ltrIsolate("${currentBitmap!!.width} × ${currentBitmap!!.height}"))
                }
                if (target.mediaType == VaultMediaType.VIDEO) {
                    if (exoPlayer.videoSize.width > 0 && exoPlayer.videoSize.height > 0) add(AppLanguage.text(context, "Resolution", "الدقة") to ltrIsolate("${exoPlayer.videoSize.width} × ${exoPlayer.videoSize.height}"))
                    if (exoPlayer.duration > 0L) {
                        val totalSeconds = exoPlayer.duration / 1000L
                        val hours = totalSeconds / 3600L
                        val minutes = (totalSeconds % 3600L) / 60L
                        val seconds = totalSeconds % 60L
                        val duration = if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
                            else String.format(Locale.US, "%02d:%02d", minutes, seconds)
                        add(AppLanguage.text(context, "Duration", "المدة") to ltrIsolate(duration))
                    }
                }
            }
            VaultFileInfoDialog(target, dateFormatter, details, onDismiss = { infoItem = null })
        }
        renameItem?.let { target ->
            VaultRenameFileDialog(target, onDismiss = { renameItem = null }, onRename = { name ->
                onRenameItem(target, name); renameItem = null
            })
        }
        moveFolderItem?.let { target ->
            VaultMoveFileToFolderDialog(target, subFolders, onDismiss = { moveFolderItem = null }, onSelectFolder = { folder ->
                pausePlaybackIfNeeded()
                onMoveItemToFolder(target, folder); moveFolderItem = null
            })
        }
        permanentDeleteItem?.let { target ->
            VaultPermanentDeleteConfirmDialog(target.originalName, onDismiss = { permanentDeleteItem = null }, onConfirm = {
                pausePlaybackIfNeeded()
                permanentDeleteItem = null
                onPermanentDeleteItem(target)
            })
        }
        if (items.size > 1) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).displayCutoutPadding().padding(top = 18.dp),
                shape = RoundedCornerShape(50),
                color = AmoledPalette.Chrome.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, AmoledPalette.Border)
            ) {
                Text(
                    ltrIsolate("${(pagerState.currentPage + 1).coerceIn(1, items.size)} / ${items.size}"),
                    color = AmoledPalette.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
        AmoledCircleIconButton(onClick = { exitViewer() }, size = 42.dp, modifier = Modifier.align(Alignment.TopStart).displayCutoutPadding().padding(16.dp), containerColor = AmoledPalette.Chrome.copy(alpha = 0.82f), borderColor = AmoledPalette.Border) {
            Icon(Icons.Default.Close, AppLanguage.text(context, "Close", "إغلاق"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(22.dp))
        }
    }
}

private class PdfDocumentHandle(
    val descriptor: ParcelFileDescriptor,
    val renderer: PdfRenderer,
    val pageCount: Int
) {
    private val closed = java.util.concurrent.atomic.AtomicBoolean(false)

    fun isClosed(): Boolean = closed.get()

    suspend fun closeLocked(renderMutex: Mutex) {
        renderMutex.withLock {
            if (closed.compareAndSet(false, true)) {
                runCatching { renderer.close() }
                runCatching { descriptor.close() }
            }
        }
    }

    suspend fun renderPage(renderMutex: Mutex, pageIndex: Int): Bitmap? =
        renderMutex.withLock {
            if (closed.get() || pageIndex !in 0 until pageCount) return@withLock null
            try {
                renderer.openPage(pageIndex).use { page ->
                    if (page.width <= 0 || page.height <= 0) return@use null
                    val scale = minOf(2f, 1600f / maxOf(page.width, page.height).toFloat())
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        }
}

// قارئ مستندات وملفات PDF مدمج بالكامل داخل الخزنة
@Composable
fun InAppPdfViewer(
    item: VaultFileItem, dateFormatter: SimpleDateFormat, subFolders: List<String>,
    onRenameItem: (VaultFileItem, String) -> Unit, onMoveItemToFolder: (VaultFileItem, String) -> Unit,
    onRestoreItemToDevice: (VaultFileItem) -> Unit, onMoveItemToTrash: (VaultFileItem) -> Unit,
    onRestoreItemFromTrash: (VaultFileItem) -> Unit, onPermanentDeleteItem: (VaultFileItem) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isDecrypting by remember(item.id) { mutableStateOf(true) }
    var isOpeningDocument by remember(item.id) { mutableStateOf(true) }
    var decryptedFile by remember(item.id) { mutableStateOf<File?>(null) }
    val renderMutex = remember(item.id) { Mutex() }
    var pdfHandle by remember(item.id) { mutableStateOf<PdfDocumentHandle?>(null) }
    var isClosing by remember(item.id) { mutableStateOf(false) }
    var showPdfActions by remember { mutableStateOf(false) }
    var showFileInfo by remember { mutableStateOf(false) }
    var showPdfRename by remember { mutableStateOf(false) }
    var showMoveToFolder by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }
    val pageCache = remember(item.id) {
        object : LruCache<Int, Bitmap>(
            (Runtime.getRuntime().maxMemory() / 1024L / 16L).toInt().coerceIn(4 * 1024, 16 * 1024)
        ) {
            override fun sizeOf(key: Int, value: Bitmap): Int =
                (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    LaunchedEffect(item.id) {
        isDecrypting = true
        decryptedFile = decryptViewerPreview(context, item)
        isDecrypting = false
    }

    val isTextDocument = item.mimeType.startsWith("text/") || item.originalName.endsWith(".txt", ignoreCase = true)

    LaunchedEffect(item.id, decryptedFile, isTextDocument) {
        val previousHandle = pdfHandle
        pdfHandle = null
        if (previousHandle != null) previousHandle.closeLocked(renderMutex)
        if (!isTextDocument && decryptedFile != null && decryptedFile!!.exists()) {
            isOpeningDocument = true
            var createdHandle: PdfDocumentHandle? = null
            try {
                val opened = withContext(Dispatchers.IO) {
                    var descriptor: ParcelFileDescriptor? = null
                    try {
                        val openedDescriptor = ParcelFileDescriptor.open(decryptedFile!!, ParcelFileDescriptor.MODE_READ_ONLY)
                        descriptor = openedDescriptor
                        val renderer = PdfRenderer(openedDescriptor)
                        PdfDocumentHandle(openedDescriptor, renderer, renderer.pageCount).also {
                            createdHandle = it
                            descriptor = null
                        }
                    } catch (_: Exception) {
                        runCatching { descriptor?.close() }
                        null
                    }
                }
                pdfHandle = opened
                createdHandle = null
                isOpeningDocument = false
            } catch (cancelled: CancellationException) {
                val handleToClose = createdHandle
                if (handleToClose != null) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        handleToClose.closeLocked(renderMutex)
                    }
                }
                throw cancelled
            }
        } else {
            isOpeningDocument = false
        }
    }

    val textLoadState by produceState<Pair<String?, Boolean>>(initialValue = null to false, key1 = decryptedFile, key2 = isTextDocument) {
        if (isTextDocument && decryptedFile != null) {
            value = null to false
            val loaded = withContext(Dispatchers.IO) {
                try {
                    readTextPrefix(decryptedFile!!, 2_000_000)
                } catch (_: Exception) { null }
            }
            value = loaded to true
        } else {
            value = null to true
        }
    }
    val textContent = textLoadState.first
    val isTextLoaded = textLoadState.second

    val pageCount = pdfHandle?.pageCount ?: 0
    val listState = rememberLazyListState()
    val currentPageIndex by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex }
    }
    var pdfScale by remember(item.id) { mutableFloatStateOf(1f) }
    var pdfOffset by remember(item.id) { mutableStateOf(Offset.Zero) }
    var pdfContainerSize by remember(item.id) { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(item.id, currentPageIndex, isTextDocument, pdfHandle) {
        CrashReportManager.setViewerState(
            context = context,
            page = if (isTextDocument) 0 else currentPageIndex,
            mediaType = "DOCUMENT",
            itemId = item.id
        )
    }

    fun exitPdfViewer(afterClose: () -> Unit = onClose) {
        if (isClosing) return
        isClosing = true
        scope.launch {
            withContext(NonCancellable + Dispatchers.IO) { pdfHandle?.closeLocked(renderMutex) }
            pageCache.evictAll()
            CrashReportManager.clearViewerState(context)
            afterClose()
        }
    }

    BackHandler(onBack = { exitPdfViewer() })
    val latestPdfHandle by rememberUpdatedState(pdfHandle)
    val latestDecryptedFile by rememberUpdatedState(decryptedFile)
    DisposableEffect(item.id, decryptedFile, pdfHandle) {
        val handle = pdfHandle
        val fileToDelete = decryptedFile
        onDispose {
            val isFinalDisposal = latestPdfHandle === handle && latestDecryptedFile === fileToDelete
            val fileWasReplaced = fileToDelete != null && latestDecryptedFile !== fileToDelete
            if (isFinalDisposal) {
                pageCache.evictAll()
                CrashReportManager.clearViewerState(context)
                if ((handle != null && !handle.isClosed()) || fileToDelete != null) {
                    Thread({
                        runBlocking(Dispatchers.IO) {
                            handle?.closeLocked(renderMutex)
                        }
                        SecurityCrypto.deletePreviewIfTemporary(context, fileToDelete)
                    }, "pdf-viewer-cleanup").apply {
                        isDaemon = true
                        start()
                    }
                }
            } else {
                if ((handle != null && !handle.isClosed()) || fileWasReplaced) {
                    Thread({
                        runBlocking(Dispatchers.IO) {
                            handle?.closeLocked(renderMutex)
                        }
                        if (fileWasReplaced) {
                            SecurityCrypto.deletePreviewIfTemporary(context, fileToDelete)
                        }
                    }, "pdf-renderer-replacement-cleanup").apply {
                        isDaemon = true
                        start()
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(AmoledPalette.Canvas)) {
        Row(
            Modifier.fillMaxWidth().background(AmoledPalette.Chrome).statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                item.originalName,
                color = AmoledPalette.TextPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))

            Box {
                AmoledCircleIconButton(onClick = { showPdfActions = true }, enabled = !isClosing, size = 38.dp) {
                    Icon(Icons.Default.MoreVert, AppLanguage.text(context, "More actions", "المزيد من الإجراءات"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = showPdfActions, onDismissRequest = { showPdfActions = false }, modifier = Modifier.background(AmoledPalette.Card)) {
                    DropdownMenuItem(text = { Text(AppLanguage.text(context, "File details", "تفاصيل الملف"), color = AmoledPalette.TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Info, null, tint = AmoledPalette.Accent) }, onClick = { showPdfActions = false; showFileInfo = true })
                    DropdownMenuItem(text = { Text(AppLanguage.text(context, "Rename", "إعادة تسمية"), color = AmoledPalette.TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null, tint = AmoledPalette.Accent) }, onClick = { showPdfActions = false; showPdfRename = true })
                    if (!item.isTrashed) DropdownMenuItem(text = { Text(AppLanguage.text(context, "Move to folder", "نقل إلى مجلد"), color = AmoledPalette.TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.DriveFileMove, null, tint = AmoledPalette.PinAmber) }, onClick = { showPdfActions = false; showMoveToFolder = true })
                    DropdownMenuItem(text = { Text(AppLanguage.text(context, "Restore to device", "استعادة إلى الجهاز"), color = AmoledPalette.TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Unarchive, null, tint = AmoledPalette.Accent) },
                        onClick = { showPdfActions = false; exitPdfViewer { onClose(); onRestoreItemToDevice(item) } })
                    HorizontalDivider(color = AmoledPalette.Border, thickness = 1.dp)
                    if (!item.isTrashed) DropdownMenuItem(text = { Text(AppLanguage.text(context, "Move to trash", "نقل إلى المحذوفات"), color = AmoledPalette.Danger) },
                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = AmoledPalette.Danger) },
                        onClick = { showPdfActions = false; exitPdfViewer { onClose(); onMoveItemToTrash(item) } })
                    if (item.isTrashed) {
                        DropdownMenuItem(text = { Text(AppLanguage.text(context, "Restore to vault", "استعادة إلى الخزنة"), color = AmoledPalette.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Restore, null, tint = AmoledPalette.Accent) }, onClick = { showPdfActions = false; onRestoreItemFromTrash(item) })
                        DropdownMenuItem(text = { Text(AppLanguage.text(context, "Delete permanently", "حذف نهائيًا"), color = AmoledPalette.Danger) },
                            leadingIcon = { Icon(Icons.Default.DeleteForever, null, tint = AmoledPalette.Danger) }, onClick = { showPdfActions = false; showPermanentDeleteConfirm = true })
                    }
                }
            }
            AmoledCircleIconButton(onClick = { exitPdfViewer() }, enabled = !isClosing, size = 38.dp) {
                Icon(Icons.Default.Close, AppLanguage.text(context, "Close", "إغلاق"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
            }
        }
        HorizontalDivider(color = AmoledPalette.Border, thickness = 1.dp)
        when {
            isDecrypting || (decryptedFile != null && ((isTextDocument && !isTextLoaded) || (!isTextDocument && isOpeningDocument))) -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AmoledPalette.Accent)
            }
            decryptedFile == null -> Text(AppLanguage.text(context, "Unable to open this document.", "تعذّر فتح هذا المستند."), color = AmoledPalette.TextPrimary, modifier = Modifier.padding(16.dp))
            isTextDocument && textContent != null -> SelectionContainer {
                Text(
                    textContent,
                    color = AmoledPalette.TextPrimary,
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp)
                )
            }
            isTextDocument -> Text(AppLanguage.text(context, "Unable to read this text document.", "تعذّرت قراءة هذا المستند النصي."), color = AmoledPalette.TextPrimary, modifier = Modifier.padding(16.dp))
            pageCount > 0 -> {
                val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Box(
                    Modifier.fillMaxSize()
                        .onSizeChanged { pdfContainerSize = it }
                        .clipToBounds()
                        .pointerInput(item.id) {
                            detectTapGestures(onDoubleTap = {
                                if (pdfScale > 1.01f) {
                                    pdfScale = 1f
                                    pdfOffset = Offset.Zero
                                } else {
                                    pdfScale = 2.2f
                                }
                            })
                        }
                        .pointerInput(item.id) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val isMultiTouch = event.changes.size > 1
                                    var consumedByPanOrZoom = false
                                    if (isMultiTouch || pdfScale > 1.01f) {
                                        val prevOffset = pdfOffset
                                        val newScale = (pdfScale * zoomChange).coerceIn(1f, 4f)
                                        if (newScale <= 1.01f) {
                                            pdfScale = 1f
                                            pdfOffset = Offset.Zero
                                            consumedByPanOrZoom = isMultiTouch
                                        } else {
                                            val maxX = (pdfContainerSize.width * (newScale - 1f)) / 2f
                                            val maxY = (pdfContainerSize.height * (newScale - 1f)) / 2f
                                            pdfScale = newScale
                                            val nextOffset = Offset(
                                                (pdfOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                                (pdfOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                            )
                                            pdfOffset = nextOffset
                                            consumedByPanOrZoom = isMultiTouch ||
                                                kotlin.math.abs(nextOffset.x - prevOffset.x) > 0.5f ||
                                                kotlin.math.abs(nextOffset.y - prevOffset.y) > 0.5f
                                        }
                                    }
                                    if (consumedByPanOrZoom) {
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = pdfScale
                            scaleY = pdfScale
                            translationX = pdfOffset.x
                            translationY = pdfOffset.y
                        },
                        userScrollEnabled = true,
                        contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 16.dp + navBarBottom),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(pageCount, key = { it }) { pageIndex ->
                            PdfPageImage(
                                pdfHandle = pdfHandle,
                                pageIndex = pageIndex,
                                renderMutex = renderMutex,
                                pageCache = pageCache
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp),
                        shape = RoundedCornerShape(50),
                        color = AmoledPalette.Chrome.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, AmoledPalette.Border)
                    ) {
                        Text(
                            ltrIsolate("${(currentPageIndex + 1).coerceIn(1, pageCount)} / $pageCount"),
                            color = AmoledPalette.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            else -> Text(AppLanguage.text(context, "Unsupported document format. Import PDF or plain text files.", "تنسيق المستند غير مدعوم. استورد ملفات PDF أو ملفات نصية عادية."), color = AmoledPalette.TextPrimary, modifier = Modifier.padding(16.dp))
        }
    }
    if (showFileInfo) VaultFileInfoDialog(item, dateFormatter,
        if (!isTextDocument && pageCount > 0) listOf(AppLanguage.text(context, "Pages", "الصفحات") to "$pageCount") else emptyList(),
        onDismiss = { showFileInfo = false })
    if (showPdfRename) VaultRenameFileDialog(item, onDismiss = { showPdfRename = false },
        onRename = { name -> showPdfRename = false; onRenameItem(item, name) })
    if (showMoveToFolder) VaultMoveFileToFolderDialog(item, subFolders, onDismiss = { showMoveToFolder = false },
        onSelectFolder = { folder -> showMoveToFolder = false; onMoveItemToFolder(item, folder) })
    if (showPermanentDeleteConfirm) VaultPermanentDeleteConfirmDialog(item.originalName,
        onDismiss = { showPermanentDeleteConfirm = false },
        onConfirm = { showPermanentDeleteConfirm = false; exitPdfViewer { onClose(); onPermanentDeleteItem(item) } })
}

@Composable
private fun PdfPageImage(
    pdfHandle: PdfDocumentHandle?,
    pageIndex: Int,
    renderMutex: Mutex,
    pageCache: LruCache<Int, Bitmap>
) {
    val context = LocalContext.current
    val renderResult by produceState<Pair<Bitmap?, Boolean>>(initialValue = null to false, pdfHandle, pageIndex) {
        val cached = pageCache.get(pageIndex)
        val rendered = if (cached != null) cached else withContext(Dispatchers.IO) {
            pdfHandle?.renderPage(renderMutex, pageIndex)
        }?.also { bitmap -> pageCache.put(pageIndex, bitmap) }
        value = rendered to true
    }
    val bitmap = renderResult.first
    val isFinished = renderResult.second

    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = AppLanguage.text(context, "PDF page ${pageIndex + 1}", "صفحة PDF رقم ${pageIndex + 1}"),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color.White)
        )
    } else if (isFinished) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(AmoledPalette.Card)
                .border(1.dp, AmoledPalette.Border, RoundedCornerShape(10.dp)).padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(AppLanguage.text(context, "Could not render page ${pageIndex + 1}.", "تعذّر عرض الصفحة ${pageIndex + 1}."), color = AmoledPalette.TextSecondary)
        }
    } else {
        Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AmoledPalette.Accent)
        }
    }
}
