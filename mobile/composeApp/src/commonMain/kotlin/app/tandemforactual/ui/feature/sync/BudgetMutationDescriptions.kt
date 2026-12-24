@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.ASSIGNMENTS_FIELD
import app.tandemforactual.ui.core.ENABLED_FIELD
import app.tandemforactual.ui.core.FORCE_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.TARGET_PAYEE_ID_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.orderBatchScopes
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_disable_auto_hold
import app.tandemforactual.ui.generated.resources.budget_to_budget
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.sync_mutation_another_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_change
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_type_envelope
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_type_item_envelope
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_type_item_tracking
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_type_tracking
import app.tandemforactual.ui.generated.resources.sync_mutation_category_fallback
import app.tandemforactual.ui.generated.resources.sync_mutation_change_add_account
import app.tandemforactual.ui.generated.resources.sync_mutation_change_add_category
import app.tandemforactual.ui.generated.resources.sync_mutation_change_add_category_group
import app.tandemforactual.ui.generated.resources.sync_mutation_change_add_category_to
import app.tandemforactual.ui.generated.resources.sync_mutation_change_add_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_change_apply_template
import app.tandemforactual.ui.generated.resources.sync_mutation_change_apply_template_count
import app.tandemforactual.ui.generated.resources.sync_mutation_change_apply_templates
import app.tandemforactual.ui.generated.resources.sync_mutation_change_assign
import app.tandemforactual.ui.generated.resources.sync_mutation_change_budget_type
import app.tandemforactual.ui.generated.resources.sync_mutation_change_carry_off
import app.tandemforactual.ui.generated.resources.sync_mutation_change_carry_on
import app.tandemforactual.ui.generated.resources.sync_mutation_change_change_order
import app.tandemforactual.ui.generated.resources.sync_mutation_change_close_account
import app.tandemforactual.ui.generated.resources.sync_mutation_change_copy
import app.tandemforactual.ui.generated.resources.sync_mutation_change_copy_into
import app.tandemforactual.ui.generated.resources.sync_mutation_change_delete_category
import app.tandemforactual.ui.generated.resources.sync_mutation_change_delete_category_group
import app.tandemforactual.ui.generated.resources.sync_mutation_change_delete_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_change_finish_adding
import app.tandemforactual.ui.generated.resources.sync_mutation_change_hide
import app.tandemforactual.ui.generated.resources.sync_mutation_change_hold
import app.tandemforactual.ui.generated.resources.sync_mutation_change_hold_from
import app.tandemforactual.ui.generated.resources.sync_mutation_change_import
import app.tandemforactual.ui.generated.resources.sync_mutation_change_merge_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_change_move_money
import app.tandemforactual.ui.generated.resources.sync_mutation_change_move_to_group
import app.tandemforactual.ui.generated.resources.sync_mutation_change_note
import app.tandemforactual.ui.generated.resources.sync_mutation_change_order
import app.tandemforactual.ui.generated.resources.sync_mutation_change_overwrite
import app.tandemforactual.ui.generated.resources.sync_mutation_change_payee_default_category
import app.tandemforactual.ui.generated.resources.sync_mutation_change_release_hold
import app.tandemforactual.ui.generated.resources.sync_mutation_change_rename
import app.tandemforactual.ui.generated.resources.sync_mutation_change_rename_account
import app.tandemforactual.ui.generated.resources.sync_mutation_change_rename_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_change_reopen_account
import app.tandemforactual.ui.generated.resources.sync_mutation_change_restore_category
import app.tandemforactual.ui.generated.resources.sync_mutation_change_show
import app.tandemforactual.ui.generated.resources.sync_mutation_group_fallback
import app.tandemforactual.ui.generated.resources.sync_mutation_import_transaction_count
import app.tandemforactual.ui.generated.resources.sync_mutation_money_fallback
import app.tandemforactual.ui.generated.resources.sync_mutation_new_name_fallback
import app.tandemforactual.ui.generated.resources.sync_mutation_transactions_fallback
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun budgetMutationItemName(
    mutation: QueuedBudgetReorder?,
    operation: OutboxOperationEntity?,
    mobileSession: TandemMobileSession,
    liveBudgetMonth: LiveBudgetMonthSummary? = null,
): String {
    val itemId = mutation?.itemId ?: operation?.recordId
    val records =
        mobileSession.categoryRecords + mobileSession.categoryGroupRecords +
            mobileSession.accountRecords + mobileSession.storedPayeeRecords
    val storedName = itemId?.let { id -> records.firstOrNull { it.recordId == id }?.recordName() }
    val monthName =
        itemId?.let { id ->
            liveBudgetMonth?.groups?.firstNotNullOfOrNull { group ->
                group.categories.firstOrNull { it.id == id }?.name
            }
        }
    val budgetType =
        if (mutation != null && mutation.kind == BudgetReorderKind.SET_BUDGET_TYPE) {
            stringResource(
                if (mutationPayload(mutation)?.stringValue(TYPE_FIELD) == TRACKING_BUDGET_TYPE) {
                    Res.string.sync_mutation_budget_type_item_tracking
                } else {
                    Res.string.sync_mutation_budget_type_item_envelope
                },
            )
        } else {
            null
        }
    val imported =
        (mutation?.takeIf { it.kind == BudgetReorderKind.IMPORT_STATEMENT }?.let(::mutationPayload)?.get(TRANSACTIONS_FIELD) as? JsonArray)
            ?.size
            ?.let { pluralStringResource(Res.plurals.sync_mutation_import_transaction_count, it, formatInteger(it)) }
    val queuedName = mobileSession.unsyncedNameIn(mutation, itemId) ?: mutation?.name
    return storedName ?: monthName ?: budgetType ?: imported ?: queuedName ?: stringResource(Res.string.sync_mutation_budget_change)
}

@Composable
internal fun budgetMutationChangeTitle(
    mutation: QueuedBudgetReorder,
    itemName: String,
    state: AppState,
    mobileSession: TandemMobileSession,
): String {
    val payload = mutationPayload(mutation)
    val month = budgetMutationMonthLabel(payload?.stringValue(MONTH_FIELD))
    val target = payload?.longValue(AMOUNT_MINOR_FIELD)?.let(state::maskedCurrency)
    val money = target ?: stringResource(Res.string.sync_mutation_money_fallback)
    val newName = payload?.stringValue(NAME_FIELD) ?: mutation.name ?: stringResource(Res.string.sync_mutation_new_name_fallback)
    val change = BudgetMonthChange(mutation, itemName, payload, month, money)
    return budgetMoneyChangeTitle(change, mobileSession) ?: budgetTemplateChangeTitle(change)
        ?: when (mutation.kind) {
            BudgetReorderKind.RENAME_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_RENAME,
            BudgetReorderKind.RENAME_CATEGORY_GROUP, BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
            -> {
                stringResource(Res.string.sync_mutation_change_rename, itemName, newName)
            }

            BudgetReorderKind.SET_CATEGORY_NOTE, BudgetReorderKind.SET_CATEGORY_GROUP_NOTE,
            BudgetReorderKind.SET_ACCOUNT_NOTE, BudgetReorderKind.SET_MONTH_NOTE,
            -> {
                stringResource(Res.string.sync_mutation_change_note, itemName)
            }

            BudgetReorderKind.SET_ORDER -> {
                val lists = mutation.orderBatchScopes().size
                pluralStringResource(Res.plurals.sync_mutation_change_order, lists, lists)
            }

            else -> {
                budgetStructureChangeTitle(mutation, itemName, payload, mobileSession)
            }
        }
}

private class BudgetMonthChange(
    val mutation: QueuedBudgetReorder,
    val itemName: String,
    val payload: JsonObject?,
    val month: String?,
    val money: String,
)

/** The title of a change to a month's money, or null for any other kind of change. */
@Composable
private fun budgetMoneyChangeTitle(
    change: BudgetMonthChange,
    mobileSession: TandemMobileSession,
): String? {
    val categoryFallback = stringResource(Res.string.sync_mutation_category_fallback)
    val toBudget = stringResource(Res.string.budget_to_budget)
    val categoryName: (String?) -> String = { id ->
        if (id == TO_BUDGET_ID) {
            toBudget
        } else {
            id?.let(mobileSession::categoryName) ?: categoryFallback
        }
    }
    val payload = change.payload
    val month = change.month
    return when (change.mutation.kind) {
        BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            stringResource(Res.string.sync_mutation_change_assign, change.money, change.itemName).withMonth(month)
        }

        BudgetReorderKind.SET_CATEGORY_CARRYOVER -> {
            val carry = payload?.booleanValue(ENABLED_FIELD) == true
            stringResource(
                if (carry) Res.string.sync_mutation_change_carry_on else Res.string.sync_mutation_change_carry_off,
                change.itemName,
            ).withMonth(month)
        }

        BudgetReorderKind.MOVE_BUDGET_MONEY -> {
            stringResource(
                Res.string.sync_mutation_change_move_money,
                change.money,
                categoryName(payload?.stringValue(FROM_CATEGORY_ID_FIELD)),
                categoryName(payload?.stringValue(TO_CATEGORY_ID_FIELD)),
            ).withMonth(month)
        }

        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH -> {
            month?.let { stringResource(Res.string.sync_mutation_change_hold_from, change.money, it) }
                ?: stringResource(Res.string.sync_mutation_change_hold, change.money)
        }

        BudgetReorderKind.RESET_BUDGET_HOLD -> {
            stringResource(Res.string.sync_mutation_change_release_hold).withMonth(month)
        }

        BudgetReorderKind.RESET_INCOME_CARRYOVER -> {
            stringResource(Res.string.budget_disable_auto_hold).withMonth(month)
        }

        else -> {
            null
        }
    }
}

/** The title of copying assignments or applying templates, or null for any other kind of change. */
@Composable
private fun budgetTemplateChangeTitle(change: BudgetMonthChange): String? {
    val payload = change.payload
    val month = change.month
    return when (change.mutation.kind) {
        BudgetReorderKind.COPY_BUDGET_MONTH -> {
            month?.let { stringResource(Res.string.sync_mutation_change_copy_into, it) }
                ?: stringResource(Res.string.sync_mutation_change_copy)
        }

        BudgetReorderKind.APPLY_BUDGET_TEMPLATE -> {
            val count = (payload?.get(ASSIGNMENTS_FIELD) as? kotlinx.serialization.json.JsonArray)?.size
            (
                count?.let { pluralStringResource(Res.plurals.sync_mutation_change_apply_template_count, it, it) }
                    ?: stringResource(Res.string.sync_mutation_change_apply_template)
            ).withMonth(month)
        }

        BudgetReorderKind.APPLY_GOAL_TEMPLATES -> {
            val force = payload?.booleanValue(FORCE_FIELD) == true
            stringResource(if (force) Res.string.sync_mutation_change_overwrite else Res.string.sync_mutation_change_apply_templates)
                .withMonth(month)
        }

        else -> {
            null
        }
    }
}

@Composable
private fun String.withMonth(month: String?): String = month?.let { stringResource(Res.string.session_dot_pair, this, it) } ?: this

@Composable
private fun budgetStructureChangeTitle(
    mutation: QueuedBudgetReorder,
    itemName: String,
    payload: JsonObject?,
    mobileSession: TandemMobileSession,
): String {
    val groupFallback = stringResource(Res.string.sync_mutation_group_fallback)
    val groupName: (String?) -> String = { id ->
        id?.let(mobileSession::categoryGroupName) ?: groupFallback
    }
    val namedTitle = budgetStructureTitleResource(mutation.kind)
    if (namedTitle != null) return stringResource(namedTitle, itemName).withDeleteTransfer(mutation, mobileSession)
    return when (mutation.kind) {
        BudgetReorderKind.CREATE_CATEGORY -> {
            mutation.parentGroupId?.let { stringResource(Res.string.sync_mutation_change_add_category_to, itemName, groupName(it)) }
                ?: stringResource(Res.string.sync_mutation_change_add_category, itemName)
        }

        BudgetReorderKind.MOVE_CATEGORY_TO_GROUP -> {
            stringResource(Res.string.sync_mutation_change_move_to_group, itemName, groupName(mutation.targetId ?: mutation.parentGroupId))
        }

        else -> {
            budgetRecordChangeTitle(mutation, itemName, payload)
        }
    }
}

/** The title of a change to an account, a payee, the budget type or an import. */
@Composable
private fun budgetRecordChangeTitle(
    mutation: QueuedBudgetReorder,
    itemName: String,
    payload: JsonObject?,
): String =
    when (mutation.kind) {
        BudgetReorderKind.RENAME_ACCOUNT -> {
            stringResource(Res.string.sync_mutation_change_rename_account, payload?.stringValue(NAME_FIELD) ?: mutation.name ?: itemName)
        }

        BudgetReorderKind.RENAME_PAYEE -> {
            stringResource(Res.string.sync_mutation_change_rename_payee, payload?.stringValue(NAME_FIELD) ?: mutation.name ?: itemName)
        }

        BudgetReorderKind.MERGE_PAYEE -> {
            stringResource(
                Res.string.sync_mutation_change_merge_payee,
                itemName,
                payload?.stringValue(TARGET_PAYEE_ID_FIELD) ?: stringResource(Res.string.sync_mutation_another_payee),
            )
        }

        BudgetReorderKind.IMPORT_STATEMENT -> {
            stringResource(
                Res.string.sync_mutation_change_import,
                itemName.ifBlank { stringResource(Res.string.sync_mutation_transactions_fallback) },
            )
        }

        BudgetReorderKind.SET_BUDGET_TYPE -> {
            stringResource(Res.string.sync_mutation_change_budget_type, budgetTypeName(payload?.stringValue(TYPE_FIELD)))
        }

        else -> {
            stringResource(Res.string.sync_mutation_budget_change)
        }
    }

private fun budgetStructureTitleResource(kind: BudgetReorderKind): StringResource? = budgetStructureTitleResources[kind]

private val budgetStructureTitleResources =
    mapOf(
        BudgetReorderKind.CREATE_CATEGORY_GROUP to Res.string.sync_mutation_change_add_category_group,
        BudgetReorderKind.HIDE_CATEGORY to Res.string.sync_mutation_change_hide,
        BudgetReorderKind.HIDE_CATEGORY_GROUP to Res.string.sync_mutation_change_hide,
        BudgetReorderKind.SHOW_CATEGORY to Res.string.sync_mutation_change_show,
        BudgetReorderKind.SHOW_CATEGORY_GROUP to Res.string.sync_mutation_change_show,
        BudgetReorderKind.DELETE_CATEGORY to Res.string.sync_mutation_change_delete_category,
        BudgetReorderKind.RESTORE_CATEGORY to Res.string.sync_mutation_change_restore_category,
        BudgetReorderKind.DELETE_CATEGORY_GROUP to Res.string.sync_mutation_change_delete_category_group,
        BudgetReorderKind.CREATE_PAYEE to Res.string.sync_mutation_change_add_payee,
        BudgetReorderKind.CREATE_ACCOUNT to Res.string.sync_mutation_change_add_account,
        BudgetReorderKind.CLOSE_ACCOUNT to Res.string.sync_mutation_change_close_account,
        BudgetReorderKind.REOPEN_ACCOUNT to Res.string.sync_mutation_change_reopen_account,
        BudgetReorderKind.MOVE_ACCOUNT to Res.string.sync_mutation_change_change_order,
        BudgetReorderKind.DELETE_PAYEE to Res.string.sync_mutation_change_delete_payee,
        BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY to Res.string.sync_mutation_change_payee_default_category,
        BudgetReorderKind.CATEGORY to Res.string.sync_mutation_change_change_order,
        BudgetReorderKind.CATEGORY_GROUP to Res.string.sync_mutation_change_change_order,
        BudgetReorderKind.REFRESH_CATEGORY_CREATE to Res.string.sync_mutation_change_finish_adding,
        BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE to Res.string.sync_mutation_change_finish_adding,
    )

internal fun pendingBudgetMutationTitle(itemName: String): String = itemName

@Composable
internal fun budgetTypeName(type: String?): String =
    stringResource(
        if (type ==
            TRACKING_BUDGET_TYPE
        ) {
            Res.string.sync_mutation_budget_type_tracking
        } else {
            Res.string.sync_mutation_budget_type_envelope
        },
    )
