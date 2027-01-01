package com.stealth.vaultnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultDialogHelpersTest {

    @Test
    fun validateVaultFileBaseName_rejectsBlankAndWhitespaceOnlyNames() {
        assertEquals(VaultFileNameError.EMPTY, validateVaultFileBaseName(""))
        assertEquals(VaultFileNameError.EMPTY, validateVaultFileBaseName(" \t\n "))
    }

    @Test
    fun validateVaultFileBaseName_enforcesTrimmedLengthLimit() {
        assertEquals(VaultFileNameError.TOO_LONG, validateVaultFileBaseName(" aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa "))
        assertEquals(null, validateVaultFileBaseName(" aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa "))
    }

    @Test
    fun validateVaultFileBaseName_rejectsReservedDotNames() {
        assertEquals(VaultFileNameError.RESERVED_DOT, validateVaultFileBaseName("."))
        assertEquals(VaultFileNameError.RESERVED_DOT, validateVaultFileBaseName(" .. "))
    }

    @Test
    fun validateVaultFileBaseName_rejectsEveryDisallowedCharacter() {
        listOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\u0000').forEach { character ->
            assertEquals(
                "Expected invalid character $character to be rejected",
                VaultFileNameError.INVALID_CHARS,
                validateVaultFileBaseName("name${character}file")
            )
        }
    }

    @Test
    fun validateVaultFileBaseName_acceptsNormalArabicAndTrimmedNames() {
        assertEquals(null, validateVaultFileBaseName("Quarterly Report 2027"))
        assertEquals(null, validateVaultFileBaseName("مستنداتي الخاصة"))
        assertEquals(null, validateVaultFileBaseName("  رحلة الصيف  "))
    }

    @Test
    fun isVaultReservedGeneralName_recognizesEnglishCaseInsensitivelyAndArabicNames() {
        assertTrue(isVaultReservedGeneralName("General"))
        assertTrue(isVaultReservedGeneralName("GENERAL"))
        assertTrue(isVaultReservedGeneralName("general"))
        assertTrue(isVaultReservedGeneralName("العام"))
        assertTrue(isVaultReservedGeneralName("عام"))
        assertFalse(isVaultReservedGeneralName("General Files"))
        assertFalse(isVaultReservedGeneralName("الأعمال"))
    }

    @Test
    fun validateVaultFolderName_rejectsReservedGeneralNames() {
        listOf("General", "gEnErAl", "العام", "عام").forEach { name ->
            assertEquals(VaultFolderNameError.RESERVED_GENERAL, validateVaultFolderName(name, emptyList()))
        }
    }

    @Test
    fun validateVaultFolderName_rejectsBlankNames() {
        assertEquals(VaultFolderNameError.EMPTY, validateVaultFolderName("", emptyList()))
        assertEquals(VaultFolderNameError.EMPTY, validateVaultFolderName(" \t ", emptyList()))
    }

    @Test
    fun validateVaultFolderName_enforcesFortyCharacterLimitAfterTrim() {
        assertEquals(
            VaultFolderNameError.TOO_LONG,
            validateVaultFolderName(" ${"f".repeat(41)} ", emptyList())
        )
        assertEquals(null, validateVaultFolderName(" ${"f".repeat(40)} ", emptyList()))
    }

    @Test
    fun validateVaultFolderName_rejectsPathSeparators() {
        assertEquals(VaultFolderNameError.INVALID_CHARS, validateVaultFolderName("Work/2027", emptyList()))
        assertEquals(VaultFolderNameError.INVALID_CHARS, validateVaultFolderName("Work\\2027", emptyList()))
    }

    @Test
    fun validateVaultFolderName_marksCaseInsensitiveCurrentNameAsUnchanged() {
        assertEquals(
            VaultFolderNameError.UNCHANGED,
            validateVaultFolderName(" tRiPs ", listOf("Trips", "Work"), currentFolderName = "Trips")
        )
    }

    @Test
    fun validateVaultFolderName_detectsCaseInsensitiveExistingFolderCollision() {
        assertEquals(
            VaultFolderNameError.DUPLICATE,
            validateVaultFolderName("pHoToS", listOf("Photos", "Trips"))
        )
        assertEquals(
            VaultFolderNameError.DUPLICATE,
            validateVaultFolderName("photos", listOf("Trips", "Photos"), currentFolderName = "Trips")
        )
    }

    @Test
    fun validateVaultFolderName_acceptsNewFolderAndValidRename() {
        assertEquals(null, validateVaultFolderName("  Travel Plans  ", listOf("Work", "Trips")))
        assertEquals(
            null,
            validateVaultFolderName("Archive", listOf("Trips", "Work"), currentFolderName = "Trips")
        )
    }

    @Test
    fun validatePasscodeChangeInput_reportsEachEmptyFieldInOrder() {
        assertEquals(PasscodeFormError.EMPTY_CURRENT, validatePasscodeChangeInput(" ", "new", "new"))
        assertEquals(PasscodeFormError.EMPTY_NEW, validatePasscodeChangeInput("current", "\n", "new"))
        assertEquals(PasscodeFormError.EMPTY_CONFIRM, validatePasscodeChangeInput("current", "new", "  "))
    }

    @Test
    fun validatePasscodeChangeInput_reportsMismatchAndAcceptsTrimmedMatch() {
        assertEquals(PasscodeFormError.MISMATCH, validatePasscodeChangeInput("current", "new", "other"))
        assertEquals(null, validatePasscodeChangeInput(" current ", " new-pass ", "new-pass"))
        assertEquals(null, validatePasscodeChangeInput("current", "رمز جديد", " رمز جديد "))
    }

    @Test
    fun doNonEmptyPasscodesMatch_requiresNonEmptyTrimmedMatchingValues() {
        assertTrue(doNonEmptyPasscodesMatch("1234", "1234"))
        assertTrue(doNonEmptyPasscodesMatch(" pass ", "pass"))
        assertFalse(doNonEmptyPasscodesMatch("", ""))
        assertFalse(doNonEmptyPasscodesMatch("  ", "  "))
        assertFalse(doNonEmptyPasscodesMatch("1234", ""))
        assertFalse(doNonEmptyPasscodesMatch("", "1234"))
        assertFalse(doNonEmptyPasscodesMatch("1234", "5678"))
    }

    @Test
    fun computeStorageSegmentWeights_returnsEmptyForEmptyOrNonPositiveSegments() {
        assertEquals(emptyList<Float>(), computeStorageSegmentWeights(emptyList()))
        assertEquals(emptyList<Float>(), computeStorageSegmentWeights(listOf(0L, -1L, -50L)))
    }

    @Test
    fun computeStorageSegmentWeights_returnsProportionalWeightsAndSkipsNonPositiveEntries() {
        assertEquals(
            listOf(0.2f, 0.3f, 0.5f),
            computeStorageSegmentWeights(listOf(2L, 3L, 5L))
        )
        assertEquals(
            listOf(0.25f, 0.75f),
            computeStorageSegmentWeights(listOf(0L, 1L, -4L, 3L))
        )
    }

    @Test
    fun computeStorageSegmentWeights_appliesMinimumFloorToSmallPositiveSegments() {
        assertEquals(
            listOf(0.03f, 0.97f),
            computeStorageSegmentWeights(listOf(1L, 99L))
        )
        assertEquals(
            listOf(0.03f, 0.03f, 0.94f),
            computeStorageSegmentWeights(listOf(1L, 1L, 98L))
        )
    }

    @Test
    fun formatAutoLockOptionLabel_returnsExactEnglishLabels() {
        assertEquals("Off", formatAutoLockOptionLabel(0, isArabic = false))
        assertEquals("1m", formatAutoLockOptionLabel(1, isArabic = false))
        assertEquals("3m", formatAutoLockOptionLabel(3, isArabic = false))
        assertEquals("5m", formatAutoLockOptionLabel(5, isArabic = false))
        assertEquals("7", formatAutoLockOptionLabel(7, isArabic = false))
    }

    @Test
    fun formatAutoLockOptionLabel_returnsExactArabicLabels() {
        assertEquals("معطّل", formatAutoLockOptionLabel(0, isArabic = true))
        assertEquals("1 د", formatAutoLockOptionLabel(1, isArabic = true))
        assertEquals("3 د", formatAutoLockOptionLabel(3, isArabic = true))
        assertEquals("5 د", formatAutoLockOptionLabel(5, isArabic = true))
        assertEquals("7", formatAutoLockOptionLabel(7, isArabic = true))
    }

    @Test
    fun formatAutoLockSummary_returnsExactEnglishSummaries() {
        assertEquals("Auto-lock is disabled", formatAutoLockSummary(0, isArabic = false))
        assertEquals("Locks after 1 minute of inactivity", formatAutoLockSummary(1, isArabic = false))
        assertEquals("Locks after 3 minutes of inactivity", formatAutoLockSummary(3, isArabic = false))
        assertEquals("Locks after 5 minutes of inactivity", formatAutoLockSummary(5, isArabic = false))
        assertEquals("Locks after 7 minutes of inactivity", formatAutoLockSummary(7, isArabic = false))
    }

    @Test
    fun formatAutoLockSummary_returnsExactArabicSummaries() {
        assertEquals("القفل التلقائي معطّل", formatAutoLockSummary(0, isArabic = true))
        assertEquals(
            "يُقفل تلقائيًا بعد دقيقة واحدة من عدم الاستخدام",
            formatAutoLockSummary(1, isArabic = true)
        )
        assertEquals(
            "يُقفل تلقائيًا بعد 3 دقائق من عدم الاستخدام",
            formatAutoLockSummary(3, isArabic = true)
        )
        assertEquals(
            "يُقفل تلقائيًا بعد 5 دقائق من عدم الاستخدام",
            formatAutoLockSummary(5, isArabic = true)
        )
        assertEquals(
            "يُقفل تلقائيًا بعد 7 دقائق من عدم الاستخدام",
            formatAutoLockSummary(7, isArabic = true)
        )
    }

    @Test
    fun vaultDisableDecoyActionLabel_returnsExactEnglishLabels() {
        assertEquals("Disable", vaultDisableDecoyActionLabel(wipeDecoyData = false, isArabic = false))
        assertEquals("Disable & Erase", vaultDisableDecoyActionLabel(wipeDecoyData = true, isArabic = false))
    }

    @Test
    fun vaultDisableDecoyActionLabel_returnsExactArabicLabels() {
        assertEquals("تعطيل", vaultDisableDecoyActionLabel(wipeDecoyData = false, isArabic = true))
        assertEquals("تعطيل ومسح", vaultDisableDecoyActionLabel(wipeDecoyData = true, isArabic = true))
    }
}
