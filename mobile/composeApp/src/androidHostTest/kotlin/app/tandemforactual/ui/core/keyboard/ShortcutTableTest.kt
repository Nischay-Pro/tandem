package app.tandemforactual.ui.core.keyboard

import androidx.compose.ui.input.key.Key
import app.tandemforactual.ui.app.navigationRoutes
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.InterfaceMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShortcutTableTest {
    private fun ShortcutKey.chord() = Triple(key, command, shift)

    @Test
    fun everyScopesKeysAreUnique() {
        ShortcutScope.entries.forEach { scope ->
            val chords = SHORTCUTS.filter { it.scope == scope }.flatMap { row -> row.keys.map { it.chord() } }
            assertEquals(chords.distinct(), chords, "$scope")
        }
    }

    @Test
    fun scopedKeysNeverShadowGlobalOnes() {
        val global = SHORTCUTS.filter { it.scope == ShortcutScope.GLOBAL }.flatMap { row -> row.keys.map { it.chord() } }.toSet()
        val clashes = SHORTCUTS.filter { it.scope != ShortcutScope.GLOBAL }.filter { row -> row.keys.any { it.chord() in global } }
        assertEquals(emptyList<String>(), clashes.map { it.id })
    }

    @Test
    fun bareLettersAndSymbolsOnlyWorkWhenNobodyIsTyping() {
        val typed = SHORTCUTS.filter { row -> row.scope.whileTyping && row.keys.any { it.printable && !it.command } }
        assertEquals(emptyList<String>(), typed.map { it.id })
    }

    @Test
    fun idsAreUnique() {
        assertEquals(SHORTCUTS.map { it.id }.distinct(), SHORTCUTS.map { it.id })
    }

    @Test
    fun tabRowsFollowTheNavigationOrderInEachMode() {
        InterfaceMode.entries.forEach { mode ->
            val routes = navigationRoutes(mode)
            val tabs = shortcutTable(routes.map { it.name }).filter { it.action == ShortcutAction.TAB }
            assertEquals(routes.map { it.name.asUiText() }, tabs.map { it.label }, "$mode")
            assertEquals(routes.indices.toList(), tabs.map { it.tab }, "$mode")
            assertEquals(routes.indices.map { "${it + 1}" }, tabs.map { it.keys.single().symbol }, "$mode")
            assertTrue(routes.size <= TAB_KEYS.size, "$mode has more tabs than digit keys")
        }
    }

    @Test
    fun rowsWithoutKeysAreMenuItemsThatKnowWhatTheyOpen() {
        val plain = SHORTCUTS.filter { it.keys.isEmpty() }
        assertEquals(emptyList<String>(), plain.filter { it.menu == null || it.scope != ShortcutScope.GLOBAL }.map { it.id })
        val destinations = SHORTCUTS.filter { it.action == ShortcutAction.OPEN }
        assertEquals(emptyList<String>(), destinations.filter { it.route == null || it.keys.isNotEmpty() }.map { it.id })
        assertEquals("open-sync-center", destinations.first { it.route == AppRoute.SYNC_CENTER }.id)
        assertEquals(setOf(ShortcutMenu.GO), destinations.mapTo(mutableSetOf()) { it.menu })
    }

    @Test
    fun keysFindTheirRowOnlyInTheirScope() {
        val table = shortcutTable(navigationRoutes(InterfaceMode.MINIMAL).map { it.name })
        assertEquals("new-transaction", table.match(KeyPress(Key.N, command = true), ShortcutScope.GLOBAL)?.id)
        assertEquals("shortcuts", table.match(KeyPress(Key.Slash, command = true), ShortcutScope.GLOBAL)?.id)
        assertEquals("shortcuts-list", table.match(KeyPress(Key.Slash, shift = true), ShortcutScope.LIST)?.id)
        assertEquals("save", table.match(KeyPress(Key.Enter, command = true), ShortcutScope.TEXT_FIELD)?.id)
        assertEquals("close", table.match(KeyPress(Key.Escape), ShortcutScope.EDITOR)?.id)
        assertEquals("scan-receipt", table.match(KeyPress(Key.N, command = true, shift = true), ShortcutScope.GLOBAL)?.id)
        assertEquals("back", table.match(KeyPress(Key.LeftBracket, command = true), ShortcutScope.GLOBAL)?.id)
        assertEquals("previous-month", table.match(KeyPress(Key.LeftBracket, command = true, shift = true), ShortcutScope.GLOBAL)?.id)
        assertEquals("next-month", table.match(KeyPress(Key.RightBracket, command = true, shift = true), ShortcutScope.GLOBAL)?.id)
        assertEquals("switch-budget", table.match(KeyPress(Key.O, command = true), ShortcutScope.GLOBAL)?.id)
        assertNull(table.match(KeyPress(Key.N), ShortcutScope.GLOBAL))
        assertNull(table.match(KeyPress(Key.N, command = true, alt = true), ShortcutScope.GLOBAL))
        assertNull(table.match(KeyPress(Key.Slash, shift = true), ShortcutScope.GLOBAL))
        assertNull(table.match(KeyPress(Key.Five, command = true), ShortcutScope.GLOBAL))
        assertNull(table.match(null, ShortcutScope.GLOBAL))
    }
}
