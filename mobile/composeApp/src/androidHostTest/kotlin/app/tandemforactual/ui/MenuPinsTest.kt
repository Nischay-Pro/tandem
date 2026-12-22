package app.tandemforactual.ui

import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.appMenuItems
import app.tandemforactual.ui.app.decodeMenuPins
import app.tandemforactual.ui.app.defaultMenuPins
import app.tandemforactual.ui.app.menuSections
import app.tandemforactual.ui.app.searchMenu
import app.tandemforactual.ui.app.toggleMenuPin
import app.tandemforactual.ui.core.MENU_PINS_UNSET
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_add_transaction
import app.tandemforactual.ui.generated.resources.menu_bill_calendar
import app.tandemforactual.ui.generated.resources.security_lock_editing
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MenuPinsTest {
    private fun item(
        label: String,
        hint: String? = null,
        alert: Boolean = false,
    ) = AppMenuItem(Lucide.Pin, label.asUiText(), hint?.asUiText(), alert) {}

    private val items =
        listOf(
            item("Add transaction"),
            item("Bill calendar", "Bills and paydays by day"),
            item("Where you’ve lived", "Countries, moves and their plans"),
            item("Change history", "Undo any edit"),
            item("Sync Center", "2 to review", alert = true),
        )

    @Test
    fun startsWithTheDefaultPinsAndKeepsAnEmptyChoice() {
        assertEquals(defaultMenuPins, decodeMenuPins(MENU_PINS_UNSET))
        assertEquals(Res.string.menu_add_transaction.key, defaultMenuPins.first())
        val none = defaultMenuPins.fold(MENU_PINS_UNSET) { raw, label -> toggleMenuPin(raw, label) }
        assertEquals(emptyList(), decodeMenuPins(none))
    }

    @Test
    fun pinnedFeaturesComeFirstInPinOrderWithAlertsAlwaysShown() {
        val raw = toggleMenuPin(toggleMenuPin("", "Change history"), "Add transaction")
        val sections = menuSections(items, raw)
        assertEquals(listOf("Sync Center", "Change history", "Add transaction"), sections.pinned.map { it.id })
        assertEquals(listOf("Bill calendar", "Where you’ve lived"), sections.others.map { it.id })
        assertEquals(listOf("Add transaction"), decodeMenuPins(toggleMenuPin(raw, "Change history")))
    }

    @Test
    fun searchMatchesEveryWordInTheNameOrDescription() {
        fun search(query: String) =
            searchMenu(items, query) { "${(it.label as UiText.Plain).text} ${(it.hint as? UiText.Plain)?.text.orEmpty()}" }.map { it.id }
        assertEquals(listOf("Bill calendar"), search("  paydays  BILLS "))
        assertEquals(listOf("Where you’ve lived"), search("you've"))
        assertEquals(listOf("Change history"), search("undo"))
        assertEquals(emptyList(), search("   "))
        assertEquals(emptyList(), search("retirement"))
    }

    @Test
    fun anItemWithSearchWordsIsListedOnlyOncePinned() {
        val lock = item("Lock editing").copy(searchWords = "read-only".asUiText())
        assertFalse(menuSections(items + lock, "").others.any { it.id == "Lock editing" })
        assertTrue(menuSections(items + lock, toggleMenuPin("", "Lock editing")).pinned.any { it.id == "Lock editing" })
    }

    @Test
    fun exportAndBackupIsNoLongerAMenuFeature() {
        val opened = mutableListOf<AppRoute>()
        val menu =
            appMenuItems(
                advanced = true,
                ruleCount = 0,
                scheduleCount = 0,
                payeeCount = 0,
                conflictCount = 0,
                reimbursementsOwedMinor = 0,
                formatMoney = { it.toString() },
                readOnly = false,
                open = { opened += it },
                onAddTransaction = {},
                onScanReceipt = {},
                onManageBanks = {},
                onImportStatement = {},
                onFeedback = {},
            )
        menu.forEach { it.onClick() }
        assertFalse(menu.any { it.id == "menu_export_backup" })
        assertTrue(menu.any { it.id == Res.string.menu_bill_calendar.key })
        assertFalse(AppRoute.EXPORT in opened)
        assertTrue(menu.any { it.id == Res.string.security_lock_editing.key && it.searchWords != null })
        assertTrue(AppRoute.SECURITY_PRIVACY in opened)
    }
}
