@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.ISAPPROX_OPERATOR
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.format.budgetSeparators
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.rememberShortMonths
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.feedback.FeedbackMessageOwner
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.RowProblem
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.CommitSumWhenLeaving
import app.tandemforactual.ui.design.templates.FloatingTransactionSave
import app.tandemforactual.ui.design.templates.FormCancelButton
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.NumberKeypadState
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.templates.rememberNumberKeypadState
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.schedules.scheduleFieldErrorMessage
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_name
import app.tandemforactual.ui.generated.resources.budget_amount
import app.tandemforactual.ui.generated.resources.schedules_add_automatically
import app.tandemforactual.ui.generated.resources.schedules_add_automatically_detail
import app.tandemforactual.ui.generated.resources.schedules_amount_approx
import app.tandemforactual.ui.generated.resources.schedules_amount_between
import app.tandemforactual.ui.generated.resources.schedules_amount_exact
import app.tandemforactual.ui.generated.resources.schedules_amount_rule
import app.tandemforactual.ui.generated.resources.schedules_error_check_fields
import app.tandemforactual.ui.generated.resources.schedules_maximum_amount
import app.tandemforactual.ui.generated.resources.schedules_minimum_amount
import app.tandemforactual.ui.generated.resources.schedules_money_in
import app.tandemforactual.ui.generated.resources.schedules_money_out
import app.tandemforactual.ui.generated.resources.schedules_name_placeholder
import com.composables.icons.lucide.Equal
import com.composables.icons.lucide.EqualApproximately
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** The schedule form's scrolling body and its footer with Cancel, Save and the keypad, which a sheet or pane places apart. */
internal class ScheduleFormSlots(
    val body: @Composable () -> Unit,
    val footer: @Composable (onCancel: () -> Unit) -> Unit,
    val provide: @Composable (@Composable () -> Unit) -> Unit,
)

/** What the form needs from its screen. */
internal class ScheduleFormActions(
    val saveLabel: String,
    val onSave: () -> Unit,
)

/** The schedule form's body and footer for [draft], sharing one number keypad. */
@Composable
internal fun rememberScheduleFormSlots(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: ScheduleEditDraft,
    options: ScheduleFormOptions,
    actions: ScheduleFormActions,
): ScheduleFormSlots {
    val keypad = rememberNumberKeypadState()
    val separators = budgetSeparators(state.budgetDisplaySettings?.numberFormat)
    CommitSumWhenLeaving(keypad)
    return ScheduleFormSlots(
        body = { ScheduleFormBody(state, mobileSession, draft, options, keypad) },
        footer = { onCancel -> ScheduleFormFooter(mobileSession.isPerformingBudgetAction, actions, keypad, onCancel) },
        provide = { content -> ProvideNumberKeypad(separators, keypad) { content() } },
    )
}

/** The schedule form: name, direction and amount, the rule, payee, category, account and date, repetition and auto-add. */
@Composable
internal fun ScheduleFormBody(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: ScheduleEditDraft,
    options: ScheduleFormOptions,
    keypad: NumberKeypadState,
) {
    draft.editError?.takeIf { draft.editErrorField == null }?.let { InlineMessage(stringResource(it.message), InlineMessageKind.ERROR) }
    TextFieldCard(
        stringResource(Res.string.accounts_name),
        draft.nameDraft,
        {
            draft.nameDraft = it
            draft.clearEditError(NAME_FIELD)
        },
        TextFieldOptions(placeholder = stringResource(Res.string.schedules_name_placeholder), onFocusedChange = { if (it) keypad.close() }),
    )
    ScheduleFieldError(draft, NAME_FIELD)
    SegmentedSelector(
        listOf(
            stringResource(Res.string.schedules_money_out) to draft.outflowDraft,
            stringResource(Res.string.schedules_money_in) to !draft.outflowDraft,
        ),
    ) {
        keypad.close()
        draft.outflowDraft = it == 0
    }
    ScheduleAmountFields(state, draft, keypad)
    SchedulePartyFields(state, mobileSession, draft, options, keypad)
    ScheduleRepeatFields(state, draft, keypad)
    ScheduleUpcomingDates(draft, rememberShortMonths(mobileSession, state.selectedBudgetId))
    ToggleRow(
        stringResource(Res.string.schedules_add_automatically),
        stringResource(Res.string.schedules_add_automatically_detail),
        checked = draft.postsTransactionDraft,
    ) { draft.postsTransactionDraft = it }
    if (draft.editErrorField != null) InlineMessage(stringResource(Res.string.schedules_error_check_fields), InlineMessageKind.ERROR)
    budgetActionFeedbackMessage(mobileSession)
}

/** Cancel on the left and Save on the right, as in the transaction form, under the number keypad. */
@Composable
internal fun ScheduleFormFooter(
    saving: Boolean,
    actions: ScheduleFormActions,
    keypad: NumberKeypadState,
    onCancel: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        NumberKeypadSlot()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FormCancelButton(onCancel)
            Spacer(Modifier.weight(1f))
            FloatingTransactionSave(
                enabled = !saving,
                onClick = keypad.saving(actions.onSave),
                accessibilityLabel = actions.saveLabel,
            )
        }
    }
}

/** The problem saving found in a picker row's [field]. */
@Composable
internal fun ScheduleEditDraft.rowProblem(field: String): RowProblem =
    RowProblem(scheduleFieldErrorMessage(editError, editErrorField, field)?.let { stringResource(it.message) })

@Composable
internal fun ScheduleFieldError(
    draft: ScheduleEditDraft,
    field: String,
) {
    FieldErrorMessage(
        scheduleFieldErrorMessage(draft.editError, draft.editErrorField, field)?.let { stringResource(it.message) },
        owner = FeedbackMessageOwner.Field(field),
    )
}

@Composable
private fun ScheduleAmountFields(
    state: AppState,
    draft: ScheduleEditDraft,
    keypad: NumberKeypadState,
) {
    val tone = if (draft.outflowDraft) SPENDING else INCOME
    ScheduleMoneyField(
        state,
        AMOUNT_FIELD,
        stringResource(if (draft.amountRuleDraft == IS_BETWEEN_OPERATOR) Res.string.schedules_minimum_amount else Res.string.budget_amount),
        draft.amountDraft,
        tone,
        draft.problemText(AMOUNT_FIELD),
    ) {
        draft.amountDraft = it
        draft.clearEditError(AMOUNT_FIELD)
    }
    val exact = stringResource(Res.string.schedules_amount_exact)
    val approx = stringResource(Res.string.schedules_amount_approx)
    val between = stringResource(Res.string.schedules_amount_between)
    SectionCard(title = "") {
        ScheduleChoiceRow(
            stringResource(Res.string.schedules_amount_rule),
            when (draft.amountRuleDraft) {
                ISAPPROX_OPERATOR -> approx
                IS_BETWEEN_OPERATOR -> between
                else -> exact
            },
            if (draft.amountRuleDraft == ISAPPROX_OPERATOR) Lucide.EqualApproximately else Lucide.Equal,
            listOf(IS_OPERATOR to exact, ISAPPROX_OPERATOR to approx, IS_BETWEEN_OPERATOR to between),
            onOpen = keypad::close,
        ) {
            draft.amountRuleDraft = it
            draft.clearEditError("maximum")
        }
    }
    if (draft.amountRuleDraft == IS_BETWEEN_OPERATOR) {
        ScheduleMoneyField(
            state,
            "maximum",
            stringResource(Res.string.schedules_maximum_amount),
            draft.amountMaxDraft,
            tone,
            draft.problemText("maximum"),
        ) {
            draft.amountMaxDraft = it
            draft.clearEditError("maximum")
        }
    }
}

@Composable
internal fun ScheduleEditDraft.problemText(field: String): String? =
    scheduleFieldErrorMessage(editError, editErrorField, field)?.let { stringResource(it.message) }
