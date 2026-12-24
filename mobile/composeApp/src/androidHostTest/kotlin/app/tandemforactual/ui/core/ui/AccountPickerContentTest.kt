package app.tandemforactual.ui.core.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.sheets.ChoicePickerSheet
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp")
class AccountPickerContentTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val accounts =
        listOf(
            account("rewards", "Rewards card", sortOrder = 3.0),
            account("loan", "Car loan", offBudget = true, sortOrder = 1.0),
            account("checking", "Everyday checking", sortOrder = 1.0),
            account("cash", "Cash wallet", sortOrder = null),
            account("brokerage", "Brokerage", offBudget = true, sortOrder = 0.0),
            account("old", "Old savings", closed = true),
        )

    @Test
    fun accountsAreGroupedOnBudgetThenOffBudgetInTheirSavedOrder() {
        val sections = accountPickerSections(accounts, selectedId = "checking", query = "")
        assertEquals(listOf(AccountPickerSection.ON_BUDGET, AccountPickerSection.OFF_BUDGET), sections.map { it.first })
        assertEquals(listOf("checking", "rewards", "cash"), sections[0].second.map { it.id })
        assertEquals(listOf("brokerage", "loan"), sections[1].second.map { it.id })
    }

    @Test
    fun aClosedAccountShowsOnlyWhenItIsTheOneChosenAndSearchNarrowsTheList() {
        val closed = accountPickerSections(accounts, selectedId = "old", query = "")
        assertEquals(AccountPickerSection.CLOSED, closed.last().first)
        assertEquals(listOf("old"), closed.last().second.map { it.id })

        val found = accountPickerSections(accounts, selectedId = "checking", query = "car")
        assertEquals(listOf(AccountPickerSection.ON_BUDGET, AccountPickerSection.OFF_BUDGET), found.map { it.first })
        assertEquals(listOf("rewards"), found[0].second.map { it.id })
        assertEquals(listOf("loan"), found[1].second.map { it.id })
        assertEquals(emptyList(), accountPickerSections(accounts, "checking", "nothing like it"))
        assertEquals(emptyList(), accountPickerSections(accounts, "checking", " car "))
        assertEquals(listOf("cash"), accountPickerSections(accounts, "checking", "WÁLLET").single().second.map { it.id })
    }

    @Test
    fun thePickerShowsHeadingsAndReturnsTheChosenAccount() {
        var chosen: String? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ChoicePickerSheet(true, accountPickerContent(accounts, "checking"), "checking", { chosen = it.id }, {})
            }
        }

        composeTestRule.onNodeWithText("On budget").assertExists()
        composeTestRule.onNodeWithText("Off budget").assertExists()
        composeTestRule.onNodeWithText("Car loan").performClick()
        assertEquals("loan", chosen)
    }

    private fun account(
        id: String,
        name: String,
        offBudget: Boolean = false,
        closed: Boolean = false,
        sortOrder: Double? = null,
    ) = LiveAccountSummary(id, name, 0, AccountKind.OTHER, offBudget, closed, sortOrder = sortOrder)
}
