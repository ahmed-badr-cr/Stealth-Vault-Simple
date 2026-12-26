package com.stealth.vaultnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
}
