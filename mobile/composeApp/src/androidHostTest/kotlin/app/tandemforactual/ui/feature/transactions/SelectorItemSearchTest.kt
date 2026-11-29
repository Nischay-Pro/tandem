package app.tandemforactual.ui.feature.transactions

import app.tandemforactual.ui.core.state.SelectorItem
import kotlin.test.Test
import kotlin.test.assertEquals

class SelectorItemSearchTest {
    @Test
    fun trimsOuterWhitespaceAndMatchesWithoutCaseSensitivity() {
        val choices = listOf(SelectorItem("rent", "Rent"), SelectorItem("checking", "Checking"))

        assertEquals(listOf(choices[1]), filterSelectorItems(choices, "  cHeCkInG  "))
    }

    @Test
    fun whitespaceOnlyQueryShowsAllChoices() {
        val choices = listOf(SelectorItem("rent", "Rent"), SelectorItem("checking", "Checking"))

        assertEquals(choices, filterSelectorItems(choices, "   "))
    }
}
