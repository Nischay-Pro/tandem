package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.listBudgets
import app.tandemforactual.api.client.readActualLoginMethods
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.ownerServerUrl
import app.tandemforactual.ui.core.ADDRESS_UNREACHABLE_ERROR_CODE
import app.tandemforactual.ui.core.OLD_SERVER_CHECK_MILLIS
import app.tandemforactual.ui.core.SERVER_TIMEOUT_ERROR_CODE
import app.tandemforactual.ui.core.SERVER_UNAVAILABLE_ERROR_CODE
import kotlinx.coroutines.withTimeoutOrNull

private val NO_ACTUAL_SERVER_ERRORS =
    setOf(ADDRESS_UNREACHABLE_ERROR_CODE, SERVER_TIMEOUT_ERROR_CODE, SERVER_UNAVAILABLE_ERROR_CODE)

/**
 * The budgets among [erase] whose changes erasing would lose and nothing can send any more, because their own server can't
 * be reached or no longer has them. Null when a server that still answers could take some, so nothing may be erased yet.
 * Budgets already [approved] aren't checked with their server again. [previousSession] is the sign-in being left.
 */
internal suspend fun TandemMobileSession.lostChanges(
    store: AppPreferencesStore,
    erase: Set<String>,
    previousSession: String?,
    approved: Set<String> = emptySet(),
): Set<String>? {
    val unsent = budgetsWithUnsentChanges(erase)
    val open = unsent - approved
    val servers = if (open.isEmpty()) emptyMap() else budgetServerMap()
    val active = store.activeServer()
    val sendable =
        open.groupBy { servers[it] ?: active }.any { (owner, ids) ->
            val url = owner?.let(::ownerServerUrl)
            val local = localServerAddress.takeIf { url != null && it.isNotBlank() && sameServer(url, active?.let(::ownerServerUrl)) }
            url == null || canStillTake(listOfNotNull(url, local), ids, previousSession.takeIf { owner == active })
        }
    return if (sendable) null else unsent + changedCopies(erase).stranded
}

/**
 * Whether the server at one of [addresses] answers and may still have any of [budgetIds]. Only [ownSession], the sign-in
 * they were saved under, can say it doesn't: anyone else's list leaves out budgets they can't open.
 */
private suspend fun TandemMobileSession.canStillTake(
    addresses: List<String>,
    budgetIds: List<String>,
    ownSession: String?,
): Boolean =
    if (ownSession == null) {
        addresses.any { address -> newServerClient().use { it.answersAt(address) } }
    } else {
        newServerClient().use { own ->
            val restored = expectedResult { own.restoreStoredSession(ownSession) }.isSuccess
            val answers = own.answersAt(addresses.first())
            val listed = if (restored && answers) expectedResult { own.listBudgets() }.getOrNull() else null
            when {
                listed != null -> listed.any { it.budgetId in budgetIds }
                answers -> true
                else -> canStillTake(addresses.drop(1), budgetIds, ownSession = null)
            }
        }
    }

private suspend fun TandemApiClient.answersAt(serverUrl: String): Boolean {
    val answer = withTimeoutOrNull(OLD_SERVER_CHECK_MILLIS) { expectedResult { readActualLoginMethods(serverUrl) } } ?: return false
    val failure = answer.exceptionOrNull() ?: return true
    return (failure as? TandemApiException)?.errorCode !in NO_ACTUAL_SERVER_ERRORS
}
