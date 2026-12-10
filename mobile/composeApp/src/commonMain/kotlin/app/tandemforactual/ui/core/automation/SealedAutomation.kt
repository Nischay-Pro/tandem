package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.inbox.InboxKeyring
import app.tandemforactual.data.inbox.InboxPublicKeys
import app.tandemforactual.data.inbox.OpenedEntry
import app.tandemforactual.data.inbox.SealedInbox
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.isLocked
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.watch.watchAccount
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_account_missing
import app.tandemforactual.ui.generated.resources.automation_amount_missing
import app.tandemforactual.ui.generated.resources.automation_amount_sign
import app.tandemforactual.ui.generated.resources.automation_save_failed
import app.tandemforactual.ui.generated.resources.automation_sealed_add_failed
import app.tandemforactual.ui.generated.resources.automation_sealed_locked
import app.tandemforactual.ui.generated.resources.automation_sealed_unreadable
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** What opening a budget's inbox did; [failures] are the reasons entries couldn't be added. */
data class SealedInboxResult(
    val added: Int,
    val failures: List<AutomationException>,
    val unreadable: Int,
) {
    /** One line for the person who just unlocked, or null when everything went in. */
    internal val message: UiText?
        get() =
            when {
                failures.isNotEmpty() -> {
                    pluralUiText(Res.plurals.automation_sealed_add_failed, failures.size, failures.size, failures.first().text)
                }

                unreadable > 0 -> {
                    pluralUiText(Res.plurals.automation_sealed_unreadable, unreadable, unreadable)
                }

                else -> {
                    null
                }
            }
}

/**
 * Seals a transaction for a locked encrypted budget instead of adding it, using only what the device keeps in the
 * clear: the budget's inbox public key. Checks that need the budget, such as the account's name, wait for the unlock.
 */
suspend fun sealAutomatedTransaction(
    mainDatabase: TandemDatabase,
    inbox: InboxFile,
    budgetId: String,
    input: AutomationTransactionInput,
    source: String,
    todayIso: String,
    nowEpochMs: Long,
    accountRequired: Boolean = true,
    holdForReview: Boolean = false,
): AutomatedTransaction {
    val publicKey =
        InboxPublicKeys.read(mainDatabase, budgetId)
            ?: throw AutomationException(AutomationErrorCode.BUDGET_LOCKED, uiText(Res.string.automation_sealed_locked))
    val payload = sealedPayload(checkedForSealing(input.signedForTransfer(), todayIso, accountRequired), source, nowEpochMs, holdForReview)
    val entryId =
        try {
            SealedInbox(inbox, budgetId).seal(publicKey, payload.toString().encodeToByteArray())
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            throw AutomationException(AutomationErrorCode.SAVE_FAILED, uiText(Res.string.automation_save_failed))
        }
    return AutomatedTransaction(
        sealedTransactionId(entryId),
        entryId,
        0,
        null,
        null,
        repeated = false,
        null,
        sealed = true,
        held = holdForReview,
    )
}

/** Takes back a sealed transaction before it's added; false when it's no longer waiting. */
suspend fun withdrawSealedTransaction(
    inbox: InboxFile,
    budgetId: String,
    transactionId: String,
): Boolean {
    val entryId = entryIdOf(transactionId) ?: return false
    return SealedInbox(inbox, budgetId).withdraw(entryId)
}

/**
 * Adds everything sealed while [budgetId] was locked, then publishes the key automation seals with next. Entries
 * sealed with an earlier key go in first; a password change makes a new key pair. Each entry becomes the transaction
 * `tandem:<entry id>`, so one added before a crash is recognised and not added twice. While the budget is read-only the
 * entries stay sealed, to be added once it's unlocked.
 */
suspend fun openSealedInbox(
    vaultDatabase: TandemDatabase,
    mainDatabase: TandemDatabase,
    inbox: InboxFile,
    budgetId: String,
    password: String,
    todayIso: String,
): SealedInboxResult {
    val keyring = InboxKeyring(vaultDatabase, budgetId)
    val writeLock = PreferenceWriteLock(mainDatabase)
    if (writeLock.isLocked()) {
        InboxPublicKeys.publish(mainDatabase, budgetId, keyring.ensure(password))
        return SealedInboxResult(0, emptyList(), 0)
    }
    val preferences = AppPreferencesStore(mainDatabase).read()
    val reviewFirst = AutomationAccess.reviewFirst(preferences)
    val failures = mutableListOf<AutomationException>()
    var added = 0
    val drain =
        SealedInbox(inbox, budgetId).drain(keyring) { entry ->
            try {
                if (applySealedEntry(vaultDatabase, budgetId, entry, SealedContext(todayIso, reviewFirst, preferences, writeLock))) added++
            } catch (error: AutomationException) {
                failures += error
            }
        }
    InboxPublicKeys.publish(mainDatabase, budgetId, keyring.ensure(password))
    return SealedInboxResult(added, failures, drain.unreadable)
}

private class SealedContext(
    val todayIso: String,
    val reviewFirst: Boolean,
    val preferences: Map<String, String>,
    val writeLock: WriteLock,
)

private suspend fun applySealedEntry(
    database: TandemDatabase,
    budgetId: String,
    entry: OpenedEntry,
    context: SealedContext,
): Boolean {
    val preferences = context.preferences
    val transactionId = sealedTransactionId(entry.entryId)
    val repository = LocalBudgetRepository(database, writeLock = ReadingOnly) { 0L }
    val exists =
        repository.findRecord(budgetId, "transaction", transactionId) != null ||
            repository.readPendingWrites(budgetId).any { it.recordId == transactionId }
    if (exists) return false
    val payload = runCatching { Json.parseToJsonElement(entry.payload.decodeToString()) as? JsonObject }.getOrNull() ?: return false

    fun text(name: String) = (payload[name] as? JsonPrimitive)?.contentOrNull
    val input =
        AutomationTransactionInput(
            amount = text("amount"),
            payee = text("payee"),
            category = text("category"),
            account = text("account") ?: watchAccount(repository, budgetId, preferences)?.first,
            date = text("date"),
            notes = text("notes"),
            cleared = text("cleared"),
            externalId = text("external"),
            amountFormat = AutomationAmountFormat.entries.firstOrNull { it.name == text("format") } ?: AutomationAmountFormat.BUDGET,
            transferTo = text("transfer"),
        )
    val at = (payload["at"] as? JsonPrimitive)?.longOrNull ?: 0L
    val source = text("source") ?: "Automation"
    return !addAutomatedTransaction(
        database,
        budgetId,
        input,
        source,
        context.todayIso,
        at,
        transactionId,
        context.reviewFirst || (payload["review"] as? JsonPrimitive)?.booleanOrNull == true,
        writeLock = context.writeLock,
    ).repeated
}

/** What can be checked without the budget: an amount with its sign, an account, the date and cleared. */
internal fun checkedForSealing(
    input: AutomationTransactionInput,
    todayIso: String,
    accountRequired: Boolean = true,
): AutomationTransactionInput {
    val amount =
        automationInput(input.amount) ?: throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_missing))
    when (input.amountFormat) {
        AutomationAmountFormat.PLAIN -> {
            automationPlainAmount(amount, null)
        }

        AutomationAmountFormat.BUDGET -> {
            if (amount.first() !in "+-−") {
                throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_sign))
            }
        }
    }
    if (accountRequired && automationInput(input.account) == null) {
        throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_account_missing))
    }
    automationCleared(input.cleared)
    return input.copy(date = automationDate(input.date, todayIso))
}

private fun sealedPayload(
    input: AutomationTransactionInput,
    source: String,
    nowEpochMs: Long,
    holdForReview: Boolean,
): JsonObject =
    buildJsonObject {
        put("v", 1)
        automationInput(input.amount)?.let { put("amount", it) }
        automationInput(input.payee)?.let { put("payee", it) }
        automationInput(input.category)?.let { put("category", it) }
        automationInput(input.account)?.let { put("account", it) }
        input.date?.let { put("date", it) }
        automationInput(input.notes)?.let { put("notes", it) }
        automationInput(input.cleared)?.let { put("cleared", it) }
        automationInput(input.externalId)?.let { put("external", it) }
        automationInput(input.transferTo)?.let { put("transfer", it) }
        put("format", input.amountFormat.name)
        put("source", source)
        put("at", nowEpochMs)
        if (holdForReview) put("review", true)
    }

@OptIn(ExperimentalUuidApi::class)
internal fun sealedTransactionId(entryId: String): String = "tandem:${Uuid.parseHex(entryId)}"

@OptIn(ExperimentalUuidApi::class)
private fun entryIdOf(transactionId: String): String? =
    runCatching { Uuid.parse(transactionId.removePrefix("tandem:")).toHexString() }.getOrNull()
