package app.tandemforactual.ui.core.format

import java.util.Currency
import java.util.Locale

internal actual fun platformCurrencyName(code: String): String? =
    runCatching { Currency.getInstance(code).getDisplayName(Locale.getDefault()) }.getOrNull()?.takeIf { it != code }

internal actual fun platformCountryName(code: String): String? =
    runCatching {
        Locale
            .Builder()
            .setRegion(code)
            .build()
            .getDisplayCountry(Locale.getDefault())
    }.getOrNull()
        ?.takeIf { it.isNotBlank() && it != code }
