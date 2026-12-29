package com.stealth.vaultnotes

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import java.util.concurrent.ConcurrentHashMap

enum class VaultMode { PRIMARY, DECOY }
enum class PasscodeUpdateResult { SUCCESS, WRONG_CURRENT, COLLIDES_WITH_OTHER, INVALID_INPUT, FAILED }
internal data class TransferSessionScope(val key: SecretKey, val mode: VaultMode)

internal class VaultSessionLockedException(message: String) : IllegalStateException(message)

object SecurityCrypto {
    private const val PREFS_NAME = "stealth_vault_prefs"
    private const val KEY_PASS_HASH = "pass_hash"
    private const val KEY_AES_RAW = "aes_key_hex"
    private const val KEY_AES_WRAPPED = "aes_key_wrapped"
    private const val KEY_DECOY_PASS_HASH = "decoy_pass_hash"
    private const val KEY_DECOY_AES_WRAPPED = "decoy_aes_key_wrapped"
    private const val KEYSTORE_ALIAS = "StealthVaultMasterKey"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_BITS = 256

    @Volatile
    private var cachedAesKey: SecretKey? = null

    @Volatile
    private var vaultSessionUnlocked = false

    @Volatile
    private var sessionGeneration = 0L

    @Volatile
    private var activeVaultMode: VaultMode = VaultMode.PRIMARY

    private val sessionLock = Any()
    @Volatile internal var onSessionLockedCallback: (() -> Unit)? = null
    private val transferScopes = ConcurrentHashMap<String, TransferSessionScope>()

    internal fun captureTransferScope(transferId: String): TransferSessionScope {
        require(transferId.isNotBlank())
        return synchronized(sessionLock) {
            if (!vaultSessionUnlocked) throw VaultSessionLockedException("Vault session is locked")
            val scope = TransferSessionScope(
                cachedAesKey ?: throw IllegalStateException("Vault key is not ready for transfer"),
                activeVaultMode
            )
            check(transferScopes.putIfAbsent(transferId, scope) == null) { "Transfer key already exists" }
            scope
        }
    }

    internal fun captureTransferKey(transferId: String): SecretKey = captureTransferScope(transferId).key
    internal fun transferScope(transferId: String): TransferSessionScope? = transferScopes[transferId]
    internal fun transferKey(transferId: String): SecretKey? = transferScopes[transferId]?.key
    internal fun finishTransferKey(transferId: String) { transferScopes.remove(transferId) }
    fun hasActiveTransfers(): Boolean = transferScopes.isNotEmpty()
    fun hasActiveTransfers(mode: VaultMode): Boolean = transferScopes.values.any { it.mode == mode }

    fun getActiveVaultMode(): VaultMode = synchronized(sessionLock) { activeVaultMode }
    fun getSessionGeneration(): Long = synchronized(sessionLock) { sessionGeneration }
    fun isDecoySession(): Boolean = synchronized(sessionLock) {
        vaultSessionUnlocked && activeVaultMode == VaultMode.DECOY
    }
    fun isDecoyPasscodeConfigured(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).contains(KEY_DECOY_PASS_HASH)

    fun isVaultSessionUnlocked(): Boolean = synchronized(sessionLock) { vaultSessionUnlocked }

    internal fun activeTransferScope(): TransferSessionScope = synchronized(sessionLock) {
        if (!vaultSessionUnlocked) throw VaultSessionLockedException("Vault session is locked")
        TransferSessionScope(cachedAesKey ?: throw IllegalStateException("Vault key is not ready"), activeVaultMode)
    }

    internal fun activeTransferKey(): SecretKey = activeTransferScope().key

    internal fun encryptBytesForTransfer(key: SecretKey, plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(plain)
    }

    internal fun decryptBytesForTransfer(key: SecretKey, encrypted: ByteArray): ByteArray {
        require(encrypted.size > 12) { "Encrypted transfer data is incomplete" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, encrypted.copyOfRange(0, 12)))
        return cipher.doFinal(encrypted.copyOfRange(12, encrypted.size))
    }

    fun isFirstRun(context: Context): Boolean =
        !context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).contains(KEY_PASS_HASH)

    @Synchronized
    fun setPasscode(context: Context, passcode: String) {
        require(passcode.isNotBlank())
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        check(!prefs.contains(KEY_PASS_HASH)) { "Passcode is already set; use changePasscode" }
        val encoded = encodePasscodeHash(passcode)
        synchronized(sessionLock) {
            vaultSessionUnlocked = true
            activeVaultMode = VaultMode.PRIMARY
            sessionGeneration++
        }
        try {
            ensureAesKey(context)
            check(prefs.edit().putString(KEY_PASS_HASH, encoded).commit()) { "Unable to save passcode" }
        } finally {
            synchronized(sessionLock) {
                vaultSessionUnlocked = false
                activeVaultMode = VaultMode.PRIMARY
                sessionGeneration++
                cachedAesKey = null
            }
        }
    }

    @Synchronized
    fun verifyPasscode(context: Context, input: String): Boolean {
        if (input.isBlank()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val primary = verifySavedHash(prefs.getString(KEY_PASS_HASH, null), input)
        val decoy = if (!primary.first) verifySavedHash(prefs.getString(KEY_DECOY_PASS_HASH, null), input) else false to false
        val matchedMode = when {
            primary.first -> VaultMode.PRIMARY
            decoy.first -> VaultMode.DECOY
            else -> return false
        }
        if (primary.first && primary.second) upgradeLegacyPasscode(prefs, KEY_PASS_HASH, input)
        if (decoy.first && decoy.second) upgradeLegacyPasscode(prefs, KEY_DECOY_PASS_HASH, input)
        synchronized(sessionLock) {
            vaultSessionUnlocked = true
            activeVaultMode = matchedMode
            cachedAesKey = null
            sessionGeneration++
        }
        try {
            ensureAesKey(context, matchedMode)
        } catch (e: Exception) {
            synchronized(sessionLock) {
                vaultSessionUnlocked = false
                activeVaultMode = VaultMode.PRIMARY
                sessionGeneration++
                cachedAesKey = null
            }
            throw e
        }
        return true
    }

    @Synchronized
    fun changeActiveSessionPasscode(
        context: Context,
        currentPasscode: String,
        newPasscode: String
    ): PasscodeUpdateResult {
        if (currentPasscode.isBlank() || newPasscode.isBlank()) return PasscodeUpdateResult.INVALID_INPUT
        val mode = synchronized(sessionLock) {
            if (!vaultSessionUnlocked) return PasscodeUpdateResult.FAILED
            activeVaultMode
        }
        val targetKey = if (mode == VaultMode.DECOY) KEY_DECOY_PASS_HASH else KEY_PASS_HASH
        val otherKey = if (mode == VaultMode.DECOY) KEY_PASS_HASH else KEY_DECOY_PASS_HASH
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!verifySavedHash(prefs.getString(targetKey, null), currentPasscode).first) {
            return PasscodeUpdateResult.WRONG_CURRENT
        }
        val otherSaved = prefs.getString(otherKey, null)
        if (otherSaved != null && verifySavedHash(otherSaved, newPasscode).first) {
            return PasscodeUpdateResult.COLLIDES_WITH_OTHER
        }
        return if (prefs.edit().putString(targetKey, encodePasscodeHash(newPasscode)).commit()) {
            PasscodeUpdateResult.SUCCESS
        } else PasscodeUpdateResult.FAILED
    }

    @Synchronized
    fun changePasscode(context: Context, currentPasscode: String, newPasscode: String): Boolean =
        changeActiveSessionPasscode(context, currentPasscode, newPasscode) == PasscodeUpdateResult.SUCCESS

    @Synchronized
    fun setOrUpdateDecoyPasscode(
        context: Context,
        primaryPasscode: String,
        decoyPasscode: String
    ): PasscodeUpdateResult {
        if (!synchronized(sessionLock) { vaultSessionUnlocked && activeVaultMode == VaultMode.PRIMARY }) {
            return PasscodeUpdateResult.FAILED
        }
        if (primaryPasscode.isBlank() || decoyPasscode.isBlank()) return PasscodeUpdateResult.INVALID_INPUT
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!verifySavedHash(prefs.getString(KEY_PASS_HASH, null), primaryPasscode).first) {
            return PasscodeUpdateResult.WRONG_CURRENT
        }
        if (decoyPasscode == primaryPasscode) return PasscodeUpdateResult.COLLIDES_WITH_OTHER
        if (!prefs.contains(KEY_DECOY_AES_WRAPPED)) initializeDecoyKey(context, prefs)
        return if (prefs.edit().putString(KEY_DECOY_PASS_HASH, encodePasscodeHash(decoyPasscode)).commit()) {
            PasscodeUpdateResult.SUCCESS
        } else PasscodeUpdateResult.FAILED
    }

    @Synchronized
    fun disableDecoyVault(
        context: Context,
        primaryPasscode: String,
        wipeDecoyData: Boolean
    ): PasscodeUpdateResult {
        if (!synchronized(sessionLock) { vaultSessionUnlocked && activeVaultMode == VaultMode.PRIMARY } ||
            hasActiveTransfers()) return PasscodeUpdateResult.FAILED
        if (primaryPasscode.isBlank()) return PasscodeUpdateResult.INVALID_INPUT
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!verifySavedHash(prefs.getString(KEY_PASS_HASH, null), primaryPasscode).first) {
            return PasscodeUpdateResult.WRONG_CURRENT
        }
        val editor = prefs.edit().remove(KEY_DECOY_PASS_HASH)
        if (wipeDecoyData) editor.remove(KEY_DECOY_AES_WRAPPED)
        if (!editor.commit()) return PasscodeUpdateResult.FAILED
        if (wipeDecoyData) StorageRepository.wipeDecoyStorage(context)
        return PasscodeUpdateResult.SUCCESS
    }

    private fun initializeDecoyKey(
        context: Context,
        prefs: android.content.SharedPreferences
    ) {
        if (prefs.contains(KEY_DECOY_AES_WRAPPED)) return
        check(!hasExistingEncryptedVaultData(context, VaultMode.DECOY)) {
            "Vault encryption key is missing; refusing to generate a replacement for existing encrypted data"
        }
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        try {
            val wrapped = wrapDataKey(getOrCreateKeystoreKey(), raw)
            check(prefs.edit().putString(KEY_DECOY_AES_WRAPPED, wrapped).commit()) {
                "Unable to save encryption key"
            }
        } finally {
            raw.fill(0)
        }
    }

    private fun encodePasscodeHash(passcode: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derivePasscode(passcode, salt, PBKDF2_ITERATIONS)
        return "pbkdf2\$" + PBKDF2_ITERATIONS + "\$" +
            Base64.encodeToString(salt, Base64.NO_WRAP) + "\$" +
            Base64.encodeToString(hash, Base64.NO_WRAP)
    }

    private fun verifySavedHash(saved: String?, input: String): Pair<Boolean, Boolean> {
        if (saved == null) return false to false
        if (!saved.startsWith("pbkdf2\$")) {
            val matches = MessageDigest.isEqual(
                saved.toByteArray(Charsets.UTF_8),
                sha256(input).toByteArray(Charsets.UTF_8)
            )
            return matches to matches
        }
        val matches = try {
            val parts = saved.split("\$")
            if (parts.size != 4) false else {
                val iterations = parts[1].toInt()
                if (iterations !in 50_000..2_000_000) false else {
                    val expected = Base64.decode(parts[3], Base64.NO_WRAP)
                    val salt = Base64.decode(parts[2], Base64.NO_WRAP)
                    MessageDigest.isEqual(expected, derivePasscode(input, salt, iterations))
                }
            }
        } catch (_: Exception) { false }
        return matches to false
    }

    private fun upgradeLegacyPasscode(
        prefs: android.content.SharedPreferences,
        key: String,
        input: String
    ) {
        prefs.edit().putString(key, encodePasscodeHash(input)).commit()
    }

    private fun derivePasscode(passcode: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passcode.toCharArray(), salt, iterations, PBKDF2_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun getExistingKeystoreKey(): SecretKey? {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return store.getKey(KEYSTORE_ALIAS, null) as? SecretKey
    }

    private fun hasExistingEncryptedVaultData(context: Context, mode: VaultMode): Boolean {
        val prefix = vaultStoragePrefix(mode)
        val filesDir = context.filesDir
        val fixedFiles = listOf(
            "${prefix}vault_index.enc",
            "${prefix}vault_index.enc.bak",
            "${prefix}vault_secret_notes.enc",
            "${prefix}vault_secret_notes.enc.bak"
        )
        if (fixedFiles.any { File(filesDir, it).exists() }) return true
        return filesDir.listFiles()?.any { file ->
            file.name.startsWith("${prefix}vault_folders_") &&
                (file.name.endsWith(".enc") || file.name.endsWith(".enc.bak"))
        } == true
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        getExistingKeystoreKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun wrapDataKey(master: SecretKey, raw: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, master)
        return Base64.encodeToString(cipher.iv + cipher.doFinal(raw), Base64.NO_WRAP)
    }

    private fun unwrapDataKey(master: SecretKey, value: String): SecretKey {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val raw = try {
            require(bytes.size > 12)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, master, GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            cipher.doFinal(bytes.copyOfRange(12, bytes.size))
        } finally {
            bytes.fill(0)
        }
        return try {
            SecretKeySpec(raw, "AES")
        } finally {
            raw.fill(0)
        }
    }

    @Synchronized
    private fun ensureAesKey(context: Context, mode: VaultMode? = null): SecretKey {
        val targetMode = synchronized(sessionLock) {
            if (!vaultSessionUnlocked) throw VaultSessionLockedException("Vault session is locked")
            val resolved = mode ?: activeVaultMode
            check(resolved == activeVaultMode) { "Vault session mode changed" }
            cachedAesKey?.let { return it }
            resolved
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (targetMode == VaultMode.DECOY) {
            val wrappedValue = prefs.getString(KEY_DECOY_AES_WRAPPED, null)
            if (wrappedValue != null) {
                val master = getExistingKeystoreKey()
                    ?: throw IllegalStateException("Vault master key is missing; refusing to generate a replacement for existing encrypted data")
                val unwrapped = unwrapDataKey(master, wrappedValue)
                synchronized(sessionLock) {
                    if (!vaultSessionUnlocked || activeVaultMode != VaultMode.DECOY) {
                        throw VaultSessionLockedException("Vault session was locked during key access")
                    }
                    cachedAesKey = unwrapped
                }
                return unwrapped
            }
            check(!hasExistingEncryptedVaultData(context, VaultMode.DECOY)) {
                "Vault encryption key is missing; refusing to generate a replacement for existing encrypted data"
            }
            val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
            try {
                val wrapped = wrapDataKey(getOrCreateKeystoreKey(), raw)
                check(prefs.edit().putString(KEY_DECOY_AES_WRAPPED, wrapped).commit()) {
                    "Unable to save encryption key"
                }
                val secretKey = SecretKeySpec(raw, "AES")
                synchronized(sessionLock) {
                    if (!vaultSessionUnlocked || activeVaultMode != VaultMode.DECOY) {
                        throw VaultSessionLockedException("Vault session was locked during key creation")
                    }
                    cachedAesKey = secretKey
                }
                return secretKey
            } finally {
                raw.fill(0)
            }
        }

        prefs.getString(KEY_AES_WRAPPED, null)?.let { wrappedValue ->
            val master = getExistingKeystoreKey()
                ?: throw IllegalStateException("Vault master key is missing; refusing to generate a replacement for existing encrypted data")
            val unwrapped = unwrapDataKey(master, wrappedValue)
            synchronized(sessionLock) {
                if (!vaultSessionUnlocked || activeVaultMode != VaultMode.PRIMARY) throw VaultSessionLockedException("Vault session was locked during key access")
                cachedAesKey = unwrapped
            }
            return unwrapped
        }
        val legacy = prefs.getString(KEY_AES_RAW, null)
        val raw = if (legacy != null) {
            require(legacy.matches(Regex("[0-9a-fA-F]{64}"))) {
                "Legacy vault key is invalid; refusing to replace the existing key"
            }
            legacy.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        } else {
            check(!hasExistingEncryptedVaultData(context, VaultMode.PRIMARY)) {
                "Vault encryption key is missing; refusing to generate a replacement for existing encrypted data"
            }
            ByteArray(32).also { SecureRandom().nextBytes(it) }
        }
        try {
            val wrapped = wrapDataKey(getOrCreateKeystoreKey(), raw)
            check(prefs.edit().putString(KEY_AES_WRAPPED, wrapped).remove(KEY_AES_RAW).commit()) {
                "Unable to migrate vault key safely"
            }
            val secretKey = SecretKeySpec(raw, "AES")
            synchronized(sessionLock) {
                if (!vaultSessionUnlocked || activeVaultMode != VaultMode.PRIMARY) throw VaultSessionLockedException("Vault session was locked during key creation")
                cachedAesKey = secretKey
            }
            return secretKey
        } finally {
            raw.fill(0)
        }
    }

    fun encryptBytes(context: Context, plain: ByteArray, mode: VaultMode? = null): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, ensureAesKey(context, mode))
        return cipher.iv + cipher.doFinal(plain)
    }

    fun decryptBytes(context: Context, encrypted: ByteArray, mode: VaultMode? = null): ByteArray {
        require(encrypted.size > 12) { "Encrypted data is incomplete" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            ensureAesKey(context, mode),
            GCMParameterSpec(128, encrypted.copyOfRange(0, 12))
        )
        return cipher.doFinal(encrypted.copyOfRange(12, encrypted.size))
    }

    private fun copyStreamToFile(input: java.io.InputStream, target: File): Long {
        var copied = 0L
        FileOutputStream(target).use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                output.write(buffer, 0, count)
                copied += count
            }
            output.flush()
            output.fd.sync()
        }
        return copied
    }

    fun importAndMoveFileViaSAF(
        context: Context,
        uri: Uri,
        mediaType: VaultMediaType,
        subFolder: String,
        transferPrefix: String? = null,
        mode: VaultMode = getActiveVaultMode()
    ): VaultFileItem? {
        return try {
            val resolver = context.contentResolver
            var name = "file_" + System.currentTimeMillis()
            var queriedSize = 0L
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val ni = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = cursor.getString(ni)?.takeIf { it.isNotBlank() } ?: name
                    if (si >= 0 && !cursor.isNull(si)) queriedSize = cursor.getLong(si)
                }
            }
            val extension = name.substringAfterLast('.', "")
                .lowercase(Locale.ROOT)
                .takeIf { it.length in 1..10 && it.all { ch -> ch.isLetterOrDigit() } } ?: "blob"
            val providerMime = resolver.getType(uri)?.takeIf { it.isNotBlank() }
            val extensionMime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            val mime = when {
                providerMime != null &&
                    !providerMime.equals("application/octet-stream", ignoreCase = true) &&
                    !providerMime.equals("application/unknown", ignoreCase = true) -> providerMime
                extensionMime != null -> extensionMime
                else -> when (mediaType) {
                    VaultMediaType.PHOTO -> "image/jpeg"
                    VaultMediaType.VIDEO -> "video/mp4"
                    VaultMediaType.DOCUMENT -> "application/pdf"
                }
            }
            val filename = (transferPrefix ?: "") + UUID.randomUUID().toString() + "." + extension
            val dir = StorageRepository.getVaultBlobDir(context, mode)
            check(dir.exists() || dir.mkdirs()) { "Unable to create vault storage" }
            val target = File(dir, filename)
            val temp = File(dir, "$filename.tmp")
            try {
                val input = resolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to open selected file")
                val streamedSize = input.use { copyStreamToFile(it, temp) }
                check(temp.isFile) { "Imported file was not written" }
                if (queriedSize > 0L && streamedSize != queriedSize) {
                    // SAF providers may expose stale or approximate SIZE metadata.
                    // The streamed byte count is authoritative for the imported copy.
                    CrashReportManager.recordEvent(
                        context,
                        "Vault import source size metadata differed from streamed byte count"
                    )
                }
                if (queriedSize > 0L || mediaType != VaultMediaType.DOCUMENT) {
                    check(streamedSize > 0L) { "Imported file stream was empty" }
                }
                try {
                    java.nio.file.Files.move(temp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE)
                } catch (_: Exception) {
                    if (!temp.renameTo(target)) {
                        FileInputStream(temp).use { copyStreamToFile(it, target) }
                        check(temp.delete() || !temp.exists()) { "Unable to clean temporary vault import file" }
                    }
                }
                val finalSize = streamedSize
                VaultFileItem(
                    originalName = name,
                    encryptedFileName = filename,
                    mimeType = mime,
                    mediaType = mediaType,
                    sizeBytes = finalSize.coerceAtLeast(0L),
                    subFolder = canonicalizeVaultSubFolder(subFolder),
                    originalParentTreeUri = uri.toString(),
                    isEncrypted = false
                )
            } catch (e: Exception) {
                temp.delete()
                target.delete()
                throw e
            }
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "Vault file import failed", e)
            null
        }
    }

    fun deleteOriginalDocument(context: Context, uri: Uri): Boolean =
        try {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        } catch (_: Exception) {
            try {
                context.contentResolver.delete(uri, null, null) > 0
            } catch (_: Exception) {
                false
            }
        }

    fun decryptFileToOutputStream(context: Context, item: VaultFileItem, output: java.io.OutputStream) {
        val (sessionToken, mode) = synchronized(sessionLock) {
            if (!vaultSessionUnlocked) throw VaultSessionLockedException("Vault session is locked")
            sessionGeneration to activeVaultMode
        }
        val encryptedFile = StorageRepository.resolveSafeBlobFile(context, item.encryptedFileName, mode)
            ?: throw IllegalArgumentException("Unsafe vault blob filename")
        require(encryptedFile.isFile) { "Vault file is missing" }

        if (item.isEncrypted == false) {
            FileInputStream(encryptedFile).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    synchronized(sessionLock) {
                        if (!vaultSessionUnlocked || sessionGeneration != sessionToken) throw VaultSessionLockedException("Vault session ended during restore")
                    }
                    output.write(buffer, 0, count)
                }
                synchronized(sessionLock) {
                    if (!vaultSessionUnlocked || sessionGeneration != sessionToken) throw VaultSessionLockedException("Vault session ended during restore")
                }
                output.flush()
            }
            return
        }
        require(encryptedFile.length() >= 28L) { "Encrypted vault file is incomplete" }

        FileInputStream(encryptedFile).use { input ->
            val iv = ByteArray(12)
            var ivOffset = 0
            while (ivOffset < iv.size) {
                val count = input.read(iv, ivOffset, iv.size - ivOffset)
                if (count <= 0) throw IllegalStateException("Encrypted file header is incomplete")
                ivOffset += count
            }

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, ensureAesKey(context, mode), GCMParameterSpec(128, iv))
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                val plainChunk = cipher.update(buffer, 0, count)
                if (plainChunk != null && plainChunk.isNotEmpty()) {
                    synchronized(sessionLock) {
                        if (!vaultSessionUnlocked || sessionGeneration != sessionToken) throw VaultSessionLockedException("Vault session ended during restore")
                    }
                    output.write(plainChunk)
                }
            }
            val finalChunk = cipher.doFinal()
            synchronized(sessionLock) {
                if (!vaultSessionUnlocked || sessionGeneration != sessionToken) throw VaultSessionLockedException("Vault session ended during restore")
            }
            if (finalChunk.isNotEmpty()) output.write(finalChunk)
            output.flush()
        }
    }


    /**
     * Restores one explicitly selected item for an already-authorized background
     * transfer. This intentionally does not consult the interactive vault session:
     * the service holds the transfer-scoped key captured before the UI was locked.
     */
    internal fun restoreFileToOutputStreamForTransfer(
        context: Context,
        item: VaultFileItem,
        output: java.io.OutputStream,
        key: SecretKey,
        mode: VaultMode = VaultMode.PRIMARY
    ) {
        val source = StorageRepository.resolveSafeBlobFile(context, item.encryptedFileName, mode)
            ?: throw IllegalArgumentException("Unsafe vault blob filename")
        require(source.isFile) { "Vault file is missing" }
        FileInputStream(source).use { input ->
            val buffer = ByteArray(64 * 1024)
            if (item.isEncrypted == false) {
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    output.write(buffer, 0, count)
                }
                output.flush()
                return
            }

            require(source.length() >= 28L) { "Encrypted vault file is incomplete" }
            val iv = ByteArray(12)
            java.io.DataInputStream(input).readFully(iv)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                val plain = cipher.update(buffer, 0, count)
                if (plain != null && plain.isNotEmpty()) output.write(plain)
            }
            val finalBytes = cipher.doFinal()
            if (finalBytes.isNotEmpty()) output.write(finalBytes)
            output.flush()
        }
    }

    fun decryptFileToTempCache(context: Context, item: VaultFileItem): File? {
        return try {
            val (sessionToken, mode) = synchronized(sessionLock) {
                if (!vaultSessionUnlocked) throw VaultSessionLockedException("Vault session is locked")
                sessionGeneration to activeVaultMode
            }
            val source = StorageRepository.resolveSafeBlobFile(context, item.encryptedFileName, mode)
                ?: throw IllegalArgumentException("Unsafe vault blob filename")
            if (!source.isFile) return null
            // New files are already stored as ordinary files inside app-private storage.
            // Return them directly; callers must use deletePreviewIfTemporary() for cleanup.
            if (item.isEncrypted == false) return source
            if (source.length() < 28L) return null
            val dir = File(context.cacheDir, "unlocked_preview")
            check(dir.exists() || dir.mkdirs()) { "Unable to create preview cache" }
            val ext = item.originalName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                .takeIf { it.length in 1..6 && it.all { ch -> ch.isLetterOrDigit() } } ?: "bin"
            // Each caller owns a unique plaintext preview file, preventing viewers
            // from deleting or overwriting another operation's active file.
            val destination = File(dir, "preview_${item.id}_${UUID.randomUUID()}.$ext")
            val tempDest = File(dir, "preview_${item.id}_${UUID.randomUUID()}.tmp")
            try {
                FileInputStream(source).use { encryptedInput ->
                    val iv = ByteArray(12)
                    java.io.DataInputStream(encryptedInput).readFully(iv)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, ensureAesKey(context, mode), GCMParameterSpec(128, iv))
                    FileOutputStream(tempDest).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = encryptedInput.read(buffer)
                            if (count < 0) break
                            if (count == 0) continue
                            val plain = cipher.update(buffer, 0, count)
                            if (plain != null && plain.isNotEmpty()) output.write(plain)
                        }
                        val finalBytes = cipher.doFinal()
                        if (finalBytes.isNotEmpty()) output.write(finalBytes)
                        output.flush()
                        output.fd.sync()
                    }
                }
                synchronized(sessionLock) {
                    if (!vaultSessionUnlocked || sessionGeneration != sessionToken) throw VaultSessionLockedException("Vault session ended during preview decryption")
                }
                if (!tempDest.renameTo(destination)) {
                    FileInputStream(tempDest).use { copyStreamToFile(it, destination) }
                    tempDest.delete()
                }
            } catch (e: Exception) {
                tempDest.delete()
                destination.delete()
                throw e
            }
            destination
        } catch (_: VaultSessionLockedException) {
            null
        } catch (e: Exception) {
            CrashReportManager.recordEvent(context, "Vault preview decryption failed", e)
            null
        }
    }

    fun deletePreviewIfTemporary(context: Context, file: File?) {
        if (file == null) return
        val previewDir = runCatching { File(context.cacheDir, "unlocked_preview").canonicalFile }.getOrNull() ?: return
        val candidate = runCatching { file.canonicalFile }.getOrNull() ?: return
        if (candidate.parentFile == previewDir) candidate.delete()
    }

    private fun tombstonePreviewDirectoryLocked(context: Context): File? {
        val dir = File(context.cacheDir, "unlocked_preview")
        if (!dir.exists()) return null
        val tombstone = File(context.cacheDir, "unlocked_preview_del_${UUID.randomUUID()}")
        return if (dir.renameTo(tombstone)) tombstone else dir
    }

    private fun deletePreviewTombstoneAsync(context: Context, directory: File?) {
        Thread({
            runCatching {
                if (directory != null && directory.exists()) {
                    if (directory.name == "unlocked_preview") {
                        directory.listFiles()?.forEach { it.deleteRecursively() }
                    } else {
                        directory.deleteRecursively()
                    }
                }
                context.cacheDir.listFiles()
                    ?.filter { it.name.startsWith("unlocked_preview_del_") }
                    ?.forEach { it.deleteRecursively() }
            }
        }, "vault-preview-cleanup").apply {
            isDaemon = true
            start()
        }
    }

    fun clearDecryptedTempCache(context: Context) {
        val tombstone = synchronized(sessionLock) {
            sessionGeneration++
            tombstonePreviewDirectoryLocked(context)
        }
        deletePreviewTombstoneAsync(context, tombstone)
    }

    fun lockVaultSession(context: Context) {
        val tombstone = synchronized(sessionLock) {
            // Keep transferKeys: they authorize only transfers started before locking.
            vaultSessionUnlocked = false
            activeVaultMode = VaultMode.PRIMARY
            sessionGeneration++
            cachedAesKey = null
            tombstonePreviewDirectoryLocked(context)
        }
        deletePreviewTombstoneAsync(context, tombstone)
        runCatching { onSessionLockedCallback?.invoke() }
    }
}
