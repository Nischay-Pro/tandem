package app.tandemforactual.data.formula

/** A parsed formula, shaped like the syntax tree Actual's spreadsheet engine builds. */
internal sealed interface FormulaNode {
    data class Literal(
        val value: FormulaValue,
    ) : FormulaNode

    data class Name(
        val name: String,
    ) : FormulaNode

    data object CellReference : FormulaNode

    data class Call(
        val name: String,
        val args: List<FormulaNode>,
    ) : FormulaNode

    data class Unary(
        val op: Char,
        val operand: FormulaNode,
    ) : FormulaNode

    data class Binary(
        val op: String,
        val left: FormulaNode,
        val right: FormulaNode,
    ) : FormulaNode

    data object EmptyArgument : FormulaNode
}

internal class FormulaSyntaxException : IllegalArgumentException("Formula can't be parsed")

/** Reads `=…` text the way Actual's spreadsheet engine does; anything it can't read throws [FormulaSyntaxException]. */
internal class FormulaParser private constructor(
    text: String,
) {
    private val scanner = FormulaScanner(text)
    private var depth = 0

    private fun parseAll(): FormulaNode {
        val node = comparison()
        if (!scanner.atEnd()) syntaxError()
        return node
    }

    private fun comparison(): FormulaNode = nested { operators(0) }

    /** Operators at [level] of [PRECEDENCE] or tighter, grouped left to right. */
    private fun operators(level: Int): FormulaNode {
        if (level == PRECEDENCE.size) return unary()
        var left = operators(level + 1)
        while (true) {
            val op = PRECEDENCE[level].firstOrNull { scanner.consume(it) } ?: return left
            left = FormulaNode.Binary(op, left, operators(level + 1))
        }
    }

    private fun unary(): FormulaNode {
        if (scanner.consume("-")) return FormulaNode.Unary('-', nested(::unary))
        if (scanner.consume("+")) return FormulaNode.Unary('+', nested(::unary))
        val atom = atom()
        return if (scanner.consume("%")) FormulaNode.Unary('%', atom) else atom
    }

    private fun atom(): FormulaNode {
        scanner.skipSpace()
        if (scanner.consume("(")) return comparison().also { scanner.expect(")") }
        return literal() ?: word(scanner.take(WORD) ?: syntaxError())
    }

    private fun literal(): FormulaNode? =
        scanner.take(NUMBER)?.let { FormulaNode.Literal(FormulaValue.Number(it.toDouble())) }
            ?: scanner.take(STRING)?.let { FormulaNode.Literal(FormulaValue.Text(it.substring(1, it.length - 1))) }

    private fun word(word: String): FormulaNode =
        when {
            scanner.takeAdjacent('(') -> FormulaNode.Call(word.uppercase(), arguments())
            CELL.matches(word) -> FormulaNode.CellReference
            else -> FormulaNode.Name(word)
        }

    private fun arguments(): List<FormulaNode> {
        val args = mutableListOf<FormulaNode>()
        do {
            scanner.skipSpace()
            args += if (scanner.next() == ',' || scanner.next() == ')') FormulaNode.EmptyArgument else comparison()
        } while (scanner.consume(","))
        scanner.expect(")")
        return if (args == listOf(FormulaNode.EmptyArgument)) emptyList() else args
    }

    private fun nested(parse: () -> FormulaNode): FormulaNode {
        if (++depth > MAX_FORMULA_DEPTH) syntaxError()
        return parse().also { depth-- }
    }

    companion object {
        /** The tree for [formula], which starts with `=`. */
        fun parse(formula: String): FormulaNode = FormulaParser(formula).parseAll()
    }
}

/** The position in a formula's text, past the leading `=`, and the tokens read there. */
private class FormulaScanner(
    private val text: String,
) {
    private var pos = 1

    fun next(): Char? = text.getOrNull(pos)

    /** Whether only space is left. */
    fun atEnd(): Boolean {
        skipSpace()
        return pos >= text.length
    }

    fun consume(token: String): Boolean {
        skipSpace()
        val found = text.startsWith(token, pos)
        if (found) pos += token.length
        return found
    }

    fun expect(token: String) {
        if (!consume(token)) syntaxError()
    }

    /** Reads [char] only when it comes straight after the last token, with no space between. */
    fun takeAdjacent(char: Char): Boolean {
        val found = next() == char
        if (found) pos++
        return found
    }

    /** The text [pattern] matches right here, read past; null when it doesn't match. */
    fun take(pattern: Regex): String? = pattern.matchAt(text, pos)?.value?.also { pos += it.length }

    fun skipSpace() {
        while (pos < text.length && text[pos] in " \t\n\r") pos++
    }
}

private fun syntaxError(): Nothing = throw FormulaSyntaxException()

/** Binary operators from the loosest to the tightest binding. */
private val PRECEDENCE =
    listOf(
        listOf("<>", ">=", "<=", "=", ">", "<"),
        listOf("&"),
        listOf("+", "-"),
        listOf("*", "/"),
        listOf("^"),
    )

/** How deeply a formula may nest, so a hostile synced card can't overflow the stack. */
internal const val MAX_FORMULA_DEPTH = 64

private val NUMBER = Regex("""(\.\d+|\d+(\.\d*)?)([eE][+-]?\d+)?""")

private val STRING = Regex(""""([^"\\]*(\\.[^"\\]*)*)"""")

private val WORD = Regex("""\$?[A-Za-z\u00C0-\u02AF_][A-Za-z\u00C0-\u02AF0-9_.$]*""")

private val CELL = Regex("""\$?[A-Za-z]+\$?[0-9]+""")
