package app.tandemforactual.data.planning

internal expect fun String.composedForm(): String

internal expect fun String.decomposedForm(): String

/** The passphrase as typed, then composed, then decomposed, each only when it differs, so no keyboard locks a backup out. */
internal fun passphraseSpellings(typed: String): List<String> = listOf(typed, typed.composedForm(), typed.decomposedForm()).distinct()
