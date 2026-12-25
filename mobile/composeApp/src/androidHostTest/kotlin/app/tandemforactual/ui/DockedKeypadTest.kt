@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.presentBudgetAssignment
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountReconcileDialog
import app.tandemforactual.ui.feature.budget.components.HoldForNextMonthSheet
import app.tandemforactual.ui.feature.budget.components.HoldSheetFigures
import app.tandemforactual.ui.feature.budget.components.HoldSheetState
import app.tandemforactual.ui.feature.budget.components.MoveMoneySheet
import app.tandemforactual.ui.feature.budget.components.rememberCategoryDetailSheetState
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PORTRAIT = "en-rUS-w411dp-h923dp"
private const val LANDSCAPE = "en-rUS-w923dp-h411dp"

/** The field named [field] and a full keypad lie in a [width] x [height] dp window and the keypad doesn't cover the field. */
internal fun ComposeContentTestRule.assertFieldAndKeypadTogether(
    field: String,
    width: Int,
    height: Int,
    button: String? = null,
) {
    val keypad = onNodeWithTag(AMOUNT_KEYPAD_TAG).also { it.assertIsDisplayed() }.getUnclippedBoundsInRoot()
    val node = onAllNodes(hasContentDescription(field, substring = true) and hasClickAction())[0]
    val amount = node.getUnclippedBoundsInRoot()
    assertTrue(
        amount.top >= 0.dp && amount.bottom <= height.dp,
        "the field $amount isn't in the $width x $height window, keypad $keypad, ${scrollSummary()}",
    )
    val window = DpRect(0.dp, 0.dp, width.dp, height.dp)
    assertTrue(keypad.height >= 48.dp, "the keypad keeps a key row, but is ${keypad.height}")
    assertTrue(
        inside(keypad, window) && inside(amount, window),
        "field $amount and keypad $keypad lie in the window $window, ${scrollSummary()}",
    )
    val apart = amount.bottom <= keypad.top || amount.right <= keypad.left || amount.left >= keypad.right
    assertTrue(apart, "the field $amount isn't covered by the keypad $keypad, ${scrollSummary()}")
    button?.let {
        val buttons = onAllNodes(hasText(it) and hasClickAction())
        val last = buttons[buttons.fetchSemanticsNodes().size - 1].also { node -> node.assertIsDisplayed() }.getUnclippedBoundsInRoot()
        assertTrue(inside(last, window), "$it $last lies in the window $window")
        assertTrue(
            last.bottom <= keypad.top || last.top >= keypad.bottom || last.right <= keypad.left || last.left >= keypad.right,
            "$it $last isn't covered by the keypad $keypad",
        )
    }
}

private fun inside(
    rect: DpRect,
    window: DpRect,
) = rect.left >= window.left && rect.top >= window.top && rect.right <= window.right && rect.bottom <= window.bottom

/** The number keypad of the real hold sheet, move money sheet and reconcile sheet, with the field it types into in view. */
@RunWith(RobolectricTestRunner::class)
class DockedKeypadTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 1_000L })
    private val state = AppState().apply { selectedBudgetId = BUDGET }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
        composeTestRule.waitForIdle()
    }

    private fun hold() {
        val hold = HoldSheetState(mutableStateOf(true), mutableStateOf(true), mutableStateOf(0L))
        val figures =
            HoldSheetFigures(50_000, presentBudgetAssignment(50_000), 0, heldPending = false, heldByHandMinor = 0, autoHeldMinor = 0)
        show { HoldForNextMonthSheet(hold, state, session, figures, rememberCoroutineScope()) }
    }

    private fun moveMoney() {
        val category = LiveCategorySummary("food", "Food", 0, 0, 20_000)
        val other = LiveCategorySummary("fun", "Fun", 0, 0, 5_000)
        show {
            val sheets = rememberCategoryDetailSheetState(BUDGET, "food", "2026-12", "g")
            LaunchedEffect(Unit) {
                sheets.moveMoneyFromId = "food"
                sheets.moveMoneyToId = "fun"
                sheets.showMoveMoneyDialog = true
            }
            MoveMoneySheet(
                sheets.showMoveMoneyDialog,
                state,
                session,
                category,
                sheets,
                listOf("g" to category, "g" to other),
                10_000L,
                rememberCoroutineScope(),
            )
        }
    }

    private fun reconcile() {
        show {
            AccountReconcileDialog(
                state = state,
                accountName = "Everyday checking",
                clearedBalanceMinor = 0,
                transactions = emptyList(),
                hasMoreTransactions = false,
                loadingMoreTransactions = false,
                onLoadMoreTransactions = {},
                selectedIds = emptySet(),
                statementBalance = "",
                busy = false,
                message = null,
                onStatementBalanceChange = {},
                onSelectedChange = { _, _ -> },
                onDismiss = {},
                onConfirm = { _, _ -> },
            )
        }
    }

    @Test
    @Config(qualifiers = PORTRAIT, fontScale = 2f)
    fun theHoldAmountAndKeypadShowTogetherAtBigText() {
        hold()
        composeTestRule.assertFieldAndKeypadTogether("Amount", 411, 923, button = "Hold amount")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theHoldAmountAndKeypadShowTogetherInALandscapePhone() {
        hold()
        composeTestRule.assertFieldAndKeypadTogether("Amount", 923, 411, button = "Hold amount")
    }

    @Test
    @Config(qualifiers = LANDSCAPE, fontScale = 2f)
    fun theHoldAmountAndKeypadShowTogetherInALandscapePhoneAtBigText() {
        hold()
        composeTestRule.assertFieldAndKeypadTogether("Amount", 923, 411, button = "Hold amount")
    }

    @Test
    @Config(qualifiers = PORTRAIT, fontScale = 2f)
    fun theMoveMoneyAmountAndKeypadShowTogetherAtBigText() {
        moveMoney()
        composeTestRule.pressNumber("Amount", "1")
        composeTestRule.assertFieldAndKeypadTogether("Amount", 411, 923, button = "Move money")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theMoveMoneyAmountAndKeypadShowTogetherInALandscapePhone() {
        moveMoney()
        composeTestRule.pressNumber("Amount", "1")
        composeTestRule.assertFieldAndKeypadTogether("Amount", 923, 411, button = "Move money")
    }

    @Test
    @Config(qualifiers = LANDSCAPE, fontScale = 2f)
    fun theMoveMoneyAmountAndKeypadShowTogetherInALandscapePhoneAtBigText() {
        moveMoney()
        composeTestRule.pressNumber("Amount", "1")
        composeTestRule.assertFieldAndKeypadTogether("Amount", 923, 411, button = "Move money")
    }

    @Test
    @Config(qualifiers = PORTRAIT, fontScale = 2f)
    fun theReconcileBalanceAndKeypadShowTogetherAtBigText() {
        reconcile()
        composeTestRule.pressNumber("Statement balance", "1")
        composeTestRule.assertFieldAndKeypadTogether("Statement balance", 411, 923, button = "Mark reconciled")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theReconcileBalanceAndKeypadShowTogetherInALandscapePhone() {
        reconcile()
        composeTestRule.pressNumber("Statement balance", "1")
        composeTestRule.assertFieldAndKeypadTogether("Statement balance", 923, 411, button = "Mark reconciled")
    }

    @Test
    @Config(qualifiers = LANDSCAPE, fontScale = 2f)
    fun theReconcileBalanceAndKeypadShowTogetherInALandscapePhoneAtBigText() {
        reconcile()
        composeTestRule.pressNumber("Statement balance", "1")
        composeTestRule.assertFieldAndKeypadTogether("Statement balance", 923, 411, button = "Mark reconciled")
    }
}
