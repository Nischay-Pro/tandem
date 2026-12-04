@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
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
import app.tandemforactual.ui.generated.resources.schedules_maximum_amount
import app.tandemforactual.ui.generated.resources.schedules_minimum_amount
import app.tandemforactual.ui.generated.resources.schedules_money_in
import app.tandemforactual.ui.generated.resources.schedules_money_out
import app.tandemforactual.ui.generated.resources.schedules_name_placeholder
import app.tandemforactual.ui.generated.resources.schedules_no_category
import app.tandemforactual.ui.generated.resources.schedules_saving
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_payee
import org.jetbrains.compose.resources.stringResource

/** The choices the schedule form offers, as id-name pairs. */
internal class ScheduleFormOptions(
    val accounts: List<Pair<String, String>>,
    val payees: List<Pair<String, String>>,
    val categories: List<Pair<String, String>>,
)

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
            draft.clearEditError("name")
        },
        TextFieldOptions(placeholder = stringResource(Res.string.schedules_name_placeholder)),
    )
    ScheduleFieldError(draft, "name")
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
    budgetActionFeedbackMessage(mobileSession)
    TandemActionButton(
        if (mobileSession.isPerformingBudgetAction) stringResource(Res.string.schedules_saving) else saveLabel,
        TandemActionButtonTone.PRIMARY,
        modifier = Modifier.fillMaxWidth(),
        enabled = !mobileSession.isPerformingBudgetAction,
        loading = mobileSession.isPerformingBudgetAction,
        onClick = onSave,
    )
    TandemActionButton(
        stringResource(Res.string.accounts_cancel),
        TandemActionButtonTone.NEUTRAL,
        modifier = Modifier.fillMaxWidth(),
        enabled = !mobileSession.isPerformingBudgetAction,
        onClick = onCancel,
    )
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
        draft.clearEditError("account")
    }
    ScheduleFieldError(draft, "account")
    ScheduleChoiceField(
        stringResource(Res.string.sync_field_payee),
        options.payees.firstOrNull { it.first == draft.payeeIdDraft }?.second ?: stringResource(Res.string.route_choose_payee),
        options.payees,
    ) {
        draft.payeeIdDraft = it
        draft.clearEditError("payee")
    }
    ScheduleFieldError(draft, "payee")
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
        stringResource(if (draft.amountRuleDraft == "isbetween") Res.string.schedules_minimum_amount else Res.string.budget_amount),
        draft.amountDraft,
        {
            draft.amountDraft = it
            draft.clearEditError("amount")
        },
        amountOptions,
    )
    ScheduleFieldError(draft, "amount")
    val exact = stringResource(Res.string.schedules_amount_exact)
    val approx = stringResource(Res.string.schedules_amount_approx)
    val between = stringResource(Res.string.schedules_amount_between)
    ScheduleChoiceField(
        stringResource(Res.string.schedules_amount_rule),
        when (draft.amountRuleDraft) {
            "isapprox" -> approx
            "isbetween" -> between
            else -> exact
        },
        listOf("is" to exact, "isapprox" to approx, "isbetween" to between),
    ) {
        draft.amountRuleDraft = it
        draft.clearEditError("maximum")
    }
    if (draft.amountRuleDraft == "isbetween") {
        TextFieldCard(
            stringResource(Res.string.schedules_maximum_amount),
            draft.amountMaxDraft,
            {
                draft.amountMaxDraft = it
                draft.clearEditError("maximum")
            },
            amountOptions,
        )
        ScheduleFieldError(draft, "maximum")
    }
}
