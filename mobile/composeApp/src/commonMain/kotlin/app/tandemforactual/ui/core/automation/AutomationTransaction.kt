package app.tandemforactual.ui.core.automation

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
import app.tandemforactual.data.store.cleanMerchantText
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.learnPayeeBoilerplate
import app.tandemforactual.data.store.markUnreviewed
import app.tandemforactual.data.store.planBulkEdit
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.TransactionDateValidationStatus
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.transactionAmountInputError
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.validateTransactionDate
import app.tandemforactual.ui.core.session.transactions.BulkSelection
import app.tandemforactual.ui.core.session.transactions.currentBody
import app.tandemforactual.ui.core.session.transactions.updateWrite
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.isOffBudgetAccount
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.design.inputs.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_account_closed
import app.tandemforactual.ui.generated.resources.automation_account_missing
import app.tandemforactual.ui.generated.resources.automation_account_unknown
import app.tandemforactual.ui.generated.resources.automation_added_hidden
import app.tandemforactual.ui.generated.resources.automation_added_sealed
import app.tandemforactual.ui.generated.resources.automation_added_to_approve
import app.tandemforactual.ui.generated.resources.automation_added_waiting
import app.tandemforactual.ui.generated.resources.automation_amount_decimals
import app.tandemforactual.ui.generated.resources.automation_amount_missing
import app.tandemforactual.ui.generated.resources.automation_amount_sign
import app.tandemforactual.ui.generated.resources.automation_amount_whole
import app.tandemforactual.ui.generated.resources.automation_amount_zero
import app.tandemforactual.ui.generated.resources.automation_cleared_value
import app.tandemforactual.ui.generated.resources.automation_date_format
import app.tandemforactual.ui.generated.resources.automation_date_too_far
import app.tandemforactual.ui.generated.resources.automation_save_failed_open
import app.tandemforactual.ui.generated.resources.automation_transfer_payee
import app.tandemforactual.ui.generated.resources.automation_transfer_same
import app.tandemforactual.ui.generated.resources.automation_transfer_to
import app.tandemforactual.ui.generated.resources.automation_transfer_unknown
import app.tandemforactual.ui.generated.resources.session_amount_largest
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

private val automationWrites = Mutex()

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
     * amounts setting; a sealed entry says only when it's added.
     */
    suspend fun notificationSummary(hideAmounts: Boolean = false): String =
        if (sealed) {
            getString(Res.string.automation_added_sealed)
        } else {
            listOfNotNull(summaryLead(hideAmounts).load(), payeeName, categoryName).joinToString(" · ")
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
    transactionId: String = "tandem:${Uuid.random()}",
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
        } catch (error: Exception) {
            throw AutomationException(AutomationErrorCode.SAVE_FAILED, uiText(Res.string.automation_save_failed_open))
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
        val record = repository.findRecord(budgetId, "transaction", transactionId) ?: return false
        val body = record.currentBody() ?: return false
        val fields = planBulkEdit(listOf(BulkTarget(transactionId, body)), BulkTransactionEdit.MarkReviewed).changes.firstOrNull()
        val pending =
            repository.readPendingWrites(budgetId).filter {
                it.recordType == "transaction" && it.recordId == transactionId && it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES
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
    val accounts = repository.findRecords(budgetId, "account")
    val account = automationAccount(accounts, automationInput(input.account))
    automationInput(input.transferTo)?.let { name ->
        val destination = automationAccount(accounts, name)
        return ResolvedTransaction(
            account = account,
            amountMinor = amount,
            date = automationDate(input.date, todayIso),
            payee = transferPayee(repository.findRecords(budgetId, "payee"), account, destination),
            newPayeeName = null,
            importedPayee = null,
            category = null,
            notes = automationInput(input.notes).orEmpty(),
            cleared = automationCleared(input.cleared),
            transferLabel = getString(Res.string.automation_transfer_to, destination.recordName() ?: name),
        )
    }
    val payeeChoice = automationInput(input.payee)?.let { automationPayeeChoice(repository.findRecords(budgetId, "payee"), it) }
    val category =
        automationInput(input.category)
            ?.takeUnless { account.recordBody().isOffBudgetAccount() }
            ?.let { text -> repository.findRecords(budgetId, "category").matching(text) }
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

/** The amount in minor units, read with the keypad's strict parser; the sign must be given, `-` for money out. */
internal fun automationAmount(
    text: String?,
    settings: BudgetDisplaySettings?,
): Long {
    val value = automationInput(text) ?: throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_missing))
    if (value.first() !in "+-−") {
        throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_sign))
    }
    val amount =
        parseAmountMinorUnits(value, settings)
            ?: throw AutomationException(AutomationErrorCode.AMOUNT, transactionAmountInputError(value, settings))
    return checkedAmount(amount, settings)
}

private val PLAIN_AMOUNT = Regex("""^([+-])(\d{1,12})(?:\.(\d{1,6}))?$""")

/** A signed amount written with a dot, such as "-12.4"; more decimals than the budget's currency has are refused. */
internal fun automationPlainAmount(
    text: String?,
    settings: BudgetDisplaySettings?,
): Long {
    val value =
        automationInput(text)?.replace('−', '-')
            ?: throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_missing))
    val match =
        PLAIN_AMOUNT.matchEntire(value)
            ?: throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_sign))
    val (sign, whole, fraction) = match.destructured
    val digits = (settings?.currencyFractionDigits ?: 2).coerceIn(0, 2)
    val kept = fraction.trimEnd('0')
    if (kept.length > digits) {
        throw AutomationException(
            AutomationErrorCode.AMOUNT,
            if (digits == 0) {
                uiText(Res.string.automation_amount_whole)
            } else {
                pluralUiText(Res.plurals.automation_amount_decimals, digits, digits)
            },
        )
    }
    val magnitude = whole.toLong() * 100 + kept.padEnd(2, '0').toLong()
    return checkedAmount(if (sign == "-") -magnitude else magnitude, settings)
}

private fun checkedAmount(
    amount: Long,
    settings: BudgetDisplaySettings?,
): Long {
    if (amount == 0L) throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_zero))
    if (amount == Long.MIN_VALUE || kotlin.math.abs(amount) > MAX_TRANSACTION_AMOUNT_MINOR_UNITS) {
        throw AutomationException(
            AutomationErrorCode.AMOUNT,
            uiText(Res.string.session_amount_largest, formatCurrency(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, settings)),
        )
    }
    return amount
}

internal fun automationAccount(
    accounts: List<BudgetRecordEntity>,
    text: String?,
): BudgetRecordEntity {
    val name = text ?: throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_account_missing))
    val account =
        accounts.matching(name)
            ?: throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_account_unknown, name))
    if (account.recordBody()?.booleanValue("closed") == true) {
        throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_account_closed, account.recordName() ?: name))
    }
    return account
}

/** Which payee automation text means, the name for a new one, and the text as it came when that was cleaned up. */
internal data class AutomationPayeeChoice(
    val payee: BudgetRecordEntity?,
    val newName: String?,
    val importedText: String?,
)

/**
 * An exact payee first; otherwise the text with a card processor's tag and bank detail taken off, matched again or
 * used as the new payee's name. The original text stays as the imported payee so rules still see it.
 */
internal fun automationPayeeChoice(
    payees: List<BudgetRecordEntity>,
    text: String,
): AutomationPayeeChoice {
    automationPayee(payees, text)?.let { return AutomationPayeeChoice(it, null, null) }
    val cleaned = cleanMerchantText(text, learnPayeeBoilerplate(payees.mapNotNull { it.recordName() }))
    if (cleaned == text) return AutomationPayeeChoice(null, text, null)
    val matched = automationPayee(payees, cleaned)
    return AutomationPayeeChoice(matched, cleaned.takeIf { matched == null }, text)
}

/** A transfer's amount without a sign moves money out of the account, to the account it's transferred to. */
internal fun AutomationTransactionInput.signedForTransfer(): AutomationTransactionInput {
    val text = automationInput(amount)
    if (automationInput(transferTo) == null || text == null || text.first() in "+-−") return this
    return copy(amount = "-$text")
}

/** The payee that moves money into [destination]; Actual adds the matching transaction there. */
internal fun transferPayee(
    payees: List<BudgetRecordEntity>,
    account: BudgetRecordEntity,
    destination: BudgetRecordEntity,
): BudgetRecordEntity {
    if (destination.recordId == account.recordId) {
        throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_transfer_same))
    }
    return payees.firstOrNull { !it.localDeleted && it.recordBody()?.stringValue("transfer_acct") == destination.recordId }
        ?: throw AutomationException(
            AutomationErrorCode.ACCOUNT,
            uiText(Res.string.automation_transfer_unknown, destination.recordName() ?: destination.recordId),
        )
}

/** An existing payee by id or name, or null to create one with that name; transfer payees are refused. */
internal fun automationPayee(
    payees: List<BudgetRecordEntity>,
    text: String,
): BudgetRecordEntity? {
    val payee = payees.matching(text) ?: return null
    if (!payee.recordBody()?.stringValue("transfer_acct").isNullOrBlank()) {
        throw AutomationException(AutomationErrorCode.PAYEE, uiText(Res.string.automation_transfer_payee))
    }
    return payee
}

internal fun automationDate(
    text: String?,
    todayIso: String,
): String {
    val value = automationInput(text) ?: return todayIso
    val validation = validateTransactionDate(value, todayIso, confirmedFutureDate = null)
    return when (validation.status) {
        TransactionDateValidationStatus.VALID -> {
            checkNotNull(validation.date)
        }

        TransactionDateValidationStatus.CONFIRMATION_REQUIRED -> {
            throw AutomationException(AutomationErrorCode.DATE, uiText(Res.string.automation_date_too_far))
        }

        else -> {
            throw AutomationException(AutomationErrorCode.DATE, uiText(Res.string.automation_date_format, todayIso))
        }
    }
}

internal fun automationCleared(text: String?): Boolean =
    when (automationInput(text)?.lowercase()) {
        null, "false", "no", "0", "off" -> false
        "true", "yes", "1", "on" -> true
        else -> throw AutomationException(AutomationErrorCode.CLEARED, uiText(Res.string.automation_cleared_value))
    }

/** The record with this id, or else the first with this name, ignoring case. */
internal fun List<BudgetRecordEntity>.matching(text: String): BudgetRecordEntity? =
    firstOrNull { it.recordId == text } ?: firstOrNull { it.recordName()?.trim().equals(text, ignoreCase = true) }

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
            put("account", resolved.account.recordId)
            put("amount", resolved.amountMinor)
            put("date", resolved.date)
            put("payee", payeeId?.let(::JsonPrimitive) ?: JsonNull)
            resolved.newPayeeName?.let { put("payee_name", it) }
            resolved.importedPayee?.let { put("imported_payee", it) }
            put("category", categoryId?.let(::JsonPrimitive) ?: JsonNull)
            put("notes", notes)
            put("cleared", resolved.cleared)
        }
    return LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = operationId,
        budgetId = budgetId,
        recordType = "transaction",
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
                budgetMonth = resolved.date.take(7),
            ),
    )
}

private fun optimisticTransaction(
    transactionId: String,
    patch: JsonObject,
    importedPayee: String?,
): JsonObject =
    JsonObject(
        patch - "payee_name" - "imported_payee" +
            mapOf(
                "id" to JsonPrimitive(transactionId),
                "reconciled" to JsonNull,
                "importedId" to JsonNull,
                "importedPayee" to (importedPayee?.let(::JsonPrimitive) ?: JsonNull),
                "startingBalance" to JsonNull,
                "schedule" to JsonNull,
                "transferId" to JsonNull,
                "isParent" to JsonPrimitive(false),
                "isChild" to JsonPrimitive(false),
                "parentId" to JsonNull,
                "subtransactions" to JsonArray(emptyList()),
            ),
    )
