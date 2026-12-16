@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.ISAPPROX_OPERATOR
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.ScheduleChoiceField
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.FeedbackMessageOwner
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.schedules.scheduleFieldErrorMessage
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.accounts_choose_account
import app.tandemforactual.ui.generated.resources.accounts_name
import app.tandemforactual.ui.generated.resources.budget_amount
import app.tandemforactual.ui.generated.resources.header_category
import app.tandemforactual.ui.generated.resources.route_choose_payee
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
import app.tandemforactual.ui.generated.resources.schedules_no_category
import app.tandemforactual.ui.generated.resources.schedules_saving
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_payee
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** The schedule form: name, direction and amount, account, payee, category, repetition and auto-add, then save or cancel. */
@Composable
internal fun ScheduleEditForm(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: ScheduleEditDraft,
    options: ScheduleFormOptions,
    saveLabel: String,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    draft.editError?.takeIf { draft.editErrorField == null }?.let { InlineMessage(stringResource(it.message), InlineMessageKind.ERROR) }
    TextFieldCard(
        stringResource(Res.string.accounts_name),
        draft.nameDraft,
        {
            draft.nameDraft = it
            draft.clearEditError(NAME_FIELD)
        },
        TextFieldOptions(placeholder = stringResource(Res.string.schedules_name_placeholder)),
    )
    ScheduleFieldError(draft, NAME_FIELD)
    SegmentedSelector(
        listOf(
            stringResource(Res.string.schedules_money_out) to draft.outflowDraft,
            stringResource(Res.string.schedules_money_in) to !draft.outflowDraft,
        ),
    ) { draft.outflowDraft = it == 0 }
    ScheduleAmountFields(state, draft)
    SchedulePartyFields(draft, options)
    ScheduleRepeatFields(draft)
    ScheduleUpcomingDates(draft)
    ToggleRow(
        stringResource(Res.string.schedules_add_automatically),
        stringResource(Res.string.schedules_add_automatically_detail),
        checked = draft.postsTransactionDraft,
    ) { draft.postsTransactionDraft = it }
    if (draft.editErrorField != null) InlineMessage(stringResource(Res.string.schedules_error_check_fields), InlineMessageKind.ERROR)
    budgetActionFeedbackMessage(mobileSession)
    ScheduleEditActions(mobileSession.isPerformingBudgetAction, saveLabel, onSave, onCancel)
}

/** Cancel and save side by side, as every other sheet has them. */
@Composable
private fun ScheduleEditActions(
    saving: Boolean,
    saveLabel: String,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        TandemActionButton(
            stringResource(Res.string.accounts_cancel),
            TandemActionButtonTone.NEUTRAL,
            modifier = Modifier.weight(1f),
            enabled = !saving,
            onClick = onCancel,
        )
        TandemActionButton(
            if (saving) stringResource(Res.string.schedules_saving) else saveLabel,
            TandemActionButtonTone.PRIMARY,
            modifier = Modifier.weight(1f),
            icon = Lucide.Check,
            enabled = !saving,
            loading = saving,
            onClick = onSave,
        )
    }
}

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

/** What's wrong with an amount as it's typed, such as too many decimals, or else the problem found on save. */
@Composable
private fun ScheduleAmountError(
    state: AppState,
    draft: ScheduleEditDraft,
    text: String,
    field: String,
) {
    val typing = typedAmountProblem(text, state.budgetDisplaySettings)
    if (typing == null) {
        ScheduleFieldError(draft, field)
    } else {
        FieldErrorMessage(typing.resolve(), owner = FeedbackMessageOwner.Field(field))
    }
}

@Composable
private fun SchedulePartyFields(
    draft: ScheduleEditDraft,
    options: ScheduleFormOptions,
) {
    ScheduleChoiceField(
        stringResource(Res.string.sync_field_account),
        options.accounts.firstOrNull { it.first == draft.accountIdDraft }?.second ?: stringResource(Res.string.accounts_choose_account),
        options.accounts,
    ) {
        draft.accountIdDraft = it
        draft.clearEditError(ACCOUNT_FIELD)
    }
    ScheduleFieldError(draft, ACCOUNT_FIELD)
    ScheduleChoiceField(
        stringResource(Res.string.sync_field_payee),
        options.payees.firstOrNull { it.first == draft.payeeIdDraft }?.second ?: stringResource(Res.string.route_choose_payee),
        options.payees,
    ) {
        draft.payeeIdDraft = it
        draft.clearEditError(PAYEE_FIELD)
    }
    ScheduleFieldError(draft, PAYEE_FIELD)
    val noCategory = stringResource(Res.string.schedules_no_category)
    ScheduleChoiceField(
        stringResource(Res.string.header_category),
        options.categories.firstOrNull { it.first == draft.categoryIdDraft }?.second ?: noCategory,
        listOf("" to noCategory) + options.categories,
    ) { draft.categoryIdDraft = it }
}

@Composable
private fun ScheduleAmountFields(
    state: AppState,
    draft: ScheduleEditDraft,
) {
    val amountOptions =
        TextFieldOptions(
            amountFractionDigits = state.budgetDisplaySettings?.currencyFractionDigits ?: 2,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
    TextFieldCard(
        stringResource(if (draft.amountRuleDraft == IS_BETWEEN_OPERATOR) Res.string.schedules_minimum_amount else Res.string.budget_amount),
        draft.amountDraft,
        {
            draft.amountDraft = it
            draft.clearEditError(AMOUNT_FIELD)
        },
        amountOptions,
    )
    ScheduleAmountError(state, draft, draft.amountDraft, AMOUNT_FIELD)
    val exact = stringResource(Res.string.schedules_amount_exact)
    val approx = stringResource(Res.string.schedules_amount_approx)
    val between = stringResource(Res.string.schedules_amount_between)
    ScheduleChoiceField(
        stringResource(Res.string.schedules_amount_rule),
        when (draft.amountRuleDraft) {
            ISAPPROX_OPERATOR -> approx
            IS_BETWEEN_OPERATOR -> between
            else -> exact
        },
        listOf(IS_OPERATOR to exact, ISAPPROX_OPERATOR to approx, IS_BETWEEN_OPERATOR to between),
    ) {
        draft.amountRuleDraft = it
        draft.clearEditError("maximum")
    }
    if (draft.amountRuleDraft == IS_BETWEEN_OPERATOR) {
        TextFieldCard(
            stringResource(Res.string.schedules_maximum_amount),
            draft.amountMaxDraft,
            {
                draft.amountMaxDraft = it
                draft.clearEditError("maximum")
            },
            amountOptions,
        )
        ScheduleAmountError(state, draft, draft.amountMaxDraft, "maximum")
    }
}
