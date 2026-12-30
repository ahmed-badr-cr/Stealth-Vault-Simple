package com.stealth.vaultnotes

import android.annotation.SuppressLint
import androidx.activity.ComponentActivity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Log
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max

@Composable
private fun EditorToolbarPillButton(
    onClick: () -> Unit, isActive: Boolean = false, enabled: Boolean = true,
    minWidth: Dp = 36.dp, horizontalPadding: Dp = 0.dp, modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier.defaultMinSize(minWidth = minWidth).height(36.dp)
        .clip(AmoledPillShape)
        .background(if (isActive) AmoledPalette.AccentMuted else Color.Transparent)
        .alpha(if (enabled) 1f else 0.45f)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = horizontalPadding), contentAlignment = Alignment.Center, content = content)
}

private val DANGEROUS_TAGS = listOf(
    "script", "style", "iframe", "object", "embed", "meta", "base",
    "svg", "math", "details", "form", "link", "template", "noscript", "applet", "frame", "frameset"
)
private val DANGEROUS_TAG_PAIR_REGEXES = DANGEROUS_TAGS.associateWith { tag ->
    Regex("""(?is)<$tag\b[^>]*>.*?</$tag\s*>""")
}
private val DANGEROUS_TAG_SINGLE_REGEXES = DANGEROUS_TAGS.associateWith { tag ->
    Regex("""(?is)</?$tag\b[^>]*?/?>""")
}
private val EVENT_HANDLER_REGEX = Regex("""(?is)([\s/"'])(?:on[a-z]+|srcdoc)\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)""")
private val DANGEROUS_QUOTED_URI_REGEX = Regex("""(?is)\b(href|src|action|formaction|xlink:href)\s*=\s*(["'])\s*(?:j\s*a\s*v\s*a\s*s\s*c\s*r\s*i\s*p\s*t\s*:|v\s*b\s*s\s*c\s*r\s*i\s*p\s*t\s*:|data\s*:\s*(?:text/html|image/svg\+xml)|&#)[^"']*\2""")
private val DANGEROUS_UNQUOTED_URI_REGEX = Regex("""(?is)\b(href|src|action|formaction|xlink:href)\s*=\s*(?:javascript:|vbscript:|data\s*:\s*(?:text/html|image/svg\+xml)|&#)[^\s>]*""")
private val SCRIPT_STYLE_STRIP_REGEX = Regex("(?is)<(script|style)[^>]*>.*?</\\1>")
private val HTML_TAG_STRIP_REGEX = Regex("(?is)<[^>]*>")
private val EMBEDDED_CONTENT_REGEX = Regex("(?is)<(img|video|audio|iframe|object|embed|svg|canvas)\\b")
private val NOTE_BASE_URL_SAFE_CHARS = Regex("[^A-Za-z0-9._-]")

internal fun buildNoteBaseUrl(noteId: String): String {
    val safeId = NOTE_BASE_URL_SAFE_CHARS.replace(noteId.trim(), "_").ifBlank { "note" }
    return "https://note.local/$safeId/"
}

internal fun hasMeaningfulHtmlOrText(html: String, plainText: String): Boolean {
    if (plainText.isNotBlank()) return true
    if (html.isBlank()) return false
    if (EMBEDDED_CONTENT_REGEX.containsMatchIn(html)) return true
    val htmlText = html
        .replace(SCRIPT_STYLE_STRIP_REGEX, " ")
        .replace(HTML_TAG_STRIP_REGEX, " ")
        .replace("&nbsp;", " ")
        .replace("&#160;", " ")
        .trim()
    return htmlText.isNotBlank()
}

internal fun sanitizeEditorHtml(raw: String): String {
    if (raw.isEmpty()) return ""
    var safe = raw
    if (safe.contains('<')) {
        var pass = 0
        while (pass < 12) {
            val previous = safe
            DANGEROUS_TAGS.forEach { tag ->
                if (safe.contains("<$tag", ignoreCase = true) || safe.contains("</$tag", ignoreCase = true)) {
                    safe = safe.replace(DANGEROUS_TAG_PAIR_REGEXES.getValue(tag), " ")
                    safe = safe.replace(DANGEROUS_TAG_SINGLE_REGEXES.getValue(tag), " ")
                }
            }
            pass++
            if (safe == previous) break
        }
    }
    if (safe.contains('=')) {
        var attrPass = 0
        while (attrPass < 5) {
            val previous = safe
            safe = safe.replace(EVENT_HANDLER_REGEX, "$1")
            attrPass++
            if (safe == previous) break
        }
        if (safe.contains(':') || safe.contains("&#")) {
            safe = safe.replace(DANGEROUS_QUOTED_URI_REGEX, "$1=\"#\"")
            safe = safe.replace(DANGEROUS_UNQUOTED_URI_REGEX, "$1=\"#\"")
        }
    }
    return safe
}

internal fun combineClipboardHtmlItems(
    items: List<Pair<String?, String?>>,
    maxLength: Int = 250_000
): String {
    if (items.isEmpty() || maxLength <= 0 || items.none { !it.first.isNullOrBlank() }) {
        return ""
    }
    val sb = StringBuilder()
    for ((html, plain) in items) {
        if (!html.isNullOrBlank()) {
            if (sb.length + html.length > maxLength) return ""
            sb.append(html)
        } else if (!plain.isNullOrEmpty()) {
            val lines = plain.replace("\r\n", "\n").replace('\r', '\n').split('\n')
            for (line in lines) {
                if (line.isEmpty()) {
                    if (sb.length + 15 > maxLength) return ""
                    sb.append("<div><br></div>")
                } else {
                    val escaped = line
                        .replace("&", "&amp;")
                        .replace("<", "&lt;")
                        .replace(">", "&gt;")
                    if (sb.length + escaped.length + 11 > maxLength) return ""
                    sb.append("<div>").append(escaped).append("</div>")
                }
            }
        }
        if (sb.length > maxLength) return ""
    }
    return sb.toString()
}

internal fun normalizeClipboardComparisonText(raw: String?): String {
    if (raw.isNullOrEmpty()) return ""
    return raw
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace('\u00A0', ' ')
        .trim()
}

internal data class InternalClipboardSnapshot(
    val html: String,
    val normalizedPlainText: String,
    val scope: String,
    val sessionGeneration: Long
)

internal object InternalNoteClipboard {
    const val MAX_HTML_LEN = 250_000
    const val MAX_PLAIN_LEN = 50_000

    private val lock = Any()
    private var snapshot: InternalClipboardSnapshot? = null

    fun store(
        html: String,
        plainText: String,
        isPrivateNote: Boolean,
        vaultMode: VaultMode,
        sessionGeneration: Long,
        isVaultUnlocked: Boolean
    ) {
        if (html.isBlank()) return
        val normalizedPlain = normalizeClipboardComparisonText(plainText)
        if (normalizedPlain.isEmpty()) return
        if (html.length > MAX_HTML_LEN || normalizedPlain.length > MAX_PLAIN_LEN) return
        if (isPrivateNote && !isVaultUnlocked) return
        val safeHtml = sanitizeEditorHtml(html)
        if (safeHtml.isBlank() || safeHtml.length > MAX_HTML_LEN) return
        val scope = if (isPrivateNote) vaultMode.name else "PUBLIC"
        val gen = if (isPrivateNote) sessionGeneration else -1L
        synchronized(lock) {
            snapshot = InternalClipboardSnapshot(
                html = safeHtml,
                normalizedPlainText = normalizedPlain,
                scope = scope,
                sessionGeneration = gen
            )
        }
    }

    fun resolveHtml(
        pastedPlainText: String?,
        systemClipboardPlainText: String?,
        requireSystemMatch: Boolean,
        isPrivateNote: Boolean,
        vaultMode: VaultMode,
        sessionGeneration: Long,
        isVaultUnlocked: Boolean
    ): String {
        val normalizedPasted = normalizeClipboardComparisonText(pastedPlainText)
        if (normalizedPasted.isEmpty()) return ""
        synchronized(lock) {
            val current = snapshot ?: return ""
            if (current.scope != "PUBLIC") {
                if (!isVaultUnlocked || current.sessionGeneration != sessionGeneration) {
                    snapshot = null
                    return ""
                }
                if (!isPrivateNote || current.scope != vaultMode.name) {
                    return ""
                }
            }
            if (current.normalizedPlainText != normalizedPasted) return ""
            if (requireSystemMatch) {
                val normalizedSystem = normalizeClipboardComparisonText(systemClipboardPlainText)
                if (normalizedSystem.isNotEmpty() && normalizedSystem != normalizedPasted) {
                    return ""
                }
            }
            return current.html
        }
    }

    fun clear() {
        synchronized(lock) {
            snapshot = null
        }
    }
}

internal data class NoteSavedSnapshot(
    val title: String,
    val htmlContent: String,
    val plainText: String,
    val isPinned: Boolean,
    val textDirection: String
)

internal fun hasNoteEditorChanges(
    saved: NoteSavedSnapshot,
    currentTitle: String,
    currentHtml: String,
    currentPlainText: String,
    currentIsPinned: Boolean,
    currentTextDirection: String,
    bodyEditedInSession: Boolean
): Boolean {
    if (currentTitle != saved.title) return true
    if (currentIsPinned != saved.isPinned) return true
    if (currentTextDirection != saved.textDirection) return true
    if (!bodyEditedInSession) return false
    return currentHtml != saved.htmlContent || currentPlainText != saved.plainText
}

private fun formatReadingTime(context: Context, seconds: Int): String {
    val value = seconds.coerceAtLeast(0)
    if (value < 60) return AppLanguage.text(context, "~" + value + "s", "نحو " + value + "ث")
    val minutes = value / 60
    val remainder = value % 60
    val english = if (remainder == 0) "~" + minutes + "m" else "~" + minutes + "m " + remainder + "s"
    val arabic = if (remainder == 0) "نحو " + minutes + "د" else "نحو " + minutes + "د " + remainder + "ث"
    return AppLanguage.text(context, english, arabic)
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    activity: ComponentActivity,
    printContext: Context,
    note: NoteItem,
    onSave: suspend (NoteItem) -> Unit,
    onBack: () -> Unit,
    isPrivateNote: Boolean = false,
    discardIfEmpty: Boolean = false,
    onPickerStateChange: (Boolean) -> Unit = {},
    onMoveToTrash: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saveMutex = remember(note.id) { Mutex() }

    val initialDirection = remember(note.id) { if (note.textDirection == "ltr") "ltr" else "rtl" }
    var title by remember(note.id) { mutableStateOf(note.title) }
    var wordCount by remember(note.id) { mutableIntStateOf(countWordsFast(note.plainTextPreview)) }
    var charCount by remember(note.id) { mutableIntStateOf(note.plainTextPreview.length) }
    var hasBodyContent by remember(note.id) { mutableStateOf(hasMeaningfulHtmlOrText(note.htmlContent, note.plainTextPreview)) }
    var isPinned by remember(note.id) { mutableStateOf(note.isPinned) }
    var fontSizeLevel by remember(note.id) { mutableIntStateOf(3) } // 1 (min) to 7 (max)
    var showColorPickerForText by remember(note.id) { mutableStateOf(false) }
    var showHighlightPicker by remember(note.id) { mutableStateOf(false) }
    var showImageSourceDialog by remember(note.id) { mutableStateOf(false) }
    var showPrivatePdfWarning by remember(note.id) { mutableStateOf(false) }
    var textDirection by remember(note.id) { mutableStateOf(initialDirection) }
    var alignState by remember(note.id) { mutableIntStateOf(if (initialDirection == "ltr") 2 else 0) } // 0: Right, 1: Center, 2: Left
    var isBoldActive by remember(note.id) { mutableStateOf(false) }
    var isItalicActive by remember(note.id) { mutableStateOf(false) }
    var isUnderlineActive by remember(note.id) { mutableStateOf(false) }
    var isBulletListActive by remember(note.id) { mutableStateOf(false) }
    var isStrikeActive by remember(note.id) { mutableStateOf(false) }
    var isNumberedListActive by remember(note.id) { mutableStateOf(false) }
    var isChecklistActive by remember(note.id) { mutableStateOf(false) }
    var isSaving by remember(note.id) { mutableStateOf(false) }
    val mainHandler = remember(note.id) { Handler(Looper.getMainLooper()) }

    var hasBeenPersisted by remember(note.id) { mutableStateOf(!discardIfEmpty) }

    var webViewRef by remember(note.id) { mutableStateOf<WebView?>(null) }
    val initialSafeHtml = remember(note.id) { sanitizeEditorHtml(note.htmlContent) }
    val latestHtml = remember(note.id) { AtomicReference(initialSafeHtml) }
    val latestPlainText = remember(note.id) { AtomicReference(note.plainTextPreview) }
    val latestEditRevision = remember(note.id) { AtomicLong(0L) }
    val lastSavedSnapshot = remember(note.id) {
        AtomicReference(
            NoteSavedSnapshot(
                title = note.title,
                htmlContent = initialSafeHtml,
                plainText = note.plainTextPreview,
                isPinned = note.isPinned,
                textDirection = initialDirection
            )
        )
    }
    val hasBodyChangesSinceSave = remember(note.id) { AtomicBoolean(false) }
    val isMovingToTrash = remember(note.id) { AtomicBoolean(false) }
    val isDisposed = remember(note.id) { AtomicBoolean(false) }
    val isWebViewDestroyed = remember(note.id) { AtomicBoolean(false) }

    fun notifyPrivateInteraction() {
        if (isPrivateNote) {
            (activity as? MainActivity)?.notifyVaultInteraction()
        }
    }

    fun encodeBitmapToBase64AndInsert(bmp: Bitmap) {
        scope.launch {
            var scaledBitmap: Bitmap? = null
            try {
                val base64 = withContext(Dispatchers.Default) {
                    val maxDim = max(bmp.width, bmp.height)
                    val scaled = if (maxDim > 1080) {
                        val ratio = 1080f / maxDim.toFloat()
                        Bitmap.createScaledBitmap(
                            bmp,
                            (bmp.width * ratio).toInt().coerceAtLeast(1),
                            (bmp.height * ratio).toInt().coerceAtLeast(1),
                            true
                        )
                    } else bmp
                    scaledBitmap = scaled
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
                if (!isDisposed.get()) {
                    webViewRef?.evaluateJavascript("insertBase64Image('data:image/jpeg;base64,$base64');", null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(context, AppLanguage.text(context, "Could not insert selected image.", "تعذّر إدراج الصورة المحددة."), Toast.LENGTH_SHORT).show()
            } finally {
                scaledBitmap?.takeIf { it !== bmp && !it.isRecycled }?.recycle()
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    // إدراج صورة من المعرض عبر SAF
    val galleryImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        onPickerStateChange(false)
        uri?.let {
            scope.launch {
                var decodedBitmap: Bitmap? = null
                var handedOff = false
                try {
                    val bmp = withContext(Dispatchers.IO) {
                        val decoded = try {
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            context.contentResolver.openInputStream(it)?.use { s ->
                                BitmapFactory.decodeStream(s, null, bounds)
                            }
                            var sample = 1
                            while (bounds.outWidth / sample > 1280 || bounds.outHeight / sample > 1280) {
                                sample *= 2
                            }
                            val bitmap = context.contentResolver.openInputStream(it)?.use { s ->
                                BitmapFactory.decodeStream(s, null, BitmapFactory.Options().apply { inSampleSize = sample })
                            }
                            if (bitmap != null) {
                                val orientation = runCatching {
                                    context.contentResolver.openInputStream(it)?.use { exifStream ->
                                        ExifInterface(exifStream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                                    } ?: ExifInterface.ORIENTATION_NORMAL
                                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                                val matrix = Matrix()
                                when (orientation) {
                                    ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                                    ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                                    ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                                    ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.preScale(-1f, 1f); matrix.postRotate(90f) }
                                    ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.preScale(-1f, 1f); matrix.postRotate(270f) }
                                }
                                if (!matrix.isIdentity) {
                                    val oriented = try {
                                        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                                    } catch (error: Exception) {
                                        if (!bitmap.isRecycled) bitmap.recycle()
                                        throw error
                                    }
                                    if (oriented !== bitmap && !bitmap.isRecycled) bitmap.recycle()
                                    oriented
                                } else bitmap
                            } else null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        decodedBitmap = decoded
                        decoded
                    }
                    if (bmp != null) {
                        handedOff = true
                        encodeBitmapToBase64AndInsert(bmp)
                    } else {
                        Toast.makeText(context, AppLanguage.text(context, "Could not load selected image.", "تعذّر تحميل الصورة المحددة."), Toast.LENGTH_SHORT).show()
                    }
                } finally {
                    if (!handedOff) {
                        withContext(NonCancellable + Dispatchers.IO) {
                            decodedBitmap?.takeIf { !it.isRecycled }?.recycle()
                        }
                    }
                }
            }
        }
    }

    // التقاط صورة جديدة بالكاميرا مباشرة بدون أذونات تخزين دائمة
    val cameraImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        onPickerStateChange(false)
        if (bitmap != null) {
            encodeBitmapToBase64AndInsert(bitmap)
        }
    }

    fun buildUpdatedNote(): NoteItem = note.copy(
        title = title.ifBlank { AppLanguage.text(context, "Untitled note", "ملاحظة بلا عنوان") },
        htmlContent = sanitizeEditorHtml(latestHtml.get()),
        plainTextPreview = latestPlainText.get(),
        drawingPathsJson = note.drawingPathsJson,
        isPinned = isPinned,
        textDirection = textDirection,
        updatedAt = System.currentTimeMillis()
    )

    fun hasMeaningfulContent(): Boolean =
        title.isNotBlank() ||
            hasBodyContent ||
            hasMeaningfulHtmlOrText(latestHtml.get(), latestPlainText.get())

    fun cleanupWebView(target: WebView? = webViewRef) {
        isDisposed.set(true)
        mainHandler.removeCallbacksAndMessages(null)
        val view = target ?: return
        if (!isWebViewDestroyed.compareAndSet(false, true)) return
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
        }
        runCatching { view.clearFocus() }
        runCatching { view.stopLoading() }
        runCatching { view.removeJavascriptInterface("AndroidBridge") }
        runCatching { view.loadUrl("about:blank") }
        runCatching { view.clearHistory() }
        runCatching { view.clearFormData() }
        runCatching { view.removeAllViews() }
        runCatching { (view.parent as? ViewGroup)?.removeView(view) }
        runCatching { view.destroy() }
        if (webViewRef === view) {
            webViewRef = null
        }
    }

    fun hasUnsavedChanges(): Boolean = hasNoteEditorChanges(
        saved = lastSavedSnapshot.get(),
        currentTitle = title,
        currentHtml = latestHtml.get(),
        currentPlainText = latestPlainText.get(),
        currentIsPinned = isPinned,
        currentTextDirection = textDirection,
        bodyEditedInSession = hasBodyChangesSinceSave.get()
    )

    fun recordSavedSnapshot(savedNote: NoteItem, savedTitle: String, savedRevision: Long) {
        lastSavedSnapshot.set(
            NoteSavedSnapshot(
                title = savedTitle,
                htmlContent = savedNote.htmlContent,
                plainText = savedNote.plainTextPreview,
                isPinned = savedNote.isPinned,
                textDirection = savedNote.textDirection
            )
        )
        if (latestEditRevision.get() == savedRevision) {
            hasBodyChangesSinceSave.set(false)
        }
        val editorView = webViewRef
        if (editorView != null && !isDisposed.get()) {
            editorView.evaluateJavascript(
                "if (typeof markEditorSaved === 'function') markEditorSaved($savedRevision);",
                null
            )
        }
    }

    fun flushWebViewWithTimeout(action: () -> Unit) {
        val editorView = webViewRef
        if (editorView == null || isDisposed.get()) {
            action()
            return
        }
        val completed = AtomicBoolean(false)
        val timeoutRunnable = Runnable {
            if (completed.compareAndSet(false, true)) {
                action()
            }
        }
        mainHandler.postDelayed(timeoutRunnable, 2500L)
        try {
            editorView.evaluateJavascript(
                "(function(){ if (typeof flushEditorChanges === 'function') flushEditorChanges(); return true; })();"
            ) {
                mainHandler.removeCallbacks(timeoutRunnable)
                if (completed.compareAndSet(false, true)) {
                    action()
                }
            }
        } catch (_: Exception) {
            mainHandler.removeCallbacks(timeoutRunnable)
            if (completed.compareAndSet(false, true)) {
                action()
            }
        }
    }

    fun persistAndExitAfterFlush() {
        scope.launch {
            saveMutex.withLock {
                try {
                    if (isMovingToTrash.get()) return@withLock
                    if (discardIfEmpty && !hasBeenPersisted && !hasMeaningfulContent()) { onBack(); return@withLock }
                    if (hasBeenPersisted && !hasUnsavedChanges()) { onBack(); return@withLock }
                    val capturedTitle = title
                    val capturedRev = latestEditRevision.get()
                    val updated = buildUpdatedNote()
                    onSave(updated); hasBeenPersisted = true; recordSavedSnapshot(updated, capturedTitle, capturedRev)
                    Toast.makeText(context, AppLanguage.text(context, "Note saved successfully ✅", "تم حفظ الملاحظة بنجاح ✅"), Toast.LENGTH_SHORT).show()
                    onBack()
                } catch (e: CancellationException) { throw e
                } catch (_: Exception) {
                    Toast.makeText(context, AppLanguage.text(context, "Could not save note. Please try again.", "تعذّر حفظ الملاحظة. حاول مرة أخرى."), Toast.LENGTH_LONG).show()
                } finally { isSaving = false }
            }
        }
    }
    fun saveInPlace() {
        if (isSaving || isMovingToTrash.get()) return
        isSaving = true
        notifyPrivateInteraction()
        val persist: () -> Unit = {
            scope.launch {
                saveMutex.withLock {
                    try {
                        if (isMovingToTrash.get()) return@withLock
                        if (hasBeenPersisted && !hasUnsavedChanges()) {
                            Toast.makeText(context, AppLanguage.text(context, "Note saved ✅", "تم حفظ الملاحظة ✅"), Toast.LENGTH_SHORT).show()
                            return@withLock
                        }
                        val capturedTitle = title
                        val capturedRev = latestEditRevision.get()
                        val updated = buildUpdatedNote()
                        onSave(updated); hasBeenPersisted = true; recordSavedSnapshot(updated, capturedTitle, capturedRev)
                        Toast.makeText(context, AppLanguage.text(context, "Note saved ✅", "تم حفظ الملاحظة ✅"), Toast.LENGTH_SHORT).show()
                    } catch (e: CancellationException) { throw e
                    } catch (_: Exception) {
                        Toast.makeText(context, AppLanguage.text(context, "Could not save note. Please try again.", "تعذّر حفظ الملاحظة. حاول مرة أخرى."), Toast.LENGTH_LONG).show()
                    } finally { isSaving = false }
                }
            }
        }
        flushWebViewWithTimeout(persist)
    }
    fun saveAndExit() {
        if (isSaving || isMovingToTrash.get()) return
        isSaving = true
        flushWebViewWithTimeout { persistAndExitAfterFlush() }
    }


    fun launchPdfExport() {
        val editorView = webViewRef
        if (editorView == null || isDisposed.get()) {
            Toast.makeText(context, AppLanguage.text(context, "The editor is not ready for PDF export.", "المحرر غير جاهز لتصدير PDF."), Toast.LENGTH_SHORT).show()
            return
        }

        val displayTitle = title.trim()
        val printTitle = displayTitle
            .ifBlank { "Note" }
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .take(80)
        val quotedPrintTitle = org.json.JSONObject.quote(displayTitle)

        onPickerStateChange(true)
        val printStarted = AtomicBoolean(false)
        val startPrintJob: (Boolean) -> Unit = { ready ->
            if (printStarted.compareAndSet(false, true)) {
                try {
                    if (!ready || isDisposed.get() || activity.isFinishing || activity.isDestroyed) {
                        throw IllegalStateException("The activity is no longer active.")
                    }
                    val printManager = printContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                        ?: throw IllegalStateException("Print service is unavailable.")
                    val printAttributes = PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .setMinMargins(PrintAttributes.Margins(250, 250, 250, 250))
                        .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                        .build()

                    onPickerStateChange(true)
                    printManager.print(
                        printTitle,
                        editorView.createPrintDocumentAdapter(printTitle),
                        printAttributes
                    )
                    Toast.makeText(
                        context,
                        AppLanguage.text(context, "Choose Save as PDF in the print screen to save this note.", "اختر «حفظ بتنسيق PDF» من شاشة الطباعة لحفظ هذه الملاحظة."),
                        Toast.LENGTH_LONG
                    ).show()
                } catch (error: Exception) {
                    onPickerStateChange(false)
                    Log.e("NotesPrint", "Failed to start A4 PDF export", error)
                    CrashReportManager.recordEvent(context, "PDF print export failed", error)
                    val message = AppLanguage.text(
                        context,
                        "Could not prepare the PDF for printing. Please try again.",
                        "تعذّر تجهيز ملف PDF للطباعة. حاول مرة أخرى."
                    )
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        }
        val printTimeout = Runnable { startPrintJob(false) }
        mainHandler.postDelayed(printTimeout, 3000L)
        editorView.evaluateJavascript(
            """
            (function() {
                if (typeof flushEditorChanges === 'function') flushEditorChanges();
                var titleText = $quotedPrintTitle;
                var heading = document.getElementById('pdf-print-title');
                if (titleText && titleText.trim().length > 0) {
                    if (!heading) {
                        heading = document.createElement('h1');
                        heading.id = 'pdf-print-title';
                        document.body.insertBefore(heading, document.getElementById('editor'));
                    }
                    heading.textContent = titleText;
                    heading.setAttribute('dir', document.documentElement.getAttribute('dir') || 'rtl');
                } else if (heading) {
                    heading.remove();
                }
                var style = document.getElementById('pdf-print-style');
                if (!style) {
                    style = document.createElement('style');
                    style.id = 'pdf-print-style';
                    document.head.appendChild(style);
                }
                style.textContent = '#pdf-print-title { display: none; }' +
                    '@page { size: A4; margin: 12mm; }' +
                    '@media print {' +
                    'html, body { background: #ffffff !important; color: #111111 !important; padding: 0 !important; margin: 0 !important; min-height: 0 !important; }' +
                    '#pdf-print-title { display: block !important; color: #111111 !important; font-size: 20px !important; font-weight: 700 !important; margin: 0 0 12px 0 !important; padding-bottom: 8px !important; border-bottom: 1px solid #d0d7de !important; }' +
                    '#editor { background: #ffffff !important; color: #111111 !important; min-height: 0 !important; outline: none !important; }' +
                    'font[color="#F4F7FA" i], span[style*="#f4f7fa" i], span[style*="244, 247, 250"] { color: #111111 !important; }' +
                    '[style*="#6B4E08" i], [style*="107, 78, 8"] { background-color: #FEF08A !important; color: #111111 !important; }' +
                    '[style*="#0E4A6B" i], [style*="14, 74, 107"] { background-color: #BAE6FD !important; color: #111111 !important; }' +
                    '[style*="#5E1C2B" i], [style*="94, 28, 43"] { background-color: #FECDD3 !important; color: #111111 !important; }' +
                    '[style*="#134E3A" i], [style*="19, 78, 58"] { background-color: #A7F3D0 !important; color: #111111 !important; }' +
                    '[style*="#3B2667" i], [style*="59, 38, 103"] { background-color: #DDD6FE !important; color: #111111 !important; }' +
                    '[style*="#2E3545" i], [style*="46, 53, 69"] { background-color: #E2E8F0 !important; color: #111111 !important; }' +
                    'mark, span[style*="background"] { color: #111111 !important; -webkit-print-color-adjust: exact; print-color-adjust: exact; }' +
                    'blockquote { color: #334155 !important; background: #f1f5f9 !important; border-inline-start-color: #0284c7 !important; }' +
                    'pre, code { background: #f1f5f9 !important; color: #111111 !important; border-color: #cbd5e1 !important; }' +
                    'th, td { border-color: #cbd5e1 !important; }' +
                    'th { background: #f1f5f9 !important; }' +
                    'a { color: #0369a1 !important; }' +
                    '#editor * { -webkit-print-color-adjust: exact; print-color-adjust: exact; }' +
                    'img { max-width: 100% !important; height: auto !important; break-inside: avoid; }' +
                    '.todo-item { break-inside: avoid; }' +
                    '}';
                return true;
            })();
            """.trimIndent()
        ) {
            mainHandler.removeCallbacks(printTimeout)
            startPrintJob(true)
        }
    }

    // Save the note automatically when the device back button is pressed.
    BackHandler { saveAndExit() }

    DisposableEffect(note.id) {
        onDispose {
            cleanupWebView(webViewRef)
        }
    }

    // Flush unsaved private note edits using a key captured synchronously BEFORE
    // MainActivity locks the session (auto-lock, panic lock, or onStop backgrounding).
    val flushPrivateNoteBeforeLock by rememberUpdatedState {
        if (!isPrivateNote || isSaving || isMovingToTrash.get() || !SecurityCrypto.isVaultSessionUnlocked()) return@rememberUpdatedState
        if ((discardIfEmpty && !hasBeenPersisted && !hasMeaningfulContent()) || (hasBeenPersisted && !hasUnsavedChanges())) {
            return@rememberUpdatedState
        }
        val capturedScope = runCatching { SecurityCrypto.activeTransferScope() }.getOrNull() ?: return@rememberUpdatedState
        val capturedTitle = title
        val capturedRev = latestEditRevision.get()
        val updated = buildUpdatedNote().copy(isSecret = true)
        val appContext = context.applicationContext
        hasBeenPersisted = true
        recordSavedSnapshot(updated, capturedTitle, capturedRev)
        activity.lifecycleScope.launch(NonCancellable + Dispatchers.IO) {
            saveMutex.withLock {
                StorageRepository.upsertSecretNoteWithKey(appContext, updated, capturedScope.key, capturedScope.mode)
            }
        }
    }

    DisposableEffect(activity, note.id, isPrivateNote) {
        val mainActivity = activity as? MainActivity
        if (isPrivateNote) {
            mainActivity?.registerPrivateNoteLockFlush { flushPrivateNoteBeforeLock() }
        }
        onDispose {
            if (isPrivateNote) {
                mainActivity?.registerPrivateNoteLockFlush(null)
            }
        }
    }

    // Preserve the current note before the activity is paused (for example, when
    // opening a file picker or leaving the app). Capture the vault key synchronously
    // on pause so a subsequent onStop() lock cannot drop the in-flight private save.
    val saveDraftOnPause by rememberUpdatedState {
        if (isSaving || isMovingToTrash.get() || isDisposed.get() || (isPrivateNote && !SecurityCrypto.isVaultSessionUnlocked())) return@rememberUpdatedState
        val capturedPrivateScope = if (isPrivateNote) {
            runCatching { SecurityCrypto.activeTransferScope() }.getOrNull()
        } else null
        val persistDraft: () -> Unit = {
            if (!isMovingToTrash.get() && (!discardIfEmpty || hasBeenPersisted || hasMeaningfulContent()) && (!hasBeenPersisted || hasUnsavedChanges())) {
                val capturedTitle = title
                val capturedRev = latestEditRevision.get()
                val updated = buildUpdatedNote()
                val appContext = context.applicationContext
                activity.lifecycleScope.launch(NonCancellable) {
                    saveMutex.withLock {
                        try {
                            if (isMovingToTrash.get()) return@withLock
                            if (hasBeenPersisted && !hasUnsavedChanges()) return@withLock
                            if (isPrivateNote && !SecurityCrypto.isVaultSessionUnlocked()) {
                                val scopeForSave = capturedPrivateScope ?: return@withLock
                                val savedWithKey = withContext(Dispatchers.IO) {
                                    StorageRepository.upsertSecretNoteWithKey(appContext, updated.copy(isSecret = true), scopeForSave.key, scopeForSave.mode)
                                }
                                if (savedWithKey) {
                                    hasBeenPersisted = true
                                    recordSavedSnapshot(updated, capturedTitle, capturedRev)
                                }
                                return@withLock
                            }
                            onSave(updated); hasBeenPersisted = true; recordSavedSnapshot(updated, capturedTitle, capturedRev)
                        } catch (_: VaultSessionLockedException) {
                            if (isPrivateNote && capturedPrivateScope != null) {
                                val savedWithKey = withContext(Dispatchers.IO) {
                                    StorageRepository.upsertSecretNoteWithKey(appContext, updated.copy(isSecret = true), capturedPrivateScope.key, capturedPrivateScope.mode)
                                }
                                if (savedWithKey) {
                                    hasBeenPersisted = true
                                    recordSavedSnapshot(updated, capturedTitle, capturedRev)
                                }
                            }
                        } catch (_: CancellationException) {
                        } catch (_: Exception) {
                            Toast.makeText(context, AppLanguage.text(context, "Could not auto-save this note. Reopen it and try saving again.", "تعذّر الحفظ التلقائي لهذه الملاحظة. افتحها مجددًا وحاول الحفظ."), Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
        flushWebViewWithTimeout(persistDraft)
    }
    DisposableEffect(activity, note.id) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> saveDraftOnPause()
                Lifecycle.Event.ON_RESUME -> onPickerStateChange(false)
                else -> Unit
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    val readingTimeSec = remember(wordCount) {
        if (wordCount == 0) 0 else ((wordCount / 200.0) * 60).toInt().coerceAtLeast(1)
    }
    val defaultAlignForDirection = if (textDirection == "rtl") 0 else 2
    fun closePickers() {
        showColorPickerForText = false
        showHighlightPicker = false
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = AmoledPalette.Canvas,
        topBar = {
            Column {
                TopAppBar(
                    modifier = Modifier.statusBarsPadding(),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = AmoledPalette.Chrome),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(AppLanguage.text(context, if (isPrivateNote) "Private Note" else "Note", if (isPrivateNote) "ملاحظة خاصة" else "ملاحظة"), color = AmoledPalette.TextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (isPinned) {
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Default.PushPin, contentDescription = AppLanguage.text(context, "Pinned", "مثبّتة"), tint = AmoledPalette.PinAmber, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    navigationIcon = {
                        AmoledCircleIconButton(
                            onClick = { saveAndExit() },
                            enabled = !isSaving,
                            modifier = Modifier.padding(start = 8.dp),
                            size = 38.dp
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = AppLanguage.text(context, "Back", "رجوع"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                        }
                    },
                    actions = {
                        var showNoteOptions by remember(note.id) { mutableStateOf(false) }
                        Row(
                            modifier = Modifier.padding(end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AmoledCircleIconButton(onClick = { webViewRef?.evaluateJavascript("runEditorCommand('undo');", null) }, size = 38.dp) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = AppLanguage.text(context, "Undo", "تراجع"), tint = AmoledPalette.TextSecondary, modifier = Modifier.size(20.dp))
                            }
                            AmoledCircleIconButton(onClick = { webViewRef?.evaluateJavascript("runEditorCommand('redo');", null) }, size = 38.dp) {
                                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = AppLanguage.text(context, "Redo", "إعادة"), tint = AmoledPalette.TextSecondary, modifier = Modifier.size(20.dp))
                            }
                            AmoledCircleIconButton(onClick = { saveInPlace() }, enabled = !isSaving, size = 38.dp, containerColor = AmoledPalette.AccentMuted, borderColor = AmoledPalette.Accent) {
                                Icon(Icons.Default.Check, contentDescription = AppLanguage.text(context, "Save", "حفظ"), tint = AmoledPalette.Accent, modifier = Modifier.size(20.dp))
                            }
                            Box {
                                AmoledCircleIconButton(onClick = { showNoteOptions = true }, size = 38.dp) {
                                    Icon(Icons.Default.MoreVert, contentDescription = AppLanguage.text(context, "More options", "المزيد"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(20.dp))
                                }
                            MaterialTheme(shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(16.dp))) {
                                DropdownMenu(
                                    expanded = showNoteOptions,
                                    onDismissRequest = { showNoteOptions = false },
                                    modifier = Modifier.background(AmoledPalette.Card).border(1.dp, AmoledPalette.Border, RoundedCornerShape(16.dp))
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(AppLanguage.text(context, if (isPinned) "Unpin note" else "Pin note", if (isPinned) "إلغاء تثبيت الملاحظة" else "تثبيت الملاحظة"), color = AmoledPalette.TextPrimary) },
                                        leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null, tint = if (isPinned) AmoledPalette.PinAmber else AmoledPalette.TextSecondary) },
                                        onClick = { isPinned = !isPinned; showNoteOptions = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(AppLanguage.text(context, "Export as PDF", "تصدير PDF"), color = AmoledPalette.TextPrimary) },
                                        leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = AmoledPalette.Accent) },
                                        onClick = { showNoteOptions = false; if (isPrivateNote) showPrivatePdfWarning = true else launchPdfExport() }
                                    )
                                     if (onMoveToTrash != null) {
                                         HorizontalDivider(color = AmoledPalette.Border, thickness = 1.dp)
                                         DropdownMenuItem(
                                             text = { Text(AppLanguage.text(context, "Move to Trash", "نقل إلى المحذوفات"), color = AmoledPalette.Danger) },
                                             leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = AmoledPalette.Danger) },
                                             onClick = {
                                                 showNoteOptions = false
                                                 isMovingToTrash.set(true)
                                                 onMoveToTrash()
                                             }
                                         )
                                     }
                                }
                            }
                        }
                        }
                    }
                )
                Row(Modifier.fillMaxWidth().background(AmoledPalette.Chrome).padding(horizontal = 12.dp, vertical = 2.dp)) {
                    TextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = title,
                        onValueChange = {
                            title = it
                            notifyPrivateInteraction()
                        },
                        placeholder = { Text(AppLanguage.text(context, "Note title...", "عنوان الملاحظة..."), color = AmoledPalette.TextMuted) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrect = !isPrivateNote),
                        textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = AmoledPalette.TextPrimary, unfocusedTextColor = AmoledPalette.TextPrimary,
                            cursorColor = AmoledPalette.Accent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent)
                    )
                }
                HorizontalDivider(color = AmoledPalette.Border, thickness = 1.dp)
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier.fillMaxWidth().background(AmoledPalette.Chrome)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(top = 8.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (showColorPickerForText || showHighlightPicker) {
                    val textPalette = listOf(
                        "#F4F7FA" to AmoledPalette.TextPrimary, "#38BDF8" to AmoledPalette.Accent,
                        "#FBBF24" to AmoledPalette.PinAmber, "#34D399" to AmoledPalette.Success,
                        "#FB7185" to AmoledPalette.Danger, "#8E98A8" to AmoledPalette.TextSecondary,
                        "#5D6675" to AmoledPalette.TextMuted
                    )
                    val highlightPalette = listOf(
                        "transparent" to AmoledPalette.Card,
                        "#6B4E08" to Color(0xFF85610B), "#0E4A6B" to Color(0xFF155E85),
                        "#5E1C2B" to Color(0xFF7A2438), "#134E3A" to Color(0xFF1A664C),
                        "#3B2667" to Color(0xFF4F348A), "#2E3545" to Color(0xFF3E475C)
                    )
                    val activePalette = if (showColorPickerForText) textPalette else highlightPalette
                    Surface(shape = RoundedCornerShape(20.dp), color = AmoledPalette.Card, border = BorderStroke(1.dp, AmoledPalette.Border), modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (showColorPickerForText) AppLanguage.text(context, "Text color", "لون النص") else AppLanguage.text(context, "Highlight", "تمييز"), color = AmoledPalette.TextSecondary, fontSize = 11.sp)
                            activePalette.forEach { (hex, composeColor) ->
                                Box(
                                    modifier = Modifier.size(28.dp).clip(CircleShape).background(composeColor).border(1.dp, AmoledPalette.Border, CircleShape)
                                        .semantics {
                                            contentDescription = if (showColorPickerForText) AppLanguage.text(context, "Text color $hex", "لون النص $hex")
                                            else AppLanguage.text(context, "Highlight color $hex", "لون التمييز $hex")
                                        }
                                        .clickable {
                                            if (showColorPickerForText) webViewRef?.evaluateJavascript("runEditorCommand('foreColor', '$hex');", null)
                                            else webViewRef?.evaluateJavascript(if (hex == "transparent") "clearHighlight(); notifyEditorChanged(); syncFormattingState();" else "runEditorCommand('hiliteColor', '$hex');", null)
                                            closePickers()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (hex == "transparent") Icon(Icons.Default.FormatColorReset, contentDescription = AppLanguage.text(context, "Remove highlight", "إزالة التمييز"), tint = AmoledPalette.TextPrimary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(22.dp), color = AmoledPalette.Card, border = BorderStroke(1.dp, AmoledPalette.Border), modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                    val groupDivider: @Composable () -> Unit = {
                        Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(20.dp).background(AmoledPalette.Border))
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 5.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Group 1 — Style
                        EditorToolbarPillButton(horizontalPadding = 8.dp, isActive = isBoldActive, onClick = { closePickers(); webViewRef?.evaluateJavascript("runEditorCommand('bold');", null) }) {
                            Text("B", color = if (isBoldActive) AmoledPalette.Accent else AmoledPalette.TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        }
                        EditorToolbarPillButton(horizontalPadding = 8.dp, isActive = isItalicActive, onClick = { closePickers(); webViewRef?.evaluateJavascript("runEditorCommand('italic');", null) }) {
                            Text("I", color = if (isItalicActive) AmoledPalette.Accent else AmoledPalette.TextPrimary, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        EditorToolbarPillButton(horizontalPadding = 8.dp, isActive = isUnderlineActive, onClick = { closePickers(); webViewRef?.evaluateJavascript("runEditorCommand('underline');", null) }) {
                            Text("U", color = if (isUnderlineActive) AmoledPalette.Accent else AmoledPalette.TextPrimary, textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        EditorToolbarPillButton(horizontalPadding = 8.dp, isActive = isStrikeActive, onClick = { closePickers(); webViewRef?.evaluateJavascript("runEditorCommand('strikeThrough');", null) }) {
                            Text("S", color = if (isStrikeActive) AmoledPalette.Accent else AmoledPalette.TextPrimary, textDecoration = TextDecoration.LineThrough, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        groupDivider()
                        // Group 2 — Size & Color
                        EditorToolbarPillButton(horizontalPadding = 8.dp, enabled = fontSizeLevel > 1, onClick = { closePickers(); if (fontSizeLevel > 1) { fontSizeLevel--; webViewRef?.evaluateJavascript("applyFontSize($fontSizeLevel);", null) } }) {
                            Text("A-", color = if (fontSizeLevel <= 1) AmoledPalette.TextMuted else AmoledPalette.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Text("$fontSizeLevel", color = AmoledPalette.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 2.dp))
                        EditorToolbarPillButton(horizontalPadding = 8.dp, enabled = fontSizeLevel < 7, onClick = { closePickers(); if (fontSizeLevel < 7) { fontSizeLevel++; webViewRef?.evaluateJavascript("applyFontSize($fontSizeLevel);", null) } }) {
                            Text("A+", color = if (fontSizeLevel >= 7) AmoledPalette.TextMuted else AmoledPalette.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        EditorToolbarPillButton(onClick = { showColorPickerForText = !showColorPickerForText; showHighlightPicker = false }, isActive = showColorPickerForText) {
                            Icon(Icons.Default.FormatColorText, contentDescription = AppLanguage.text(context, "Text color", "لون النص"), tint = if (showColorPickerForText) AmoledPalette.Accent else AmoledPalette.TextPrimary)
                        }
                        EditorToolbarPillButton(onClick = { showHighlightPicker = !showHighlightPicker; showColorPickerForText = false }, isActive = showHighlightPicker) {
                            Icon(Icons.Default.BorderColor, contentDescription = AppLanguage.text(context, "Highlight text", "تمييز النص"), tint = if (showHighlightPicker) AmoledPalette.PinAmber else AmoledPalette.TextPrimary)
                        }
                        EditorToolbarPillButton(onClick = { closePickers(); fontSizeLevel = 3; webViewRef?.evaluateJavascript("clearFormatting();", null) }) {
                            Icon(Icons.Default.FormatClear, contentDescription = AppLanguage.text(context, "Clear formatting", "مسح التنسيق"), tint = AmoledPalette.TextPrimary)
                        }
                        groupDivider()
                        // Group 3 — Lists & Media
                        EditorToolbarPillButton(onClick = { closePickers(); webViewRef?.evaluateJavascript("insertChecklistItem();", null) }, isActive = isChecklistActive) {
                            Icon(Icons.Default.CheckBox, contentDescription = AppLanguage.text(context, "Checklist", "قائمة مهام"), tint = if (isChecklistActive) AmoledPalette.Accent else AmoledPalette.TextPrimary)
                        }
                        EditorToolbarPillButton(onClick = { closePickers(); webViewRef?.evaluateJavascript("toggleListCommand('insertUnorderedList');", null) }, isActive = isBulletListActive) {
                            Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = AppLanguage.text(context, "Bullet list", "قائمة نقطية"), tint = if (isBulletListActive) AmoledPalette.Accent else AmoledPalette.TextPrimary)
                        }
                        EditorToolbarPillButton(onClick = { closePickers(); webViewRef?.evaluateJavascript("toggleListCommand('insertOrderedList');", null) }, isActive = isNumberedListActive) {
                            Icon(Icons.Default.FormatListNumbered, contentDescription = AppLanguage.text(context, "Numbered list", "قائمة مرقّمة"), tint = if (isNumberedListActive) AmoledPalette.Accent else AmoledPalette.TextPrimary)
                        }
                        EditorToolbarPillButton(onClick = { closePickers(); showImageSourceDialog = true }) {
                            Icon(Icons.Default.Image, contentDescription = AppLanguage.text(context, "Insert image", "إدراج صورة"), tint = AmoledPalette.TextPrimary)
                        }
                        groupDivider()
                        // Group 4 — Layout
                        EditorToolbarPillButton(onClick = {
                            closePickers()
                            alignState = (alignState + 1) % 3
                            val cmd = when (alignState) { 0 -> "justifyRight"; 1 -> "justifyCenter"; else -> "justifyLeft" }
                            webViewRef?.evaluateJavascript("runEditorCommand('$cmd');", null)
                        }, isActive = alignState != defaultAlignForDirection) {
                            @Suppress("DEPRECATION")
                            val icon = when (alignState) { 0 -> Icons.Filled.FormatAlignRight; 1 -> Icons.Default.FormatAlignCenter; else -> Icons.Filled.FormatAlignLeft }
                            Icon(icon, contentDescription = AppLanguage.text(context, "Alignment", "المحاذاة"), tint = if (alignState != defaultAlignForDirection) AmoledPalette.Accent else AmoledPalette.TextPrimary)
                        }
                        EditorToolbarPillButton(modifier = Modifier.semantics { contentDescription = AppLanguage.text(context, "Right-to-left text direction", "اتجاه النص من اليمين إلى اليسار") }, horizontalPadding = 8.dp, isActive = textDirection == "rtl", onClick = { closePickers(); textDirection = "rtl"; alignState = 0; webViewRef?.evaluateJavascript("setTextDirection('rtl');", null) }) {
                            Text("RTL", color = if (textDirection == "rtl") AmoledPalette.Accent else AmoledPalette.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        EditorToolbarPillButton(modifier = Modifier.semantics { contentDescription = AppLanguage.text(context, "Left-to-right text direction", "اتجاه النص من اليسار إلى اليمين") }, horizontalPadding = 8.dp, isActive = textDirection == "ltr", onClick = { closePickers(); textDirection = "ltr"; alignState = 2; webViewRef?.evaluateJavascript("setTextDirection('ltr');", null) }) {
                            Text("LTR", color = if (textDirection == "ltr") AmoledPalette.Accent else AmoledPalette.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text(AppLanguage.text(context, "Words: $wordCount", "الكلمات: $wordCount"), color = AmoledPalette.TextMuted, fontSize = 11.sp)
                    Text("  ·  ", color = AmoledPalette.TextMuted, fontSize = 11.sp)
                    Text(AppLanguage.text(context, "Characters: $charCount", "الأحرف: $charCount"), color = AmoledPalette.TextSecondary, fontSize = 11.sp)
                    Text("  ·  ", color = AmoledPalette.TextMuted, fontSize = 11.sp)
                    Text(AppLanguage.text(context, "Reading: ${formatReadingTime(context, readingTimeSec)}", "القراءة: ${formatReadingTime(context, readingTimeSec)}"), color = AmoledPalette.TextMuted, fontSize = 11.sp)
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // محرر النصوص المتقدم المعزول أمنياً
            key(note.id) {
                AndroidView(
                modifier = Modifier.fillMaxSize(),
                onRelease = { view -> cleanupWebView(view) },
                factory = { ctx ->
                    WebView(activity).apply {
                        isFocusable = true
                        isFocusableInTouchMode = true
                        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                        isVerticalScrollBarEnabled = true
                        isHorizontalScrollBarEnabled = false
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.blockNetworkLoads = true
                        settings.blockNetworkImage = true
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        @Suppress("DEPRECATION")
                        settings.saveFormData = false
                        setBackgroundColor(android.graphics.Color.BLACK)
                        clearHistory()
                        clearFormData()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                            @Suppress("DEPRECATION")
                            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = true
                        }

                        val editorWebView = this
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun getInitialHtml(): String {
                                if (isDisposed.get()) return ""
                                return initialSafeHtml
                            }

                            private fun readSystemClipboardPlainText(): String {
                                return try {
                                    val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        ?: return ""
                                    val clip = clipboard.primaryClip ?: return ""
                                    if (clip.itemCount <= 0) return ""
                                    val sb = StringBuilder()
                                    for (i in 0 until clip.itemCount) {
                                        val coerced = clip.getItemAt(i)?.coerceToText(ctx)
                                        if (!coerced.isNullOrEmpty()) {
                                            if (sb.isNotEmpty()) sb.append('\n')
                                            sb.append(coerced)
                                        }
                                    }
                                    sb.toString()
                                } catch (_: Exception) {
                                    ""
                                }
                            }

                            @JavascriptInterface
                            fun getClipboardPlainText(): String {
                                if (isDisposed.get()) return ""
                                return readSystemClipboardPlainText()
                            }

                            @JavascriptInterface
                            fun storeInternalRichClipboard(html: String?, plainText: String?) {
                                if (isDisposed.get()) return
                                InternalNoteClipboard.store(
                                    html = html.orEmpty(),
                                    plainText = plainText.orEmpty(),
                                    isPrivateNote = isPrivateNote,
                                    vaultMode = SecurityCrypto.getActiveVaultMode(),
                                    sessionGeneration = SecurityCrypto.getSessionGeneration(),
                                    isVaultUnlocked = SecurityCrypto.isVaultSessionUnlocked()
                                )
                            }

                            @JavascriptInterface
                            fun getInternalRichClipboardHtml(plainText: String?, requireSystemMatch: Boolean): String {
                                if (isDisposed.get()) return ""
                                val systemPlain = if (requireSystemMatch) readSystemClipboardPlainText() else null
                                return InternalNoteClipboard.resolveHtml(
                                    pastedPlainText = plainText,
                                    systemClipboardPlainText = systemPlain,
                                    requireSystemMatch = requireSystemMatch,
                                    isPrivateNote = isPrivateNote,
                                    vaultMode = SecurityCrypto.getActiveVaultMode(),
                                    sessionGeneration = SecurityCrypto.getSessionGeneration(),
                                    isVaultUnlocked = SecurityCrypto.isVaultSessionUnlocked()
                                )
                            }

                            @JavascriptInterface
                            fun writeSystemClipboardFallback(html: String?, plainText: String?) {
                                if (isDisposed.get()) return
                                try {
                                    val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        ?: return
                                    val safeHtml = sanitizeEditorHtml(html.orEmpty())
                                    val clip = if (safeHtml.isNotBlank()) {
                                        ClipData.newHtmlText("Note", plainText.orEmpty(), safeHtml)
                                    } else {
                                        ClipData.newPlainText("Note", plainText.orEmpty())
                                    }
                                    clipboard.setPrimaryClip(clip)
                                } catch (_: Exception) {
                                }
                            }

                            @JavascriptInterface
                            fun getClipboardHtml(): String {
                                if (isDisposed.get()) return ""
                                return try {
                                    val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        ?: return ""
                                    val clip = clipboard.primaryClip ?: return ""
                                    if (clip.itemCount <= 0) return ""
                                    val items = ArrayList<Pair<String?, String?>>(clip.itemCount)
                                    for (i in 0 until clip.itemCount) {
                                        val item = clip.getItemAt(i)
                                        items.add(item?.htmlText to item?.coerceToText(ctx)?.toString())
                                    }
                                    combineClipboardHtmlItems(items)
                                } catch (_: Exception) {
                                    ""
                                }
                            }

                            @JavascriptInterface
                            fun onStatsChanged(words: Int, chars: Int, hasContent: Boolean) {
                                if (isDisposed.get()) return
                                mainHandler.post {
                                    if (isDisposed.get()) return@post
                                    notifyPrivateInteraction()
                                    val safeWords = words.coerceAtLeast(0)
                                    val safeChars = chars.coerceAtLeast(0)
                                    if (wordCount != safeWords) wordCount = safeWords
                                    if (charCount != safeChars) charCount = safeChars
                                    if (hasBodyContent != hasContent) hasBodyContent = hasContent
                                }
                            }

                            @JavascriptInterface
                            fun onContentChanged(html: String, text: String, words: Int, chars: Int, hasContent: Boolean, bodyChanged: Boolean, revision: Long) {
                                if (isDisposed.get()) return
                                latestHtml.set(html)
                                latestPlainText.set(text)
                                hasBodyChangesSinceSave.set(bodyChanged)
                                latestEditRevision.set(revision)
                                mainHandler.post {
                                    if (isDisposed.get()) return@post
                                    notifyPrivateInteraction()
                                    val safeWords = words.coerceAtLeast(0)
                                    val safeChars = chars.coerceAtLeast(0)
                                    if (wordCount != safeWords) wordCount = safeWords
                                    if (charCount != safeChars) charCount = safeChars
                                    if (hasBodyContent != hasContent) hasBodyContent = hasContent
                                }
                            }

                            @JavascriptInterface
                            fun onFormattingStateChanged(bold: Boolean, italic: Boolean, underline: Boolean, strikeThrough: Boolean, bulletList: Boolean, numberedList: Boolean, checklist: Boolean, align: String, fontSize: Int) {
                                if (isDisposed.get()) return
                                mainHandler.post {
                                    if (isDisposed.get()) return@post
                                    isBoldActive = bold
                                    isItalicActive = italic
                                    isUnderlineActive = underline
                                    isStrikeActive = strikeThrough
                                    isBulletListActive = bulletList
                                    isNumberedListActive = numberedList
                                    isChecklistActive = checklist
                                    alignState = when (align) { "right" -> 0; "center" -> 1; else -> 2 }
                                    fontSizeLevel = fontSize.coerceIn(1, 7)
                                }
                            }

                            @JavascriptInterface
                            fun requestKeyboard() {
                                if (isDisposed.get()) return
                                mainHandler.post {
                                    if (isDisposed.get()) return@post
                                    notifyPrivateInteraction()
                                    editorWebView.requestFocus()
                                    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                    imm?.showSoftInput(editorWebView, InputMethodManager.SHOW_IMPLICIT)
                                }
                            }
                        }, "AndroidBridge")

                        val editorHtml = """
                            <!DOCTYPE html>
                            <html dir="$textDirection">
                            <head>
                            <meta name="viewport" content="width=device-width, initial-scale=1.0">
                            <style>
                                * { box-sizing: border-box; }
                                html {
                                    margin: 0;
                                    padding: 0;
                                    height: 100%;
                                    background-color: #000000;
                                }
                                body {
                                    margin: 0;
                                    padding: 16px;
                                    min-height: 100%;
                                    background-color: #000000;
                                    color: #F4F7FA;
                                    caret-color: #38BDF8;
                                    line-height: 1.6;
                                    font-family: sans-serif;
                                    font-size: 16px;
                                    outline: none;
                                    overflow-x: hidden;
                                    -webkit-overflow-scrolling: touch;
                                }
                                #editor {
                                    min-height: calc(100vh - 32px);
                                    outline: none;
                                    overflow-wrap: break-word;
                                    word-break: break-word;
                                }
                                ::selection { background: rgba(56, 189, 248, 0.28); }
                                ul, ol { padding-inline-start: 22px; margin: 6px 0; }
                                p { margin: 0 0 8px 0; }
                                h1 { font-size: 1.55em; font-weight: 700; margin: 12px 0 6px; line-height: 1.35; }
                                h2 { font-size: 1.35em; font-weight: 700; margin: 10px 0 6px; line-height: 1.35; }
                                h3 { font-size: 1.2em; font-weight: 700; margin: 8px 0 4px; line-height: 1.4; }
                                h4, h5, h6 { font-size: 1.08em; font-weight: 700; margin: 6px 0 4px; line-height: 1.4; }
                                blockquote { margin: 8px 0; padding: 6px 12px; border-inline-start: 3px solid #38BDF8; color: #CBD5E1; background: rgba(56, 189, 248, 0.08); border-radius: 4px; }
                                pre { margin: 8px 0; padding: 10px 12px; background: #111827; border: 1px solid #1F2937; border-radius: 8px; overflow-x: auto; white-space: pre-wrap; font-family: monospace; font-size: 0.9em; }
                                code { background: #111827; padding: 1px 4px; border-radius: 4px; font-family: monospace; font-size: 0.92em; }
                                pre code { background: transparent; padding: 0; }
                                hr { border: none; border-top: 1px solid #2A3241; margin: 12px 0; }
                                a { color: #38BDF8; text-decoration: underline; }
                                table { border-collapse: collapse; width: 100%; margin: 8px 0; font-size: 0.95em; }
                                th, td { border: 1px solid #2A3241; padding: 6px 8px; text-align: start; vertical-align: top; }
                                th { font-weight: 700; background: #111827; }
                                img {
                                    max-width: 100%;
                                    height: auto;
                                    border-radius: 8px;
                                    margin: 8px 0;
                                }
                                .todo-item {
                                    display: flex;
                                    align-items: flex-start;
                                    gap: 10px;
                                    margin: 8px 0;
                                    min-height: 24px;
                                    width: 100%;
                                }
                                .todo-checkbox {
                                    flex: 0 0 20px;
                                    width: 20px;
                                    height: 20px;
                                    margin: 2px 0 0 0;
                                    accent-color: #38BDF8;
                                    cursor: pointer;
                                }
                                .todo-text {
                                    display: block;
                                    flex: 1 1 auto;
                                    min-width: 0;
                                    min-height: 24px;
                                    outline: none;
                                    white-space: pre-wrap;
                                    overflow-wrap: anywhere;
                                }
                            </style>
                            </head>
                            <body>
                            <div id="editor" dir="$textDirection" contenteditable="true" style="direction:$textDirection;"></div>
                            <script>
                                const editor = document.getElementById('editor');
                                editor.innerHTML = (typeof AndroidBridge !== 'undefined' && typeof AndroidBridge.getInitialHtml === 'function')
                                    ? (AndroidBridge.getInitialHtml() || "")
                                    : "";

                                const BLOCK_TAGS = {
                                    DIV: 1, P: 1, LI: 1, UL: 1, OL: 1, BLOCKQUOTE: 1, PRE: 1,
                                    H1: 1, H2: 1, H3: 1, H4: 1, H5: 1, H6: 1, TR: 1, SECTION: 1, ARTICLE: 1
                                };

                                function extractPlainText(root) {
                                    const parts = [];
                                    let lastWasNewline = true;
                                    function walk(node) {
                                        const type = node.nodeType;
                                        if (type === Node.TEXT_NODE) {
                                            const val = node.nodeValue;
                                            if (val) {
                                                parts.push(val);
                                                lastWasNewline = val.charCodeAt(val.length - 1) === 10;
                                            }
                                            return;
                                        }
                                        if (type !== Node.ELEMENT_NODE) return;
                                        const tag = node.tagName;
                                        if (tag === "SCRIPT" || tag === "STYLE") return;
                                        if (tag === "BR") {
                                            parts.push("\n");
                                            lastWasNewline = true;
                                            return;
                                        }
                                        const isBlock = !!BLOCK_TAGS[tag];
                                        if (isBlock && !lastWasNewline && parts.length > 0) {
                                            parts.push("\n");
                                            lastWasNewline = true;
                                        }
                                        const children = node.childNodes;
                                        if (isBlock && children.length === 1 && children[0].nodeType === Node.ELEMENT_NODE && children[0].tagName === "BR") {
                                            if (!lastWasNewline) parts.push("\n");
                                            parts.push("\n");
                                            lastWasNewline = true;
                                            return;
                                        }
                                        for (let i = 0; i < children.length; i++) {
                                            walk(children[i]);
                                        }
                                        if (isBlock && !lastWasNewline && parts.length > 0) {
                                            parts.push("\n");
                                            lastWasNewline = true;
                                        }
                                    }
                                    const children = root.childNodes;
                                    for (let i = 0; i < children.length; i++) {
                                        walk(children[i]);
                                    }
                                    let result = parts.join("");
                                    if (result.endsWith("\n")) result = result.slice(0, -1);
                                    return result;
                                }

                                function countWordsFast(text) {
                                    if (!text) return 0;
                                    let count = 0;
                                    let inWord = false;
                                    for (let i = 0; i < text.length; i++) {
                                        const ch = text.charCodeAt(i);
                                        const isWs = ch <= 32 || ch === 160 || (ch >= 0x2000 && ch <= 0x200B) || ch === 0x3000 || ch === 0xFEFF;
                                        if (isWs) {
                                            inWord = false;
                                        } else if (!inWord) {
                                            inWord = true;
                                            count++;
                                        }
                                    }
                                    return count;
                                }

                                function hasEmbeddedMedia() {
                                    return !!editor.querySelector("img, video, audio, svg, canvas");
                                }

                                function getTodoCheckbox(task) {
                                    return task ? task.querySelector("input[type='checkbox']") : null;
                                }

                                function getTodoLabel(task) {
                                    if (!task) return null;
                                    return task.querySelector(".todo-text") ||
                                        task.querySelector("span[contenteditable='true']") ||
                                        task.querySelector("span");
                                }

                                function syncTodoTask(task) {
                                    if (!task) return;
                                    const checkbox = getTodoCheckbox(task);
                                    let label = getTodoLabel(task);
                                    if (!checkbox) return;

                                    checkbox.classList.add("todo-checkbox");
                                    checkbox.setAttribute("contenteditable", "false");

                                    if (!label) {
                                        label = document.createElement("span");
                                        label.className = "todo-text";
                                        Array.from(task.childNodes).forEach(function(node) {
                                            if (node !== checkbox) label.appendChild(node);
                                        });
                                        task.appendChild(label);
                                    }

                                    label.classList.add("todo-text");
                                    label.removeAttribute("contenteditable");
                                    checkbox.checked = !!checkbox.checked;
                                    if (checkbox.checked) checkbox.setAttribute("checked", "");
                                    else checkbox.removeAttribute("checked");
                                    label.style.textDecoration = checkbox.checked ? "line-through" : "none";
                                }

                                function normalizeTodoTasks() {
                                    const tasks = editor.getElementsByClassName("todo-item");
                                    if (tasks.length === 0) return;
                                    Array.from(tasks).forEach(function(task) {
                                        const checkbox = getTodoCheckbox(task);
                                        const label = getTodoLabel(task);
                                        if (!checkbox) {
                                            task.classList.remove("todo-item");
                                            task.removeAttribute("data-todo-item");
                                            return;
                                        }
                                        const oldDecoration = label
                                            ? (label.style.textDecoration || label.style.textDecorationLine || "")
                                            : "";
                                        const savedChecked = checkbox.hasAttribute("checked");
                                        checkbox.checked = savedChecked || oldDecoration.indexOf("line-through") !== -1;
                                        task.setAttribute("data-todo-item", "true");
                                        syncTodoTask(task);
                                    });
                                }

                                function syncAllTodoCheckboxAttributes() {
                                    const tasks = editor.getElementsByClassName("todo-item");
                                    for (let i = 0; i < tasks.length; i++) {
                                        const task = tasks[i];
                                        const checkbox = getTodoCheckbox(task);
                                        const label = getTodoLabel(task);
                                        if (!checkbox) continue;
                                        if (checkbox.checked) checkbox.setAttribute("checked", "");
                                        else checkbox.removeAttribute("checked");
                                        if (label) {
                                            label.style.textDecoration = checkbox.checked ? "line-through" : "none";
                                        }
                                    }
                                }

                                function serializeEditorHtml() {
                                    syncAllTodoCheckboxAttributes();
                                    return editor.innerHTML;
                                }

                                const IDLE_SYNC_MS = ${if (isPrivateNote) 500 else 1200};
                                let editorSyncTimer = null;
                                let statsTimer = null;
                                let formattingSyncTimer = null;
                                let scrollIdleTimer = null;
                                let isScrolling = false;
                                let savedSelectionRange = null;
                                let pendingFontSize = null;
                                let editorDirty = false;
                                let hasUserEditedBody = false;
                                let lastSavedRenderedHtml = "";
                                let editRevision = 0;

                                function saveCurrentSelection() {
                                    const selection = window.getSelection();
                                    if (!selection || selection.rangeCount === 0) return;
                                    const range = selection.getRangeAt(0);
                                    if (editor.contains(range.commonAncestorContainer)) savedSelectionRange = range.cloneRange();
                                }
                                function ensureEditorFocus() {
                                    editor.focus();
                                    const selection = window.getSelection();
                                    const inside = selection && selection.rangeCount > 0 && editor.contains(selection.getRangeAt(0).commonAncestorContainer);
                                    if (inside) return;
                                    if (savedSelectionRange && editor.contains(savedSelectionRange.commonAncestorContainer)) {
                                        selection.removeAllRanges();
                                        selection.addRange(savedSelectionRange.cloneRange());
                                    } else {
                                        const range = document.createRange();
                                        range.selectNodeContents(editor);
                                        range.collapse(false);
                                        if (selection) { selection.removeAllRanges(); selection.addRange(range); }
                                    }
                                }
                                function pushStatsOnly() {
                                    if (statsTimer !== null) { clearTimeout(statsTimer); statsTimer = null; }
                                    const text = extractPlainText(editor);
                                    const words = countWordsFast(text);
                                    const hasContent = words > 0 || text.trim().length > 0 || hasEmbeddedMedia();
                                    AndroidBridge.onStatsChanged(words, text.length, hasContent);
                                }
                                function scheduleStatsUpdate(immediate) {
                                    if (immediate) {
                                        pushStatsOnly();
                                        return;
                                    }
                                    if (statsTimer !== null) clearTimeout(statsTimer);
                                    statsTimer = setTimeout(pushStatsOnly, 260);
                                }
                                function scheduleEditorSync(delayMs, alreadyCounted) {
                                    if (!alreadyCounted) editRevision++;
                                    editorDirty = true;
                                    hasUserEditedBody = true;
                                    if (editorSyncTimer !== null) clearTimeout(editorSyncTimer);
                                    editorSyncTimer = setTimeout(function() {
                                        editorSyncTimer = null;
                                        notifyEditorChanged(false, true);
                                    }, delayMs);
                                }
                                function notifyEditorChanged(debounce, fromFlush) {
                                    if (!fromFlush) editRevision++;
                                    hasUserEditedBody = true;
                                    if (debounce) {
                                        scheduleStatsUpdate(false);
                                        scheduleEditorSync(IDLE_SYNC_MS, true);
                                        return;
                                    }
                                    if (editorSyncTimer !== null) { clearTimeout(editorSyncTimer); editorSyncTimer = null; }
                                    if (statsTimer !== null) { clearTimeout(statsTimer); statsTimer = null; }
                                    editorDirty = false;
                                    const serialized = serializeEditorHtml();
                                    const plain = extractPlainText(editor);
                                    const words = countWordsFast(plain);
                                    const hasContent = words > 0 || plain.trim().length > 0 || hasEmbeddedMedia();
                                    const bodyChanged = serialized !== lastSavedRenderedHtml;
                                    AndroidBridge.onContentChanged(serialized, plain, words, plain.length, hasContent, bodyChanged, editRevision);
                                }
                                function flushEditorChanges() {
                                    if (!hasUserEditedBody) return;
                                    notifyEditorChanged(false, true);
                                }
                                function markEditorSaved(savedRevision) {
                                    if (savedRevision !== undefined && savedRevision !== editRevision) return;
                                    lastSavedRenderedHtml = serializeEditorHtml();
                                    hasUserEditedBody = false;
                                    editorDirty = false;
                                }
                                function syncFormattingState(fromFontSizeAction) {
                                    if (isScrolling && !fromFontSizeAction) return;
                                    const parsed = parseInt(document.queryCommandValue('fontSize'), 10);
                                    const sel = window.getSelection();
                                    const isCollapsed = !sel || sel.rangeCount === 0 || sel.isCollapsed;
                                    let reportedSize;
                                    if (fromFontSizeAction && pendingFontSize !== null) reportedSize = pendingFontSize;
                                    else if (isCollapsed && pendingFontSize !== null && Number.isNaN(parsed)) reportedSize = pendingFontSize;
                                    else if (!Number.isNaN(parsed) && parsed >= 1 && parsed <= 7) { pendingFontSize = null; reportedSize = parsed; }
                                    else reportedSize = pendingFontSize !== null ? pendingFontSize : 3;
                                    const defaultAlign = (editor.getAttribute('dir') === 'rtl') ? 'right' : 'left';
                                    let align = defaultAlign;
                                    if (document.queryCommandState('justifyCenter')) align = 'center';
                                    else if (document.queryCommandState('justifyRight')) align = 'right';
                                    else if (document.queryCommandState('justifyLeft')) align = 'left';
                                    AndroidBridge.onFormattingStateChanged(
                                        document.queryCommandState('bold'), document.queryCommandState('italic'),
                                        document.queryCommandState('underline'), document.queryCommandState('strikeThrough'),
                                        document.queryCommandState('insertUnorderedList'), document.queryCommandState('insertOrderedList'),
                                        !!getCurrentTodoLabel(), align, reportedSize
                                    );
                                }
                                function scheduleFormattingSync(delayMs) {
                                    if (formattingSyncTimer !== null) clearTimeout(formattingSyncTimer);
                                    formattingSyncTimer = setTimeout(function() {
                                        formattingSyncTimer = null;
                                        syncFormattingState();
                                    }, delayMs === undefined ? 100 : delayMs);
                                }

                                window.addEventListener('scroll', function() {
                                    isScrolling = true;
                                    if (scrollIdleTimer !== null) clearTimeout(scrollIdleTimer);
                                    scrollIdleTimer = setTimeout(function() {
                                        isScrolling = false;
                                        scrollIdleTimer = null;
                                    }, 180);
                                }, { passive: true });

                                document.addEventListener('selectionchange', function() {
                                    saveCurrentSelection();
                                    if (!isScrolling) scheduleFormattingSync(100);
                                });
                                document.addEventListener('keyup', saveCurrentSelection, { passive: true });
                                document.addEventListener('mouseup', saveCurrentSelection, { passive: true });
                                document.addEventListener('touchend', saveCurrentSelection, { passive: true });
                                window.addEventListener('blur', function() {
                                    saveCurrentSelection();
                                    if (editorDirty) flushEditorChanges();
                                });
                                document.addEventListener('visibilitychange', function() {
                                    if (document.hidden && editorDirty) flushEditorChanges();
                                });

                                function normalizeLineEndings(str) {
                                    return String(str || "").replace(/\r\n?/g, "\n");
                                }

                                function placeCaretAfterNode(node) {
                                    if (!node) return;
                                    const selection = window.getSelection();
                                    if (!selection) return;
                                    const afterRange = document.createRange();
                                    if (node.nodeType === Node.TEXT_NODE) {
                                        afterRange.setStart(node, node.length);
                                    } else {
                                        afterRange.selectNodeContents(node);
                                    }
                                    afterRange.collapse(false);
                                    selection.removeAllRanges();
                                    selection.addRange(afterRange);
                                }

                                function insertPlainTextAtSelection(rawText) {
                                    ensureEditorFocus();
                                    const normalized = normalizeLineEndings(rawText);
                                    if (!normalized) return;

                                    if (normalized.length <= 3000) {
                                        const ok = document.execCommand('insertText', false, normalized);
                                        if (ok) return;
                                    }

                                    const selection = window.getSelection();
                                    if (!selection || selection.rangeCount === 0) return;
                                    let range = selection.getRangeAt(0);
                                    if (!editor.contains(range.commonAncestorContainer)) {
                                        range = document.createRange();
                                        range.selectNodeContents(editor);
                                        range.collapse(false);
                                    }
                                    range.deleteContents();
                                    range.collapse(true);

                                    const lines = normalized.split("\n");
                                    if (lines.length === 1) {
                                        const tn = document.createTextNode(lines[0]);
                                        range.insertNode(tn);
                                        placeCaretAfterNode(tn);
                                        return;
                                    }

                                    const insideSpecial = !!getCurrentTodoLabel() || (function() {
                                        let node = range.startContainer;
                                        if (node && node.nodeType === Node.TEXT_NODE) node = node.parentElement;
                                        return !!(node && node.closest && node.closest('li, pre, blockquote'));
                                    })();

                                    if (insideSpecial) {
                                        const frag = document.createDocumentFragment();
                                        let lastNode = null;
                                        for (let i = 0; i < lines.length; i++) {
                                            if (i > 0) {
                                                const br = document.createElement("br");
                                                frag.appendChild(br);
                                                lastNode = br;
                                            }
                                            if (lines[i].length > 0) {
                                                const tn = document.createTextNode(lines[i]);
                                                frag.appendChild(tn);
                                                lastNode = tn;
                                            }
                                        }
                                        range.insertNode(frag);
                                        placeCaretAfterNode(lastNode);
                                        return;
                                    }

                                    let topBlock = range.startContainer;
                                    while (topBlock && topBlock !== editor && topBlock.parentNode !== editor) {
                                        topBlock = topBlock.parentNode;
                                    }

                                    if (topBlock && topBlock !== editor && topBlock.nodeType === Node.ELEMENT_NODE &&
                                        (topBlock.tagName === "DIV" || topBlock.tagName === "P")) {
                                        const tailRange = document.createRange();
                                        tailRange.setStart(range.startContainer, range.startOffset);
                                        tailRange.setEnd(topBlock, topBlock.childNodes.length);
                                        const tailFragment = tailRange.extractContents();

                                        if (topBlock.childNodes.length === 1 &&
                                            topBlock.firstChild.nodeType === Node.ELEMENT_NODE &&
                                            topBlock.firstChild.tagName === "BR") {
                                            topBlock.removeChild(topBlock.firstChild);
                                        }
                                        if (lines[0].length > 0) {
                                            topBlock.appendChild(document.createTextNode(lines[0]));
                                        } else if (topBlock.childNodes.length === 0) {
                                            topBlock.appendChild(document.createElement("br"));
                                        }

                                        const frag = document.createDocumentFragment();
                                        let lastDiv = topBlock;
                                        let caretAnchor = null;
                                        for (let i = 1; i < lines.length; i++) {
                                            const div = document.createElement("div");
                                            if (lines[i].length > 0) {
                                                const tn = document.createTextNode(lines[i]);
                                                div.appendChild(tn);
                                                if (i === lines.length - 1) caretAnchor = tn;
                                            } else if (i < lines.length - 1) {
                                                div.appendChild(document.createElement("br"));
                                            }
                                            frag.appendChild(div);
                                            lastDiv = div;
                                        }

                                        const hasTail = tailFragment.childNodes.length > 0 &&
                                            !(tailFragment.childNodes.length === 1 &&
                                              tailFragment.firstChild.nodeType === Node.ELEMENT_NODE &&
                                              tailFragment.firstChild.tagName === "BR");
                                        if (hasTail) {
                                            lastDiv.appendChild(tailFragment);
                                        } else if (lastDiv.childNodes.length === 0) {
                                            lastDiv.appendChild(document.createElement("br"));
                                        }

                                        editor.insertBefore(frag, topBlock.nextSibling);
                                        if (caretAnchor) {
                                            placeCaretAfterNode(caretAnchor);
                                        } else {
                                            const caretRange = document.createRange();
                                            caretRange.setStart(lastDiv, 0);
                                            caretRange.collapse(true);
                                            selection.removeAllRanges();
                                            selection.addRange(caretRange);
                                        }
                                        return;
                                    }

                                    const frag = document.createDocumentFragment();
                                    let lastInserted = null;
                                    for (let i = 0; i < lines.length; i++) {
                                        const div = document.createElement("div");
                                        if (lines[i].length > 0) {
                                            const tn = document.createTextNode(lines[i]);
                                            div.appendChild(tn);
                                            lastInserted = tn;
                                        } else {
                                            const br = document.createElement("br");
                                            div.appendChild(br);
                                            lastInserted = div;
                                        }
                                        frag.appendChild(div);
                                    }
                                    range.insertNode(frag);
                                    placeCaretAfterNode(lastInserted);
                                }

                                const MAX_RICH_PASTE_HTML_LEN = 250000;
                                const MAX_RICH_PASTE_PLAIN_LEN = 50000;
                                const MAX_RICH_PASTE_NODES = 12000;
                                const MAX_EXEC_INSERT_HTML_LEN = 40000;

                                const NAMED_CSS_COLORS = {
                                    black: [0, 0, 0], white: [255, 255, 255],
                                    gray: [128, 128, 128], grey: [128, 128, 128],
                                    darkgray: [169, 169, 169], dimgray: [105, 105, 105],
                                    lightgray: [211, 211, 211], silver: [192, 192, 192],
                                    whitesmoke: [245, 245, 245], snow: [255, 250, 250],
                                    ivory: [255, 255, 240], beige: [245, 245, 220],
                                    red: [255, 0, 0], darkred: [139, 0, 0],
                                    crimson: [220, 20, 60], coral: [255, 127, 80],
                                    orange: [255, 165, 0], gold: [255, 215, 0],
                                    yellow: [255, 255, 0], green: [0, 128, 0],
                                    darkgreen: [0, 100, 0], lime: [0, 255, 0],
                                    olive: [128, 128, 0], teal: [0, 128, 128],
                                    cyan: [0, 255, 255], aqua: [0, 255, 255],
                                    blue: [0, 0, 255], darkblue: [0, 0, 139],
                                    navy: [0, 0, 128], indigo: [75, 0, 130],
                                    purple: [128, 0, 128], violet: [238, 130, 238],
                                    magenta: [255, 0, 255], fuchsia: [255, 0, 255],
                                    pink: [255, 192, 203], brown: [165, 42, 42],
                                    maroon: [128, 0, 0]
                                };

                                function parseCssColor(raw) {
                                    if (!raw) return null;
                                    const s = String(raw).trim().toLowerCase();
                                    if (!s || s === 'transparent' || s === 'inherit' || s === 'initial' || s === 'unset' || s === 'currentcolor') {
                                        return null;
                                    }
                                    if (NAMED_CSS_COLORS[s]) {
                                        const c = NAMED_CSS_COLORS[s];
                                        return { r: c[0], g: c[1], b: c[2], a: 1 };
                                    }
                                    if (s.charAt(0) === '#') {
                                        const hex = s.slice(1);
                                        if (hex.length === 3 || hex.length === 4) {
                                            const r = parseInt(hex[0] + hex[0], 16);
                                            const g = parseInt(hex[1] + hex[1], 16);
                                            const b = parseInt(hex[2] + hex[2], 16);
                                            const a = hex.length === 4 ? parseInt(hex[3] + hex[3], 16) / 255 : 1;
                                            if (Number.isNaN(r) || Number.isNaN(g) || Number.isNaN(b) || Number.isNaN(a) || a <= 0.05) return null;
                                            return { r: r, g: g, b: b, a: a };
                                        }
                                        if (hex.length === 6 || hex.length === 8) {
                                            const r = parseInt(hex.slice(0, 2), 16);
                                            const g = parseInt(hex.slice(2, 4), 16);
                                            const b = parseInt(hex.slice(4, 6), 16);
                                            const a = hex.length === 8 ? parseInt(hex.slice(6, 8), 16) / 255 : 1;
                                            if (Number.isNaN(r) || Number.isNaN(g) || Number.isNaN(b) || Number.isNaN(a) || a <= 0.05) return null;
                                            return { r: r, g: g, b: b, a: a };
                                        }
                                        return null;
                                    }
                                    const rgbMatch = s.match(/^rgba?\(\s*([0-9.]+%?)\s*[,\s]\s*([0-9.]+%?)\s*[,\s]\s*([0-9.]+%?)(?:\s*[,\/]\s*([0-9.]+%?))?\s*\)$/);
                                    if (rgbMatch) {
                                        function parseChannel(token) {
                                            if (token.charAt(token.length - 1) === '%') {
                                                return Math.max(0, Math.min(255, Math.round(parseFloat(token) * 2.55)));
                                            }
                                            return Math.max(0, Math.min(255, Math.round(parseFloat(token))));
                                        }
                                        const r = parseChannel(rgbMatch[1]);
                                        const g = parseChannel(rgbMatch[2]);
                                        const b = parseChannel(rgbMatch[3]);
                                        let a = 1;
                                        if (rgbMatch[4] !== undefined) {
                                            a = rgbMatch[4].charAt(rgbMatch[4].length - 1) === '%'
                                                ? parseFloat(rgbMatch[4]) / 100
                                                : parseFloat(rgbMatch[4]);
                                        }
                                        if (Number.isNaN(r) || Number.isNaN(g) || Number.isNaN(b) || Number.isNaN(a) || a <= 0.05) return null;
                                        return { r: r, g: g, b: b, a: a };
                                    }
                                    return null;
                                }

                                function adaptPastedTextColor(raw) {
                                    const c = parseCssColor(raw);
                                    if (!c) return null;
                                    const luma = 0.299 * c.r + 0.587 * c.g + 0.114 * c.b;
                                    const chroma = Math.max(c.r, c.g, c.b) - Math.min(c.r, c.g, c.b);
                                    if (luma < 90) return null;
                                    if (luma > 235 && chroma < 20) return null;
                                    return 'rgb(' + c.r + ', ' + c.g + ', ' + c.b + ')';
                                }

                                function adaptPastedBgColor(raw, isInline) {
                                    const c = parseCssColor(raw);
                                    if (!c) return null;
                                    const luma = 0.299 * c.r + 0.587 * c.g + 0.114 * c.b;
                                    const chroma = Math.max(c.r, c.g, c.b) - Math.min(c.r, c.g, c.b);
                                    if (luma < 28 && chroma < 18) return null;
                                    if (luma > 160) {
                                        if (isInline && chroma >= 60) {
                                            return 'rgb(' + Math.round(c.r * 0.38) + ', ' + Math.round(c.g * 0.38) + ', ' + Math.round(c.b * 0.38) + ')';
                                        }
                                        return null;
                                    }
                                    return 'rgb(' + c.r + ', ' + c.g + ', ' + c.b + ')';
                                }

                                function mapCssFontSizeToLevel(raw) {
                                    if (!raw) return null;
                                    const s = String(raw).trim().toLowerCase();
                                    const keywordMap = {
                                        'xx-small': 1, 'x-small': 1, 'small': 2, 'smaller': 2,
                                        'medium': null, 'large': 4, 'larger': 4,
                                        'x-large': 5, 'xx-large': 6, 'xxx-large': 7
                                    };
                                    if (Object.prototype.hasOwnProperty.call(keywordMap, s)) {
                                        return keywordMap[s];
                                    }
                                    const m = s.match(/^([0-9]+(?:\.[0-9]+)?)(px|pt|em|rem|%)$/);
                                    if (!m) return null;
                                    const val = parseFloat(m[1]);
                                    const unit = m[2];
                                    if (Number.isNaN(val) || val <= 0) return null;
                                    let px = val;
                                    if (unit === 'pt') px = val * 1.3333;
                                    else if (unit === 'em' || unit === 'rem') px = val * 16;
                                    else if (unit === '%') px = val * 0.16;
                                    if (px <= 11) return 1;
                                    if (px <= 14.2) return 2;
                                    if (px <= 17.2) return null;
                                    if (px <= 21.5) return 4;
                                    if (px <= 28.5) return 5;
                                    if (px <= 38.5) return 6;
                                    return 7;
                                }

                                const PASTE_DROP_TAGS = {
                                    SCRIPT: 1, STYLE: 1, IFRAME: 1, OBJECT: 1, EMBED: 1, META: 1, BASE: 1,
                                    LINK: 1, TITLE: 1, HEAD: 1, SVG: 1, MATH: 1, NOSCRIPT: 1, TEMPLATE: 1,
                                    APPLET: 1, FRAME: 1, FRAMESET: 1, FORM: 1, BUTTON: 1, SELECT: 1,
                                    TEXTAREA: 1, OPTION: 1, AUDIO: 1, VIDEO: 1, CANVAS: 1, DETAILS: 1
                                };
                                const PASTE_KEEP_BLOCK_TAGS = {
                                    DIV: 1, P: 1, H1: 1, H2: 1, H3: 1, H4: 1, H5: 1, H6: 1,
                                    UL: 1, OL: 1, LI: 1, BLOCKQUOTE: 1, PRE: 1, HR: 1,
                                    TABLE: 1, THEAD: 1, TBODY: 1, TFOOT: 1, TR: 1, TH: 1, TD: 1
                                };
                                const PASTE_CONTAINER_ONLY_TAGS = {
                                    UL: 1, OL: 1, TABLE: 1, THEAD: 1, TBODY: 1, TFOOT: 1, TR: 1
                                };
                                const PASTE_DIV_MAP_TAGS = {
                                    SECTION: 1, ARTICLE: 1, MAIN: 1, HEADER: 1, FOOTER: 1,
                                    ASIDE: 1, FIGURE: 1, FIGCAPTION: 1, DD: 1
                                };
                                const PASTE_HEADING_TAGS = { H1: 1, H2: 1, H3: 1, H4: 1, H5: 1, H6: 1 };
                                const PASTE_ALLOWED_ALIGNS = { left: 1, right: 1, center: 1, justify: 1, start: 1, end: 1 };
                                const BLOCK_CONTENT_SELECTOR = 'ul, ol, li, .todo-item, div, p, h1, h2, h3, h4, h5, h6, blockquote, pre, table, hr';

                                function normalizeClipboardCompareText(str) {
                                    return normalizeLineEndings(str).replace(/\u00A0/g, ' ').trim();
                                }

                                function hasInlineOpts(opts) {
                                    return !!(opts && (opts.bold || opts.italic || opts.underline || opts.strike || opts.fontSizeLevel || opts.textColor || opts.bgColor));
                                }

                                function mergeInheritedInline(inherited, localOpts, resets) {
                                    const base = inherited || {};
                                    const local = localOpts || {};
                                    const r = resets || {};
                                    const merged = {
                                        bold: r.weightIsNormal ? false : !!(local.bold || base.bold),
                                        italic: r.styleIsNormal ? false : !!(local.italic || base.italic),
                                        underline: r.decoIsNone ? false : !!(local.underline || base.underline),
                                        strike: r.decoIsNone ? false : !!(local.strike || base.strike),
                                        fontSizeLevel: local.fontSizeLevel || base.fontSizeLevel || null,
                                        textColor: local.textColor || base.textColor || null,
                                        bgColor: local.bgColor || base.bgColor || null
                                    };
                                    return hasInlineOpts(merged) ? merged : null;
                                }

                                function hasBlockDescendant(el) {
                                    if (!el || el.nodeType !== Node.ELEMENT_NODE) return false;
                                    const kids = el.children;
                                    for (let i = 0; i < kids.length; i++) {
                                        const child = kids[i];
                                        const tag = (child.tagName || '').toUpperCase();
                                        if (PASTE_KEEP_BLOCK_TAGS[tag] || PASTE_DIV_MAP_TAGS[tag] || tag === 'DT') return true;
                                        if (child.classList && (child.classList.contains('todo-item') || child.hasAttribute('data-todo-item'))) return true;
                                        if (hasBlockDescendant(child)) return true;
                                    }
                                    return false;
                                }

                                function isSafePasteHref(href) {
                                    if (!href) return false;
                                    const trimmed = String(href).trim();
                                    return /^(?:https?:\/\/|mailto:|tel:)/i.test(trimmed);
                                }

                                function isSafePasteImageSrc(src) {
                                    if (!src) return false;
                                    const trimmed = String(src).trim();
                                    return /^data:image\/(?:png|jpeg|jpg|webp|gif);base64,/i.test(trimmed);
                                }

                                function wrapWithTag(target, tagName, attrs) {
                                    const wrapper = document.createElement(tagName);
                                    if (attrs) {
                                        Object.keys(attrs).forEach(function(k) {
                                            wrapper.setAttribute(k, attrs[k]);
                                        });
                                    }
                                    wrapper.appendChild(target);
                                    return wrapper;
                                }

                                function sanitizePastedHtml(rawHtml, flattenToInline) {
                                    if (!rawHtml || typeof DOMParser === 'undefined') return null;
                                    let doc = null;
                                    try {
                                        doc = new DOMParser().parseFromString(rawHtml, 'text/html');
                                    } catch (e) {
                                        return null;
                                    }
                                    if (!doc || !doc.body) return null;

                                    let nodeCount = 0;
                                    let aborted = false;

                                    function appendChildren(source, target, inlineOnly, inherited) {
                                        const kids = source.childNodes;
                                        for (let i = 0; i < kids.length; i++) {
                                            if (aborted) return;
                                            const sanitized = walkNode(kids[i], inlineOnly, inherited || null);
                                            if (sanitized) target.appendChild(sanitized);
                                        }
                                    }

                                    function applyInlineFormatting(contentFrag, opts) {
                                        if (!opts || !hasInlineOpts(opts)) return contentFrag;
                                        let current = contentFrag;
                                        if (opts.bgColor || opts.textColor) {
                                            const span = document.createElement('span');
                                            if (opts.textColor) span.style.color = opts.textColor;
                                            if (opts.bgColor) span.style.backgroundColor = opts.bgColor;
                                            span.appendChild(current);
                                            current = span;
                                        }
                                        if (opts.fontSizeLevel) {
                                            current = wrapWithTag(current, 'font', { size: String(opts.fontSizeLevel) });
                                        }
                                        if (opts.strike) current = wrapWithTag(current, 's');
                                        if (opts.underline) current = wrapWithTag(current, 'u');
                                        if (opts.italic) current = wrapWithTag(current, 'i');
                                        if (opts.bold) current = wrapWithTag(current, 'b');
                                        return current;
                                    }

                                    function normalizeListChildren(listEl) {
                                        const nodes = Array.from(listEl.childNodes);
                                        nodes.forEach(function(child) {
                                            if (child.nodeType === Node.TEXT_NODE) {
                                                if (!child.nodeValue || !child.nodeValue.trim()) {
                                                    listEl.removeChild(child);
                                                } else {
                                                    const li = document.createElement('li');
                                                    listEl.replaceChild(li, child);
                                                    li.appendChild(child);
                                                }
                                                return;
                                            }
                                            if (child.nodeType !== Node.ELEMENT_NODE) {
                                                listEl.removeChild(child);
                                                return;
                                            }
                                            const childTag = (child.tagName || '').toUpperCase();
                                            if (childTag !== 'LI' && childTag !== 'UL' && childTag !== 'OL') {
                                                const li = document.createElement('li');
                                                listEl.replaceChild(li, child);
                                                li.appendChild(child);
                                            }
                                        });
                                    }

                                    function walkNode(node, inlineOnly, inherited) {
                                        if (aborted) return null;
                                        nodeCount++;
                                        if (nodeCount > MAX_RICH_PASTE_NODES) {
                                            aborted = true;
                                            return null;
                                        }
                                        if (node.nodeType === Node.TEXT_NODE) {
                                            const textNode = document.createTextNode(node.nodeValue || '');
                                            if (inherited && (node.nodeValue || '').length > 0) {
                                                return applyInlineFormatting(textNode, inherited);
                                            }
                                            return textNode;
                                        }
                                        if (node.nodeType !== Node.ELEMENT_NODE) {
                                            return null;
                                        }
                                        const tag = (node.tagName || '').toUpperCase();
                                        if (PASTE_DROP_TAGS[tag]) return null;
                                        if (tag === 'INPUT') return null;

                                        if (!inlineOnly && (node.classList && (node.classList.contains('todo-item') || node.hasAttribute('data-todo-item')))) {
                                            const cb = node.querySelector('input[type="checkbox"]');
                                            if (cb) {
                                                const todo = createTodoTask('');
                                                const rawLabel = node.querySelector('.todo-text, span');
                                                const deco = rawLabel && rawLabel.style ? (rawLabel.style.textDecoration || rawLabel.style.textDecorationLine || '') : '';
                                                todo.checkbox.checked = !!(cb.checked || cb.hasAttribute('checked') || deco.indexOf('line-through') !== -1);
                                                if (todo.checkbox.checked) {
                                                    todo.checkbox.setAttribute('checked', '');
                                                    todo.label.style.textDecoration = 'line-through';
                                                }
                                                if (rawLabel) {
                                                    appendChildren(rawLabel, todo.label, true, inherited);
                                                } else {
                                                    for (let i = 0; i < node.childNodes.length; i++) {
                                                        if (node.childNodes[i] !== cb) {
                                                            const c = walkNode(node.childNodes[i], true, inherited);
                                                            if (c) todo.label.appendChild(c);
                                                        }
                                                    }
                                                }
                                                return todo.task;
                                            }
                                        }

                                        if (tag === 'BR') return document.createElement('br');
                                        if (tag === 'HR') return inlineOnly ? document.createElement('br') : document.createElement('hr');
                                        if (tag === 'IMG') {
                                            const src = node.getAttribute('src') || '';
                                            if (!isSafePasteImageSrc(src)) return null;
                                            const img = document.createElement('img');
                                            img.setAttribute('src', src.trim());
                                            const alt = node.getAttribute('alt');
                                            if (alt) img.setAttribute('alt', alt.slice(0, 200));
                                            return img;
                                        }

                                        const style = node.style || null;
                                        const rawWeight = style ? String(style.fontWeight || '').trim().toLowerCase() : '';
                                        const parsedWeight = parseInt(rawWeight, 10);
                                        const weightIsNormal = rawWeight === 'normal' || rawWeight === 'lighter' || (!Number.isNaN(parsedWeight) && parsedWeight < 500);
                                        const weightIsBold = rawWeight === 'bold' || rawWeight === 'bolder' || (!Number.isNaN(parsedWeight) && parsedWeight >= 600);

                                        const rawFontStyle = style ? String(style.fontStyle || '').trim().toLowerCase() : '';
                                        const styleIsNormal = rawFontStyle === 'normal';
                                        const styleIsItalic = rawFontStyle === 'italic' || rawFontStyle === 'oblique';

                                        const rawDeco = style ? String(style.textDecoration || style.textDecorationLine || '').trim().toLowerCase() : '';
                                        const decoIsNone = rawDeco === 'none';
                                        const styleUnderline = rawDeco.indexOf('underline') !== -1;
                                        const styleStrike = rawDeco.indexOf('line-through') !== -1;

                                        const rawColor = (style && style.color) ? style.color : (tag === 'FONT' ? node.getAttribute('color') : '');
                                        const textColor = adaptPastedTextColor(rawColor);

                                        const rawBg = style ? (style.backgroundColor || style.background || '') : '';
                                        const isBlockTag = !!(PASTE_KEEP_BLOCK_TAGS[tag] || PASTE_DIV_MAP_TAGS[tag] || tag === 'DT');
                                        let bgColor = adaptPastedBgColor(rawBg, !isBlockTag);
                                        if (tag === 'MARK' && !bgColor) bgColor = '#6B4E08';

                                        let fontSizeLevel = null;
                                        if (!PASTE_HEADING_TAGS[tag]) {
                                            if (style && style.fontSize) {
                                                fontSizeLevel = mapCssFontSizeToLevel(style.fontSize);
                                            }
                                            if (!fontSizeLevel && tag === 'FONT') {
                                                const attrSize = parseInt(node.getAttribute('size') || '', 10);
                                                if (!Number.isNaN(attrSize) && attrSize >= 1 && attrSize <= 7 && attrSize !== 3) {
                                                    fontSizeLevel = attrSize;
                                                }
                                            }
                                        }

                                        const resets = {
                                            weightIsNormal: weightIsNormal,
                                            styleIsNormal: styleIsNormal,
                                            decoIsNone: decoIsNone
                                        };

                                        if (tag === 'A') {
                                            const innerFrag = document.createDocumentFragment();
                                            const linkOpts = mergeInheritedInline(inherited, {
                                                bold: weightIsBold,
                                                italic: styleIsItalic,
                                                underline: styleUnderline,
                                                strike: styleStrike,
                                                fontSizeLevel: fontSizeLevel,
                                                textColor: textColor,
                                                bgColor: bgColor
                                            }, resets);
                                            appendChildren(node, innerFrag, true, null);
                                            const formatted = applyInlineFormatting(innerFrag, linkOpts);
                                            const href = node.getAttribute('href') || '';
                                            if (isSafePasteHref(href)) {
                                                const a = document.createElement('a');
                                                a.setAttribute('href', href.trim());
                                                a.appendChild(formatted);
                                                return a;
                                            }
                                            return formatted;
                                        }

                                        if (!inlineOnly && PASTE_CONTAINER_ONLY_TAGS[tag]) {
                                            const containerEl = document.createElement(tag.toLowerCase());
                                            const rawDir = String(node.getAttribute('dir') || (style && style.direction) || '').trim().toLowerCase();
                                            if (rawDir === 'rtl' || rawDir === 'ltr') {
                                                containerEl.setAttribute('dir', rawDir);
                                            }
                                            const rawAlign = String((style && style.textAlign) || node.getAttribute('align') || '').trim().toLowerCase();
                                            if (PASTE_ALLOWED_ALIGNS[rawAlign]) {
                                                containerEl.style.textAlign = rawAlign;
                                            }
                                            if (tag === 'OL') {
                                                const startAttr = parseInt(node.getAttribute('start') || '', 10);
                                                if (!Number.isNaN(startAttr) && startAttr > 0) {
                                                    containerEl.setAttribute('start', String(startAttr));
                                                }
                                            }
                                            const nextInherited = mergeInheritedInline(inherited, {
                                                bold: weightIsBold,
                                                italic: styleIsItalic,
                                                underline: styleUnderline,
                                                strike: styleStrike,
                                                fontSizeLevel: fontSizeLevel,
                                                textColor: textColor,
                                                bgColor: bgColor
                                            }, resets);
                                            appendChildren(node, containerEl, false, nextInherited);
                                            if (tag === 'UL' || tag === 'OL') {
                                                normalizeListChildren(containerEl);
                                            }
                                            return containerEl;
                                        }

                                        if (!inlineOnly && (PASTE_KEEP_BLOCK_TAGS[tag] || PASTE_DIV_MAP_TAGS[tag] || tag === 'DT')) {
                                            const outTag = PASTE_KEEP_BLOCK_TAGS[tag] ? tag.toLowerCase() : 'div';
                                            const block = document.createElement(outTag);

                                            const rawDir = String(node.getAttribute('dir') || (style && style.direction) || '').trim().toLowerCase();
                                            if (rawDir === 'rtl' || rawDir === 'ltr') {
                                                block.setAttribute('dir', rawDir);
                                            }
                                            const rawAlign = String((style && style.textAlign) || node.getAttribute('align') || '').trim().toLowerCase();
                                            if (PASTE_ALLOWED_ALIGNS[rawAlign]) {
                                                block.style.textAlign = rawAlign;
                                            }
                                            const keepBlockBg = (outTag === 'td' || outTag === 'th' || outTag === 'blockquote' || outTag === 'pre');
                                            if (bgColor && keepBlockBg) {
                                                block.style.backgroundColor = bgColor;
                                            }
                                            if (outTag === 'td' || outTag === 'th') {
                                                const cs = parseInt(node.getAttribute('colspan') || '', 10);
                                                if (!Number.isNaN(cs) && cs > 1) block.setAttribute('colspan', String(Math.min(20, cs)));
                                                const rs = parseInt(node.getAttribute('rowspan') || '', 10);
                                                if (!Number.isNaN(rs) && rs > 1) block.setAttribute('rowspan', String(Math.min(20, rs)));
                                            }

                                            const blockOpts = mergeInheritedInline(inherited, {
                                                bold: tag === 'DT' || weightIsBold,
                                                italic: styleIsItalic,
                                                underline: styleUnderline,
                                                strike: styleStrike,
                                                fontSizeLevel: fontSizeLevel,
                                                textColor: textColor,
                                                bgColor: keepBlockBg ? null : bgColor
                                            }, resets);

                                            const innerFrag = document.createDocumentFragment();
                                            if (hasBlockDescendant(node)) {
                                                appendChildren(node, innerFrag, false, blockOpts);
                                                block.appendChild(innerFrag);
                                            } else {
                                                appendChildren(node, innerFrag, false, null);
                                                block.appendChild(applyInlineFormatting(innerFrag, blockOpts));
                                            }
                                            return block;
                                        }

                                        if (inlineOnly && (PASTE_KEEP_BLOCK_TAGS[tag] || PASTE_DIV_MAP_TAGS[tag] || tag === 'DT')) {
                                            const frag = document.createDocumentFragment();
                                            const innerFrag = document.createDocumentFragment();
                                            const flatOpts = mergeInheritedInline(inherited, {
                                                bold: tag === 'DT' || PASTE_HEADING_TAGS[tag] || weightIsBold,
                                                italic: styleIsItalic,
                                                underline: styleUnderline,
                                                strike: styleStrike,
                                                fontSizeLevel: null,
                                                textColor: textColor,
                                                bgColor: bgColor
                                            }, resets);
                                            if (flatOpts) flatOpts.fontSizeLevel = null;
                                            appendChildren(node, innerFrag, true, null);
                                            frag.appendChild(applyInlineFormatting(innerFrag, flatOpts));
                                            if (frag.textContent && frag.textContent.length > 0 && node.nextSibling) {
                                                frag.appendChild(document.createElement('br'));
                                            }
                                            return frag;
                                        }

                                        const tagBold = (tag === 'B' || tag === 'STRONG') && !weightIsNormal;
                                        const tagItalic = (tag === 'I' || tag === 'EM') && !styleIsNormal;
                                        const tagUnderline = (tag === 'U' || tag === 'INS') && !decoIsNone;
                                        const tagStrike = (tag === 'S' || tag === 'DEL' || tag === 'STRIKE') && !decoIsNone;
                                        const inlineOpts = mergeInheritedInline(inherited, {
                                            bold: tagBold || weightIsBold,
                                            italic: tagItalic || styleIsItalic,
                                            underline: tagUnderline || styleUnderline,
                                            strike: tagStrike || styleStrike,
                                            fontSizeLevel: fontSizeLevel,
                                            textColor: textColor,
                                            bgColor: bgColor
                                        }, resets);

                                        if (!inlineOnly && hasBlockDescendant(node)) {
                                            const passFrag = document.createDocumentFragment();
                                            appendChildren(node, passFrag, false, inlineOpts);
                                            return passFrag;
                                        }

                                        const innerFrag = document.createDocumentFragment();
                                        appendChildren(node, innerFrag, inlineOnly, null);

                                        let out = innerFrag;
                                        if (tag === 'SUB' || tag === 'SUP' || tag === 'CODE') {
                                            out = wrapWithTag(out, tag.toLowerCase());
                                        }
                                        out = applyInlineFormatting(out, inlineOpts);
                                        return out;
                                    }

                                    const fragment = document.createDocumentFragment();
                                    appendChildren(doc.body, fragment, !!flattenToInline, null);
                                    if (aborted) return null;

                                    if (!flattenToInline) {
                                        const rootChildren = Array.from(fragment.childNodes);
                                        let activeUl = null;
                                        rootChildren.forEach(function(child) {
                                            if (child.nodeType === Node.ELEMENT_NODE && child.tagName === 'LI') {
                                                if (!activeUl) {
                                                    activeUl = document.createElement('ul');
                                                    fragment.insertBefore(activeUl, child);
                                                }
                                                activeUl.appendChild(child);
                                            } else if (activeUl && child.nodeType === Node.TEXT_NODE && !(child.nodeValue || '').trim()) {
                                                fragment.removeChild(child);
                                            } else {
                                                activeUl = null;
                                            }
                                        });
                                    }

                                    const container = document.createElement('div');
                                    container.appendChild(fragment.cloneNode(true));
                                    const hasMeaningfulContent =
                                        (container.textContent || '').trim().length > 0 ||
                                        container.querySelector('img, .todo-item') !== null;

                                    return {
                                        fragment: fragment,
                                        html: container.innerHTML,
                                        hasMeaningfulContent: hasMeaningfulContent
                                    };
                                }

                                function fragmentHasBlockContent(frag) {
                                    if (!frag) return false;
                                    const temp = document.createElement('div');
                                    temp.appendChild(frag.cloneNode(true));
                                    return temp.querySelector(BLOCK_CONTENT_SELECTOR) !== null;
                                }

                                function isElementBlockForPaste(node) {
                                    if (!node || node.nodeType !== Node.ELEMENT_NODE) return false;
                                    const tag = (node.tagName || '').toUpperCase();
                                    if (PASTE_KEEP_BLOCK_TAGS[tag] || PASTE_DIV_MAP_TAGS[tag]) return true;
                                    return !!(node.classList && node.classList.contains('todo-item'));
                                }

                                function normalizeFragmentTopLevelBlocks(fragment) {
                                    const kids = Array.from(fragment.childNodes);
                                    let hasBlock = false;
                                    let hasInline = false;
                                    for (let i = 0; i < kids.length; i++) {
                                        const c = kids[i];
                                        if (isElementBlockForPaste(c)) {
                                            hasBlock = true;
                                        } else if (c.nodeType === Node.ELEMENT_NODE && c.tagName !== 'BR') {
                                            hasInline = true;
                                        } else if (c.nodeType === Node.TEXT_NODE && (c.nodeValue || '').trim().length > 0) {
                                            hasInline = true;
                                        }
                                    }
                                    if (!hasBlock || !hasInline) return;
                                    const normalized = document.createDocumentFragment();
                                    let pendingInline = null;
                                    function flushInlineRun() {
                                        if (!pendingInline) return;
                                        const text = (pendingInline.textContent || '').trim();
                                        const hasMedia = !!pendingInline.querySelector('img');
                                        if (text.length > 0 || hasMedia) {
                                            normalized.appendChild(pendingInline);
                                        }
                                        pendingInline = null;
                                    }
                                    kids.forEach(function(c) {
                                        if (isElementBlockForPaste(c)) {
                                            flushInlineRun();
                                            normalized.appendChild(c);
                                        } else {
                                            if (c.nodeType === Node.ELEMENT_NODE && c.tagName === 'BR' && !pendingInline) {
                                                if (c.parentNode) c.parentNode.removeChild(c);
                                                return;
                                            }
                                            if (!pendingInline) pendingInline = document.createElement('div');
                                            pendingInline.appendChild(c);
                                        }
                                    });
                                    flushInlineRun();
                                    fragment.appendChild(normalized);
                                }

                                function findLastMeaningfulChild(fragment) {
                                    let node = fragment.lastChild;
                                    while (node && node.nodeType === Node.TEXT_NODE && !(node.nodeValue || '').trim()) {
                                        node = node.previousSibling;
                                    }
                                    return node || fragment.lastChild;
                                }

                                function hasMeaningfulDomFragment(frag) {
                                    if (!frag) return false;
                                    const temp = document.createElement('div');
                                    temp.appendChild(frag.cloneNode(true));
                                    return (temp.textContent || '').trim().length > 0 || temp.querySelector('img, input, hr, table') !== null;
                                }

                                function placeCaretAtEndOfInserted(node) {
                                    if (!node || !editor.contains(node)) return;
                                    if (node.nodeType === Node.ELEMENT_NODE) {
                                        if (node.tagName === 'UL' || node.tagName === 'OL') {
                                            const items = node.querySelectorAll('li');
                                            if (items.length > 0) {
                                                placeCaretAfterNode(items[items.length - 1]);
                                                return;
                                            }
                                        }
                                        if (node.classList && node.classList.contains('todo-item')) {
                                            const label = getTodoLabel(node);
                                            if (label) {
                                                focusEditable(label, false);
                                                return;
                                            }
                                        }
                                        if (node.tagName === 'DIV' || node.tagName === 'P' || node.tagName === 'LI' || /^H[1-6]$/.test(node.tagName)) {
                                            const selection = window.getSelection();
                                            if (selection) {
                                                const r = document.createRange();
                                                r.selectNodeContents(node);
                                                r.collapse(false);
                                                selection.removeAllRanges();
                                                selection.addRange(r);
                                                return;
                                            }
                                        }
                                    }
                                    placeCaretAfterNode(node);
                                }

                                function insertSanitizedRichPaste(fragment, html) {
                                    ensureEditorFocus();
                                    const hasBlocks = fragmentHasBlockContent(fragment);
                                    if (!hasBlocks && html && html.length <= MAX_EXEC_INSERT_HTML_LEN) {
                                        const ok = document.execCommand('insertHTML', false, html);
                                        if (ok) {
                                            normalizeTodoTasks();
                                            return;
                                        }
                                    }

                                    const selection = window.getSelection();
                                    if (!selection || selection.rangeCount === 0) return;
                                    let range = selection.getRangeAt(0);
                                    if (!editor.contains(range.commonAncestorContainer)) {
                                        range = document.createRange();
                                        range.selectNodeContents(editor);
                                        range.collapse(false);
                                    }
                                    range.deleteContents();
                                    range.collapse(true);

                                    if (!hasBlocks) {
                                        const lastInline = findLastMeaningfulChild(fragment);
                                        range.insertNode(fragment);
                                        normalizeTodoTasks();
                                        if (lastInline && editor.contains(lastInline)) {
                                            placeCaretAfterNode(lastInline);
                                        }
                                        return;
                                    }

                                    normalizeFragmentTopLevelBlocks(fragment);
                                    let lastInserted = findLastMeaningfulChild(fragment);

                                    let startEl = range.startContainer;
                                    if (startEl && startEl.nodeType === Node.TEXT_NODE) startEl = startEl.parentElement;
                                    const currentLi = startEl && startEl.closest ? startEl.closest('li') : null;
                                    const currentList = currentLi && currentLi.parentElement && (currentLi.parentElement.tagName === 'UL' || currentLi.parentElement.tagName === 'OL')
                                        ? currentLi.parentElement
                                        : null;

                                    if (currentLi && currentList && editor.contains(currentList)) {
                                        const isLiEmpty = (currentLi.textContent || '').trim().length === 0 && !currentLi.querySelector('img, input');
                                        const pastedTopElements = Array.from(fragment.childNodes).filter(function(n) {
                                            return !(n.nodeType === Node.TEXT_NODE && !(n.nodeValue || '').trim());
                                        });
                                        const singleSameList = pastedTopElements.length === 1 &&
                                            pastedTopElements[0].nodeType === Node.ELEMENT_NODE &&
                                            pastedTopElements[0].tagName === currentList.tagName;

                                        if (singleSameList) {
                                            const pastedList = pastedTopElements[0];
                                            const tailRange = document.createRange();
                                            tailRange.setStart(range.startContainer, range.startOffset);
                                            tailRange.setEnd(currentLi, currentLi.childNodes.length);
                                            const tailFrag = tailRange.extractContents();
                                            const hasTail = hasMeaningfulDomFragment(tailFrag);
                                            const newLis = Array.from(pastedList.children).filter(function(ch) { return ch.tagName === 'LI'; });
                                            if (newLis.length > 0) {
                                                const moveFrag = document.createDocumentFragment();
                                                newLis.forEach(function(li) { moveFrag.appendChild(li); });
                                                lastInserted = newLis[newLis.length - 1];
                                                if (isLiEmpty) {
                                                    currentList.insertBefore(moveFrag, currentLi);
                                                    currentList.removeChild(currentLi);
                                                } else {
                                                    currentList.insertBefore(moveFrag, currentLi.nextSibling);
                                                }
                                                if (hasTail) {
                                                    lastInserted.appendChild(tailFrag);
                                                }
                                                normalizeTodoTasks();
                                                placeCaretAtEndOfInserted(lastInserted);
                                                return;
                                            }
                                        }

                                        // Split current list cleanly to insert blocks / different list type at editor root.
                                        const tailRange = document.createRange();
                                        tailRange.setStart(range.startContainer, range.startOffset);
                                        tailRange.setEnd(currentLi, currentLi.childNodes.length);
                                        const tailFrag = tailRange.extractContents();
                                        const hasTail = hasMeaningfulDomFragment(tailFrag);
                                        const followingLis = [];
                                        let sib = currentLi.nextSibling;
                                        while (sib) {
                                            const next = sib.nextSibling;
                                            followingLis.push(sib);
                                            sib = next;
                                        }
                                        const hasAfter = hasTail || followingLis.length > 0;
                                        let afterList = null;
                                        if (hasAfter) {
                                            afterList = currentList.cloneNode(false);
                                            afterList.removeAttribute('start');
                                            if (hasTail) {
                                                const tailLi = document.createElement('li');
                                                tailLi.appendChild(tailFrag);
                                                afterList.appendChild(tailLi);
                                            }
                                            followingLis.forEach(function(n) { afterList.appendChild(n); });
                                        }
                                        if (isLiEmpty) {
                                            currentList.removeChild(currentLi);
                                        }
                                        let listAnchor = currentList;
                                        while (listAnchor && listAnchor.parentNode && listAnchor.parentNode !== editor) {
                                            listAnchor = listAnchor.parentNode;
                                        }
                                        const insertParent = listAnchor && listAnchor.parentNode ? listAnchor.parentNode : editor;
                                        const refAfter = listAnchor ? listAnchor.nextSibling : null;
                                        insertParent.insertBefore(fragment, refAfter);
                                        if (afterList && afterList.childNodes.length > 0) {
                                            insertParent.insertBefore(afterList, refAfter);
                                        }
                                        if (currentList.children.length === 0 && currentList.parentNode) {
                                            currentList.parentNode.removeChild(currentList);
                                        }
                                        normalizeTodoTasks();
                                        placeCaretAtEndOfInserted(lastInserted);
                                        return;
                                    }

                                    if (range.startContainer === editor) {
                                        const refNode = editor.childNodes[range.startOffset] || null;
                                        editor.insertBefore(fragment, refNode);
                                        normalizeTodoTasks();
                                        placeCaretAtEndOfInserted(lastInserted);
                                        return;
                                    }

                                    let topBlock = range.startContainer;
                                    while (topBlock && topBlock !== editor && topBlock.parentNode !== editor) {
                                        topBlock = topBlock.parentNode;
                                    }

                                    if (!topBlock || topBlock === editor) {
                                        editor.appendChild(fragment);
                                        normalizeTodoTasks();
                                        placeCaretAtEndOfInserted(lastInserted);
                                        return;
                                    }

                                    if (topBlock.nodeType === Node.TEXT_NODE) {
                                        const offset = Math.max(0, Math.min(range.startOffset, topBlock.length));
                                        const afterText = topBlock.splitText(offset);
                                        const beforeVal = topBlock.nodeValue || '';
                                        const afterVal = afterText.nodeValue || '';
                                        editor.insertBefore(fragment, afterText);
                                        if (!beforeVal.length) editor.removeChild(topBlock);
                                        if (!afterVal.length) editor.removeChild(afterText);
                                        normalizeTodoTasks();
                                        placeCaretAtEndOfInserted(lastInserted);
                                        return;
                                    }

                                    if (topBlock.nodeType === Node.ELEMENT_NODE && (topBlock.tagName === 'DIV' || topBlock.tagName === 'P')) {
                                        const isBlockEmpty = (topBlock.textContent || '').trim().length === 0 && !topBlock.querySelector('img, input, hr, table');
                                        if (isBlockEmpty) {
                                            editor.insertBefore(fragment, topBlock);
                                            editor.removeChild(topBlock);
                                        } else if (isCaretAtEdge(topBlock, false)) {
                                            editor.insertBefore(fragment, topBlock.nextSibling);
                                        } else if (isCaretAtEdge(topBlock, true)) {
                                            editor.insertBefore(fragment, topBlock);
                                        } else {
                                            const tailRange = document.createRange();
                                            tailRange.setStart(range.startContainer, range.startOffset);
                                            tailRange.setEnd(topBlock, topBlock.childNodes.length);
                                            const tailFrag = tailRange.extractContents();
                                            const refAfter = topBlock.nextSibling;
                                            editor.insertBefore(fragment, refAfter);
                                            if (hasMeaningfulDomFragment(tailFrag)) {
                                                const tailWrapper = topBlock.cloneNode(false);
                                                tailWrapper.appendChild(tailFrag);
                                                editor.insertBefore(tailWrapper, refAfter);
                                            }
                                            if ((topBlock.textContent || '').trim().length === 0 && !topBlock.querySelector('img, input, hr, table')) {
                                                editor.removeChild(topBlock);
                                            }
                                        }
                                        normalizeTodoTasks();
                                        placeCaretAtEndOfInserted(lastInserted);
                                        return;
                                    }

                                    if (isCaretAtEdge(topBlock, true)) {
                                        editor.insertBefore(fragment, topBlock);
                                    } else {
                                        editor.insertBefore(fragment, topBlock.nextSibling);
                                    }
                                    normalizeTodoTasks();
                                    placeCaretAtEndOfInserted(lastInserted);
                                }

                                const COPY_INLINE_WRAP_TAGS = {
                                    B: 1, STRONG: 1, I: 1, EM: 1, U: 1, INS: 1,
                                    S: 1, DEL: 1, STRIKE: 1, SUB: 1, SUP: 1,
                                    CODE: 1, MARK: 1, FONT: 1, A: 1, SPAN: 1
                                };
                                const COPY_INLINE_STYLE_PROPS = [
                                    'fontWeight', 'fontStyle', 'textDecoration', 'textDecorationLine',
                                    'color', 'backgroundColor', 'fontSize'
                                ];

                                function extractInlineStyleSpan(el) {
                                    if (!el || !el.style) return null;
                                    let hasAny = false;
                                    const span = document.createElement('span');
                                    for (let i = 0; i < COPY_INLINE_STYLE_PROPS.length; i++) {
                                        const prop = COPY_INLINE_STYLE_PROPS[i];
                                        const val = el.style[prop];
                                        if (val && String(val).trim()) {
                                            span.style[prop] = val;
                                            hasAny = true;
                                        }
                                    }
                                    return hasAny ? span : null;
                                }

                                function buildCopiedSelectionPayload() {
                                    const selection = window.getSelection();
                                    if (!selection || selection.rangeCount === 0 || selection.isCollapsed) return null;
                                    const range = selection.getRangeAt(0);
                                    if (!editor.contains(range.commonAncestorContainer)) return null;

                                    syncAllTodoCheckboxAttributes();
                                    const selectedText = selection.toString() || "";
                                    const normalizedSelected = normalizeClipboardCompareText(selectedText);

                                    const rawFrag = range.cloneContents();
                                    const work = document.createElement('div');
                                    work.appendChild(rawFrag);

                                    // If Android triple-click extended selection to offset 0 of a trailing empty <li>, drop that ghost item.
                                    if (range.endOffset === 0) {
                                        const endEl = range.endContainer.nodeType === Node.ELEMENT_NODE
                                            ? range.endContainer
                                            : range.endContainer.parentElement;
                                        if (endEl && endEl.tagName === 'LI' && work.lastElementChild && work.lastElementChild.tagName === 'LI') {
                                            const lastLi = work.lastElementChild;
                                            if (!(lastLi.textContent || '').trim() && !lastLi.querySelector('img, input')) {
                                                work.removeChild(lastLi);
                                            }
                                        }
                                    }

                                    // Repair partially-cloned .todo-item shells missing their checkbox.
                                    const startTodoEl = (range.startContainer.nodeType === Node.ELEMENT_NODE
                                        ? range.startContainer
                                        : range.startContainer.parentElement);
                                    const sourceStartTodo = startTodoEl && startTodoEl.closest ? startTodoEl.closest('.todo-item') : null;
                                    const sourceStartCb = sourceStartTodo ? getTodoCheckbox(sourceStartTodo) : null;
                                    Array.from(work.querySelectorAll('.todo-item')).forEach(function(item) {
                                        if (!item.querySelector('input[type="checkbox"]')) {
                                            const cb = document.createElement('input');
                                            cb.type = 'checkbox';
                                            cb.className = 'todo-checkbox';
                                            cb.setAttribute('contenteditable', 'false');
                                            if (sourceStartCb && sourceStartCb.checked) {
                                                cb.checked = true;
                                                cb.setAttribute('checked', '');
                                            }
                                            item.insertBefore(cb, item.firstChild);
                                        }
                                    });

                                    let wrapped = document.createDocumentFragment();
                                    while (work.firstChild) wrapped.appendChild(work.firstChild);

                                    function wrapIn(el) {
                                        el.appendChild(wrapped);
                                        const f = document.createDocumentFragment();
                                        f.appendChild(el);
                                        wrapped = f;
                                    }

                                    let cur = range.commonAncestorContainer;
                                    if (cur.nodeType !== Node.ELEMENT_NODE) cur = cur.parentElement;

                                    while (cur && cur !== editor && editor.contains(cur)) {
                                        const tag = (cur.tagName || '').toUpperCase();
                                        if (cur.classList && cur.classList.contains('todo-text')) {
                                            const spanClone = extractInlineStyleSpan(cur);
                                            if (spanClone) wrapIn(spanClone);
                                            cur = cur.parentElement;
                                            continue;
                                        }
                                        if (cur.classList && cur.classList.contains('todo-item')) {
                                            const label = getTodoLabel(cur);
                                            const fullTodoText = normalizeClipboardCompareText(label ? label.textContent : cur.textContent);
                                            if (normalizedSelected && normalizedSelected === fullTodoText) {
                                                const srcCb = getTodoCheckbox(cur);
                                                const todo = createTodoTask('');
                                                todo.checkbox.checked = !!(srcCb && srcCb.checked);
                                                if (todo.checkbox.checked) {
                                                    todo.checkbox.setAttribute('checked', '');
                                                    todo.label.style.textDecoration = 'line-through';
                                                }
                                                todo.label.appendChild(wrapped);
                                                const f = document.createDocumentFragment();
                                                f.appendChild(todo.task);
                                                wrapped = f;
                                            }
                                            cur = cur.parentElement;
                                            continue;
                                        }
                                        if (COPY_INLINE_WRAP_TAGS[tag]) {
                                            if (tag === 'SPAN') {
                                                const styleAttr = cur.getAttribute('style');
                                                if (styleAttr && styleAttr.trim()) {
                                                    wrapIn(cur.cloneNode(false));
                                                }
                                            } else {
                                                wrapIn(cur.cloneNode(false));
                                            }
                                            cur = cur.parentElement;
                                            continue;
                                        }
                                        if (tag === 'LI') {
                                            const fullLiText = normalizeClipboardCompareText(cur.textContent);
                                            if (normalizedSelected && normalizedSelected === fullLiText) {
                                                wrapIn(cur.cloneNode(false));
                                                const parentList = cur.parentElement;
                                                if (parentList && (parentList.tagName === 'UL' || parentList.tagName === 'OL')) {
                                                    wrapIn(parentList.cloneNode(false));
                                                    cur = parentList.parentElement;
                                                    continue;
                                                }
                                            } else {
                                                const inlineSpan = extractInlineStyleSpan(cur);
                                                if (inlineSpan) wrapIn(inlineSpan);
                                            }
                                            cur = cur.parentElement;
                                            continue;
                                        }
                                        if (tag === 'UL' || tag === 'OL') {
                                            wrapIn(cur.cloneNode(false));
                                            cur = cur.parentElement;
                                            continue;
                                        }
                                        if (PASTE_HEADING_TAGS[tag] || tag === 'BLOCKQUOTE' || tag === 'PRE') {
                                            const fullBlockText = normalizeClipboardCompareText(cur.textContent);
                                            if (normalizedSelected && normalizedSelected === fullBlockText) {
                                                wrapIn(cur.cloneNode(false));
                                            } else {
                                                const inlineSpan = extractInlineStyleSpan(cur);
                                                if (inlineSpan) wrapIn(inlineSpan);
                                            }
                                            cur = cur.parentElement;
                                            continue;
                                        }
                                        if (tag === 'DIV' || tag === 'P') {
                                            const hasAlignOrDir = !!(cur.getAttribute('dir') || (cur.style && cur.style.textAlign));
                                            const fullDivText = normalizeClipboardCompareText(cur.textContent);
                                            if (hasAlignOrDir && normalizedSelected && normalizedSelected === fullDivText) {
                                                wrapIn(cur.cloneNode(false));
                                            } else {
                                                const inlineSpan = extractInlineStyleSpan(cur);
                                                if (inlineSpan) wrapIn(inlineSpan);
                                            }
                                            cur = cur.parentElement;
                                            continue;
                                        }
                                        cur = cur.parentElement;
                                    }

                                    const temp = document.createElement('div');
                                    temp.appendChild(wrapped);
                                    const html = temp.innerHTML;
                                    const plain = extractPlainText(temp) || normalizeLineEndings(selectedText);
                                    if (!html && !plain) return null;
                                    return { html: html, plain: plain };
                                }

                                let lastRichPasteAt = 0;
                                let pendingPostInputRichReplace = null;

                                function resolveRichHtmlForPaste(plainText, eventHtml, isClipboardFresh, requireSystemMatch) {
                                    if (typeof AndroidBridge !== 'undefined' && typeof AndroidBridge.getInternalRichClipboardHtml === 'function') {
                                        const internalHtml = AndroidBridge.getInternalRichClipboardHtml(plainText || "", !!requireSystemMatch) || "";
                                        if (internalHtml) return internalHtml;
                                    }
                                    if (isClipboardFresh && eventHtml) {
                                        return eventHtml;
                                    }
                                    if (typeof AndroidBridge !== 'undefined' && typeof AndroidBridge.getClipboardHtml === 'function') {
                                        const nativeHtml = AndroidBridge.getClipboardHtml() || "";
                                        if (nativeHtml) {
                                            if (!requireSystemMatch) return nativeHtml;
                                            const nativePlain = (typeof AndroidBridge.getClipboardPlainText === 'function')
                                                ? (AndroidBridge.getClipboardPlainText() || "")
                                                : "";
                                            if (normalizeClipboardCompareText(nativePlain) === normalizeClipboardCompareText(plainText)) {
                                                return nativeHtml;
                                            }
                                        }
                                    }
                                    return "";
                                }

                                function applyRichHtmlPaste(richHtml) {
                                    if (!richHtml || richHtml.length > MAX_RICH_PASTE_HTML_LEN) return false;
                                    const sanitized = sanitizePastedHtml(richHtml, !!getCurrentTodoLabel());
                                    if (!sanitized || !sanitized.hasMeaningfulContent) return false;
                                    insertSanitizedRichPaste(sanitized.fragment, sanitized.html);
                                    lastRichPasteAt = Date.now();
                                    pendingFontSize = null;
                                    saveCurrentSelection();
                                    scheduleStatsUpdate(true);
                                    scheduleEditorSync(250);
                                    scheduleFormattingSync(100);
                                    return true;
                                }

                                function writeCopiedPayloadToClipboards(event, payload) {
                                    if (!payload) return;
                                    if (typeof AndroidBridge !== 'undefined' && typeof AndroidBridge.storeInternalRichClipboard === 'function') {
                                        AndroidBridge.storeInternalRichClipboard(payload.html || "", payload.plain || "");
                                    }
                                    if (event && event.clipboardData) {
                                        event.clipboardData.setData('text/html', payload.html || "");
                                        event.clipboardData.setData('text/plain', payload.plain || "");
                                        event.preventDefault();
                                    } else if (typeof AndroidBridge !== 'undefined' && typeof AndroidBridge.writeSystemClipboardFallback === 'function') {
                                        AndroidBridge.writeSystemClipboardFallback(payload.html || "", payload.plain || "");
                                    }
                                }

                                editor.addEventListener("copy", function(event) {
                                    const payload = buildCopiedSelectionPayload();
                                    if (!payload) return;
                                    writeCopiedPayloadToClipboards(event, payload);
                                });

                                editor.addEventListener("cut", function(event) {
                                    const selection = window.getSelection();
                                    if (!selection || selection.rangeCount === 0 || selection.isCollapsed) return;
                                    const activeRange = selection.getRangeAt(0);
                                    if (!editor.contains(activeRange.commonAncestorContainer)) return;
                                    const payload = buildCopiedSelectionPayload();
                                    if (!payload) return;
                                    writeCopiedPayloadToClipboards(event, payload);
                                    if (!document.execCommand('delete', false, null)) {
                                        activeRange.deleteContents();
                                    }
                                    normalizeTodoTasks();
                                    saveCurrentSelection();
                                    notifyEditorChanged();
                                    syncFormattingState();
                                });

                                editor.addEventListener("paste", function(event) {
                                    const nativeText = (typeof AndroidBridge !== 'undefined' && typeof AndroidBridge.getClipboardPlainText === 'function')
                                        ? (AndroidBridge.getClipboardPlainText() || "")
                                        : "";
                                    const eventPlain = (event.clipboardData && event.clipboardData.getData('text/plain')) || "";
                                    const eventHtml = (event.clipboardData && event.clipboardData.getData('text/html')) || "";

                                    const normalizedNative = normalizeLineEndings(nativeText);
                                    const normalizedEvent = normalizeLineEndings(eventPlain);
                                    const isClipboardFresh = !normalizedNative || !normalizedEvent || normalizedNative === normalizedEvent;
                                    const authoritativePlain = normalizedNative || normalizedEvent;

                                    const authoritativeHtml = resolveRichHtmlForPaste(
                                        authoritativePlain,
                                        eventHtml,
                                        isClipboardFresh,
                                        false
                                    );

                                    if (!authoritativePlain && !authoritativeHtml) {
                                        return;
                                    }

                                    event.preventDefault();
                                    let insertedRich = false;

                                    if (authoritativeHtml &&
                                        authoritativeHtml.length <= MAX_RICH_PASTE_HTML_LEN &&
                                        authoritativePlain.length <= MAX_RICH_PASTE_PLAIN_LEN) {
                                        insertedRich = applyRichHtmlPaste(authoritativeHtml);
                                    }

                                    if (!insertedRich && authoritativePlain) {
                                        insertPlainTextAtSelection(authoritativePlain);
                                        lastRichPasteAt = Date.now();
                                        pendingFontSize = null;
                                        saveCurrentSelection();
                                        scheduleStatsUpdate(true);
                                        scheduleEditorSync(250);
                                        scheduleFormattingSync(100);
                                    }
                                });

                                function setTextDirection(direction) {
                                    document.documentElement.setAttribute('dir', direction);
                                    editor.setAttribute('dir', direction);
                                    editor.style.direction = direction;
                                    editor.style.textAlign = '';
                                    ensureEditorFocus();
                                    const selection = window.getSelection();
                                    if (selection && selection.rangeCount > 0) {
                                        let node = selection.anchorNode;
                                        if (node && node.nodeType === Node.TEXT_NODE) node = node.parentElement;
                                        const block = node && node.closest ? node.closest('div, p, li, blockquote') : null;
                                        if (block && editor.contains(block)) {
                                            const currentAlign = (block.style.textAlign || '').toLowerCase();
                                            if ((direction === 'rtl' && currentAlign === 'left') || (direction === 'ltr' && currentAlign === 'right')) block.style.textAlign = direction === 'rtl' ? 'right' : 'left';
                                            else if (currentAlign) {
                                                block.style.removeProperty('text-align');
                                                if (!block.getAttribute('style') || !block.getAttribute('style').trim()) block.removeAttribute('style');
                                            }
                                        }
                                    }
                                    notifyEditorChanged();
                                    syncFormattingState();
                                }

                                function getCurrentTodoLabel() {
                                    const selection = window.getSelection();
                                    if (!selection || selection.rangeCount === 0) return null;
                                    let node = selection.anchorNode;
                                    if (!node || !editor.contains(node)) return null;
                                    if (node.nodeType === Node.TEXT_NODE) node = node.parentElement;
                                    if (!node || !node.closest) return null;
                                    const label = node.closest(".todo-text, .todo-item span");
                                    return label && editor.contains(label) ? label : null;
                                }

                                function runEditorCommand(cmd, value) {
                                    ensureEditorFocus();
                                    document.execCommand(cmd, false, value === undefined ? null : value);
                                    saveCurrentSelection();
                                    notifyEditorChanged();
                                    syncFormattingState();
                                }
                                function applyFontSize(level) {
                                    level = Math.max(1, Math.min(7, parseInt(level, 10) || 3));
                                    ensureEditorFocus();
                                    pendingFontSize = level;
                                    document.execCommand('fontSize', false, String(level));
                                    notifyEditorChanged();
                                    syncFormattingState(true);
                                }
                                function toggleListCommand(listCmd) {
                                    ensureEditorFocus();
                                    const currentLabel = getCurrentTodoLabel();
                                    if (currentLabel !== null) exitTodoAt(currentLabel.closest('.todo-item'));
                                    document.execCommand(listCmd, false, null);
                                    notifyEditorChanged();
                                    syncFormattingState();
                                }
                                function focusEditable(element, atStart) {
                                    if (!element) return;
                                    editor.focus();
                                    const range = document.createRange();
                                    range.selectNodeContents(element);
                                    range.collapse(!!atStart);
                                    const selection = window.getSelection();
                                    selection.removeAllRanges();
                                    selection.addRange(range);
                                }

                                function isCaretAtEdge(element, atStart) {
                                    const selection = window.getSelection();
                                    if (!selection || selection.rangeCount === 0 || !selection.isCollapsed) return false;
                                    const current = selection.getRangeAt(0);
                                    if (!element.contains(current.startContainer) && current.startContainer !== element) return false;
                                    const probe = document.createRange();
                                    probe.selectNodeContents(element);
                                    probe.setEnd(current.startContainer, current.startOffset);
                                    const textBefore = probe.toString().length;
                                    return atStart ? textBefore === 0 : textBefore === (element.textContent || "").length;
                                }

                                function createTodoTask(initialText) {
                                    const task = document.createElement("div");
                                    task.className = "todo-item";
                                    task.setAttribute("data-todo-item", "true");

                                    const checkbox = document.createElement("input");
                                    checkbox.type = "checkbox";
                                    checkbox.className = "todo-checkbox";
                                    checkbox.setAttribute("contenteditable", "false");

                                    const label = document.createElement("span");
                                    label.className = "todo-text";
                                    label.textContent = initialText || "";

                                    task.appendChild(checkbox);
                                    task.appendChild(label);
                                    return { task: task, checkbox: checkbox, label: label };
                                }

                                function createPlainParagraph() {
                                    const paragraph = document.createElement("div");
                                    paragraph.appendChild(document.createElement("br"));
                                    return paragraph;
                                }

                                function exitTodoAt(task) {
                                    const paragraph = createPlainParagraph();
                                    if (task && task.parentNode) {
                                        if ((task.textContent || "").trim().length === 0) {
                                            task.parentNode.replaceChild(paragraph, task);
                                        } else {
                                            task.parentNode.insertBefore(paragraph, task.nextSibling);
                                        }
                                    } else {
                                        editor.appendChild(paragraph);
                                    }
                                    focusEditable(paragraph, true);
                                    notifyEditorChanged();
                                }

                                function insertChecklistItem() {
                                    ensureEditorFocus();
                                    const selectionForList = window.getSelection();
                                    if (selectionForList && selectionForList.rangeCount > 0) {
                                        let listNode = selectionForList.getRangeAt(0).startContainer;
                                        if (listNode && listNode.nodeType === Node.TEXT_NODE) listNode = listNode.parentElement;
                                        const list = listNode && listNode.closest ? listNode.closest('ul, ol') : null;
                                        if (list && editor.contains(list)) document.execCommand(list.tagName.toLowerCase() === 'ol' ? 'insertOrderedList' : 'insertUnorderedList', false, null);
                                    }
                                    const currentLabel = getCurrentTodoLabel();
                                    const currentTask = currentLabel ? currentLabel.closest(".todo-item") : null;

                                    if (currentTask && (currentLabel.textContent || "").trim().length === 0) {
                                        exitTodoAt(currentTask);
                                        syncFormattingState();
                                        AndroidBridge.requestKeyboard();
                                        return;
                                    }

                                    const selection = window.getSelection();
                                    let range = null;
                                    if (selection && selection.rangeCount > 0) {
                                        const activeRange = selection.getRangeAt(0);
                                        if (editor.contains(activeRange.commonAncestorContainer)) {
                                            range = activeRange.cloneRange();
                                        }
                                    }

                                    const created = createTodoTask("");
                                    if (currentTask && currentTask.parentNode) {
                                        currentTask.parentNode.insertBefore(created.task, currentTask.nextSibling);
                                    } else if (range) {
                                        range.deleteContents();
                                        let topChild = range.startContainer;
                                        while (topChild && topChild !== editor && topChild.parentNode !== editor) {
                                            topChild = topChild.parentNode;
                                        }
                                        if (topChild && topChild !== editor && topChild.parentNode === editor) {
                                            const isEmptyBlock = topChild.nodeType === Node.ELEMENT_NODE &&
                                                (topChild.textContent || "").trim().length === 0 &&
                                                !topChild.querySelector("img, video, audio, input");
                                            if (isEmptyBlock) {
                                                editor.replaceChild(created.task, topChild);
                                            } else {
                                                editor.insertBefore(created.task, topChild.nextSibling);
                                            }
                                        } else {
                                            editor.appendChild(created.task);
                                        }
                                    } else {
                                        editor.appendChild(created.task);
                                    }

                                    focusEditable(created.label, true);
                                    notifyEditorChanged();
                                    syncFormattingState();
                                    AndroidBridge.requestKeyboard();
                                }

                                function splitTodoAtCaret(label, currentTask) {
                                    const selection = window.getSelection();
                                    if (!selection || selection.rangeCount === 0) return;
                                    const range = selection.getRangeAt(0);
                                    if (!label.contains(range.startContainer) && range.startContainer !== label) return;

                                    range.deleteContents();
                                    range.collapse(true);
                                    const tailRange = document.createRange();
                                    tailRange.setStart(range.startContainer, range.startOffset);
                                    tailRange.setEnd(label, label.childNodes.length);
                                    const trailingContent = tailRange.extractContents();

                                    const created = createTodoTask("");
                                    created.label.appendChild(trailingContent);
                                    currentTask.parentNode.insertBefore(created.task, currentTask.nextSibling);
                                    focusEditable(created.label, true);
                                    notifyEditorChanged();
                                }

                                function mergeWithPreviousTask(label, task) {
                                    const previous = task.previousElementSibling;
                                    if (!previous || !previous.classList.contains("todo-item")) return false;
                                    const previousLabel = getTodoLabel(previous);
                                    if (!previousLabel) return false;

                                    const previousText = previousLabel.textContent || "";
                                    const currentText = label.textContent || "";
                                    if (previousText.length && currentText.length &&
                                        !/\s$/.test(previousText) && !/^\s/.test(currentText)) {
                                        previousLabel.appendChild(document.createTextNode(" "));
                                    }
                                    while (label.firstChild) previousLabel.appendChild(label.firstChild);
                                    task.remove();
                                    focusEditable(previousLabel, false);
                                    notifyEditorChanged();
                                    return true;
                                }

                                normalizeTodoTasks();
                                lastSavedRenderedHtml = serializeEditorHtml();
                                hasUserEditedBody = false;
                                pushStatsOnly();
                                syncFormattingState();

                                editor.addEventListener("input", function() {
                                    if (pendingPostInputRichReplace) {
                                        const pending = pendingPostInputRichReplace;
                                        pendingPostInputRichReplace = null;
                                        if (Date.now() - pending.at <= 150 && pending.plain && pending.html) {
                                            const selection = window.getSelection();
                                            if (selection && selection.rangeCount > 0 && selection.isCollapsed) {
                                                const curRange = selection.getRangeAt(0);
                                                const node = curRange.startContainer;
                                                const endOffset = curRange.startOffset;
                                                const len = pending.plain.length;
                                                if (node && node.nodeType === Node.TEXT_NODE && endOffset >= len) {
                                                    const val = node.nodeValue || "";
                                                    if (val.slice(endOffset - len, endOffset) === pending.plain) {
                                                        const replaceRange = document.createRange();
                                                        replaceRange.setStart(node, endOffset - len);
                                                        replaceRange.setEnd(node, endOffset);
                                                        selection.removeAllRanges();
                                                        selection.addRange(replaceRange);
                                                        if (applyRichHtmlPaste(pending.html)) {
                                                            return;
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    pendingFontSize = null;
                                    saveCurrentSelection();
                                    notifyEditorChanged(true);
                                    scheduleFormattingSync(120);
                                });

                                editor.addEventListener("change", function(event) {
                                    const checkbox = event.target;
                                    if (!checkbox || checkbox.type !== "checkbox" ||
                                        !checkbox.closest(".todo-item") || !editor.contains(checkbox)) return;
                                    syncTodoTask(checkbox.closest(".todo-item"));
                                    notifyEditorChanged();
                                });

                                let lastTodoActionAt = 0;
                                function handleTodoEnter(event) {
                                    const currentLabel = getCurrentTodoLabel();
                                    if (!currentLabel) return false;
                                    const currentTask = currentLabel.closest(".todo-item");
                                    if (!currentTask) return false;
                                    const now = Date.now();
                                    if (now - lastTodoActionAt < 50) {
                                        event.preventDefault();
                                        return true;
                                    }
                                    lastTodoActionAt = now;
                                    event.preventDefault();
                                    if ((currentLabel.textContent || "").trim().length === 0) {
                                        exitTodoAt(currentTask);
                                    } else {
                                        splitTodoAtCaret(currentLabel, currentTask);
                                    }
                                    return true;
                                }

                                function handleTodoBackspace(event) {
                                    const currentLabel = getCurrentTodoLabel();
                                    if (!currentLabel || !isCaretAtEdge(currentLabel, true)) return false;
                                    const currentTask = currentLabel.closest(".todo-item");
                                    if (!currentTask) return false;
                                    const now = Date.now();
                                    if (now - lastTodoActionAt < 50) {
                                        event.preventDefault();
                                        return true;
                                    }
                                    if ((currentLabel.textContent || "").length === 0) {
                                        lastTodoActionAt = now;
                                        event.preventDefault();
                                        exitTodoAt(currentTask);
                                        return true;
                                    }
                                    const previousTask = currentTask.previousElementSibling;
                                    if (previousTask && previousTask.classList.contains("todo-item")) {
                                        lastTodoActionAt = now;
                                        event.preventDefault();
                                        mergeWithPreviousTask(currentLabel, currentTask);
                                        return true;
                                    }
                                    return false;
                                }

                                editor.addEventListener("beforeinput", function(event) {
                                    if (event.inputType === "insertParagraph" || event.inputType === "insertLineBreak") {
                                        handleTodoEnter(event);
                                        return;
                                    }
                                    if (event.inputType === "deleteContentBackward") {
                                        handleTodoBackspace(event);
                                        return;
                                    }
                                    if (Date.now() - lastRichPasteAt >= 150) {
                                        const isPasteType = event.inputType === "insertFromPaste";
                                        const isTextType = (event.inputType === "insertText" || event.inputType === "insertReplacementText") && !event.isComposing;
                                        if (isPasteType || isTextType) {
                                            const inputData = typeof event.data === "string"
                                                ? event.data
                                                : (event.dataTransfer ? (event.dataTransfer.getData("text/plain") || "") : "");
                                            const dtHtml = event.dataTransfer ? (event.dataTransfer.getData("text/html") || "") : "";
                                            const normalizedInput = normalizeClipboardCompareText(inputData);
                                            if (normalizedInput.length > 0 && (isPasteType || normalizedInput.length >= 2)) {
                                                const matchedHtml = resolveRichHtmlForPaste(inputData, dtHtml, true, !isPasteType);
                                                if (matchedHtml) {
                                                    if (event.cancelable) {
                                                        event.preventDefault();
                                                        if (!applyRichHtmlPaste(matchedHtml)) {
                                                            insertPlainTextAtSelection(inputData);
                                                            lastRichPasteAt = Date.now();
                                                            pendingFontSize = null;
                                                            saveCurrentSelection();
                                                            scheduleStatsUpdate(true);
                                                            scheduleEditorSync(250);
                                                            scheduleFormattingSync(100);
                                                        }
                                                    } else if (inputData.indexOf("\n") === -1 && inputData.indexOf("\r") === -1) {
                                                        pendingPostInputRichReplace = {
                                                            html: matchedHtml,
                                                            plain: inputData,
                                                            at: Date.now()
                                                        };
                                                    }
                                                }
                                            }
                                        }
                                    }
                                });

                                editor.addEventListener("keydown", function(event) {
                                    if (event.key === "Enter" && !event.shiftKey) {
                                        handleTodoEnter(event);
                                        return;
                                    }
                                    if (event.key === "Backspace") {
                                        handleTodoBackspace(event);
                                    }
                                });

                                document.addEventListener("click", function(event) {
                                    const target = event.target;
                                    if (!target || editor.contains(target)) return;
                                    if (target.closest && target.closest("input, button, a, textarea, select, [contenteditable='true']")) return;
                                    if (target !== document.body && target !== document.documentElement) return;
                                    if (event.clientY < editor.getBoundingClientRect().bottom) return;
                                    editor.focus();
                                    AndroidBridge.requestKeyboard();
                                });

                                function clearHighlight() {
                                    ensureEditorFocus();
                                    document.execCommand('hiliteColor', false, 'transparent');
                                    document.execCommand('backColor', false, 'transparent');
                                    const selection = window.getSelection();
                                    if (!selection || selection.rangeCount === 0 || selection.isCollapsed) return;
                                    const range = selection.getRangeAt(0);
                                    const walker = document.createTreeWalker(editor, NodeFilter.SHOW_ELEMENT);
                                    const affected = [];
                                    let element;
                                    while ((element = walker.nextNode())) {
                                        if (!element.style || !element.style.backgroundColor) continue;
                                        try { if (range.intersectsNode(element)) affected.push(element); } catch (_) {}
                                    }
                                    affected.forEach(function(item) {
                                        item.style.removeProperty('background-color');
                                        if (!item.getAttribute('style') || !item.getAttribute('style').trim()) item.removeAttribute('style');
                                    });
                                }
                                function clearFormatting() {
                                    ensureEditorFocus();
                                    document.execCommand('removeFormat', false, null);
                                    clearHighlight();
                                    pendingFontSize = 3;
                                    document.execCommand('fontSize', false, '3');
                                    notifyEditorChanged();
                                    syncFormattingState(true);
                                }
                                function insertBase64Image(src) {
                                    ensureEditorFocus();
                                    const html = '<img src="' + src + '" /><br>';
                                    document.execCommand('insertHTML', false, html);
                                    saveCurrentSelection();
                                    notifyEditorChanged();
                                }
                            </script>
                            </body>
                            </html>
                        """.trimIndent()

                        loadDataWithBaseURL(buildNoteBaseUrl(note.id), editorHtml, "text/html", "UTF-8", null)
                        webViewRef = this
                    }
                }
                )
            }


        }
    }

    // نافذة اختيار مصدر الصورة (معرض الصور أو التقاط صورة بالكاميرا)
    if (showImageSourceDialog) {
        AlertDialog(
            onDismissRequest = { showImageSourceDialog = false },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = { Text(AppLanguage.text(context, "Insert Image", "إدراج صورة"), color = AmoledPalette.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AmoledPalette.Border),
                        colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.CardElevated),
                        onClick = {
                            showImageSourceDialog = false
                            onPickerStateChange(true)
                            runCatching { galleryImageLauncher.launch(arrayOf("image/*")) }.onFailure {
                                onPickerStateChange(false)
                                Toast.makeText(context, AppLanguage.text(context, "Could not open image picker.", "تعذّر فتح معرض الصور."), Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = AmoledPalette.Success)
                        Spacer(Modifier.width(10.dp))
                        Text(AppLanguage.text(context, "Choose from Gallery", "اختيار من المعرض"), color = AmoledPalette.TextPrimary)
                    }
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AmoledPalette.Border),
                        colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.CardElevated),
                        onClick = {
                            showImageSourceDialog = false
                            onPickerStateChange(true)
                            runCatching { cameraImageLauncher.launch(null) }.onFailure {
                                onPickerStateChange(false)
                                Toast.makeText(context, AppLanguage.text(context, "No camera app available.", "لا يوجد تطبيق كاميرا متاح."), Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = AmoledPalette.Accent)
                        Spacer(Modifier.width(10.dp))
                        Text(AppLanguage.text(context, "Take a New Photo", "التقاط صورة جديدة"), color = AmoledPalette.TextPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showImageSourceDialog = false }) {
                    Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextMuted)
                }
            }
        )
    }


    if (showPrivatePdfWarning) {
        AlertDialog(
            onDismissRequest = { showPrivatePdfWarning = false },
            shape = AmoledDialogShape,
            containerColor = AmoledPalette.Card,
            tonalElevation = 0.dp,
            title = {
                Text(AppLanguage.text(context, "Export private note?", "تصدير الملاحظة الخاصة؟"), color = AmoledPalette.TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    AppLanguage.text(context, "The PDF will be created outside the encrypted vault and will not be protected by the app passcode. Continue only if you want an external copy of this note.", "سيتم إنشاء ملف PDF خارج الخزنة المشفّرة، ولن يكون محميًا برمز مرور التطبيق. تابع فقط إذا كنت تريد نسخة خارجية من هذه الملاحظة."),
                    color = AmoledPalette.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = { showPrivatePdfWarning = false; launchPdfExport() },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = AmoledPalette.Accent, contentColor = AmoledPalette.OnAccent)
                ) {
                    Text(AppLanguage.text(context, "Continue", "متابعة"), color = AmoledPalette.OnAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPrivatePdfWarning = false }) {
                    Text(AppLanguage.text(context, "Cancel", "إلغاء"), color = AmoledPalette.TextSecondary)
                }
            }
        )
    }

}