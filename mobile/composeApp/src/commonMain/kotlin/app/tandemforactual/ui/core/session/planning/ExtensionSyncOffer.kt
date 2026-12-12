package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.store.isDemoBudgetId

/** One server, however its address was typed. */
internal fun extensionSyncServerKey(server: String): String = server.trim().trimEnd('/').lowercase()

/**
 * Whether to offer turning on Tandem's extension service: the last version check found it on the signed-in server
 * ([foundOn]), nobody answered the offer for that server yet, and this device still syncs planning details through the
 * extension service, which it does until the person picks another way.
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
 * The offer as a notice above the app: also only while a budget is open and unlocked, and never in read-only mode,
 * where planning details don't sync.
 */
internal fun showsExtensionSyncNotice(
    offered: Boolean,
    budgetOpen: Boolean,
    readOnly: Boolean,
): Boolean = offered && budgetOpen && !readOnly

/** An open budget from the server whose data this device can read: not a sample, and unlocked when encrypted. */
internal fun extensionSyncBudgetOpen(
    budgetId: String,
    encrypted: Boolean,
    unlocked: Boolean,
): Boolean = budgetId.isNotBlank() && !isDemoBudgetId(budgetId) && (!encrypted || unlocked)
