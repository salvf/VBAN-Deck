package com.example

import com.example.model.AppLanguage
import com.example.util.LocaleHelper
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LocaleHelperTest {

    @Test
    fun systemSpanishResolvesToSpanish() {
        assertEquals("es", LocaleHelper.resolveLanguageTag(AppLanguage.SYSTEM, Locale("es", "MX")))
        assertEquals("es", LocaleHelper.resolveLanguageTag(AppLanguage.SYSTEM, Locale("es", "ES")))
        assertEquals("es", LocaleHelper.resolveLanguageTag(AppLanguage.SYSTEM, Locale("es")))
    }

    @Test
    fun systemEnglishAndOtherOrNullFallBackToEnglish() {
        assertEquals("en", LocaleHelper.resolveLanguageTag(AppLanguage.SYSTEM, Locale.US))
        assertEquals("en", LocaleHelper.resolveLanguageTag(AppLanguage.SYSTEM, Locale.FRENCH))
        assertEquals("en", LocaleHelper.resolveLanguageTag(AppLanguage.SYSTEM, Locale.JAPANESE))
        assertEquals("en", LocaleHelper.resolveLanguageTag(AppLanguage.SYSTEM, null))
    }

    @Test
    fun explicitOverridesIgnoreDeviceLocale() {
        assertEquals("en", LocaleHelper.resolveLanguageTag(AppLanguage.ENGLISH, Locale("es", "AR")))
        assertEquals("es", LocaleHelper.resolveLanguageTag(AppLanguage.SPANISH, Locale.US))
    }
}
