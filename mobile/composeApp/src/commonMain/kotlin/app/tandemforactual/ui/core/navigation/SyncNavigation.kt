package app.tandemforactual.ui.core.navigation

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.session.waitsForNewerChoice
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

/**
 * Opens the schedule [operation] changes, or the change itself when its [budgetReplaced] and it can only be removed, or
 * when it waits for a choice between it and a newer one.
 */
internal fun openScheduleChange(
    state: AppState,
    navigation: AppNavigation,
    operation: OutboxOperationEntity,
    budgetReplaced: Boolean,
) {
    if (budgetReplaced || operation.waitsForNewerChoice()) {
        state.selectedConflictOperationId = operation.operationId
        navigation.open(AppRoute.UNCERTAIN_WRITE)
    } else {
        state.pendingScheduleToOpenId = operation.recordId
        navigation.open(AppRoute.SCHEDULES)
    }
}
