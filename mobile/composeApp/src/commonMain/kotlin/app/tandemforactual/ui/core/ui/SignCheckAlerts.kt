@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.refreshSignFlags
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sign_check_badge
import app.tandemforactual.ui.generated.resources.sign_check_result
import app.tandemforactual.ui.generated.resources.sign_check_review
import com.composables.icons.lucide.ArrowUpDown
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The open accounts the sign check looks at, keyed by id with whether each is a credit card. */
internal fun signCheckAccounts(
    accounts: List<LiveAccountSummary>,
    terms: List<DebtTerms>,
): Map<String, Boolean> = accounts.filter { !it.closed }.associate { it.id to it.isCreditCard(terms) }

/** Rechecks every open account for reversed imports whenever the budget's transactions change, as after a sync or import. */
@Composable
internal fun SignCheckFlagsEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
) {
    val budgetId = state.selectedBudgetId
    val terms = mobileSession.planning.debtTerms
    val accounts = remember(liveAccounts, terms) { signCheckAccounts(liveAccounts, terms) }
    LaunchedEffect(budgetId, accounts, mobileSession.transactionRecords) {
        if (budgetId.isBlank() || accounts.isEmpty()) return@LaunchedEffect
        mobileSession.budgetEdits.refreshSignFlags(budgetId, accounts, state.encryptedPassword.takeIf(String::isNotBlank))
    }
}

/** The Accounts list's mark for an account whose imports look reversed, or null when they don't. */
@Composable
internal fun signCheckBadge(flagged: Boolean): RowBadge? =
    if (flagged) RowBadge(Lucide.ArrowUpDown, tandemPalette.warning, stringResource(Res.string.sign_check_badge)) else null

/**
 * The line under a sync or import when it brought in amounts that look reversed. Review opens the first such account;
 * it goes away once each is flipped or dismissed there, or when closed here.
 */
@Composable
internal fun SignCheckResultMessage(
    state: AppState,
    mobileSession: TandemMobileSession,
    onOpenAccount: (String) -> Unit,
) {
    val flags = mobileSession.budgetEdits.signFlags
    val accounts = flags.reported(state.selectedBudgetId)
    val first = accounts.firstOrNull() ?: return
    InlineMessage(
        pluralStringResource(Res.plurals.sign_check_result, accounts.size, accounts.size),
        InlineMessageKind.WARNING,
        actionLabel = stringResource(Res.string.sign_check_review),
        onAction = { onOpenAccount(first) },
        onDismiss = { flags.dismissReport(state.selectedBudgetId) },
    )
}
