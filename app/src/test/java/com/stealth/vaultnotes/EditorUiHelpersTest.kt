package com.stealth.vaultnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorUiHelpersTest {

    @Test
    fun escapeHtmlAttribute_leavesPlainAsciiAndArabicUnchanged() {
        assertEquals("Start writing...", escapeHtmlAttribute("Start writing..."))
        assertEquals("ابدأ الكتابة...", escapeHtmlAttribute("ابدأ الكتابة..."))
    }

    @Test
    fun escapeHtmlAttribute_escapesHtmlAttributeCharacters() {
        assertEquals("&amp;", escapeHtmlAttribute("&"))
        assertEquals("&quot;", escapeHtmlAttribute("\""))
        assertEquals("&#39;", escapeHtmlAttribute("'"))
        assertEquals("&lt;", escapeHtmlAttribute("<"))
        assertEquals("&gt;", escapeHtmlAttribute(">"))
        assertEquals(
            "A &amp; &quot;B&quot; &lt;&#39;C&#39;&gt;",
            escapeHtmlAttribute("A & \"B\" <'C'>")
        )
    }

    @Test
    fun escapeHtmlAttribute_handlesEmptyString() {
        assertEquals("", escapeHtmlAttribute(""))
    }

    @Test
    fun isEditorRtl_defaultsToRtlAndRecognizesRtlCaseInsensitively() {
        listOf("rtl", "RTL", null, "", "unknown").forEach {
            assertTrue("Expected RTL for: $it", isEditorRtl(it))
        }
    }

    @Test
    fun isEditorRtl_returnsFalseForLtrCaseInsensitively() {
        assertFalse(isEditorRtl("ltr"))
        assertFalse(isEditorRtl("LTR"))
    }

    @Test
    fun isImeOpen_returnsTrueWhenImeExtendsAboveNavigationBar() {
        assertTrue(isImeOpen(840, 120))
        assertTrue(isImeOpen(600, 0))
    }

    @Test
    fun isImeOpen_returnsFalseWhenImeDoesNotExtendAboveNavigationBar() {
        assertFalse(isImeOpen(0, 0))
        assertFalse(isImeOpen(0, 120))
        assertFalse(isImeOpen(120, 120))
        assertFalse(isImeOpen(80, 120))
    }

    @Test
    fun shouldShowToolbarStartFade_isFalseAtOrBeforeStart() {
        assertFalse(shouldShowToolbarStartFade(0))
        assertFalse(shouldShowToolbarStartFade(-1))
    }

    @Test
    fun shouldShowToolbarStartFade_isTrueAfterStart() {
        assertTrue(shouldShowToolbarStartFade(1))
        assertTrue(shouldShowToolbarStartFade(48))
    }

    @Test
    fun shouldShowToolbarEndFade_isFalseAtOrBeyondEndOrWithoutScrollRange() {
        assertFalse(shouldShowToolbarEndFade(0, 0))
        assertFalse(shouldShowToolbarEndFade(120, 120))
        assertFalse(shouldShowToolbarEndFade(130, 120))
        assertFalse(shouldShowToolbarEndFade(0, -1))
    }

    @Test
    fun shouldShowToolbarEndFade_isTrueBeforeEndOfScrollableRange() {
        assertTrue(shouldShowToolbarEndFade(0, 120))
        assertTrue(shouldShowToolbarEndFade(60, 120))
    }

    @Test
    fun editorPlaceholderText_returnsEnglishAndArabicPlaceholders() {
        assertEquals("Start writing...", editorPlaceholderText(isArabic = false))
        assertEquals("ابدأ الكتابة...", editorPlaceholderText(isArabic = true))
    }
}
