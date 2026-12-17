package app.tandemforactual.ui.design.inputs

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountTypeFilters
import app.tandemforactual.ui.feature.activity.components.ActivitySearchFilterChips
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChipWrapTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun choosingAPillKeepsEveryPillWhereItWas() {
        val options = listOf("payees" to "Payees", "categories" to "Income categories", "trend" to "Average of last 6 months")
        var selected by mutableStateOf("payees")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WrappingFilterPills(options, selected, { selected = it })
            }
        }
        val before = options.map { (_, label) -> bounds(label) }

        composeTestRule.onNodeWithText("Income categories").performClick()

        composeTestRule.onNodeWithText("Income categories").assertIsSelected()
        assertEquals(before, options.map { (_, label) -> bounds(label) })
    }

    @Test
    fun accountFiltersAndActiveSearchChipsWrapInsideTheScreen() {
        val labels = listOf("Payee is: Neighbourhood Grocery Market", "Account is: Joint everyday checking", "Category is: Eating out")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    AccountTypeFilters("All") {}
                    ActivitySearchFilterChips(labels.map { ActivitySearchFilter(ActivitySearchField.ACCOUNT, it, it.asUiText()) }) {}
                }
            }
        }
        val right =
            composeTestRule
                .onRoot()
                .fetchSemanticsNode()
                .boundsInRoot.right

        (listOf("All", "Bank", "Credit", "Loans", "Other") + labels).forEach { label ->
            val box = bounds(label)
            assertTrue(box.left >= 0f && box.right <= right, "$label runs past the edge: ends at ${box.right}, edge at $right")
        }
    }

    private fun bounds(label: String) = composeTestRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
}
