package app.tandemforactual.ui.core.session.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.RULES_SET_CATEGORY
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.format.TransactionDateValidationStatus
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.transactionAmountInputError
import app.tandemforactual.ui.core.format.transactionDateValidationMessage
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.validateTransactionDate
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.budget.hasPendingTransactionDependency
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.stringValue
import app.tandemforactual.ui.core.session.transactions.TransactionController
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.isOffBudgetAccount
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.design.inputs.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_add_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_amount_above_zero
import app.tandemforactual.ui.generated.resources.session_amount_largest
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_choose_account_before_saving
import app.tandemforactual.ui.generated.resources.session_choose_category_before_saving
import app.tandemforactual.ui.generated.resources.session_choose_different_destination
import app.tandemforactual.ui.generated.resources.session_choose_existing_payee
import app.tandemforactual.ui.generated.resources.session_choose_open_account
import app.tandemforactual.ui.generated.resources.session_choose_transfer_destination
import app.tandemforactual.ui.generated.resources.session_choose_transfer_type
import app.tandemforactual.ui.generated.resources.session_transaction_add_rejected
import app.tandemforactual.ui.generated.resources.session_transaction_added
import app.tandemforactual.ui.generated.resources.session_transaction_already_in_actual
import app.tandemforactual.ui.generated.resources.session_transaction_save_unconfirmed
import app.tandemforactual.ui.generated.resources.session_transaction_saved_waiting
import app.tandemforactual.ui.generated.resources.session_transaction_saved_waiting_long
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal suspend fun TransactionController.createTransaction(
    budgetId: String,
    accountId: String,
    payeeId: String?,
    categoryId: String?,
    amountText: String,
    dateText: String,
    notes: String,
    encryptionPassword: String?,
    displaySettings: BudgetDisplaySettings? = null,
    isTransfer: Boolean = false,
    confirmedFutureDate: String? = null,
    splitLines: List<Pair<Long, String>>? = null,
    rulesSetCategory: Boolean = false,
): Boolean {
    host.reportTransactionWriteMessage(null)
    if (host.refuseWriteInReadOnlyMode()) return false
    if (!host.isCurrentIdentityCacheOwner()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_add_transaction_wrong_account))
        return false
    }
    val amount = parseNewTransactionAmount(amountText, displaySettings) ?: return false
    val date = validNewTransactionDate(dateText, confirmedFutureDate) ?: return false
    val localRepository = host.repository
    val coordinator = host.syncCoordinator
    if (localRepository == null || coordinator == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_budget_data_unavailable))
        return false
    }
    val target =
        validatedNewTransactionTarget(
            budgetId,
            accountId,
            payeeId,
            categoryId,
            isTransfer,
            splitLines,
        ) ?: return false
    val writeRequest = prepareNewTransactionWriteRequest(budgetId, target, amount, date, payeeId, notes, rulesSetCategory)
    return saveNewTransaction(localRepository, budgetId, encryptionPassword, writeRequest)
}

private fun TransactionController.prepareNewTransactionWriteRequest(
    budgetId: String,
    target: ValidatedNewTransactionTarget,
    amount: Long,
    date: String,
    payeeId: String?,
    notes: String,
    rulesSetCategory: Boolean,
): LocalWriteRequest {
    val transactionId = "tandem:${Uuid.random()}"
    val operationId = Uuid.random().toString()
    val split = target.splitLines?.let(::splitLinesJson)
    val requestedCategoryId = target.categoryId.takeIf { split == null }
    val patch =
        newTransactionPatch(target.account, amount, date, payeeId, requestedCategoryId, notes)
            .withSplit(split)
            .let { if (rulesSetCategory) JsonObject(it + (RULES_SET_CATEGORY to JsonPrimitive(true))) else it }
    val optimistic =
        newTransactionOptimistic(
            transactionId,
            target.account,
            amount,
            date,
            payeeId,
            requestedCategoryId,
            notes,
        ).withSplit(split)
    return newTransactionWriteRequest(
        operationId,
        budgetId,
        transactionId,
        target.account,
        amount,
        date,
        payeeId,
        requestedCategoryId,
        patch,
        optimistic,
    )
}

private suspend fun TransactionController.saveNewTransaction(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    encryptionPassword: String?,
    writeRequest: LocalWriteRequest,
): Boolean {
    host.markSavingTransaction(true)
    try {
        localRepository.enqueueWrite(writeRequest)
        val summary =
            if (host.budgetQueue.hasPendingTransactionDependency(budgetId)) {
                null
            } else {
                host.synchronize(budgetId, encryptionPassword)
            }
        val savedWrite = localRepository.findWrite(writeRequest.operationId)
        host.reportTransactionWriteMessage(newTransactionSaveMessage(savedWrite?.status, summary))
        host.loadLocalRecords(budgetId)
        return savedWrite?.status in setOf("committed", "queued")
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        host.reportTransactionWriteMessage(
            localStorageFailureMessage(
                error,
                uiText(Res.string.session_transaction_save_unconfirmed),
            ),
        )
        host.loadLocalRecords(budgetId)
        return false
    } finally {
        host.markSavingTransaction(false)
    }
}

/** Account and applicable transaction fields after filtering and validation. */
private data class ValidatedNewTransactionTarget(
    val account: BudgetRecordEntity,
    val categoryId: String?,
    val splitLines: List<Pair<Long, String>>?,
)

private fun TransactionController.validatedNewTransactionTarget(
    budgetId: String,
    accountId: String,
    payeeId: String?,
    categoryId: String?,
    isTransfer: Boolean,
    splitLines: List<Pair<Long, String>>?,
): ValidatedNewTransactionTarget? {
    val account = newTransactionAccount(accountId) ?: return null
    val offBudget = account.recordBody().isOffBudgetAccount()
    val requestedCategoryId = categoryId.takeUnless { isTransfer || offBudget }
    val requestedSplitLines = splitLines.takeUnless { isTransfer || offBudget }
    if (
        !validNewTransactionTarget(
            budgetId,
            account,
            payeeId,
            requestedCategoryId,
            isTransfer,
            requestedSplitLines,
        )
    ) {
        return null
    }
    return ValidatedNewTransactionTarget(account, requestedCategoryId, requestedSplitLines)
}

/** Validates the account, payee, applicable category, and split categories. */
private fun TransactionController.validNewTransactionTarget(
    budgetId: String,
    account: BudgetRecordEntity,
    payeeId: String?,
    categoryId: String?,
    isTransfer: Boolean,
    splitLines: List<Pair<Long, String>>?,
): Boolean {
    if (!validateNewTransactionPayee(account.recordId, payeeId, isTransfer)) return false
    if (!validateNewTransactionCategory(budgetId, categoryId)) return false
    if (splitLines?.any { (_, lineCategory) -> !validateNewTransactionCategory(budgetId, lineCategory) } == true) return false
    return true
}

private fun TransactionController.parseNewTransactionAmount(
    amountText: String,
    displaySettings: BudgetDisplaySettings?,
): Long? {
    val amount = parseAmountMinorUnits(amountText, displaySettings)
    if (amount == null) {
        host.reportTransactionWriteMessage(transactionAmountInputError(amountText, displaySettings).asUiText())
        return null
    }
    if (amount == 0L) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_amount_above_zero))
        return null
    }
    if (amount == Long.MIN_VALUE || kotlin.math.abs(amount) > MAX_TRANSACTION_AMOUNT_MINOR_UNITS) {
        host.reportTransactionWriteMessage(
            uiText(Res.string.session_amount_largest, formatCurrency(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, displaySettings)),
        )
        return null
    }
    return amount
}

private fun TransactionController.validNewTransactionDate(
    dateText: String,
    confirmedFutureDate: String?,
): String? {
    val dateValidation = validateTransactionDate(dateText, host.currentDateIso(), confirmedFutureDate)
    if (dateValidation.status != TransactionDateValidationStatus.VALID) {
        host.reportTransactionWriteMessage(transactionDateValidationMessage(dateValidation)?.asUiText())
        return null
    }
    return checkNotNull(dateValidation.date)
}

private fun TransactionController.newTransactionAccount(accountId: String): BudgetRecordEntity? {
    val account = host.accountRecords.firstOrNull { it.recordId == accountId }
    if (account == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_account_before_saving))
        return null
    }
    if (account.recordBody()?.booleanValue("closed") == true) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_open_account))
        return null
    }
    return account
}

private fun TransactionController.validateNewTransactionPayee(
    accountId: String,
    payeeId: String?,
    isTransfer: Boolean,
): Boolean {
    if (payeeId != null && host.payeeRecords.none { it.recordId == payeeId }) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_existing_payee))
        return false
    }
    val transferDestinationId =
        payeeId
            ?.let { id -> host.payeeRecords.firstOrNull { it.recordId == id } }
            ?.recordBody()
            ?.stringValue("transfer_acct")
    if (isTransfer && transferDestinationId.isNullOrBlank()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_transfer_destination))
        return false
    }
    if (isTransfer && transferDestinationId == accountId) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_different_destination))
        return false
    }
    if (!isTransfer && !transferDestinationId.isNullOrBlank()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_transfer_type))
        return false
    }
    return true
}

private fun TransactionController.validateNewTransactionCategory(
    budgetId: String,
    categoryId: String?,
): Boolean {
    val categoryIsPending =
        categoryId != null &&
            host.budgetQueue.budgetReorderQueue.moves.any {
                it.budgetId == budgetId &&
                    it.itemId == categoryId &&
                    it.kind in setOf(BudgetReorderKind.CREATE_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_CREATE)
            }
    if (categoryId != null && host.categoryRecords.none { it.recordId == categoryId } && !categoryIsPending) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_choose_category_before_saving))
        return false
    }
    return true
}

private fun newTransactionPatch(
    account: BudgetRecordEntity,
    amount: Long,
    date: String,
    payeeId: String?,
    requestedCategoryId: String?,
    notes: String,
): JsonObject =
    buildJsonObject {
        put("account", account.recordId)
        put("amount", amount)
        put("date", date)
        put("payee", payeeId?.let(::JsonPrimitive) ?: JsonNull)
        put("category", requestedCategoryId?.let(::JsonPrimitive) ?: JsonNull)
        put("notes", notes)
        put("cleared", false)
    }

private fun newTransactionOptimistic(
    transactionId: String,
    account: BudgetRecordEntity,
    amount: Long,
    date: String,
    payeeId: String?,
    categoryId: String?,
    notes: String,
): JsonObject =
    buildJsonObject {
        put("id", transactionId)
        put("account", account.recordId)
        put("amount", amount)
        put("date", date)
        put("payee", payeeId?.let(::JsonPrimitive) ?: JsonNull)
        put("category", categoryId?.let(::JsonPrimitive) ?: JsonNull)
        put("notes", notes)
        put("cleared", false)
        put("reconciled", JsonNull)
        put("importedId", JsonNull)
        put("importedPayee", JsonNull)
        put("startingBalance", JsonNull)
        put("schedule", JsonNull)
        put("transferId", JsonNull)
        put("isParent", false)
        put("isChild", false)
        put("parentId", JsonNull)
        put("subtransactions", JsonArray(emptyList()))
    }

private fun newTransactionSaveMessage(
    status: String?,
    summary: BudgetSyncSummary?,
): UiText =
    when (status) {
        "committed" -> {
            uiText(Res.string.session_transaction_added)
        }

        "queued" -> {
            uiText(Res.string.session_transaction_saved_waiting)
        }

        "conflict" -> {
            uiText(Res.string.session_transaction_already_in_actual)
        }

        "uncertain", "sending" -> {
            uiText(Res.string.session_transaction_save_unconfirmed)
        }

        "rejected" -> {
            uiText(Res.string.session_transaction_add_rejected)
        }

        else -> {
            if (summary == null) {
                uiText(Res.string.session_transaction_save_unconfirmed)
            } else {
                uiText(Res.string.session_transaction_saved_waiting_long)
            }
        }
    }

private fun TransactionController.newTransactionWriteRequest(
    operationId: String,
    budgetId: String,
    transactionId: String,
    account: BudgetRecordEntity,
    amount: Long,
    date: String,
    payeeId: String?,
    requestedCategoryId: String?,
    patch: JsonObject,
    optimistic: JsonObject,
): LocalWriteRequest =
    LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = operationId,
        budgetId = budgetId,
        recordType = "transaction",
        recordId = transactionId,
        action = LocalWriteAction.CREATE,
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = patch.toString(),
        optimisticJson = optimistic.toString(),
        createdAtEpochMs = host.nowEpochMillis(),
        optimisticProjection =
            LocalRecordProjection(
                recordDate = date,
                accountId = account.recordId,
                categoryId = requestedCategoryId,
                payeeId = payeeId,
                amountMinor = amount,
                budgetMonth = date.take(7),
            ),
    )

/** A split's lines as the outbox sends them: each an amount and a category. */
private fun splitLinesJson(lines: List<Pair<Long, String>>): JsonArray =
    JsonArray(
        lines.map { (amount, category) ->
            buildJsonObject {
                put("amount", amount)
                put("category", category)
            }
        },
    )

private fun JsonObject.withSplit(split: JsonArray?): JsonObject =
    if (split ==
        null
    ) {
        this
    } else {
        JsonObject(this + ("subtransactions" to split))
    }
