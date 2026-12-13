package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.tandemforactual.ui.core.APP_LANGUAGE_LOCALE_KEY
import app.tandemforactual.ui.core.ENGLISH_LANGUAGE_CODE
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import platform.Foundation.NSCurrentLocaleDidChangeNotification
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSUserDefaults
import platform.Foundation.currentLocale
import platform.Foundation.localeIdentifier
import platform.Foundation.preferredLanguages

actual object LocalAppLocale {
    private const val LANGUAGES_KEY = "AppleLanguages"
    private val deviceLanguage = NSLocale.preferredLanguages.firstOrNull() as? String ?: ENGLISH_LANGUAGE_CODE
    private val localLanguage = staticCompositionLocalOf { deviceLanguage }

    actual val current: String
        @Composable get() = localLanguage.current

    private var applied: Applied? = null

    private class Applied(
        val languageTag: String?,
    )

    @Composable
    actual infix fun provides(value: String?): ProvidedValue<*> {
        if (applied?.languageTag != value || applied == null) {
            val defaults = NSUserDefaults.standardUserDefaults
            if (value == null) {
                defaults.removeObjectForKey(LANGUAGES_KEY)
            } else {
                defaults.setObject(listOf(value), LANGUAGES_KEY)
            }
            setAppFormattingLanguage(value)
            applied = Applied(value)
        }
        return localLanguage.provides(value ?: deviceLanguage)
    }
}

@OptIn(ExperimentalAtomicApi::class)
private object FormattingLocaleCache {
    private val locale = AtomicReference<NSLocale?>(null)

    init {
        NSNotificationCenter.defaultCenter.addObserverForName(NSCurrentLocaleDidChangeNotification, null, null) { _ -> clear() }
    }

    fun get(): NSLocale = locale.load() ?: resolveFormattingLocale().also { locale.store(it) }

    fun clear() = locale.store(null)
}

internal fun setAppFormattingLanguage(languageTag: String?) {
    val defaults = NSUserDefaults.standardUserDefaults
    if (languageTag == null) {
        defaults.removeObjectForKey(APP_LANGUAGE_LOCALE_KEY)
    } else {
        defaults.setObject(languageTag, APP_LANGUAGE_LOCALE_KEY)
    }
    FormattingLocaleCache.clear()
}

internal fun appFormattingLocale(): NSLocale = FormattingLocaleCache.get()

private fun resolveFormattingLocale(): NSLocale {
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
