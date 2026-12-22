package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.SCOPES_FIELD
import app.tandemforactual.ui.core.format.UiText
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
import app.tandemforactual.ui.generated.resources.session_mutation_failed_reset_income_carryover
import app.tandemforactual.ui.generated.resources.session_mutation_failed_restore_category
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_budget_type
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_category_amount
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_category_carryover
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_order
import app.tandemforactual.ui.generated.resources.session_mutation_failed_set_payee_default_category
import app.tandemforactual.ui.generated.resources.session_reorder_failed
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import org.jetbrains.compose.resources.StringResource

internal enum class BudgetReorderKind(
    val failureMessage: StringResource,
) {
    CATEGORY(Res.string.session_reorder_failed),
    CATEGORY_GROUP(Res.string.session_reorder_failed),
    HIDE_CATEGORY(Res.string.session_mutation_failed_category_visibility),
    SHOW_CATEGORY(Res.string.session_mutation_failed_category_visibility),
    CREATE_CATEGORY_GROUP(Res.string.session_mutation_failed_create_category_group),
    REFRESH_CATEGORY_GROUP_CREATE(Res.string.session_mutation_failed_refresh_category_group_create),
    RENAME_CATEGORY_GROUP(Res.string.session_mutation_failed_rename_category_group),
    REFRESH_CATEGORY_GROUP_RENAME(Res.string.session_mutation_failed_rename_category_group),
    CREATE_CATEGORY(Res.string.session_mutation_failed_create_category),
    REFRESH_CATEGORY_CREATE(Res.string.session_mutation_failed_create_category),
    RENAME_CATEGORY(Res.string.session_mutation_failed_rename_category),
    REFRESH_CATEGORY_RENAME(Res.string.session_mutation_failed_rename_category),
    MOVE_CATEGORY_TO_GROUP(Res.string.session_mutation_failed_move_category_to_group),
    DELETE_CATEGORY(Res.string.session_mutation_failed_delete_category),
    RESTORE_CATEGORY(Res.string.session_mutation_failed_restore_category),
    DELETE_CATEGORY_GROUP(Res.string.session_mutation_failed_delete_category_group),
    HIDE_CATEGORY_GROUP(Res.string.session_mutation_failed_category_group_visibility),
    SHOW_CATEGORY_GROUP(Res.string.session_mutation_failed_category_group_visibility),
    CREATE_PAYEE(Res.string.session_mutation_failed_create_payee),
    SET_CATEGORY_AMOUNT(Res.string.session_mutation_failed_set_category_amount),
    SET_CATEGORY_CARRYOVER(Res.string.session_mutation_failed_set_category_carryover),
    COPY_BUDGET_MONTH(Res.string.session_mutation_failed_copy_budget_month),
    APPLY_BUDGET_TEMPLATE(Res.string.session_mutation_failed_apply_budget_template),
    APPLY_GOAL_TEMPLATES(Res.string.session_mutation_failed_apply_goal_templates),
    HOLD_BUDGET_NEXT_MONTH(Res.string.session_mutation_failed_hold_budget_next_month),
    RESET_BUDGET_HOLD(Res.string.session_mutation_failed_reset_budget_hold),
    RESET_INCOME_CARRYOVER(Res.string.session_mutation_failed_reset_income_carryover),
    MOVE_BUDGET_MONEY(Res.string.session_mutation_failed_move_budget_money),
    CREATE_ACCOUNT(Res.string.session_mutation_failed_create_account),
    CLOSE_ACCOUNT(Res.string.session_mutation_failed_close_account),
    RENAME_ACCOUNT(Res.string.session_mutation_failed_rename_account),
    REOPEN_ACCOUNT(Res.string.session_mutation_failed_reopen_account),
    MOVE_ACCOUNT(Res.string.session_mutation_failed_move_account),
    RENAME_PAYEE(Res.string.session_mutation_failed_rename_payee),
    MERGE_PAYEE(Res.string.session_mutation_failed_merge_payee),
    DELETE_PAYEE(Res.string.session_mutation_failed_delete_payee),
    SET_PAYEE_DEFAULT_CATEGORY(Res.string.session_mutation_failed_set_payee_default_category),
    SET_CATEGORY_NOTE(Res.string.session_mutation_failed_note),
    SET_CATEGORY_GROUP_NOTE(Res.string.session_mutation_failed_note),
    SET_ACCOUNT_NOTE(Res.string.session_mutation_failed_note),
    SET_MONTH_NOTE(Res.string.session_mutation_failed_note),
    IMPORT_STATEMENT(Res.string.session_mutation_failed_import_statement),
    SET_BUDGET_TYPE(Res.string.session_mutation_failed_set_budget_type),

    /** One request that saves every folded reorder draft (see [BudgetReorderQueueState.foldOrderDrafts]). */
    SET_ORDER(Res.string.session_mutation_failed_set_order),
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
    /** When the person made this edit, by this device's clock; null on one saved before Tandem kept it. */
    val editedAtEpochMs: Long? = null,
    /** The edit this one takes back, when it's an undo. */
    val undoes: String? = null,
)

/** Which edit a new one is: its own [operationId], and the edit it [undoes], if any. */
internal data class EditIdentity(
    val operationId: String = Uuid.random().toString(),
    val undoes: String? = null,
)

internal data class BudgetReorderStatus(
    val pendingCount: Int = 0,
    val message: UiText? = null,
    val warning: Boolean = false,
    val optimisticOrder: List<String>? = null,
)

internal fun budgetReorderFailureMessage(): UiText = uiText(Res.string.session_reorder_failed)

internal fun budgetMutationFailureMessage(kind: BudgetReorderKind): UiText = uiText(kind.failureMessage)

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

internal val REFRESH_FAILED_MESSAGE = uiText(Res.string.session_budget_action_refresh_failed)

/** Reorder kinds that are held on the device and sent together in one request. */
private val batchableOrderKinds =
    setOf(BudgetReorderKind.CATEGORY, BudgetReorderKind.CATEGORY_GROUP, BudgetReorderKind.MOVE_ACCOUNT)

/** A reorder that waits on the device until the next flush. A move without a starting order is sent on its own. */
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
            }?.get(SCOPES_FIELD)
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
