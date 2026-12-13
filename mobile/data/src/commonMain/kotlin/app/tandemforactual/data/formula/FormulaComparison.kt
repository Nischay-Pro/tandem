package app.tandemforactual.data.formula

/** How Actual's spreadsheet engine orders values for its comparison operators and compares text. */
internal object FormulaComparison {
    private const val LAST_TYPE_ORDER = 3
    private val DIACRITICS = buildDiacritics()

    /** Below zero, equal or above zero, ordering values as the engine's comparison operators do. */
    fun compare(
        left: FormulaValue,
        right: FormulaValue,
    ): Int {
        if (left is FormulaValue.Text || right is FormulaValue.Text) {
            val l = dateOrSelf(left)
            val r = dateOrSelf(right)
            if (l is FormulaValue.Number && r is FormulaValue.Number) return floatCompare(l.value, r.value)
        }
        val l = if (left is FormulaValue.Empty) emptyLike(right) else left
        val r = if (right is FormulaValue.Empty) emptyLike(left) else right
        return when {
            l is FormulaValue.Text && r is FormulaValue.Text -> collationKey(l.value).compareTo(collationKey(r.value)).coerceIn(-1, 1)
            l is FormulaValue.Bool && r is FormulaValue.Bool -> l.value.compareTo(r.value)
            l is FormulaValue.Number && r is FormulaValue.Number -> floatCompare(l.value, r.value)
            else -> typeOrder(l).compareTo(typeOrder(r))
        }
    }

    /** Lower case without accents, so text compares the way the engine's base-sensitivity collator compares it. */
    fun collationKey(text: String): String =
        buildString {
            text.lowercase().forEach { char -> append(DIACRITICS[char] ?: char.toString()) }
        }

    private fun floatCompare(
        left: Double,
        right: Double,
    ): Int {
        val mod = 1 + FormulaArithmetic.EPSILON
        return when {
            right >= 0 && left * mod >= right && left <= right * mod -> 0
            right <= 0 && left * mod <= right && left >= right * mod -> 0
            left > right -> 1
            else -> -1
        }
    }

    private fun emptyLike(other: FormulaValue): FormulaValue =
        when (other) {
            is FormulaValue.Text -> FormulaValue.Text("")
            is FormulaValue.Number -> FormulaValue.Number(0.0)
            is FormulaValue.Bool -> FormulaValue.Bool(false)
            else -> FormulaValue.Empty
        }

    private fun typeOrder(value: FormulaValue): Int =
        when (value) {
            is FormulaValue.Empty -> 0
            is FormulaValue.Number -> 1
            is FormulaValue.Text -> 2
            else -> LAST_TYPE_ORDER
        }

    private fun dateOrSelf(value: FormulaValue): FormulaValue =
        if (value is FormulaValue.Text) FormulaCoercion.dateNumber(value.value.trim())?.let(FormulaValue::Number) ?: value else value

    private fun buildDiacritics(): Map<Char, String> {
        val groups =
            mapOf(
                "a" to "àáâãäåāăą",
                "c" to "çćĉċč",
                "d" to "ď",
                "e" to "èéêëēĕėęě",
                "g" to "ĝğġģ",
                "h" to "ĥ",
                "i" to "ìíîïĩīĭį",
                "j" to "ĵ",
                "k" to "ķ",
                "l" to "ĺļľł",
                "n" to "ñńņň",
                "o" to "òóôõöōŏőø",
                "r" to "ŕŗř",
                "s" to "śŝşš",
                "t" to "ţť",
                "u" to "ùúûüũūŭůűų",
                "w" to "ŵ",
                "y" to "ýÿŷ",
                "z" to "źżž",
                "ss" to "ß",
                "oe" to "œ",
            )
        return groups.flatMap { (plain, accented) -> accented.map { it to plain } }.toMap()
    }
}
