package app.tandemforactual.ui.core.importing

internal fun normalizeColumn(value: String): String = value.lowercase().filter(Char::isLetterOrDigit)

internal fun List<String>.cell(index: Int?): String = index?.let { getOrNull(it)?.trim() }.orEmpty()
