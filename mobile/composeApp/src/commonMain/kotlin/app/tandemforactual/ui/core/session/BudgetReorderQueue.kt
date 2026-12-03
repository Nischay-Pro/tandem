package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_action_refresh_failed
import app.tandemforactual.ui.generated.resources.session_mutation_failed_apply_budget_template
import app.tandemforactual.ui.generated.resources.session_mutation_failed_apply_goal_templates
import app.tandemforactual.ui.generated.resources.session_mutation_failed_category_group_visibility
import app.tandemforactual.ui.generated.resources.session_mutation_failed_category_visibility
import app.tandemforactual.ui.generated.resources.session_mutation_failed_close_account
import app.tandemforactual.ui.generated.resources.session_mutation_failed_copy_budget_month
import app.tandemforactual.ui.generated.resources.session_mutation_failed_create_account
import app.tandemforactual.ui.generated.resources.session_mutation_failed_create_category
import app.tandemforactual.ui.generated.resources.session_mutation_failed_create_category_group
import app.tandemforactual.ui.generated.resources.session_mutation_failed_create_payee
import app.tandemforactual.ui.generated.resources.session_mutation_failed_delete_category
import app.tandemforactual.ui.generated.resources.session_mutation_failed_delete_category_group
import app.tandemforactual.ui.generated.resources.session_mutation_failed_delete_payee
import app.tandemforactual.ui.generated.resources.session_mutation_failed_hold_budget_next_month
import app.tandemforactual.ui.generated.resources.session_mutation_failed_import_statement
import app.tandemforactual.ui.generated.resources.session_mutation_failed_merge_payee
import app.tandemforactual.ui.generated.resources.session_mutation_failed_move_account
import app.tandemforactual.ui.generated.resources.session_mutation_failed_move_budget_money
import app.tandemforactual.ui.generated.resources.session_mutation_failed_move_category_to_group
import app.tandemforactual.ui.generated.resources.session_mutation_failed_note
import app.tandemforactual.ui.generated.resources.session_mutation_failed_refresh_category_group_create
import app.tandemforactual.ui.generated.resources.session_mutation_failed_rename_account
import app.tandemforactual.ui.generated.resources.session_mutation_failed_rename_category
import app.tandemforactual.ui.generated.resources.session_mutation_failed_rename_category_group
import app.tandemforactual.ui.generated.resources.session_mutation_failed_rename_payee
import app.tandemforactual.ui.generated.resources.session_mutation_failed_reopen_account
import app.tandemforactual.ui.generated.resources.session_mutation_failed_reset_budget_hold
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_budget_type
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_category_amount
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_category_carryover
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_order
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_payee_default_category
import app.tandemforactual.ui.generated.resources.session_mutation_hidden_category_missing
import app.tandemforactual.ui.generated.resources.session_mutation_idempotency_key_reused
import app.tandemforactual.ui.generated.resources.session_mutation_invalid_request
import app.tandemforactual.ui.generated.resources.session_mutation_operation_in_progress
import app.tandemforactual.ui.generated.resources.session_mutation_operation_rejected
import app.tandemforactual.ui.generated.resources.session_mutation_operation_uncertain
import app.tandemforactual.ui.generated.resources.session_mutation_reorder_rejected
import app.tandemforactual.ui.generated.resources.session_mutation_send_interrupted
import app.tandemforactual.ui.generated.resources.session_mutation_this_category
import app.tandemforactual.ui.generated.resources.session_mutation_this_item
import app.tandemforactual.ui.generated.resources.session_mutation_unexpected
import app.tandemforactual.ui.generated.resources.session_reorder_failed
import app.tandemforactual.ui.generated.resources.session_saved_not_refreshed
import app.tandemforactual.ui.generated.resources.sync_mutation_pending
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_queued
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_sending
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.StringResource

internal const val BUDGET_GROUP_ORDER_SCOPE = "category-groups"

internal fun isRetryableBudgetMutationStatus(httpStatus: Int?): Boolean =
    httpStatus == 408 || httpStatus == 425 || httpStatus == 429 || (httpStatus != null && httpStatus in 500..599)

internal fun isSignInFailureStatus(httpStatus: Int?): Boolean = httpStatus == 401 || httpStatus == 403

internal fun shouldKeepBudgetMutationQueued(httpStatus: Int?): Boolean =
    httpStatus == null ||
        isRetryableBudgetMutationStatus(httpStatus)

internal enum class BudgetMutationFailureDisposition {
    OPERATION_IN_PROGRESS,
    OPERATION_UNCERTAIN,
    OPERATION_REJECTED,
    IDEMPOTENCY_KEY_REUSED,
    RESULT_UNAVAILABLE,
    INPUT_REJECTED,

    /**
     * The app stopped while a request was in flight, so this device never saw the server's answer.
     * The server journals maintenance requests by idempotency key, so resending with the same key
     * either applies the change once or returns the earlier outcome.
     */
    SEND_INTERRUPTED,
    REVIEW,
}

/** Local outbox code written when a `sending` entry is found after the app process restarts. */
internal const val SEND_INTERRUPTED_ERROR_CODE = "process-restarted-during-send"

internal fun budgetMutationFailureDisposition(errorCode: String?): BudgetMutationFailureDisposition =
    when (errorCode) {
        SEND_INTERRUPTED_ERROR_CODE -> BudgetMutationFailureDisposition.SEND_INTERRUPTED
        "operation_in_progress" -> BudgetMutationFailureDisposition.OPERATION_IN_PROGRESS
        "operation_uncertain" -> BudgetMutationFailureDisposition.OPERATION_UNCERTAIN
        "operation_rejected" -> BudgetMutationFailureDisposition.OPERATION_REJECTED
        "idempotency_key_reused" -> BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED
        "operation_result_unavailable" -> BudgetMutationFailureDisposition.RESULT_UNAVAILABLE
        "invalid_request" -> BudgetMutationFailureDisposition.INPUT_REJECTED
        else -> BudgetMutationFailureDisposition.REVIEW
    }

internal fun budgetMutationFailureMessage(errorCode: String?): UiText =
    when (errorCode) {
        "idempotency_key_reused" -> uiText(Res.string.session_mutation_idempotency_key_reused)
        "operation_in_progress" -> uiText(Res.string.session_mutation_operation_in_progress)
        SEND_INTERRUPTED_ERROR_CODE -> uiText(Res.string.session_mutation_send_interrupted)
        "operation_uncertain" -> uiText(Res.string.session_mutation_operation_uncertain)
        "operation_rejected" -> uiText(Res.string.session_mutation_operation_rejected)
        "operation_result_unavailable" -> uiText(Res.string.session_saved_not_refreshed)
        "invalid_request" -> uiText(Res.string.session_mutation_invalid_request)
        else -> uiText(Res.string.session_mutation_unexpected)
    }

internal fun budgetMutationFailureMessage(
    errorCode: String?,
    kind: BudgetReorderKind?,
    itemName: String?,
): UiText =
    when {
        errorCode == "invalid_request" && isBudgetOrderMutation(kind) -> {
            val name = itemName?.takeIf(String::isNotBlank)?.asUiText() ?: uiText(Res.string.session_mutation_this_item)
            uiText(Res.string.session_mutation_reorder_rejected, name)
        }

        errorCode == "invalid_request" && kind == BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            val categoryName = itemName?.takeIf(String::isNotBlank)?.asUiText() ?: uiText(Res.string.session_mutation_this_category)
            uiText(Res.string.session_mutation_hidden_category_missing, categoryName)
        }

        else -> {
            budgetMutationFailureMessage(errorCode)
        }
    }

internal fun isBudgetOrderMutation(kind: BudgetReorderKind?): Boolean =
    kind in
        setOf(
            BudgetReorderKind.CATEGORY,
            BudgetReorderKind.CATEGORY_GROUP,
            BudgetReorderKind.MOVE_CATEGORY_TO_GROUP,
            BudgetReorderKind.MOVE_ACCOUNT,
        )

internal fun isRejectedBudgetOrderRequest(
    errorCode: String?,
    kind: BudgetReorderKind?,
): Boolean = errorCode == "invalid_request" && isBudgetOrderMutation(kind)

internal fun budgetMutationStatusLabel(status: String): StringResource =
    when (status) {
        "conflict" -> Res.string.sync_needs_review
        "uncertain" -> Res.string.sync_uncertain_heading_unknown
        "rejected" -> Res.string.sync_rejected_title
        "queued" -> Res.string.sync_uncertain_heading_queued
        "sending" -> Res.string.sync_uncertain_heading_sending
        else -> Res.string.sync_mutation_pending
    }

internal fun budgetMutationRetryNeedsNewKey(errorCode: String?): Boolean =
    budgetMutationFailureDisposition(errorCode) in
        setOf(
            BudgetMutationFailureDisposition.OPERATION_REJECTED,
            BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED,
            BudgetMutationFailureDisposition.INPUT_REJECTED,
        )

internal fun budgetMutationCanRetry(errorCode: String?): Boolean =
    budgetMutationFailureDisposition(errorCode) in
        setOf(
            BudgetMutationFailureDisposition.OPERATION_IN_PROGRESS,
            BudgetMutationFailureDisposition.SEND_INTERRUPTED,
            BudgetMutationFailureDisposition.OPERATION_REJECTED,
            BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED,
            BudgetMutationFailureDisposition.INPUT_REJECTED,
        )

internal fun budgetMutationRequiresActualCheck(errorCode: String?): Boolean =
    budgetMutationFailureDisposition(errorCode) in
        setOf(
            BudgetMutationFailureDisposition.OPERATION_UNCERTAIN,
            BudgetMutationFailureDisposition.REVIEW,
        )

/** Returns null when replay is unsafe or the result must be refreshed first. */
internal fun budgetMutationRequestForRetry(
    request: QueuedBudgetReorder,
    errorCode: String?,
    replacementOperationId: String,
): QueuedBudgetReorder? =
    when (budgetMutationFailureDisposition(errorCode)) {
        BudgetMutationFailureDisposition.OPERATION_IN_PROGRESS,
        BudgetMutationFailureDisposition.SEND_INTERRUPTED,
        -> request

        BudgetMutationFailureDisposition.OPERATION_REJECTED,
        BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED,
        BudgetMutationFailureDisposition.INPUT_REJECTED,
        -> request.copy(operationId = replacementOperationId)

        BudgetMutationFailureDisposition.OPERATION_UNCERTAIN,
        BudgetMutationFailureDisposition.RESULT_UNAVAILABLE,
        BudgetMutationFailureDisposition.REVIEW,
        -> null
    }

internal fun budgetMutationNeedsRefresh(errorCode: String?): Boolean =
    budgetMutationFailureDisposition(errorCode) == BudgetMutationFailureDisposition.RESULT_UNAVAILABLE

internal fun shouldCompleteBudgetMutationAfterOutcome(
    mutationApplied: Boolean,
    refreshFailedAfterMutation: Boolean,
    resultUnavailable: Boolean,
    resultRefreshSucceeded: Boolean,
): Boolean =
    mutationApplied ||
        refreshFailedAfterMutation ||
        (resultUnavailable && resultRefreshSucceeded)

internal enum class BudgetReorderKind {
    CATEGORY,
    CATEGORY_GROUP,
    HIDE_CATEGORY,
    SHOW_CATEGORY,
    CREATE_CATEGORY_GROUP,
    REFRESH_CATEGORY_GROUP_CREATE,
    RENAME_CATEGORY_GROUP,
    REFRESH_CATEGORY_GROUP_RENAME,
    CREATE_CATEGORY,
    REFRESH_CATEGORY_CREATE,
    RENAME_CATEGORY,
    REFRESH_CATEGORY_RENAME,
    MOVE_CATEGORY_TO_GROUP,
    DELETE_CATEGORY,
    DELETE_CATEGORY_GROUP,
    HIDE_CATEGORY_GROUP,
    SHOW_CATEGORY_GROUP,
    CREATE_PAYEE,
    SET_CATEGORY_AMOUNT,
    SET_CATEGORY_CARRYOVER,
    COPY_BUDGET_MONTH,
    APPLY_BUDGET_TEMPLATE,
    APPLY_GOAL_TEMPLATES,
    HOLD_BUDGET_NEXT_MONTH,
    RESET_BUDGET_HOLD,
    MOVE_BUDGET_MONEY,
    CREATE_ACCOUNT,
    CLOSE_ACCOUNT,
    RENAME_ACCOUNT,
    REOPEN_ACCOUNT,
    MOVE_ACCOUNT,
    RENAME_PAYEE,
    MERGE_PAYEE,
    DELETE_PAYEE,
    SET_PAYEE_DEFAULT_CATEGORY,
    SET_CATEGORY_NOTE,
    SET_CATEGORY_GROUP_NOTE,
    SET_ACCOUNT_NOTE,
    SET_MONTH_NOTE,
    IMPORT_STATEMENT,
    SET_BUDGET_TYPE,

    /** One request that saves every folded reorder draft (see [BudgetReorderQueueState.foldOrderDrafts]). */
    SET_ORDER,
}

internal data class QueuedBudgetReorder(
    val budgetId: String,
    val scopeId: String,
    val kind: BudgetReorderKind,
    val itemId: String,
    val targetId: String?,
    val desiredOrder: List<String>,
    val encryptionPassword: String?,
    /**
     * For a reorder draft: the server order shown before the user started this
     * burst of reordering. The server merges `baseOrder -> desiredOrder` into the
     * live order, so reorders from other devices are kept.
     */
    val baseOrder: List<String> = emptyList(),
    val name: String? = null,
    val isIncome: Boolean = false,
    val parentGroupId: String? = null,
    val refreshOnly: Boolean = false,
    val refreshBeforeSend: Boolean = false,
    val requiresEncryptionPassword: Boolean = false,
    val payloadJson: String? = null,
    val operationId: String = Uuid.random().toString(),
)

internal data class BudgetReorderStatus(
    val pendingCount: Int = 0,
    val message: UiText? = null,
    val warning: Boolean = false,
    val optimisticOrder: List<String>? = null,
)

internal fun budgetReorderFailureMessage(): UiText = uiText(Res.string.session_reorder_failed)

internal fun budgetMutationFailureMessage(kind: BudgetReorderKind): UiText =
    when (kind) {
        BudgetReorderKind.CATEGORY, BudgetReorderKind.CATEGORY_GROUP -> {
            budgetReorderFailureMessage()
        }

        BudgetReorderKind.HIDE_CATEGORY, BudgetReorderKind.SHOW_CATEGORY -> {
            uiText(Res.string.session_mutation_failed_category_visibility)
        }

        BudgetReorderKind.CREATE_CATEGORY_GROUP -> {
            uiText(Res.string.session_mutation_failed_create_category_group)
        }

        BudgetReorderKind.RENAME_CATEGORY_GROUP -> {
            uiText(Res.string.session_mutation_failed_rename_category_group)
        }

        BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME -> {
            uiText(Res.string.session_mutation_failed_rename_category_group)
        }

        BudgetReorderKind.CREATE_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_CREATE -> {
            uiText(
                Res.string.session_mutation_failed_create_category,
            )
        }

        BudgetReorderKind.RENAME_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_RENAME -> {
            uiText(
                Res.string.session_mutation_failed_rename_category,
            )
        }

        BudgetReorderKind.MOVE_CATEGORY_TO_GROUP -> {
            uiText(Res.string.session_mutation_failed_move_category_to_group)
        }

        BudgetReorderKind.DELETE_CATEGORY -> {
            uiText(Res.string.session_mutation_failed_delete_category)
        }

        BudgetReorderKind.DELETE_CATEGORY_GROUP -> {
            uiText(Res.string.session_mutation_failed_delete_category_group)
        }

        BudgetReorderKind.HIDE_CATEGORY_GROUP -> {
            uiText(Res.string.session_mutation_failed_category_group_visibility)
        }

        BudgetReorderKind.SHOW_CATEGORY_GROUP -> {
            uiText(Res.string.session_mutation_failed_category_group_visibility)
        }

        BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE -> {
            uiText(Res.string.session_mutation_failed_refresh_category_group_create)
        }

        BudgetReorderKind.CREATE_PAYEE -> {
            uiText(Res.string.session_mutation_failed_create_payee)
        }

        BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            uiText(Res.string.session_mutation_failed_set_category_amount)
        }

        BudgetReorderKind.SET_CATEGORY_CARRYOVER -> {
            uiText(Res.string.session_mutation_failed_set_category_carryover)
        }

        BudgetReorderKind.COPY_BUDGET_MONTH -> {
            uiText(Res.string.session_mutation_failed_copy_budget_month)
        }

        BudgetReorderKind.APPLY_BUDGET_TEMPLATE -> {
            uiText(Res.string.session_mutation_failed_apply_budget_template)
        }

        BudgetReorderKind.APPLY_GOAL_TEMPLATES -> {
            uiText(Res.string.session_mutation_failed_apply_goal_templates)
        }

        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH -> {
            uiText(Res.string.session_mutation_failed_hold_budget_next_month)
        }

        BudgetReorderKind.RESET_BUDGET_HOLD -> {
            uiText(Res.string.session_mutation_failed_reset_budget_hold)
        }

        BudgetReorderKind.MOVE_BUDGET_MONEY -> {
            uiText(Res.string.session_mutation_failed_move_budget_money)
        }

        BudgetReorderKind.CREATE_ACCOUNT -> {
            uiText(Res.string.session_mutation_failed_create_account)
        }

        BudgetReorderKind.CLOSE_ACCOUNT -> {
            uiText(Res.string.session_mutation_failed_close_account)
        }

        BudgetReorderKind.RENAME_ACCOUNT -> {
            uiText(Res.string.session_mutation_failed_rename_account)
        }

        BudgetReorderKind.REOPEN_ACCOUNT -> {
            uiText(Res.string.session_mutation_failed_reopen_account)
        }

        BudgetReorderKind.MOVE_ACCOUNT -> {
            uiText(Res.string.session_mutation_failed_move_account)
        }

        BudgetReorderKind.RENAME_PAYEE -> {
            uiText(Res.string.session_mutation_failed_rename_payee)
        }

        BudgetReorderKind.MERGE_PAYEE -> {
            uiText(Res.string.session_mutation_failed_merge_payee)
        }

        BudgetReorderKind.DELETE_PAYEE -> {
            uiText(Res.string.session_mutation_failed_delete_payee)
        }

        BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY -> {
            uiText(Res.string.session_mutation_failed_set_payee_default_category)
        }

        BudgetReorderKind.SET_CATEGORY_NOTE, BudgetReorderKind.SET_CATEGORY_GROUP_NOTE -> {
            uiText(Res.string.session_mutation_failed_note)
        }

        BudgetReorderKind.SET_ACCOUNT_NOTE, BudgetReorderKind.SET_MONTH_NOTE -> {
            uiText(Res.string.session_mutation_failed_note)
        }

        BudgetReorderKind.IMPORT_STATEMENT -> {
            uiText(Res.string.session_mutation_failed_import_statement)
        }

        BudgetReorderKind.SET_BUDGET_TYPE -> {
            uiText(Res.string.session_mutation_failed_set_budget_type)
        }

        BudgetReorderKind.SET_ORDER -> {
            uiText(Res.string.session_mutation_failed_set_order)
        }
    }

internal fun optimisticBudgetOrder(
    itemIds: List<String>,
    queuedMoves: List<QueuedBudgetReorder>,
): List<String> =
    queuedMoves.fold(itemIds) { order, move ->
        val itemIndex = order.indexOf(move.itemId)
        if (itemIndex < 0) {
            order
        } else {
            val withoutItem = order.toMutableList().apply { removeAt(itemIndex) }
            val targetIndex = move.targetId?.let(withoutItem::indexOf)?.takeIf { it >= 0 } ?: withoutItem.size
            withoutItem.apply { add(targetIndex, move.itemId) }
        }
    }

internal fun budgetOrderForScreen(
    serverOrder: List<String>,
    status: BudgetReorderStatus,
    queuedMoves: List<QueuedBudgetReorder>,
): List<String> = status.optimisticOrder ?: optimisticBudgetOrder(serverOrder, queuedMoves)

internal fun shouldShowBudgetCreateAction(
    isLiveBudget: Boolean,
    isReordering: Boolean,
): Boolean = isLiveBudget && !isReordering

internal fun budgetReorderStatusKey(
    budgetId: String,
    scopeId: String,
): String = "$budgetId::$scopeId"

internal fun categoryVisibilityKey(
    budgetId: String,
    categoryId: String,
): String = "$budgetId::$categoryId"

internal fun QueuedBudgetReorder.replaceGroupId(
    budgetId: String,
    previousId: String,
    nextId: String,
): QueuedBudgetReorder =
    if (this.budgetId != budgetId) {
        this
    } else {
        copy(
            itemId = if (itemId == previousId) nextId else itemId,
            targetId = if (targetId == previousId) nextId else targetId,
            parentGroupId = if (parentGroupId == previousId) nextId else parentGroupId,
            desiredOrder = desiredOrder.map { if (it == previousId) nextId else it },
            baseOrder = baseOrder.map { if (it == previousId) nextId else it },
        )
    }

internal fun QueuedBudgetReorder.replaceCategoryId(
    budgetId: String,
    previousId: String,
    nextId: String,
): QueuedBudgetReorder =
    if (this.budgetId != budgetId) {
        this
    } else {
        copy(
            itemId = if (itemId == previousId) nextId else itemId,
            targetId = if (targetId == previousId) nextId else targetId,
            desiredOrder = desiredOrder.map { if (it == previousId) nextId else it },
            baseOrder = baseOrder.map { if (it == previousId) nextId else it },
        )
    }

internal fun Map<String, String>.remapKey(
    oldKey: String,
    newKey: String,
): Map<String, String> = get(oldKey)?.let { value -> this - oldKey + (newKey to value) } ?: this

internal fun Map<String, Boolean>.remapBooleanKey(
    oldKey: String,
    newKey: String,
): Map<String, Boolean> = get(oldKey)?.let { value -> this - oldKey + (newKey to value) } ?: this

internal fun Set<String>.remapId(
    oldId: String,
    newId: String,
): Set<String> = if (oldId in this) (this - oldId) + newId else this

/** Scope suffix for the separately listed hidden categories of a group. */
internal const val HIDDEN_CATEGORY_SCOPE_SUFFIX = "::hidden"

/** Status scope for a batched reorder; the lists it covers are named in its payload. */
internal const val ORDER_BATCH_SCOPE = "order-batch"

internal val REFRESH_FAILED_MESSAGE = uiText(Res.string.session_budget_action_refresh_failed)

/** Reorder kinds that are held on the device and sent together in one request. */
private val batchableOrderKinds =
    setOf(BudgetReorderKind.CATEGORY, BudgetReorderKind.CATEGORY_GROUP, BudgetReorderKind.MOVE_ACCOUNT)

/** A reorder that waits on the device until the next flush. Older moves without a starting order are sent one by one. */
internal fun QueuedBudgetReorder.isOrderDraft(): Boolean = kind in batchableOrderKinds && baseOrder.isNotEmpty()

/** The lists a [BudgetReorderKind.SET_ORDER] entry covers. */
internal fun QueuedBudgetReorder.orderBatchScopes(): List<String> =
    if (kind != BudgetReorderKind.SET_ORDER) {
        emptyList()
    } else {
        payloadJson
            ?.let {
                runCatching {
                    kotlinx.serialization.json.Json
                        .parseToJsonElement(it)
                        .jsonObject
                }.getOrNull()
            }?.get("scopes")
            ?.let { it as? JsonArray }
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            .orEmpty()
    }

/**
 * Makes `base` and `order` contain the same items. Items that appeared since the
 * user started (for example, a new category) are placed in `base` where they sit
 * in `order`, so the server treats them as not moved. Items that disappeared are dropped.
 */
internal fun normalizeOrderChange(
    base: List<String>,
    order: List<String>,
): Pair<List<String>, List<String>> {
    val orderSet = order.toSet()
    val normalizedBase = base.filter { it in orderSet }.distinct().toMutableList()
    val baseSet = normalizedBase.toMutableSet()
    order.forEachIndexed { index, id ->
        if (id in baseSet) return@forEachIndexed
        val previous = order.subList(0, index).lastOrNull { it in baseSet }
        val insertAt = previous?.let { normalizedBase.indexOf(it) + 1 } ?: 0
        normalizedBase.add(insertAt, id)
        baseSet.add(id)
    }
    return normalizedBase to order.distinct()
}

internal val budgetOrderKinds =
    setOf(
        BudgetReorderKind.CATEGORY,
        BudgetReorderKind.CATEGORY_GROUP,
        BudgetReorderKind.HIDE_CATEGORY,
        BudgetReorderKind.SHOW_CATEGORY,
        BudgetReorderKind.CREATE_CATEGORY_GROUP,
        BudgetReorderKind.CREATE_CATEGORY,
    )

internal fun encodeBudgetReorderQueue(state: BudgetReorderQueueState): String =
    buildJsonObject {
        put("waitingForConnection", state.waitingForConnection)
        put(
            "moves",
            buildJsonArray {
                state.moves.forEach { move ->
                    add(
                        buildJsonObject {
                            put("budgetId", move.budgetId)
                            put("operationId", move.operationId)
                            put("scopeId", move.scopeId)
                            put("kind", move.kind.name)
                            put("itemId", move.itemId)
                            put("targetId", move.targetId?.let(::JsonPrimitive) ?: JsonNull)
                            put("desiredOrder", buildJsonArray { move.desiredOrder.forEach { add(JsonPrimitive(it)) } })
                            put("baseOrder", buildJsonArray { move.baseOrder.forEach { add(JsonPrimitive(it)) } })
                            put("name", move.name?.let(::JsonPrimitive) ?: JsonNull)
                            put("isIncome", move.isIncome)
                            put("parentGroupId", move.parentGroupId?.let(::JsonPrimitive) ?: JsonNull)
                            put("refreshOnly", move.refreshOnly)
                            put("refreshBeforeSend", move.refreshBeforeSend)
                            put("requiresEncryptionPassword", move.requiresEncryptionPassword || move.encryptionPassword != null)
                            put("payloadJson", move.payloadJson?.let(::JsonPrimitive) ?: JsonNull)
                        },
                    )
                }
            },
        )
        put("categoryGroupIdAliases", encodeAliases(state.categoryGroupIdAliases))
        put("categoryIdAliases", encodeAliases(state.categoryIdAliases))
    }.toString()

internal fun encodeBudgetReorderQueueMetadata(state: BudgetReorderQueueState): String =
    buildJsonObject {
        put("waitingForConnection", state.waitingForConnection)
        put("categoryGroupIdAliases", encodeAliases(state.categoryGroupIdAliases))
        put("categoryIdAliases", encodeAliases(state.categoryIdAliases))
        put("operationOrder", buildJsonArray { state.moves.forEach { add(JsonPrimitive(it.operationId)) } })
    }.toString()

internal fun decodeBudgetReorderQueueOperationOrder(encoded: String?): List<String> =
    encoded
        ?.let {
            runCatching {
                (
                    kotlinx.serialization.json.Json
                        .parseToJsonElement(it)
                        .jsonObject["operationOrder"] as? JsonArray
                )?.mapNotNull { value -> (value as? JsonPrimitive)?.contentOrNull }
                    .orEmpty()
            }.getOrNull()
        }.orEmpty()

internal fun <T> orderBudgetMutationQueueItems(
    items: List<T>,
    operationOrder: List<String>,
    operationId: (T) -> String,
    createdAtEpochMs: (T) -> Long,
): List<T> {
    val sequenceById = operationOrder.withIndex().associate { it.value to it.index }
    return items.sortedWith(
        compareBy<T> { sequenceById[operationId(it)] ?: Int.MAX_VALUE }
            .thenBy(createdAtEpochMs)
            .thenBy(operationId),
    )
}

internal fun decodeBudgetReorderQueue(encoded: String?): BudgetReorderQueueState {
    val body =
        encoded?.let {
            runCatching {
                kotlinx.serialization.json.Json
                    .parseToJsonElement(it)
                    .jsonObject
            }.getOrNull()
        }
            ?: return BudgetReorderQueueState()
    val moves =
        (body["moves"] as? JsonArray)
            ?.mapNotNull { element ->
                val move = element as? JsonObject ?: return@mapNotNull null
                val budgetId = move.queueString("budgetId") ?: return@mapNotNull null
                val scopeId = move.queueString("scopeId") ?: return@mapNotNull null
                val kind =
                    move.queueString("kind")?.let { runCatching { BudgetReorderKind.valueOf(it) }.getOrNull() } ?: return@mapNotNull null
                val itemId = move.queueString("itemId") ?: return@mapNotNull null
                QueuedBudgetReorder(
                    budgetId = budgetId,
                    scopeId = scopeId,
                    kind = kind,
                    itemId = itemId,
                    targetId = move.queueString("targetId"),
                    desiredOrder = (move["desiredOrder"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
                    encryptionPassword = null,
                    baseOrder = (move["baseOrder"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
                    name = move.queueString("name"),
                    isIncome = move["isIncome"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: false,
                    parentGroupId = move.queueString("parentGroupId"),
                    refreshOnly = move["refreshOnly"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: false,
                    refreshBeforeSend = move["refreshBeforeSend"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: false,
                    requiresEncryptionPassword = move["requiresEncryptionPassword"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: false,
                    payloadJson = move.queueString("payloadJson"),
                    operationId = move.queueString("operationId") ?: Uuid.random().toString(),
                )
            }.orEmpty()
    val reconstructed = moves.fold(BudgetReorderQueueState()) { current, move -> current.enqueue(move) }
    return reconstructed.copy(
        categoryGroupIdAliases = decodeAliases(body["categoryGroupIdAliases"]),
        categoryIdAliases = decodeAliases(body["categoryIdAliases"]),
        waitingForConnection = (body["waitingForConnection"] as? JsonPrimitive)?.booleanOrNull ?: false,
    )
}

private fun encodeAliases(aliases: Map<String, String>): JsonArray =
    buildJsonArray {
        aliases.forEach { (localId, serverId) ->
            add(
                buildJsonObject {
                    put("localId", localId)
                    put("serverId", serverId)
                },
            )
        }
    }

private fun decodeAliases(value: kotlinx.serialization.json.JsonElement?): Map<String, String> =
    (value as? JsonArray)
        ?.mapNotNull { element ->
            val alias = element as? JsonObject ?: return@mapNotNull null
            val localId = alias.queueString("localId") ?: return@mapNotNull null
            val serverId = alias.queueString("serverId") ?: return@mapNotNull null
            localId to serverId
        }?.toMap()
        .orEmpty()

private fun JsonObject.queueString(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
