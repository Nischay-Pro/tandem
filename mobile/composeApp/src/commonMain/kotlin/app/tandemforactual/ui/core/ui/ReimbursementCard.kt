@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.removeReimbursementWithUndo
import app.tandemforactual.ui.core.session.planning.saveReimbursementWithUndo
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.currentNumberKeypad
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
import app.tandemforactual.ui.generated.resources.reimbursement_mark_owed
import app.tandemforactual.ui.generated.resources.reimbursement_mark_paid_back
import app.tandemforactual.ui.generated.resources.reimbursement_marked_owed
import app.tandemforactual.ui.generated.resources.reimbursement_marked_received
import app.tandemforactual.ui.generated.resources.reimbursement_no_deadline
import app.tandemforactual.ui.generated.resources.reimbursement_owed
import app.tandemforactual.ui.generated.resources.reimbursement_pending
import app.tandemforactual.ui.generated.resources.reimbursement_private_note
import app.tandemforactual.ui.generated.resources.reimbursement_purchase
import app.tandemforactual.ui.generated.resources.reimbursement_removed
import app.tandemforactual.ui.generated.resources.reimbursement_save
import app.tandemforactual.ui.generated.resources.reimbursement_saved
import app.tandemforactual.ui.generated.resources.reimbursement_see_all
import app.tandemforactual.ui.generated.resources.reimbursement_stop_tracking
import app.tandemforactual.ui.generated.resources.reimbursement_track_it
import app.tandemforactual.ui.generated.resources.reimbursement_tracked
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.HandCoins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Undo2
import kotlin.math.abs
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The reimbursement row on a purchase's detail screen, with a dialog to say who owes what. Those tracked on single parts of
 * a split, among [splitPartIds], all show on the whole. Saves run in the session's scope, so they finish after the screen closes.
 */
@Composable
internal fun ReimbursementCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    splitPartIds: List<String> = emptyList(),
) {
    val amount = state.selectedTransactionAmountMinor ?: return
    if (amount >= 0 || state.selectedTransactionIsTransfer) return
    val budgetId = state.selectedBudgetId
    val wholeId = state.selectedTransactionRecordId
    val tracked =
        (listOf(wholeId) + splitPartIds).mapNotNull { id ->
            mobileSession.planning.reimbursements.firstOrNull { it.transactionId == id }
        }
    var editingId by remember(wholeId) { mutableStateOf<String?>(null) }
    val purchase = stringResource(Res.string.reimbursement_purchase)
    val save: (Reimbursement, StringResource) -> Unit = { item, message ->
        editingId = null
        mobileSession.sessionScope.launch {
            mobileSession.saveReimbursementWithUndo(budgetId, item, uiText(message, item.description ?: purchase))
        }
    }
    SectionCard(title = "") {
        if (tracked.isEmpty()) ReimbursementSummaryRow(state, null) { editingId = wholeId }
        tracked.forEach { item ->
            ReimbursementSummaryRow(state, item) { editingId = item.transactionId }
            DividerLine()
            MarkReimbursementRow(state.readOnlyMode, item, save)
            DividerLine()
        }
        if (tracked.isNotEmpty()) {
            ListRow(
                stringResource(Res.string.reimbursement_see_all),
                leading = RowLeading.Icon(Lucide.HandCoins),
                onClick = { navigation.open(AppRoute.REIMBURSEMENTS) },
            )
        }
    }
    val remove: (Reimbursement) -> Unit = { item ->
        editingId = null
        mobileSession.sessionScope.launch {
            val message = uiText(Res.string.reimbursement_removed, item.description ?: purchase)
            mobileSession.removeReimbursementWithUndo(budgetId, item.transactionId, message)
        }
    }
    editingId?.let { id ->
        val existing = tracked.firstOrNull { it.transactionId == id }
        val actions = ReimbursementDialogActions(save, existing?.let { item -> { remove(item) } })
        ReimbursementDialog(state, mobileSession, amount, existing, actions) { editingId = null }
    }
}

@Composable
private fun ReimbursementSummaryRow(
    state: AppState,
    existing: Reimbursement?,
    onClick: () -> Unit,
) {
    ListRow(
        when {
            existing == null -> stringResource(Res.string.reimbursement_expect)
            existing.received -> stringResource(Res.string.reimbursement_card_received)
            else -> stringResource(Res.string.reimbursement_pending)
        },
        existing?.let {
            listOfNotNull(
                it.from?.let { from -> stringResource(Res.string.reimbursement_card_from, from) },
                state.maskedCurrency(it.amountMinor),
            ).joinToString(" · ")
        } ?: stringResource(Res.string.reimbursement_expect_detail),
        leading = RowLeading.Icon(if (existing?.received == true) Lucide.CircleCheck else Lucide.HandCoins),
        onClick = onClick,
    )
}

/** What the reimbursement dialog does with its answers; [remove] is null until the purchase is tracked. */
private class ReimbursementDialogActions(
    val save: (Reimbursement, StringResource) -> Unit,
    val remove: (() -> Unit)?,
)

@Composable
private fun MarkReimbursementRow(
    readOnly: Boolean,
    item: Reimbursement,
    save: (Reimbursement, StringResource) -> Unit,
) {
    ListRow(
        stringResource(if (item.received) Res.string.reimbursement_mark_owed else Res.string.reimbursement_mark_paid_back),
        leading = RowLeading.Icon(if (item.received) Lucide.Undo2 else Lucide.CircleCheck),
        options = ListRowOptions(showChevron = false),
        onClick =
            if (readOnly) {
                null
            } else {
                {
                    if (item.received) {
                        save(item.copy(receivedOn = null), Res.string.reimbursement_marked_owed)
                    } else {
                        save(item.copy(receivedOn = platformTodayIsoDate()), Res.string.reimbursement_marked_received)
                    }
                }
            },
    )
}

/** The amount owed as typed, or null when it isn't a usable amount. */
internal fun reimbursementOwed(parsed: Long?): Long? = parsed?.let(::abs)?.takeIf { it > 0 }

/** Asks who pays back and how much; when an FSA or HSA is set up, offers it as the payer with its claim deadline. */
@Composable
private fun ReimbursementDialog(
    state: AppState,
    mobileSession: TandemMobileSession,
    amount: Long,
    existing: Reimbursement?,
    actions: ReimbursementDialogActions,
    onClose: () -> Unit,
) {
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) {
        ReimbursementDialogContent(state, mobileSession, amount, existing, actions, onClose)
    }
}

@Composable
private fun ReimbursementDialogContent(
    state: AppState,
    mobileSession: TandemMobileSession,
    amount: Long,
    existing: Reimbursement?,
    actions: ReimbursementDialogActions,
    onClose: () -> Unit,
) {
    var from by remember { mutableStateOf(existing?.from.orEmpty()) }
    var owed by remember { mutableStateOf(formatAmount(abs(existing?.amountMinor ?: -amount), state.budgetDisplaySettings)) }
    var claimBy by remember { mutableStateOf(existing?.claimBy) }
    val minor = reimbursementOwed(state.parseAmountMinorUnits(owed))
    val date = state.transactionDate.takeIf { it.length == 10 && it[4] == '-' }
    val claimPlans = claimPlansFor(mobileSession)
    val keypad = currentNumberKeypad()
    val submit = {
        val owedNow = if (keypad.commit()) reimbursementOwed(state.parseAmountMinorUnits(owed)) else null
        if (owedNow != null) {
            val item =
                existing?.copy(amountMinor = owedNow, from = from.trim().ifBlank { null }, claimBy = claimBy)
                    ?: state.reimbursementFor(owedNow, from, date, claimBy)
            actions.save(item, if (existing == null) Res.string.reimbursement_tracked else Res.string.reimbursement_saved)
        }
    }
    TandemChoiceDialog(visible = true, onDismissRequest = onClose) {
        SheetCard(
            maxWidth = 480.dp,
            header = {
                TandemModalHeader(stringResource(Res.string.reimbursement_expect), onClose = onClose)
            },
            actions = {
                NumberKeypadSlot()
                ReimbursementDialogButtons(
                    existing == null,
                    !state.readOnlyMode,
                    minor != null || keypad.sumWaiting,
                    actions.remove,
                    submit,
                )
            },
        ) {
            ReimbursementFields(state, claimPlans, date, from, { from = it }, owed, { owed = it }, claimBy, { claimBy = it }, minor != null)
        }
    }
}

@Composable
private fun ReimbursementFields(
    state: AppState,
    claimPlans: List<RetirementPlan>,
    date: String?,
    from: String,
    onFrom: (String) -> Unit,
    owed: String,
    onOwed: (String) -> Unit,
    claimBy: String?,
    onClaimBy: (String?) -> Unit,
    amountValid: Boolean,
) {
    if (claimPlans.isNotEmpty()) {
        WrappingFilterPills(claimPlans.map { it.displayName to it.displayName }, from, { name ->
            onFrom(name)
            val plan = claimPlans.first { it.displayName == name }
            onClaimBy(date?.let { Reimbursement.claimDeadline(plan.id, it) })
        })
    }
    TextFieldCard(
        stringResource(Res.string.reimbursement_from),
        from,
        onFrom,
        TextFieldOptions(placeholder = stringResource(Res.string.reimbursement_from_placeholder)),
    )
    AmountTextField(state.budgetDisplaySettings, "reimbursement.owed", stringResource(Res.string.reimbursement_owed), owed, onOwed)
    if (!amountValid) InlineMessage(stringResource(Res.string.reimbursement_amount_invalid), InlineMessageKind.ERROR)
    DateField(stringResource(Res.string.reimbursement_claim_by), claimBy, stringResource(Res.string.reimbursement_no_deadline), onClaimBy)
    Text(
        stringResource(Res.string.reimbursement_private_note),
        color = tandemPalette.muted,
        fontSize = TandemTypography.label,
    )
}

@Composable
private fun ReimbursementDialogButtons(
    isNew: Boolean,
    writable: Boolean,
    amountValid: Boolean,
    onRemove: (() -> Unit)?,
    onSave: () -> Unit,
) {
    ActionButtonRow {
        if (onRemove != null) {
            TandemActionButton(
                stringResource(Res.string.reimbursement_stop_tracking),
                TandemActionButtonTone.DESTRUCTIVE,
                enabled = writable,
                onClick = onRemove,
            )
        }
        TandemActionButton(
            stringResource(if (isNew) Res.string.reimbursement_track_it else Res.string.reimbursement_save),
            TandemActionButtonTone.PRIMARY,
            enabled = writable && amountValid,
            onClick = onSave,
        )
    }
}

private fun claimPlansFor(mobileSession: TandemMobileSession) =
    mobileSession.planning.retirementProfiles
        .map { it.planId }
        .filter { it in Reimbursement.claimPlans }
        .mapNotNull(RetirementPlans::byId)

private fun AppState.reimbursementFor(
    minor: Long,
    from: String,
    date: String?,
    claimBy: String?,
) = Reimbursement(
    selectedTransactionRecordId,
    minor,
    from.trim().ifBlank { null },
    transactionPayee.ifBlank { null },
    date,
    claimBy = claimBy,
)
