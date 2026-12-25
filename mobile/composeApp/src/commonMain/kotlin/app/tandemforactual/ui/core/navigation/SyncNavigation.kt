package app.tandemforactual.ui.core.navigation

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState

internal fun openNeedsReview(
    state: AppState,
    navigation: AppNavigation,
    transactionReview: OutboxOperationEntity?,
    scheduleReview: OutboxOperationEntity?,
    budgetMutationReview: OutboxOperationEntity?,
    scheduleBudgetReplaced: Boolean = false,
): Boolean =
    when {
        transactionReview != null -> {
            state.selectedConflictOperationId = transactionReview.operationId
            navigation.open(if (transactionReview.status == CONFLICT_STATUS) AppRoute.CONFLICT_REVIEW else AppRoute.UNCERTAIN_WRITE)
            true
        }

        scheduleReview != null -> {
            openScheduleChange(state, navigation, scheduleReview, scheduleBudgetReplaced)
            true
        }

        budgetMutationReview != null -> {
            state.selectedConflictOperationId = budgetMutationReview.operationId
            navigation.open(AppRoute.UNCERTAIN_WRITE)
            true
        }

        else -> {
            false
        }
    }

/** A rejected or unconfirmed schedule change gets its own review; one still waiting or stale is settled in the Schedules list. */
internal fun scheduleChangeOpensList(
    operation: OutboxOperationEntity,
    budgetReplaced: Boolean,
): Boolean = !budgetReplaced && operation.status !in setOf(REJECTED_STATUS, UNCERTAIN_STATUS)

/** Opens the Schedules list for [operation] when that is where it is settled, else the change's own review. */
internal fun openScheduleChange(
    state: AppState,
    navigation: AppNavigation,
    operation: OutboxOperationEntity,
    budgetReplaced: Boolean,
) {
    if (scheduleChangeOpensList(operation, budgetReplaced)) {
        state.pendingScheduleToOpenId = operation.recordId
        navigation.open(AppRoute.SCHEDULES)
    } else {
        state.selectedConflictOperationId = operation.operationId
        navigation.open(AppRoute.UNCERTAIN_WRITE)
    }
}
