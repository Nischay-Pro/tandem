package app.tandemforactual.ui.core.watch

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.WatchQuickAddRefusal
import app.tandemforactual.data.store.clearWatchEntryAttempt
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.markWatchEntryAttempted
import app.tandemforactual.data.store.rememberWatchEntryAdded
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.data.store.watchBudgetTag
import app.tandemforactual.data.store.watchEntryMayHaveBeenAdded
import app.tandemforactual.data.store.watchEntryWasAdded
import app.tandemforactual.data.store.watchQuickAddRefusal
import app.tandemforactual.ui.core.CATEGORY_RECORD
import app.tandemforactual.ui.core.LAST_TRANSACTION_ACCOUNT_ID_KEY
import app.tandemforactual.ui.core.PRIVACY_MODE_ENABLED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.WATCH_SOURCE
import app.tandemforactual.ui.core.automation.AutomationAmountFormat
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import app.tandemforactual.ui.core.automation.AutomationTarget
import app.tandemforactual.ui.core.automation.AutomationTransactionInput
import app.tandemforactual.ui.core.automation.addAutomatedTransaction
import app.tandemforactual.ui.core.automation.automationDecimal
import app.tandemforactual.ui.core.automation.hidesNames
import app.tandemforactual.ui.core.automation.matching
import app.tandemforactual.ui.core.automation.sealAutomatedTransaction
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_error_no_budget
import app.tandemforactual.ui.generated.resources.watch_quick_add_failed
import app.tandemforactual.ui.generated.resources.watch_quick_add_locked
import app.tandemforactual.ui.generated.resources.watch_quick_add_off
import app.tandemforactual.ui.generated.resources.watch_quick_add_other_budget
import app.tandemforactual.ui.generated.resources.watch_quick_add_other_budget_maybe
import app.tandemforactual.ui.generated.resources.watch_quick_add_read_only
import app.tandemforactual.ui.generated.resources.watch_quick_add_repeated
import app.tandemforactual.ui.generated.resources.watch_quick_add_save_failed
import app.tandemforactual.ui.generated.resources.watch_quick_add_sealed
import app.tandemforactual.ui.generated.resources.watch_quick_add_unknown_category
import app.tandemforactual.ui.generated.resources.watch_quick_add_unlock_once
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchQuickAddStatus
import org.jetbrains.compose.resources.getString

/**
 * Adds a watch entry through the outbox the way automation apps do, dated the day it was entered. The entry id keeps
 * a resent entry from being added twice. A locked encrypted budget answers [WatchQuickAddStatus.LOCKED] so the watch
 * holds the entry until the budget opens; [whenLocked] lets a platform take it in some other way instead.
 */
suspend fun addFromWatch(
    mainDatabase: TandemDatabase,
    preferences: Map<String, String>,
    entry: WatchQuickAdd,
    entryDateIso: String,
    nowEpochMs: Long,
    openBudget: suspend (AutomationTarget) -> TandemDatabase,
    whenLocked: suspend (AutomationTarget, WatchQuickAdd) -> WatchQuickAddOutcome? = { _, _ -> null },
): WatchQuickAddOutcome {
    val refusal = watchQuickAddRefusalText(preferences)
    val budgetId = sharedBudgetId(preferences)
    val store = AppPreferencesStore(mainDatabase)
    var started = false
    val outcome =
        when {
            refusal != null -> {
                entry.refused(refusal, watchQuickAddRefusal(preferences) == WatchQuickAddRefusal.READ_ONLY)
            }

            budgetId == null -> {
                entry.refused(getString(Res.string.automation_error_no_budget))
            }

            store.watchEntryWasAdded(entry.entryId) -> {
                WatchQuickAddOutcome(
                    WatchQuickAddResult(entry.entryId, WatchQuickAddStatus.REPEATED, getString(Res.string.watch_quick_add_repeated)),
                )
            }

            entry.budgetTag != null && entry.budgetTag != store.watchBudgetTag(budgetId) -> {
                val maybe = store.watchEntryMayHaveBeenAdded(entry.entryId)
                val text = if (maybe) Res.string.watch_quick_add_other_budget_maybe else Res.string.watch_quick_add_other_budget
                entry.refused(getString(text, entry.amountText()))
            }

            else -> {
                started = true
                store.markWatchEntryAttempted(entry.entryId)
                addToSharedBudget(mainDatabase, preferences, entry, entryDateIso, nowEpochMs, openBudget, whenLocked, budgetId)
            }
        }
    if (outcome.result.status == WatchQuickAddStatus.ADDED || outcome.result.status == WatchQuickAddStatus.REPEATED) {
        store.rememberWatchEntryAdded(entry.entryId)
    } else if (started) {
        store.clearWatchEntryAttempt(entry.entryId)
    }
    return outcome
}

private fun WatchQuickAdd.amountText() = automationDecimal(amountMinor, 2)

private fun WatchQuickAdd.refused(
    message: String,
    readOnly: Boolean = false,
) = WatchQuickAddOutcome(WatchQuickAddResult(entryId, WatchQuickAddStatus.REFUSED, message), readOnly = readOnly)

private suspend fun addToSharedBudget(
    mainDatabase: TandemDatabase,
    preferences: Map<String, String>,
    entry: WatchQuickAdd,
    entryDateIso: String,
    nowEpochMs: Long,
    openBudget: suspend (AutomationTarget) -> TandemDatabase,
    whenLocked: suspend (AutomationTarget, WatchQuickAdd) -> WatchQuickAddOutcome?,
    budgetId: String,
): WatchQuickAddOutcome {
    val target = AutomationTarget(budgetId, preferences[SELECTED_BUDGET_ENCRYPTED_KEY]?.toBooleanStrictOrNull() == true)
    val unlocked = if (target.encrypted) WatchPairing.unlockedBudget(budgetId) else null
    val database =
        try {
            unlocked ?: openBudget(target)
        } catch (_: AutomationException) {
            return whenLocked(target, entry)
                ?: WatchQuickAddOutcome(
                    WatchQuickAddResult(entry.entryId, WatchQuickAddStatus.LOCKED, getString(Res.string.watch_quick_add_locked)),
                    target,
                )
        }
    return try {
        val repository = LocalBudgetRepository(database, writeLock = ReadingOnly) { nowEpochMs }
        val chosen = entry.categoryId
        if (chosen != null && repository.findRecords(budgetId, CATEGORY_RECORD).matching(chosen) == null) {
            return WatchQuickAddOutcome(
                WatchQuickAddResult(
                    entry.entryId,
                    WatchQuickAddStatus.REFUSED,
                    getString(Res.string.watch_quick_add_unknown_category, entry.amountText()),
                ),
            )
        }
        val account = watchAccount(repository, budgetId, preferences)?.first
        val added =
            addAutomatedTransaction(
                database,
                budgetId,
                entry.input(account, entryDateIso),
                WATCH_SOURCE,
                entryDateIso,
                nowEpochMs,
                writeLock = PreferenceWriteLock(mainDatabase),
            )
        val status = if (added.repeated) WatchQuickAddStatus.REPEATED else WatchQuickAddStatus.ADDED
        val message =
            if (added.repeated) {
                null
            } else {
                added.notificationSummary(
                    hideAmounts =
                        preferences[PRIVACY_MODE_ENABLED_KEY]?.toBooleanStrictOrNull() == true,
                    hideNames = preferences.hidesNames(),
                )
            }
        if (unlocked != null && !added.repeated) WatchPairing.unlockedBudgetChanged()
        WatchQuickAddOutcome(WatchQuickAddResult(entry.entryId, status, message), target, added)
    } catch (error: AutomationException) {
        entry.refused(
            error.loadMessage(preferences.hidesNames()).ifEmpty { getString(Res.string.watch_quick_add_failed) },
            error.code == AutomationErrorCode.READ_ONLY,
        )
    } finally {
        if (database !== mainDatabase && database !== unlocked) database.close()
    }
}

/**
 * Seals a watch entry for a locked encrypted budget so it's added when the budget is next unlocked, to the account
 * used last or else the first open one. When it can't be sealed, such as before the budget's first unlock, the watch
 * holds it and shows why.
 */
suspend fun sealFromWatch(
    mainDatabase: TandemDatabase,
    inbox: InboxFile,
    preferences: Map<String, String>,
    target: AutomationTarget,
    entry: WatchQuickAdd,
    entryDateIso: String,
    nowEpochMs: Long,
): WatchQuickAddOutcome {
    val input = entry.input(preferences[LAST_TRANSACTION_ACCOUNT_ID_KEY], entryDateIso)
    val sealed =
        try {
            sealAutomatedTransaction(
                mainDatabase,
                inbox,
                target.budgetId,
                input,
                WATCH_SOURCE,
                entryDateIso,
                nowEpochMs,
                accountRequired = false,
            )
        } catch (error: AutomationException) {
            val reason =
                if (error.code ==
                    AutomationErrorCode.BUDGET_LOCKED
                ) {
                    Res.string.watch_quick_add_unlock_once
                } else {
                    Res.string.watch_quick_add_save_failed
                }
            return WatchQuickAddOutcome(WatchQuickAddResult(entry.entryId, WatchQuickAddStatus.LOCKED, getString(reason)), target)
        }
    val message = getString(Res.string.watch_quick_add_sealed)
    return WatchQuickAddOutcome(WatchQuickAddResult(entry.entryId, WatchQuickAddStatus.ADDED, message), target, sealed)
}

/** Why the phone won't take a watch entry right now, in the device language, or null when it will. */
internal suspend fun watchQuickAddRefusalText(preferences: Map<String, String>): String? =
    when (watchQuickAddRefusal(preferences)) {
        WatchQuickAddRefusal.QUICK_ADD_OFF -> getString(Res.string.watch_quick_add_off)
        WatchQuickAddRefusal.NO_BUDGET -> getString(Res.string.automation_error_no_budget)
        WatchQuickAddRefusal.READ_ONLY -> getString(Res.string.watch_quick_add_read_only)
        null -> null
    }

private fun WatchQuickAdd.input(
    account: String?,
    entryDateIso: String,
) = AutomationTransactionInput(
    amount = (if (amountMinor < 0) "" else "+") + automationDecimal(amountMinor, 2),
    payee = payee,
    category = categoryId,
    account = account,
    date = entryDateIso,
    externalId = "watch:$entryId",
    amountFormat = AutomationAmountFormat.PLAIN,
)
