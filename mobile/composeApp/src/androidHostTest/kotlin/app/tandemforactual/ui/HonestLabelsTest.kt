package app.tandemforactual.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.importing.StatementApplySummary
import app.tandemforactual.ui.core.importing.statementApplyLabel
import app.tandemforactual.ui.core.session.ConflictResolutionFeedback
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.accounts.accountBalanceLabel
import app.tandemforactual.ui.feature.sync.ConflictDoneCopy
import app.tandemforactual.ui.feature.sync.conflictDoneCopy
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_available_balance
import app.tandemforactual.ui.generated.resources.accounts_balance
import app.tandemforactual.ui.generated.resources.accounts_balance_owed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HonestLabelsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun debtAccountsShowWhatIsOwed() {
        assertEquals(Res.string.accounts_balance_owed, accountBalanceLabel(AccountKind.CREDIT_CARD, -12_000, offBudget = false))
        assertEquals(Res.string.accounts_balance_owed, accountBalanceLabel(AccountKind.MORTGAGE, null, offBudget = false))
        assertEquals(Res.string.accounts_balance, accountBalanceLabel(AccountKind.LOAN, 500, offBudget = false))
        assertEquals(Res.string.accounts_balance, accountBalanceLabel(AccountKind.BANK, -100, offBudget = false))
        assertEquals(Res.string.accounts_available_balance, accountBalanceLabel(AccountKind.BANK, 2_500, offBudget = false))
        assertEquals(Res.string.accounts_available_balance, accountBalanceLabel(null, null, offBudget = false))
        assertEquals(Res.string.accounts_balance, accountBalanceLabel(AccountKind.INVESTMENT, 2_500, offBudget = true))
    }

    @Test
    fun applyButtonCountsOnlyRowsThatChangeActual() {
        runBlocking {
            assertEquals("Apply 1 change", statementApplyLabel(StatementApplySummary(1, 0, 3, 2), busy = false).load(maskNames = false))
            assertEquals("Apply 3 changes", statementApplyLabel(StatementApplySummary(1, 2, 0, 0), busy = false).load(maskNames = false))
            assertEquals("Nothing to apply", statementApplyLabel(StatementApplySummary(0, 0, 4, 1), busy = false).load(maskNames = false))
            assertEquals("Applying…", statementApplyLabel(StatementApplySummary(1, 0, 0, 0), busy = true).load(maskNames = false))
        }
    }

    @Test
    fun choiceSavedOnlyAfterAChoiceWasSaved() {
        var copies = emptyList<ConflictDoneCopy>()
        composeTestRule.setContent {
            copies =
                listOf(
                    conflictDoneCopy(feedback = null, openConflicts = 0),
                    conflictDoneCopy(feedback = null, openConflicts = 2),
                    conflictDoneCopy(ConflictResolutionFeedback("op", "This change no longer needs review.".asUiText()), openConflicts = 0),
                    conflictDoneCopy(ConflictResolutionFeedback("op", "Kept your edit.".asUiText(), saved = true), openConflicts = 1),
                )
        }
        composeTestRule.waitForIdle()
        val (nothing, waiting, gone, saved) = copies

        assertEquals("Nothing to review.", nothing.title)
        assertFalse(nothing.saved)

        assertEquals("Changes to review.", waiting.title)
        assertEquals("2 changes need your review.", waiting.body)

        assertEquals("Nothing to review.", gone.title)
        assertEquals("This change no longer needs review.", gone.body)

        assertEquals("Choice saved.", saved.title)
        assertEquals("Kept your edit. One change needs your review.", saved.body)
        assertTrue(saved.saved)
    }

    @Test
    fun budgetPasswordIsNotSavedBehindBiometricsByDefault() {
        assertFalse(AppState().rememberBudgetPasswordWithBiometrics)
    }
}
