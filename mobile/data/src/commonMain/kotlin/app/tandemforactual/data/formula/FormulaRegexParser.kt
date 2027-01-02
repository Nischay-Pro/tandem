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
private const val DECIMAL_RADIX = 10
private const val HEX_RADIX = 16
private const val HEX_BYTE_DIGITS = 2
private const val HEX_CHAR_DIGITS = 4
private const val SYNTAX = "^$\\.*+?()[]{}|/-"
private val QUANTIFIER = Regex("""\{([0-9]{1,6})(,([0-9]{0,6}))?\}""")
private val GROUP_NAME = Regex("""<([A-Za-z_$][A-Za-z0-9_$]*)>""")

/**
 * Reads a pattern as JavaScript does without its `u` flag. The parts browsers accept for old pages' sake, such as a lone
 * brace or an unknown escape, are left unsupported.
 */
internal class RegexParser(
    text: String,
    ignoreCase: Boolean,
    dotAll: Boolean,
) {
    private val state = RegexParserState(text, ignoreCase, dotAll)
    private val characterClasses = RegexCharacterClassParser(state)
    private val escapes = RegexEscapeParser(state, characterClasses)
    private val groups = RegexGroupParser(state, ::alternatives)

    fun parse(): RegexPattern {
        if (state.text.length > MAX_PATTERN) state.unsupported()
        val alternatives = alternatives()
        if (state.pos < state.text.length) state.invalid()
        // A number past the last group is an octal escape in JavaScript, and `\k` without named groups is a letter.
        if (state.references.any { it > state.groups } || (state.namedReference && state.names.isEmpty())) state.unsupported()
        return RegexPattern(alternatives, state.groups, state.names)
    }

    private fun alternatives(): List<List<RegexNode>> {
        if (++state.depth > MAX_NESTING) state.unsupported()
        val found = mutableListOf(sequence())
        while (state.take('|')) found += sequence()
        state.depth--
        return found
    }

    private fun sequence(): List<RegexNode> {
        val nodes = mutableListOf<RegexNode>()
        while (state.pos < state.text.length && state.text[state.pos] != '|' && state.text[state.pos] != ')') {
            nodes += quantified(atom())
        }
        return nodes
    }

    private fun atom(): RegexNode =
        when (val char = state.text[state.pos++]) {
            '^' -> RegexNode.Assert(RegexAssert.START)
            '$' -> RegexNode.Assert(RegexAssert.END)
            '.' -> RegexNode.Chars(if (state.dotAll) RegexCharSet.ANY else RegexCharSet.DOT)
            '(' -> groups.group()
            '[' -> RegexNode.Chars(characterClasses.characterClass())
            '\\' -> escapes.escape()
            '*', '+', '?' -> state.invalid()
            '{', '}' -> state.unsupported()
            else -> characterClasses.literal(char)
        }

    private fun quantified(node: RegexNode): RegexNode {
        val (min, max) = quantifier() ?: return node
        if (node is RegexNode.Assert) state.invalid()
        if (node is RegexNode.Look) state.unsupported()
        val greedy = !state.take('?')
        if (state.pos < state.text.length && state.text[state.pos] in "*+?") state.invalid()
        if (state.pos < state.text.length && state.text[state.pos] == '{') state.unsupported()
        return RegexNode.Repeat(node, min, max, greedy)
    }

    private fun quantifier(): Pair<Int, Int?>? =
        when {
            state.take('*') -> 0 to null
            state.take('+') -> 1 to null
            state.take('?') -> 0 to 1
            state.pos < state.text.length && state.text[state.pos] == '{' -> counted()
            else -> null
        }

    private fun counted(): Pair<Int, Int?> {
        val match = QUANTIFIER.matchAt(state.text, state.pos) ?: state.unsupported()
        state.pos += match.value.length
        val min = match.groupValues[1].toInt()
        val max =
            when {
                match.groupValues[2].isEmpty() -> min
                else -> match.groupValues[3].toIntOrNull()
            }
        if (max != null && max < min) state.invalid()
        if (min > MAX_REPEAT || (max ?: 0) > MAX_REPEAT) state.unsupported()
        return min to max
    }
}

private class RegexParserState(
    val text: String,
    val ignoreCase: Boolean,
    val dotAll: Boolean,
) {
    var pos = 0
    var depth = 0
    var groups = 0
    val names = mutableMapOf<String, Int>()
    val references = mutableListOf<Int>()
    var namedReference = false

    fun take(char: Char): Boolean {
        val found = pos < text.length && text[pos] == char
        if (found) pos++
        return found
    }

    fun invalid(): Nothing = throw RegexInvalidException()

    fun unsupported(): Nothing = throw RegexUnsupportedException()

    fun characterEscape(): Char {
        val char = text[pos++]
        return when (char) {
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'f' -> '\u000C'
            'v' -> '\u000B'
            '0' -> if (pos < text.length && text[pos] in '0'..'9') unsupported() else '\u0000'
            'x' -> hex(HEX_BYTE_DIGITS)
            'u' -> hex(HEX_CHAR_DIGITS)
            else -> if (char in SYNTAX) char else unsupported()
        }
    }

    private fun hex(length: Int): Char {
        val digits = text.substring(pos, minOf(pos + length, text.length))
        if (digits.length < length || digits.any { it.digitToIntOrNull(HEX_RADIX) == null }) unsupported()
        pos += length
        return digits.toInt(HEX_RADIX).toChar()
    }
}

private class RegexGroupParser(
    private val state: RegexParserState,
    private val alternatives: () -> List<List<RegexNode>>,
) {
    fun group(): RegexNode {
        if (!state.take('?')) return closed(++state.groups) { RegexNode.Group(it, alternatives()) }
        return when {
            state.take(':') -> closed(null) { RegexNode.Group(it, alternatives()) }
            state.take('=') -> closed(null) { RegexNode.Look(false, alternatives()) }
            state.take('!') -> closed(null) { RegexNode.Look(true, alternatives()) }
            else -> named()
        }
    }

    private fun named(): RegexNode {
        val match = GROUP_NAME.matchAt(state.text, state.pos) ?: state.unsupported()
        state.pos += match.value.length
        val index = ++state.groups
        if (state.names.put(match.groupValues[1], index) != null) state.unsupported()
        return closed(index) { RegexNode.Group(it, alternatives()) }
    }

    private fun <T : Int?> closed(
        index: T,
        body: (T) -> RegexNode,
    ): RegexNode = body(index).also { if (!state.take(')')) state.invalid() }
}

private class RegexEscapeParser(
    private val state: RegexParserState,
    private val characterClasses: RegexCharacterClassParser,
) {
    fun escape(): RegexNode {
        if (state.pos >= state.text.length) state.invalid()
        val char = state.text[state.pos]
        return when {
            char == 'b' || char == 'B' -> {
                state.pos++
                RegexNode.Assert(if (char == 'b') RegexAssert.BOUNDARY else RegexAssert.NOT_BOUNDARY)
            }

            char in '1'..'9' -> {
                numberedReference()
            }

            char == 'k' -> {
                namedBackReference()
            }

            else -> {
                characterClasses.classEscape()?.let { RegexNode.Chars(it) }
                    ?: characterClasses.literal(state.characterEscape())
            }
        }
    }

    private fun numberedReference(): RegexNode {
        var number = 0
        while (state.pos < state.text.length && state.text[state.pos] in '0'..'9') {
            number = number * DECIMAL_RADIX + (state.text[state.pos++] - '0')
            if (number > MAX_REPEAT) state.unsupported()
        }
        state.references += number
        return RegexNode.Backref(number)
    }

    private fun namedBackReference(): RegexNode {
        state.pos++
        val match = GROUP_NAME.matchAt(state.text, state.pos) ?: state.unsupported()
        state.pos += match.value.length
        state.namedReference = true
        // A reference may come before its group; that is rare enough to leave out.
        return RegexNode.Backref(state.names[match.groupValues[1]] ?: state.unsupported())
    }
}

private class RegexCharacterClassParser(
    private val state: RegexParserState,
) {
    fun classEscape(): RegexCharSet? {
        val set =
            when (state.text[state.pos]) {
                'd' -> RegexCharSet.DIGIT
                'D' -> RegexCharSet.DIGIT.inverted()
                'w' -> RegexCharSet.WORD
                'W' -> RegexCharSet.WORD.inverted()
                's' -> RegexCharSet.SPACE
                'S' -> RegexCharSet.SPACE.inverted()
                else -> return null
            }
        state.pos++
        return set
    }

    fun literal(char: Char): RegexNode = RegexNode.Chars(RegexCharSet(listOf(checked(char..char))))

    fun characterClass(): RegexCharSet {
        val negated = state.take('^')
        val ranges = mutableListOf<CharRange>()
        val sets = mutableListOf<RegexCharSet>()
        while (!state.take(']')) {
            if (state.pos >= state.text.length) state.invalid()
            val first = classAtom(sets)
            if (state.pos + 1 >= state.text.length || state.text[state.pos] != '-' || state.text[state.pos + 1] == ']') {
                if (first != null) ranges += checked(first..first)
                continue
            }
            state.pos++
            val last = classAtom(sets)
            if (first == null || last == null) state.unsupported()
            if (last < first) state.invalid()
            ranges += checked(first..last)
        }
        return RegexCharSet(ranges, sets, negated)
    }

    private fun classAtom(sets: MutableList<RegexCharSet>): Char? {
        val char = state.text[state.pos++]
        if (char != '\\') return char
        if (state.pos >= state.text.length) state.invalid()
        classEscape()?.let {
            sets += it
            return null
        }
        return if (state.take('b')) '\b' else state.characterEscape()
    }

    private fun checked(range: CharRange): CharRange {
        if (state.ignoreCase && range.last.code >= ASCII && !foldsAlike(range)) state.unsupported()
        return range
    }
}
