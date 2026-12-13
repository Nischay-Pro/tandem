package app.tandemforactual.ui.core.navigation

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState

internal fun openNeedsReview(
    state: AppState,
    navigation: AppNavigation,
    transactionReview: OutboxOperationEntity?,
    scheduleReview: OutboxOperationEntity?,
    budgetMutationReview: OutboxOperationEntity?,
): Boolean =
    when {
        transactionReview != null -> {
            state.selectedConflictOperationId = transactionReview.operationId
            navigation.open(if (transactionReview.status == CONFLICT_STATUS) AppRoute.CONFLICT_REVIEW else AppRoute.UNCERTAIN_WRITE)
            true
        }

        scheduleReview != null -> {
            state.pendingScheduleToOpenId = scheduleReview.recordId
            navigation.open(AppRoute.SCHEDULES)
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
