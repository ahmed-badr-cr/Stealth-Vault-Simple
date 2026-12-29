package com.stealth.vaultnotes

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

private fun daysRemainingInPublicTrash(trashedAt: Long?): Long {
    if (trashedAt == null) return 30L
    val dayMs = TimeUnit.DAYS.toMillis(1)
    val remainingMillis = (30L * dayMs) - (System.currentTimeMillis() - trashedAt)
    if (remainingMillis <= 0L) return 0L
    return ((remainingMillis + dayMs - 1L) / dayMs).coerceIn(1L, 30L)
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
        var newPasscode by remember { mutableStateOf("") }
        var confirmPasscode by remember { mutableStateOf("") }
        var showPass by remember { mutableStateOf(false) }
        var isSavingPasscode by remember { mutableStateOf(false) }
        val confirmFocusRequester = remember { FocusRequester() }

        fun submitSetupPasscode() {
            if (isSavingPasscode) return
            val cleanPass = newPasscode.trim()
            val cleanConfirm = confirmPasscode.trim()
            when {
                cleanPass.isEmpty() -> Toast.makeText(context, AppLanguage.text(context, "Please enter a passcode.", "يرجى إدخال رمز المرور."), Toast.LENGTH_SHORT).show()
                cleanPass != cleanConfirm -> Toast.makeText(context, AppLanguage.text(context, "Passcodes do not match.", "رمزا المرور غير متطابقين."), Toast.LENGTH_SHORT).show()
                else -> {
                    isSavingPasscode = true
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            try { SecurityCrypto.setPasscode(context, cleanPass); true } catch (_: Exception) { false }
                        }
                        if (saved) isFirstRun = false else {
                            isSavingPasscode = false
                            Toast.makeText(context, AppLanguage.text(context, "Could not initialize secure storage. Please try again.", "تعذّر تهيئة التخزين الآمن. حاول مرة أخرى."), Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }

        Surface(modifier = Modifier.fillMaxSize(), color = AmoledPalette.Canvas) {
            Column(
                modifier = Modifier.fillMaxSize()
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 36.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .background(AmoledPalette.AccentMuted, RoundedCornerShape(32.dp))
                        .border(1.dp, AmoledPalette.Border, RoundedCornerShape(32.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = null, tint = AmoledPalette.Accent, modifier = Modifier.size(58.dp))
                }
                Spacer(Modifier.height(30.dp))
                Text(
                    AppLanguage.text(context, "Welcome to Notes Pro", "مرحبًا بك في Notes Pro"),
                    color = AmoledPalette.TextPrimary,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    AppLanguage.text(context, "To secure your workspace, set your secret passcode now (letters, numbers, or symbols). Type it in the Search bar anytime to open your private vault.", "لتأمين مساحة العمل، أنشئ رمز المرور السري الآن (حروف أو أرقام أو رموز). اكتب الرمز في شريط البحث في أي وقت لفتح خزنتك الخاصة."),
                    color = AmoledPalette.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(32.dp))
                OutlinedTextField(
                    value = newPasscode,
                    onValueChange = { newPasscode = it },
                    label = { Text(AppLanguage.text(context, "Secret passcode", "رمز المرور السري")) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { confirmFocusRequester.requestFocus() }),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(
                                if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = AppLanguage.text(context, "Toggle visibility", "إظهار أو إخفاء رمز المرور"),
                                tint = AmoledPalette.TextSecondary
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AmoledPalette.CardElevated,
                        unfocusedContainerColor = AmoledPalette.CardElevated,
                        focusedBorderColor = AmoledPalette.Accent,
                        unfocusedBorderColor = AmoledPalette.Border,
                        focusedTextColor = AmoledPalette.TextPrimary,
                        unfocusedTextColor = AmoledPalette.TextPrimary,
                        focusedLabelColor = AmoledPalette.Accent,
                        unfocusedLabelColor = AmoledPalette.TextSecondary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = confirmPasscode,
                    onValueChange = { confirmPasscode = it },
                    label = { Text(AppLanguage.text(context, "Confirm passcode", "تأكيد رمز المرور")) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); submitSetupPasscode() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AmoledPalette.CardElevated,
                        unfocusedContainerColor = AmoledPalette.CardElevated,
                        focusedBorderColor = AmoledPalette.Accent,
                        unfocusedBorderColor = AmoledPalette.Border,
                        focusedTextColor = AmoledPalette.TextPrimary,
                        unfocusedTextColor = AmoledPalette.TextPrimary,
                        focusedLabelColor = AmoledPalette.Accent,
                        unfocusedLabelColor = AmoledPalette.TextSecondary
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(confirmFocusRequester)
                )
                Spacer(Modifier.height(26.dp))
                Button(
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmoledPalette.Accent,
                        contentColor = AmoledPalette.OnAccent,
                        disabledContainerColor = AmoledPalette.AccentMuted,
                        disabledContentColor = AmoledPalette.Accent
                    ),
                    onClick = { submitSetupPasscode() },
                    enabled = !isSavingPasscode
                ) {
                    if (isSavingPasscode) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = AmoledPalette.Accent, strokeWidth = 2.dp)
                    } else {
                        Text(AppLanguage.text(context, "Get started", "ابدأ الآن"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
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

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(snackbarData = data, containerColor = AmoledPalette.CardElevated, contentColor = AmoledPalette.TextPrimary, actionColor = AmoledPalette.Accent, shape = RoundedCornerShape(16.dp))
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = AmoledPalette.Canvas,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AmoledPalette.Chrome)
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 14.dp, top = 10.dp, bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (inTrash) AppLanguage.text(context, "Trash", "المحذوفات")
                            else AppLanguage.text(context, "My Notes", "ملاحظاتي"),
                            color = AmoledPalette.TextPrimary,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (inTrash) AppLanguage.text(context, "30-day auto-retention", "الاحتفاظ التلقائي لمدة 30 يومًا")
                            else AppLanguage.text(context, "$activeNotesCount notes in your space", "$activeNotesCount ملاحظة في مساحتك"),
                            color = AmoledPalette.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Box {
                        AmoledCircleIconButton(
                            onClick = { showOverflowMenu = true },
                            size = 42.dp
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = AppLanguage.text(context, "More options", "المزيد"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                        }
                        MaterialTheme(shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(16.dp))) {
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                modifier = Modifier
                                    .background(AmoledPalette.Card)
                                    .border(1.dp, AmoledPalette.Border, RoundedCornerShape(16.dp))
                            ) {
                            DropdownMenuItem(
                                text = { Text(AppLanguage.text(context, "App language", "لغة التطبيق"), color = AmoledPalette.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.Language, null, tint = AmoledPalette.Accent) },
                                onClick = {
                                    showOverflowMenu = false
                                    selectedLanguage = AppLanguage.getLanguage(context)
                                    showLanguageDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(AppLanguage.text(context, "Export Notes (JSON)", "تصدير الملاحظات (JSON)"), color = AmoledPalette.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.UploadFile, null, tint = AmoledPalette.Accent) },
                                enabled = !isLoadingNotes,
                                onClick = {
                                    showOverflowMenu = false
                                    if (isLoadingNotes) return@DropdownMenuItem
                                    if (StorageRepository.hasPublicNotesReadError()) {
                                        Toast.makeText(context, AppLanguage.text(context, "Could not export notes.", "تعذّر تصدير الملاحظات."), Toast.LENGTH_SHORT).show()
                                        return@DropdownMenuItem
                                    }
                                    runCatching { exportLauncher.launch("notes_backup.json") }.onFailure {
                                        Toast.makeText(context, AppLanguage.text(context, "Could not open file picker.", "تعذّر فتح منتقي الملفات."), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(AppLanguage.text(context, "Import Notes (JSON)", "استيراد الملاحظات (JSON)"), color = AmoledPalette.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.Download, null, tint = AmoledPalette.Accent) },
                                enabled = !isLoadingNotes,
                                onClick = {
                                    showOverflowMenu = false
                                    if (isLoadingNotes) return@DropdownMenuItem
                                    runCatching { importLauncher.launch(arrayOf("application/json", "*/*")) }.onFailure {
                                        Toast.makeText(context, AppLanguage.text(context, "Could not open file picker.", "تعذّر فتح منتقي الملفات."), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                            }
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (!inTrash && !hasReadError && !isLoadingNotes) {
                FloatingActionButton(
                    modifier = Modifier.navigationBarsPadding(),
                    shape = RoundedCornerShape(18.dp),
                    containerColor = AmoledPalette.Accent,
                    contentColor = AmoledPalette.OnAccent,
                    onClick = {
                        val defaultDirection = if (currentLanguage == AppLanguage.ENGLISH) "ltr" else "rtl"
                        val newNote = NoteItem(textDirection = defaultDirection)
                        newNoteId = newNote.id
                        activeNoteForEdit = newNote
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = AppLanguage.text(context, "New note", "ملاحظة جديدة"))
                }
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
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(AppLanguage.text(context, "Search notes...", "ابحث في الملاحظات..."), color = AmoledPalette.TextMuted) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AmoledPalette.TextSecondary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = AppLanguage.text(context, "Clear search", "مسح البحث"), tint = AmoledPalette.TextSecondary)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrect = false),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (isVaultUnlockProgressActive()) return@KeyboardActions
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
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AmoledPalette.CardElevated,
                    unfocusedContainerColor = AmoledPalette.CardElevated,
                    focusedBorderColor = AmoledPalette.Accent,
                    unfocusedBorderColor = AmoledPalette.Border,
                    focusedTextColor = AmoledPalette.TextPrimary,
                    unfocusedTextColor = AmoledPalette.TextPrimary,
                    focusedPlaceholderColor = AmoledPalette.TextMuted,
                    unfocusedPlaceholderColor = AmoledPalette.TextMuted,
                    cursorColor = AmoledPalette.Accent
                )
            )

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AmoledPalette.Card, RoundedCornerShape(16.dp))
                    .border(1.dp, AmoledPalette.Border, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val activeLabel = AppLanguage.text(context, "Notes", "الملاحظات")
                val trashLabel = AppLanguage.text(context, "Trash", "المحذوفات")
                listOf(
                    Triple(false, activeLabel, activeNotesCount),
                    Triple(true, trashLabel, trashedNotesCount)
                ).forEach { (trashTab, label, count) ->
                    val selected = inTrash == trashTab
                    val tint = if (trashTab) AmoledPalette.Danger else AmoledPalette.Accent
                    val fill = if (selected) {
                        if (trashTab) AmoledPalette.DangerMuted else AmoledPalette.AccentMuted
                    } else AmoledPalette.Card
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(fill, RoundedCornerShape(12.dp))
                            .combinedClickable(onClick = { showTrashBin = trashTab })
                            .padding(vertical = 11.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (trashTab) Icons.Default.DeleteOutline else Icons.Default.Description,
                            contentDescription = null,
                            tint = if (selected) tint else AmoledPalette.TextMuted,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(label, color = if (selected) tint else AmoledPalette.TextSecondary, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, fontSize = 13.sp)
                        Spacer(Modifier.width(6.dp))
                        Text(count.toString(), color = if (selected) tint else AmoledPalette.TextMuted, fontSize = 12.sp)
                    }
                }
            }

            if (inTrash && trashedNotesCount > 0) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AmoledPalette.DangerMuted, RoundedCornerShape(16.dp))
                        .border(1.dp, AmoledPalette.Danger.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                        .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(AppLanguage.text(context, "Trash retention", "مدة الاحتفاظ"), color = AmoledPalette.Danger, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(AppLanguage.text(context, "Items are automatically removed after 30 days.", "تُحذف العناصر تلقائيًا بعد 30 يومًا."), color = AmoledPalette.TextSecondary, fontSize = 11.sp)
                    }
                    TextButton(onClick = { showEmptyPublicTrashDialog = true }) {
                        Text(AppLanguage.text(context, "Empty Trash", "إفراغ السلة"), color = AmoledPalette.Danger, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            if (displayedNotes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (isLoadingNotes) {
                        CircularProgressIndicator(color = AmoledPalette.Accent)
                    } else if (readError) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AmoledCardShape,
                            border = BorderStroke(1.dp, AmoledPalette.Danger.copy(alpha = 0.45f)),
                            colors = CardDefaults.cardColors(containerColor = AmoledPalette.DangerMuted)
                        ) {
                            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = AmoledPalette.Danger, modifier = Modifier.size(34.dp))
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    AppLanguage.text(context, "Notes could not be read safely. Existing data has been protected; do not clear app data.", "تعذّرت قراءة الملاحظات بأمان. تمت حماية البيانات الحالية؛ لا تمسح بيانات التطبيق."),
                                    color = AmoledPalette.TextPrimary, fontSize = 13.sp
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = { isLoadingNotes = true; scope.launch { reloadPublicNotes() } },
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.CardElevated, contentColor = AmoledPalette.Accent),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) { Text(AppLanguage.text(context, "Retry", "إعادة المحاولة"), fontWeight = FontWeight.SemiBold) }
                            }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .background(AmoledPalette.CardElevated, RoundedCornerShape(26.dp))
                                    .border(1.dp, AmoledPalette.Border, RoundedCornerShape(26.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (inTrash) Icons.Default.DeleteOutline else Icons.Default.NoteAdd,
                                    contentDescription = null,
                                    tint = AmoledPalette.Accent,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(
                                when {
                                    searchQuery.isNotBlank() -> AppLanguage.text(context, "No matching notes", "لا توجد ملاحظات مطابقة")
                                    inTrash -> AppLanguage.text(context, "Trash is empty", "سلة المحذوفات فارغة")
                                    else -> AppLanguage.text(context, "No notes yet. Tap + to create one.", "لا توجد ملاحظات بعد. اضغط + لإنشاء ملاحظة.")
                                },
                                color = AmoledPalette.TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 92.dp + navBarBottom)
                ) {
                    items(displayedNotes, key = { it.id }) { note ->
                        Card(
                            shape = AmoledCardShape,
                            border = BorderStroke(1.dp, AmoledPalette.Border),
                            colors = CardDefaults.cardColors(containerColor = AmoledPalette.Card),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(AmoledCardShape)
                                .combinedClickable(
                                    onClick = {
                                        if (!inTrash) activeNoteForEdit = note
                                    },
                                    onLongClick = {
                                        val movingToTrash = !inTrash
                                        scope.launch {
                                            val saved = mutatePublicNotes { current ->
                                                current.map { if (it.id == note.id) {
                                                    if (movingToTrash) it.copy(isTrashed = true, trashedAt = System.currentTimeMillis())
                                                    else it.copy(isTrashed = false, trashedAt = null)
                                                } else it }
                                            }
                                            if (saved && movingToTrash) {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                val result = snackbarHostState.showSnackbar(
                                                    message = AppLanguage.text(context, "Moved to Trash (30 days)", "نُقلت إلى المحذوفات (30 يومًا)"),
                                                    actionLabel = AppLanguage.text(context, "Undo", "تراجع"), duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    val undoSaved = mutatePublicNotes { current -> current.map { if (it.id == note.id) it.copy(isTrashed = false, trashedAt = null) else it } }
                                                    if (!undoSaved) Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
                                                }
                                            } else if (saved) Toast.makeText(context, AppLanguage.text(context, "Note restored ✅", "تمت استعادة الملاحظة ✅"), Toast.LENGTH_SHORT).show()
                                            else Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = note.title.ifBlank { AppLanguage.text(context, "Untitled", "بلا عنوان") },
                                        color = AmoledPalette.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (note.isPinned && !inTrash) {
                                        Spacer(Modifier.width(8.dp))
                                        Row(
                                            modifier = Modifier
                                                .background(AmoledPalette.PinAmber.copy(alpha = 0.12f), RoundedCornerShape(50))
                                                .padding(horizontal = 9.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.PushPin, contentDescription = AppLanguage.text(context, "Pinned", "مثبّتة"), tint = AmoledPalette.PinAmber, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(AppLanguage.text(context, "Pinned", "مثبّتة"), color = AmoledPalette.PinAmber, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                val cardPreview = remember(note.id, note.updatedAt, note.plainTextPreview) {
                                    buildNoteCardPreview(note.plainTextPreview)
                                }
                                Text(
                                    text = cardPreview.ifBlank { AppLanguage.text(context, "Empty note...", "ملاحظة فارغة...") },
                                    color = AmoledPalette.TextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    val daysLeft = daysRemainingInPublicTrash(note.trashedAt)
                                    val formattedDate = remember(note.updatedAt, currentLanguage) {
                                        dateFormatter.format(Date(note.updatedAt))
                                    }
                                    Text(
                                        formattedDate + if (inTrash) AppLanguage.text(context, " • " + daysLeft + "d left", " • متبقي " + daysLeft + " يوم") else "",
                                        color = AmoledPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(1f),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                    if (inTrash) {
                                        Spacer(Modifier.width(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Row(
                                                modifier = Modifier.clip(RoundedCornerShape(50.dp))
                                                    .background(AmoledPalette.SuccessMuted, RoundedCornerShape(50.dp))
                                                    .border(1.dp, AmoledPalette.Success.copy(alpha = 0.35f), RoundedCornerShape(50.dp))
                                                    .clickable { restorePublicNote(note) }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.Restore, contentDescription = null, tint = AmoledPalette.Success, modifier = Modifier.size(13.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(AppLanguage.text(context, "Restore", "استعادة"), color = AmoledPalette.Success, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                            AmoledCircleIconButton(onClick = { notePendingPermanentDelete = note }, size = 36.dp,
                                                containerColor = AmoledPalette.DangerMuted, borderColor = AmoledPalette.Danger.copy(alpha = 0.35f)) {
                                                Icon(Icons.Default.DeleteForever, contentDescription = AppLanguage.text(context, "Delete permanently", "حذف نهائي"), tint = AmoledPalette.Danger, modifier = Modifier.size(18.dp))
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

    notePendingPermanentDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { notePendingPermanentDelete = null },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = { Text(AppLanguage.text(context, "Delete note permanently?", "حذف الملاحظة نهائيًا؟"), color = AmoledPalette.TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(AppLanguage.text(context, "This note will be permanently deleted and cannot be restored.", "سيتم حذف هذه الملاحظة نهائيًا ولن يمكن استعادتها."), color = AmoledPalette.TextSecondary) },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Danger, contentColor = AmoledPalette.OnAccent),
                    onClick = {
                        notePendingPermanentDelete = null
                        scope.launch {
                            val saved = mutatePublicNotes { current -> current.filterNot { it.id == note.id } }
                            if (!saved) Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
                        }
                    }
                ) { Text(AppLanguage.text(context, "Delete permanently", "حذف نهائي"), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { notePendingPermanentDelete = null }) {
                    Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
                }
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = {
                Text(AppLanguage.text(context, "App language", "لغة التطبيق"), color = AmoledPalette.TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selectedLanguage == AppLanguage.ARABIC) AmoledPalette.AccentMuted else AmoledPalette.CardElevated, RoundedCornerShape(14.dp))
                            .combinedClickable(onClick = { selectedLanguage = AppLanguage.ARABIC })
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedLanguage == AppLanguage.ARABIC,
                            onClick = { selectedLanguage = AppLanguage.ARABIC },
                            colors = RadioButtonDefaults.colors(selectedColor = AmoledPalette.Accent, unselectedColor = AmoledPalette.TextMuted)
                        )
                        Text("العربية", color = AmoledPalette.TextPrimary)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selectedLanguage == AppLanguage.ENGLISH) AmoledPalette.AccentMuted else AmoledPalette.CardElevated, RoundedCornerShape(14.dp))
                            .combinedClickable(onClick = { selectedLanguage = AppLanguage.ENGLISH })
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedLanguage == AppLanguage.ENGLISH,
                            onClick = { selectedLanguage = AppLanguage.ENGLISH },
                            colors = RadioButtonDefaults.colors(selectedColor = AmoledPalette.Accent, unselectedColor = AmoledPalette.TextMuted)
                        )
                        Text("English", color = AmoledPalette.TextPrimary)
                    }
                }
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent),
                    onClick = {
                        showLanguageDialog = false
                        if (selectedLanguage != AppLanguage.getLanguage(context)) {
                            // Persist and apply the in-app language immediately.
                            // Launcher label is synchronized later in MainActivity.onStop().
                            AppLanguage.setLanguage(context, selectedLanguage)
                            Locale.setDefault(Locale.forLanguageTag(selectedLanguage))
                            onLanguageChanged(selectedLanguage)
                        }
                    }
                ) {
                    Text(AppLanguage.text(context, "Apply", "تطبيق"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
                }
            }
        )
    }

    if (showEmptyPublicTrashDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyPublicTrashDialog = false },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = {
                Text(AppLanguage.text(context, "Empty Trash Permanently?", "إفراغ سلة المحذوفات نهائيًا؟"), color = AmoledPalette.TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(AppLanguage.text(context, "All trashed notes will be permanently deleted.", "سيتم حذف جميع الملاحظات الموجودة في سلة المحذوفات نهائيًا."), color = AmoledPalette.TextSecondary)
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Danger, contentColor = AmoledPalette.OnAccent),
                    onClick = {
                        showEmptyPublicTrashDialog = false
                        scope.launch {
                            val saved = mutatePublicNotes { current -> current.filterNot { it.isTrashed } }
                            if (!saved) Toast.makeText(context, AppLanguage.text(context, "Could not update notes.", "تعذّر تحديث الملاحظات."), Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(AppLanguage.text(context, "Delete All", "حذف الكل"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyPublicTrashDialog = false }) {
                    Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
                }
            }
        )
    }
}
