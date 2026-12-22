package app.tandemforactual.ui.core.ui

import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.FZF_LIMIT
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SelectorItemSearchTest {
    private val rent = SelectorItem("rent", "Rent")
    private val power = SelectorItem("power", "Power")
    private val food = SelectorItem("food", "Food")
    private val bills = SelectorGroup("Bills", listOf(rent, power), searchByTitle = true)

    @Test
    fun matchesWithoutCaseSensitivityAndKeepsSpacesAsActualDoes() {
        val choices = listOf(SelectorItem("rent", "Rent"), SelectorItem("checking", "Checking"))

        assertEquals(listOf(choices[1]), filterSelectorItems(choices, "cHeCkInG"))
        assertEquals(emptyList(), filterSelectorItems(choices, " checking"))
    }

    @Test
    fun anEmptyQueryListsPinnedPayeesFirstAndAHundredAtMost() {
        val choices = List(FZF_LIMIT + 1) { SelectorItem("p$it", "Payee $it") }
        val recent = SelectorGroup("Recent", listOf(choices.last()), pinned = true)

        assertEquals(listOf(choices.last()) + choices.take(FZF_LIMIT - 1), filterSelectorItems(choices, "", listOf(recent)))
        assertEquals(choices, filterSelectorItems(choices, "", listOf(recent), ActualPickerSearch.CATEGORIES))
    }

    @Test
    fun aSearchableGroupsTitleMatchesEveryChoiceInIt() {
        val categories = ActualPickerSearch.CATEGORIES
        assertEquals(listOf(rent, power), filterSelectorItems(listOf(rent, power, food), "bill", listOf(bills), categories))
        assertEquals(emptyList(), filterSelectorItems(listOf(rent, power, food), "bill", listOf(bills)))
        assertEquals(
            emptyList(),
            filterSelectorItems(listOf(rent, power, food), "recent", listOf(SelectorGroup("Recent", listOf(food))), categories),
        )
    }

    @Test
    fun searchMatchesLettersInOrderWithAccentsIgnoredAndListsTheBestFirst() {
        val cafe = SelectorItem("cafe", "Café Nero")
        val groceries = SelectorItem("groceries", "Groceries")
        val gas = SelectorItem("gas", "Gas")

        assertEquals(listOf(cafe), filterSelectorItems(listOf(groceries, cafe), "cfe"))
        assertEquals(listOf(gas, groceries), filterSelectorItems(listOf(groceries, gas), "gs"))
    }

    @Test
    fun whileSearchingGroupsFollowTheMatchOrderAndRepeatTheirHeading() {
        val gas = SelectorItem("gas", "Gas tolls")
        val pets = SelectorItem("pets", "Pet food")
        val car = SelectorGroup("Car", listOf(gas))
        val home = SelectorGroup("Home", listOf(food, pets))
        val recent = SelectorGroup("Recent", listOf(pets, food), pinned = true)
        val sections = selectorSections(listOf(pets, gas, food), listOf(recent, car, home), "f", ActualPickerSearch.CATEGORIES)

        assertEquals(listOf(pets, food), sections.matches)
        assertEquals(listOf(recent to listOf(pets, food)), sections.pinned)
        assertEquals(listOf(home to listOf(pets, food)), sections.grouped)

        val runs = selectorSections(listOf(food, gas, pets), listOf(home, car), "o", ActualPickerSearch.NAMES)
        assertEquals(listOf(home to listOf(food), car to listOf(gas), home to listOf(pets)), runs.grouped)
        assertEquals(
            runs.rows.size,
            runs.rows
                .map(SelectorRow::key)
                .toSet()
                .size,
        )
    }

    @Test
    fun pinnedGroupsComeBeforeLooseChoicesAndOtherGroupsAfter() {
        val recent = SelectorGroup("Recent", listOf(food), pinned = true)
        val sections = selectorSections(listOf(rent, power, food), listOf(recent), "")

        assertEquals(listOf(recent to listOf(food)), sections.pinned)
        assertEquals(listOf(rent, power), sections.loose)
        assertEquals(emptyList(), sections.grouped)

        val grouped = selectorSections(listOf(rent, power, food), listOf(bills), "pow")
        assertEquals(listOf(power), grouped.matches)
        assertEquals(listOf(bills to listOf(power)), grouped.grouped)
        assertEquals(emptyList(), grouped.loose)
    }

    @Test
    fun eachChoiceAndHeadingIsItsOwnListRowWithAUniqueKey() {
        val recent = SelectorGroup("Recent", listOf(food), pinned = true)
        val gym = SelectorItem("gym", "Gym")
        val rows = selectorSections(listOf(food, gym, gym, rent), listOf(recent, bills), "").rows

        assertEquals(
            listOf("Recent", "food", "gap", "gym", "gym", "Bills", "rent"),
            rows.map {
                when (it) {
                    is SelectorRow.Header -> it.title
                    is SelectorRow.Gap -> "gap"
                    is SelectorRow.Choice -> it.item.id
                }
            },
        )
        assertEquals(rows.size, rows.map(SelectorRow::key).toSet().size)
        assertEquals(listOf("selector-header", "selector-choice", "selector-gap"), rows.take(3).map(SelectorRow::contentType))
        assertTrue(selectorSections(listOf(rent), listOf(SelectorGroup("", listOf(rent))), "").rows.none { it is SelectorRow.Header })
    }

    @Test
    fun doneSelectsTheOnlyMatchOrAddsWhatWasTyped() {
        var selected: SelectorItem? = null
        var created: String? = null

        assertTrue(selectorSearchDone(listOf(food, food), "fo", { selected = it }, { created = it }))
        assertEquals(food, selected)

        assertTrue(selectorSearchDone(emptyList(), "  Gym ", { selected = it }, { created = it }))
        assertEquals("Gym", created)

        assertFalse(selectorSearchDone(listOf(rent, power), "r", { selected = it }, { created = it }))
        assertFalse(selectorSearchDone(emptyList(), "Gym", { selected = it }, null))
        assertFalse(selectorSearchDone(emptyList(), " ", { selected = it }, { created = it }))
    }
}
