package app.tandemforactual.ui.core.format

import java.util.Currency
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppLocaleTest {
    @Test
    fun aChosenLanguageKeepsTheDeviceRegion() {
        assertEquals("te-GB", appLocale("te", Locale.UK).toLanguageTag())
        assertEquals("en-IN", appLocale("en", Locale.forLanguageTag("hi-IN")).toLanguageTag())
        assertEquals("EUR", Currency.getInstance(appLocale("en", Locale.GERMANY)).currencyCode)
    }

    @Test
    fun aChosenRegionOrARegionlessDeviceKeepsTheChoice() {
        assertEquals("en-US", appLocale("en-US", Locale.UK).toLanguageTag())
        assertEquals("en-GB", appLocale("en-GB", Locale.US).toLanguageTag())
        assertEquals("fr-CA", appLocale("fr-CA", Locale.US).toLanguageTag())
        assertEquals("pt-BR", appLocale("pt-BR", Locale.UK).toLanguageTag())
        assertEquals("zh-CN", appLocale("zh-CN", Locale.UK).toLanguageTag())
        assertEquals("te", appLocale("te", Locale.forLanguageTag("te")).toLanguageTag())
    }

    @Test
    fun allConfiguredAppLanguagesResolve() {
        val expected = listOf("en", "en-GB", "cs", "da", "de", "es", "fr", "fr-CA", "it", "nb", "nl", "pl", "pt-BR", "sv", "te", "zh-CN")
        expected.forEach { tag ->
            assertEquals(tag, appLanguageTag(tag))
        }
    }

    @Test
    fun everyTranslationIsOfferedAndPartOnesAreMarked() {
        val translated = APP_LANGUAGES.map { it.tag }.filterNot { it == "en" || it.startsWith("en-") }
        assertEquals(translated.toSet(), TRANSLATION_COVERAGE.keys)
        assertEquals(TRANSLATION_COVERAGE["te"], partialTranslation("te"))
        assertNull(partialTranslation("en"))
        assertNull(partialTranslation("en-GB"))
    }

    @Test
    fun deviceFormatPreferencesComeAlong() {
        assertEquals("te-GB-u-fw-mon", appLocale("te", Locale.forLanguageTag("en-GB-u-fw-mon")).toLanguageTag())
    }

    @Test
    fun britishEnglishDatesStayDayFirstWhenTheAppIsInEnglish() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(appLocale("en", Locale.UK))
            assertEquals("14 May 2026", platformFormatDate(2026, 5, 14, includeYear = true))
        } finally {
            Locale.setDefault(original)
        }
    }
}
