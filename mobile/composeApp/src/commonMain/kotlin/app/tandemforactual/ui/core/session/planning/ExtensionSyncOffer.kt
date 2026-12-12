package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.state.PlanningSyncStatus

private val DEFAULT_PORT = Regex(""":(?:443|80)(?=/|$)""")

/** One server, however its address was typed: scheme, default port, case and a trailing slash don't matter. */
internal fun extensionSyncServerKey(server: String): String =
    server
        .trim()
        .trimEnd('/')
        .lowercase()
        .substringAfter("://")
        .replace(DEFAULT_PORT, "")

/**
 * Whether to offer Tandem Extension Sync: the last version check found it on the signed-in server ([foundOn]), nobody
 * answered for that server yet, and this device still syncs planning details through it, which it does until the
 * person picks another way.
 */
internal fun offersExtensionSync(
    foundOn: String?,
    server: String?,
    answered: Set<String>,
    backend: PlanningSyncBackend,
): Boolean {
    val key = server?.let(::extensionSyncServerKey) ?: return false
    return foundOn?.let(::extensionSyncServerKey) == key && key !in answered && backend == PlanningSyncBackend.GATEWAY
}

/**
 * Planning details already sync through the service, so there's nothing to set up and the offer counts as answered.
 * Only a finished sync says so; until then, nothing is decided.
 */
internal fun extensionSyncAlreadyWorks(
    offered: Boolean,
    status: PlanningSyncStatus,
): Boolean = offered && status == PlanningSyncStatus.SYNCED

/**
 * The notice above the app that asks for another device's recovery key. Since planning details sync through the
 * service by default, it shows whenever a sync asked for that key, however the first offer was answered, while the
 * budget is open and unlocked. A sync asks only when the shared key is wrapped under something this device doesn't hold,
 * so an encrypted budget shows it too until its shared key is wrapped under the budget's own key. It never shows in
 * read-only mode, where planning details don't sync, or once put off with Not now.
 */
internal fun showsRecoveryKeyNotice(
    status: PlanningSyncStatus,
    backend: PlanningSyncBackend,
    budgetOpen: Boolean,
    readOnly: Boolean,
    putOff: Boolean,
): Boolean =
    status == PlanningSyncStatus.NEEDS_RECOVERY_KEY && backend == PlanningSyncBackend.GATEWAY && budgetOpen && !readOnly &&
        !putOff

/** An open budget from the server whose data this device can read: not a sample, and unlocked when encrypted. */
internal fun extensionSyncBudgetOpen(
    budgetId: String,
    encrypted: Boolean,
    unlocked: Boolean,
): Boolean = budgetId.isNotBlank() && !isDemoBudgetId(budgetId) && (!encrypted || unlocked)
