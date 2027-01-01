package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.downloadAgainMayDropChanges
import app.tandemforactual.api.client.setAsideCopyMayHoldChanges

/**
 * Budgets whose copy here holds changes Actual never got: [waiting] ones their server could still take, and [stranded]
 * ones it no longer has the budget for. [unknown] copies can't say, because no sync has confirmed anything since an update
 * or they can't be read.
 */
internal class ChangedCopies(
    val waiting: Set<String>,
    val stranded: Set<String>,
    val unknown: Set<String>,
)

internal suspend fun TandemMobileSession.changedCopies(budgetIds: Set<String>): ChangedCopies {
    val gone = goneFromServer(budgetIds)
    val changes = budgetIds.associateWith { copyOnlyChanges(it, null) }.filterValues { it == null || it.count > 0 }
    val certain = changes.filterValues { it?.exact == true }.keys
    return ChangedCopies(waiting = certain - gone, stranded = certain intersect gone, unknown = changes.keys - certain)
}

/** Whether deleting [budgetId] could lose changes, waiting here or only in its copy; true when that can't be checked. */
internal suspend fun TandemMobileSession.mayLoseChanges(budgetId: String): Boolean =
    recoverExpected({ hasUnsentChanges(setOf(budgetId)) || copiesMaybeUnsent(setOf(budgetId)).isNotEmpty() }) { true }

/** The budgets among [budgetIds] whose copy may hold changes nothing else has. Locked ones are left to [lockedCopies]. */
internal suspend fun TandemMobileSession.copiesMaybeUnsent(budgetIds: Set<String>): Set<String> {
    val changed = changedCopies(budgetIds)
    return changed.stranded + changed.unknown - lockedCopies(budgetIds)
}

/** The budgets among [budgetIds] with a copy set aside earlier that may hold changes Actual never got. */
internal suspend fun TandemMobileSession.earlierCopiesWithChanges(budgetIds: Set<String>): Set<String> =
    budgetIds.filterTo(mutableSetOf()) { id -> recoverExpected({ apiClient.setAsideCopyMayHoldChanges(id) }) { true } }

/** Whether downloading [budgetId] again may delete a set aside copy's changes; true when that can't be checked. */
internal suspend fun TandemMobileSession.downloadAgainDropsChanges(budgetId: String): Boolean =
    recoverExpected({ apiClient.downloadAgainMayDropChanges(budgetId) }) { true }

/** The signed-in server says nothing about budgets from other servers or sign-ins. */
internal suspend fun TandemMobileSession.goneFromServer(budgetIds: Set<String>): Set<String> {
    val replaced = budgetIds.filterTo(mutableSetOf()) { it in replacedBudgets }
    return if (replaced.isEmpty()) replaced else replaced - budgetsFromOtherServers()
}
