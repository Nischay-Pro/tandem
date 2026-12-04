package app.tandemforactual.ui.app

import app.tandemforactual.ui.app.shell.shortcutKeyText
import app.tandemforactual.ui.app.shell.shortcutSections
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.keyboard.Shortcut
import app.tandemforactual.ui.core.keyboard.ShortcutMenu
import app.tandemforactual.ui.core.keyboard.ShortcutScope
import app.tandemforactual.ui.core.keyboard.shortcutTable
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shortcuts_close_form
import app.tandemforactual.ui.generated.resources.shortcuts_confirm
import app.tandemforactual.ui.generated.resources.shortcuts_save
import app.tandemforactual.ui.generated.resources.shortcuts_scope_anywhere
import app.tandemforactual.ui.generated.resources.shortcuts_scope_budget_grid
import app.tandemforactual.ui.generated.resources.shortcuts_scope_forms
import app.tandemforactual.ui.generated.resources.shortcuts_scope_lists
import kotlin.test.Test
import kotlin.test.assertEquals

class KeyboardShortcutsTest {
    private val table = shortcutTable(navigationRoutes(InterfaceMode.MINIMAL).map { it.name })

    private fun commands(
        rows: List<Shortcut>,
        enabled: Boolean,
    ) = keyboardCommands(rows, enabled, rows.map { it.id }, ShortcutScope::name)

    @Test
    fun platformListsCarryEveryRowInTableOrder() {
        val commands = commands(table, enabled = true)
        assertEquals(table.map { it.id }, commands.map { it.commandId })
        assertEquals(table.map { it.id }, commands.map { it.title })
        assertEquals(table.map { it.scope.name }, commands.map { it.group })
        assertEquals(table.map { it.keys.first().symbol }, commands.map { it.key })
        assertEquals(
            listOf("n", "f", "r", "[", ",", "1", "2", "3", "4", "/"),
            commands.filter { it.menu.isNotEmpty() }.map { it.key },
        )
        assertEquals(table.count { it.menu == ShortcutMenu.GO }, commands.count { it.menu == KeyboardCommands.MENU_GO })
    }

    @Test
    fun aClosedBudgetDisablesOnlyTheShellRows() {
        val commands = commands(table, enabled = false)
        assertEquals(listOf("save", "submit", "close"), commands.filter { it.enabled }.map { it.commandId })
    }

    @Test
    fun theCheatSheetGroupsRowsByWhereTheyWork() {
        val sections = shortcutSections(table)
        assertEquals(
            listOf(
                Res.string.shortcuts_scope_anywhere,
                Res.string.shortcuts_scope_lists,
                Res.string.shortcuts_scope_forms,
                Res.string.shortcuts_scope_budget_grid,
            ),
            sections.map { it.first },
        )
        val forms = sections.first { it.first == Res.string.shortcuts_scope_forms }.second
        assertEquals(
            listOf(uiText(Res.string.shortcuts_save), uiText(Res.string.shortcuts_confirm), uiText(Res.string.shortcuts_close_form)),
            forms.map { it.first },
        )
        assertEquals(listOf("Ctrl S", "Ctrl Enter"), forms.first().second)
        assertEquals("?", shortcutKeyText(table.first { it.id == "shortcuts-list" }.keys.single()))
    }

    @Test
    fun publishingTellsTheListenerOnlyAboutChanges() {
        val seen = mutableListOf<List<KeyboardCommand>>()
        KeyboardCommands.observe { seen += it }
        val commands = commands(table.take(1), enabled = false)
        KeyboardCommands.publish(commands)
        KeyboardCommands.publish(commands.toList())
        assertEquals(commands, KeyboardCommands.current)
        assertEquals(commands, seen.last())
        assertEquals(1, seen.count { it == commands })
    }
}
