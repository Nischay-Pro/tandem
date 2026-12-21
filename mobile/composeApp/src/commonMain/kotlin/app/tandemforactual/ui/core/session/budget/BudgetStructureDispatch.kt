package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.RENAME_ACTION
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.feedback.deferringRefreshWhen

internal suspend fun BudgetEditQueue.sendCategoryEdit(request: QueuedBudgetReorder): Boolean {
    val key = request.operationId
    val password = request.encryptionPassword

    suspend fun category(
        action: String,
        target: String?,
        group: String? = null,
    ) = edits.manageBudgetCategory(request.budgetId, request.itemId, action, target, password, group, key)
    return when (request.kind) {
        BudgetReorderKind.CATEGORY -> {
            category("move", request.targetId)
        }

        BudgetReorderKind.HIDE_CATEGORY -> {
            category("hide", null)
        }

        BudgetReorderKind.SHOW_CATEGORY -> {
            category("show", null)
        }

        BudgetReorderKind.MOVE_CATEGORY_TO_GROUP -> {
            category("move", null, request.parentGroupId)
        }

        BudgetReorderKind.RENAME_CATEGORY -> {
            edits.renameBudgetCategory(
                request.budgetId,
                request.itemId,
                request.name.orEmpty(),
                password,
                key,
            )
        }

        BudgetReorderKind.DELETE_CATEGORY -> {
            deferringRefreshWhen({ restoreQueuedBehind(request) }) {
                edits.deleteBudgetCategory(request.budgetId, request.itemId, request.targetId, password, key)
            }
        }

        BudgetReorderKind.RESTORE_CATEGORY -> {
            edits.restoreBudgetCategory(request.budgetId, request.itemId, password)
        }

        else -> {
            error("Not a category edit: ${request.kind}")
        }
    }
}

/** Undo was tapped while [delete] was being sent: its restore is queued, so refreshing between the two would flash the delete. */
private fun BudgetEditQueue.restoreQueuedBehind(delete: QueuedBudgetReorder): Boolean =
    budgetReorderQueue.moves.any {
        it.kind == BudgetReorderKind.RESTORE_CATEGORY && it.budgetId == delete.budgetId && it.itemId == delete.itemId
    }

internal suspend fun BudgetEditQueue.sendCategoryGroupEdit(request: QueuedBudgetReorder): Boolean {
    suspend fun group(
        action: String,
        name: String?,
        target: String?,
    ) = edits.manageBudgetCategoryGroup(
        request.budgetId,
        request.itemId,
        action,
        name,
        target,
        request.encryptionPassword,
        request.operationId,
    )
    return when (request.kind) {
        BudgetReorderKind.RENAME_CATEGORY_GROUP -> group(RENAME_ACTION, request.name, null)
        BudgetReorderKind.DELETE_CATEGORY_GROUP -> group(DELETE_ACTION, null, request.targetId)
        BudgetReorderKind.CATEGORY_GROUP -> group("move", null, request.targetId)
        BudgetReorderKind.HIDE_CATEGORY_GROUP -> group("hide", null, null)
        BudgetReorderKind.SHOW_CATEGORY_GROUP -> group("show", null, null)
        else -> error("Not a category group edit: ${request.kind}")
    }
}

internal suspend fun BudgetEditQueue.sendCreate(request: QueuedBudgetReorder): Dispatched {
    val key = request.operationId
    val password = request.encryptionPassword
    return when (request.kind) {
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
            error("Not a create: ${request.kind}")
        }
    }
}
