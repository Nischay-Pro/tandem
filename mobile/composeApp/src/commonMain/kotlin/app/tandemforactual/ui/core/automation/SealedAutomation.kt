package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.actual.TANDEM_ID_PREFIX
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.inbox.InboxKeyring
import app.tandemforactual.data.inbox.InboxPublicKeys
import app.tandemforactual.data.inbox.OpenedEntry
import app.tandemforactual.data.inbox.SealedInbox
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_SIGN_CHARACTERS
import app.tandemforactual.ui.core.AT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CATEGORY_RECORD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.EXTERNAL_FIELD
import app.tandemforactual.ui.core.FORMAT_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.SOURCE_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.WATCH_SOURCE
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.watch.watchAccount
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_account_missing
import app.tandemforactual.ui.generated.resources.automation_amount_missing
import app.tandemforactual.ui.generated.resources.automation_amount_sign
import app.tandemforactual.ui.generated.resources.automation_save_failed
import app.tandemforactual.ui.generated.resources.automation_sealed_locked
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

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
    val publicKey = inboxPublicKey(mainDatabase, budgetId)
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

private suspend fun inboxPublicKey(
    mainDatabase: TandemDatabase,
    budgetId: String,
): ByteArray =
    InboxPublicKeys.read(mainDatabase, budgetId)
        ?: throw AutomationException(AutomationErrorCode.BUDGET_LOCKED, uiText(Res.string.automation_sealed_locked))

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
 * sealed with an earlier key go in first; a password change makes a new key pair. Each entry's id becomes its
 * transaction's id, so one added before a crash is recognised and not added twice. One that can't be added stays sealed
 * and is tried again next time. While the budget is read-only they all do.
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
    if (writeLock.reasonFor(budgetId) != null) {
        val needed = SealedInbox(inbox, budgetId).keyIds()
        InboxPublicKeys.publish(mainDatabase, budgetId, keyring.ensure(password, needed))
        return SealedInboxResult(0, emptyList())
    }
    val preferences = AppPreferencesStore(mainDatabase).read()
    val reviewFirst = AutomationAccess.reviewFirst(preferences)
    val context = SealedContext(todayIso, reviewFirst, preferences, writeLock)
    val held = mutableListOf<HeldEntry>()
    var added = 0
    val sealed = SealedInbox(inbox, budgetId)
    val drain =
        sealed.drain(keyring) { entry, line ->
            try {
                when (applySealedEntry(vaultDatabase, budgetId, entry, context)) {
                    SealedOutcome.ADDED -> true.also { added++ }
                    SealedOutcome.THERE -> true
                    SealedOutcome.UNREADABLE -> false.also { held += unreadableEntry(line, entry.entryId) }
                }
            } catch (error: AutomationException) {
                if (error.code !in PASSING_ERRORS) held += heldEntry(line, entry, error)
                false
            }
        }
    InboxPublicKeys.publish(mainDatabase, budgetId, keyring.ensure(password, sealed.keyIds()))
    return SealedInboxResult(added, held + drain.unreadable.map { unreadableEntry(it) })
}

private val PASSING_ERRORS =
    setOf(AutomationErrorCode.SAVE_FAILED, AutomationErrorCode.READ_ONLY, AutomationErrorCode.BUDGET_LOCKED)

private enum class SealedOutcome { ADDED, THERE, UNREADABLE }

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
): SealedOutcome {
    val preferences = context.preferences
    val transactionId = sealedTransactionId(entry.entryId)
    val repository = LocalBudgetRepository(database, writeLock = ReadingOnly) { 0L }
    val ids = listOf(transactionId, TANDEM_ID_PREFIX + transactionId)
    val exists =
        ids.any { repository.findRecord(budgetId, TRANSACTION_RECORD, it) != null } ||
            repository.readPendingWritesFor(budgetId, TRANSACTION_RECORD, ids).isNotEmpty()
    if (exists) return SealedOutcome.THERE
    val payload = sealedFields(entry) ?: return SealedOutcome.UNREADABLE

    fun text(name: String) = (payload[name] as? JsonPrimitive)?.contentOrNull
    val input =
        AutomationTransactionInput(
            amount = text(AMOUNT_FIELD),
            payee = text(PAYEE_FIELD),
            category = text(CATEGORY_FIELD),
            account = text(ACCOUNT_FIELD) ?: watchAccount(repository, budgetId, preferences)?.first,
            date = text(DATE_FIELD),
            notes = text(NOTES_FIELD),
            cleared = text(CLEARED_FIELD),
            externalId = text(EXTERNAL_FIELD),
            amountFormat = AutomationAmountFormat.entries.firstOrNull { it.name == text(FORMAT_FIELD) } ?: AutomationAmountFormat.BUDGET,
            transferTo = text("transfer"),
        )
    val at = (payload[AT_FIELD] as? JsonPrimitive)?.longOrNull ?: 0L
    val source = text(SOURCE_FIELD) ?: "Automation"
    val unknownCategory =
        source == WATCH_SOURCE &&
            input.category != null &&
            repository.findRecords(budgetId, CATEGORY_RECORD).matching(input.category) == null
    val added =
        addAutomatedTransaction(
            database,
            budgetId,
            input,
            source,
            context.todayIso,
            at,
            transactionId,
            context.reviewFirst || unknownCategory || (payload["review"] as? JsonPrimitive)?.booleanOrNull == true,
            writeLock = context.writeLock,
        )
    return if (added.repeated) SealedOutcome.THERE else SealedOutcome.ADDED
}

/** What can be checked without the budget: an amount with its sign, an account, the date and cleared. */
internal fun checkedForSealing(
    input: AutomationTransactionInput,
    todayIso: String,
    accountRequired: Boolean = true,
): AutomationTransactionInput {
    checkSealableAmount(input)
    if (accountRequired && automationInput(input.account) == null) {
        throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_account_missing))
    }
    automationCleared(input.cleared)
    return input.copy(date = automationDate(input.date, todayIso))
}

private fun checkSealableAmount(input: AutomationTransactionInput) {
    val amount =
        automationInput(input.amount) ?: throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_missing))
    when (input.amountFormat) {
        AutomationAmountFormat.PLAIN -> {
            automationPlainAmount(amount, null)
        }

        AutomationAmountFormat.BUDGET -> {
            if (amount.first() !in AMOUNT_SIGN_CHARACTERS) {
                throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_sign))
            }
        }
    }
}

private fun sealedPayload(
    input: AutomationTransactionInput,
    source: String,
    nowEpochMs: Long,
    holdForReview: Boolean,
): JsonObject =
    buildJsonObject {
        put("v", 1)
        automationInput(input.amount)?.let { put(AMOUNT_FIELD, it) }
        automationInput(input.payee)?.let { put(PAYEE_FIELD, it) }
        automationInput(input.category)?.let { put(CATEGORY_FIELD, it) }
        automationInput(input.account)?.let { put(ACCOUNT_FIELD, it) }
        input.date?.let { put(DATE_FIELD, it) }
        automationInput(input.notes)?.let { put(NOTES_FIELD, it) }
        automationInput(input.cleared)?.let { put(CLEARED_FIELD, it) }
        automationInput(input.externalId)?.let { put(EXTERNAL_FIELD, it) }
        automationInput(input.transferTo)?.let { put("transfer", it) }
        put(FORMAT_FIELD, input.amountFormat.name)
        put(SOURCE_FIELD, source)
        put(AT_FIELD, nowEpochMs)
        if (holdForReview) put("review", true)
    }

@OptIn(ExperimentalUuidApi::class)
internal fun sealedTransactionId(entryId: String): String = Uuid.parseHex(entryId).toString()

@OptIn(ExperimentalUuidApi::class)
private fun entryIdOf(transactionId: String): String? =
    runCatching { Uuid.parse(transactionId.removePrefix(TANDEM_ID_PREFIX)).toHexString() }.getOrNull()
