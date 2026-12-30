package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.createBudgetPayee
import app.tandemforactual.api.client.createBudgetRule
import app.tandemforactual.api.client.manageBudgetRule
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.latestCategoryForPayee
import app.tandemforactual.ui.core.ACTION_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.DEFAULT_CATEGORY_ACTION
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.LOCAL_PAYEE_ID_PREFIX
import app.tandemforactual.ui.core.MAX_NAME_LENGTH
import app.tandemforactual.ui.core.MERGE_ACTION
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.RENAME_ACTION
import app.tandemforactual.ui.core.TARGET_PAYEE_ID_FIELD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.enqueueIfMissing
import app.tandemforactual.ui.core.session.notOwnerMessage
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.defaultCategoryRulesByPayee
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_action_wrong_account
import app.tandemforactual.ui.generated.resources.session_open_budget_first
import app.tandemforactual.ui.generated.resources.session_payee_add_failed
import app.tandemforactual.ui.generated.resources.session_payee_change_unsupported
import app.tandemforactual.ui.generated.resources.session_payee_merge_target_required
import app.tandemforactual.ui.generated.resources.session_payee_name_required
import app.tandemforactual.ui.generated.resources.session_payee_name_too_long
import app.tandemforactual.ui.generated.resources.session_rule_add_failed
import app.tandemforactual.ui.generated.resources.session_rule_delete_failed
import app.tandemforactual.ui.generated.resources.session_rule_needs_connection
import app.tandemforactual.ui.generated.resources.session_rule_save_failed
import app.tandemforactual.ui.generated.resources.session_saved_will_sync
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal suspend fun BudgetEdits.createBudgetPayee(
    budgetId: String,
    name: String,
    encryptionPassword: String?,
): String? {
    val messageOwner = host.feedback.currentBudgetActionMessageOwner
    val cleanName = name.trim()
    if (refusesNewPayee(budgetId, cleanName, messageOwner)) return null
    val existingId = host.payeeRecords.firstOrNull { it.recordName()?.equals(cleanName, ignoreCase = true) == true }?.recordId
    return existingId ?: queueNewPayee(budgetId, cleanName, encryptionPassword, messageOwner)
}

private suspend fun BudgetEdits.refusesNewPayee(
    budgetId: String,
    cleanName: String,
    messageOwner: AppRouteEntry?,
): Boolean {
    when {
        cleanName.isBlank() -> {
            host.feedback.budgetActionMessage = uiText(Res.string.session_payee_name_required)
        }

        cleanName.length > MAX_NAME_LENGTH -> {
            host.feedback.budgetActionMessage = uiText(Res.string.session_payee_name_too_long)
        }

        host.refuseWriteInReadOnlyMode() -> {
            host.feedback.budgetActionMessage = host.transactionWriteMessage
        }

        budgetId.isBlank() -> {
            host.feedback.budgetActionMessage = uiText(Res.string.session_open_budget_first)
        }

        !host.isCurrentIdentityCacheOwner() -> {
            host.feedback.setBudgetActionMessage(
                host.notOwnerMessage(uiText(Res.string.session_budget_action_wrong_account)),
                ownerRoute = messageOwner,
            )
        }

        else -> {
            return false
        }
    }
    return true
}

private suspend fun BudgetEdits.queueNewPayee(
    budgetId: String,
    cleanName: String,
    encryptionPassword: String?,
    messageOwner: AppRouteEntry?,
): String? {
    val localPayeeId = "$LOCAL_PAYEE_ID_PREFIX${Uuid.random()}"
    val queued =
        queue.persistBudgetReorderQueueMutation { queue ->
            queue.enqueueIfMissing(
                QueuedBudgetReorder(
                    budgetId = budgetId,
                    scopeId = "payees",
                    kind = BudgetReorderKind.CREATE_PAYEE,
                    itemId = localPayeeId,
                    targetId = null,
                    desiredOrder = emptyList(),
                    encryptionPassword = encryptionPassword,
                    name = cleanName,
                ),
            )
        }
    if (!queued) return null
    host.replacePayeeRecords(queue.payeeRecordsWithPendingCreates(budgetId, host.storedPayeeRecords))
    if (!host.isServerReachable) {
        host.feedback.setBudgetActionMessage(
            uiText(Res.string.session_saved_will_sync),
            InlineMessageKind.INFO,
            messageOwner,
        )
    }
    queue.retryQueuedBudgetReorders()
    return localPayeeId
}

internal suspend fun BudgetEdits.manageBudgetPayee(
    budgetId: String,
    payeeId: String,
    action: String,
    name: String?,
    targetPayeeId: String?,
    encryptionPassword: String?,
    categoryId: String? = null,
): Boolean {
    val cleanName = name?.trim()
    val kind = payeeChangeKind(action)
    if (refusesPayeeChange(action, kind, cleanName, payeeId, targetPayeeId) || kind == null) return false
    return queue.enqueueOfflineBudgetMutation(
        budgetId = budgetId,
        kind = kind,
        itemId = payeeId,
        scopeId = "payees",
        payload =
            buildJsonObject {
                put(ACTION_FIELD, action)
                cleanName?.let { put(NAME_FIELD, it) }
                targetPayeeId?.let { put(TARGET_PAYEE_ID_FIELD, it) }
                categoryId?.let { put(CATEGORY_ID_FIELD, it) }
            },
        encryptionPassword = encryptionPassword,
        name = cleanName,
    )
}

private fun payeeChangeKind(action: String): BudgetReorderKind? =
    when (action) {
        RENAME_ACTION -> BudgetReorderKind.RENAME_PAYEE
        MERGE_ACTION -> BudgetReorderKind.MERGE_PAYEE
        DELETE_ACTION -> BudgetReorderKind.DELETE_PAYEE
        DEFAULT_CATEGORY_ACTION -> BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY
        else -> null
    }

private fun BudgetEdits.refusesPayeeChange(
    action: String,
    kind: BudgetReorderKind?,
    cleanName: String?,
    payeeId: String,
    targetPayeeId: String?,
): Boolean {
    val refusal =
        when {
            action == RENAME_ACTION && cleanName.isNullOrBlank() -> {
                Res.string.session_payee_name_required
            }

            cleanName != null && cleanName.length > MAX_NAME_LENGTH -> {
                Res.string.session_payee_name_too_long
            }

            action == MERGE_ACTION && (targetPayeeId.isNullOrBlank() || targetPayeeId == payeeId) -> {
                Res.string.session_payee_merge_target_required
            }

            kind == null -> {
                Res.string.session_payee_change_unsupported
            }

            else -> {
                null
            }
        }
    refusal?.let { host.feedback.budgetActionMessage = uiText(it) }
    return refusal != null
}

internal suspend fun BudgetEdits.createQueuedBudgetPayee(request: QueuedBudgetReorder): String? {
    val name = request.name ?: return null
    var createdId: String? = null
    val saved =
        host.feedback.performBudgetAction(
            budgetId = request.budgetId,
            encryptionPassword = request.encryptionPassword,
            failureMessage = uiText(Res.string.session_payee_add_failed),
            messageOwner = null,
        ) {
            createdId =
                host.apiClient.createBudgetPayee(
                    budgetId = request.budgetId,
                    name = name,
                    encryptionPassword = request.encryptionPassword,
                    idempotencyKeyOverride = request.operationId,
                )
        }
    return createdId.takeIf { saved || host.feedback.budgetActionWasAppliedButRefreshFailed }
}

/** The payee's default-category rule, or else the category last used with this payee. */
internal suspend fun BudgetEdits.suggestedCategoryForPayee(
    budgetId: String,
    payeeId: String,
    budgetRules: List<BudgetRecordEntity> = host.ruleRecords,
): String? {
    if (budgetId.isBlank() || payeeId.isBlank()) return null
    defaultCategoryRulesByPayee(budgetRules)[payeeId]?.singleOrNull()?.let { return it }
    return host.repository?.latestCategoryForPayee(budgetId, payeeId)
}

internal suspend fun BudgetEdits.createBudgetRule(
    budgetId: String,
    rule: JsonObject,
    encryptionPassword: String?,
): Boolean =
    host.feedback.performBudgetAction(
        budgetId,
        encryptionPassword,
        uiText(Res.string.session_rule_add_failed),
        offlineMessage = uiText(Res.string.session_rule_needs_connection),
    ) {
        host.apiClient.createBudgetRule(budgetId, rule, encryptionPassword)
    }

internal suspend fun BudgetEdits.editBudgetRule(
    budgetId: String,
    ruleId: String,
    rule: JsonObject,
    encryptionPassword: String?,
): Boolean =
    host.feedback.performBudgetAction(
        budgetId,
        encryptionPassword,
        uiText(Res.string.session_rule_save_failed),
        offlineMessage = uiText(Res.string.session_rule_needs_connection),
    ) {
        host.apiClient.manageBudgetRule(budgetId, ruleId, EDIT_ACTION, rule, encryptionPassword)
    }

internal suspend fun BudgetEdits.deleteBudgetRule(
    budgetId: String,
    ruleId: String,
    encryptionPassword: String?,
): Boolean =
    host.feedback.performBudgetAction(
        budgetId,
        encryptionPassword,
        uiText(Res.string.session_rule_delete_failed),
        offlineMessage = uiText(Res.string.session_rule_needs_connection),
    ) {
        host.apiClient.manageBudgetRule(budgetId, ruleId, DELETE_ACTION, null, encryptionPassword)
    }
