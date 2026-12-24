@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reimbursements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.savePlanningWithUndo
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.cards.StatTile
import app.tandemforactual.ui.design.cards.StatTileRow
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reimbursement_claim_by_date
import app.tandemforactual.ui.generated.resources.reimbursement_claim_deadline_passed
import app.tandemforactual.ui.generated.resources.reimbursement_claim_soon
import app.tandemforactual.ui.generated.resources.reimbursement_empty_message
import app.tandemforactual.ui.generated.resources.reimbursement_empty_title
import app.tandemforactual.ui.generated.resources.reimbursement_from_name
import app.tandemforactual.ui.generated.resources.reimbursement_marked_owed
import app.tandemforactual.ui.generated.resources.reimbursement_marked_received
import app.tandemforactual.ui.generated.resources.reimbursement_paid_back
import app.tandemforactual.ui.generated.resources.reimbursement_paid_back_on
import app.tandemforactual.ui.generated.resources.reimbursement_pending_count
import app.tandemforactual.ui.generated.resources.reimbursement_pending_detail
import app.tandemforactual.ui.generated.resources.reimbursement_purchase
import app.tandemforactual.ui.generated.resources.reimbursement_received
import app.tandemforactual.ui.generated.resources.reimbursement_received_count
import app.tandemforactual.ui.generated.resources.reimbursement_still_owed
import app.tandemforactual.ui.generated.resources.sync_mutation_pending
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.HandCoins
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Purchases someone will pay back: what's still owed, from whom, and what has come in. */
@Composable
internal fun ReimbursementsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val scope = rememberCoroutineScope()
    val all = mobileSession.planning.reimbursements.sortedByDescending { it.date }
    val pending = all.filterNot { it.received }.sortedBy { it.claimBy ?: "9999" }
    val today = platformTodayIsoDate()
    val received = all.filter { it.received }
    val purchase = stringResource(Res.string.reimbursement_purchase)
    PageColumn(verticalSpacing = TandemSpacing.large) {
        ReimbursementTotals(state, pending, received)
        if (all.isEmpty()) {
            EmptyStateCard(
                stringResource(Res.string.reimbursement_empty_title),
                stringResource(Res.string.reimbursement_empty_message),
            )
        }
        if (pending.isNotEmpty()) {
            SectionCard(stringResource(Res.string.sync_mutation_pending), stringResource(Res.string.reimbursement_pending_detail)) {
                pending.forEachIndexed { index, item ->
                    if (index > 0) DividerLine()
                    ListRow(
                        item.description ?: purchase,
                        listOfNotNull(
                            item.from?.let { stringResource(Res.string.reimbursement_from_name, it) },
                            item.date?.let(::formatLiveDate),
                            claimLabel(item, today),
                        ).joinToString(" · ")
                            .ifBlank { null },
                        state.maskedCurrency(item.amountMinor),
                        leading = RowLeading.Payee(item.description, Lucide.HandCoins),
                        options =
                            ListRowOptions(
                                showChevron = false,
                                readable = true,
                                badge =
                                    RowBadge(Lucide.Clock, tandemPalette.warning, stringResource(Res.string.reimbursement_claim_soon))
                                        .takeIf { item.claimDueBy(ActualDates.addDays(today, CLAIM_SOON_DAYS)) },
                            ),
                        onClick =
                            if (state.readOnlyMode) {
                                null
                            } else {
                                {
                                    scope.launch {
                                        val message = getString(Res.string.reimbursement_marked_received, item.description ?: purchase)
                                        mobileSession.markReimbursement(state, item, platformTodayIsoDate(), message)
                                    }
                                }
                            },
                    )
                }
            }
        }
        if (received.isNotEmpty()) ReceivedReimbursements(state, mobileSession, received, purchase)
    }
}

/** Reimbursements already paid back; tapping one marks it still owed again. */
@Composable
private fun ReceivedReimbursements(
    state: AppState,
    mobileSession: TandemMobileSession,
    received: List<Reimbursement>,
    purchase: String,
) {
    val scope = rememberCoroutineScope()
    SectionCard(stringResource(Res.string.reimbursement_received), null) {
        received.forEachIndexed { index, item ->
            if (index > 0) DividerLine()
            ListRow(
                item.description ?: purchase,
                listOfNotNull(
                    item.from,
                    item.receivedOn?.let { stringResource(Res.string.reimbursement_paid_back_on, formatLiveDate(it)) },
                ).joinToString(" · ").ifBlank { null },
                state.maskedCurrency(item.amountMinor),
                leading = RowLeading.Icon(Lucide.CircleCheck),
                options = ListRowOptions(showChevron = false, muted = true),
                onClick =
                    if (state.readOnlyMode) {
                        null
                    } else {
                        {
                            scope.launch {
                                val message = getString(Res.string.reimbursement_marked_owed, item.description ?: purchase)
                                mobileSession.markReimbursement(state, item, null, message)
                            }
                        }
                    },
            )
        }
    }
}

@Composable
private fun ReimbursementTotals(
    state: AppState,
    pending: List<Reimbursement>,
    received: List<Reimbursement>,
) {
    StatTileRow {
        StatTile(
            stringResource(Res.string.reimbursement_still_owed),
            state.maskedCurrency(pending.sumOf { it.amountMinor }),
            pluralStringResource(Res.plurals.reimbursement_pending_count, pending.size, pending.size),
            Modifier.weight(1f),
            amount = true,
        )
        StatTile(
            stringResource(Res.string.reimbursement_paid_back),
            state.maskedCurrency(received.sumOf { it.amountMinor }),
            pluralStringResource(Res.plurals.reimbursement_received_count, received.size, received.size),
            Modifier.weight(1f),
            amount = true,
        )
    }
}

/** Marks [item] paid back on [receivedOn], or still owed when null, with an undo notice once the change is saved. */
internal suspend fun TandemMobileSession.markReimbursement(
    state: AppState,
    item: Reimbursement,
    receivedOn: String?,
    message: String,
): Boolean {
    if (state.readOnlyMode) return false
    return savePlanningWithUndo(state.selectedBudgetId, message.asUiText()) {
        planning.saveReimbursement(state.selectedBudgetId, item.copy(receivedOn = receivedOn))
    }
}

@Composable
private fun claimLabel(
    item: Reimbursement,
    today: String,
): String? {
    val deadline = item.claimBy ?: return null
    return if (deadline < today) {
        stringResource(Res.string.reimbursement_claim_deadline_passed)
    } else {
        stringResource(Res.string.reimbursement_claim_by_date, formatLiveDate(deadline))
    }
}

private const val CLAIM_SOON_DAYS = 30
