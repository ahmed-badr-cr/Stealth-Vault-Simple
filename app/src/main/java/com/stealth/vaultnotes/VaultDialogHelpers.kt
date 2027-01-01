package com.stealth.vaultnotes

enum class VaultFileNameError {
    EMPTY,
    TOO_LONG,
    RESERVED_DOT,
    INVALID_CHARS
}

fun validateVaultFileBaseName(raw: String): VaultFileNameError? {
    val clean = raw.trim()
    if (clean.isBlank()) return VaultFileNameError.EMPTY
    if (clean.length > 80) return VaultFileNameError.TOO_LONG
    if (clean == "." || clean == "..") return VaultFileNameError.RESERVED_DOT
    if (clean.any { it in charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\u0000') }) {
        return VaultFileNameError.INVALID_CHARS
    }
    return null
}

enum class VaultFolderNameError {
    RESERVED_GENERAL,
    EMPTY,
    TOO_LONG,
    INVALID_CHARS,
    DUPLICATE,
    UNCHANGED
}

fun isVaultReservedGeneralName(name: String): Boolean =
    name.equals("General", ignoreCase = true) || name == "العام" || name == "عام"

fun validateVaultFolderName(
    raw: String,
    existingFolders: List<String>,
    currentFolderName: String? = null
): VaultFolderNameError? {
    val clean = raw.trim()
    if (isVaultReservedGeneralName(clean)) return VaultFolderNameError.RESERVED_GENERAL
    if (clean.isBlank()) return VaultFolderNameError.EMPTY
    if (clean.length > 40) return VaultFolderNameError.TOO_LONG
    if (clean.any { it == '/' || it == '\\' }) return VaultFolderNameError.INVALID_CHARS
    if (currentFolderName != null && clean.equals(currentFolderName, ignoreCase = true)) {
        return VaultFolderNameError.UNCHANGED
    }
    if (existingFolders.any {
            it.equals(clean, ignoreCase = true) &&
                (currentFolderName == null || !it.equals(currentFolderName, ignoreCase = true))
        }) {
        return VaultFolderNameError.DUPLICATE
    }
    return null
}

enum class PasscodeFormError {
    EMPTY_CURRENT,
    EMPTY_NEW,
    EMPTY_CONFIRM,
    MISMATCH
}

fun validatePasscodeChangeInput(
    current: String,
    newPass: String,
    confirm: String
): PasscodeFormError? {
    if (current.trim().isBlank()) return PasscodeFormError.EMPTY_CURRENT
    if (newPass.trim().isBlank()) return PasscodeFormError.EMPTY_NEW
    if (confirm.trim().isBlank()) return PasscodeFormError.EMPTY_CONFIRM
    if (newPass.trim() != confirm.trim()) return PasscodeFormError.MISMATCH
    return null
}

fun doNonEmptyPasscodesMatch(first: String, second: String): Boolean =
    first.trim().isNotEmpty() && first.trim() == second.trim()

fun computeStorageSegmentWeights(bytesList: List<Long>): List<Float> {
    val positive = bytesList.filter { it > 0L }
    if (positive.isEmpty()) return emptyList()
    if (positive.size == 1) return listOf(1f)
    val total = positive.sum().toFloat()
    val minWeight = 0.03f
    val raw = positive.map { it.toFloat() / total }
    val flooredIndices = mutableSetOf<Int>()
    while (true) {
        val remainingBudget = (1f - flooredIndices.size * minWeight).coerceAtLeast(0f)
        val freeTotal = raw.indices.filter { it !in flooredIndices }.sumOf { raw[it].toDouble() }.toFloat()
        if (freeTotal <= 0f) break
        val newlyFloored = raw.indices.filter { it !in flooredIndices && (raw[it] / freeTotal) * remainingBudget < minWeight }
        if (newlyFloored.isEmpty()) break
        flooredIndices.addAll(newlyFloored)
    }
    val remainingBudget = (1f - flooredIndices.size * minWeight).coerceAtLeast(0f)
    val freeTotal = raw.indices.filter { it !in flooredIndices }.sumOf { raw[it].toDouble() }.toFloat()
    return raw.indices.map { index ->
        if (index in flooredIndices) minWeight
        else if (freeTotal > 0f) (raw[index] / freeTotal) * remainingBudget
        else 0f
    }
}

fun formatAutoLockOptionLabel(minutes: Int, isArabic: Boolean): String = when (minutes) {
    0 -> if (isArabic) "معطّل" else "Off"
    1 -> if (isArabic) "1 د" else "1m"
    3 -> if (isArabic) "3 د" else "3m"
    5 -> if (isArabic) "5 د" else "5m"
    else -> minutes.toString()
}

fun formatAutoLockSummary(minutes: Int, isArabic: Boolean): String = when (minutes) {
    0 -> if (isArabic) "القفل التلقائي معطّل" else "Auto-lock is disabled"
    1 -> if (isArabic) "يُقفل تلقائيًا بعد دقيقة واحدة من عدم الاستخدام"
        else "Locks after 1 minute of inactivity"
    else -> if (isArabic) "يُقفل تلقائيًا بعد $minutes دقائق من عدم الاستخدام"
        else "Locks after $minutes minutes of inactivity"
}

fun vaultDisableDecoyActionLabel(wipeDecoyData: Boolean, isArabic: Boolean): String =
    if (wipeDecoyData) {
        if (isArabic) "تعطيل ومسح" else "Disable & Erase"
    } else {
        if (isArabic) "تعطيل" else "Disable"
    }
