@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.POSTED_BILL_FIELD
import app.tandemforactual.data.store.transactionTakesCategory
import app.tandemforactual.ui.core.SPLIT_CATEGORY
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.TRANSFER_ID_FIELD
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.design.templates.financeIcon
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import org.jetbrains.compose.resources.DrawableResource

/** Every transaction waiting for a category, leaving out off-budget accounts, which never carry one. */
internal fun liveUncategorizedItems(
    records: List<BudgetRecordEntity>,
    accountRecords: List<BudgetRecordEntity>,
    payeeRecords: List<BudgetRecordEntity>,
    categoryRecords: List<BudgetRecordEntity>,
    displaySettings: BudgetDisplaySettings?,
    merchantIconMatcher: MerchantIconMatcherPack?,
    todayIso: String,
    dateLabels: TransactionDateLabels,
    missing: MissingNames,
): List<TransactionItem> {
    val offBudget = offBudgetAccountIds(accountRecords)
    return buildLiveTransactionItems(
        records.filter { it.accountId !in offBudget },
        accountRecords,
        payeeRecords,
        categoryRecords,
        displaySettings,
        merchantIconMatcher,
        todayIso,
        dateLabels,
        missing,
    ).uncategorized()
}

/** The ids of off-budget accounts, whose transactions never carry a category in Actual. */
internal fun offBudgetAccountIds(accountRecords: List<BudgetRecordEntity>): Set<String> =
    accountRecords.filter { it.recordBody().isOffBudgetAccount() }.mapTo(mutableSetOf()) { it.recordId }

/** The category a row shows: blank for an off-budget account's transaction, which has none, else the name or "Uncategorized". */
internal fun transactionCategoryName(
    categoryId: String?,
    accountId: String?,
    categories: Map<String, String>,
    offBudgetAccounts: Set<String>,
    deletedCategory: String,
): String =
    when {
        categoryId != null -> categories[categoryId] ?: deletedCategory
        accountId in offBudgetAccounts -> ""
        else -> "Uncategorized"
    }

internal fun buildLiveTransactionItems(
    records: List<BudgetRecordEntity>,
    accountRecords: List<BudgetRecordEntity>,
    payeeRecords: List<BudgetRecordEntity>,
    categoryRecords: List<BudgetRecordEntity>,
    displaySettings: BudgetDisplaySettings?,
    merchantIconMatcher: MerchantIconMatcherPack?,
    todayIso: String,
    dateLabels: TransactionDateLabels,
    missing: MissingNames,
    categoryTransfers: Map<String, String> = emptyMap(),
): List<TransactionItem> {
    val accounts = accountRecords.namesById()
    val payees = payeeRecords.namesById()
    val categories = categoryRecords.namesById()
    val offBudget = offBudgetAccountIds(accountRecords)
    val transferPayees = transferPayeesOffBudget(records, payeeRecords, offBudget)
    val payeeIconCache = mutableMapOf<String, DrawableResource?>()
    val postedBy = records.mapNotNull { it.postedByOperation()?.let { operation -> it.recordId to operation } }.toMap()
    return records.mapNotNull { record ->
        val amount = record.amountMinor ?: return@mapNotNull null
        val payeeName = record.payeeId?.let(payees::get)
        val pendingSplit = !record.isParent && record.categoryId == null && record.localJson.hasSplitLines()
        val transferToOffBudget = record.payeeId?.let(transferPayees::get)?.takeUnless { record.isParent || pendingSplit }
        val categoryId = record.categoryId?.let { categoryTransfers[it] ?: it }
        val categoryName =
            when {
                pendingSplit -> SPLIT_CATEGORY
                else -> transactionCategoryName(categoryId, record.accountId, categories, offBudget, missing.deletedCategory)
            }
        val displayedPayee = payeeName ?: record.payeeLabel(missing)
        TransactionItem(
            payee = displayedPayee,
            category = categoryName,
            dateLabel = formatTransactionListDate(record.recordDate, todayIso, dateLabels),
            amountMinorUnits = amount,
            icon = displayedPayee.take(1).uppercase(),
            categoryIcon = financeIcon(categoryName),
            merchantIcon = payeeIconCache.getOrPut(displayedPayee) { merchantIconMatcher?.iconFor(displayedPayee) },
            account = record.accountLabel(accounts, missing),
            accountId = record.accountId,
            recordId = record.recordId,
            notes = record.notes.orEmpty(),
            displaySettings = displaySettings,
            dateIso = record.recordDate.orEmpty(),
            payeeId = record.payeeId,
            categoryId = categoryId,
            cleared = record.cleared,
            reconciled = record.reconciled,
            approved = record.approved,
            matched = record.matched,
            isTransfer = record.transfer == true || transferToOffBudget != null,
            isSplitParent = record.isParent,
            isPendingSplit = pendingSplit,
            takesCategory = transactionTakesCategory(record.accountId in offBudget, transferToOffBudget),
            transferOwnerId = record.takeIf { it.localJson != null }?.recordBody()?.stringValue(TRANSFER_ID_FIELD),
            postedByOperationId = record.postedByOperation() ?: record.parentId?.let(postedBy::get),
        )
    }
}

/** For each transfer payee in [records], whether the account it moves money to is off budget. */
private fun transferPayeesOffBudget(
    records: List<BudgetRecordEntity>,
    payeeRecords: List<BudgetRecordEntity>,
    offBudgetAccounts: Set<String>,
): Map<String, Boolean> {
    val used = records.mapNotNullTo(mutableSetOf()) { it.payeeId }
    return payeeRecords
        .filter { it.recordId in used }
        .mapNotNull { payee -> payee.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN)?.let { payee.recordId to (it in offBudgetAccounts) } }
        .toMap()
}

internal fun BudgetRecordEntity.postedByOperation(): String? = takeIf { it.localJson != null }?.recordBody()?.stringValue(POSTED_BILL_FIELD)

private fun BudgetRecordEntity.payeeLabel(missing: MissingNames): String = payeeId?.let { missing.deletedPayee } ?: missing.payee

private fun BudgetRecordEntity.accountLabel(
    accounts: Map<String, String>,
    missing: MissingNames,
): String = accountId?.let { accounts[it] ?: missing.deletedAccount } ?: missing.account

private fun List<BudgetRecordEntity>.namesById(): Map<String, String> =
    mapNotNull { record -> record.recordName()?.let { record.recordId to it } }.toMap()

/** A picker choice; [balanceMinor] is what a category has available, shown beside its name. */
internal data class SelectorItem(
    val id: String,
    val label: String,
    val balanceMinor: Long? = null,
)

/** A picker section: [pinned] ones such as Recent come before loose choices, and [searchByTitle] lets search match its title. */
internal data class SelectorGroup(
    val title: String,
    val items: List<SelectorItem>,
    val key: String = title,
    val pinned: Boolean = false,
    val searchByTitle: Boolean = false,
)

/** Whether a transaction saved on this device but not yet sent is a split, so it reads "Split" until Actual has its lines. */
internal fun String?.hasSplitLines(): Boolean =
    this != null &&
        runCatching {
            (Json.parseToJsonElement(this).jsonObject[SUBTRANSACTIONS_FIELD] as? JsonArray)?.isNotEmpty() == true
        }.getOrDefault(false)
