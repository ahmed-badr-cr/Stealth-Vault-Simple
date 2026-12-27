package com.stealth.vaultnotes

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataModelsTest {

    private fun note(text: String = "") = NoteItem(plainTextPreview = text)

    @Test
    fun wordCount_returnsZeroForEmptyText() {
        assertEquals(0, note("").wordCount())
    }

    @Test
    fun wordCount_returnsZeroForWhitespaceOnlyText() {
        assertEquals(0, note(" \n\t  \r ").wordCount())
    }

    @Test
    fun wordCount_countsSingleWord() {
        assertEquals(1, note("Stealth").wordCount())
    }

    @Test
    fun wordCount_countsMultipleWords() {
        assertEquals(4, note("one two  three\nfour").wordCount())
    }

    @Test
    fun wordCount_countsArabicWords() {
        assertEquals(3, note("هذه ملاحظة عربية").wordCount())
    }

    @Test
    fun charCount_returnsZeroForEmptyText() {
        assertEquals(0, note("").charCount())
    }

    @Test
    fun charCount_countsNonEmptyTextIncludingSpaces() {
        assertEquals(7, note("abc def").charCount())
    }

    @Test
    fun readingTimeSeconds_returnsZeroForEmptyText() {
        assertEquals(0, note("").readingTimeSeconds())
    }

    @Test
    fun readingTimeSeconds_isAtLeastOneForShortText() {
        assertTrue(note("a few short words").readingTimeSeconds() >= 1)
    }

    @Test
    fun readingTimeSeconds_scalesAtTwoHundredWordsPerMinute() {
        val twoHundredWords = (1..200).joinToString(" ") { "word" }
        val fourHundredWords = (1..400).joinToString(" ") { "word" }

        assertEquals(60, note(twoHundredWords).readingTimeSeconds())
        assertEquals(120, note(fourHundredWords).readingTimeSeconds())
    }

    @Test
    fun noteItem_hasExpectedDefaultProperties() {
        val note = NoteItem()

        assertEquals("", note.title)
        assertEquals("", note.htmlContent)
        assertEquals("", note.plainTextPreview)
        assertEquals("", note.drawingPathsJson)
        assertFalse(note.isPinned)
        assertFalse(note.isTrashed)
        assertNull(note.trashedAt)
        assertNull(note.reminderTime)
        assertFalse(note.isSecret)
        assertEquals("rtl", note.textDirection)
    }

    @Test
    fun sanitizeNote_blankOrNullIdGeneratesUuid() {
        val blankIdNote = StorageRepository.sanitizeNote(NoteItem(id = "  "))
        val nullIdNote = Gson().fromJson("""{"id":null}""", NoteItem::class.java)
            .let { StorageRepository.sanitizeNote(it) }

        assertTrue(blankIdNote.id.isNotBlank())
        assertTrue(nullIdNote.id.isNotBlank())
        assertNotNull(java.util.UUID.fromString(blankIdNote.id))
        assertNotNull(java.util.UUID.fromString(nullIdNote.id))
    }

    @Test
    fun sanitizeNote_invalidDirectionDefaultsToRtlAndPreservesLtr() {
        val invalidDirection = StorageRepository.sanitizeNote(NoteItem(textDirection = "invalid"))
        val leftToRight = StorageRepository.sanitizeNote(NoteItem(textDirection = "ltr"))

        assertEquals("rtl", invalidDirection.textDirection)
        assertEquals("ltr", leftToRight.textDirection)
    }

    @Test
    fun sanitizeNote_forceSecretClearsReminder() {
        val note = NoteItem(isSecret = false, reminderTime = 1234L)

        val sanitized = StorageRepository.sanitizeNote(note, forceSecret = true)

        assertTrue(sanitized.isSecret)
        assertNull(sanitized.reminderTime)
    }

    @Test
    fun sanitizeNote_nullableAndMissingStringFieldsBecomeEmptyStrings() {
        val nullableFields = Gson().fromJson(
            """{"title":null,"htmlContent":null,"plainTextPreview":null,"drawingPathsJson":null}""",
            NoteItem::class.java
        )
        val missingFields = Gson().fromJson("{}", NoteItem::class.java)

        listOf(nullableFields, missingFields).forEach { raw ->
            val sanitized = StorageRepository.sanitizeNote(raw)
            assertEquals("", sanitized.title)
            assertEquals("", sanitized.htmlContent)
            assertEquals("", sanitized.plainTextPreview)
            assertEquals("", sanitized.drawingPathsJson)
        }
    }

    @Test
    fun vaultFileItem_hasExpectedDefaultProperties() {
        val file = VaultFileItem(
            originalName = "photo.jpg",
            encryptedFileName = "photo.enc",
            mimeType = "image/jpeg",
            mediaType = VaultMediaType.PHOTO,
            sizeBytes = 1024L
        )

        assertEquals("General", file.subFolder)
        assertFalse(file.isAlbumCover)
        assertNull(file.originalParentTreeUri)
        assertNull(file.isEncrypted)
        assertFalse(file.isTrashed)
        assertNull(file.trashedAt)
    }

    @Test
    fun isSafeBlobFileName_rejectsUnsafeNamesAndAcceptsValidNames() {
        listOf(null, "", "   ", ".", "..", "a/b", "a\\b", "bad\u0000name").forEach {
            assertFalse(isSafeBlobFileName(it))
        }
        assertTrue(isSafeBlobFileName("photo_123.jpg"))
    }

    @Test
    fun sanitizeVaultFileItem_repairsNullableAndInvalidMetadata() {
        val raw = Gson().fromJson(
            """{"id":null,"originalName":null,"encryptedFileName":"safe.jpg","mimeType":null,"mediaType":"PHOTO","sizeBytes":-8,"addedAt":0,"subFolder":"العام"}""",
            VaultFileItem::class.java
        )
        val clean = StorageRepository.sanitizeVaultFileItem(raw)
        assertNotNull(clean)
        assertTrue(clean!!.id.isNotBlank())
        assertEquals("Unnamed file", clean.originalName)
        assertEquals("application/octet-stream", clean.mimeType)
        assertEquals("General", clean.subFolder)
        assertEquals(0L, clean.sizeBytes)
        assertTrue(clean.addedAt > 0L)
    }

    @Test
    fun sanitizeVaultFileItem_repairsBlankMetadata() {
        val raw = Gson().fromJson(
            """{"id":" ","originalName":" ","encryptedFileName":"safe.jpg","mimeType":" ","mediaType":"PHOTO","sizeBytes":1,"addedAt":1,"subFolder":" "}""",
            VaultFileItem::class.java
        )
        val clean = StorageRepository.sanitizeVaultFileItem(raw)
        assertNotNull(clean)
        assertTrue(clean!!.id.isNotBlank())
        assertEquals("Unnamed file", clean.originalName)
        assertEquals("application/octet-stream", clean.mimeType)
        assertEquals("General", clean.subFolder)
    }

    @Test
    fun sanitizeVaultFileItem_rejectsUnsafeBlobNameAndNullMediaType() {
        val unsafe = Gson().fromJson("""{"encryptedFileName":"../escape","mediaType":"PHOTO"}""", VaultFileItem::class.java)
        val missingType = Gson().fromJson("""{"encryptedFileName":"safe.jpg","mediaType":null}""", VaultFileItem::class.java)
        assertNull(StorageRepository.sanitizeVaultFileItem(unsafe))
        assertNull(StorageRepository.sanitizeVaultFileItem(missingType))
    }

    @Test
    fun sanitizeNote_nonPositiveUpdatedAtBecomesPositive() {
        listOf(0L, -1L).forEach { timestamp ->
            val raw = Gson().fromJson("""{"updatedAt":$timestamp}""", NoteItem::class.java)
            assertTrue(StorageRepository.sanitizeNote(raw).updatedAt > 0L)
        }
    }
}
