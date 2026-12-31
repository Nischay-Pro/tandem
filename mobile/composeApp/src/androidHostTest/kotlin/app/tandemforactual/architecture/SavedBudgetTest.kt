package app.tandemforactual.architecture

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals

private val SAVE_CALL =
    Regex("""(?<!fun TandemMobileSession\.)\b(finishing|finishingEdit|savePlanningWithUndo|deletePlanningWithUndo)\s*(?=[({])""")
private val PAGE_STATE = Regex("""(?<![.\w])state\b|\b(selectedBudgetId|encryptedPassword)\b""")

private val DECLARATION = Regex("""\bfun\s+(<[^>]*>\s*)?([\w<>?]+\.)?$""")

/**
 * Writes that wait for the server or take several steps, so every screen asks for them inside a save that leaving it
 * can't cancel. A new one that can wait belongs here.
 */
private val SAVED_WRITES =
    listOf(
        "createBudgetRule",
        "editBudgetRule",
        "deleteBudgetRule",
        "createTaggingRules",
        "createBudgetTag",
        "saveBudgetTag",
        "deleteBudgetTag",
        "setEnabled",
        "setPayee",
        "setUpcomingLength",
        "flipImportedSigns",
        "dismissSignCheck",
        "saveFileImportFlip",
        "importStatementTransactions",
        "markTransactionsReconciled",
        "createBudgetAccount",
        "closeBudgetAccount",
        "enqueueBudgetCategoryMoveToGroup",
        "enqueueBudgetCategoryRename",
        "confirmOrderPicks",
        "executeMigration",
        "installSampleBudget",
        "removeBudgetFromDevice",
        "configureLocalServer",
        "updateCustomHeaders",
    )
private val SCREENS = listOf("/ui/feature/", "/ui/app/", "/ui/core/ui/")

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
    fun writesThatCanWaitAreAskedForInsideASave() {
        val screens =
            Konsist
                .scopeFromProduction("composeApp")
                .files
                .filter { file -> "/src/commonMain/" in file.path && SCREENS.any { it in file.path } }
        val violations =
            screens.flatMap { file -> unsaved(file.text).map { "${file.path.substringAfter("/kotlin/")}:$it" } }
        assertEquals(emptyList(), violations.sorted(), "wrap the call in mobileSession.finishing, so leaving the page can't cancel it")
        val gone = SAVED_WRITES.filter { write -> screens.none { calls(write).containsMatchIn(it.text) } }
        assertEquals(emptyList(), gone, "renamed or removed, so the list no longer guards them")
    }

    @Test
    fun aWriteOutsideASaveIsFlagged() {
        val source =
            """
            finishing(budgetId) { budget -> edits.deleteBudgetRule(budget, id) }
            scope.launch { edits.deleteBudgetRule(budgetId, id) }
            private suspend fun BudgetEdits.deleteBudgetRule(id: String) = Unit
            """.trimIndent()
        assertEquals(listOf("2 deleteBudgetRule"), unsaved(source))
    }

    @Test
    fun onlyReadsInsideTheSaveAreFlagged() {
        val source =
            """
            finishing(state.selectedBudgetId) { budget -> save(budget) }
            finishing(state.selectedBudgetId) { _ -> save(state.selectedBudgetId) }
            finishingEdit(budgetId, failure) { budget -> tag(state, budget) }
            deletePlanningWithUndo(budgetId, delete = { take(state.encryptedPassword) })
            """.trimIndent()
        assertEquals(listOf(2, 3, 4), readsPageState(source))
    }

    private fun calls(write: String) = Regex("""(?<!fun |\w)$write\s*\(""")

    /** The lines of [source] that ask for one of [SAVED_WRITES] outside every save's lambda, with its name. */
    private fun unsaved(source: String): List<String> {
        val saves = SAVE_CALL.findAll(source).flatMap { lambdas(source, it.range.last + 1) }.toList()
        return SAVED_WRITES.flatMap { write ->
            calls(write)
                .findAll(source)
                .filter { call -> saves.none { call.range.first in it } }
                .filterNot { call -> DECLARATION.containsMatchIn(source.lineBefore(call.range.first)) }
                .map { "${source.line(it.range.first)} $write" }
                .toList()
        }
    }

    private fun String.line(index: Int): Int = take(index).count { it == '\n' } + 1

    private fun String.lineBefore(index: Int): String = take(index).substringAfterLast('\n')

    /** The lines of [source] where a save's lambda reads page state. */
    private fun readsPageState(source: String): List<Int> =
        SAVE_CALL
            .findAll(source)
            .filter { call -> lambdas(source, call.range.last + 1).any { PAGE_STATE.containsMatchIn(source.substring(it)) } }
            .map { source.line(it.range.first) }
            .toList()

    /** The lambdas of the call whose arguments start at [start], both inside its parentheses and after them. */
    private fun lambdas(
        source: String,
        start: Int,
    ): List<IntRange> {
        var end = start
        val found = mutableListOf<IntRange>()
        if (source[end] == '(') {
            end = closing(source, end)
            val arguments = source.substring(start, end)
            var brace = arguments.indexOf('{')
            while (brace >= 0) {
                val close = closing(arguments, brace)
                found += start + brace until start + close
                brace = arguments.indexOf('{', close)
            }
        }
        while (end < source.length && source[end].isWhitespace()) end++
        if (end < source.length && source[end] == '{') found += end until closing(source, end)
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
