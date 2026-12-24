package app.tandemforactual.ui

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.ui.DebtTermsSheet
import app.tandemforactual.ui.core.ui.amountFieldText
import app.tandemforactual.ui.core.ui.amountFieldValue
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.components.AssignedAmountSheet
import app.tandemforactual.ui.feature.budget.components.CategoryDetailSheetState
import app.tandemforactual.ui.feature.budget.components.rememberCategoryDetailSheetState
import app.tandemforactual.ui.feature.transactions.components.TransactionSplitCard
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A budget currency, an amount of 1,500.50 or 1,500 in it, and how that amount is typed on the keypad. */
private class Money(
    code: String,
    symbol: String,
    val digits: Int,
    val stored: Long,
    val shown: String,
    val typed: String,
    val typedSum: String,
) {
    val settings = BudgetDisplaySettings(code, symbol, digits, "comma-dot", false, null, false)
}

private val YEN = Money("JPY", "¥", 0, 150_000L, "1,500", "1500", "1000+500")
private val DOLLAR = Money("USD", "$", 2, 150_050L, "1,500.50", "1500.5", "1000.+500.5")
private val DINAR = Money("BHD", "BD", 3, 150_050L, "1,500.50", "1500.505", "1000.+500.5")

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h900dp")
class MoneyFieldCurrenciesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val loan = LiveAccountSummary("loan", "Car loan", -1_084_995, AccountKind.LOAN, false)
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private lateinit var sheets: CategoryDetailSheetState

    private fun state(money: Money) = AppState().apply { budgetDisplaySettings = money.settings }

    @Test fun yenConvertsBetweenTextAndHundredths() = convertsBetweenTextAndHundredths(YEN)

    @Test fun dollarsConvertBetweenTextAndHundredths() = convertsBetweenTextAndHundredths(DOLLAR)

    @Test fun dinarsConvertBetweenTextAndHundredths() = convertsBetweenTextAndHundredths(DINAR)

    private fun convertsBetweenTextAndHundredths(money: Money) {
        val text =
            app.tandemforactual.ui.core.format
                .formatAmount(money.stored, money.settings)
        assertEquals(money.stored.hundredthsText(), money.settings.amountFieldValue(text))
        assertEquals(text, money.settings.amountFieldText(money.stored.hundredthsText()))
        assertEquals(
            money.stored,
            app.tandemforactual.ui.core.format.parseAmountMinorUnits(
                money.settings.amountFieldText(money.stored.hundredthsText()),
                money.settings,
            ),
        )
    }

    @Test fun yenDebtTermsShowTypeAndKeepTheAmount() = debtTerms(YEN, YEN.typed)

    @Test fun dollarDebtTermsShowTypeAndKeepTheAmount() = debtTerms(DOLLAR, DOLLAR.typed)

    @Test fun dinarDebtTermsShowTypeAndKeepTheAmount() = debtTerms(DINAR, DINAR.typed)

    @Test fun yenDebtTermsAddUpASum() = debtTerms(YEN, YEN.typedSum)

    @Test fun dollarDebtTermsAddUpASum() = debtTerms(DOLLAR, DOLLAR.typedSum)

    @Test fun dinarDebtTermsAddUpASum() = debtTerms(DINAR, DINAR.typedSum)

    private fun debtTerms(
        money: Money,
        typedKeys: String,
    ) {
        var saved: DebtTerms? = null
        val terms = DebtTerms("t", "loan", aprBasisPoints = 525, minimumPaymentMinor = money.stored, dueDay = 9)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                DebtTermsSheet(loan, terms, money.settings, emptyList(), onSave = { saved = it }, onDismiss = {})
            }
        }
        assertEquals("Minimum payment (optional): ${money.shown}", composeTestRule.numberFieldText("Minimum payment"))
        composeTestRule.pressNumber("Minimum payment", typedKeys)
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.runOnIdle { assertEquals(150_000L + (money.stored % 100), saved?.minimumPaymentMinor) }
    }

    @Test fun yenDebtTermsAreKeptWhenOpenedAndSaved() = debtTermsKept(YEN)

    @Test fun dollarDebtTermsAreKeptWhenOpenedAndSaved() = debtTermsKept(DOLLAR)

    @Test fun dinarDebtTermsAreKeptWhenOpenedAndSaved() = debtTermsKept(DINAR)

    private fun debtTermsKept(money: Money) {
        var saved: DebtTerms? = null
        val terms = DebtTerms("t", "loan", aprBasisPoints = 525, minimumPaymentMinor = money.stored, dueDay = 9)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                DebtTermsSheet(loan, terms, money.settings, emptyList(), onSave = { saved = it }, onDismiss = {})
            }
        }
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.runOnIdle { assertEquals(money.stored, saved?.minimumPaymentMinor) }
    }

    @Test
    fun aYenAmountWithHundredthsIsKeptWhenOpenedAndSaved() {
        var saved: DebtTerms? = null
        val terms = DebtTerms("t", "loan", aprBasisPoints = 525, minimumPaymentMinor = 150_050L, dueDay = 9)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                DebtTermsSheet(loan, terms, YEN.settings, emptyList(), onSave = { saved = it }, onDismiss = {})
            }
        }
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.runOnIdle { assertEquals(150_050L, saved?.minimumPaymentMinor) }
    }

    @Test fun yenSplitPartsShowAndTypeInWholeYen() = splitParts(YEN)

    @Test fun dollarSplitPartsShowAndTypeInDollarsAndCents() = splitParts(DOLLAR)

    @Test fun dinarSplitPartsShowAndTypeInTwoDecimals() = splitParts(DINAR)

    private fun splitParts(money: Money) {
        val state = state(money)
        state.transactionSplit =
            TransactionSplitDraft(listOf(SplitLine(1, state.formatAmount(money.stored), "food", "Food"), SplitLine(2, "", "home", "Home")))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(state.budgetDisplaySettings) {
                    TransactionSplitCard(state, navigation, totalMinor = money.stored * 2, onDismissKeypad = {})
                }
            }
        }
        assertEquals("Amount for Food: ${money.shown}", composeTestRule.numberFieldText("Amount for Food"))

        composeTestRule.pressNumber("Amount for Home", money.typed)
        composeTestRule.pressNumber("Amount for Food", "")
        composeTestRule.runOnIdle {
            assertEquals(
                money.stored,
                state.parseAmountMinorUnits(
                    state.transactionSplit
                        ?.lines
                        ?.last()
                        ?.amountText
                        .orEmpty(),
                ),
            )
            assertEquals(
                money.stored,
                state.parseAmountMinorUnits(
                    state.transactionSplit
                        ?.lines
                        ?.first()
                        ?.amountText
                        .orEmpty(),
                ),
            )
        }
    }

    @Test fun yenAssignedAmountTakesTypedFigures() = assignedAmount(YEN, YEN.typed, save = false)

    @Test fun dollarAssignedAmountTakesTypedFigures() = assignedAmount(DOLLAR, DOLLAR.typed, save = false)

    @Test fun dinarAssignedAmountTakesTypedFigures() = assignedAmount(DINAR, DINAR.typed, save = false)

    @Test fun yenAssignedAmountAddsUpASumOnSave() = assignedAmount(YEN, YEN.typedSum, save = true)

    @Test fun dollarAssignedAmountAddsUpASumOnSave() = assignedAmount(DOLLAR, DOLLAR.typedSum, save = true)

    @Test fun dinarAssignedAmountAddsUpASumOnSave() = assignedAmount(DINAR, DINAR.typedSum, save = true)

    private fun assignedAmount(
        money: Money,
        typedKeys: String,
        save: Boolean,
    ) {
        val state = state(money).apply { selectedBudgetId = "budget-1" }
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val gym = LiveCategorySummary("gym", "Gym", assignedMinor = 0, activityMinor = 0, balanceMinor = 0)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val shown = rememberCategoryDetailSheetState("budget-1", "gym", "2026-12", "fun").also { sheets = it }
                AssignedAmountSheet(true, state, session, gym, shown, rememberCoroutineScope())
            }
        }
        composeTestRule.runOnIdle { sheets.assignedAmountDraft = state.formatAmount(money.stored) }
        assertEquals("Amount: ${money.shown}", composeTestRule.numberFieldText("Amount"))

        composeTestRule.pressNumber("Amount", typedKeys)
        if (save) composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.runOnIdle {
            assertEquals(150_000L + (money.stored % 100), state.parseAmountMinorUnits(sheets.assignedAmountDraft))
        }
    }
}
