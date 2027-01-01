package com.stealth.vaultnotes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.derivedStateOf

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    private var originalBaseContext: Context? = null
    private var panicSensor: PanicSensor? = null
    private val isVaultOpenState = mutableStateOf(false)
    private val activeVaultModeState = mutableStateOf(VaultMode.PRIMARY)
    private val appLanguageState = mutableStateOf(AppLanguage.ARABIC)
    @Volatile private var isVaultPickerActive = false
    @Volatile private var isVaultUnlockInProgress = false
    @Volatile private var privateNoteLockFlushHandler: (() -> Unit)? = null
    private var isActivityResumed = false
    private val autoLockHandler = Handler(Looper.getMainLooper())
    private var lastInteractionResetElapsed = 0L

    private val pickerTimeoutRunnable = Runnable {
        if (!isActivityResumed && isVaultOpenState.value && isVaultPickerActive) {
            isVaultPickerActive = false
            lockVaultUiAndSession()
        }
    }

    private val autoLockRunnable = Runnable {
        if (isActivityResumed && isVaultOpenState.value && !isVaultPickerActive) {
            lockVaultUiAndSession()
        }
    }

    private fun syncWindowSecurityFlag() {
        if (isVaultOpenState.value) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    internal fun registerPrivateNoteLockFlush(handler: (() -> Unit)?) {
        privateNoteLockFlushHandler = handler
    }

    internal fun notifyVaultInteraction() {
        if (isActivityResumed && isVaultOpenState.value && !isVaultPickerActive) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastInteractionResetElapsed >= 1000L) {
                lastInteractionResetElapsed = now
                resetAutoLockTimer()
            }
        }
    }

    private fun lockVaultUiAndSession() {
        runCatching { privateNoteLockFlushHandler?.invoke() }
        SecurityCrypto.lockVaultSession(this)
        isVaultOpenState.value = false
        activeVaultModeState.value = VaultMode.PRIMARY
        isVaultUnlockInProgress = false
        syncWindowSecurityFlag()
        syncPanicSensor()
        cancelAutoLockTimer()
        autoLockHandler.removeCallbacks(pickerTimeoutRunnable)
    }

    override fun attachBaseContext(newBase: Context) {
        originalBaseContext = newBase
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        CrashReportManager.recordEvent(this, "MainActivity created")
        appLanguageState.value = AppLanguage.getLanguage(this)
        // A recreated activity starts locked; never retain a cached vault key across recreation.
        SecurityCrypto.lockVaultSession(this)
        syncWindowSecurityFlag()

        panicSensor = PanicSensor(this) {
            if (isVaultOpenState.value) {
                runOnUiThread {
                    if (isVaultOpenState.value) {
                        triggerSubtleVibration()
                        lockVaultUiAndSession()
                    }
                }
            }
        }

        setContent {
            val appDirection = if (appLanguageState.value == AppLanguage.ARABIC) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }
            CompositionLocalProvider(LocalLayoutDirection provides appDirection) {
                AmoledVaultTheme {
                    StealthNotesApp(
                    activity = this@MainActivity,
                    currentLanguage = appLanguageState.value,
                    onLanguageChanged = { language ->
                        appLanguageState.value = language
                    },
                    printContext = originalBaseContext ?: this@MainActivity,
                    isVaultOpen = isVaultOpenState.value,
                    vaultMode = activeVaultModeState.value,
                    onVaultStateChange = { open ->
                        if (!open) {
                            lockVaultUiAndSession()
                        } else {
                            activeVaultModeState.value = SecurityCrypto.getActiveVaultMode()
                            lastInteractionResetElapsed = SystemClock.elapsedRealtime()
                            isVaultOpenState.value = true
                            syncWindowSecurityFlag()
                            syncPanicSensor()
                            resetAutoLockTimer()
                        }
                    },
                    onVaultPickerStateChange = { active ->
                        isVaultPickerActive = active
                        autoLockHandler.removeCallbacks(pickerTimeoutRunnable)
                        if (active) cancelAutoLockTimer() else resetAutoLockTimer()
                    },
                    onVaultUnlockProgressChange = { isVaultUnlockInProgress = it },
                    isVaultUnlockProgressActive = { isVaultUnlockInProgress },
                    )
                }
            }
        }
    }

    private fun syncPanicSensor() {
        val flip = VaultSettings.isPanicFlipEnabled(this)
        val shake = VaultSettings.isPanicShakeEnabled(this)
        panicSensor?.updateSettings(flip, shake)
        if (isActivityResumed && isVaultOpenState.value && (flip || shake)) {
            panicSensor?.start()
        } else {
            panicSensor?.stop()
        }
    }

    private fun cancelAutoLockTimer() {
        autoLockHandler.removeCallbacks(autoLockRunnable)
    }

    private fun resetAutoLockTimer() {
        cancelAutoLockTimer()
        val timeoutMs = VaultSettings.getAutoLockTimeoutMs(this)
        if (isActivityResumed && isVaultOpenState.value && !isVaultPickerActive && timeoutMs > 0L) {
            autoLockHandler.postDelayed(autoLockRunnable, timeoutMs)
        }
    }

    internal fun applyVaultSettings() {
        syncPanicSensor()
        resetAutoLockTimer()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        notifyVaultInteraction()
    }

    private fun triggerSubtleVibration() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            vibrator.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        autoLockHandler.removeCallbacks(pickerTimeoutRunnable)
        isVaultPickerActive = false
        isActivityResumed = true
        syncWindowSecurityFlag()
        syncPanicSensor()
        resetAutoLockTimer()
    }
    override fun onPause() {
        super.onPause()
        cancelAutoLockTimer()
        isActivityResumed = false
        syncPanicSensor()
    }

    override fun onStop() {
        cancelAutoLockTimer()
        if ((isVaultOpenState.value || isVaultUnlockInProgress) && !isChangingConfigurations) {
            if (!isVaultPickerActive) {
                lockVaultUiAndSession()
            } else {
                // Safety net: if the user abandons the system picker/print screen by
                // going Home or locking the device, still lock the vault after a grace window.
                autoLockHandler.removeCallbacks(pickerTimeoutRunnable)
                autoLockHandler.postDelayed(pickerTimeoutRunnable, 2L * 60L * 1000L)
            }
        }
        // Change launcher aliases only after this Activity has left the foreground
        // and not while a system picker/print flow is active.
        if (!isChangingConfigurations) {
            CrashReportManager.markAppBackgrounded(this)
        }
        syncPanicSensor()
        if (!isChangingConfigurations && !isVaultPickerActive) {
            val appCtx = applicationContext
            val targetLanguage = AppLanguage.getLanguage(appCtx)
            Thread({ AppLanguage.updateLauncherAlias(appCtx, targetLanguage) }, "launcher-alias-sync").apply {
                isDaemon = true
                start()
            }
        }
        super.onStop()
    }

    override fun onDestroy() {
        cancelAutoLockTimer()
        autoLockHandler.removeCallbacks(pickerTimeoutRunnable)
        if (!isChangingConfigurations) {
            lockVaultUiAndSession()
        }
        privateNoteLockFlushHandler = null
        super.onDestroy()
    }
}


@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StealthNotesApp(
    activity: ComponentActivity,
    onLanguageChanged: (String) -> Unit,
    printContext: Context,
    isVaultOpen: Boolean,
    vaultMode: VaultMode,
    onVaultStateChange: (Boolean) -> Unit,
    onVaultPickerStateChange: (Boolean) -> Unit,
    onVaultUnlockProgressChange: (Boolean) -> Unit,
    isVaultUnlockProgressActive: () -> Boolean,
    currentLanguage: String,

) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val dateFormatter = remember(currentLanguage) { SimpleDateFormat("yyyy/MM/dd  hh:mm a", Locale.forLanguageTag(currentLanguage)) }
    val snackbarHostState = remember { SnackbarHostState() }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var isFirstRun by remember { mutableStateOf(SecurityCrypto.isFirstRun(context)) }
    var publicNotes by remember { mutableStateOf<List<NoteItem>>(emptyList()) }
    val publicNotesMutex = remember { Mutex() }
    var hasReadError by remember { mutableStateOf(StorageRepository.hasPublicNotesReadError()) }
    var isLoadingNotes by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var showTrashBin by remember { mutableStateOf(false) }
    var showEmptyPublicTrashDialog by remember { mutableStateOf(false) }
    var notePendingPermanentDelete by remember { mutableStateOf<NoteItem?>(null) }
    var activeNoteForEdit by remember { mutableStateOf<NoteItem?>(null) }
    var newNoteId by remember { mutableStateOf<String?>(null) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var selectedLanguage by remember { mutableStateOf(AppLanguage.getLanguage(context)) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    suspend fun reloadPublicNotes() {
        publicNotesMutex.withLock {
            publicNotes = withContext(Dispatchers.IO) { StorageRepository.loadPublicNotes(context) }
            hasReadError = StorageRepository.hasPublicNotesReadError()
            isLoadingNotes = false
        }
    }
    suspend fun mutatePublicNotes(transform: (List<NoteItem>) -> List<NoteItem>): Boolean =
        publicNotesMutex.withLock {
            val updated = transform(publicNotes)
            val saved = withContext(Dispatchers.IO) { StorageRepository.savePublicNotes(context, updated) }
            if (saved) publicNotes = updated
            hasReadError = StorageRepository.hasPublicNotesReadError()
            saved
        }
    LaunchedEffect(Unit) { reloadPublicNotes() }

    // تصدير النوتس العادية في ملف واحد
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val json = StorageRepository.exportPublicNotesJson(context)
                        val stream = try { context.contentResolver.openOutputStream(it, "wt") } catch (_: Exception) { null }
                            ?: context.contentResolver.openOutputStream(it) ?: return@withContext false
                        stream.use { out -> out.write(json.toByteArray(Charsets.UTF_8)); out.flush() }
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
                if (ok) {
                    Toast.makeText(context, AppLanguage.text(context, "All notes exported successfully ✅", "تم تصدير جميع الملاحظات بنجاح ✅"), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, AppLanguage.text(context, "Could not export notes.", "تعذّر تصدير الملاحظات."), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // استرجاع النوتس العادية من ملف
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val importedOk = publicNotesMutex.withLock {
                    val imported = withContext(Dispatchers.IO) {
                        try {
                            val maxBackupBytes = 10 * 1024 * 1024
                            val reportedSize = context.contentResolver.query(it, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
                            }
                            if (reportedSize != null && reportedSize > maxBackupBytes) throw IllegalArgumentException("Backup exceeds size limit")
                            val bytes = ByteArrayOutputStream().use { output ->
                                val input = context.contentResolver.openInputStream(it) ?: throw IllegalArgumentException("Unable to read backup")
                                input.use { stream ->
                                    val buffer = ByteArray(8 * 1024)
                                    var totalBytes = 0
                                    while (true) {
                                        val count = stream.read(buffer)
                                        if (count == -1) break
                                        totalBytes += count
                                        if (totalBytes > maxBackupBytes) throw IllegalArgumentException("Backup exceeds size limit")
                                        output.write(buffer, 0, count)
                                    }
                                }
                                output.toByteArray()
                            }
                            StorageRepository.importPublicNotesJson(context, bytes.toString(Charsets.UTF_8))
                        } catch (_: Exception) { false }
                    }
                    if (imported) publicNotes = withContext(Dispatchers.IO) { StorageRepository.loadPublicNotes(context) }
                    hasReadError = StorageRepository.hasPublicNotesReadError()
                    imported
                }
                if (importedOk) Toast.makeText(context, AppLanguage.text(context, "Notes imported successfully ✅", "تم استيراد الملاحظات بنجاح ✅"), Toast.LENGTH_SHORT).show()
                else {
                    val message = if (StorageRepository.hasPublicNotesReadError()) AppLanguage.text(context, "Notes storage could not be read safely. Import was cancelled to protect your data.", "تعذّرت قراءة تخزين الملاحظات بأمان. تم إلغاء الاستيراد لحماية بياناتك.")
                    else AppLanguage.text(context, "Backup file is too large or invalid.", "ملف النسخة الاحتياطية كبير جدًا أو غير صالح.")
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 1. شاشة الإعداد الأول (First Run) لتحديد الكلمة السرية
    if (isFirstRun) {
        var isSavingPasscode by remember { mutableStateOf(false) }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideLayout = isWideScreenWidth(maxWidth)

            FirstRunPasscodeSetupScreen(
                context = context,
                isWideLayout = isWideLayout,
                currentLanguage = selectedLanguage,
                isSavingPasscode = isSavingPasscode,
                onSelectLanguage = { newLang ->
                    if (newLang != AppLanguage.getLanguage(context)) {
                        AppLanguage.setLanguage(context, newLang)
                        Locale.setDefault(Locale.forLanguageTag(newLang))
                        selectedLanguage = newLang
                        onLanguageChanged(newLang)
                    }
                },
                onSubmitPasscode = { cleanPass ->
                    if (!isSavingPasscode && cleanPass.isNotEmpty()) {
                        isSavingPasscode = true
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                try { SecurityCrypto.setPasscode(context, cleanPass); true } catch (_: Exception) { false }
                            }
                            if (saved) {
                                isFirstRun = false
                            } else {
                                isSavingPasscode = false
                                Toast.makeText(
                                    context,
                                    AppLanguage.text(context, "Could not initialize secure storage. Please try again.", "تعذّر تهيئة التخزين الآمن. حاول مرة أخرى."),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }
            )
        }
        return
    }

    // 2. لو الخزنة السرية مفتوحة
    if (isVaultOpen) {
        key(vaultMode) {
            SecretVaultScreen(
                activity = activity,
                printContext = printContext,
                onExitVault = { onVaultStateChange(false) },
                onPickerStateChange = onVaultPickerStateChange,
                vaultMode = vaultMode
            )
        }
        return
    }

    // 3. لو فاتح ملاحظة في المحرر المتقدم
    activeNoteForEdit?.let { note ->
        key(note.id) {
            NoteEditorScreen(
                activity = activity,
                printContext = printContext,
                note = note,
                onSave = { updated ->
                    val saved = mutatePublicNotes { current ->
                        val list = current.toMutableList()
                        val idx = list.indexOfFirst { it.id == updated.id }
                        if (idx >= 0) list[idx] = updated else list.add(0, updated)
                        list
                    }
                    if (!saved) throw IllegalStateException("Failed to save public note")
                },
                onMoveToTrash = if (publicNotes.any { it.id == note.id }) {
                    {
                        scope.launch {
                            val movedAt = System.currentTimeMillis()
                            val saved = mutatePublicNotes { current -> current.map { if (it.id == note.id) it.copy(isTrashed = true, trashedAt = movedAt) else it } }
                            if (saved) {
                                activeNoteForEdit = null
                                newNoteId = null
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = AppLanguage.text(context, "Moved to Trash (30 days)", "نُقلت إلى المحذوفات (30 يومًا)"),
                                    actionLabel = AppLanguage.text(context, "Undo", "تراجع"), duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    val restored = mutatePublicNotes { current -> current.map { if (it.id == note.id) it.copy(isTrashed = false, trashedAt = null) else it } }
                                    if (!restored) Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
                                }
                            } else Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
                        }
                    }
                } else null,
                onBack = { activeNoteForEdit = null; newNoteId = null },
                discardIfEmpty = note.id == newNoteId,
            )
        }
        return
    }

    // زر الرجوع عند فتح سلة المهملات يعود للقائمة الرئيسية بدلاً من إغلاق التطبيق
    BackHandler(enabled = showTrashBin || searchQuery.isNotEmpty()) {
        if (showTrashBin) showTrashBin = false else searchQuery = ""
    }

    // 4. الواجهة الرئيسية للملاحظات (Clean Vertical List View)
    val displayedNotes = remember(publicNotes, searchQuery, showTrashBin) {
        val list = publicNotes.filter { it.isTrashed == showTrashBin }
        val filtered = if (searchQuery.isBlank()) list else list.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.plainTextPreview.contains(searchQuery, ignoreCase = true)
        }
        filtered.sortedWith(compareByDescending<NoteItem> { it.isPinned }.thenByDescending { it.updatedAt })
    }

    val activeNotesCount = remember(publicNotes) { publicNotes.count { !it.isTrashed } }
    val trashedNotesCount = remember(publicNotes) { publicNotes.count { it.isTrashed } }
    val inTrash = showTrashBin
    val readError = hasReadError

    fun restorePublicNote(note: NoteItem) {
        scope.launch {
            val saved = mutatePublicNotes { current -> current.map { if (it.id == note.id) it.copy(isTrashed = false, trashedAt = null) else it } }
            if (saved) Toast.makeText(context, AppLanguage.text(context, "Note restored ✅", "تمت استعادة الملاحظة ✅"), Toast.LENGTH_SHORT).show()
            else Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
        }
    }

    var actionSheetNote by remember { mutableStateOf<NoteItem?>(null) }

    fun createNewPublicNote() {
        val defaultDirection = if (currentLanguage == AppLanguage.ENGLISH) "ltr" else "rtl"
        val newNote = NoteItem(textDirection = defaultDirection)
        newNoteId = newNote.id
        activeNoteForEdit = newNote
    }

    fun togglePinPublicNote(note: NoteItem) {
        scope.launch {
            val saved = mutatePublicNotes { current ->
                current.map { if (it.id == note.id) it.copy(isPinned = !it.isPinned) else it }
            }
            if (!saved) Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
        }
    }

    fun movePublicNoteToTrashWithUndo(note: NoteItem) {
        scope.launch {
            val movedAt = System.currentTimeMillis()
            val saved = mutatePublicNotes { current ->
                current.map { if (it.id == note.id) it.copy(isTrashed = true, trashedAt = movedAt) else it }
            }
            if (saved) {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = AppLanguage.text(context, "Moved to Trash (30 days)", "نُقلت إلى المحذوفات (30 يومًا)"),
                    actionLabel = AppLanguage.text(context, "Undo", "تراجع"),
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    val restored = mutatePublicNotes { current ->
                        current.map { if (it.id == note.id) it.copy(isTrashed = false, trashedAt = null) else it }
                    }
                    if (!restored) Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideLayout = isWideScreenWidth(maxWidth)
        var useGridLayout by remember(isWideLayout) {
            mutableStateOf(PublicNotesPrefs.getUseGridLayout(context, defaultValue = isWideLayout))
        }
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        val isScrolled by remember {
            derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
        }
        val isArabic = selectedLanguage == AppLanguage.ARABIC
        val nowMs = remember(displayedNotes, showTrashBin, selectedLanguage) { System.currentTimeMillis() }
        val notesById = remember(displayedNotes) { displayedNotes.associateBy { it.id } }
        val cardModels = remember(displayedNotes, showTrashBin, isArabic, nowMs) {
            displayedNotes.map { note ->
                val daysLeft = if (showTrashBin) computeTrashDaysRemaining(note.trashedAt, nowMs) else 0L
                PublicNoteCardModel(
                    id = note.id,
                    title = note.title,
                    isTitleBlank = note.title.isBlank(),
                    preview = note.plainTextPreview,
                    formattedTimestamp = formatRelativeNoteTimestamp(note.updatedAt, nowMs, isArabic),
                    isPinned = note.isPinned,
                    inTrash = showTrashBin,
                    isRtl = isNoteRtl(note.textDirection),
                    hasDrawing = hasNoteDrawing(note.drawingPathsJson),
                    daysLeft = daysLeft,
                    isTrashUrgent = showTrashBin && isTrashUrgent(daysLeft)
                )
            }
        }
        val pinnedCardModels: List<PublicNoteCardModel>
        val otherCardModels: List<PublicNoteCardModel>
        val showPinnedSections: Boolean
        remember(cardModels, showTrashBin) {
            val partitioned = cardModels.partition { it.isPinned }
            Triple(
                partitioned.first,
                partitioned.second,
                !showTrashBin && partitioned.first.isNotEmpty() && partitioned.second.isNotEmpty()
            )
        }.also { sections ->
            pinnedCardModels = sections.first
            otherCardModels = sections.second
            showPinnedSections = sections.third
        }
        val pinnedLabel = remember(selectedLanguage) { AppLanguage.text(context, "Pinned", "مثبّتة") }
        val untitledLabel = remember(selectedLanguage) { AppLanguage.text(context, "Untitled note", "ملاحظة بدون عنوان") }
        val restoreLabel = remember(selectedLanguage) { AppLanguage.text(context, "Restore", "استعادة") }
        val deleteForeverLabel = remember(selectedLanguage) { AppLanguage.text(context, "Delete forever", "حذف نهائي") }
        val onCardClick: (String) -> Unit = remember(showTrashBin, notesById) {
            { noteId -> if (!showTrashBin) notesById[noteId]?.let { activeNoteForEdit = it } }
        }
        val onCardLongClick: (String) -> Unit = remember(notesById) {
            { noteId -> notesById[noteId]?.let { actionSheetNote = it } }
        }
        val onCardRestore: (String) -> Unit = remember(notesById) {
            { noteId -> notesById[noteId]?.let { restorePublicNote(it) } }
        }
        val onCardDeleteForever: (String) -> Unit = remember(notesById) {
            { noteId -> notePendingPermanentDelete = notesById[noteId] }
        }

        Scaffold(
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding().imePadding()
                ) { data ->
                    Snackbar(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .border(1.dp, AmoledPalette.Border, RoundedCornerShape(16.dp)),
                        shape = RoundedCornerShape(16.dp),
                        containerColor = AmoledPalette.CardElevated,
                        contentColor = AmoledPalette.TextPrimary,
                        action = data.visuals.actionLabel?.let { label ->
                            {
                                TextButton(onClick = { data.performAction() }) {
                                    Text(label, color = AmoledPalette.Accent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    ) {
                        Text(data.visuals.message, color = AmoledPalette.TextPrimary)
                    }
                }
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = AmoledPalette.Canvas,
            topBar = {
                PublicNotesTopBar(
                    context = context,
                    showTrashBin = showTrashBin,
                    isScrolledProvider = { isScrolled },
                    isGridMode = useGridLayout,
                    activeNotesCount = activeNotesCount,
                    trashedNotesCount = trashedNotesCount,
                    showOverflowMenu = showOverflowMenu,
                    onExitTrash = { showTrashBin = false },
                    onToggleGridMode = {
                        val next = !useGridLayout
                        useGridLayout = next
                        PublicNotesPrefs.setUseGridLayout(context, next)
                    },
                    onOverflowMenuChange = { showOverflowMenu = it },
                    onOpenLanguageDialog = {
                        selectedLanguage = AppLanguage.getLanguage(context)
                        showLanguageDialog = true
                    },
                    onExportJson = {
                        if (isLoadingNotes) return@PublicNotesTopBar
                        if (StorageRepository.hasPublicNotesReadError()) {
                            Toast.makeText(context, AppLanguage.text(context, "Could not export notes.", "تعذّر تصدير الملاحظات."), Toast.LENGTH_SHORT).show()
                            return@PublicNotesTopBar
                        }
                        runCatching { exportLauncher.launch("notes_backup.json") }.onFailure {
                            Toast.makeText(context, AppLanguage.text(context, "Could not open file picker.", "تعذّر فتح منتقي الملفات."), Toast.LENGTH_SHORT).show()
                        }
                    },
                    onImportJson = {
                        if (isLoadingNotes) return@PublicNotesTopBar
                        runCatching { importLauncher.launch(arrayOf("application/json", "*/*")) }.onFailure {
                            Toast.makeText(context, AppLanguage.text(context, "Could not open file picker.", "تعذّر فتح منتقي الملفات."), Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = !showTrashBin && !hasReadError,
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    ExtendedFloatingActionButton(
                        onClick = { createNewPublicNote() },
                        expanded = !isScrolled,
                        icon = {
                            Icon(Icons.Default.Add, contentDescription = AppLanguage.text(context, "New note", "ملاحظة جديدة"))
                        },
                        text = {
                            Text(AppLanguage.text(context, "New note", "ملاحظة جديدة"), fontWeight = FontWeight.SemiBold)
                        },
                        containerColor = AmoledPalette.Accent,
                        contentColor = AmoledPalette.OnAccent,
                        shape = RoundedCornerShape(18.dp)
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .padding(horizontal = 18.dp)
            ) {
                PublicNotesSearchAndTabsBar(
                    context = context,
                    isWideLayout = isWideLayout,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onClearSearch = { searchQuery = "" },
                    onSearchSubmit = {
                        if (isVaultUnlockProgressActive()) return@PublicNotesSearchAndTabsBar
                        val candidate = searchQuery.trim()
                        if (candidate.isNotEmpty()) {
                            scope.launch {
                                // Preserve the guarded unlock transition and pending-transfer recovery.
                                onVaultUnlockProgressChange(true)
                                val verification = withContext(Dispatchers.IO) {
                                    try {
                                        SecurityCrypto.verifyPasscode(context, candidate) to null
                                    } catch (e: Exception) {
                                        false to e
                                    }
                                }
                                if (verification.first) searchQuery = ""
                                if (!isVaultUnlockProgressActive() || !activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                                    SecurityCrypto.lockVaultSession(context)
                                    onVaultUnlockProgressChange(false)
                                    return@launch
                                }
                                if (verification.first && SecurityCrypto.hasActiveTransfers(SecurityCrypto.getActiveVaultMode())) {
                                    SecurityCrypto.lockVaultSession(context)
                                    onVaultUnlockProgressChange(false)
                                    Toast.makeText(
                                        context,
                                        AppLanguage.text(context, "Unable to complete action right now.", "تعذّر تنفيذ الإجراء الآن."),
                                        Toast.LENGTH_LONG
                                    ).show()
                                    focusManager.clearFocus()
                                } else if (verification.first) {
                                    val recovery = withContext(Dispatchers.IO) {
                                        runCatching { VaultTransferManager.recoverPending(context) }
                                    }
                                    if (recovery.isSuccess && isVaultUnlockProgressActive() && activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                                         onVaultUnlockProgressChange(false)
                                         focusManager.clearFocus()
                                         onVaultStateChange(true)
                                     } else {
                                         val wasUnlockStillActive = isVaultUnlockProgressActive()
                                         SecurityCrypto.lockVaultSession(context)
                                         onVaultUnlockProgressChange(false)
                                         if (recovery.isFailure && wasUnlockStillActive && activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                                            Toast.makeText(
                                                context,
                                                AppLanguage.text(context, "Unable to complete action right now.", "تعذّر تنفيذ الإجراء الآن."),
                                                Toast.LENGTH_LONG
                                            ).show()
                                            focusManager.clearFocus()
                                        }
                                    }
                                } else {
                                    onVaultUnlockProgressChange(false)
                                    if (verification.second != null) {
                                        Toast.makeText(
                                            context,
                                            AppLanguage.text(context, "Unable to complete action right now.", "تعذّر تنفيذ الإجراء الآن."),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                    focusManager.clearFocus()
                                }
                            }
                        } else {
                            focusManager.clearFocus()
                        }
                    },
                    matchCount = displayedNotes.size,
                    showTrashBin = showTrashBin,
                    activeNotesCount = activeNotesCount,
                    trashedNotesCount = trashedNotesCount,
                    onSelectTrashTab = { showTrashBin = it }
                )

                PublicTrashRetentionBanner(
                    context = context,
                    visible = showTrashBin,
                    hasTrashedNotes = trashedNotesCount > 0,
                    onEmptyTrashClick = { showEmptyPublicTrashDialog = true },
                    modifier = Modifier.padding(top = 10.dp)
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    if (isLoadingNotes) {
                        CircularProgressIndicator(
                            color = AmoledPalette.Accent,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else if (displayedNotes.isEmpty()) {
                        PublicNotesEmptyState(
                            context = context,
                            isTrash = showTrashBin,
                            isSearching = searchQuery.isNotBlank(),
                            hasReadError = hasReadError,
                            onCreateNote = { createNewPublicNote() },
                            onClearSearch = { searchQuery = "" },
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                            state = gridState,
                            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(if (useGridLayout) 2 else 1),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (showPinnedSections) {
                                item(
                                    key = "section_pinned",
                                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                                    contentType = "section_header"
                                ) {
                                    PublicNotesSectionHeader(
                                        pinnedLabel,
                                        isPinnedSection = true
                                    )
                                }
                                items(
                                    pinnedCardModels,
                                    key = { it.id },
                                    contentType = { if (it.inTrash) "trash_card" else if (it.isPinned) "pinned_card" else "note_card" }
                                ) { model ->
                                    PublicNoteCard(
                                        model = model,
                                        isGridMode = useGridLayout,
                                        isArabic = isArabic,
                                        pinnedLabel = pinnedLabel,
                                        untitledLabel = untitledLabel,
                                        restoreContentDescription = restoreLabel,
                                        deleteForeverContentDescription = deleteForeverLabel,
                                        onClick = onCardClick,
                                        onLongClick = onCardLongClick,
                                        onRestoreClick = onCardRestore,
                                        onDeleteForeverClick = onCardDeleteForever
                                    )
                                }
                                item(
                                    key = "section_others",
                                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                                    contentType = "section_header"
                                ) {
                                    PublicNotesSectionHeader(
                                        AppLanguage.text(context, "Others", "أخرى"),
                                        isPinnedSection = false,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                                items(
                                    otherCardModels,
                                    key = { it.id },
                                    contentType = { if (it.inTrash) "trash_card" else if (it.isPinned) "pinned_card" else "note_card" }
                                ) { model ->
                                    PublicNoteCard(
                                        model = model,
                                        isGridMode = useGridLayout,
                                        isArabic = isArabic,
                                        pinnedLabel = pinnedLabel,
                                        untitledLabel = untitledLabel,
                                        restoreContentDescription = restoreLabel,
                                        deleteForeverContentDescription = deleteForeverLabel,
                                        onClick = onCardClick,
                                        onLongClick = onCardLongClick,
                                        onRestoreClick = onCardRestore,
                                        onDeleteForeverClick = onCardDeleteForever
                                    )
                                }
                            } else {
                                items(
                                    cardModels,
                                    key = { it.id },
                                    contentType = { if (it.inTrash) "trash_card" else if (it.isPinned) "pinned_card" else "note_card" }
                                ) { model ->
                                    PublicNoteCard(
                                        model = model,
                                        isGridMode = useGridLayout,
                                        isArabic = isArabic,
                                        pinnedLabel = pinnedLabel,
                                        untitledLabel = untitledLabel,
                                        restoreContentDescription = restoreLabel,
                                        deleteForeverContentDescription = deleteForeverLabel,
                                        onClick = onCardClick,
                                        onLongClick = onCardLongClick,
                                        onRestoreClick = onCardRestore,
                                        onDeleteForeverClick = onCardDeleteForever
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        actionSheetNote?.let { sheetNote ->
            PublicNoteActionSheet(
                context = context,
                note = sheetNote,
                inTrash = showTrashBin,
                onDismiss = { actionSheetNote = null },
                onTogglePin = {
                    val target = sheetNote
                    actionSheetNote = null
                    togglePinPublicNote(target)
                },
                onMoveToTrash = {
                    val target = sheetNote
                    actionSheetNote = null
                    movePublicNoteToTrashWithUndo(target)
                },
                onRestore = {
                    val target = sheetNote
                    actionSheetNote = null
                    restorePublicNote(target)
                },
                onRequestPermanentDelete = {
                    val target = sheetNote
                    actionSheetNote = null
                    notePendingPermanentDelete = target
                }
            )
        }

        notePendingPermanentDelete?.let { note ->
            PublicPermanentDeleteDialog(
                context = context,
                noteTitle = note.title,
                onDismiss = { notePendingPermanentDelete = null },
                onConfirm = {
                    notePendingPermanentDelete = null
                    scope.launch {
                        val saved = mutatePublicNotes { current -> current.filterNot { it.id == note.id } }
                        if (!saved) Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        if (showLanguageDialog) {
            PublicLanguageDialog(
                context = context,
                selectedLanguage = selectedLanguage,
                onSelectOption = { selectedLanguage = it },
                onDismiss = { showLanguageDialog = false },
                onApply = {
                    showLanguageDialog = false
                    if (selectedLanguage != AppLanguage.getLanguage(context)) {
                        AppLanguage.setLanguage(context, selectedLanguage)
                        Locale.setDefault(Locale.forLanguageTag(selectedLanguage))
                        onLanguageChanged(selectedLanguage)
                    }
                }
            )
        }

        if (showEmptyPublicTrashDialog) {
            PublicEmptyTrashDialog(
                context = context,
                trashedCount = trashedNotesCount,
                onDismiss = { showEmptyPublicTrashDialog = false },
                onConfirm = {
                    showEmptyPublicTrashDialog = false
                    scope.launch {
                        val saved = mutatePublicNotes { current -> current.filterNot { it.isTrashed } }
                        if (!saved) Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
    }
}
