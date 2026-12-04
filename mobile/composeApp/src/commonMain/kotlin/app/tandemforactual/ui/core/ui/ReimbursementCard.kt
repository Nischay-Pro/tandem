@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reimbursement_amount_invalid
import app.tandemforactual.ui.generated.resources.reimbursement_card_from
import app.tandemforactual.ui.generated.resources.reimbursement_card_received
import app.tandemforactual.ui.generated.resources.reimbursement_claim_by
import app.tandemforactual.ui.generated.resources.reimbursement_expect
import app.tandemforactual.ui.generated.resources.reimbursement_expect_detail
import app.tandemforactual.ui.generated.resources.reimbursement_from
import app.tandemforactual.ui.generated.resources.reimbursement_from_placeholder
import app.tandemforactual.ui.generated.resources.reimbursement_no_deadline
import app.tandemforactual.ui.generated.resources.reimbursement_owed
import app.tandemforactual.ui.generated.resources.reimbursement_pending
import app.tandemforactual.ui.generated.resources.reimbursement_private_note
import app.tandemforactual.ui.generated.resources.reimbursement_track_it
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.HandCoins
import com.composables.icons.lucide.Lucide
import kotlin.math.abs
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The reimbursement row on a purchase's detail screen, with a dialog to say who owes what. */
@Composable
internal fun ReimbursementCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val amount = state.selectedTransactionAmountMinor ?: return
    if (amount >= 0 || state.selectedTransactionIsTransfer) return
    val scope = rememberCoroutineScope()
    val existing = mobileSession.planning.reimbursements.firstOrNull { it.transactionId == state.selectedTransactionRecordId }
    var editing by remember { mutableStateOf(false) }
    SectionCard(title = "") {
        ListRow(
            when {
                existing == null -> stringResource(Res.string.reimbursement_expect)
                existing.received -> stringResource(Res.string.reimbursement_card_received)
                else -> stringResource(Res.string.reimbursement_pending)
            },
            existing?.let {
                listOfNotNull(
                    it.from?.let { from -> stringResource(Res.string.reimbursement_card_from, from) },
                    state.formatCurrency(it.amountMinor),
                ).joinToString(" · ")
            } ?: stringResource(Res.string.reimbursement_expect_detail),
            leading = RowLeading.Icon(if (existing?.received == true) Lucide.CircleCheck else Lucide.HandCoins),
            onClick = { if (existing == null) editing = true else navigation.open(AppRoute.REIMBURSEMENTS) },
        )
    }
    if (editing) ReimbursementDialog(state, mobileSession, amount) { editing = false }
}

/** The amount owed as typed, or null when it isn't a usable amount. */
internal fun reimbursementOwed(parsed: Long?): Long? = parsed?.let(::abs)?.takeIf { it > 0 }

/** Asks who pays back and how much; when an FSA or HSA is set up, offers it as the payer with its claim deadline. */
@Composable
private fun ReimbursementDialog(
    state: AppState,
    mobileSession: TandemMobileSession,
    amount: Long,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf("") }
    var owed by remember { mutableStateOf(formatAmount(-amount, state.budgetDisplaySettings)) }
    var claimBy by remember { mutableStateOf<String?>(null) }
    val minor = reimbursementOwed(state.parseAmountMinorUnits(owed))
    val date = state.transactionDate.takeIf { it.length == 10 && it[4] == '-' }
    val claimPlans =
        mobileSession.planning.retirementProfiles
            .map { it.planId }
            .filter { it in Reimbursement.claimPlans }
            .mapNotNull(RetirementPlans::byId)
    TandemChoiceDialog(visible = true, onDismissRequest = onClose) {
        SheetCard(
            maxWidth = 480.dp,
            header = {
                TandemModalHeader(stringResource(Res.string.reimbursement_expect), onClose = onClose, leadingIcon = Lucide.HandCoins)
            },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.reimbursement_track_it),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = minor != null && !state.readOnlyMode,
                ) {
                    if (minor == null) return@TandemActionButton
                    onClose()
                    scope.launch {
                        mobileSession.planning.saveReimbursement(
                            state.selectedBudgetId,
                            Reimbursement(
                                state.selectedTransactionRecordId,
                                minor,
                                from.trim().ifBlank { null },
                                state.transactionPayee.ifBlank { null },
                                date,
                                claimBy = claimBy,
                            ),
                        )
                    }
                }
            },
        ) {
            if (claimPlans.isNotEmpty()) {
                FilterPills(claimPlans.map { it.displayName to it.displayName }, from, { name ->
                    from = name
                    val plan = claimPlans.first { it.displayName == name }
                    claimBy = date?.let { Reimbursement.claimDeadline(plan.id, it) }
                })
            }
            TextFieldCard(
                stringResource(Res.string.reimbursement_from),
                from,
                { from = it },
                TextFieldOptions(placeholder = stringResource(Res.string.reimbursement_from_placeholder)),
            )
            TextFieldCard(stringResource(Res.string.reimbursement_owed), owed, { owed = it }, state.budgetDisplaySettings.amountOptions())
            if (minor == null) InlineMessage(stringResource(Res.string.reimbursement_amount_invalid), InlineMessageKind.ERROR)
            DateField(stringResource(Res.string.reimbursement_claim_by), claimBy, stringResource(Res.string.reimbursement_no_deadline), {
                claimBy =
                    it
            })
            Text(
                stringResource(Res.string.reimbursement_private_note),
                color = tandemPalette.muted,
                fontSize = TandemTypography.label,
            )
        }
    }
}
