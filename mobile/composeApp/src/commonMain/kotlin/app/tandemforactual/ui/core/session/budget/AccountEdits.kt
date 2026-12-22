package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.createBudgetAccount
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.deleteAccountKind
import app.tandemforactual.ui.core.ACCOUNTS_SCOPE
import app.tandemforactual.ui.core.ACCOUNT_GROUP_ID_FIELD
import app.tandemforactual.ui.core.BALANCE_FIELD
import app.tandemforactual.ui.core.MAX_NAME_LENGTH
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.OFFBUDGET_FIELD
import app.tandemforactual.ui.core.TARGET_ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.TRANSFER_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.enqueueIfMissing
import app.tandemforactual.ui.core.session.enqueueOrderDraft
import app.tandemforactual.ui.core.session.isOrderDraft
import app.tandemforactual.ui.core.session.longValue
import app.tandemforactual.ui.core.session.notOwnerMessage
import app.tandemforactual.ui.core.session.optionalString
import app.tandemforactual.ui.core.session.requirePayload
import app.tandemforactual.ui.core.session.rewriteAccountIds
import app.tandemforactual.ui.core.session.stringValue
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_account_add_failed
import app.tandemforactual.ui.generated.resources.session_account_name_required
import app.tandemforactual.ui.generated.resources.session_account_name_too_long
import app.tandemforactual.ui.generated.resources.session_budget_action_wrong_account
import kotlin.uuid.Uuid
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal suspend fun BudgetEdits.createBudgetAccount(
    budgetId: String,
    name: String,
    offbudget: Boolean,
    accountGroupId: String?,
    encryptionPassword: String?,
    kind: AccountKind? = null,
    balanceMinor: Long = 0L,
): Boolean {
    val cleanName = name.trim()
    if (cleanName.isBlank()) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_account_name_required)
        return false
    }
    if (cleanName.length > MAX_NAME_LENGTH) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_account_name_too_long)
        return false
    }
    val localAccountId = "local-account-${Uuid.random()}"
    kind?.let { host.planning.saveAccountKind(budgetId, localAccountId, it) }
    val queued =
        queue.enqueueOfflineBudgetMutation(
            budgetId = budgetId,
            kind = BudgetReorderKind.CREATE_ACCOUNT,
            itemId = localAccountId,
            scopeId = ACCOUNTS_SCOPE,
            payload =
                buildJsonObject {
                    put(NAME_FIELD, cleanName)
                    put(OFFBUDGET_FIELD, offbudget)
                    put(ACCOUNT_GROUP_ID_FIELD, accountGroupId?.let(::JsonPrimitive) ?: JsonNull)
                    put(BALANCE_FIELD, balanceMinor)
                },
            encryptionPassword = encryptionPassword,
            name = cleanName,
        )
    if (!queued && kind != null) host.planning.planningStore(budgetId)?.deleteAccountKind(localAccountId)
    return queued
}

internal suspend fun BudgetEdits.closeBudgetAccount(
    budgetId: String,
    accountId: String,
    transferAccountId: String?,
    transferCategoryId: String?,
    encryptionPassword: String?,
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.CLOSE_ACCOUNT,
        accountId,
        ACCOUNTS_SCOPE,
        buildJsonObject {
            put(TRANSFER_ACCOUNT_ID_FIELD, transferAccountId?.let(::JsonPrimitive) ?: JsonNull)
            put(TRANSFER_CATEGORY_ID_FIELD, transferCategoryId?.let(::JsonPrimitive) ?: JsonNull)
        },
        encryptionPassword,
    )

internal suspend fun BudgetEdits.renameBudgetAccount(
    budgetId: String,
    accountId: String,
    name: String,
    encryptionPassword: String?,
): Boolean {
    val cleanName = name.trim()
    if (cleanName.isBlank()) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_account_name_required)
        return false
    }
    if (cleanName.length > MAX_NAME_LENGTH) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_account_name_too_long)
        return false
    }
    return queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.RENAME_ACCOUNT,
        accountId,
        ACCOUNTS_SCOPE,
        buildJsonObject { put(NAME_FIELD, cleanName) },
        encryptionPassword,
        cleanName,
    )
}

internal suspend fun BudgetEdits.reopenBudgetAccount(
    budgetId: String,
    accountId: String,
    encryptionPassword: String?,
): Boolean =
    queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.REOPEN_ACCOUNT,
        accountId,
        ACCOUNTS_SCOPE,
        buildJsonObject {},
        encryptionPassword,
    )

internal suspend fun BudgetEdits.moveBudgetAccount(
    budgetId: String,
    accountId: String,
    targetAccountId: String?,
    encryptionPassword: String?,
    desiredOrder: List<String>,
    baseOrder: List<String>,
): Boolean {
    val payload = buildJsonObject { put(TARGET_ACCOUNT_ID_FIELD, targetAccountId?.let(::JsonPrimitive) ?: JsonNull) }
    if (budgetId.isBlank() || accountId.isBlank() || host.refuseWriteInReadOnlyMode()) return false
    if (!host.isCurrentIdentityCacheOwner()) {
        host.feedback.budgetActionMessage = host.notOwnerMessage(uiText(Res.string.session_budget_action_wrong_account))
        return false
    }
    return queue
        .persistBudgetReorderQueueMutation { queue ->
            val move =
                QueuedBudgetReorder(
                    budgetId = budgetId,
                    scopeId = ACCOUNTS_SCOPE,
                    kind = BudgetReorderKind.MOVE_ACCOUNT,
                    itemId = accountId,
                    targetId = targetAccountId,
                    desiredOrder = desiredOrder,
                    encryptionPassword = encryptionPassword,
                    baseOrder = baseOrder,
                    payloadJson = payload.toString(),
                )
            if (move.isOrderDraft()) queue.enqueueOrderDraft(move) else queue.enqueueIfMissing(move)
        }.also { queued -> if (queued) queue.noteOrderDraftQueued() }
}

internal suspend fun BudgetEdits.createQueuedBudgetAccount(request: QueuedBudgetReorder): String? {
    val payload = request.requirePayload()
    val name = payload.stringValue(NAME_FIELD) ?: request.name ?: return null
    var createdId: String? = null
    val saved =
        host.feedback.performBudgetAction(
            budgetId = request.budgetId,
            encryptionPassword = request.encryptionPassword,
            failureMessage = uiText(Res.string.session_account_add_failed),
            messageOwner = null,
        ) {
            createdId =
                host.apiClient.createBudgetAccount(
                    budgetId = request.budgetId,
                    name = name,
                    offbudget = payload.booleanValue(OFFBUDGET_FIELD) ?: false,
                    accountGroupId = payload.optionalString(ACCOUNT_GROUP_ID_FIELD),
                    encryptionPassword = request.encryptionPassword,
                    idempotencyKeyOverride = request.operationId,
                    balance = payload.longValue(BALANCE_FIELD) ?: 0L,
                )
        }
    return createdId.takeIf { saved || host.feedback.budgetActionWasAppliedButRefreshFailed }
}

internal suspend fun BudgetEdits.remapQueuedAccountReferences(
    createOperationId: String,
    temporaryAccountId: String,
    actualAccountId: String,
) {
    queue.budgetQueuePersistenceMutex.withLock {
        val next =
            queue.budgetReorderQueueState.copy(
                moves =
                    queue.budgetReorderQueueState.moves.map { move ->
                        if (move.operationId == createOperationId) {
                            move
                        } else {
                            move.copy(
                                itemId = if (move.itemId == temporaryAccountId) actualAccountId else move.itemId,
                                targetId = if (move.targetId == temporaryAccountId) actualAccountId else move.targetId,
                                payloadJson =
                                    move.payloadJson?.let { payload ->
                                        runCatching {
                                            rewriteAccountIds(
                                                Json.parseToJsonElement(payload),
                                                temporaryAccountId,
                                                actualAccountId,
                                            ).toString()
                                        }.getOrNull() ?: payload
                                    },
                            )
                        }
                    },
            )
        queue.persistBudgetReorderQueueNow(next)
        queue.budgetReorderQueueState = next
    }
}
