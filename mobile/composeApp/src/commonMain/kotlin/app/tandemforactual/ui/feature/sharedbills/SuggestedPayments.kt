@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sharedbills

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.PaymentSuggestion
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.shared_bills_member_owns
import app.tandemforactual.ui.generated.resources.shared_bills_not_a_share
import app.tandemforactual.ui.generated.resources.shared_bills_suggestions
import app.tandemforactual.ui.generated.resources.shared_bills_suggestions_detail
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val MAX_SUGGESTIONS = 5

/**
 * Untagged money in that matches someone's share, offered for a one-tap tag; nothing is tagged without asking. The
 * writes run in the session's scope, so they finish even when this card or the screen goes away.
 */
@Composable
internal fun SuggestedPayments(
    state: AppState,
    mobileSession: TandemMobileSession,
    bill: SharedBill,
    liveTransactions: List<TransactionItem>,
) {
    val saving = remember(bill.id) { mutableStateListOf<String>() }
    val all = SharedBills.suggestions(bill, paymentCandidates(liveTransactions))
    val offered = all.map { it.candidate.id }
    LaunchedEffect(offered) { saving.retainAll(offered.toSet()) }
    val suggestions = all.filterNot { it.candidate.id in saving }.take(MAX_SUGGESTIONS)
    if (suggestions.isEmpty() || state.readOnlyMode) return

    fun save(
        id: String,
        write: suspend () -> Boolean,
    ) {
        if (id in saving) return
        saving += id
        mobileSession.sessionScope.launch { if (!write()) saving -= id }
    }
    SectionCard(
        stringResource(Res.string.shared_bills_suggestions),
        stringResource(Res.string.shared_bills_suggestions_detail),
    ) {
        suggestions.forEachIndexed { index, suggestion ->
            if (index > 0) DividerLine()
            val payment = suggestion.candidate
            SuggestionRow(
                state,
                suggestion,
                onDismiss = { save(payment.id) { mobileSession.dismissShare(state, bill, payment.id) } },
                onTag = { member -> save(payment.id) { mobileSession.confirmShare(state, bill, member, payment) } },
            )
        }
    }
}

@Composable
private fun SuggestionRow(
    state: AppState,
    suggestion: PaymentSuggestion,
    onDismiss: () -> Unit,
    onTag: (SharedBillMember) -> Unit,
) {
    val payment = suggestion.candidate
    ListRow(
        title = payment.payee.ifBlank { stringResource(Res.string.accounts_no_payee) },
        subtitle = formatLiveDate(payment.date),
        trailing = state.maskedCurrency(payment.amountMinor),
        leading = RowLeading.None,
        options = ListRowOptions(showChevron = false),
    )
    Row(
        Modifier.padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        suggestion.members.take(2).forEach { member ->
            TandemActionButton(
                stringResource(Res.string.shared_bills_member_owns, member.name),
                TandemActionButtonTone.PRIMARY,
                Modifier.weight(1f),
            ) { onTag(member) }
        }
        TandemActionButton(
            stringResource(Res.string.shared_bills_not_a_share),
            TandemActionButtonTone.NEUTRAL,
            Modifier.weight(1f),
            onClick = onDismiss,
        )
    }
}
