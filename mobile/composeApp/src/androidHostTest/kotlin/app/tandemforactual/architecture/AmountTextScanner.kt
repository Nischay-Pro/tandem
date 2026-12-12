package app.tandemforactual.architecture

/** Finds `Text` and `BasicText` calls that draw a formatted money amount without tabular figures. */
internal object AmountTextScanner {
    private val formatters =
        listOf(
            "formatCurrency",
            "maskedCurrency",
            "maskedSignedCurrency",
            "formatSignedCurrency",
            "formatAmount",
            "formatReportCurrency",
            "formatCompactReportCurrency",
            "formatAccountMoney",
            "maskedAccountMoney",
            "formatConverted",
            "formatForeignAmount",
            "formatBudgetCurrency",
            "platformFormatCurrency",
            "platformFormatReportCurrency",
            "maskAmount",
            "approximateInBudgetCurrency",
            "amountLabel",
            "money",
            "formatMoney",
            "planMoney",
            "planMoneyExact",
            "formatCurrencyRange",
            "changeSentence",
            "netWorthChangeText",
            "conflictActualAmountText",
            "reportAxisValue",
        )

    private val styleMarkers = listOf("tabularTextStyle", "withTabularFigures()", "TABULAR_NUMERALS")
    private val textCall = Regex("""(?<![\w.])(?:Text|BasicText)\(""")
    private val namedArgument = Regex("""^[A-Za-z_]\w*\s*=(?!=)""")
    private val textArgument = Regex("""^text\s*=(?!=)\s*""")
    private val declaration =
        Regex("""\b(val|var|fun)\s+(?:[A-Za-z_]\w*\.)?([A-Za-z_]\w*)\s*(?:\([^)]*\))?\s*(?::[^=\n]+)?=(?!=)""")
    private val moneyName =
        Regex("""^(?:[A-Za-z_]\w*\??\.)*[A-Za-z_]*(?:[Aa]mount|[Tt]otal|[Bb]alance|[Mm]oney|[Aa]llowance)(?:Text|Label)?$""")
    private val continuedEndings = listOf("=", "->", "?:", "+", "{", "(")
    private val continuedStarts = listOf(".", "?.", "?:", "+", "else")

    private data class LocalName(
        val name: String,
        val isFunction: Boolean,
    )

    /** The lines of [source] holding a money `Text` call without the amount style. */
    fun violations(source: String): List<Int> {
        val code = withoutComments(source)
        val money = moneyReference(code)
        return textCall
            .findAll(code)
            .mapNotNull { call ->
                val open = call.range.last
                val arguments = code.substring(open + 1, skipBalanced(code, open) - 1)
                val text = textOf(splitArguments(arguments))
                val drawsMoney = text != null && (money.containsMatchIn(text) || moneyName.matches(text))
                code.lineAt(call.range.first).takeIf { drawsMoney && styleMarkers.none { it in arguments } }
            }.toList()
    }

    private fun String.lineAt(index: Int) = substring(0, index).count { it == '\n' } + 1

    private fun textOf(arguments: List<String>): String? =
        arguments.firstNotNullOfOrNull { argument ->
            textArgument.find(argument)?.let { argument.substring(it.range.last + 1) }
        } ?: arguments.firstOrNull { !namedArgument.containsMatchIn(it) }

    private fun callPattern(names: Collection<String>) = Regex("""(?<!\w)(${names.joinToString("|")})\(""")

    private fun moneyReference(code: String): Regex {
        val names = localMoneyNames(code)
        val values = names.filterNot { it.isFunction }.map { it.name }
        val calls = callPattern(formatters + names.filter { it.isFunction }.map { it.name }).pattern
        return if (values.isEmpty()) Regex(calls) else Regex("""$calls|(?<![\w.])(${values.joinToString("|")})(?!\w)""")
    }

    /** Values and one-line functions in [code] that hold or produce formatted money, followed through each other. */
    private fun localMoneyNames(code: String): Set<LocalName> {
        val declared =
            declaration
                .findAll(code)
                .map { match ->
                    val start = match.range.last + 1
                    LocalName(match.groupValues[2], match.groupValues[1] == "fun") to code.substring(start, statementEnd(code, start))
                }.toList()
        var names = emptySet<LocalName>()
        do {
            val known = names
            val calls = callPattern(formatters + known.map { it.name })
            names = known + declared.filter { (_, body) -> calls.containsMatchIn(body) }.map { it.first }
        } while (names != known)
        return names
    }

    private fun withoutComments(source: String): String {
        val code = StringBuilder(source.length)
        var index = 0
        while (index < source.length) {
            val comment = source.startsWith("//", index) || source.startsWith("/*", index)
            val next =
                when {
                    source.startsWith("//", index) -> source.indexOf('\n', index).let { if (it < 0) source.length else it }
                    source.startsWith("/*", index) -> source.indexOf("*/", index + 2).let { if (it < 0) source.length else it + 2 }
                    source[index] == '"' -> skipString(source, index)
                    source[index] == '\'' -> skipChar(source, index)
                    else -> index + 1
                }
            val piece = source.substring(index, next)
            code.append(if (comment) piece.replace(Regex("[^\n]"), " ") else piece)
            index = next
        }
        return code.toString()
    }

    private fun skipString(
        code: String,
        start: Int,
    ): Int {
        val raw = code.startsWith("\"\"\"", start)
        var index = start + if (raw) 3 else 1
        while (index < code.length) {
            index =
                when {
                    raw && code.startsWith("\"\"\"", index) -> return index + 3
                    !raw && code[index] == '\\' -> index + 2
                    !raw && code[index] == '"' -> return index + 1
                    code.startsWith("\${", index) -> skipBalanced(code, index + 1)
                    else -> index + 1
                }
        }
        return index
    }

    private fun skipChar(
        code: String,
        start: Int,
    ): Int {
        var index = start + 1
        while (index < code.length) {
            index =
                when (code[index]) {
                    '\\' -> index + 2
                    '\'' -> return index + 1
                    else -> index + 1
                }
        }
        return index
    }

    /** The index just past the bracket that closes the one at [open]. */
    private fun skipBalanced(
        code: String,
        open: Int,
    ): Int {
        var depth = 0
        var index = open
        while (index < code.length) {
            val char = code[index]
            if (char in "([{") depth++
            if (char in ")]}" && --depth == 0) return index + 1
            index =
                when (char) {
                    '"' -> skipString(code, index)
                    '\'' -> skipChar(code, index)
                    else -> index + 1
                }
        }
        return index
    }

    private fun splitArguments(body: String): List<String> {
        val arguments = mutableListOf<String>()
        var depth = 0
        var start = 0
        var index = 0
        while (index < body.length) {
            val char = body[index]
            if (char in "([{") depth++
            if (char in ")]}") depth--
            if (char == ',' && depth == 0) {
                arguments += body.substring(start, index).trim()
                start = index + 1
            }
            index =
                when (char) {
                    '"' -> skipString(body, index)
                    '\'' -> skipChar(body, index)
                    else -> index + 1
                }
        }
        body
            .substring(start)
            .trim()
            .takeIf { it.isNotEmpty() }
            ?.let { arguments += it }
        return arguments
    }

    /** Where the right-hand side of a declaration starting at [start] ends. */
    private fun statementEnd(
        code: String,
        start: Int,
    ): Int {
        var depth = 0
        var index = start
        while (index < code.length) {
            val char = code[index]
            if (char in ")]}" && depth == 0) return index
            if (char == '\n' && depth == 0 && endsStatement(code, start, index)) return index
            if (char in "([{") depth++
            if (char in ")]}") depth--
            index =
                when (char) {
                    '"' -> skipString(code, index)
                    '\'' -> skipChar(code, index)
                    else -> index + 1
                }
        }
        return index
    }

    private fun endsStatement(
        code: String,
        start: Int,
        newline: Int,
    ): Boolean {
        val before = code.substring(start, newline).trim()
        val next = (newline + 1 until code.length).firstOrNull { !code[it].isWhitespace() } ?: code.length
        return before.isNotEmpty() && continuedEndings.none { before.endsWith(it) } && continuedStarts.none { code.startsWith(it, next) }
    }
}
