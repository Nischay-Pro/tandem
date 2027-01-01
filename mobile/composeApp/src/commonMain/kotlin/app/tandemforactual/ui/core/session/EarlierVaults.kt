package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.openFileId
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.inbox.SealedInbox
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningPlace
import app.tandemforactual.data.planning.hasPlanning
import app.tandemforactual.data.planning.movePlanning
import app.tandemforactual.data.planning.planningPresence
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.knownTransactionKeys
import app.tandemforactual.ui.core.CACHED_BUDGET_CATALOG_KEY
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import kotlinx.coroutines.launch

private const val FILE_PREFIX = "internal:budget-file:"
private const val LOCKED_PREFIX = "internal:stranded-plans:"
private const val LEFT_PREFIX = "internal:left-plans:"

/** What the budget was called when its plans stayed; only ever written when known. */
private const val NAME_PREFIX = "internal:old-vault-name:"

/**
 * That a vault holds plans, as that can't be asked while it's locked. Only dropped once they moved or the budget was
 * removed.
 */
private const val HOLDS_PREFIX = "internal:vault-plans:"

/** How trying to empty an earlier vault ended. */
private enum class VaultMove { EMPTIED, LOCKED, LEFT }

/**
 * A sync reset gives an Actual file a new budget id, and an encrypted budget a new vault. Once [budgetId] is open, moves
 * planning from the vaults of the file's earlier ids into its own, where the same password opens them. What stays is
 * said in the budget list.
 */
internal suspend fun TandemMobileSession.settleEarlierVaults(budgetId: String) {
    val vault = budgetVault ?: return
    val store = preferencesStore ?: return
    val fileId = apiClient.openFileId(budgetId) ?: return
    // Only an encrypted budget has a vault to find again.
    budgetStorage?.takeIf { it.budgetId == budgetId }?.let {
        recordVaultPlans(budgetId, it.database)
        store.putValue(FILE_PREFIX + budgetId, fileId)
    }
    val sameFile =
        store
            .read()
            .filter { (name, value) -> name.startsWith(FILE_PREFIX) && value == fileId }
            .map { it.key.removePrefix(FILE_PREFIX) }
            .filterTo(mutableSetOf()) { it != budgetId && (it to budgetId) !in earlierCopies.triedVaults && vault.hasStore(it) }
    earlierBudgets(budgetId, sameFile).forEach { earlier ->
        planning.keyring.carry(earlier, budgetId)
        // No answer, as when a move is cut short, changes nothing and is tried again at the next sync.
        val move = expectedResult { moveVaultPlans(vault, earlier, budgetId) }.getOrNull() ?: return@forEach
        if (move == VaultMove.EMPTIED) {
            forgetEarlierVault(earlier)
        } else {
            // Not again at every sync, as deriving a key is slow.
            earlierCopies.triedVaults += earlier to budgetId
            val (said, unsaid) = if (move == VaultMove.LOCKED) LOCKED_PREFIX to LEFT_PREFIX else LEFT_PREFIX to LOCKED_PREFIX
            store.remove(unsaid + earlier)
            store.putValue(said + earlier, "true")
            // Read only now, as a start straight into a budget has no list until [earlierBudgets] asked for it.
            budgets.firstOrNull { it.budgetId == budgetId }?.name?.takeIf(String::isNotBlank)?.let {
                store.putValue(NAME_PREFIX + earlier, it)
            }
        }
        earlierCopies.marks += 1
    }
}

/** Empties [from]'s vault into [to], or says why it can't; null when that can't be told now. */
private suspend fun TandemMobileSession.moveVaultPlans(
    vault: EncryptedBudgetVault,
    from: String,
    to: String,
): VaultMove? {
    // A budget no longer encrypted has no password that could open the old vault.
    if (budgets.firstOrNull { it.budgetId == to }?.isEncrypted == false) return VaultMove.LOCKED
    val password = replayPassword(to, password = null) ?: return null
    val target = budgetStorage?.takeIf { it.budgetId == to } ?: return null
    val old = vault.open(from, password) ?: return VaultMove.LOCKED
    var spent = false
    val move =
        try {
            // It opens, so no password is missing, however the move ends.
            preferencesStore?.remove(LOCKED_PREFIX + from)
            val moved = moveSealedEntries(vault, old, from, target.database, to, password)
            if (moved && applySealedInbox(to, password) > 0) synchronizeInBackground(to, password)
            movePlans(old, from, target.database, target.repository, to)
            val waiting = sealedWaitingCount(from, vault) > 0
            spent = moved && !waiting && !old.hasPlanning(from) && holdsNothingElse(old, from, password)
            // One sealed during the move goes at the next sync; where nothing moves, a slow key isn't derived again.
            if (waiting && !moved) earlierCopies.triedVaults += from to to
            verdict(old.hasPlanning(from), waiting)
        } finally {
            old.closeDatabase()
            vault.forgetKey(from)
        }
    return move.takeUnless { spent && !deleteUnlessWaiting(vault, from) }
}

private suspend fun TandemMobileSession.movePlans(
    old: TandemDatabase,
    from: String,
    target: TandemDatabase,
    known: LocalBudgetRepository,
    to: String,
) {
    val key = planning.keyring.existingKey(from) ?: return
    if (!old.hasPlanning(from)) return
    movePlanning(
        PlanningPlace(old, from, PlanningCipher(key)),
        PlanningPlace(target, to) { planning.keyring.cipherFor(to) },
    ) { known.knownTransactionKeys(to, it) }
}

/** What to say of a vault just moved from; null while entries still wait in it. */
private fun verdict(
    holdsPlans: Boolean,
    waiting: Boolean,
): VaultMove? =
    when {
        holdsPlans -> VaultMove.LEFT
        waiting -> null
        else -> VaultMove.EMPTIED
    }

/** Notes it when [budgetId]'s open, saved vault holds plans, for when it's locked. */
internal suspend fun TandemMobileSession.recordVaultPlans(
    budgetId: String,
    database: TandemDatabase,
) {
    expectedResult { noteVaultPlans(budgetId, database.hasPlanning(budgetId)) }
}

/** [recordVaultPlans] after every change to [database], the saved vault now bound, until another storage is. */
internal fun TandemMobileSession.watchVaultPlans(
    budgetId: String,
    database: TandemDatabase?,
) {
    earlierCopies.plansWatch?.cancel()
    earlierCopies.watchedVault = database
    earlierCopies.plansWatch =
        database?.let { vault ->
            sessionScope.launch { expectedResult { vault.planningPresence(budgetId).collect { noteVaultPlans(budgetId, it) } } }
        }
}

private suspend fun TandemMobileSession.noteVaultPlans(
    budgetId: String,
    holds: Boolean,
) {
    val store = preferencesStore ?: return
    if (!holds || HOLDS_PREFIX + budgetId in store.read()) return
    store.putValue(HOLDS_PREFIX + budgetId, "true")
    earlierCopies.marks += 1
}

/** The earlier encrypted budgets whose plans are still in their vault, one for each thing there is to say. */
internal suspend fun TandemMobileSession.strandedVaultPlans(): List<EarlierCopy> {
    val kept = preferencesStore?.read().orEmpty()

    fun noted(prefix: String) = kept.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
    val locked = noted(LOCKED_PREFIX).filterKeys { kept[HOLDS_PREFIX + it] == "true" }
    val left = noted(LEFT_PREFIX)
    val set = noted(LOCKED_PREFIX).keys + left.keys

    // Plans in a newer vault of the file would be left behind by the old password.
    fun newerPlans(earlier: String) =
        noted(FILE_PREFIX).any { (id, file) ->
            file == kept[FILE_PREFIX + earlier] && id !in set && kept[HOLDS_PREFIX + id] == "true"
        }
    val listed = budgets.associate { it.budgetId to it.name }
    val remembered = decodeCachedBudgetCatalog(kept[CACHED_BUDGET_CATALOG_KEY].orEmpty()).associate { it.budgetId to it.name }

    // The file's name in the list now, so a rename shows; before there is a list, what this device last knew.
    fun nameOf(earlier: String): String {
        val file = noted(FILE_PREFIX).filterValues { it == kept[FILE_PREFIX + earlier] }.keys
        val names = file.map { listed[it] } + file.map { remembered[it] } + remembered[earlier] + kept[NAME_PREFIX + earlier]
        return names.firstOrNull { !it.isNullOrBlank() }.orEmpty()
    }
    val copies =
        locked.keys.map {
            EarlierCopy(it, nameOf(it), vaultPlans = if (newerPlans(it)) VaultPlans.LOCKED else VaultPlans.AWAIT_PASSWORD)
        } + left.keys.map { EarlierCopy(it, nameOf(it), vaultPlans = VaultPlans.LEFT) }
    // Saved transactions are said with their number once the server no longer lists their budget.
    val entries =
        noted(FILE_PREFIX).keys.filter { budgetCatalogLoaded && it !in listed }.map {
            val locked = kept[LOCKED_PREFIX + it] != null
            EarlierCopy(it, nameOf(it), waiting = sealedWaitingCount(it), locked = locked)
        }
    return (copies.distinctBy { it.vaultPlans to it.name } + entries.filter { it.waiting > 0 })
        .filter { mayShowBudget(it.budgetId) && budgetVault?.hasStore(it.budgetId) == true }
}

/** Deletes the saved transactions of [budgetId], which a reset replaced, and its vault when nothing else is in it. */
internal suspend fun TandemMobileSession.discardStrandedEntries(budgetId: String) {
    val vault = budgetVault ?: return
    val inbox = vault.inboxFile(budgetId) ?: return
    SealedInbox(inbox, budgetId).discardAll()
    forgetSealedInboxKeys(budgetId)
    val holdsPlans = preferencesStore?.read()?.get(HOLDS_PREFIX + budgetId) == "true"
    // A copy that's locked can't say what it holds, so its vault stays.
    val needed = holdsPlans || budgetId in vaultsWithUnsentEdits() || copyOnlyChanges(budgetId, password = null)?.count != 0
    if (!needed && deleteUnlessWaiting(vault, budgetId)) forgetEarlierVault(budgetId)
    earlierCopies.marks += 1
}

/** Drops what is remembered about [budgetId]'s vault once it's gone or empty. */
internal suspend fun TandemMobileSession.forgetEarlierVault(budgetId: String) {
    listOf(FILE_PREFIX, LOCKED_PREFIX, LEFT_PREFIX, HOLDS_PREFIX, NAME_PREFIX).forEach { preferencesStore?.remove(it + budgetId) }
}
