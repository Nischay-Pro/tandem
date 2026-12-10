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
    private val text: String,
) {
    private var pos = 1
    private var depth = 0

    private fun parseAll(): FormulaNode {
        val node = comparison()
        skipSpace()
        if (pos < text.length) fail()
        return node
    }

    private fun comparison(): FormulaNode =
        nested {
            var left = concatenation()
            while (true) {
                val op = PARSER_COMPARISONS.firstOrNull { consume(it) } ?: break
                left = FormulaNode.Binary(op, left, concatenation())
            }
            left
        }

    private fun concatenation(): FormulaNode {
        var left = addition()
        while (consume("&")) left = FormulaNode.Binary("&", left, addition())
        return left
    }

    private fun addition(): FormulaNode {
        var left = multiplication()
        while (true) {
            val op = listOf("+", "-").firstOrNull { consume(it) } ?: return left
            left = FormulaNode.Binary(op, left, multiplication())
        }
    }

    private fun multiplication(): FormulaNode {
        var left = power()
        while (true) {
            val op = listOf("*", "/").firstOrNull { consume(it) } ?: return left
            left = FormulaNode.Binary(op, left, power())
        }
    }

    private fun power(): FormulaNode {
        var left = unary()
        while (consume("^")) left = FormulaNode.Binary("^", left, unary())
        return left
    }

    private fun unary(): FormulaNode {
        if (consume("-")) return FormulaNode.Unary('-', nested(::unary))
        if (consume("+")) return FormulaNode.Unary('+', nested(::unary))
        val atom = atom()
        return if (consume("%")) FormulaNode.Unary('%', atom) else atom
    }

    private fun atom(): FormulaNode {
        skipSpace()
        if (consume("(")) return comparison().also { expect(")") }
        NUMBER.matchAt(text, pos)?.let {
            pos += it.value.length
            return FormulaNode.Literal(FormulaValue.Number(it.value.toDouble()))
        }
        STRING.matchAt(text, pos)?.let {
            pos += it.value.length
            return FormulaNode.Literal(FormulaValue.Text(it.value.substring(1, it.value.length - 1)))
        }
        val word = WORD.matchAt(text, pos) ?: fail()
        pos += word.value.length
        if (text.getOrNull(pos) == '(') {
            pos++
            return FormulaNode.Call(word.value.uppercase(), arguments())
        }
        return if (CELL.matches(word.value)) FormulaNode.CellReference else FormulaNode.Name(word.value)
    }

    private fun arguments(): List<FormulaNode> {
        val args = mutableListOf<FormulaNode>()
        while (true) {
            skipSpace()
            args += if (text.getOrNull(pos) == ',' || text.getOrNull(pos) == ')') FormulaNode.EmptyArgument else comparison()
            if (!consume(",")) break
        }
        expect(")")
        return if (args == listOf(FormulaNode.EmptyArgument)) emptyList() else args
    }

    private fun nested(parse: () -> FormulaNode): FormulaNode {
        if (++depth > MAX_FORMULA_DEPTH) fail()
        return parse().also { depth-- }
    }

    private fun consume(token: String): Boolean {
        skipSpace()
        if (!text.startsWith(token, pos)) return false
        pos += token.length
        return true
    }

    private fun expect(token: String) {
        if (!consume(token)) fail()
    }

    private fun skipSpace() {
        while (pos < text.length && text[pos] in " \t\n\r") pos++
    }

    private fun fail(): Nothing = throw FormulaSyntaxException()

    companion object {
        /** The tree for [formula], which starts with `=`. */
        fun parse(formula: String): FormulaNode = FormulaParser(formula).parseAll()
    }
}

/** How deeply a formula may nest, so a hostile synced card can't overflow the stack. */
internal const val MAX_FORMULA_DEPTH = 64

private val PARSER_COMPARISONS = listOf("<>", ">=", "<=", "=", ">", "<")

private val NUMBER = Regex("""(\.\d+|\d+(\.\d*)?)([eE][+-]?\d+)?""")

private val STRING = Regex(""""([^"\\]*(\\.[^"\\]*)*)"""")

private val WORD = Regex("""\$?[A-Za-z\u00C0-\u02AF_][A-Za-z\u00C0-\u02AF0-9_.$]*""")

private val CELL = Regex("""\$?[A-Za-z]+\$?[0-9]+""")
