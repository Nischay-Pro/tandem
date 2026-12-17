package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import com.composables.icons.lucide.BusFront
import com.composables.icons.lucide.CarFront
import com.composables.icons.lucide.Fuel
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Shapes
import com.composables.icons.lucide.Sofa
import com.composables.icons.lucide.Utensils
import com.composables.icons.lucide.Wrench
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AutomaticCategoryIconsTest {
    @Test
    fun namesSuggestTheirMostSpecificIconFirst() {
        assertEquals("Maintenance", categoryNameIconChoices("Car maintenance").first())
        assertEquals(listOf("Car"), categoryNameIconChoices("Car payment"))
        assertEquals(listOf("Home", "Furniture"), categoryNameIconChoices("Household"))
        assertEquals(listOf("Transit"), categoryNameIconChoices("Transit"))
        assertEquals(listOf("Fuel"), categoryNameIconChoices("Fuel"))
        assertEquals("Insurance", categoryNameIconChoices("Car insurance").first())
        assertEquals(emptyList(), categoryNameIconChoices("Gizmos"))
    }

    @Test
    fun noTwoCategoriesInAGroupShareAnAutomaticIcon() {
        val group =
            listOf(
                "household" to "Household",
                "repairs" to "Car maintenance",
                "loan" to "Car payment",
                "bus" to "Transit",
                "fuel" to "Fuel",
                "gizmos" to "Gizmos",
                "widgets" to "Widgets",
            )
        val icons = distinctCategoryIcons(group, emptyMap())
        assertEquals(group.size, icons.values.toSet().size)
        assertEquals(Lucide.House, icons["household"])
        assertEquals(Lucide.Wrench, icons["repairs"])
        assertEquals(Lucide.CarFront, icons["loan"])
        assertEquals(Lucide.BusFront, icons["bus"])
        assertEquals(Lucide.Fuel, icons["fuel"])
        assertEquals(Lucide.Receipt, icons["gizmos"])
        assertEquals(Lucide.Shapes, icons["widgets"])
    }

    @Test
    fun aTakenIconFallsToTheNextFitThenAPlainShape() {
        val icons =
            distinctCategoryIcons(
                listOf("home" to "Home", "stuff" to "Household", "eat" to "Dining", "out" to "Restaurants"),
                emptyMap(),
            )
        assertEquals(Lucide.House, icons["home"])
        assertEquals(Lucide.Sofa, icons["stuff"])
        assertEquals(Lucide.Utensils, icons["eat"])
        assertEquals(Lucide.Receipt, icons["out"])

        val chosen = distinctCategoryIcons(listOf("picked" to "Coffee", "eat" to "Dining"), mapOf("picked" to Lucide.Utensils))
        assertEquals(mapOf("eat" to Lucide.Receipt), chosen)

        val many = distinctCategoryIcons((1..20).map { "c$it" to "Thing $it" }, emptyMap())
        assertEquals(Lucide.Receipt, many["c1"])
        assertEquals(Lucide.Receipt, many["c20"])
        assertEquals(15, many.values.toSet().size)
    }

    @Test
    fun eachGroupGetsItsOwnIconsAndHandPickedOnesAreReserved() {
        val records =
            listOf(
                category("a1", "Dining", "a", 2.0),
                category("a2", "Restaurants", "a", 1.0),
                category("b1", "Dining", "b", 1.0),
                category("b2", "Coffee", "b", 2.0),
                category("gone", "Dining", "a", 0.0, localDeleted = true),
                category("flagged", "Dining", "a", 0.0, body = """{"group":"a","deleted":true}"""),
                category("nameless", null, "a", 0.0),
                category("broken", "Dining", "a", 0.0, body = "not json"),
            )
        val icons = automaticCategoryIcons(records) { id -> "Dining".takeIf { id == "b2" } }
        assertEquals(setOf("a1", "a2", "b1"), icons.keys)
        assertEquals(Lucide.Utensils, icons["a2"])
        assertEquals(Lucide.Receipt, icons["a1"])
        assertEquals(Lucide.Receipt, icons["b1"])
    }

    @Test
    fun aCategoryShowsItsPickedThenItsGroupThenItsNamesIcon() {
        val state = AppState()
        assertEquals(Lucide.Fuel, state.categoryIconFor("fuel", "Fuel"))
        assertTrue(state.categoryIconFor("x", "Essentials") != Lucide.Receipt)
        assertEquals(Lucide.Receipt, state.categoryIconFor("x", "Gizmos"))
        state.automaticCategoryIcons = mapOf("fuel" to Lucide.Shapes)
        assertEquals(Lucide.Shapes, state.categoryIconFor("fuel", "Fuel"))
        assertEquals(Lucide.Shapes, state.automaticCategoryIcon("fuel", "Fuel"))
        state.setCategoryIconChoice("fuel", "Home")
        assertEquals(Lucide.House, state.categoryIconFor("fuel", "Fuel"))
    }

    private fun category(
        id: String,
        name: String?,
        group: String,
        sortOrder: Double,
        localDeleted: Boolean = false,
        body: String = """{"group":"$group"}""",
    ) = BudgetRecordEntity(
        budgetId = "b",
        recordType = "category",
        recordId = id,
        remoteJson = body,
        remoteRevision = "r",
        localJson = null,
        localDeleted = localDeleted,
        remoteDeleted = false,
        syncGeneration = "g",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
        displayName = name,
        sortOrder = sortOrder,
    )
}
