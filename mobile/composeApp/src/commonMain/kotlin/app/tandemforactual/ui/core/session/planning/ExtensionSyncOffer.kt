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
 * The offer as a notice above the app. Since planning details sync through the service by default, the one step left
 * to set up is the recovery key another device made, so it shows once a sync asked for that key, while a budget is
 * open and unlocked, and never in read-only mode, where planning details don't sync.
 */
internal fun showsExtensionSyncNotice(
    offered: Boolean,
    status: PlanningSyncStatus,
    budgetOpen: Boolean,
    readOnly: Boolean,
): Boolean = offered && status == PlanningSyncStatus.NEEDS_RECOVERY_KEY && budgetOpen && !readOnly

/** An open budget from the server whose data this device can read: not a sample, and unlocked when encrypted. */
internal fun extensionSyncBudgetOpen(
    budgetId: String,
    encrypted: Boolean,
    unlocked: Boolean,
): Boolean = budgetId.isNotBlank() && !isDemoBudgetId(budgetId) && (!encrypted || unlocked)
