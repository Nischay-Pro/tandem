package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.NSUserDefaults
import platform.Foundation.currentLocale
import platform.Foundation.localeIdentifier
import platform.Foundation.preferredLanguages

internal const val APP_LANGUAGE_LOCALE_KEY = "app.tandemforactual.selectedLanguage"

actual object LocalAppLocale {
    private const val LANGUAGES_KEY = "AppleLanguages"
    private val deviceLanguage = NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"
    private val localLanguage = staticCompositionLocalOf { deviceLanguage }

    actual val current: String
        @Composable get() = localLanguage.current

    @Composable
    actual infix fun provides(value: String?): ProvidedValue<*> {
        val defaults = NSUserDefaults.standardUserDefaults
        if (value == null) {
            defaults.removeObjectForKey(LANGUAGES_KEY)
            defaults.removeObjectForKey(APP_LANGUAGE_LOCALE_KEY)
        } else {
            defaults.setObject(listOf(value), LANGUAGES_KEY)
            defaults.setObject(value, APP_LANGUAGE_LOCALE_KEY)
        }
        return localLanguage.provides(value ?: deviceLanguage)
    }
}

internal fun appFormattingLocale(): NSLocale {
    val deviceLocale = NSLocale.currentLocale
    val languageTag = NSUserDefaults.standardUserDefaults.objectForKey(APP_LANGUAGE_LOCALE_KEY) as? String ?: return deviceLocale
    val base = languageTag.replace('-', '_')
    val hasRegion =
        languageTag
            .split('-', '_')
            .drop(1)
            .any { part ->
                (part.length == 2 && part.all { it.isLetter() }) ||
                    (part.length == 3 && part.all { it.isDigit() })
            }
    val region = deviceLocale.objectForKey(NSLocaleCountryCode) as? String
    val localeBase = if (!hasRegion && !region.isNullOrBlank()) "${base}_$region" else base
    val customizations = deviceLocale.localeIdentifier.substringAfter('@', "").takeIf { it.isNotBlank() }
    val identifier = if (customizations == null) localeBase else "$localeBase@$customizations"
    return NSLocale(localeIdentifier = identifier)
}
