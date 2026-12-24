package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.WithNumberKeypad
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.pressNumber
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionSplitAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun splitAmountsAreIdentifiedByTheirCategory() {
        val state =
            AppState().apply {
                transactionSplit =
                    TransactionSplitDraft(
                        listOf(
                            SplitLine(1, "30.00", "food", "Food"),
                            SplitLine(2, "20.00", "home", "Home"),
                        ),
                    )
            }
        val navigation = noOpNavigation()

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(
                    state.budgetDisplaySettings,
                ) { TransactionSplitCard(state, navigation, totalMinor = 5_000, onDismissKeypad = {}) }
            }
        }

        composeTestRule.onNodeWithContentDescription("Amount for Food", substring = true).assertExists()
        composeTestRule.onNodeWithContentDescription("Amount for Home", substring = true).assertExists()
    }

    @Test
    fun incompleteSplitDoesNotSayEveryPartIsAssigned() {
        val state =
            AppState().apply {
                transactionSplit = TransactionSplitDraft.start("50.00", "food", "Food")
            }

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(
                    state.budgetDisplaySettings,
                ) { TransactionSplitCard(state, noOpNavigation(), totalMinor = 5_000, onDismissKeypad = {}) }
            }
        }

        composeTestRule.onNodeWithText("Complete each part before saving").assertExists()
        composeTestRule.onNodeWithText("Every part is assigned").assertDoesNotExist()
        composeTestRule.onNodeWithText("Left to split").assertExists()
    }

    @Test
    fun leavingAPartFormatsItAndUseRemainingFillsTheFocusedPart() {
        val state =
            AppState().apply {
                transactionSplit = TransactionSplitDraft(listOf(SplitLine(1, "30", "food", "Food"), SplitLine(2, "", "home", "Home")))
            }

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(
                    state.budgetDisplaySettings,
                ) { TransactionSplitCard(state, noOpNavigation(), totalMinor = 5_000, onDismissKeypad = {}) }
            }
        }

        composeTestRule.onNodeWithText("${state.formatCurrency(2_000)} left to assign").assertExists()
        composeTestRule.pressNumber("Amount for Food", "18.")
        composeTestRule.pressNumber("Amount for Home", "")
        composeTestRule.waitForIdle()

        assertEquals(listOf(state.formatAmount(1_800), ""), state.transactionSplit?.lines?.map { it.amountText })
        composeTestRule.onNodeWithText("${state.formatCurrency(3_200)} left to assign").assertExists()

        composeTestRule.onNodeWithText("Use remaining: ${state.formatCurrency(3_200)}").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(state.formatAmount(1_800), state.formatAmount(3_200)),
            state.transactionSplit?.lines?.map { it.amountText },
        )
        composeTestRule.onNodeWithText("Every part is assigned").assertExists()
        composeTestRule.onNodeWithText("Use remaining: ${state.formatCurrency(0)}").assertDoesNotExist()
        composeTestRule.onNodeWithText(state.formatCurrency(0)).assertExists()
    }

    @Test
    fun useRemainingAddsWhatIsLeftToAssignToThePart() {
        val state =
            AppState().apply {
                transactionSplit = TransactionSplitDraft(listOf(SplitLine(1, "10.00", "food", "Food"), SplitLine(2, "", "home", "Home")))
            }

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(
                    state.budgetDisplaySettings,
                ) { TransactionSplitCard(state, noOpNavigation(), totalMinor = 1_239, onDismissKeypad = {}) }
            }
        }

        composeTestRule.onNodeWithText("${state.formatCurrency(239)} left to assign").assertExists()
        composeTestRule.pressNumber("Amount for Food", "")
        composeTestRule.onNodeWithText("Use remaining: ${state.formatCurrency(1_239)}").assertDoesNotExist()
        composeTestRule.onNodeWithText("Use remaining: ${state.formatCurrency(239)}").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(state.formatAmount(1_239), ""), state.transactionSplit?.lines?.map { it.amountText })
        composeTestRule.onNodeWithText("Complete each part before saving").assertExists()
        composeTestRule.onNodeWithText("Use remaining", substring = true).assertDoesNotExist()
    }

    @Test
    fun aPartTypedOnTheKeypadKeepsItsCentsAndTheSign() {
        val state =
            AppState().apply {
                transactionSplit = TransactionSplitDraft(listOf(SplitLine(1, "", "food", "Food"), SplitLine(2, "", "home", "Home")))
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(
                    state.budgetDisplaySettings,
                ) { TransactionSplitCard(state, noOpNavigation(), totalMinor = 5_000, onDismissKeypad = {}) }
            }
        }

        composeTestRule.pressNumber("Amount for Food", "1850")
        composeTestRule.pressNumber("Amount for Home", "")
        composeTestRule.waitForIdle()

        assertEquals(
            state.formatAmount(1_850),
            state.transactionSplit
                ?.lines
                ?.first()
                ?.amountText,
        )
    }

    @Test
    fun theAmountSitsBelowTheCategoryAtTheLargestTextOnANarrowScreen() {
        val state =
            AppState().apply {
                transactionSplit = TransactionSplitDraft(listOf(SplitLine(1, "10.00", "", ""), SplitLine(2, "", "", "")))
            }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    Box(Modifier.width(360.dp)) {
                        WithNumberKeypad(
                            state.budgetDisplaySettings,
                        ) { TransactionSplitCard(state, noOpNavigation(), totalMinor = 5_000, onDismissKeypad = {}) }
                    }
                }
            }
        }

        val category = composeTestRule.onAllNodesWithText("Choose category", useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
        val amount =
            composeTestRule
                .onAllNodes(
                    hasContentDescription("Amount for", substring = true) and hasClickAction(),
                )[0]
                .getUnclippedBoundsInRoot()
        assertTrue(amount.top >= category.bottom)
        assertTrue(category.bottom - category.top < 150.dp, "the category label broke into pieces")
    }

    private fun noOpNavigation() =
        AppNavigation(
            open = {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )
}
