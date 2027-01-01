package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxKeyring
import app.tandemforactual.data.inbox.InboxPublicKeys
import app.tandemforactual.data.inbox.SealedInbox
import app.tandemforactual.data.planning.hasPlanning
import app.tandemforactual.ui.core.automation.HeldEntry
import app.tandemforactual.ui.core.automation.openSealedInbox
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_sealed_held
import kotlinx.coroutines.CancellationException

/**
 * Adds what automation sealed while [budgetId] was locked to its bound vault's outbox, and returns how many went in.
 * Nothing happens unless that vault is open and saved, so entries never land in a vault that might be thrown away.
 */
internal suspend fun TandemMobileSession.applySealedInbox(
    budgetId: String,
    password: String?,
): Int {
    val vaultDatabase = budgetStorage?.takeIf { it.budgetId == budgetId }?.database ?: return 0
    val inbox = sealedInboxSource?.takeIf { it.first == budgetId }?.second?.inboxFile(budgetId) ?: return 0
    val mainDatabase = mainStorage?.database ?: return 0
    if (password.isNullOrBlank()) return 0
    val result =
        try {
            openSealedInbox(vaultDatabase, mainDatabase, inbox, budgetId, password, currentDateIso())
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return 0
        }
    showHeldEntries(budgetId, vaultDatabase, result.held)
    if (result.added > 0) loadLocalRecords(budgetId)
    return result.added
}

/** Lists [held] under Needs review, with one message the first time any of them is seen. */
private suspend fun TandemMobileSession.showHeldEntries(
    budgetId: String,
    vaultDatabase: TandemDatabase,
    held: List<HeldEntry>,
) {
    heldEntries = heldEntries + (budgetId to held)
    val fresh = InboxKeyring(vaultDatabase, budgetId).report(held.map { it.id })
    if (fresh > 0) reportBudgetActionMessage(pluralUiText(Res.plurals.automation_sealed_held, fresh, fresh))
}

/** The held entries of [budgetId], none unless it's unlocked: nothing of them shows outside it. */
internal fun TandemMobileSession.heldEntriesFor(budgetId: String): List<HeldEntry> =
    heldEntries[budgetId].orEmpty().takeIf { boundEncryptedBudgetId == budgetId }.orEmpty()

internal suspend fun TandemMobileSession.discardHeldEntry(
    budgetId: String,
    entry: HeldEntry,
) {
    val inbox = budgetVault?.inboxFile(budgetId) ?: return
    SealedInbox(inbox, budgetId).discard(entry.line)
    heldEntries = heldEntries + (budgetId to heldEntries[budgetId].orEmpty() - entry)
}

/** How many entries automation saved for [budgetId] that aren't added yet, locked or not. */
internal suspend fun TandemMobileSession.sealedWaitingCount(
    budgetId: String,
    vault: EncryptedBudgetVault? = budgetVault,
): Int {
    val inbox = vault?.inboxFile(budgetId) ?: return 0
    return SealedInbox(inbox, budgetId).waitingCount()
}

/**
 * Moves what waits in [old], the opened vault [from] had before a sync reset, into the inbox of [to], whose vault is
 * [target]. True when anything moved.
 */
internal suspend fun TandemMobileSession.moveSealedEntries(
    vault: EncryptedBudgetVault,
    old: TandemDatabase,
    from: String,
    target: TandemDatabase,
    to: String,
    password: String,
): Boolean {
    val source = vault.inboxFile(from) ?: return false
    val inbox = vault.inboxFile(to) ?: return false
    val destination = SealedInbox(inbox, to)
    val publicKey = InboxKeyring(target, to).ensure(password, destination.keyIds()).publicKey
    val moved = SealedInbox(source, from).moveTo(destination, publicKey, InboxKeyring(old, from)).applied
    forgetSealedInboxKeys(from)
    return moved > 0
}

/** Waiting entries of the locked ones among [budgetIds]; only an unlock can add or discard them. */
internal suspend fun TandemMobileSession.lockedSealedCount(budgetIds: Set<String>): Int =
    (budgetIds - setOfNotNull(boundEncryptedBudgetId)).sumOf { sealedWaitingCount(it) }

internal suspend fun TandemMobileSession.budgetsWithSealedEntries(budgetIds: Set<String>): Set<String> =
    budgetIds.filterTo(mutableSetOf()) { sealedWaitingCount(it) > 0 }

/** Whether the vault [opened] has plans, or keys for waiting entries, that a new copy has to take over. */
internal suspend fun TandemMobileSession.holdsMoreThanEdits(
    budgetId: String,
    opened: TandemDatabase,
): Boolean = opened.hasPlanning(budgetId) || sealedWaitingCount(budgetId) > 0

/** Forgets every budget's inbox public key, so nothing more is sealed for vaults that are gone. */
internal suspend fun TandemMobileSession.forgetSealedInboxKeys(budgetId: String? = null) {
    val database = mainStorage?.database ?: return
    if (budgetId != null) {
        InboxPublicKeys.forget(database, budgetId)
    } else {
        InboxPublicKeys.forgetAll(database)
    }
}
