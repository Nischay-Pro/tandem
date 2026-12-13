package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.applyBudgetGoalTemplates
import app.tandemforactual.api.client.applyBudgetTemplate
import app.tandemforactual.api.client.closeBudgetAccount
import app.tandemforactual.api.client.copyBudgetMonth
import app.tandemforactual.api.client.holdBudgetForNextMonth
import app.tandemforactual.api.client.importBudgetAccountTransactions
import app.tandemforactual.api.client.manageBudgetPayee
import app.tandemforactual.api.client.moveBudgetAccount
import app.tandemforactual.api.client.moveMoneyBetweenCategories
import app.tandemforactual.api.client.renameBudgetAccount
import app.tandemforactual.api.client.reopenBudgetAccount
import app.tandemforactual.api.client.resetBudgetHold
import app.tandemforactual.api.client.setBudgetAccountNote
import app.tandemforactual.api.client.setBudgetCategoryAmount
import app.tandemforactual.api.client.setBudgetCategoryCarryover
import app.tandemforactual.api.client.setBudgetCategoryGroupNote
import app.tandemforactual.api.client.setBudgetCategoryNote
import app.tandemforactual.api.client.setBudgetMonthNote
import app.tandemforactual.api.client.setBudgetOrder
import app.tandemforactual.api.client.setBudgetType
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.flag
import app.tandemforactual.ui.core.session.goalTemplateCategoryIds
import app.tandemforactual.ui.core.session.goalTemplateSkippedIds
import app.tandemforactual.ui.core.session.optionalString
import app.tandemforactual.ui.core.session.requirePayload
import app.tandemforactual.ui.core.session.requiredAssignments
import app.tandemforactual.ui.core.session.requiredBoolean
import app.tandemforactual.ui.core.session.requiredLong
import app.tandemforactual.ui.core.session.requiredStatementItems
import app.tandemforactual.ui.core.session.requiredString
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_money_move_failed
import app.tandemforactual.ui.generated.resources.session_mutation_failed_apply_budget_template
import app.tandemforactual.ui.generated.resources.session_mutation_failed_apply_goal_templates
import app.tandemforactual.ui.generated.resources.session_mutation_failed_close_account
import app.tandemforactual.ui.generated.resources.session_mutation_failed_copy_budget_month
import app.tandemforactual.ui.generated.resources.session_mutation_failed_hold_budget_next_month
import app.tandemforactual.ui.generated.resources.session_mutation_failed_import_statement
import app.tandemforactual.ui.generated.resources.session_mutation_failed_move_account
import app.tandemforactual.ui.generated.resources.session_mutation_failed_note
import app.tandemforactual.ui.generated.resources.session_mutation_failed_rename_account
import app.tandemforactual.ui.generated.resources.session_mutation_failed_reopen_account
import app.tandemforactual.ui.generated.resources.session_mutation_failed_reset_budget_hold
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_budget_type
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_category_amount
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_category_carryover
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_order
import app.tandemforactual.ui.generated.resources.session_payee_update_failed
import kotlinx.serialization.json.JsonObject

/** What sending one queued edit produced: whether Actual applied it, and the ids Actual gave anything it created. */
internal class Dispatched(
    val moved: Boolean,
    val categoryGroupId: String? = null,
    val categoryId: String? = null,
    val payeeId: String? = null,
    val accountId: String? = null,
)

/** Sends one queued edit to Actual through the edit that matches its kind. */
internal suspend fun BudgetEditQueue.dispatch(request: QueuedBudgetReorder): Dispatched =
    when (request.kind) {
        BudgetReorderKind.CATEGORY,
        BudgetReorderKind.HIDE_CATEGORY,
        BudgetReorderKind.SHOW_CATEGORY,
        BudgetReorderKind.CREATE_CATEGORY_GROUP,
        BudgetReorderKind.RENAME_CATEGORY_GROUP,
        BudgetReorderKind.DELETE_CATEGORY_GROUP,
        BudgetReorderKind.CATEGORY_GROUP,
        BudgetReorderKind.CREATE_CATEGORY,
        BudgetReorderKind.CREATE_PAYEE,
        BudgetReorderKind.CREATE_ACCOUNT,
        BudgetReorderKind.RENAME_CATEGORY,
        BudgetReorderKind.MOVE_CATEGORY_TO_GROUP,
        BudgetReorderKind.DELETE_CATEGORY,
        BudgetReorderKind.HIDE_CATEGORY_GROUP,
        BudgetReorderKind.SHOW_CATEGORY_GROUP,
        -> sendStructureEdit(request)

        BudgetReorderKind.SET_CATEGORY_AMOUNT,
        BudgetReorderKind.SET_CATEGORY_CARRYOVER,
        BudgetReorderKind.COPY_BUDGET_MONTH,
        BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
        -> Dispatched(sendAssignmentEdit(request))

        BudgetReorderKind.APPLY_GOAL_TEMPLATES -> Dispatched(sendGoalTemplates(request))

        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH,
        BudgetReorderKind.RESET_BUDGET_HOLD,
        BudgetReorderKind.MOVE_BUDGET_MONEY,
        -> Dispatched(sendMoneyMove(request))

        BudgetReorderKind.CLOSE_ACCOUNT,
        BudgetReorderKind.RENAME_ACCOUNT,
        BudgetReorderKind.REOPEN_ACCOUNT,
        -> Dispatched(sendAccountEdit(request))

        BudgetReorderKind.SET_ORDER,
        BudgetReorderKind.MOVE_ACCOUNT,
        -> Dispatched(sendAccountOrderEdit(request))

        BudgetReorderKind.RENAME_PAYEE,
        BudgetReorderKind.MERGE_PAYEE,
        BudgetReorderKind.DELETE_PAYEE,
        BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY,
        BudgetReorderKind.IMPORT_STATEMENT,
        -> Dispatched(sendPayeeEdit(request))

        BudgetReorderKind.SET_CATEGORY_NOTE,
        BudgetReorderKind.SET_CATEGORY_GROUP_NOTE,
        BudgetReorderKind.SET_ACCOUNT_NOTE,
        BudgetReorderKind.SET_MONTH_NOTE,
        -> Dispatched(sendNote(request))

        BudgetReorderKind.SET_BUDGET_TYPE -> Dispatched(sendBudgetType(request))

        BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE,
        BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
        BudgetReorderKind.REFRESH_CATEGORY_CREATE,
        BudgetReorderKind.REFRESH_CATEGORY_RENAME,
        -> Dispatched(false)
    }

/** Category, group, payee and account structure; creating something records the id Actual gave it. */
private suspend fun BudgetEditQueue.sendStructureEdit(request: QueuedBudgetReorder): Dispatched {
    val key = request.operationId
    val password = request.encryptionPassword

    suspend fun category(
        action: String,
        target: String?,
        group: String? = null,
    ) = edits.manageBudgetCategory(request.budgetId, request.itemId, action, target, password, group, key)

    suspend fun group(
        action: String,
        name: String?,
        target: String?,
    ) = edits.manageBudgetCategoryGroup(request.budgetId, request.itemId, action, name, target, password, key)
    return when (request.kind) {
        BudgetReorderKind.CATEGORY -> {
            Dispatched(category("move", request.targetId))
        }

        BudgetReorderKind.HIDE_CATEGORY -> {
            Dispatched(category("hide", null))
        }

        BudgetReorderKind.SHOW_CATEGORY -> {
            Dispatched(category("show", null))
        }

        BudgetReorderKind.MOVE_CATEGORY_TO_GROUP -> {
            Dispatched(category("move", null, request.parentGroupId))
        }

        BudgetReorderKind.RENAME_CATEGORY -> {
            Dispatched(edits.renameBudgetCategory(request.budgetId, request.itemId, request.name.orEmpty(), password, key))
        }

        BudgetReorderKind.DELETE_CATEGORY -> {
            Dispatched(edits.deleteBudgetCategory(request.budgetId, request.itemId, request.targetId, password, key))
        }

        BudgetReorderKind.RENAME_CATEGORY_GROUP -> {
            Dispatched(group("rename", request.name, null))
        }

        BudgetReorderKind.DELETE_CATEGORY_GROUP -> {
            Dispatched(group("delete", null, request.targetId))
        }

        BudgetReorderKind.CATEGORY_GROUP -> {
            Dispatched(group("move", null, request.targetId))
        }

        BudgetReorderKind.HIDE_CATEGORY_GROUP -> {
            Dispatched(group("hide", null, null))
        }

        BudgetReorderKind.SHOW_CATEGORY_GROUP -> {
            Dispatched(group("show", null, null))
        }

        BudgetReorderKind.CREATE_CATEGORY_GROUP -> {
            edits
                .createBudgetCategoryGroup(request.budgetId, request.name.orEmpty(), request.isIncome, password, key)
                .let { Dispatched(it != null, categoryGroupId = it) }
        }

        BudgetReorderKind.CREATE_CATEGORY -> {
            edits
                .createBudgetCategory(request.budgetId, request.name.orEmpty(), request.parentGroupId.orEmpty(), password, key)
                .let { Dispatched(it != null, categoryId = it) }
        }

        BudgetReorderKind.CREATE_PAYEE -> {
            edits.createQueuedBudgetPayee(request).let { Dispatched(it != null, payeeId = it) }
        }

        BudgetReorderKind.CREATE_ACCOUNT -> {
            edits.createQueuedBudgetAccount(request).let { Dispatched(it != null, accountId = it) }
        }

        else -> {
            error("Not a structure edit: ${request.kind}")
        }
    }
}

/** Assigning money: amounts, carryover, copying a month and applying a template. */
private suspend fun BudgetEditQueue.sendAssignmentEdit(request: QueuedBudgetReorder): Boolean =
    when (request.kind) {
        BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            val payload = request.requirePayload()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_set_category_amount),
                null,
            ) {
                host.apiClient.setBudgetCategoryAmount(
                    request.budgetId,
                    request.itemId,
                    payload.requiredString("month"),
                    payload.requiredLong("amountMinor"),
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        BudgetReorderKind.SET_CATEGORY_CARRYOVER -> {
            val payload = request.requirePayload()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_set_category_carryover),
                null,
            ) {
                host.apiClient.setBudgetCategoryCarryover(
                    request.budgetId,
                    request.itemId,
                    payload.requiredString("month"),
                    payload.requiredBoolean("enabled"),
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        BudgetReorderKind.COPY_BUDGET_MONTH -> {
            val payload = request.requirePayload()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_copy_budget_month),
                null,
            ) {
                host.apiClient.copyBudgetMonth(
                    request.budgetId,
                    payload.requiredString("month"),
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        BudgetReorderKind.APPLY_BUDGET_TEMPLATE -> {
            val payload = request.requirePayload()
            val assignments = payload.requiredAssignments()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_apply_budget_template),
                null,
            ) {
                host.apiClient.applyBudgetTemplate(
                    request.budgetId,
                    payload.requiredString("month"),
                    assignments,
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        else -> {
            error("Not a AssignmentEdit edit: ${request.kind}")
        }
    }

/** Actual's "Apply budget templates", worked out again from the budget as it is when the edit is sent. */
private suspend fun BudgetEditQueue.sendGoalTemplates(request: QueuedBudgetReorder): Boolean {
    val payload = request.requirePayload()
    return host.feedback.performBudgetAction(
        request.budgetId,
        request.encryptionPassword,
        uiText(Res.string.session_mutation_failed_apply_goal_templates),
        null,
    ) {
        host.apiClient.applyBudgetGoalTemplates(
            request.budgetId,
            payload.requiredString("month"),
            payload.requiredBoolean("force"),
            payload.goalTemplateCategoryIds(),
            payload.goalTemplateSkippedIds(),
            request.encryptionPassword,
            request.operationId,
        )
    }
}

/** Holding money for next month, resetting a hold, and moving money between categories. */
private suspend fun BudgetEditQueue.sendMoneyMove(request: QueuedBudgetReorder): Boolean =
    when (request.kind) {
        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH -> {
            val payload = request.requirePayload()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_hold_budget_next_month),
                null,
            ) {
                host.apiClient.holdBudgetForNextMonth(
                    request.budgetId,
                    payload.requiredString("month"),
                    payload.requiredLong("amountMinor"),
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        BudgetReorderKind.RESET_BUDGET_HOLD -> {
            val payload = request.requirePayload()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_reset_budget_hold),
                null,
            ) {
                host.apiClient.resetBudgetHold(
                    request.budgetId,
                    payload.requiredString("month"),
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        BudgetReorderKind.MOVE_BUDGET_MONEY -> {
            val payload = request.requirePayload()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_money_move_failed),
                null,
            ) {
                host.apiClient.moveMoneyBetweenCategories(
                    request.budgetId,
                    payload.requiredString("month"),
                    payload.requiredString("fromCategoryId"),
                    payload.requiredString("toCategoryId"),
                    payload.requiredLong("amountMinor"),
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        else -> {
            error("Not a MoneyMove edit: ${request.kind}")
        }
    }

/** Closing, renaming and reopening accounts. */
private suspend fun BudgetEditQueue.sendAccountEdit(request: QueuedBudgetReorder): Boolean =
    when (request.kind) {
        BudgetReorderKind.CLOSE_ACCOUNT -> {
            val payload = request.requirePayload()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_close_account),
                null,
            ) {
                host.apiClient.closeBudgetAccount(
                    request.budgetId,
                    request.itemId,
                    payload.optionalString("transferAccountId"),
                    payload.optionalString("transferCategoryId"),
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        BudgetReorderKind.RENAME_ACCOUNT -> {
            val payload = request.requirePayload()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_rename_account),
                null,
            ) {
                host.apiClient.renameBudgetAccount(
                    request.budgetId,
                    request.itemId,
                    payload.requiredString("name"),
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        BudgetReorderKind.REOPEN_ACCOUNT -> {
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_reopen_account),
                null,
            ) {
                host.apiClient.reopenBudgetAccount(
                    request.budgetId,
                    request.itemId,
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        else -> {
            error("Not an account edit: ${request.kind}")
        }
    }

/** Reordering accounts. */
private suspend fun BudgetEditQueue.sendAccountOrderEdit(request: QueuedBudgetReorder): Boolean =
    when (request.kind) {
        BudgetReorderKind.SET_ORDER -> {
            val order =
                request.requirePayload()["order"] as? JsonObject
                    ?: throw IllegalStateException("A saved reorder could not be read.")
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_set_order),
                null,
            ) {
                host.apiClient.setBudgetOrder(
                    request.budgetId,
                    order,
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        BudgetReorderKind.MOVE_ACCOUNT -> {
            val payload = request.requirePayload()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_move_account),
                null,
            ) {
                host.apiClient.moveBudgetAccount(
                    request.budgetId,
                    request.itemId,
                    payload.optionalString("targetAccountId"),
                    request.encryptionPassword,
                    request.operationId,
                )
            }
        }

        else -> {
            error("Not an account edit: ${request.kind}")
        }
    }

/** A note saved in Actual's notes table; the item id is the category, group or account id, or the `YYYY-MM` month. */
private suspend fun BudgetEditQueue.sendNote(request: QueuedBudgetReorder): Boolean {
    val note = request.requirePayload().requiredString("note")
    val budgetId = request.budgetId
    val id = request.itemId
    val password = request.encryptionPassword
    val key = request.operationId
    val api = host.apiClient
    return host.feedback.performBudgetAction(budgetId, password, uiText(Res.string.session_mutation_failed_note), null) {
        when (request.kind) {
            BudgetReorderKind.SET_CATEGORY_GROUP_NOTE -> api.setBudgetCategoryGroupNote(budgetId, id, note, password, key)
            BudgetReorderKind.SET_ACCOUNT_NOTE -> api.setBudgetAccountNote(budgetId, id, note, password, key)
            BudgetReorderKind.SET_MONTH_NOTE -> api.setBudgetMonthNote(budgetId, id, note, password, key)
            else -> api.setBudgetCategoryNote(budgetId, id, note, password, key)
        }
    }
}

/** Switching between envelope and tracking budgeting. */
private suspend fun BudgetEditQueue.sendBudgetType(request: QueuedBudgetReorder): Boolean {
    val payload = request.requirePayload()
    return host.feedback.performBudgetAction(
        request.budgetId,
        request.encryptionPassword,
        uiText(Res.string.session_mutation_failed_set_budget_type),
        null,
    ) {
        host.apiClient.setBudgetType(
            request.budgetId,
            payload.requiredString("type"),
            request.encryptionPassword,
            request.operationId,
        )
    }
}

/** Payee changes and statement imports. */
private suspend fun BudgetEditQueue.sendPayeeEdit(request: QueuedBudgetReorder): Boolean =
    when (request.kind) {
        BudgetReorderKind.RENAME_PAYEE,
        BudgetReorderKind.MERGE_PAYEE,
        BudgetReorderKind.DELETE_PAYEE,
        BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY,
        -> {
            val payload = request.requirePayload()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_payee_update_failed),
                null,
            ) {
                host.apiClient.manageBudgetPayee(
                    request.budgetId,
                    request.itemId,
                    payload.requiredString("action"),
                    payload.optionalString("name"),
                    payload.optionalString("targetPayeeId"),
                    request.encryptionPassword,
                    payload.optionalString("categoryId"),
                    request.operationId,
                )
            }
        }

        BudgetReorderKind.IMPORT_STATEMENT -> {
            val payload = request.requirePayload()
            val imported = payload.requiredStatementItems()
            host.feedback.performBudgetAction(
                request.budgetId,
                request.encryptionPassword,
                uiText(Res.string.session_mutation_failed_import_statement),
                null,
            ) {
                host.apiClient.importBudgetAccountTransactions(
                    request.budgetId,
                    payload.requiredString("accountId"),
                    imported,
                    request.encryptionPassword,
                    request.operationId,
                    reviewed = payload.flag("reviewed"),
                )
            }
        }

        else -> {
            error("Not a PayeeEdit edit: ${request.kind}")
        }
    }
