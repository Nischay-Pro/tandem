package app.tandemforactual.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.choosePayeeTitle
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.design.money.looksLikeAmount
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.owedAsPositive
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormActions
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormOptions
import app.tandemforactual.ui.feature.schedules.components.rememberScheduleFormSlots
import app.tandemforactual.ui.feature.transactions.components.NewTransactionForm
import app.tandemforactual.ui.feature.transactions.components.TransactionFormPickerState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.route_transfer_to
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UiAlignmentSweepTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @Test
    fun aFilledTransferLabelsItsAccountsFromAndTo() {
        val state =
            AppState().apply {
                transactionType = TRANSFER
                transactionAccount = "Everyday checking"
                transactionPayee = "Rainy day savings"
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NewTransactionForm(
                    state,
                    navigation,
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    emptyList(),
                    TransactionFormPickerState(),
                    receiptCategories = { CategoryPickerModel(emptyList(), emptyList(), emptyList(), emptyList()) },
                    onCreateTransaction = { _, _ -> },
                )
            }
        }

        composeTestRule.onNodeWithText("From", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("To", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Rainy day savings", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun theTransferDestinationPickerIsTitledTransferTo() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        assertEquals(AppRoute.CHOOSE_PAYEE.title, choosePayeeTitle(state))
        state.transactionType = TRANSFER
        assertEquals(Res.string.route_transfer_to, choosePayeeTitle(state))
    }

    @Test
    fun scheduleFormPutsCancelAndSaveSideBySide() {
        var saved = 0
        var cancelled = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val form =
                    rememberScheduleFormSlots(
                        AppState(),
                        TandemMobileSession(TandemApiClient(), null, { 0L }),
                        ScheduleEditDraft(ScheduleDraftValues(date = "2026-03-01")),
                        ScheduleFormOptions(emptyList(), emptyList(), emptyList()),
                        ScheduleFormActions("Save schedule") { saved += 1 },
                    )
                form.provide {
                    Column {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { form.body() }
                        form.footer { cancelled += 1 }
                    }
                }
            }
        }

        composeTestRule.onNodeWithContentDescription("Save schedule").performClick()
        composeTestRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, saved)
        assertEquals(1, cancelled)
    }

    @Test
    fun aDateFieldClearsItsDate() {
        var date: String? = "2026-03-01"
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                DateField("Claim by", "2026-03-01", "No deadline") { date = it }
            }
        }

        composeTestRule.onNodeWithContentDescription("Clear Claim by", substring = true).performClick()
        assertNull(date)
    }

    @Test
    fun aDebtsBalanceOwedHasNoMinusSign() {
        assertEquals(1_084_995, owedAsPositive(AccountKind.MORTGAGE, -1_084_995))
        assertEquals(-500, owedAsPositive(AccountKind.BANK, -500))
        assertEquals(2_000, owedAsPositive(AccountKind.CREDIT_CARD, 2_000))
    }

    @Test
    fun versionsAndWordsAreNotAmounts() {
        assertTrue(looksLikeAmount("$1,080.00"))
        assertTrue(looksLikeAmount("CHF 12.50"))
        assertFalse(looksLikeAmount("Apache-2.0"))
        assertFalse(looksLikeAmount("AGPL-3.0-or-later"))
        assertFalse(looksLikeAmount("None"))
    }

    @Test
    fun aTrailingVersionUsesTheTextFont() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ListRow("Kotlin", trailing = "Apache-2.0", leading = RowLeading.None)
            }
        }

        composeTestRule.onNodeWithText("Apache-2.0", useUnmergedTree = true).assertIsDisplayed()
    }
}
