@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions
import androidx.compose.runtime.Composable
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.restoreTransactionFormBaseline
import app.tandemforactual.ui.core.ui.SavedDraftCheck
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.feature.transactions.components.EditTransactionForm
import app.tandemforactual.ui.feature.transactions.components.NewTransactionForm
import app.tandemforactual.ui.feature.transactions.components.rememberTransactionFormPickerState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_choose_budget_title
import app.tandemforactual.ui.generated.resources.transactions_choose_budget
import app.tandemforactual.ui.generated.resources.transactions_open_budget_first
import app.tandemforactual.ui.generated.resources.transactions_read_only_actual_detail
import app.tandemforactual.ui.generated.resources.transactions_read_only_detail
import app.tandemforactual.ui.generated.resources.transactions_read_only_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TransactionFormScreen(
    route: AppRoute,
    isForeground: Boolean,
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    onSaveTransaction: (String?, (Boolean) -> Unit) -> Unit,
    onDeleteTransaction: ((Boolean) -> Unit) -> Unit,
    onCreateTransaction: (String?, Boolean) -> Unit,
    receiptCategories: () -> CategoryPickerModel,
) {
    if (state.readOnlyMode) {
        PageColumn {
            Heading(stringResource(Res.string.transactions_read_only_title))
            val detail =
                if (state.actualUnsupported) Res.string.transactions_read_only_actual_detail else Res.string.transactions_read_only_detail
            BodyText(stringResource(detail))
        }
        return
    }
    val isNew = route == AppRoute.NEW_TRANSACTION
    if (isNew) {
        SavedDraftCheck(state, mobileSession) {
            navigation.leaveReplacedEntry()
            restoreTransactionFormBaseline(state, route)
            navigation.back()
        }
    }
    val pickers = rememberTransactionFormPickerState()
    if (state.selectedBudgetId.isNotBlank()) {
        if (isNew) {
            NewTransactionForm(
                state,
                navigation,
                mobileSession,
                liveAccounts,
                pickers,
                receiptCategories,
                onCreateTransaction,
                isForeground,
            )
        } else {
            EditTransactionForm(state, navigation, mobileSession, liveAccounts, pickers, onSaveTransaction, onDeleteTransaction)
        }
        return
    }
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.sync_choose_budget_title),
            stringResource(Res.string.transactions_open_budget_first),
            actionLabel = stringResource(Res.string.transactions_choose_budget),
            onAction = { navigation.open(AppRoute.BUDGET_CHOOSER) },
        )
    }
}
