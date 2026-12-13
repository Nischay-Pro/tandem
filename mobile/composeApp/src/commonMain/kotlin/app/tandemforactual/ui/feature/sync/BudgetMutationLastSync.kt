@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.ASSIGNED_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CARRYOVER_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_last_synced
import app.tandemforactual.ui.generated.resources.sync_mutation_last_synced_month
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

internal fun budgetCategoryAssignedMinorFromLastSync(
    mobileSession: TandemMobileSession,
    categoryId: String,
    monthId: String,
): Long? {
    val record =
        mobileSession.selectedBudgetMonthRecord?.takeIf {
            it.recordId == monthId
        } ?: return null
    val category = lastSyncedCategory(record.remoteJson, categoryId) ?: return null
    return category.longValue(BUDGETED_FIELD) ?: category.longValue(ASSIGNED_FIELD)
}

/** The category [categoryId] in a budget month as last synced, from the month's [remoteJson]. */
private fun lastSyncedCategory(
    remoteJson: String?,
    categoryId: String,
): JsonObject? {
    val month =
        remoteJson?.let { raw ->
            runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        } ?: return null
    val groups = month[CATEGORY_GROUPS_FIELD] as? JsonArray ?: return null
    return groups.firstNotNullOfOrNull { groupElement ->
        (groupElement as? JsonObject)
            ?.get(CATEGORIES_FIELD)
            ?.let { it as? JsonArray }
            ?.firstNotNullOfOrNull { categoryElement ->
                (categoryElement as? JsonObject)?.takeIf { it.stringValue(ID_FIELD) == categoryId }
            }
    }
}

internal fun budgetCategoryCarryoverFromLastSync(
    mobileSession: TandemMobileSession,
    categoryId: String,
    monthId: String,
): Boolean? {
    val record =
        mobileSession.selectedBudgetMonthRecord?.takeIf {
            it.recordId == monthId
        } ?: return null
    val category = lastSyncedCategory(record.remoteJson, categoryId) ?: return null
    return category.booleanValue(CARRYOVER_FIELD) ?: category.booleanValue("rollover")
}

@Composable
internal fun budgetMutationLastSyncedAssignment(
    mutation: QueuedBudgetReorder?,
    operation: OutboxOperationEntity?,
    state: AppState,
    mobileSession: TandemMobileSession,
): String? {
    if (
        mutation?.kind != BudgetReorderKind.SET_CATEGORY_AMOUNT ||
        operation?.status != REJECTED_STATUS ||
        operation.lastErrorCode != INVALID_REQUEST_ERROR_CODE
    ) {
        return null
    }
    val monthId = mutationPayload(mutation)?.stringValue(MONTH_FIELD) ?: return null
    val monthRecord =
        mobileSession.selectedBudgetMonthRecord?.takeIf {
            it.budgetId == operation.budgetId && it.recordId == monthId
        } ?: return null
    val category = lastSyncedCategory(monthRecord.remoteJson, mutation.itemId) ?: return null
    val amount = category.longValue(BUDGETED_FIELD) ?: category.longValue(ASSIGNED_FIELD) ?: 0L
    val period = budgetMutationMonthLabel(monthId)
    return when (period) {
        null -> stringResource(Res.string.sync_mutation_last_synced, state.maskedCurrency(amount))
        else -> stringResource(Res.string.sync_mutation_last_synced_month, period, state.maskedCurrency(amount))
    }
}
