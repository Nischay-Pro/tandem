package app.tandemforactual.ui

import app.tandemforactual.ui.app.recentPayeeGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.ui.SelectorRow
import app.tandemforactual.ui.core.ui.selectorSections
import kotlin.test.Test
import kotlin.test.assertEquals

class RecentPayeeGroupTest {
    private val payees = (1..12).map { SelectorItem("p$it", "Payee $it") }

    @Test
    fun recentPayeesComeFirstInUseOrderAndTheRestFollowUnderTheirOwnHeading() {
        val groups = recentPayeeGroup(payees, listOf("p7", "gone", "p2"), "Recent", "Payees")
        assertEquals(listOf("Recent", "Payees"), groups.map { it.title })
        assertEquals(listOf(true, false), groups.map { it.pinned })
        assertEquals(listOf("p7", "p2"), groups.first().items.map { it.id })
        assertEquals(payees.map { it.id } - setOf("p7", "p2"), groups.last().items.map { it.id })
    }

    @Test
    fun matchesThatAreNotRecentKeepTheirHeadingWhileSearching() {
        val values = listOf(SelectorItem("", "No payee")) + payees
        val groups = recentPayeeGroup(values, listOf("p2"), "Recent", "Payees")

        val all = selectorSections(values, groups, "")
        assertEquals(listOf("No payee"), all.loose.map { it.label })
        assertEquals(listOf("Recent", "Payees"), all.rows.filterIsInstance<SelectorRow.Header>().map { it.title })

        val searched = selectorSections(values, groups, "payee 1")
        assertEquals(setOf("p1", "p10", "p11", "p12"), searched.matches.map { it.id }.toSet())
        assertEquals(listOf("Payees"), searched.rows.filterIsInstance<SelectorRow.Header>().map { it.title })
    }

    @Test
    fun shortListsAndNoHistoryStayFlat() {
        assertEquals(emptyList(), recentPayeeGroup(payees.take(8), listOf("p1"), "Recent", "Payees"))
        assertEquals(emptyList(), recentPayeeGroup(payees, emptyList(), "Recent", "Payees"))
    }
}
