package com.stealth.vaultnotes

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {

    @Test
    fun normalizeLanguageCode_returnsArabicForArabicCodesAndVariants() {
        assertEquals("ar", normalizeLanguageCode("ar"))
        assertEquals("ar", normalizeLanguageCode("AR"))
        assertEquals("ar", normalizeLanguageCode("ar-EG"))
        assertEquals("ar", normalizeLanguageCode(" ar_SA "))
    }

    @Test
    fun normalizeLanguageCode_returnsEnglishForOtherOrMissingCodes() {
        assertEquals("en", normalizeLanguageCode("en"))
        assertEquals("en", normalizeLanguageCode("en-US"))
        assertEquals("en", normalizeLanguageCode("fr"))
        assertEquals("en", normalizeLanguageCode(""))
        assertEquals("en", normalizeLanguageCode("   "))
        assertEquals("en", normalizeLanguageCode(null))
    }
}
