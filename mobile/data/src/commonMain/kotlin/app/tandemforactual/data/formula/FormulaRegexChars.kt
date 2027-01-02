package app.tandemforactual.data.formula

internal const val ASCII = 0x80

private const val LATIN_END = 0xFF
private const val CASE_GAP = 0x20
private val LATIN_UPPER = 0xC0..0xDE
private val LATIN_LOWER = 0xE0..0xFE
private const val TIMES = 0xD7
private const val DIVIDE = 0xF7

/** Latin-1 characters JavaScript pairs with ones outside Latin-1: the micro sign and `ÿ`. */
private val PAIRED_OUTSIDE = listOf(0xB5, 0xFF)

/** General punctuation and currency signs, which have no case. */
private val SIGNS = 0x2000..0x20CF

internal fun foldsAlike(range: CharRange): Boolean {
    val first = range.first.code
    val last = range.last.code
    return (first in SIGNS && last in SIGNS) || (last <= LATIN_END && PAIRED_OUTSIDE.none { it in first..last })
}

/** The other case of an ASCII or Latin-1 letter, or the character itself. */
private fun otherCase(char: Char): Char {
    val code = char.code
    return when {
        char in 'a'..'z' || (code in LATIN_LOWER && code != DIVIDE) -> (code - CASE_GAP).toChar()
        char in 'A'..'Z' || (code in LATIN_UPPER && code != TIMES) -> (code + CASE_GAP).toChar()
        else -> char
    }
}

/** The characters one step of a pattern accepts. */
internal class RegexCharSet(
    private val ranges: List<CharRange>,
    private val sets: List<RegexCharSet> = emptyList(),
    private val negated: Boolean = false,
) {
    fun inverted() = RegexCharSet(ranges, sets, !negated)

    fun matches(
        char: Char,
        ignoreCase: Boolean,
    ): Boolean {
        val found = contains(char) || (ignoreCase && contains(otherCase(char)))
        return found != negated
    }

    private fun contains(char: Char): Boolean = ranges.any { char in it } || sets.any { it.matches(char, false) }

    companion object {
        private val NEWLINES = listOf('\n'..'\n', '\r'..'\r', '\u2028'..'\u2029')

        val ANY = RegexCharSet(emptyList(), negated = true)
        val DOT = RegexCharSet(NEWLINES, negated = true)
        val LINE_END = RegexCharSet(NEWLINES)
        val DIGIT = RegexCharSet(listOf('0'..'9'))
        val WORD = RegexCharSet(listOf('a'..'z', 'A'..'Z', '0'..'9', '_'..'_'))
        val SPACE =
            RegexCharSet(
                listOf(
                    '\t'..'\r',
                    ' '..' ',
                    '\u00A0'..'\u00A0',
                    '\u1680'..'\u1680',
                    '\u2000'..'\u200A',
                    '\u2028'..'\u2029',
                    '\u202F'..'\u202F',
                    '\u205F'..'\u205F',
                    '\u3000'..'\u3000',
                    '\uFEFF'..'\uFEFF',
                ),
            )

        fun sameLetter(
            a: Char,
            b: Char,
        ): Boolean = a == b || otherCase(a) == b
    }
}
