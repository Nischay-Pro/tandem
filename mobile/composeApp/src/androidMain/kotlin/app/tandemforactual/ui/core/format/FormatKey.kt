package app.tandemforactual.ui.core.format

import java.util.Locale

internal data class FormatKey(
    val kind: String,
    val locale: Locale,
    val zone: String? = null,
    val detail: String? = null,
    val digits: Int = 0,
)
