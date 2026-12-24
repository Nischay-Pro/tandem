package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.ui.core.LAST_TRANSACTION_ACCOUNT_ID_KEY
import app.tandemforactual.ui.core.PRIVACY_MODE_ENABLED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.WATCH_SOURCE
import app.tandemforactual.ui.core.watch.watchQuickAddRefusalText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.watch_quick_add_repeated
import app.tandemforactual.ui.generated.resources.watch_quick_add_retry
import org.jetbrains.compose.resources.getString

/** A transaction typed on the watch; [id] is made on the watch, so a resend of the same entry adds nothing new. */
data class WatchQuickAddEntry(
    val id: String,
    val amount: String,
    val categoryId: String? = null,
    val payee: String? = null,
    val accountId: String? = null,
)

/** What the phone tells the watch about one entry; a refused entry carries the reason to show. */
data class WatchQuickAddReply(
    val entryId: String,
    val added: Boolean,
    val message: String,
)

private val ENTRY_ID = Regex("^[A-Za-z0-9-]{8,64}$")

/**
 * Adds a watch entry to the open budget through the outbox, like any other automation app, so Change History and the
 * automation log name the watch. Settings › Watch decides whether quick add is on, not the automation opt-in. An
 * encrypted budget's entry is sealed into [inbox] and added at its next unlock.
 */
suspend fun addWatchQuickAdd(
    database: TandemDatabase,
    preferences: Map<String, String>,
    entry: WatchQuickAddEntry,
    todayIso: String,
    nowEpochMs: Long,
    inbox: InboxFile,
): WatchQuickAddReply {
    if (!ENTRY_ID.matches(entry.id)) {
        return WatchQuickAddReply(entry.id, added = false, message = getString(Res.string.watch_quick_add_retry))
    }
    val refusal = watchQuickAddRefusalText(preferences)
    if (refusal != null) return WatchQuickAddReply(entry.id, added = false, message = refusal)
    val budgetId = sharedBudgetId(preferences).orEmpty()
    val input =
        AutomationTransactionInput(
            amount = entry.amount,
            payee = entry.payee,
            category = entry.categoryId,
            account = entry.accountId?.takeIf(String::isNotBlank) ?: preferences[LAST_TRANSACTION_ACCOUNT_ID_KEY],
            externalId = "watch:${entry.id}",
            amountFormat = AutomationAmountFormat.PLAIN,
        )
    return try {
        val added =
            if (preferences[SELECTED_BUDGET_ENCRYPTED_KEY]?.toBooleanStrictOrNull() == true) {
                sealAutomatedTransaction(database, inbox, budgetId, input, WATCH_SOURCE, todayIso, nowEpochMs)
            } else {
                addAutomatedTransaction(database, budgetId, input, WATCH_SOURCE, todayIso, nowEpochMs)
            }
        WatchQuickAddReply(
            entry.id,
            added = true,
            message =
                if (added.repeated) {
                    getString(Res.string.watch_quick_add_repeated)
                } else {
                    added.notificationSummary(
                        hideAmounts = preferences[PRIVACY_MODE_ENABLED_KEY]?.toBooleanStrictOrNull() == true,
                        hideNames = preferences.hidesNames(),
                    )
                },
        )
    } catch (error: AutomationException) {
        WatchQuickAddReply(entry.id, added = false, message = error.loadMessage(preferences.hidesNames()))
    }
}
