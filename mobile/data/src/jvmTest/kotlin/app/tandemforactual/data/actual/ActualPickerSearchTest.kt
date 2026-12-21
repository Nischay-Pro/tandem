package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals

/** Each picker's matching and order, as the Actual picker it follows lists the same names. */
class ActualPickerSearchTest {
    private fun ActualPickerSearch.find(
        query: String,
        vararg names: String,
    ) = matches(names.toList(), query, { it })

    @Test
    fun payeesMatchLooselyAndPutShorterNamesFirstOnATie() {
        assertEquals(
            listOf("Food", "food", "FoodTruck", "seafood"),
            ActualPickerSearch.PAYEES.find("FO", "seafood", "FoodTruck", "Food", "food"),
        )
        assertEquals(listOf("Café Nero"), ActualPickerSearch.PAYEES.find("cfe nro", "Café Nero", "Cafe"))
        assertEquals(listOf("b", "a"), ActualPickerSearch.PAYEES.find("", "b", "a"))
    }

    @Test
    fun categoriesMatchByNameBeforeGroupAndName() {
        val groups = mapOf("Rent" to "Bills", "Power" to "Bills", "Food" to "Everyday", "Bill splits" to "Everyday")
        val found = ActualPickerSearch.CATEGORIES.matches(listOf("Rent", "Power", "Food", "Bill splits"), "bill", { it }, groups::get)

        assertEquals(listOf("Bill splits", "Rent", "Power"), found)
        assertEquals(listOf("Food"), ActualPickerSearch.CATEGORIES.matches(listOf("Rent", "Food"), "fd", { it }))
        assertEquals(FZF_LIMIT, ActualPickerSearch.CATEGORIES.matches(List(FZF_LIMIT + 1) { "x$it" }, "x", { it }).size)
    }

    @Test
    fun tagsUseSmartCaseAndNotesIgnoreCase() {
        assertEquals(listOf("Food"), ActualPickerSearch.TAGS.find("#Fo", "food", "Food", "seafood"))
        assertEquals(listOf("food", "Food", "seafood"), ActualPickerSearch.TAGS.find("#fo", "food", "Food", "seafood"))
        assertEquals(listOf("food", "Food", "seafood"), ActualPickerSearch.NOTE_TAGS.find("#Fo", "food", "Food", "seafood"))
        assertEquals(listOf("food", "Food"), ActualPickerSearch.NOTE_TAGS.find("#", "food", "Food"))
    }

    @Test
    fun namesHoldTheNormalisedQueryInListOrder() {
        assertEquals(
            listOf("Épargne", "Checking (epargne)"),
            ActualPickerSearch.NAMES.find("EPAR", "Épargne", "Savings", "Checking (epargne)"),
        )
        assertEquals(emptyList(), ActualPickerSearch.NAMES.find("eprg", "Épargne"))
    }
}
