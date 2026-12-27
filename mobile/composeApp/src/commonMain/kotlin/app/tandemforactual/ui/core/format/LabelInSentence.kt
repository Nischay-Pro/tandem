package app.tandemforactual.ui.core.format

private const val GERMAN = "de"

/** [label] as it reads inside a sentence: "other password", but names such as SimpleFIN and German nouns keep their capitals. */
internal fun labelInSentence(
    label: String,
    language: String,
): String {
    val firstWord = label.substringBefore(' ')
    val isName = firstWord.length < 2 || firstWord.drop(1).any(Char::isUpperCase)
    return if (isName || language == GERMAN) label else label.replaceFirstChar(Char::lowercaseChar)
}
