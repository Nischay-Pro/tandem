@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.transactionTakesCategory
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.FeedbackMessageOwner
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.templates.TransactionPickerRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.route_choose_category
import app.tandemforactual.ui.generated.resources.transaction_category_required
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Tags
import org.jetbrains.compose.resources.stringResource

/** Where the category row sits on the page, so Save can scroll to it, and whether Save found it empty. */
internal data class TransactionCategoryField(
    val missing: Boolean,
    val modifier: Modifier,
)

/**
 * Whether the form's transaction has a category: not in an off-budget account, nor for a transfer to a budget account, or
 * one with no destination yet.
 */
@Composable
internal fun rememberFormTakesCategory(
    state: AppState,
    mobileSession: TandemMobileSession,
    offBudget: Boolean,
): Boolean {
    val accountId = state.newTransactionAccountId
    val payeeId = state.newTransactionPayeeId
    val accounts = mobileSession.accountRecords
    val payees = mobileSession.payeeRecords
    val takesCategory = remember(accountId, payeeId, accounts, payees) { transactionTakesCategory(accountId, payeeId, accounts, payees) }
    val destinationMissing = state.transactionType == TRANSFER && payeeId.isBlank()
    return takesCategory && !offBudget && !destinationMissing
}

/** The category row under a divider, with a message when saving needs one. */
@Composable
internal fun TransactionCategoryRow(
    state: AppState,
    navigation: AppNavigation,
    category: TransactionCategoryField?,
    onDismissKeypad: () -> Unit,
) {
    DividerLine()
    Column(category?.modifier ?: Modifier) {
        TransactionPickerRow(state.transactionCategory, stringResource(Res.string.route_choose_category), Lucide.Tags) {
            onDismissKeypad()
            navigation.open(AppRoute.CHOOSE_CATEGORY)
        }
        AnimatedReveal(visible = category?.missing == true) {
            FieldErrorMessage(
                stringResource(Res.string.transaction_category_required),
                owner = FeedbackMessageOwner.Field(CATEGORY_FIELD),
                modifier = Modifier.padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.small),
            )
        }
    }
}
