package app.tandemforactual.ui

import app.tandemforactual.ui.app.recentPayeeGroup
import app.tandemforactual.ui.core.state.SelectorItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecentPayeeGroupTest {
    private val payees = (1..12).map { SelectorItem("p$it", "Payee $it") }

    @Test
    fun recentPayeesComeFirstInUseOrder() {
        val groups = recentPayeeGroup(payees, listOf("p7", "gone", "p2"), "Recent")
        assertEquals(listOf("Recent"), groups.map { it.title })
        assertEquals(listOf("p7", "p2"), groups.single().items.map { it.id })
        assertTrue(groups.single().pinned)
    }

    @Test
    fun shortListsAndNoHistoryStayFlat() {
        assertEquals(emptyList(), recentPayeeGroup(payees.take(8), listOf("p1"), "Recent"))
        assertEquals(emptyList(), recentPayeeGroup(payees, emptyList(), "Recent"))
    }
}
