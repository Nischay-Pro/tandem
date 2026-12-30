@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.checkup

import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.data.actual.HealthIssueKind
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.maskedNameOr
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.checkup_delete_copy
import app.tandemforactual.ui.generated.resources.checkup_delete_failed
import app.tandemforactual.ui.generated.resources.checkup_delete_notice
import app.tandemforactual.ui.generated.resources.checkup_delete_payee_confirm
import app.tandemforactual.ui.generated.resources.checkup_delete_payee_detail
import app.tandemforactual.ui.generated.resources.checkup_delete_payee_dismiss
import app.tandemforactual.ui.generated.resources.checkup_delete_payee_message
import app.tandemforactual.ui.generated.resources.checkup_delete_payee_title
import app.tandemforactual.ui.generated.resources.checkup_duplicates_share
import app.tandemforactual.ui.generated.resources.checkup_ignore
import app.tandemforactual.ui.generated.resources.checkup_ignore_duplicates_detail
import app.tandemforactual.ui.generated.resources.checkup_ignore_payee_detail
import app.tandemforactual.ui.generated.resources.checkup_keeps_other_copy
import app.tandemforactual.ui.generated.resources.checkup_keeps_other_count
import app.tandemforactual.ui.generated.resources.checkup_not_duplicate
import app.tandemforactual.ui.generated.resources.checkup_open_transaction
import app.tandemforactual.ui.generated.resources.checkup_payee_unused
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Findings the checkup can act on, rather than only open. */
internal fun HealthIssueKind.hasActions() = this == HealthIssueKind.UNUSED_PAYEES || this == HealthIssueKind.POSSIBLE_DUPLICATES

/** Accounts to reconcile open their account, where Reconcile is. */
internal fun HealthIssueKind.opensAccount() = this == HealthIssueKind.NOT_RECONCILED

/** Accounts to reconcile open their account; other rows with actions open their action sheet. */
internal fun actOnRow(
    issue: HealthIssue,
    row: HealthRow,
    state: AppState,
    navigation: AppNavigation,
    act: (Pair<HealthIssue, HealthRow>) -> Unit,
) {
    if (issue.kind.opensAccount()) {
        state.selectedAccountId = row.id
        navigation.open(AppRoute.ACCOUNT_DETAIL)
    } else {
        act(issue to row)
    }
}

/** Rows of a duplicate group: the same date, amount, account and payee. */
internal fun duplicatesOf(
    issue: HealthIssue,
    row: HealthRow,
): List<HealthRow> =
    if (issue.kind == HealthIssueKind.POSSIBLE_DUPLICATES) {
        issue.rows.filter { it.date == row.date && it.amount == row.amount && it.account == row.account && it.name == row.name }
    } else {
        listOf(row)
    }

/**
 * The device's transaction for a checkup row. Rows come from the budget file, where a transaction Tandem added has a
 * different id than on the device, so it falls back to the date, amount, payee and account. Each copy in [group]
 * resolves to a different transaction, so acting on one copy never reaches a sibling.
 */
internal fun transactionFor(
    row: HealthRow,
    group: List<HealthRow>,
    live: List<TransactionItem>,
): TransactionItem? {
    live.firstOrNull { it.recordId == row.id }?.let { return it }
    val groupIds = group.map { it.id }.toSet()
    val unmatched = group.filter { copy -> live.none { it.recordId == copy.id } }
    val candidates =
        live.filter {
            it.recordId != null &&
                it.recordId !in groupIds &&
                it.dateIso == row.date &&
                it.amountMinorUnits == row.amount &&
                it.payee == (row.name ?: it.payee) &&
                it.account == (row.account ?: it.account)
        }
    return candidates.getOrNull(unmatched.indexOfFirst { it.id == row.id })
}

internal val duplicateOrder =
    compareByDescending<HealthRow> { it.date }.thenBy { it.account }.thenBy { it.amount }.thenBy { it.name }

/** What to do with one unused payee or one copy of a possible duplicate: delete it, open it, or mark it as fine. */
@Composable
internal fun CheckupActionDialog(
    target: Pair<HealthIssue, HealthRow>?,
    canOpen: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onDelete: (group: List<HealthRow>) -> Unit,
    onIgnore: (group: List<HealthRow>) -> Unit,
) {
    var confirmingPayee by remember(target) { mutableStateOf(false) }
    TandemChoiceDialog(visible = target != null && !confirmingPayee, onDismissRequest = onDismiss) {
        val (issue, row) = target ?: return@TandemChoiceDialog
        val payee = issue.kind == HealthIssueKind.UNUSED_PAYEES
        val group = duplicatesOf(issue, row)
        SheetCard(
            maxWidth = 480.dp,
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(maskedNameOr(row.name, stringResource(Res.string.accounts_no_payee)), onClose = onDismiss)
            },
        ) {
            CheckupActionRows(
                payee,
                group,
                onOpen.takeIf { !payee && canOpen },
                onDelete = { if (payee) confirmingPayee = true else onDelete(group) },
                onIgnore = { onIgnore(group) },
            )
        }
    }
    if (confirmingPayee && target != null) {
        val name = maskedNameOr(target.second.name, stringResource(Res.string.accounts_no_payee))
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.checkup_delete_payee_title, name),
            message = stringResource(Res.string.checkup_delete_payee_message),
            confirmLabel = stringResource(Res.string.checkup_delete_payee_confirm),
            dismissLabel = stringResource(Res.string.checkup_delete_payee_dismiss),
            onDismissRequest = { confirmingPayee = false },
        ) {
            if (confirmingPayee) {
                confirmingPayee = false
                onDelete(listOf(target.second))
            }
        }
    }
}

@Composable
private fun CheckupActionRows(
    payee: Boolean,
    group: List<HealthRow>,
    onOpen: (() -> Unit)?,
    onDelete: () -> Unit,
    onIgnore: () -> Unit,
) {
    Text(
        if (payee) {
            stringResource(Res.string.checkup_payee_unused)
        } else {
            pluralStringResource(Res.plurals.checkup_duplicates_share, group.size, group.size)
        },
        color = tandemPalette.muted,
        fontSize = TandemTypography.compactBody,
    )
    if (onOpen != null) {
        ListRow(
            stringResource(Res.string.checkup_open_transaction),
            leading = RowLeading.Icon(Lucide.ExternalLink),
            onClick = onOpen,
        )
    }
    ListRow(
        stringResource(if (payee) Res.string.checkup_delete_payee_confirm else Res.string.checkup_delete_copy),
        when {
            payee -> stringResource(Res.string.checkup_delete_payee_detail)
            group.size == 2 -> stringResource(Res.string.checkup_keeps_other_copy)
            else -> stringResource(Res.string.checkup_keeps_other_count, group.size - 1)
        },
        leading = RowLeading.Icon(Lucide.Trash2),
        options = ListRowOptions(showChevron = false),
        onClick = onDelete,
    )
    ListRow(
        stringResource(if (payee) Res.string.checkup_ignore else Res.string.checkup_not_duplicate),
        stringResource(if (payee) Res.string.checkup_ignore_payee_detail else Res.string.checkup_ignore_duplicates_detail),
        leading = RowLeading.Icon(Lucide.EyeOff),
        options = ListRowOptions(showChevron = false),
        onClick = onIgnore,
    )
}

@Composable
internal fun CheckupActions(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveTransactions: List<TransactionItem>,
    acting: Pair<HealthIssue, HealthRow>?,
    onDone: () -> Unit,
    onFailure: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val deleteFailed = stringResource(Res.string.checkup_delete_failed)
    val transaction = acting?.let { (issue, row) -> transactionFor(row, duplicatesOf(issue, row), liveTransactions) }
    CheckupActionDialog(
        acting,
        canOpen = transaction != null,
        onDismiss = onDone,
        onOpen = {
            onDone()
            transaction?.let { openTransaction(state, navigation, it, isLive = true) }
        },
        onDelete = { group ->
            val (issue, row) = acting ?: return@CheckupActionDialog
            onDone()
            val budgetId = state.selectedBudgetId
            val dropped = if (group.size <= 2) group.map { it.id }.toSet() else setOf(row.id)
            scope.launch {
                val deleted =
                    mobileSession.finishing(budgetId, notice = { uiText(Res.string.checkup_delete_notice) }) { budget ->
                        val done =
                            if (issue.kind == HealthIssueKind.UNUSED_PAYEES) {
                                mobileSession.budgetEdits.manageBudgetPayee(budget, row.id, DELETE_ACTION, null, null, password)
                            } else {
                                mobileSession.transactions.deleteTransactionsWithUndo(budget, setOf(transaction?.recordId ?: row.id))
                            }
                        if (done) mobileSession.insights.dropHealthRows(issue.kind, dropped)
                        done
                    }
                if (!deleted) {
                    onFailure(
                        (mobileSession.transactionWriteMessage ?: mobileSession.budgetActionMessage)?.load(state.namesHidden)
                            ?: deleteFailed,
                    )
                }
            }
        },
        onIgnore = { group ->
            val kind = acting?.first?.kind ?: return@CheckupActionDialog
            onDone()
            scope.launch {
                mobileSession.finishing(state.selectedBudgetId, failed = {
                    false
                }) { budget -> mobileSession.planning.ignoreChecks(budget, group.map { "${kind.name}:${it.id}" }) }
            }
        },
    )
}
