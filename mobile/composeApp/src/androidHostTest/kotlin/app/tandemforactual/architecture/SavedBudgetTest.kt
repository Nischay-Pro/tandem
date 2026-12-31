package app.tandemforactual.architecture

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals

private val SAVE_CALL = Regex("""(?<!fun TandemMobileSession\.)\b(finishing|savePlanningWithUndo|deletePlanningWithUndo)\s*(?=[({])""")
private val PAGE_STATE = Regex("""\b(selectedBudgetId|encryptedPassword)\b""")

/**
 * A save runs on after its page is left, so what it is made of must not read the selected budget or its password, which
 * may be another budget's by then. They are read before it and handed in. There is no allowlist.
 */
class SavedBudgetTest {
    @Test
    fun savesNeverReadTheSelectedBudget() {
        val violations =
            Konsist
                .scopeFromProduction("composeApp")
                .files
                .filter { "/src/commonMain/" in it.path }
                .flatMap { file -> readsPageState(file.text).map { "${file.path.substringAfter("/kotlin/")}:$it" } }
        assertEquals(emptyList(), violations.sorted())
    }

    @Test
    fun onlyReadsInsideTheSaveAreFlagged() {
        val source =
            """
            finishing(state.selectedBudgetId) { budget -> save(budget) }
            finishing(state.selectedBudgetId) { _ -> save(state.selectedBudgetId) }
            deletePlanningWithUndo(budgetId, delete = { take(state.encryptedPassword) })
            """.trimIndent()
        assertEquals(listOf(2, 3), readsPageState(source))
    }

    /** The lines of [source] where a save's lambda reads page state. */
    private fun readsPageState(source: String): List<Int> =
        SAVE_CALL
            .findAll(source)
            .filter { call -> lambdas(source, call.range.last + 1).any { PAGE_STATE.containsMatchIn(it) } }
            .map { call -> source.take(call.range.first).count { it == '\n' } + 1 }
            .toList()

    /** The lambdas of the call whose arguments start at [start], both inside its parentheses and after them. */
    private fun lambdas(
        source: String,
        start: Int,
    ): List<String> {
        var end = start
        val found = mutableListOf<String>()
        if (source[end] == '(') {
            end = closing(source, end)
            val arguments = source.substring(start, end)
            var brace = arguments.indexOf('{')
            while (brace >= 0) {
                val close = closing(arguments, brace)
                found += arguments.substring(brace, close)
                brace = arguments.indexOf('{', close)
            }
        }
        while (end < source.length && source[end].isWhitespace()) end++
        if (end < source.length && source[end] == '{') found += source.substring(end, closing(source, end))
        return found
    }

    /** The index after the bracket that closes the one at [open]. */
    private fun closing(
        source: String,
        open: Int,
    ): Int {
        val opening = source[open]
        val closing = if (opening == '(') ')' else '}'
        var depth = 0
        for (index in open until source.length) {
            if (source[index] == opening) depth++
            if (source[index] == closing) depth--
            if (depth == 0) return index + 1
        }
        return source.length
    }
}
