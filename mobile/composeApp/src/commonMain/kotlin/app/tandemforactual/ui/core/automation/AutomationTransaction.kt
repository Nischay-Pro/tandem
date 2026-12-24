package app.tandemforactual.ui.core.automation

import androidx.sqlite.SQLiteException
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.BulkTarget
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.markUnreviewed
import app.tandemforactual.data.store.planBulkEdit
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CATEGORY_RECORD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.IMPORTED_ID_FIELD
import app.tandemforactual.ui.core.IMPORTED_PAYEE_COLUMN
import app.tandemforactual.ui.core.IMPORTED_PAYEE_FIELD
import app.tandemforactual.ui.core.IS_CHILD_FIELD
import app.tandemforactual.ui.core.IS_PARENT_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PARENT_ID_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.PAYEE_NAME_COLUMN
import app.tandemforactual.ui.core.PAYEE_RECORD
import app.tandemforactual.ui.core.PRIVACY_MASK_NAMES_KEY
import app.tandemforactual.ui.core.PRIVACY_MODE_ENABLED_KEY
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.SCHEDULE_FIELD
import app.tandemforactual.ui.core.STARTING_BALANCE_FIELD
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.TRANSFER_ID_FIELD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.transactions.BulkSelection
import app.tandemforactual.ui.core.session.transactions.currentBody
import app.tandemforactual.ui.core.session.transactions.updateWrite
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.core.state.isOffBudgetAccount
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_added_hidden
import app.tandemforactual.ui.generated.resources.automation_added_sealed
import app.tandemforactual.ui.generated.resources.automation_added_to_approve
import app.tandemforactual.ui.generated.resources.automation_added_waiting
import app.tandemforactual.ui.generated.resources.automation_save_failed_open
import app.tandemforactual.ui.generated.resources.automation_transfer_to
import app.tandemforactual.ui.generated.resources.sync_history_added
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.getString

internal val automationWrites = Mutex()

/** What an automation app sends to add a transaction; every field is text as the app typed it or filled it from variables. */
data class AutomationTransactionInput(
    val amount: String? = null,
    val payee: String? = null,
    val category: String? = null,
    val account: String? = null,
    val date: String? = null,
    val notes: String? = null,
    val cleared: String? = null,
    val externalId: String? = null,
    val amountFormat: AutomationAmountFormat = AutomationAmountFormat.BUDGET,
    /** The account money moves to from [account]; set, it makes a transfer and payee and category are ignored. */
    val transferTo: String? = null,
)

enum class AutomationAmountFormat {
    /** Written the way the budget shows amounts, read with the keypad's parser. */
    BUDGET,

    /** A dot as the decimal mark and no grouping, the way Shortcuts and Siri hand over numbers. */
    PLAIN,
}

/** Whether the saved preferences have Hide budget amounts on with account, category and payee names hidden too. */
fun Map<String, String>.hidesNames(): Boolean = this[PRIVACY_MODE_ENABLED_KEY] == "true" && this[PRIVACY_MASK_NAMES_KEY] == "true"

data class AutomatedTransaction(
    val transactionId: String,
    val operationId: String,
    val amountMinor: Long,
    val payeeName: String?,
    val categoryName: String?,
    val repeated: Boolean,
    val displaySettings: BudgetDisplaySettings?,
    val sealed: Boolean = false,
    val held: Boolean = false,
) {
    /**
     * The notification line, such as "Added −€12.40 · Corner Café · Coffee", kept consistent with the app's Hide budget
     * amounts setting and its hidden names; a sealed entry says only when it's added.
     */
    suspend fun notificationSummary(
        hideAmounts: Boolean = false,
        hideNames: Boolean = false,
    ): String =
        if (sealed) {
            getString(Res.string.automation_added_sealed)
        } else if (hideNames) {
            summaryLead(hideAmounts).load()
        } else {
            listOfNotNull(
                summaryLead(hideAmounts).load(maskNames = false),
                payeeName.takeUnless { hideNames },
                categoryName.takeUnless { hideNames },
            ).joinToString(" · ")
        }

    private fun summaryLead(hideAmounts: Boolean): UiText {
        val amount = formatCurrency(amountMinor, displaySettings)
        return when {
            held && hideAmounts -> uiText(Res.string.automation_added_waiting)
            held -> uiText(Res.string.automation_added_to_approve, amount)
            hideAmounts -> uiText(Res.string.automation_added_hidden)
            else -> uiText(Res.string.sync_history_added, amount)
        }
    }
}

private class ResolvedTransaction(
    val account: BudgetRecordEntity,
    val amountMinor: Long,
    val date: String,
    val payee: BudgetRecordEntity?,
    val newPayeeName: String?,
    val importedPayee: String?,
    val category: BudgetRecordEntity?,
    val notes: String,
    val cleared: Boolean,
    val transferLabel: String? = null,
)

/**
 * Adds a transaction to [budgetId] through the outbox, exactly as manual entry does, so the next sync sends it and
 * Actual's rules run on it. A repeat of an [AutomationTransactionInput.externalId] within 30 days adds nothing and
 * returns the first transaction. Names resolve to the budget's own accounts, categories and payees: an unknown
 * category leaves it uncategorized, an unknown account fails, and an unknown payee is created when it syncs. With
 * [reviewFirst] its notes get Actual's `#unreviewed` tag, so it waits under To approve until approved. [writeLock] is
 * the main database's lock when [database] is an encrypted budget's.
 */
suspend fun addAutomatedTransaction(
    database: TandemDatabase,
    budgetId: String,
    input: AutomationTransactionInput,
    source: String,
    todayIso: String,
    nowEpochMs: Long,
    transactionId: String = Uuid.random().toString(),
    reviewFirst: Boolean = false,
    writeLock: WriteLock = PreferenceWriteLock(database),
): AutomatedTransaction =
    automationWrites.withLock {
        writeLock.requireAutomationWritable(budgetId)
        val repository = LocalBudgetRepository(database, writeLock = writeLock) { nowEpochMs }
        val log = AutomationLog(database, budgetId)
        val settings = repository.readBudgetDisplaySettings(budgetId)
        val externalId = automationInput(input.externalId)
        externalId?.let { log.repeatOf(it, nowEpochMs) }?.let { earlier ->
            return AutomatedTransaction(earlier.transactionId, earlier.operationId, 0, null, null, repeated = true, settings)
        }
        val resolved = resolveTransaction(repository, budgetId, input.signedForTransfer(), settings, todayIso)
        val operationId = Uuid.random().toString()
        try {
            val notes = if (reviewFirst) markUnreviewed(resolved.notes) else resolved.notes
            repository.enqueueWrite(writeRequest(operationId, budgetId, transactionId, resolved, notes, nowEpochMs))
        } catch (error: CancellationException) {
            throw error
        } catch (error: IllegalStateException) {
            throw saveFailed(error)
        } catch (error: IllegalArgumentException) {
            throw saveFailed(error)
        } catch (error: SQLiteException) {
            throw saveFailed(error)
        }
        log.add(AutomatedWrite(transactionId, operationId, externalId, source, nowEpochMs))
        AutomatedTransaction(
            transactionId,
            operationId,
            resolved.amountMinor,
            resolved.transferLabel ?: resolved.payee?.recordName() ?: resolved.newPayeeName,
            resolved.category?.recordName(),
            repeated = false,
            displaySettings = settings,
            held = reviewFirst,
        )
    }

private fun saveFailed(cause: Exception) =
    AutomationException(AutomationErrorCode.SAVE_FAILED, uiText(Res.string.automation_save_failed_open), cause)

/**
 * Approves a transaction waiting under To approve, as Approve there does: its notes lose the `#unreviewed` tag through
 * the outbox. False when it wasn't waiting or can't change until it syncs.
 */
suspend fun approveHeldTransaction(
    database: TandemDatabase,
    budgetId: String,
    transactionId: String,
    nowEpochMs: Long,
    writeLock: WriteLock = PreferenceWriteLock(database),
): Boolean =
    automationWrites.withLock {
        writeLock.requireAutomationWritable(budgetId)
        val repository = LocalBudgetRepository(database, writeLock = writeLock) { nowEpochMs }
        val record = repository.findRecord(budgetId, TRANSACTION_RECORD, transactionId) ?: return false
        val body = record.currentBody() ?: return false
        val fields = planBulkEdit(listOf(BulkTarget(transactionId, body)), BulkTransactionEdit.MarkReviewed).changes.firstOrNull()
        val pending =
            repository.readPendingWrites(budgetId).filter {
                it.recordType == TRANSACTION_RECORD && it.recordId == transactionId && it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES
            }
        val selection = BulkSelection(emptyList(), mapOf(transactionId to record), mapOf(transactionId to pending))
        val write = fields?.let { selection.updateWrite(budgetId, transactionId, it.second, nowEpochMs) } ?: return false
        repository.enqueueWrite(write.request)
        true
    }

private suspend fun resolveTransaction(
    repository: LocalBudgetRepository,
    budgetId: String,
    input: AutomationTransactionInput,
    settings: BudgetDisplaySettings?,
    todayIso: String,
): ResolvedTransaction {
    val amount =
        when (input.amountFormat) {
            AutomationAmountFormat.BUDGET -> automationAmount(input.amount, settings)
            AutomationAmountFormat.PLAIN -> automationPlainAmount(input.amount, settings)
        }
    val accounts = repository.findRecords(budgetId, ACCOUNT_RECORD)
    val account = automationAccount(accounts, automationInput(input.account))
    automationInput(input.transferTo)?.let { name ->
        val destination = automationAccount(accounts, name)
        return ResolvedTransaction(
            account = account,
            amountMinor = amount,
            date = automationDate(input.date, todayIso),
            payee = transferPayee(repository.findRecords(budgetId, PAYEE_RECORD), account, destination),
            newPayeeName = null,
            importedPayee = null,
            category = null,
            notes = automationInput(input.notes).orEmpty(),
            cleared = automationCleared(input.cleared),
            transferLabel = getString(Res.string.automation_transfer_to, destination.recordName() ?: name),
        )
    }
    val payeeChoice = automationInput(input.payee)?.let { automationPayeeChoice(repository.findRecords(budgetId, PAYEE_RECORD), it) }
    val category =
        automationInput(input.category)
            ?.takeUnless { account.recordBody().isOffBudgetAccount() }
            ?.let { text -> repository.findRecords(budgetId, CATEGORY_RECORD).matching(text) }
    return ResolvedTransaction(
        account = account,
        amountMinor = amount,
        date = automationDate(input.date, todayIso),
        payee = payeeChoice?.payee,
        newPayeeName = payeeChoice?.newName,
        importedPayee = payeeChoice?.importedText,
        category = category,
        notes = automationInput(input.notes).orEmpty(),
        cleared = automationCleared(input.cleared),
    )
}

private fun writeRequest(
    operationId: String,
    budgetId: String,
    transactionId: String,
    resolved: ResolvedTransaction,
    notes: String,
    nowEpochMs: Long,
): LocalWriteRequest {
    val payeeId = resolved.payee?.recordId
    val categoryId = resolved.category?.recordId
    val patch =
        buildJsonObject {
            put(ACCOUNT_FIELD, resolved.account.recordId)
            put(AMOUNT_FIELD, resolved.amountMinor)
            put(DATE_FIELD, resolved.date)
            put(PAYEE_FIELD, payeeId?.let(::JsonPrimitive) ?: JsonNull)
            resolved.newPayeeName?.let { put(PAYEE_NAME_COLUMN, it) }
            resolved.importedPayee?.let { put(IMPORTED_PAYEE_COLUMN, it) }
            put(CATEGORY_FIELD, categoryId?.let(::JsonPrimitive) ?: JsonNull)
            put(NOTES_FIELD, notes)
            put(CLEARED_FIELD, resolved.cleared)
        }
    return LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = operationId,
        budgetId = budgetId,
        recordType = TRANSACTION_RECORD,
        recordId = transactionId,
        action = LocalWriteAction.CREATE,
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = patch.toString(),
        optimisticJson = optimisticTransaction(transactionId, patch, resolved.importedPayee ?: resolved.newPayeeName).toString(),
        createdAtEpochMs = nowEpochMs,
        optimisticProjection =
            LocalRecordProjection(
                recordDate = resolved.date,
                accountId = resolved.account.recordId,
                categoryId = categoryId,
                payeeId = payeeId,
                amountMinor = resolved.amountMinor,
                budgetMonth = monthIdOf(resolved.date),
            ),
    )
}

private fun optimisticTransaction(
    transactionId: String,
    patch: JsonObject,
    importedPayee: String?,
): JsonObject =
    JsonObject(
        patch - PAYEE_NAME_COLUMN - IMPORTED_PAYEE_COLUMN +
            mapOf(
                ID_FIELD to JsonPrimitive(transactionId),
                RECONCILED_FIELD to JsonNull,
                IMPORTED_ID_FIELD to JsonNull,
                IMPORTED_PAYEE_FIELD to (importedPayee?.let(::JsonPrimitive) ?: JsonNull),
                STARTING_BALANCE_FIELD to JsonNull,
                SCHEDULE_FIELD to JsonNull,
                TRANSFER_ID_FIELD to JsonNull,
                IS_PARENT_FIELD to JsonPrimitive(false),
                IS_CHILD_FIELD to JsonPrimitive(false),
                PARENT_ID_FIELD to JsonNull,
                SUBTRANSACTIONS_FIELD to JsonArray(emptyList()),
            ),
    )

/** Whether Privacy Mode hides names too, as well as amounts. */
internal fun namesHidden(preferences: Map<String, String>): Boolean =
    preferences[PRIVACY_MODE_ENABLED_KEY]?.toBooleanStrictOrNull() == true &&
        preferences[PRIVACY_MASK_NAMES_KEY]?.toBooleanStrictOrNull() == true
