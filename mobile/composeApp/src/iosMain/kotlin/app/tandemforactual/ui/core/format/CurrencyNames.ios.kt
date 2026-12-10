package app.tandemforactual.ui.core.format

import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.NSLocaleCurrencyCode
import platform.Foundation.currentLocale

internal actual fun platformCurrencyName(code: String): String? =
    NSLocale.currentLocale.displayNameForKey(NSLocaleCurrencyCode, code)?.takeIf { it != code }

internal actual fun platformCountryName(code: String): String? =
    NSLocale.currentLocale.displayNameForKey(NSLocaleCountryCode, code)?.takeIf { it != code }
