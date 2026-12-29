package com.stealth.vaultnotes

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal fun vaultStoragePrefix(mode: VaultMode): String = if (mode == VaultMode.DECOY) "decoy_" else ""
internal fun vaultBlobDirName(mode: VaultMode): String = if (mode == VaultMode.DECOY) "decoy_vault_blobs" else "vault_blobs"

internal fun countWordsFast(text: String?): Int {
    if (text.isNullOrEmpty()) return 0
    var count = 0
    var inWord = false
    for (i in 0 until text.length) {
        val ch = text[i]
        if (ch.isWhitespace() || ch == '\u00A0' || ch == '\uFEFF') {
            inWord = false
        } else if (!inWord) {
            inWord = true
            count++
        }
    }
    return count
}

internal fun buildNoteCardPreview(rawText: String?, maxChars: Int = 240): String {
    if (rawText.isNullOrEmpty() || maxChars <= 0) return ""
    val sb = StringBuilder(minOf(rawText.length, maxChars + 1))
    var pendingSpace = false
    var pendingNewline = false
    var truncated = false
    var i = 0
    while (i < rawText.length) {
        val ch = rawText[i]
        i++
        if (ch == '\r') continue
        if (ch == '\n') {
            if (sb.isNotEmpty()) {
                pendingNewline = true
                pendingSpace = false
            }
            continue
        }
        if (ch.isWhitespace() || ch == '\u00A0' || ch == '\uFEFF') {
            if (sb.isNotEmpty() && !pendingNewline) {
                pendingSpace = true
            }
            continue
        }
        val sepLen = if (pendingNewline || pendingSpace) 1 else 0
        if (sb.length + sepLen >= maxChars) {
            truncated = true
            break
        }
        if (pendingNewline) {
            sb.append('\n')
        } else if (pendingSpace) {
            sb.append(' ')
        }
        pendingNewline = false
        pendingSpace = false
        sb.append(ch)
    }
    if (truncated && sb.isNotEmpty()) {
        sb.append('…')
    }
    return sb.toString()
}

internal fun canonicalizeVaultSubFolder(raw: String?): String {
    val trimmed = raw.orEmpty().trim()
    return if (trimmed.isBlank() || trimmed == "العام" || trimmed.equals("General", ignoreCase = true)) "General" else trimmed
}

data class NoteItem(
    val id: String = UUID.randomUUID().toString(),
    var title: String = "",
    var htmlContent: String = "",
    var plainTextPreview: String = "",
    var drawingPathsJson: String? = "",
    var isPinned: Boolean = false,
    var isTrashed: Boolean = false,
    var trashedAt: Long? = null,
    var reminderTime: Long? = null,
    var updatedAt: Long = System.currentTimeMillis(),
    var isSecret: Boolean = false,
    var textDirection: String = "rtl"
) {
    fun wordCount(): Int = countWordsFast(plainTextPreview as String?)

    fun charCount(): Int = (plainTextPreview as String?).orEmpty().length

    fun readingTimeSeconds(): Int {
        val words = wordCount()
        return if (words == 0) 0 else ((words / 200.0) * 60).toInt().coerceAtLeast(1)
    }
}

enum class VaultMediaType { PHOTO, VIDEO, DOCUMENT }

enum class SortOption { DATE_DESC, NAME_ASC, SIZE_DESC }

data class VaultFileItem(
    val id: String = UUID.randomUUID().toString(),
    val originalName: String,
    val encryptedFileName: String,
    val mimeType: String,
    val mediaType: VaultMediaType,
    val sizeBytes: Long,
    val addedAt: Long = System.currentTimeMillis(),
    var subFolder: String = "General",
    var isAlbumCover: Boolean = false,
    var originalParentTreeUri: String? = null,
    // null/true means legacy encrypted storage; false means a new plaintext app-private blob.
    var isEncrypted: Boolean? = null,
    var isTrashed: Boolean = false,
    var trashedAt: Long? = null
)

internal fun isSafeBlobFileName(name: String?): Boolean =
    !name.isNullOrBlank() && name != "." && name != ".." &&
        !name.contains('/') && !name.contains('\\') && !name.contains('\u0000')

object StorageRepository {
    internal fun resolveSafeBlobFile(context: Context, encryptedFileName: String?, mode: VaultMode = SecurityCrypto.getActiveVaultMode()): File? {
        if (!isSafeBlobFileName(encryptedFileName)) return null
        return runCatching {
            val blobDir = File(context.filesDir, vaultBlobDirName(mode))
            val candidate = File(blobDir, encryptedFileName!!)
            candidate.canonicalFile.takeIf { it.parentFile == blobDir.canonicalFile }
        }.getOrNull()
    }

    internal fun sanitizeVaultFileItem(item: VaultFileItem?): VaultFileItem? {
        if (item == null || !isSafeBlobFileName(item.encryptedFileName) || item.mediaType == null) return null
        return item.copy(
            id = (item.id as String?).takeUnless { it.isNullOrBlank() } ?: UUID.randomUUID().toString(),
            originalName = (item.originalName as String?).orEmpty().ifBlank { "Unnamed file" },
            mimeType = (item.mimeType as String?).orEmpty().ifBlank { "application/octet-stream" },
            subFolder = canonicalizeVaultSubFolder(item.subFolder),
            sizeBytes = item.sizeBytes.coerceAtLeast(0L),
            addedAt = item.addedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            trashedAt = if (item.isTrashed) item.trashedAt?.takeIf { it > 0L } else null
        )
    }
    private val gson = Gson()
    private const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000L

    @Volatile private var publicNotesUnreadable = false
    private val unreadableVaultIndexes = ConcurrentHashMap.newKeySet<VaultMode>()
    private val unreadableSecretNotes = ConcurrentHashMap.newKeySet<VaultMode>()
    private val unreadableFolderIndexes = ConcurrentHashMap.newKeySet<Pair<VaultMode, VaultMediaType>>()

    fun hasPublicNotesReadError(): Boolean = publicNotesUnreadable

    fun hasVaultStorageReadError(mode: VaultMode = SecurityCrypto.getActiveVaultMode()): Boolean =
        mode in unreadableVaultIndexes || mode in unreadableSecretNotes || unreadableFolderIndexes.any { it.first == mode }

    private fun recoverAtomicBackup(target: File) {
        val parent = target.parentFile ?: return
        parent.listFiles()?.forEach { f ->
            if (f.name.startsWith(target.name + ".") && f.name.endsWith(".tmp")) {
                f.delete()
            }
        }
        val backup = File(parent, target.name + ".bak")
        if (!target.exists() && backup.exists()) backup.renameTo(target)
        else if (target.exists() && backup.exists()) backup.delete()
    }

    private fun writeAtomically(context: Context, target: File, bytes: ByteArray): Boolean {
        val parent = target.parentFile ?: return false
        if (!parent.exists() && !parent.mkdirs()) return false
        val temp = File(parent, target.name + "." + UUID.randomUUID() + ".tmp")
        val backup = File(parent, target.name + ".bak")
        return try {
            FileOutputStream(temp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            try {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: Exception) {
                if (target.exists()) {
                    if (backup.exists()) backup.delete()
                    check(target.renameTo(backup)) { "Unable to preserve previous storage file" }
                }
                try {
                    check(temp.renameTo(target)) { "Unable to finalize storage file" }
                    backup.delete()
                } catch (e: Exception) {
                    if (backup.exists()) backup.renameTo(target)
                    throw e
                }
            }
            true
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository atomic write failed", e)
            if (temp.exists() && !temp.delete() && temp.exists()) {
                CrashReportManager.recordEvent(context, "StorageRepository temporary-file cleanup failed")
            }
            false
        }
    }

    private fun publicNotesFile(context: Context) = File(context.filesDir, "public_notes.json")
    private fun secretNotesFile(context: Context, mode: VaultMode) = File(context.filesDir, "${vaultStoragePrefix(mode)}vault_secret_notes.enc")
    private fun vaultIndexFile(context: Context, mode: VaultMode) = File(context.filesDir, "${vaultStoragePrefix(mode)}vault_index.enc")
    internal fun hasVaultIndexOnDisk(context: Context, mode: VaultMode): Boolean {
        val file = vaultIndexFile(context, mode)
        return file.exists() || File(context.filesDir, file.name + ".bak").exists()
    }

    internal fun sanitizeNote(note: NoteItem, forceSecret: Boolean? = null): NoteItem {
        return note.copy(
            id = (note.id as String?).takeUnless { it.isNullOrBlank() } ?: UUID.randomUUID().toString(),
            title = (note.title as String?).orEmpty(),
            htmlContent = (note.htmlContent as String?).orEmpty(),
            plainTextPreview = (note.plainTextPreview as String?).orEmpty(),
            drawingPathsJson = (note.drawingPathsJson as String?).orEmpty(),
            textDirection = if ((note.textDirection as String?) == "ltr") "ltr" else "rtl",
            isSecret = forceSecret ?: note.isSecret,
            reminderTime = if (forceSecret == true) null else note.reminderTime,
            updatedAt = note.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            trashedAt = if (note.isTrashed) note.trashedAt?.takeIf { it > 0L } else null
        )
    }

    @Synchronized
    fun loadPublicNotes(context: Context): MutableList<NoteItem> {
        val file = publicNotesFile(context)
        recoverAtomicBackup(file)
        if (!file.exists()) {
            publicNotesUnreadable = File(file.parentFile, file.name + ".bak").exists()
            return mutableListOf()
        }
        return try {
            val type = object : TypeToken<MutableList<NoteItem?>>() {}.type
            val rawList: MutableList<NoteItem?> = gson.fromJson(file.readText(Charsets.UTF_8), type)
                ?: throw IllegalStateException("Public notes file is empty or invalid")
            publicNotesUnreadable = false
            val list = rawList.filterNotNull().map { sanitizeNote(it, forceSecret = false) }.toMutableList()
            val now = System.currentTimeMillis()
            var migrated = false
            list.forEach {
                if (it.isTrashed && it.trashedAt == null) {
                    it.trashedAt = now
                    migrated = true
                }
            }
            val (expired, activeRows) = list.partition { it.isTrashed && it.trashedAt != null && (now - it.trashedAt!!) > THIRTY_DAYS_MS }
            val active = activeRows.toMutableList()
            if (expired.isNotEmpty() || migrated) {
                if (savePublicNotes(context, active)) {
                    active
                } else {
                    list
                }
            } else {
                list
            }
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository public notes read failed", e)
            publicNotesUnreadable = true
            mutableListOf()
        }
    }

    @Synchronized
    fun savePublicNotes(context: Context, notes: List<NoteItem>): Boolean {
        if (publicNotesUnreadable) return false
        val clean = notes.map { sanitizeNote(it, forceSecret = false) }
        val saved = writeAtomically(context, publicNotesFile(context), gson.toJson(clean).toByteArray(Charsets.UTF_8))
        if (saved) publicNotesUnreadable = false
        return saved
    }

    @Synchronized
    fun exportPublicNotesJson(context: Context): String {
        val loadedNotes = loadPublicNotes(context)
        check(!publicNotesUnreadable) { "Public notes storage could not be read; export was cancelled to protect your data" }
        val notes = loadedNotes.filter { !it.isTrashed }
        return gson.toJson(notes)
    }

    @Synchronized
    fun importPublicNotesJson(context: Context, json: String): Boolean {
        if (json.isBlank()) return false
        return try {
            val type = object : TypeToken<List<NoteItem?>?>() {}.type
            val importedRaw: List<NoteItem?> = gson.fromJson<List<NoteItem?>?>(json, type) ?: return false
            val imported = importedRaw.filterNotNull().map { sanitizeNote(it, forceSecret = false) }
            val current = loadPublicNotes(context)
            if (publicNotesUnreadable) return false
            val byId = current.associateBy { it.id }.toMutableMap()
            imported.forEach { incoming ->
                val existing = byId[incoming.id]
                if (existing == null || incoming.updatedAt > existing.updatedAt) {
                    byId[incoming.id] = incoming
                }
            }
            savePublicNotes(context, byId.values.toList())
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository public notes import failed", e)
            false
        }
    }

    @Synchronized
    fun loadSecretNotes(context: Context, mode: VaultMode = SecurityCrypto.getActiveVaultMode()): MutableList<NoteItem> {
        val file = secretNotesFile(context, mode)
        recoverAtomicBackup(file)
        if (!file.exists()) {
            if (File(file.parentFile, file.name + ".bak").exists()) unreadableSecretNotes.add(mode) else unreadableSecretNotes.remove(mode)
            return mutableListOf()
        }
        return try {
            val decryptedBytes = SecurityCrypto.decryptBytes(context, file.readBytes(), mode)
            val json = String(decryptedBytes, Charsets.UTF_8)
            val type = object : TypeToken<MutableList<NoteItem?>>() {}.type
            val rawList: MutableList<NoteItem?> = gson.fromJson(json, type)
                ?: throw IllegalStateException("Private notes index is empty or invalid")
            val list = rawList.filterNotNull().map { sanitizeNote(it, forceSecret = true) }.toMutableList()
            val now = System.currentTimeMillis()
            unreadableSecretNotes.remove(mode)
            var migrated = rawList.filterNotNull().any { it.reminderTime != null }
            list.forEach {
                if (it.isTrashed && it.trashedAt == null) {
                    it.trashedAt = now
                    migrated = true
                }
            }
            val (expired, activeRows) = list.partition { it.isTrashed && it.trashedAt != null && (now - it.trashedAt!!) > THIRTY_DAYS_MS }
            val active = activeRows.toMutableList()
            if (expired.isNotEmpty() || migrated) {
                if (saveSecretNotes(context, active, mode)) active else list
            } else {
                list
            }
        } catch (_: VaultSessionLockedException) {
            mutableListOf()
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository private notes read failed", e)
            unreadableSecretNotes.add(mode)
            mutableListOf()
        }
    }

    @Synchronized
    fun saveSecretNotes(context: Context, notes: List<NoteItem>, mode: VaultMode = SecurityCrypto.getActiveVaultMode()): Boolean {
        if (mode in unreadableSecretNotes) return false
        return try {
            val clean = notes.map { sanitizeNote(it, forceSecret = true) }
            val encrypted = SecurityCrypto.encryptBytes(context, gson.toJson(clean).toByteArray(Charsets.UTF_8), mode)
            writeAtomically(context, secretNotesFile(context, mode), encrypted)
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository private notes write failed", e)
            false
        }
    }

    /**
     * Persists a single secret note update using a session key captured immediately
     * before locking so auto-lock, panic lock, or backgrounding cannot lose unsaved edits.
     */
    @Synchronized
    internal fun upsertSecretNoteWithKey(
        context: Context,
        note: NoteItem,
        key: javax.crypto.SecretKey,
        mode: VaultMode
    ): Boolean {
        if (mode in unreadableSecretNotes) return false
        val file = secretNotesFile(context, mode)
        recoverAtomicBackup(file)
        if (!file.exists() && File(file.parentFile, file.name + ".bak").exists()) return false
        return try {
            val current = if (!file.exists()) {
                mutableListOf()
            } else {
                val json = String(SecurityCrypto.decryptBytesForTransfer(key, file.readBytes()), Charsets.UTF_8)
                val type = object : TypeToken<MutableList<NoteItem?>>() {}.type
                val rawList: MutableList<NoteItem?> = gson.fromJson(json, type)
                    ?: throw IllegalStateException("Private notes index is empty or invalid")
                rawList.filterNotNull().map { sanitizeNote(it, forceSecret = true) }.toMutableList()
            }
            val cleanNote = sanitizeNote(note, forceSecret = true)
            val idx = current.indexOfFirst { it.id == cleanNote.id }
            if (idx >= 0) current[idx] = cleanNote else current.add(0, cleanNote)
            val encrypted = SecurityCrypto.encryptBytesForTransfer(key, gson.toJson(current).toByteArray(Charsets.UTF_8))
            writeAtomically(context, file, encrypted)
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository lock-flush private note write failed", e)
            false
        }
    }

    @Synchronized
    fun loadVaultFiles(context: Context, mode: VaultMode = SecurityCrypto.getActiveVaultMode()): MutableList<VaultFileItem> {
        val file = vaultIndexFile(context, mode)
        recoverAtomicBackup(file)
        // Do not create a missing blob directory while loading: an existing index
        // with a missing directory must be treated as a storage error, not an empty vault.
        val blobDir = File(context.filesDir, vaultBlobDirName(mode))
        if (!file.exists()) {
            if (File(file.parentFile, file.name + ".bak").exists()) unreadableVaultIndexes.add(mode) else unreadableVaultIndexes.remove(mode)
            return mutableListOf()
        }
        return try {
            val decryptedBytes = SecurityCrypto.decryptBytes(context, file.readBytes(), mode)
            val json = String(decryptedBytes, Charsets.UTF_8)
            val type = object : TypeToken<MutableList<VaultFileItem?>>() {}.type
            val rawList: MutableList<VaultFileItem?> = gson.fromJson(json, type)
                ?: throw IllegalStateException("Vault index is empty or invalid")
            rawList.filterNotNull().forEach { item ->
                require(isSafeBlobFileName(item.encryptedFileName)) { "Vault index contains an unsafe blob filename" }
            }
            val list = rawList.mapNotNull { sanitizeVaultFileItem(it) }.toMutableList()
            if (list.isNotEmpty()) check(blobDir.exists() && blobDir.isDirectory && blobDir.canRead()) {
                "Vault blob directory is not readable"
            }
            unreadableVaultIndexes.remove(mode)
            var needsResave = rawList.size != list.size || rawList.filterNotNull().zip(list).any { (raw, clean) -> raw != clean }
            val existingBlobs = list.toMutableList()

            val now = System.currentTimeMillis()
            existingBlobs.forEach {
                if (it.isTrashed && it.trashedAt == null) {
                    it.trashedAt = now
                    needsResave = true
                }
            }

            val (expired, activeRows) = existingBlobs.partition { it.isTrashed && it.trashedAt != null && (now - it.trashedAt!!) > THIRTY_DAYS_MS }
            val active = activeRows.toMutableList()

            if (expired.isNotEmpty() || needsResave) {
                if (saveVaultFiles(context, active, mode)) {
                    expired.forEach { resolveSafeBlobFile(context, it.encryptedFileName, mode)?.delete() }
                    active
                } else {
                    existingBlobs
                }
            } else {
                existingBlobs
            }
        } catch (_: VaultSessionLockedException) {
            mutableListOf()
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository vault index read failed", e)
            unreadableVaultIndexes.add(mode)
            mutableListOf()
        }
    }

    @Synchronized
    fun saveVaultFiles(context: Context, files: List<VaultFileItem>, mode: VaultMode = SecurityCrypto.getActiveVaultMode()): Boolean {
        if (mode in unreadableVaultIndexes) return false
        return try {
            val clean = files.mapNotNull { sanitizeVaultFileItem(it) }
            val encrypted = SecurityCrypto.encryptBytes(context, gson.toJson(clean).toByteArray(Charsets.UTF_8), mode)
            writeAtomically(context, vaultIndexFile(context, mode), encrypted)
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository vault index write failed", e)
            false
        }
    }

    /**
     * Reads and writes the vault index using a transfer-scoped key captured before
     * the interactive session was locked. The normal UI APIs remain session-gated.
     */
    @Synchronized
    internal fun loadVaultFilesForTransfer(
        context: Context,
        key: javax.crypto.SecretKey,
        mode: VaultMode = VaultMode.PRIMARY
    ): MutableList<VaultFileItem>? {
        if (mode in unreadableVaultIndexes) return null
        val file = vaultIndexFile(context, mode)
        recoverAtomicBackup(file)
        if (!file.exists()) {
            return if (File(file.parentFile, file.name + ".bak").exists()) null else mutableListOf()
        }
        return try {
            val blobDir = File(context.filesDir, vaultBlobDirName(mode))
            val json = String(
                SecurityCrypto.decryptBytesForTransfer(key, file.readBytes()),
                Charsets.UTF_8
            )
            val type = object : TypeToken<MutableList<VaultFileItem?>>() {}.type
            val rawList: MutableList<VaultFileItem?> = gson.fromJson(json, type)
                ?: throw IllegalStateException("Vault index is empty or invalid")
            rawList.filterNotNull().forEach { item ->
                require(isSafeBlobFileName(item.encryptedFileName)) { "Vault index contains an unsafe blob filename" }
            }
            val list = rawList.mapNotNull { sanitizeVaultFileItem(it) }.toMutableList()
            if (list.isNotEmpty()) check(blobDir.exists() && blobDir.isDirectory && blobDir.canRead()) {
                "Vault blob directory is not readable"
            }
            list
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository transfer index read failed", e)
            null
        }
    }

    @Synchronized
    internal fun saveVaultFilesForTransfer(
        context: Context,
        files: List<VaultFileItem>,
        key: javax.crypto.SecretKey,
        mode: VaultMode = VaultMode.PRIMARY
    ): Boolean {
        if (mode in unreadableVaultIndexes) return false
        return try {
            val encrypted = SecurityCrypto.encryptBytesForTransfer(
                key,
                gson.toJson(files.mapNotNull { sanitizeVaultFileItem(it) }).toByteArray(Charsets.UTF_8)
            )
            writeAtomically(context, vaultIndexFile(context, mode), encrypted)
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository transfer index write failed", e)
            false
        }
    }

    @Synchronized
    internal fun updateVaultFilesForTransfer(
        context: Context,
        key: javax.crypto.SecretKey,
        mode: VaultMode = VaultMode.PRIMARY,
        update: (MutableList<VaultFileItem>) -> List<VaultFileItem>
    ): Boolean {
        val current = loadVaultFilesForTransfer(context, key, mode) ?: return false
        val updated = update(current)
        return saveVaultFilesForTransfer(context, updated, key, mode)
    }

    private fun vaultFoldersFile(context: Context, mediaType: VaultMediaType, mode: VaultMode): File =
        File(context.filesDir, "${vaultStoragePrefix(mode)}vault_folders_${mediaType.name.lowercase(Locale.ROOT)}.enc")

    @Synchronized
    fun loadVaultFolders(context: Context, mediaType: VaultMediaType, mode: VaultMode = SecurityCrypto.getActiveVaultMode()): MutableList<String> {
        val file = vaultFoldersFile(context, mediaType, mode)
        recoverAtomicBackup(file)
        if (!file.exists()) {
            if (File(file.parentFile, file.name + ".bak").exists()) {
                unreadableFolderIndexes.add(mode to mediaType)
            } else {
                unreadableFolderIndexes.remove(mode to mediaType)
            }
            return mutableListOf("General")
        }
        return try {
            val json = String(SecurityCrypto.decryptBytes(context, file.readBytes(), mode), Charsets.UTF_8)
            val type = object : TypeToken<MutableList<String?>>() {}.type
            val folders: MutableList<String?> = gson.fromJson(json, type)
                ?: throw IllegalStateException("Folder index is empty or invalid")
            unreadableFolderIndexes.remove(mode to mediaType)
            val clean = folders.filterNotNull().map { it.trim() }.filter { it.isNotEmpty() }
                .map { canonicalizeVaultSubFolder(it) }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .toMutableList().apply { removeAll { it == "General" }; add(0, "General") }
            if (folders.filterNotNull() != clean) saveVaultFolders(context, mediaType, clean, mode)
            clean
        } catch (_: VaultSessionLockedException) {
            mutableListOf("General")
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository folder index read failed", e)
            unreadableFolderIndexes.add(mode to mediaType)
            mutableListOf("General")
        }
    }

    @Synchronized
    fun saveVaultFolders(context: Context, mediaType: VaultMediaType, folders: List<String>, mode: VaultMode = SecurityCrypto.getActiveVaultMode()): Boolean {
        if ((mode to mediaType) in unreadableFolderIndexes) return false
        return try {
            val target = vaultFoldersFile(context, mediaType, mode)
            val cleanList = folders.map { it.trim() }.filter { it.isNotEmpty() }
                .map { canonicalizeVaultSubFolder(it) }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .toMutableList().apply { removeAll { it == "General" }; add(0, "General") }
            val encrypted = SecurityCrypto.encryptBytes(context, gson.toJson(cleanList).toByteArray(Charsets.UTF_8), mode)
            writeAtomically(context, target, encrypted)
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "StorageRepository folder index write failed", e)
            false
        }
    }

    fun getVaultBlobDir(context: Context, mode: VaultMode = SecurityCrypto.getActiveVaultMode()): File {
        val dir = File(context.filesDir, vaultBlobDirName(mode))
        if (!dir.exists()) dir.mkdirs()
        return dir
    }
    @Synchronized
    internal fun wipeDecoyStorage(context: Context) {
        val filesDir = context.filesDir
        filesDir.listFiles()?.filter { file ->
            file.name.startsWith("decoy_vault_index.enc") ||
                file.name.startsWith("decoy_vault_secret_notes.enc") ||
                (file.name.startsWith("decoy_vault_folders_") && file.name.contains(".enc")) ||
                (file.name.startsWith("decoy_vault_transfer_") && file.name.contains(".enc"))
        }?.forEach { it.deleteRecursively() }
        File(filesDir, vaultBlobDirName(VaultMode.DECOY)).deleteRecursively()
        runCatching {
            context.getSharedPreferences("vault_restore_preferences", Context.MODE_PRIVATE)
                .edit()
                .remove("decoy_restore_tree_uri")
                .remove("decoy_grid_view")
                .apply()
        }
        unreadableVaultIndexes.remove(VaultMode.DECOY)
        unreadableSecretNotes.remove(VaultMode.DECOY)
        unreadableFolderIndexes.removeAll { it.first == VaultMode.DECOY }
    }

}
