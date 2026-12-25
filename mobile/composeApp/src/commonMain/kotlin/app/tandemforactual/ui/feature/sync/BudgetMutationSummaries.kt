@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.ENABLED_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.maskedWhen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_disable_auto_hold
import app.tandemforactual.ui.generated.resources.budget_to_budget
import app.tandemforactual.ui.generated.resources.sync_mutation_category_fallback
import app.tandemforactual.ui.generated.resources.sync_mutation_money_fallback
import app.tandemforactual.ui.generated.resources.sync_mutation_money_label
import app.tandemforactual.ui.generated.resources.sync_mutation_new_name_short
import app.tandemforactual.ui.generated.resources.sync_mutation_off
import app.tandemforactual.ui.generated.resources.sync_mutation_on
import app.tandemforactual.ui.generated.resources.sync_mutation_rollover_off
import app.tandemforactual.ui.generated.resources.sync_mutation_rollover_on
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_add_account
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_add_category
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_add_group
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_add_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_apply_template
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_apply_templates
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_change
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_close_account
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_copy_last_month
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_edit_note
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_hide
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_hold
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_import_transactions
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_merge_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_release_hold
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_rename
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_reopen_account
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_reorder
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_set_default_category
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_show
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_switch
import app.tandemforactual.ui.generated.resources.sync_value_delete
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun budgetMutationPendingSummary(
    mutation: QueuedBudgetReorder,
    state: AppState,
    mobileSession: TandemMobileSession,
): String {
    val payload = mutationPayload(mutation)
    val categoryFallback = stringResource(Res.string.sync_mutation_category_fallback)
    val toBudget = stringResource(Res.string.budget_to_budget)
    val maskNames = LocalMaskNames.current
    val categoryName: (String?) -> String = { id ->
        if (id == TO_BUDGET_ID) {
            toBudget
        } else {
            id?.let(mobileSession::categoryName)?.maskedWhen(maskNames) ?: categoryFallback
        }
    }
    return when (mutation.kind) {
        BudgetReorderKind.MOVE_BUDGET_MONEY -> {
            val amount =
                payload?.longValue(AMOUNT_MINOR_FIELD)?.let(state::maskedCurrency) ?: stringResource(Res.string.sync_mutation_money_label)
            val from = categoryName(payload?.stringValue(FROM_CATEGORY_ID_FIELD))
            val to = categoryName(payload?.stringValue(TO_CATEGORY_ID_FIELD))
            "$amount · $from → $to"
        }

        BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            assignmentSummary(mutation, payload, state, mobileSession)
        }

        BudgetReorderKind.SET_CATEGORY_CARRYOVER -> {
            carryoverSummary(mutation, payload, mobileSession)
        }

        BudgetReorderKind.CATEGORY,
        BudgetReorderKind.CATEGORY_GROUP,
        BudgetReorderKind.MOVE_ACCOUNT,
        BudgetReorderKind.MOVE_CATEGORY_TO_GROUP,
        BudgetReorderKind.SET_ORDER,
        -> {
            stringResource(Res.string.sync_mutation_summary_reorder)
        }

        BudgetReorderKind.RENAME_CATEGORY,
        BudgetReorderKind.RENAME_CATEGORY_GROUP,
        BudgetReorderKind.RENAME_ACCOUNT,
        BudgetReorderKind.RENAME_PAYEE,
        BudgetReorderKind.REFRESH_CATEGORY_RENAME,
        BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
        -> {
            stringResource(
                Res.string.sync_mutation_summary_rename,
                (payload?.stringValue(NAME_FIELD) ?: mutation.name)?.let { maskedName(it) }
                    ?: stringResource(Res.string.sync_mutation_new_name_short),
            )
        }

        else -> {
            budgetMutationOtherSummary(mutation, payload, state).withDeleteTransfer(mutation, mobileSession)
        }
    }
}

@Composable
private fun assignmentSummary(
    mutation: QueuedBudgetReorder,
    payload: JsonObject?,
    state: AppState,
    mobileSession: TandemMobileSession,
): String {
    val target = payload?.longValue(AMOUNT_MINOR_FIELD)
    val before =
        payload?.stringValue(MONTH_FIELD)?.let { monthId ->
            budgetCategoryAssignedMinorFromLastSync(mobileSession, mutation.itemId, monthId)
        }
    return if (before != null && target != null) {
        "${state.maskedCurrency(before)} → ${state.maskedCurrency(target)}"
    } else {
        "→ ${target?.let(state::maskedCurrency) ?: stringResource(Res.string.sync_mutation_money_fallback)}"
    }
}

@Composable
private fun carryoverSummary(
    mutation: QueuedBudgetReorder,
    payload: JsonObject?,
    mobileSession: TandemMobileSession,
): String {
    val before =
        payload?.stringValue(MONTH_FIELD)?.let { monthId ->
            budgetCategoryCarryoverFromLastSync(mobileSession, mutation.itemId, monthId)
        }
    val after = payload?.booleanValue(ENABLED_FIELD)
    val on = stringResource(Res.string.sync_mutation_on)
    val off = stringResource(Res.string.sync_mutation_off)
    return if (before != null && after != null) {
        "${if (before) on else off} → ${if (after) on else off}"
    } else {
        stringResource(if (after == true) Res.string.sync_mutation_rollover_on else Res.string.sync_mutation_rollover_off)
    }
}

@Composable
private fun budgetMutationOtherSummary(
    mutation: QueuedBudgetReorder,
    payload: JsonObject?,
    state: AppState,
): String =
    when (mutation.kind) {
        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH -> {
            stringResource(
                Res.string.sync_mutation_summary_hold,
                payload?.longValue(AMOUNT_MINOR_FIELD)?.let(state::maskedCurrency)
                    ?: stringResource(Res.string.sync_mutation_money_fallback),
            )
        }

        BudgetReorderKind.SET_BUDGET_TYPE -> {
            stringResource(Res.string.sync_mutation_summary_switch, budgetTypeName(payload?.stringValue(TYPE_FIELD)))
        }

        else -> {
            stringResource(otherSummaryResources[mutation.kind] ?: Res.string.sync_mutation_summary_change)
        }
    }

private val otherSummaryResources =
    mapOf(
        BudgetReorderKind.CREATE_CATEGORY to Res.string.sync_mutation_summary_add_category,
        BudgetReorderKind.REFRESH_CATEGORY_CREATE to Res.string.sync_mutation_summary_add_category,
        BudgetReorderKind.CREATE_CATEGORY_GROUP to Res.string.sync_mutation_summary_add_group,
        BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE to Res.string.sync_mutation_summary_add_group,
        BudgetReorderKind.CREATE_ACCOUNT to Res.string.sync_mutation_summary_add_account,
        BudgetReorderKind.CREATE_PAYEE to Res.string.sync_mutation_summary_add_payee,
        BudgetReorderKind.HIDE_CATEGORY to Res.string.sync_mutation_summary_hide,
        BudgetReorderKind.HIDE_CATEGORY_GROUP to Res.string.sync_mutation_summary_hide,
        BudgetReorderKind.SHOW_CATEGORY to Res.string.sync_mutation_summary_show,
        BudgetReorderKind.SHOW_CATEGORY_GROUP to Res.string.sync_mutation_summary_show,
        BudgetReorderKind.DELETE_CATEGORY to Res.string.sync_value_delete,
        BudgetReorderKind.DELETE_CATEGORY_GROUP to Res.string.sync_value_delete,
        BudgetReorderKind.DELETE_PAYEE to Res.string.sync_value_delete,
        BudgetReorderKind.COPY_BUDGET_MONTH to Res.string.sync_mutation_summary_copy_last_month,
        BudgetReorderKind.APPLY_BUDGET_TEMPLATE to Res.string.sync_mutation_summary_apply_template,
        BudgetReorderKind.APPLY_GOAL_TEMPLATES to Res.string.sync_mutation_summary_apply_templates,
        BudgetReorderKind.RESET_BUDGET_HOLD to Res.string.sync_mutation_summary_release_hold,
        BudgetReorderKind.RESET_INCOME_CARRYOVER to Res.string.budget_disable_auto_hold,
        BudgetReorderKind.CLOSE_ACCOUNT to Res.string.sync_mutation_summary_close_account,
        BudgetReorderKind.REOPEN_ACCOUNT to Res.string.sync_mutation_summary_reopen_account,
        BudgetReorderKind.MERGE_PAYEE to Res.string.sync_mutation_summary_merge_payee,
        BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY to Res.string.sync_mutation_summary_set_default_category,
        BudgetReorderKind.SET_CATEGORY_NOTE to Res.string.sync_mutation_summary_edit_note,
        BudgetReorderKind.SET_CATEGORY_GROUP_NOTE to Res.string.sync_mutation_summary_edit_note,
        BudgetReorderKind.SET_ACCOUNT_NOTE to Res.string.sync_mutation_summary_edit_note,
        BudgetReorderKind.SET_MONTH_NOTE to Res.string.sync_mutation_summary_edit_note,
        BudgetReorderKind.IMPORT_STATEMENT to Res.string.sync_mutation_summary_import_transactions,
    )
