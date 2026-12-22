package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.BudgetAccess
import app.tandemforactual.api.client.budgetAccess
import app.tandemforactual.data.store.SignInKind
import app.tandemforactual.data.store.budgetsOfOtherPeople
import app.tandemforactual.data.store.ownerKind
import app.tandemforactual.data.store.ownerPerson
import app.tandemforactual.data.store.personId
import app.tandemforactual.data.store.signInKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [preferences] name the owner to compare with, who may not be active yet. */
internal suspend fun TandemMobileSession.otherOwners(
    preferences: Map<String, String>,
    person: AuthenticatedDevice,
): OtherOwners {
    val others = budgetsOfOtherPeople(preferences)
    val apart = others.isNotEmpty() && signInKind(person.principalId) != SignInKind.SHARED
    return OtherOwners(others, person, if (apart) apiClient.budgetAccess(personId(person.principalId)) else null)
}

/**
 * The budgets in [found] that are safe to give to its person without asking. All of them on a server without separate
 * people. Otherwise never one a person was recorded for, even if they are gone, and the rest as [isTheirs] decides.
 * [continuing] when the sign-in they were used under is this same one.
 */
internal suspend fun TandemMobileSession.budgetsToClaim(
    found: OtherOwners,
    continuing: Boolean,
): Set<String> {
    val access = found.access ?: return found.others.keys
    return found.others
        .filterValues { ownerPerson(it) == null }
        .filter { (budgetId, owner) ->
            when {
                found.onlyPerson -> true
                continuing && ownerKind(owner) == SignInKind.SHARED -> found.continues(budgetId, access)
                found.signIn == SignInKind.API_KEY -> false
                else -> isTheirs(budgetId, owner, access)
            }
        }.keys
}

/** Whether the same saved sign-in goes on using [budgetId]; an admin's list also holds budgets other people own. */
private fun OtherOwners.continues(
    budgetId: String,
    access: BudgetAccess,
): Boolean =
    when (budgetId) {
        !in access.listed -> budgetId in person.budgetIds
        else -> signIn == SignInKind.API_KEY || passwordAccount || budgetId in access.granted || budgetId in access.unowned
    }

private suspend fun TandemMobileSession.isTheirs(
    budgetId: String,
    owner: String,
    access: BudgetAccess,
): Boolean =
    when (budgetId) {
        !in access.granted, in access.unowned -> false
        !in access.shared -> true
        else -> ownerKind(owner) == SignInKind.SHARED && !holdsPrivateData(budgetId)
    }

/** Whether [budgetId]'s copy here may hold something the server doesn't: waiting edits, plans, or a locked vault. */
private suspend fun TandemMobileSession.holdsPrivateData(budgetId: String): Boolean =
    hasUnsentChanges(setOf(budgetId)) ||
        listOfNotNull(mainStorage, budgetStorage)
            .flatMap { it.database.planningRecordDao().deviceOnlyRecords() }
            .any { it.budgetId == budgetId } ||
        withContext(Dispatchers.Default) { budgetVault?.let { it.hasStore(budgetId) || budgetId in it.setAsideBudgetIds } == true }
