package app.tandemforactual.data.formula

private const val FLAGS = "dgimsuvy"

/** The longest text a replacement may grow to. */
private const val MAX_REPLACED = 10_000

/** One call's pattern with its flags, matched as JavaScript matches it. */
internal class FormulaRegex(
    private val text: String,
    pattern: String,
    flags: String,
) {
    private val global: Boolean
    private val sticky: Boolean
    private val program: RegexProgram
    private val names: Map<String, Int>
    private val matcher: RegexMatcher

    init {
        if (flags.any { it !in FLAGS } || flags.toSet().size != flags.length) {
            throw RegexInvalidException()
        }
        if ('u' in flags && 'v' in flags) {
            throw RegexInvalidException()
        }
        // The unicode modes read patterns differently.
        if ('u' in flags || 'v' in flags) throw RegexUnsupportedException()
        global = 'g' in flags
        sticky = 'y' in flags
        val ignoreCase = 'i' in flags
        val parsed = RegexParser(pattern, ignoreCase, dotAll = 's' in flags).parse()
        names = parsed.names
        program = RegexProgram.of(parsed)
        matcher = RegexMatcher(program, text, ignoreCase, multiline = 'm' in flags)
    }

    private fun search(from: Int): IntArray? {
        val last = if (sticky) from else text.length
        return (from..minOf(last, text.length)).firstNotNullOfOrNull(matcher::matchAt)
    }

    private fun matches(): List<IntArray> {
        if (!global) return listOfNotNull(search(0))
        val found = mutableListOf<IntArray>()
        var from = 0
        while (from <= text.length) {
            val match = search(from) ?: break
            found += match
            from = if (match[1] == match[0]) match[1] + 1 else match[1]
        }
        return found
    }

    private fun group(
        match: IntArray,
        index: Int,
    ): String {
        val from = match[2 * index]
        val to = match[2 * index + 1]
        return if (from < 0 || to < 0) "" else text.substring(from, to)
    }

    fun test(): Boolean = search(0) != null

    /** Each match's groups, or the whole match when the pattern has none, one match after another. */
    fun extract(): List<String> {
        val groups = if (program.groups == 0) 0..0 else 1..program.groups
        return matches().flatMap { match -> groups.map { group(match, it) } }
    }

    fun replace(replacement: String): String {
        val result = StringBuilder()
        var copied = 0
        for (match in matches()) {
            result.append(text, copied, match[0])
            expand(replacement, match, result)
            copied = match[1]
            if (result.length > MAX_REPLACED) throw RegexUnsupportedException()
        }
        return result.append(text, copied, text.length).toString()
    }

    private fun expand(
        replacement: String,
        match: IntArray,
        into: StringBuilder,
    ) {
        var at = 0
        while (at < replacement.length) {
            val used = if (replacement[at] == '$') substitute(replacement, at + 1, match, into) else 0
            if (used == 0) into.append(replacement[at])
            at += used + 1
            if (into.length > MAX_REPLACED) throw RegexUnsupportedException()
        }
    }

    /** Writes what the `$` before [at] stands for and returns how many characters after it that took. */
    private fun substitute(
        replacement: String,
        at: Int,
        match: IntArray,
        into: StringBuilder,
    ): Int =
        when (replacement.getOrNull(at)) {
            '$' -> 1.also { into.append('$') }
            '&' -> 1.also { into.append(group(match, 0)) }
            '`' -> 1.also { into.append(text, 0, match[0]) }
            '\'' -> 1.also { into.append(text, match[1], text.length) }
            '<' -> named(replacement, at + 1, match, into)
            else -> numbered(replacement, at, match, into)
        }

    private fun named(
        replacement: String,
        at: Int,
        match: IntArray,
        into: StringBuilder,
    ): Int {
        val end = replacement.indexOf('>', at)
        if (names.isEmpty() || end < 0) return 0
        names[replacement.substring(at, end)]?.let { into.append(group(match, it)) }
        return end - at + 2
    }

    /** `$12` is group 12 when there is one, and else group 1 followed by a 2. */
    private fun numbered(
        replacement: String,
        at: Int,
        match: IntArray,
        into: StringBuilder,
    ): Int {
        val first = replacement.getOrNull(at)?.takeIf { it in '0'..'9' }?.digitToInt() ?: return 0
        val second = replacement.getOrNull(at + 1)?.takeIf { it in '0'..'9' }?.digitToInt()
        val both = second?.let { first * 10 + it }
        val (index, used) = if (both != null && both in 1..program.groups) both to 2 else first to 1
        if (index !in 1..program.groups) return 0
        into.append(group(match, index))
        return used
    }
}

/** Actual 27.1's REGEXEXTRACT, REGEXMATCH and REGEXREPLACE. */
internal object FormulaRegexFunctions {
    const val EXTRACT = "REGEXEXTRACT"

    val ALL: Map<String, FormulaFunction> =
        mapOf(
            EXTRACT to
                calculated(EXTRACT, 2, 3) { args ->
                    val found = FormulaRegex(args[0], args[1], args.getOrElse(2) { "" }).extract()
                    if (found.size > 1) FormulaValue.Matches(found) else FormulaValue.Text(found.singleOrNull().orEmpty())
                },
            "REGEXMATCH" to
                calculated("REGEXMATCH", 2, 3) { args ->
                    FormulaValue.Bool(FormulaRegex(args[0], args[1], args.getOrElse(2) { "" }).test())
                },
            "REGEXREPLACE" to
                calculated("REGEXREPLACE", 2, 4) { args ->
                    val regex = FormulaRegex(args[0], args[1], args.getOrElse(3) { "g" })
                    FormulaValue.Text(regex.replace(args.getOrElse(2) { "" }))
                },
        )

    private fun calculated(
        name: String,
        min: Int,
        max: Int,
        body: (List<String>) -> FormulaValue,
    ) = FormulaFunction(min, max) { args ->
        val texts = args.map(FormulaCoercion::text)
        texts.firstOrNull { it !is FormulaValue.Text } ?: try {
            body(texts.map { (it as FormulaValue.Text).value })
        } catch (_: RegexInvalidException) {
            FormulaValue.Error(FormulaErrorType.VALUE)
        } catch (_: RegexUnsupportedException) {
            throw UnsupportedFormulaException(name)
        }
    }
}
