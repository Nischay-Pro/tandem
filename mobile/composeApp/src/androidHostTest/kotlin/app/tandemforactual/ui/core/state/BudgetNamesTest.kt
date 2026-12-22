package app.tandemforactual.ui.core.state

import app.tandemforactual.api.client.BudgetCatalogItem
import kotlin.test.Test
import kotlin.test.assertEquals

class BudgetNamesTest {
    private val old = BudgetCatalogItem("old", "Household", false)
    private val gone = BudgetCatalogItem("gone", "Trip", false)

    @Test
    fun aSavedBudgetKeepsItsNameAfterTheServerDropsIt() {
        val new = BudgetCatalogItem("new", "Household", false)

        val names = rememberBudgetNames(encodeCachedBudgetCatalog(listOf(old, gone)), listOf(new), saved = setOf("old"))

        assertEquals(listOf(new, old), decodeCachedBudgetCatalog(names))
    }

    @Test
    fun theServersNameWinsAndErasedBudgetsAreForgotten() {
        val renamed = old.copy(name = "Home")
        val previous = encodeCachedBudgetCatalog(listOf(old, gone))

        assertEquals(listOf(renamed), decodeCachedBudgetCatalog(rememberBudgetNames(previous, listOf(renamed), saved = setOf("old"))))
        assertEquals(emptyList(), decodeCachedBudgetCatalog(rememberBudgetNames(previous, emptyList(), saved = emptySet())))
    }
}
