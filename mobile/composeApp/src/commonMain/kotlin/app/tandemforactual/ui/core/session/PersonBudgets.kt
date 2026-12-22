package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.isSignedInAs
import app.tandemforactual.api.client.keepsPeopleApart
import app.tandemforactual.api.client.listBudgets
import app.tandemforactual.api.client.readSignedInPerson
import app.tandemforactual.api.client.usePerson
import app.tandemforactual.api.client.withExclusiveSession
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.SignInKind
import app.tandemforactual.data.store.ownerKind
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.data.store.signInAs
import app.tandemforactual.data.store.signedOutOwner
import app.tandemforactual.ui.core.IDENTITY_MISMATCH_ERROR_CODE
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Records who a sign-in from before Tandem told people apart belongs to, with the budgets that are theirs. */
internal suspend fun TandemMobileSession.confirmPerson() {
    personMutex.withLock {
        val signedIn = authenticatedDevice?.takeUnless { it.personConfirmed } ?: return
        val person = apiClient.readSignedInPerson(signedIn)
        val previousOwner = signedInBudgetCacheOwner()
        val owner = serverIdentity(apiClient.currentServerUrl.orEmpty(), person.principalId)
        val store = preferencesStore
        previousOwner?.let { claimLocalBudgets(it) }
        val found = store?.let { otherOwners(it.read() + (AppPreferencesStore.ACTIVE_SERVER_KEY to owner), person) }
        val claims = found?.let { budgetsToClaim(it, continuing = true) }.orEmpty()
        val confirmed =
            ownerMutex.withLock {
                val same = isStillSignedIn(signedIn)
                if (same) store?.signInAs(owner, claims)
                (same && apiClient.usePerson(signedIn, person)).also { if (it) authenticatedDevice = person }
            }
        if (!confirmed) return
        persistCurrentSession()
        loadCachedBudgets()
        if (found != null && found.others.size > claims.size) onOwnerChanged()
    }
}

/** Whether nobody else signed in while requests for [signedIn] were running. */
private fun TandemMobileSession.isStillSignedIn(signedIn: AuthenticatedDevice): Boolean =
    authenticatedDevice == signedIn && apiClient.isSignedInAs(signedIn)

/** Runs [send] for [budgetId] only as the person who owns it here, checked again once no other sign-in can start. */
internal suspend fun <T> TandemMobileSession.sendAsOwner(
    budgetId: String,
    send: suspend () -> T,
): T {
    openAhead(budgetId, scheduleActionEncryptionPasswords[budgetId])
    confirmPerson()
    val person = authenticatedDevice
    // Settings this device can't read fail as they are; they don't make the budget someone else's.
    val elsewhere = budgetId in budgetsFromOtherServers()
    if (elsewhere || !isCurrentIdentityCacheOwner()) throw TandemApiException(IDENTITY_MISMATCH_ERROR_CODE)
    return apiClient.withExclusiveSession {
        // A sign-out that waited its turn ahead of this has already hidden the budget.
        if (!apiClient.isSignedInAs(person) || authenticatedDevice != person) throw TandemApiException(IDENTITY_MISMATCH_ERROR_CODE)
        send()
    }
}

/** The server's budgets this person may open here, after taking over saved ones that are clearly theirs. */
internal suspend fun TandemMobileSession.openableBudgets(): List<BudgetCatalogItem> {
    confirmPerson()
    val listed = apiClient.listBudgets()
    val store = preferencesStore
    val signedIn = authenticatedDevice
    if (store == null || signedIn == null) return listed
    val found = otherOwners(readSettingsPatiently { store.read() }, signedIn)
    val claims = budgetsToClaim(found, continuing = false)
    val same =
        ownerMutex.withLock {
            isStillSignedIn(signedIn).also { if (it && claims.isNotEmpty()) claimBudgets(claims) }
        }
    return if (same) withoutHeldBudgets(listed, found, claims) else budgets
}

private suspend fun TandemMobileSession.withoutHeldBudgets(
    listed: List<BudgetCatalogItem>,
    found: OtherOwners,
    claims: Set<String>,
): List<BudgetCatalogItem> {
    if (claims.isNotEmpty()) loadCachedBudgets()
    val held = found.others.keys - claims
    val (closed, openable) = listed.partition { it.budgetId in held }
    heldBudgets = closed.map { HeldBudget(it, found.ownerUnknown(it.budgetId)) }
    abandonedBudgetIds = held.filterTo(mutableSetOf()) { id -> found.ownerUnknown(id) && closed.none { it.budgetId == id } }
    return openable
}

/** Takes over a budget nobody who can sign in is recorded for, once the person has said it's theirs. */
internal suspend fun TandemMobileSession.claimHeldBudget(held: HeldBudget) {
    if (!held.ownerUnknown || held !in heldBudgets) return
    recoverExpected({
        ownerMutex.withLock { claimBudgets(setOf(held.budget.budgetId)) }
        loadCachedBudgets()
    }) {}
    loadBudgets()
}

private suspend fun TandemMobileSession.claimBudgets(budgetIds: Set<String>) {
    val owner = signedInBudgetCacheOwner() ?: return
    preferencesStore?.signInAs(owner, budgetIds)
}

/** Whether signing out hides this person's budgets: only where the server keeps people apart, as Actual does. */
internal val TandemMobileSession.signOutHidesBudgets: Boolean
    get() = signedInBudgetCacheOwner()?.let(::ownerKind).let { it != null && it != SignInKind.SHARED }

/** Whose budgets signing out hides, asked for before the sign-in goes; null where signing out leaves them open. */
internal suspend fun TandemMobileSession.ownerToHide(): String? {
    val apart =
        withTimeoutOrNull(PERSON_CHECK_MILLIS) {
            recoverExpected({ confirmPerson() }) {}
            signOutHidesBudgets || recoverExpected({ unconfirmedPersonIsApart() }) { false }
        } ?: signOutHidesBudgets
    return signedInBudgetCacheOwner()?.takeIf { apart && preferencesStore != null }
}

/** Whether a sign-in the server no longer accepts, so it can't say whose it was, is still one of several people's. */
private suspend fun TandemMobileSession.unconfirmedPersonIsApart(): Boolean =
    authenticatedDevice?.personConfirmed == false && apiClient.keepsPeopleApart()

/** Leaves [owner]'s budgets on this device to them, so none shows until they sign in again. Whatever is being sent ends first. */
internal suspend fun TandemMobileSession.hideBudgetsOf(owner: String) {
    claimLocalBudgets(owner)
    ownerMutex.withLock {
        apiClient.withExclusiveSession {
            preferencesStore?.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, signedOutOwner(owner))
            authenticatedDevice = null
        }
    }
}

/** Takes back [hideBudgetsOf] when [device] couldn't be signed out after all. */
internal suspend fun TandemMobileSession.showBudgetsOf(
    owner: String,
    device: AuthenticatedDevice?,
) = ownerMutex.withLock {
    preferencesStore?.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, owner)
    authenticatedDevice = device
}

private const val PERSON_CHECK_MILLIS = 5L * MILLIS_PER_SECOND
