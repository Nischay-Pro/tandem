package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.BudgetAccess
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetAccess
import app.tandemforactual.api.client.listBudgets
import app.tandemforactual.api.client.readSignedInPerson
import app.tandemforactual.api.client.usePerson
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.SignInKind
import app.tandemforactual.data.store.budgetsOfOtherPeople
import app.tandemforactual.data.store.ownerKind
import app.tandemforactual.data.store.personId
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.data.store.signInAs
import app.tandemforactual.data.store.signInKind
import app.tandemforactual.ui.core.IDENTITY_MISMATCH_ERROR_CODE
import kotlinx.coroutines.sync.withLock

/** Records who a sign-in from before Tandem told people apart belongs to, with the budgets that are theirs. */
internal suspend fun TandemMobileSession.confirmPerson() {
    personMutex.withLock {
        val signedIn = authenticatedDevice?.takeUnless { it.personConfirmed } ?: return
        val person = apiClient.readSignedInPerson(signedIn)
        if (authenticatedDevice != signedIn) return
        val store = preferencesStore
        val previousOwner = signedInBudgetCacheOwner()
        if (store != null && previousOwner != null) {
            claimLocalBudgets(previousOwner)
            val owner = serverIdentity(apiClient.currentServerUrl.orEmpty(), person.principalId)
            val signedInAs = store.read() + (AppPreferencesStore.ACTIVE_SERVER_KEY to owner)
            store.signInAs(owner, budgetsToClaim(signedInAs, person, continuing = true))
        }
        apiClient.usePerson(person)
        authenticatedDevice = person
        persistCurrentSession()
        loadCachedBudgets()
    }
}

internal suspend fun TandemMobileSession.confirmPersonOwns(budgetId: String) {
    confirmPerson()
    if (!mayShowBudget(budgetId)) throw TandemApiException(IDENTITY_MISMATCH_ERROR_CODE)
}

/** The server's budgets this person may open here, after taking over saved ones that are clearly theirs. */
internal suspend fun TandemMobileSession.openableBudgets(): List<BudgetCatalogItem> {
    confirmPerson()
    val listed = apiClient.listBudgets()
    val store = preferencesStore
    val signedIn = authenticatedDevice
    if (store == null || signedIn == null) return listed
    val claims = budgetsToClaim(readSettingsPatiently { store.read() }, signedIn, continuing = false)
    if (claims.isNotEmpty()) claimBudgets(claims)
    val others = readSettingsPatiently { budgetsOfOtherPeople(store.read()) }
    heldBudgets =
        listed.mapNotNull { budget ->
            others[budget.budgetId]?.let { HeldBudget(budget, ownerUnknown = ownerKind(it) != SignInKind.PERSON) }
        }
    return listed.filter { it.budgetId !in others }
}

/** Takes over a budget whose owner nobody recorded, once the person has said it's theirs. */
internal suspend fun TandemMobileSession.claimHeldBudget(held: HeldBudget) {
    if (!held.ownerUnknown) return
    recoverExpected({ claimBudgets(setOf(held.budget.budgetId)) }) {}
    loadBudgets()
}

private suspend fun TandemMobileSession.claimBudgets(budgetIds: Set<String>) {
    val owner = signedInBudgetCacheOwner() ?: return
    preferencesStore?.signInAs(owner, budgetIds)
    loadCachedBudgets()
}

/**
 * Saved budgets of this server under another owner that are safe to give to [person]. All of them on a server without
 * separate people. Otherwise never a named person's, only those nobody's name was recorded for, as [isTheirs] decides.
 * [continuing] when the sign-in they were used under is this same one.
 */
private suspend fun TandemMobileSession.budgetsToClaim(
    preferences: Map<String, String>,
    person: AuthenticatedDevice,
    continuing: Boolean,
): Set<String> {
    val others = budgetsOfOtherPeople(preferences)
    if (signInKind(person.principalId) == SignInKind.SHARED) return others.keys
    val unnamed = others.filterValues { ownerKind(it) != SignInKind.PERSON }
    if (unnamed.isEmpty()) return emptySet()
    val access = apiClient.budgetAccess(personId(person.principalId))
    if (access.onlyPerson) return unnamed.keys
    return unnamed.keys.filterTo(mutableSetOf()) { budgetId ->
        val sameSignIn = continuing && budgetId in person.budgetIds
        when {
            signInKind(person.principalId) == SignInKind.API_KEY || budgetId !in access.listed -> sameSignIn
            else -> isTheirs(budgetId, unnamed.getValue(budgetId), access, sameSignIn)
        }
    }
}

private suspend fun TandemMobileSession.isTheirs(
    budgetId: String,
    owner: String,
    access: BudgetAccess,
    sameSignIn: Boolean,
): Boolean =
    when {
        budgetId !in access.granted -> false
        budgetId !in access.shared || sameSignIn -> true
        else -> ownerKind(owner) == SignInKind.SHARED && !hasUnsentChanges(setOf(budgetId))
    }
