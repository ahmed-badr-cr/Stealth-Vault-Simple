package com.stealth.vaultnotes

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.DocumentsContract
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FilterOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import javax.crypto.SecretKey

internal data class VaultTransferEntry(
    var sourceUri: String? = null,
    var blobPrefix: String? = null,
    var itemId: String? = null,
    var targetUri: String? = null,
    var temporaryName: String? = null,
    var state: String = "PENDING"
)

internal data class VaultTransferJournal(
    val id: String,
    val operation: String,
    val createdAt: Long,
    val mediaType: String? = null,
    val subFolder: String? = null,
    val sourceUris: List<String> = emptyList(),
    val selectedItems: List<VaultFileItem> = emptyList(),
    val destinationTreeUri: String? = null,
    val entries: MutableList<VaultTransferEntry> = mutableListOf(),
    val isDecoy: Boolean = false
)

data class VaultTransferProgress(
    val transferId: String,
    val vaultMode: VaultMode,
    val operation: String,
    val total: Int,
    val processed: Int = 0,
    val completed: Int = 0,
    val failed: Int = 0
) {
    val fraction: Float
        get() = if (total <= 0) 0f else processed.coerceIn(0, total).toFloat() / total.toFloat()

    val percent: Int
        get() = if (total <= 0) 0 else (processed.coerceIn(0, total) * 100) / total

    val currentItemNumber: Int
        get() {
            if (total <= 0) return 0
            val safeProcessed = processed.coerceIn(0, total)
            return if (safeProcessed >= total) total else safeProcessed + 1
        }
}

internal fun VaultTransferProgress?.visibleForMode(mode: VaultMode): VaultTransferProgress? =
    this?.takeIf { it.vaultMode == mode }

private class TransferCountingOutputStream(output: OutputStream) : FilterOutputStream(output) {
    var bytesWritten: Long = 0L
    override fun write(value: Int) {
        out.write(value)
        bytesWritten++
    }
    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        out.write(buffer, offset, length)
        bytesWritten += length
    }
}

object VaultTransferManager {
    private val gson = Gson()
    private val progressLock = Any()
    private val _progressFlow = MutableStateFlow<VaultTransferProgress?>(null)
    val progressFlow: StateFlow<VaultTransferProgress?> = _progressFlow.asStateFlow()

    internal fun updateProgress(progress: VaultTransferProgress) {
        synchronized(progressLock) {
            _progressFlow.value = progress
        }
    }

    internal fun clearProgress(transferId: String) {
        synchronized(progressLock) {
            if (_progressFlow.value?.transferId == transferId) {
                _progressFlow.value = null
            }
        }
    }

    private const val JOURNAL_PREFIX = "vault_transfer_"
    private const val DECOY_JOURNAL_PREFIX = "decoy_vault_transfer_"
    private fun journalPrefix(mode: VaultMode): String = if (mode == VaultMode.DECOY) DECOY_JOURNAL_PREFIX else JOURNAL_PREFIX

    fun startImport(
        context: Context,
        uris: List<Uri>,
        mediaType: VaultMediaType,
        subFolder: String
    ): Boolean {
        if (uris.isEmpty()) return false
        return start(context, VaultTransferJournal(
            id = UUID.randomUUID().toString(),
            operation = "IMPORT",
            createdAt = System.currentTimeMillis(),
            mediaType = mediaType.name,
            subFolder = canonicalizeVaultSubFolder(subFolder),
            sourceUris = uris.map { it.toString() },
            entries = uris.mapIndexed { index, uri ->
                VaultTransferEntry(
                    sourceUri = uri.toString(),
                    blobPrefix = "xfer_${UUID.randomUUID().toString().take(8)}_${index}_"
                )
            }.toMutableList()
        ))
    }

    fun startExport(
        context: Context,
        items: List<VaultFileItem>,
        destinationTreeUri: Uri
    ): Boolean {
        if (items.isEmpty()) return false
        val id = UUID.randomUUID().toString()
        return start(context, VaultTransferJournal(
            id = id,
            operation = "EXPORT",
            createdAt = System.currentTimeMillis(),
            selectedItems = items,
            destinationTreeUri = destinationTreeUri.toString(),
            entries = items.mapIndexed { index, item ->
                VaultTransferEntry(
                    itemId = item.id,
                    temporaryName = ".svxfer_${id}_${index}.part"
                )
            }.toMutableList()
        ))
    }

    @Synchronized
    private fun start(context: Context, journal: VaultTransferJournal): Boolean {
        // The service is intentionally single-transfer: this keeps one scoped key,
        // one journal, and one foreground lifecycle active at a time.
        if (SecurityCrypto.hasActiveTransfers()) return false
        val scope = try {
            SecurityCrypto.captureTransferScope(journal.id)
        } catch (_: Exception) {
            return false
        }
        val scopedJournal = journal.copy(isDecoy = scope.mode == VaultMode.DECOY)
        val journalFile = journalFile(context, scopedJournal.id, scope.mode)
        return try {
            writeJournal(journalFile, scopedJournal, scope.key)
            updateProgress(
                VaultTransferProgress(
                    transferId = scopedJournal.id,
                    vaultMode = scope.mode,
                    operation = scopedJournal.operation,
                    total = scopedJournal.entries.size
                )
            )
            val intent = Intent(context, VaultTransferService::class.java)
                .putExtra(VaultTransferService.EXTRA_TRANSFER_ID, journal.id)
            ContextCompat.startForegroundService(context, intent)
            true
        } catch (_: Exception) {
            clearProgress(journal.id)
            journalFile.delete()
            SecurityCrypto.finishTransferKey(journal.id)
            false
        }
    }

    internal fun journalFile(context: Context, id: String, mode: VaultMode = VaultMode.PRIMARY): File =
        File(context.filesDir, journalPrefix(mode) + id + ".enc")

    internal fun writeJournal(file: File, journal: VaultTransferJournal, key: SecretKey) {
        val encrypted = SecurityCrypto.encryptBytesForTransfer(
            key,
            gson.toJson(journal).toByteArray(Charsets.UTF_8)
        )
        val temp = File(file.parentFile, file.name + "." + UUID.randomUUID() + ".tmp")
        val backup = File(file.parentFile, file.name + ".bak")
        try {
            java.io.FileOutputStream(temp).use { output ->
                output.write(encrypted)
                output.flush()
                output.fd.sync()
            }
            try {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
                backup.delete()
            } catch (_: Exception) {
                if (file.exists()) {
                    if (backup.exists()) backup.delete()
                    check(file.renameTo(backup)) { "Unable to preserve previous transfer journal" }
                }
                try {
                    check(temp.renameTo(file)) { "Unable to finalize transfer journal" }
                    backup.delete()
                } catch (e: Exception) {
                    if (backup.exists()) backup.renameTo(file)
                    throw e
                }
            }
        } catch (e: Exception) {
            if (temp.exists()) temp.delete()
            throw e
        }
    }

    internal fun readJournal(file: File, key: SecretKey): VaultTransferJournal {
        val json = String(
            SecurityCrypto.decryptBytesForTransfer(key, file.readBytes()),
            Charsets.UTF_8
        )
        return gson.fromJson(json, VaultTransferJournal::class.java)
            ?: throw IllegalStateException("Transfer journal is invalid")
    }

    /**
     * Reconciles interrupted transfers only after the user has unlocked the vault.
     * Incomplete imports are rolled back; completed imports keep their vault copy and
     * retry deletion of the original. Incomplete exports are removed from the target.
     */
    fun recoverPending(context: Context) {
        val scope = SecurityCrypto.activeTransferScope()
        val key = scope.key
        val prefix = journalPrefix(scope.mode)
        context.filesDir.listFiles()?.filter {
            it.name.startsWith(prefix) && it.name.endsWith(".enc.bak")
        }?.forEach { backup ->
            val journalId = backup.name.removePrefix(prefix).removeSuffix(".enc.bak")
            if (SecurityCrypto.transferKey(journalId) != null) return@forEach
            val target = File(context.filesDir, backup.name.removeSuffix(".bak"))
            if (!target.exists()) backup.renameTo(target) else backup.delete()
        }
        val journalFiles = context.filesDir.listFiles()?.filter {
            it.name.startsWith(prefix) && it.name.endsWith(".enc")
        }.orEmpty()
        val hasIndexOnDisk = StorageRepository.hasVaultIndexOnDisk(context, scope.mode)
        val index = if (hasIndexOnDisk) {
            StorageRepository.loadVaultFilesForTransfer(context, key, scope.mode)
                ?: throw IllegalStateException("Vault index could not be read safely")
        } else {
            emptyList()
        }
        val blobDir = StorageRepository.getVaultBlobDir(context, scope.mode)
        journalFiles.forEach { file ->
            val journal = try {
                readJournal(file, key)
            } catch (_: Exception) {
                // An unreadable journal must not trigger destructive cleanup.
                return@forEach
            }
            if (SecurityCrypto.transferKey(journal.id) != null) return@forEach
            if (!hasIndexOnDisk && journal.operation == "EXPORT") return@forEach
            var cleanupComplete = true
            when (journal.operation) {
                "IMPORT" -> {
                    journal.entries.forEach { entry ->
                        val prefix = entry.blobPrefix
                        if (prefix != null) {
                            val committed = index.any { it.encryptedFileName.startsWith(prefix) }
                            if (committed) {
                                if (entry.state != "ORIGINAL_DELETED") {
                                    entry.sourceUri?.let { source ->
                                        val uri = Uri.parse(source)
                                        val exists = runCatching { DocumentFile.fromSingleUri(context, uri)?.exists() == true }.getOrDefault(false)
                                        if (exists) SecurityCrypto.deleteOriginalDocument(context, uri)
                                    }
                                }
                            } else {
                                blobDir.listFiles()?.filter { it.name.startsWith(prefix) }?.forEach { candidate ->
                                    StorageRepository.resolveSafeBlobFile(context, candidate.name, scope.mode)?.let { safe ->
                                        if (safe.exists() && !safe.delete() && safe.exists()) cleanupComplete = false
                                    }
                                }
                            }
                        }
                        entry.sourceUri?.let { source ->
                            releaseImportUriPermission(context, Uri.parse(source))
                        }
                    }
                }
                "EXPORT" -> {
                    val destination = journal.destinationTreeUri?.let {
                        DocumentFile.fromTreeUri(context, Uri.parse(it))
                    }
                    val destinationFiles = destination?.listFiles().orEmpty()
                    journal.entries.forEach { entry ->
                        val item = journal.selectedItems.firstOrNull { it.id == entry.itemId }
                        when (entry.state) {
                            "COPYING", "PENDING", "FAILED" -> {
                                entry.targetUri?.let { target ->
                                    val uri = Uri.parse(target)
                                    val exists = runCatching { DocumentFile.fromSingleUri(context, uri)?.exists() == true }.getOrDefault(false)
                                    if (exists && !deleteDocument(context, uri)) cleanupComplete = false
                                }
                                entry.temporaryName?.let { name ->
                                    destinationFiles.filter { it.name == name }.forEach {
                                        if (!it.delete() && it.exists()) cleanupComplete = false
                                    }
                                }
                            }
                            "OUTPUT_COMPLETE" -> {
                                if (item != null && index.none { it.id == item.id }) {
                                    StorageRepository.resolveSafeBlobFile(context, item.encryptedFileName, scope.mode)?.let { blob ->
                                        if (blob.exists() && !blob.delete() && blob.exists()) cleanupComplete = false
                                    }
                                }
                            }
                            "COMMITTED" -> {
                                item?.let {
                                    StorageRepository.resolveSafeBlobFile(context, it.encryptedFileName, scope.mode)?.let { blob ->
                                        if (blob.exists() && !blob.delete() && blob.exists()) cleanupComplete = false
                                    }
                                }
                            }
                        }
                    }
                    destinationFiles.filter { it.name?.startsWith(".svxfer_${journal.id}_") == true }
                        .forEach { if (!it.delete() && it.exists()) cleanupComplete = false }
                }
            }
            if (cleanupComplete) file.delete()
        }
        // Only temporary files belonging to a transfer are eligible for cleanup.
        if (!SecurityCrypto.hasActiveTransfers()) {
            blobDir.listFiles()?.filter { it.name.startsWith("xfer_") && it.name.endsWith(".tmp") }
                ?.forEach { candidate -> StorageRepository.resolveSafeBlobFile(context, candidate.name, scope.mode)?.delete() }
        }
    }

    internal fun releaseImportUriPermission(context: Context, uri: Uri) {
        val resolver = context.contentResolver
        runCatching {
            resolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        runCatching {
            resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun deleteDocument(context: Context, uri: Uri): Boolean {
        return try {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        } catch (_: Exception) {
            DocumentFile.fromSingleUri(context, uri)?.delete() == true
        }
    }

}

class VaultTransferService : Service() {
    companion object {
    const val EXTRA_TRANSFER_ID = "vault_transfer_id"
    const val EXTRA_VAULT_MODE = "vault_mode"
    const val EXTRA_COMPLETED_COUNT = "completed_count"
    const val EXTRA_TOTAL_COUNT = "total_count"
    const val ACTION_FINISHED = "com.stealth.vaultnotes.VAULT_TRANSFER_FINISHED"
    private const val CHANNEL_ID = "vault_background_transfer"
    private const val NOTIFICATION_ID = 7314
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var transferWakeLock: PowerManager.WakeLock? = null
    private val activeTransferId = java.util.concurrent.atomic.AtomicReference<String?>(null)
    @Volatile private var activeTransferMode: VaultMode? = null
    @Volatile private var latestStartId: Int = 0
    private val wakeLockLock = Any()
    @Volatile private var originalsRemaining: Int = 0
    @Volatile private var lastCompletedCount: Int = 0
    @Volatile private var lastTotalCount: Int = 0

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildIndeterminateNotification(): Notification {
        createNotificationChannel()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(AppLanguage.text(this, "Background activity", "نشاط في الخلفية"))
            .setContentText(AppLanguage.text(this, "Background task in progress", "جارٍ تنفيذ عملية في الخلفية"))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setProgress(0, 0, true)
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startAndStopForegroundEarly(startId: Int) {
        runCatching { startForegroundCompat(buildIndeterminateNotification()) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        if (activeTransferId.get() != null) return START_NOT_STICKY
        val transferId = intent?.getStringExtra(EXTRA_TRANSFER_ID)
        if (transferId.isNullOrBlank()) {
            startAndStopForegroundEarly(startId)
            return START_NOT_STICKY
        }
        val scope = SecurityCrypto.transferScope(transferId)
        if (scope == null) {
            VaultTransferManager.clearProgress(transferId)
            SecurityCrypto.finishTransferKey(transferId)
            sendTransferFinished(false, "TRANSFER", mode = null)
            startAndStopForegroundEarly(startId)
            return START_NOT_STICKY
        }
        if (!activeTransferId.compareAndSet(null, transferId)) return START_NOT_STICKY
        activeTransferMode = scope.mode
        val notification = buildIndeterminateNotification()
        try {
            startForegroundCompat(notification)
        } catch (_: Exception) {
            if (activeTransferId.compareAndSet(transferId, null)) {
                activeTransferMode = null
                VaultTransferManager.clearProgress(transferId)
                SecurityCrypto.finishTransferKey(transferId)
                releaseTransferWakeLock()
                sendTransferFinished(false, "TRANSFER", mode = scope.mode)
            }
            stopSelf(latestStartId)
            return START_NOT_STICKY
        }
        try {
            synchronized(wakeLockLock) {
                val powerManager = getSystemService(PowerManager::class.java)
                transferWakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "NotesApp:BackgroundTask"
                ).apply {
                    setReferenceCounted(false)
                    acquire(6L * 60L * 60L * 1000L)
                }
            }
        } catch (_: Exception) {
            if (activeTransferId.compareAndSet(transferId, null)) {
                activeTransferMode = null
                VaultTransferManager.clearProgress(transferId)
                SecurityCrypto.finishTransferKey(transferId)
                releaseTransferWakeLock()
                sendTransferFinished(false, "TRANSFER", mode = scope.mode)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(latestStartId)
            return START_NOT_STICKY
        }

        serviceScope.launch {
            var success = false
            var operation = "TRANSFER"
            try {
                val file = VaultTransferManager.journalFile(this@VaultTransferService, transferId, scope.mode)
                val journal = VaultTransferManager.readJournal(file, scope.key)
                operation = journal.operation
                originalsRemaining = 0
                lastCompletedCount = 0
                lastTotalCount = journal.entries.size
                success = when (journal.operation) {
                    "IMPORT" -> runImport(journal, file, scope)
                    "EXPORT" -> runExport(journal, file, scope)
                    else -> false
                }
                if (success) file.delete()
            } catch (e: Exception) {
                CrashReportManager.recordEvent(this@VaultTransferService, "Vault background transfer failed", e)
                success = false
            } finally {
                if (activeTransferId.compareAndSet(transferId, null)) {
                    activeTransferMode = null
                    VaultTransferManager.clearProgress(transferId)
                    SecurityCrypto.finishTransferKey(transferId)
                    releaseTransferWakeLock()
                    sendTransferFinished(
                        success,
                        operation,
                        if (operation == "IMPORT") originalsRemaining else null,
                        scope.mode,
                        completedCount = lastCompletedCount,
                        totalCount = lastTotalCount
                    )
                    stopForeground(STOP_FOREGROUND_REMOVE)
                }
                stopSelf(latestStartId)
            }
        }
        return START_NOT_STICKY
    }

    private fun runImport(
        journal: VaultTransferJournal,
        journalFile: File,
        scope: TransferSessionScope
    ): Boolean {
        val key = scope.key
        // Read once before touching sources. A corrupt/unreadable index must never
        // be replaced by a newly constructed partial list.
        StorageRepository.loadVaultFilesForTransfer(this, key, scope.mode)
            ?: throw IllegalStateException("Vault index is unreadable")
        val type = VaultMediaType.valueOf(journal.mediaType ?: return false)
        var completed = 0
        originalsRemaining = 0
        lastCompletedCount = 0
        lastTotalCount = journal.entries.size
        VaultTransferManager.updateProgress(
            VaultTransferProgress(
                transferId = journal.id,
                vaultMode = scope.mode,
                operation = journal.operation,
                total = journal.entries.size
            )
        )
        journal.entries.forEachIndexed entryLoop@ { index, entry ->
            val uri = entry.sourceUri?.let(Uri::parse) ?: run {
                reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
                return@entryLoop
            }
            val prefix = entry.blobPrefix ?: run {
                VaultTransferManager.releaseImportUriPermission(this, uri)
                reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
                return@entryLoop
            }
            val item = SecurityCrypto.importAndMoveFileViaSAF(
                this, uri, type, journal.subFolder ?: "General", prefix, scope.mode
            ) ?: run {
                VaultTransferManager.releaseImportUriPermission(this, uri)
                reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
                return@entryLoop
            }

            // Merge into the latest index under StorageRepository's shared lock so
            // a concurrent app lifecycle transition cannot overwrite unrelated rows.
            val saved = StorageRepository.updateVaultFilesForTransfer(this, key, scope.mode) { current ->
                current.toMutableList().apply { add(item) }
            }
            if (!saved) {
                StorageRepository.resolveSafeBlobFile(this, item.encryptedFileName, scope.mode)?.delete()
                VaultTransferManager.releaseImportUriPermission(this, uri)
                reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
                return@entryLoop
            }

            entry.itemId = item.id
            entry.state = "INDEXED"
            VaultTransferManager.writeJournal(journalFile, journal, key)
            val originalExists = runCatching { DocumentFile.fromSingleUri(this, uri)?.exists() == true }.getOrDefault(false)
            val originalDeleted = !originalExists || SecurityCrypto.deleteOriginalDocument(this, uri)
            if (!originalDeleted) originalsRemaining++
            entry.state = if (originalDeleted) "ORIGINAL_DELETED" else "INDEXED_ORIGINAL_REMAINS"
            VaultTransferManager.writeJournal(journalFile, journal, key)
            VaultTransferManager.releaseImportUriPermission(this, uri)
            completed++
            reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
        }
        return completed == journal.entries.size
    }

    private fun runExport(
        journal: VaultTransferJournal,
        journalFile: File,
        scope: TransferSessionScope
    ): Boolean {
        val key = scope.key
        val destinationUri = journal.destinationTreeUri?.let(Uri::parse) ?: return false
        val destination = DocumentFile.fromTreeUri(this, destinationUri) ?: return false
        var latestIndex = StorageRepository.loadVaultFilesForTransfer(this, key, scope.mode)
            ?: throw IllegalStateException("Vault index is unreadable")
        var completed = 0
        lastCompletedCount = 0
        lastTotalCount = journal.entries.size
        VaultTransferManager.updateProgress(
            VaultTransferProgress(
                transferId = journal.id,
                vaultMode = scope.mode,
                operation = journal.operation,
                total = journal.entries.size
            )
        )
        journal.entries.forEachIndexed { index, entry ->
            val item = journal.selectedItems.firstOrNull { it.id == entry.itemId } ?: run {
                reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
                return@forEachIndexed
            }
            if (latestIndex.none { it.id == item.id }) {
                val orphanBlob = StorageRepository.resolveSafeBlobFile(this, item.encryptedFileName, scope.mode)
                if (orphanBlob != null && orphanBlob.exists() && !orphanBlob.delete() && orphanBlob.exists()) {
                    entry.state = "OUTPUT_COMPLETE"
                    VaultTransferManager.writeJournal(journalFile, journal, key)
                } else {
                    entry.state = "COMMITTED"
                    VaultTransferManager.writeJournal(journalFile, journal, key)
                    completed++
                }
                reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
                return@forEachIndexed
            }

            val temporaryName = entry.temporaryName ?: run {
                reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
                return@forEachIndexed
            }
            val created = destination.createFile(item.mimeType, temporaryName) ?: run {
                reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
                return@forEachIndexed
            }
            entry.targetUri = created.uri.toString()
            entry.state = "COPYING"
            VaultTransferManager.writeJournal(journalFile, journal, key)
            try {
                val output = contentResolver.openOutputStream(created.uri)
                    ?: throw IllegalStateException("Unable to open destination")
                val counted = TransferCountingOutputStream(output)
                counted.use { SecurityCrypto.restoreFileToOutputStreamForTransfer(this, item, it, key, scope.mode) }
                val sourceFile = StorageRepository.resolveSafeBlobFile(this, item.encryptedFileName, scope.mode)
                    ?: throw IllegalArgumentException("Unsafe vault blob filename")
                if (item.isEncrypted == false) {
                    check(counted.bytesWritten == sourceFile.length()) { "Exported file size does not match the plaintext blob" }
                } else {
                    check(counted.bytesWritten >= 0L) { "Legacy encrypted export failed" }
                }
                val renamed = try {
                    created.renameTo(item.originalName)
                } catch (renameError: Exception) {
                    CrashReportManager.recordEvent(this, "Vault transfer SAF rename failed; using copy fallback", renameError)
                    false
                }
                if (!renamed) {
                    // Some SAF providers cannot rename documents. Copy the completed
                    // temporary document into a newly created final-name document instead.
                    val fallback = destination.createFile(item.mimeType, item.originalName)
                        ?: throw IllegalStateException("Unable to create final destination document")
                    entry.targetUri = fallback.uri.toString()
                    VaultTransferManager.writeJournal(journalFile, journal, key)
                    try {
                        val source = contentResolver.openInputStream(created.uri)
                            ?: throw IllegalStateException("Unable to reopen temporary destination")
                        val fallbackOutput = contentResolver.openOutputStream(fallback.uri)
                            ?: throw IllegalStateException("Unable to open final destination")
                        var fallbackBytes = 0L
                        source.use { input ->
                            fallbackOutput.use { output ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    if (count == 0) continue
                                    output.write(buffer, 0, count)
                                    fallbackBytes += count
                                }
                                output.flush()
                            }
                        }
                        check(fallbackBytes == counted.bytesWritten) {
                            "Fallback export size does not match the completed temporary document"
                        }
                    } catch (fallbackError: Exception) {
                        fallback.delete()
                        throw fallbackError
                    }
                    if (!created.delete() && created.exists()) {
                        CrashReportManager.recordEvent(this, "Vault transfer temporary document cleanup failed after verified fallback")
                    }
                }
                entry.state = "OUTPUT_COMPLETE"
                VaultTransferManager.writeJournal(journalFile, journal, key)

                // Remove only this selected item, merging against the latest index.
                // The blob is deleted only after the index commit succeeds.
                val indexSaved = StorageRepository.updateVaultFilesForTransfer(this, key, scope.mode) { current ->
                    current.filterNot { it.id == item.id }
                }
                if (indexSaved) {
                    val blob = StorageRepository.resolveSafeBlobFile(this, item.encryptedFileName, scope.mode)
                    if (blob != null && blob.exists() && !blob.delete() && blob.exists()) {
                        entry.state = "OUTPUT_COMPLETE"
                        VaultTransferManager.writeJournal(journalFile, journal, key)
                    } else {
                        entry.state = "COMMITTED"
                        VaultTransferManager.writeJournal(journalFile, journal, key)
                        completed++
                    }
                    latestIndex = latestIndex.filterNot { it.id == item.id }.toMutableList()
                }
                reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
            } catch (e: Exception) {
                CrashReportManager.recordEvent(this, "Vault transfer export item failed", e)
                if (entry.state == "COPYING") {
                    if (!created.delete() && created.exists()) {
                        CrashReportManager.recordEvent(this, "Vault transfer temporary destination cleanup failed")
                    }
                    entry.state = "FAILED"
                    VaultTransferManager.writeJournal(journalFile, journal, key)
                }
                reportTransferProgress(journal.id, scope.mode, journal.operation, index + 1, completed, journal.entries.size)
            }
        }
        return completed == journal.entries.size
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        AppLanguage.text(this, "Background activity", "نشاط في الخلفية"),
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        setSound(null, null)
                        enableVibration(false)
                        enableLights(false)
                        setShowBadge(false)
                        lockscreenVisibility = Notification.VISIBILITY_SECRET
                    }
                )
        }
    }


    private fun reportTransferProgress(
        transferId: String,
        mode: VaultMode,
        operation: String,
        processed: Int,
        completed: Int,
        total: Int
    ) {
        lastCompletedCount = completed
        lastTotalCount = total
        val failed = (processed - completed).coerceAtLeast(0)
        VaultTransferManager.updateProgress(
            VaultTransferProgress(
                transferId = transferId,
                vaultMode = mode,
                operation = operation,
                total = total,
                processed = processed,
                completed = completed,
                failed = failed
            )
        )
        updateProgressNotification(completed, total)
    }

    private fun updateProgressNotification(completed: Int, total: Int) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(AppLanguage.text(this, "Background activity", "نشاط في الخلفية"))
            .setContentText(AppLanguage.text(this, "Background task in progress", "جارٍ تنفيذ عملية في الخلفية"))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setProgress(total, completed, false)
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification) }
    }

    private fun sendTransferFinished(
        success: Boolean,
        operation: String,
        remaining: Int? = null,
        mode: VaultMode? = activeTransferMode,
        completedCount: Int? = null,
        totalCount: Int? = null
    ) {
        val intent = Intent(ACTION_FINISHED)
            .setPackage(packageName)
            .putExtra("success", success)
            .putExtra("operation", operation)
        if (mode != null) intent.putExtra(EXTRA_VAULT_MODE, mode.name)
        if (remaining != null) intent.putExtra("originalsRemaining", remaining)
        if (completedCount != null) intent.putExtra(EXTRA_COMPLETED_COUNT, completedCount)
        if (totalCount != null && totalCount > 0) intent.putExtra(EXTRA_TOTAL_COUNT, totalCount)
        sendBroadcast(intent)
    }

    private fun releaseTransferWakeLock() {
        synchronized(wakeLockLock) {
            try {
                transferWakeLock?.let { if (it.isHeld) it.release() }
            } catch (_: Exception) {
            } finally {
                transferWakeLock = null
            }
        }
    }

    override fun onDestroy() {
        activeTransferId.getAndSet(null)?.let { transferId ->
            val mode = activeTransferMode
            activeTransferMode = null
            VaultTransferManager.clearProgress(transferId)
            SecurityCrypto.finishTransferKey(transferId)
            releaseTransferWakeLock()
            sendTransferFinished(false, "TRANSFER", mode = mode)
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
