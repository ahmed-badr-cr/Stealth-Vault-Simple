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


    @Test
    fun canonicalizeVaultSubFolder_normalizesGeneralAliasesAndTrimsNames() {
        listOf(null, "", "   ", "العام", "general", "GENERAL", " General ").forEach { raw ->
            assertEquals("General", canonicalizeVaultSubFolder(raw))
        }
        assertEquals("Trips", canonicalizeVaultSubFolder("  Trips  "))
    }

    @Test
    fun sanitizeNote_normalizesTrashedAtAccordingToTrashState() {
        assertNull(StorageRepository.sanitizeNote(NoteItem(isTrashed = false, trashedAt = 123L)).trashedAt)
        assertEquals(123L, StorageRepository.sanitizeNote(NoteItem(isTrashed = true, trashedAt = 123L)).trashedAt)
        listOf(0L, -1L).forEach { value ->
            assertNull(StorageRepository.sanitizeNote(NoteItem(isTrashed = true, trashedAt = value)).trashedAt)
        }
    }

    @Test
    fun sanitizeVaultFileItem_normalizesTrashedAtAccordingToTrashState() {
        fun item(isTrashed: Boolean, trashedAt: Long?) = VaultFileItem(
            originalName = "photo.jpg",
            encryptedFileName = "photo.enc",
            mimeType = "image/jpeg",
            mediaType = VaultMediaType.PHOTO,
            sizeBytes = 10L,
            isTrashed = isTrashed,
            trashedAt = trashedAt
        )
        assertNull(StorageRepository.sanitizeVaultFileItem(item(false, 123L))!!.trashedAt)
        assertEquals(123L, StorageRepository.sanitizeVaultFileItem(item(true, 123L))!!.trashedAt)
        listOf(0L, -1L).forEach { value ->
            assertNull(StorageRepository.sanitizeVaultFileItem(item(true, value))!!.trashedAt)
        }
    }

    @Test
    fun gsonRoundTrip_preservesNoteItemLegacyAndCurrentFields() {
        val original = NoteItem(
            id = "note-1",
            title = "Legacy reminder",
            htmlContent = "<p>Body</p>",
            plainTextPreview = "Body",
            drawingPathsJson = """[{"points":[1,2]}]""",
            isPinned = true,
            isTrashed = true,
            trashedAt = 123456L,
            reminderTime = 987654L,
            updatedAt = 456789L,
            isSecret = true,
            textDirection = "ltr"
        )
        val restored = Gson().fromJson(Gson().toJson(original), NoteItem::class.java)
        assertEquals(original, restored)
        assertEquals(original.reminderTime, restored.reminderTime)
        assertEquals(original.drawingPathsJson, restored.drawingPathsJson)
    }

    @Test
    fun gsonRoundTrip_preservesAllVaultFileItemFields() {
        val original = VaultFileItem(
            id = "vault-file-1",
            originalName = "clip.mp4",
            encryptedFileName = "blob-1.enc",
            mimeType = "video/mp4",
            mediaType = VaultMediaType.VIDEO,
            sizeBytes = 98765L,
            addedAt = 123456L,
            subFolder = "Trips",
            isAlbumCover = true,
            originalParentTreeUri = "content://provider/tree/abc",
            isEncrypted = false,
            isTrashed = true,
            trashedAt = 654321L
        )
        val restored = Gson().fromJson(Gson().toJson(original), VaultFileItem::class.java)
        assertEquals(original, restored)
        assertEquals(VaultMediaType.VIDEO, restored.mediaType)
        assertEquals(false, restored.isEncrypted)
    }

    @Test
    fun gsonRoundTrip_preservesImportAndExportTransferJournalsAndEntries() {
        val gson = Gson()
        val importJournal = VaultTransferJournal(
            id = "import-1",
            operation = "IMPORT",
            createdAt = 111L,
            mediaType = VaultMediaType.PHOTO.name,
            subFolder = "Trips",
            sourceUris = listOf("content://provider/import"),
            entries = mutableListOf(
                VaultTransferEntry(
                    sourceUri = "content://provider/import",
                    blobPrefix = "xfer_import_",
                    state = "COMMITTED"
                )
            )
        )
        val exportJournal = VaultTransferJournal(
            id = "export-1",
            operation = "EXPORT",
            createdAt = 222L,
            selectedItems = listOf(
                VaultFileItem(
                    originalName = "doc.pdf",
                    encryptedFileName = "doc.enc",
                    mimeType = "application/pdf",
                    mediaType = VaultMediaType.DOCUMENT,
                    sizeBytes = 2048L,
                    isEncrypted = true
                )
            ),
            destinationTreeUri = "content://provider/export",
            entries = mutableListOf(
                VaultTransferEntry(
                    itemId = "file-1",
                    targetUri = "content://provider/export/doc.pdf",
                    temporaryName = ".svxfer_export.part",
                    state = "PENDING"
                )
            )
        )

        val restoredImport = gson.fromJson(gson.toJson(importJournal), VaultTransferJournal::class.java)
        val restoredExport = gson.fromJson(gson.toJson(exportJournal), VaultTransferJournal::class.java)
        assertEquals(importJournal, restoredImport)
        assertEquals(exportJournal, restoredExport)
        assertEquals("IMPORT", restoredImport.operation)
        assertEquals("EXPORT", restoredExport.operation)
        assertEquals("COMMITTED", restoredImport.entries.single().state)
        assertEquals(".svxfer_export.part", restoredExport.entries.single().temporaryName)
    }

    @Test
    fun redactDiagnosticText_masksPrivateUrisAndExternalStoragePaths() {
        val input = "cache=/app/cache/item files=/app/files/db " +
            "content=content://provider/private/item " +
            "file=file:///private/document.pdf " +
            "data=/data/data/com.example/private.db " +
            "user=/data/user/0/com.example/private.db " +
            "storage=/storage/emulated/0/DCIM/photo.jpg " +
            "sdcard=/sdcard/Download/file.pdf " +
            "mnt=/mnt/media_rw/card/file.bin " +
            "ordinary=IllegalStateException: ordinary failure"
        val redacted = redactDiagnosticText(input, "/app/cache", "/app/files")

        listOf(
            "[app-cache]",
            "[app-private]",
            "[content-uri]",
            "[file-uri]",
            "[app-storage]",
            "[external-storage]",
            "IllegalStateException: ordinary failure"
        ).forEach { expected -> assertTrue("Missing $expected in $redacted", redacted.contains(expected)) }
        listOf(
            "/app/cache/item",
            "/app/files/db",
            "content://provider/private/item",
            "file:///private/document.pdf",
            "/data/data/com.example/private.db",
            "/data/user/0/com.example/private.db",
            "/storage/emulated/0/DCIM/photo.jpg",
            "/sdcard/Download/file.pdf",
            "/mnt/media_rw/card/file.bin"
        ).forEach { sensitive -> assertFalse("Leaked $sensitive", redacted.contains(sensitive)) }
    }


    @Test
    fun vaultStorageNames_areDisjointByMode() {
        assertEquals("", vaultStoragePrefix(VaultMode.PRIMARY))
        assertEquals("decoy_", vaultStoragePrefix(VaultMode.DECOY))
        assertEquals("vault_blobs", vaultBlobDirName(VaultMode.PRIMARY))
        assertEquals("decoy_vault_blobs", vaultBlobDirName(VaultMode.DECOY))
        assertFalse(vaultBlobDirName(VaultMode.PRIMARY) == vaultBlobDirName(VaultMode.DECOY))
    }

    @Test
    fun vaultTransferJournal_gsonPreservesDecoyFlagAndDefaultsLegacyJournalToPrimary() {
        val gson = Gson()
        val journal = VaultTransferJournal(
            id = "decoy-transfer",
            operation = "IMPORT",
            createdAt = 123L,
            isDecoy = true
        )
        val restored = gson.fromJson(gson.toJson(journal), VaultTransferJournal::class.java)
        assertTrue(restored.isDecoy)

        val legacy = gson.fromJson(
            """{"id":"legacy-transfer","operation":"EXPORT","createdAt":456}""",
            VaultTransferJournal::class.java
        )
        assertFalse(legacy.isDecoy)
    }

    @Test
    fun buildNoteCardPreview_truncatesLongTextAndCollapsesExtraWhitespace() {
        assertEquals("", buildNoteCardPreview(null))
        assertEquals("", buildNoteCardPreview("   \n\t  "))
        assertEquals("Line 1\nLine 2", buildNoteCardPreview("\n\n  Line   1 \n\n\n  Line\t2  "))

        val longNote = "كلمة طويلة ".repeat(5000)
        val preview = buildNoteCardPreview(longNote, maxChars = 120)
        assertTrue(preview.endsWith("…"))
        assertTrue(preview.length <= 121)
    }

    @Test
    fun countWordsFast_handlesNbspBomAndLargeText() {
        assertEquals(0, countWordsFast(null))
        assertEquals(2, countWordsFast("\uFEFFمرحبا\u00A0بالعالم"))
        val large = "word ".repeat(25_000)
        assertEquals(25_000, countWordsFast(large))
    }

    @Test
    fun sanitizeEditorHtml_stripsDangerousMarkupAndPreservesSafeContent() {
        val clean = "<div><b>مرحبا</b><img src=\"data:image/jpeg;base64,abc123\" /></div>"
        assertEquals(clean, sanitizeEditorHtml(clean))

        val dirty = "<div onclick=\"alert(1)\"><script>evil()</script><style>body{}</style><a href=\"javascript:alert(2)\">x</a><span>ok</span></div>"
        val sanitized = sanitizeEditorHtml(dirty)
        assertFalse(sanitized.contains("script", ignoreCase = true))
        assertFalse(sanitized.contains("style", ignoreCase = true))
        assertFalse(sanitized.contains("onclick", ignoreCase = true))
        assertFalse(sanitized.contains("javascript:", ignoreCase = true))
        assertTrue(sanitized.contains("<span>ok</span>"))
    }

    @Test
    fun hasMeaningfulHtmlOrText_detectsTextAndEmbeddedMedia() {
        assertFalse(hasMeaningfulHtmlOrText("", ""))
        assertFalse(hasMeaningfulHtmlOrText("<div><br>&nbsp;</div>", "   "))
        assertTrue(hasMeaningfulHtmlOrText("", "Hello"))
        assertTrue(hasMeaningfulHtmlOrText("<img src=\"data:image/jpeg;base64,abc\" />", ""))
    }

    @Test
    fun buildNoteBaseUrl_isolatesNotesAndSanitizesIds() {
        val urlA = buildNoteBaseUrl("note-a")
        val urlB = buildNoteBaseUrl("note-b")
        assertEquals("https://note.local/note-a/", urlA)
        assertEquals("https://note.local/note-b/", urlB)
        assertFalse(urlA == urlB)
        assertEquals("https://note.local/note/", buildNoteBaseUrl("   "))
        assertEquals("https://note.local/a_b_c/", buildNoteBaseUrl("a/b?c"))
    }

    @Test
    fun hasNoteEditorChanges_returnsFalseWhenUntouchedOrReverted() {
        val saved = NoteSavedSnapshot(
            title = "My Note",
            htmlContent = "<div>Hello</div>",
            plainText = "Hello",
            isPinned = false,
            textDirection = "rtl"
        )
        assertFalse(
            hasNoteEditorChanges(
                saved = saved,
                currentTitle = "My Note",
                currentHtml = "<div>Hello</div>",
                currentPlainText = "Hello",
                currentIsPinned = false,
                currentTextDirection = "rtl",
                bodyEditedInSession = false
            )
        )
        // Even if WebView normalized markup without any user edit, it must not count as changed.
        assertFalse(
            hasNoteEditorChanges(
                saved = saved,
                currentTitle = "My Note",
                currentHtml = "<div>Hello<br></div>",
                currentPlainText = "Hello",
                currentIsPinned = false,
                currentTextDirection = "rtl",
                bodyEditedInSession = false
            )
        )
        // Reverted body edit returns false.
        assertFalse(
            hasNoteEditorChanges(
                saved = saved,
                currentTitle = "My Note",
                currentHtml = "<div>Hello</div>",
                currentPlainText = "Hello",
                currentIsPinned = false,
                currentTextDirection = "rtl",
                bodyEditedInSession = true
            )
        )
    }

    @Test
    fun hasNoteEditorChanges_detectsTitlePinDirectionAndBodyEdits() {
        val saved = NoteSavedSnapshot(
            title = "My Note",
            htmlContent = "<div>Hello</div>",
            plainText = "Hello",
            isPinned = false,
            textDirection = "rtl"
        )
        assertTrue(hasNoteEditorChanges(saved, "Edited", "<div>Hello</div>", "Hello", false, "rtl", false))
        assertTrue(hasNoteEditorChanges(saved, "My Note", "<div>Hello</div>", "Hello", true, "rtl", false))
        assertTrue(hasNoteEditorChanges(saved, "My Note", "<div>Hello</div>", "Hello", false, "ltr", false))
        assertTrue(hasNoteEditorChanges(saved, "My Note", "<div>Hello world</div>", "Hello world", false, "rtl", true))
    }

    @Test
    fun sanitizeEditorHtml_stripsSvgDetailsSrcdocAndNestedScripts() {
        val svgPayload = """<svg onload="alert(1)"><script>evil()</script></svg><p>safe</p>"""
        val sanitizedSvg = sanitizeEditorHtml(svgPayload)
        assertFalse(sanitizedSvg.contains("svg", ignoreCase = true))
        assertFalse(sanitizedSvg.contains("onload", ignoreCase = true))
        assertTrue(sanitizedSvg.contains("<p>safe</p>"))

        val detailsPayload = """<details open ontoggle="alert(1)">secret</details>"""
        val sanitizedDetails = sanitizeEditorHtml(detailsPayload)
        assertFalse(sanitizedDetails.contains("details", ignoreCase = true))
        assertFalse(sanitizedDetails.contains("ontoggle", ignoreCase = true))

        val quoteAdjacentHandler = """<img src="x"onerror="alert(1)" />"""
        val sanitizedImg = sanitizeEditorHtml(quoteAdjacentHandler)
        assertFalse(sanitizedImg.contains("onerror", ignoreCase = true))

        val svgDataUri = """<img src="data:image/svg+xml,<svg onload=alert(1)>" />"""
        val sanitizedDataUri = sanitizeEditorHtml(svgDataUri)
        assertFalse(sanitizedDataUri.contains("image/svg+xml", ignoreCase = true))

        val nestedScript = "<scr<script>ipt>alert(1)</scr</script>ipt><b>ok</b>"
        val sanitizedNested = sanitizeEditorHtml(nestedScript)
        assertFalse(sanitizedNested.contains("<script", ignoreCase = true))
        assertTrue(sanitizedNested.contains("<b>ok</b>"))
    }

    @Test
    fun combineClipboardHtmlItems_preservesHtmlEscapesPlainAndRespectsLimit() {
        assertEquals("", combineClipboardHtmlItems(emptyList()))
        assertEquals(
            "",
            combineClipboardHtmlItems(listOf(null to "plain only", "" to "also plain"))
        )

        val singleHtml = "<h1>Title</h1><p><b>Bold</b> text</p>"
        assertEquals(
            singleHtml,
            combineClipboardHtmlItems(listOf(singleHtml to "Title\nBold text"))
        )

        val mixed = combineClipboardHtmlItems(
            listOf(
                "<p><b>First</b></p>" to "First",
                null to "a <script>&\"b\"\n\nsecond"
            )
        )
        assertEquals(
            "<p><b>First</b></p><div>a &lt;script&gt;&amp;\"b\"</div><div><br></div><div>second</div>",
            mixed
        )

        assertEquals(
            "",
            combineClipboardHtmlItems(listOf("<p>hello world</p>" to "hello world"), maxLength = 10)
        )
    }

    @Test
    fun sanitizeEditorHtml_preservesRichPastedFormattingAndTables() {
        val rich = """
            <h1>Heading</h1>
            <p dir="rtl" style="text-align: right;"><b>Bold</b> <i>Italic</i> <u>Under</u> <s>Strike</s> <font size="5">Big</font></p>
            <ul><li>Item</li></ul>
            <blockquote>Quote</blockquote>
            <pre><code>val x = 1</code></pre>
            <table><tbody><tr><th>Col</th><td>Val</td></tr></tbody></table>
            <a href="https://example.com" onclick="alert(1)">Link</a>
            <a href="javascript:alert(1)">BadLink</a>
            <img src="data:image/png;base64,AAAA" />
            <script>evil()</script>
        """.trimIndent()
        val sanitized = sanitizeEditorHtml(rich)
        assertTrue(sanitized.contains("<h1>Heading</h1>"))
        assertTrue(sanitized.contains("""<p dir="rtl" style="text-align: right;">"""))
        assertTrue(sanitized.contains("<b>Bold</b>"))
        assertTrue(sanitized.contains("<i>Italic</i>"))
        assertTrue(sanitized.contains("<u>Under</u>"))
        assertTrue(sanitized.contains("<s>Strike</s>"))
        assertTrue(sanitized.contains("""<font size="5">Big</font>"""))
        assertTrue(sanitized.contains("<ul><li>Item</li></ul>"))
        assertTrue(sanitized.contains("<blockquote>Quote</blockquote>"))
        assertTrue(sanitized.contains("<pre><code>val x = 1</code></pre>"))
        assertTrue(sanitized.contains("<table><tbody><tr><th>Col</th><td>Val</td></tr></tbody></table>"))
        assertTrue(sanitized.contains("<a href=\"https://example.com\""))
        assertTrue(sanitized.contains(">Link</a>"))
        assertTrue(sanitized.contains("""<img src="data:image/png;base64,AAAA" />"""))
        assertFalse(sanitized.contains("<script", ignoreCase = true))
        assertFalse(sanitized.contains("onclick", ignoreCase = true))
        assertFalse(sanitized.contains("javascript:", ignoreCase = true))
    }

    @Test
    fun normalizeClipboardComparisonText_normalizesLineEndingsNbspAndWhitespace() {
        assertEquals("", normalizeClipboardComparisonText(null))
        assertEquals("", normalizeClipboardComparisonText(""))
        assertEquals("", normalizeClipboardComparisonText("  \u00A0\r\n\t  "))
        assertEquals(
            "Hello World\nSecond line",
            normalizeClipboardComparisonText("  Hello\u00A0World\r\nSecond\u00A0line\r  ")
        )
    }

    @Test
    fun internalNoteClipboard_preservesRichHtmlForPublicAndMatchingPrivateScope() {
        InternalNoteClipboard.clear()
        val listHtml = "<ul><li><b>First</b></li><li>Second</li></ul>"

        // Public -> Public
        InternalNoteClipboard.store(
            html = listHtml,
            plainText = "First\nSecond",
            isPrivateNote = false,
            vaultMode = VaultMode.PRIMARY,
            sessionGeneration = 1L,
            isVaultUnlocked = false
        )
        assertEquals(
            listHtml,
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "First\r\nSecond",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = false,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 1L,
                isVaultUnlocked = false
            )
        )
        // Public -> Primary and Public -> Decoy are permitted.
        assertEquals(
            listHtml,
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = " First\nSecond ",
                systemClipboardPlainText = "First\r\nSecond",
                requireSystemMatch = true,
                isPrivateNote = true,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 2L,
                isVaultUnlocked = true
            )
        )
        assertEquals(
            listHtml,
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "First\nSecond",
                systemClipboardPlainText = "First\nSecond",
                requireSystemMatch = true,
                isPrivateNote = true,
                vaultMode = VaultMode.DECOY,
                sessionGeneration = 3L,
                isVaultUnlocked = true
            )
        )

        // Primary -> Primary same session
        val boldHtml = "<b>Primary secret</b>"
        InternalNoteClipboard.store(
            html = boldHtml,
            plainText = "Primary secret",
            isPrivateNote = true,
            vaultMode = VaultMode.PRIMARY,
            sessionGeneration = 10L,
            isVaultUnlocked = true
        )
        assertEquals(
            boldHtml,
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Primary secret",
                systemClipboardPlainText = "Primary secret",
                requireSystemMatch = true,
                isPrivateNote = true,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 10L,
                isVaultUnlocked = true
            )
        )

        // Decoy -> Decoy same session
        val decoyHtml = "<ol><li><i>Decoy item</i></li></ol>"
        InternalNoteClipboard.store(
            html = decoyHtml,
            plainText = "Decoy item",
            isPrivateNote = true,
            vaultMode = VaultMode.DECOY,
            sessionGeneration = 11L,
            isVaultUnlocked = true
        )
        assertEquals(
            decoyHtml,
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Decoy item",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = true,
                vaultMode = VaultMode.DECOY,
                sessionGeneration = 11L,
                isVaultUnlocked = true
            )
        )
        InternalNoteClipboard.clear()
    }

    @Test
    fun internalNoteClipboard_enforcesVaultIsolationAndSessionLockInvalidation() {
        InternalNoteClipboard.clear()

        // Ignore private store when vault is locked.
        InternalNoteClipboard.store(
            html = "<b>Locked</b>",
            plainText = "Locked",
            isPrivateNote = true,
            vaultMode = VaultMode.PRIMARY,
            sessionGeneration = 5L,
            isVaultUnlocked = false
        )
        assertEquals(
            "",
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Locked",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = true,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 5L,
                isVaultUnlocked = true
            )
        )

        // Store primary private payload with unsafe script tag to verify sanitization.
        InternalNoteClipboard.store(
            html = "<script>alert(1)</script><b>Secret</b>",
            plainText = "Secret",
            isPrivateNote = true,
            vaultMode = VaultMode.PRIMARY,
            sessionGeneration = 7L,
            isVaultUnlocked = true
        )
        // Primary -> Public blocked.
        assertEquals(
            "",
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Secret",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = false,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 7L,
                isVaultUnlocked = true
            )
        )
        // Primary -> Decoy blocked.
        assertEquals(
            "",
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Secret",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = true,
                vaultMode = VaultMode.DECOY,
                sessionGeneration = 7L,
                isVaultUnlocked = true
            )
        )
        // Mismatched plain text rejected.
        assertEquals(
            "",
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Other",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = true,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 7L,
                isVaultUnlocked = true
            )
        )
        // System clipboard mismatch when requireSystemMatch = true rejected.
        assertEquals(
            "",
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Secret",
                systemClipboardPlainText = "Different external text",
                requireSystemMatch = true,
                isPrivateNote = true,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 7L,
                isVaultUnlocked = true
            )
        )
        // Sanitized value returned when scope and session match.
        val resolved = InternalNoteClipboard.resolveHtml(
            pastedPlainText = "Secret",
            systemClipboardPlainText = "Secret",
            requireSystemMatch = true,
            isPrivateNote = true,
            vaultMode = VaultMode.PRIMARY,
            sessionGeneration = 7L,
            isVaultUnlocked = true
        )
        assertFalse(resolved.contains("<script", ignoreCase = true))
        assertTrue(resolved.contains("<b>Secret</b>"))

        // Vault lock clears stored private entry even if later unlocked with same generation.
        assertEquals(
            "",
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Secret",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = true,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 7L,
                isVaultUnlocked = false
            )
        )
        assertEquals(
            "",
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Secret",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = true,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 7L,
                isVaultUnlocked = true
            )
        )

        // Session generation bump clears stored private entry.
        InternalNoteClipboard.store(
            html = "<b>Gen8</b>",
            plainText = "Gen8",
            isPrivateNote = true,
            vaultMode = VaultMode.PRIMARY,
            sessionGeneration = 8L,
            isVaultUnlocked = true
        )
        assertEquals(
            "",
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Gen8",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = true,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 9L,
                isVaultUnlocked = true
            )
        )
        assertEquals(
            "",
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "Gen8",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = true,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 8L,
                isVaultUnlocked = true
            )
        )

        // Oversized payload ignored.
        val oversizedHtml = "<b>" + "a".repeat(InternalNoteClipboard.MAX_HTML_LEN + 10) + "</b>"
        InternalNoteClipboard.store(
            html = oversizedHtml,
            plainText = "big",
            isPrivateNote = false,
            vaultMode = VaultMode.PRIMARY,
            sessionGeneration = 9L,
            isVaultUnlocked = false
        )
        assertEquals(
            "",
            InternalNoteClipboard.resolveHtml(
                pastedPlainText = "big",
                systemClipboardPlainText = null,
                requireSystemMatch = false,
                isPrivateNote = false,
                vaultMode = VaultMode.PRIMARY,
                sessionGeneration = 9L,
                isVaultUnlocked = false
            )
        )
        InternalNoteClipboard.clear()
    }

}


