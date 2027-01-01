package app.tandemforactual.data.formula

/** A regular expression JavaScript rejects, which Actual shows as a value error. */
internal class RegexInvalidException : IllegalArgumentException("Invalid regex")

/** A regular expression Tandem doesn't match itself, so it can't say what Actual would find. */
internal class RegexUnsupportedException : IllegalStateException("Tandem can't match this regex")

internal sealed interface RegexNode {
    class Chars(
        val set: RegexCharSet,
    ) : RegexNode

    class Group(
        val index: Int?,
        val alternatives: List<List<RegexNode>>,
    ) : RegexNode

    class Look(
        val negative: Boolean,
        val alternatives: List<List<RegexNode>>,
    ) : RegexNode

    class Backref(
        val index: Int,
    ) : RegexNode

    class Assert(
        val kind: RegexAssert,
    ) : RegexNode

    class Repeat(
        val node: RegexNode,
        val min: Int,
        val max: Int?,
        val greedy: Boolean,
    ) : RegexNode
}

internal enum class RegexAssert { START, END, BOUNDARY, NOT_BOUNDARY }

internal class RegexPattern(
    val alternatives: List<List<RegexNode>>,
    val groups: Int,
    val names: Map<String, Int>,
)

private const val MAX_PATTERN = 1000
private const val MAX_NESTING = 40
private const val MAX_REPEAT = 1000
private const val SYNTAX = "^$\\.*+?()[]{}|/-"
private val QUANTIFIER = Regex("""\{([0-9]{1,6})(,([0-9]{0,6}))?\}""")
private val GROUP_NAME = Regex("""<([A-Za-z_$][A-Za-z0-9_$]*)>""")

/**
 * Reads a pattern as JavaScript does without its `u` flag. The parts browsers accept for old pages' sake, such as a lone
 * brace or an unknown escape, are left unsupported.
 */
internal class RegexParser(
    private val text: String,
    private val ignoreCase: Boolean,
    private val dotAll: Boolean,
) {
    private var pos = 0
    private var depth = 0
    private var groups = 0
    private val names = mutableMapOf<String, Int>()
    private val references = mutableListOf<Int>()
    private var namedReference = false

    fun parse(): RegexPattern {
        if (text.length > MAX_PATTERN) unsupported()
        val alternatives = alternatives()
        if (pos < text.length) invalid()
        // A number past the last group is an octal escape in JavaScript, and `\k` without named groups is a letter.
        if (references.any { it > groups } || (namedReference && names.isEmpty())) unsupported()
        return RegexPattern(alternatives, groups, names)
    }

    private fun alternatives(): List<List<RegexNode>> {
        if (++depth > MAX_NESTING) unsupported()
        val found = mutableListOf(sequence())
        while (take('|')) found += sequence()
        depth--
        return found
    }

    private fun sequence(): List<RegexNode> {
        val nodes = mutableListOf<RegexNode>()
        while (pos < text.length && text[pos] != '|' && text[pos] != ')') nodes += quantified(atom())
        return nodes
    }

    private fun atom(): RegexNode =
        when (val char = text[pos++]) {
            '^' -> RegexNode.Assert(RegexAssert.START)
            '$' -> RegexNode.Assert(RegexAssert.END)
            '.' -> RegexNode.Chars(if (dotAll) RegexCharSet.ANY else RegexCharSet.DOT)
            '(' -> group()
            '[' -> RegexNode.Chars(characterClass())
            '\\' -> escape()
            '*', '+', '?' -> invalid()
            '{', '}' -> unsupported()
            else -> literal(char)
        }

    private fun quantified(node: RegexNode): RegexNode {
        val (min, max) = quantifier() ?: return node
        if (node is RegexNode.Assert) invalid()
        if (node is RegexNode.Look) unsupported()
        val greedy = !take('?')
        if (pos < text.length && text[pos] in "*+?") invalid()
        if (pos < text.length && text[pos] == '{') unsupported()
        return RegexNode.Repeat(node, min, max, greedy)
    }

    private fun quantifier(): Pair<Int, Int?>? =
        when {
            take('*') -> 0 to null
            take('+') -> 1 to null
            take('?') -> 0 to 1
            pos < text.length && text[pos] == '{' -> counted()
            else -> null
        }

    private fun counted(): Pair<Int, Int?> {
        val match = QUANTIFIER.matchAt(text, pos) ?: unsupported()
        pos += match.value.length
        val min = match.groupValues[1].toInt()
        val max =
            when {
                match.groupValues[2].isEmpty() -> min
                else -> match.groupValues[3].toIntOrNull()
            }
        if (max != null && max < min) invalid()
        if (min > MAX_REPEAT || (max ?: 0) > MAX_REPEAT) unsupported()
        return min to max
    }

    private fun group(): RegexNode {
        if (!take('?')) return closed(++groups) { RegexNode.Group(it, alternatives()) }
        return when {
            take(':') -> closed(null) { RegexNode.Group(null, alternatives()) }
            take('=') -> closed(null) { RegexNode.Look(false, alternatives()) }
            take('!') -> closed(null) { RegexNode.Look(true, alternatives()) }
            else -> named()
        }
    }

    private fun named(): RegexNode {
        val match = GROUP_NAME.matchAt(text, pos) ?: unsupported()
        pos += match.value.length
        val index = ++groups
        if (names.put(match.groupValues[1], index) != null) unsupported()
        return closed(index) { RegexNode.Group(it, alternatives()) }
    }

    private fun <T : Int?> closed(
        index: T,
        body: (T) -> RegexNode,
    ): RegexNode = body(index).also { if (!take(')')) invalid() }

    private fun escape(): RegexNode {
        if (pos >= text.length) invalid()
        val char = text[pos]
        return when {
            char == 'b' || char == 'B' -> {
                pos++
                RegexNode.Assert(if (char == 'b') RegexAssert.BOUNDARY else RegexAssert.NOT_BOUNDARY)
            }

            char in '1'..'9' -> {
                numberedReference()
            }

            char == 'k' -> {
                namedBackReference()
            }

            else -> {
                classEscape()?.let { RegexNode.Chars(it) } ?: literal(characterEscape())
            }
        }
    }

    private fun numberedReference(): RegexNode {
        var number = 0
        while (pos < text.length && text[pos] in '0'..'9') {
            number = number * 10 + (text[pos++] - '0')
            if (number > MAX_REPEAT) unsupported()
        }
        references += number
        return RegexNode.Backref(number)
    }

    private fun namedBackReference(): RegexNode {
        pos++
        val match = GROUP_NAME.matchAt(text, pos) ?: unsupported()
        pos += match.value.length
        namedReference = true
        // A reference may come before its group; that is rare enough to leave out.
        return RegexNode.Backref(names[match.groupValues[1]] ?: unsupported())
    }

    private fun classEscape(): RegexCharSet? {
        val set =
            when (text[pos]) {
                'd' -> RegexCharSet.DIGIT
                'D' -> RegexCharSet.DIGIT.inverted()
                'w' -> RegexCharSet.WORD
                'W' -> RegexCharSet.WORD.inverted()
                's' -> RegexCharSet.SPACE
                'S' -> RegexCharSet.SPACE.inverted()
                else -> return null
            }
        pos++
        return set
    }

    private fun characterEscape(): Char {
        val char = text[pos++]
        return when (char) {
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'f' -> '\u000C'
            'v' -> '\u000B'
            '0' -> if (pos < text.length && text[pos] in '0'..'9') unsupported() else '\u0000'
            'x' -> hex(2)
            'u' -> hex(4)
            else -> if (char in SYNTAX) char else unsupported()
        }
    }

    private fun hex(length: Int): Char {
        val digits = text.substring(pos, minOf(pos + length, text.length))
        if (digits.length < length || digits.any { it.digitToIntOrNull(16) == null }) unsupported()
        pos += length
        return digits.toInt(16).toChar()
    }

    private fun literal(char: Char): RegexNode = RegexNode.Chars(RegexCharSet(listOf(checked(char..char))))

    private fun characterClass(): RegexCharSet {
        val negated = take('^')
        val ranges = mutableListOf<CharRange>()
        val sets = mutableListOf<RegexCharSet>()
        while (!take(']')) {
            if (pos >= text.length) invalid()
            val first = classAtom(sets)
            if (pos + 1 >= text.length || text[pos] != '-' || text[pos + 1] == ']') {
                if (first != null) ranges += checked(first..first)
                continue
            }
            pos++
            val last = classAtom(sets)
            if (first == null || last == null) unsupported()
            if (last < first) invalid()
            ranges += checked(first..last)
        }
        return RegexCharSet(ranges, sets, negated)
    }

    /** The next character of a class, or null when it was a set such as `\d`, added to [sets]. */
    private fun classAtom(sets: MutableList<RegexCharSet>): Char? {
        val char = text[pos++]
        if (char != '\\') return char
        if (pos >= text.length) invalid()
        classEscape()?.let {
            sets += it
            return null
        }
        return if (take('b')) '\b' else characterEscape()
    }

    /** Ignoring case, only characters whose pairs every platform agrees on are matched. */
    private fun checked(range: CharRange): CharRange {
        if (ignoreCase && range.last.code >= ASCII && !foldsAlike(range)) unsupported()
        return range
    }

    private fun take(char: Char): Boolean {
        val found = pos < text.length && text[pos] == char
        if (found) pos++
        return found
    }

    private fun invalid(): Nothing = throw RegexInvalidException()

    private fun unsupported(): Nothing = throw RegexUnsupportedException()
}
