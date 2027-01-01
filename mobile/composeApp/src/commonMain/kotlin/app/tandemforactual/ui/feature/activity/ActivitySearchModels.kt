@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.counting.flowKinds
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.SavedSearch
import app.tandemforactual.data.planning.SavedSearchFilter
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.splitPartIds
import app.tandemforactual.ui.core.CAT_GROUP_COLUMN
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.MAX_SAVED_SEARCH_NAME_LENGTH
import app.tandemforactual.ui.core.SPLIT_CATEGORY
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatTransactionListDate
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.transactionCategoryName
import app.tandemforactual.ui.design.templates.financeIcon
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_saved_search_filters
import app.tandemforactual.ui.generated.resources.activity_search_all_transactions
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal fun TransactionItem.toActivitySearchRecord(): ActivitySearchRecord =
    ActivitySearchRecord(
        payee = payee,
        payeeId = payeeId,
        account = account,
        accountId = accountId,
        category = category,
        categoryId = categoryId,
        notes = notes,
        dateIso = dateIso,
        amountMinorUnits = amountMinorUnits,
        cleared = cleared,
        reconciled = reconciled,
        approved = approved,
        matched = matched,
        transfer = isTransfer,
        recordId = recordId,
    )

/** A category's group, for the group filter. */
internal data class ActivityCategoryGroup(
    val groupId: String?,
    val groupName: String,
)

/** Each category's group by category id, read from the budget's category and group records. */
internal fun activityCategoryGroups(
    categories: List<BudgetRecordEntity>,
    groups: List<BudgetRecordEntity>,
): Map<String, ActivityCategoryGroup> {
    val groupsById = groups.associateBy { it.recordId }
    return categories
        .mapNotNull { record ->
            val body = record.recordBody() ?: return@mapNotNull null
            val groupId = body.stringValue(GROUP_FIELD) ?: body.stringValue(CAT_GROUP_COLUMN) ?: body.stringValue(GROUP_ID_COLUMN)
            val group = groupId?.let(groupsById::get)
            record.recordId to ActivityCategoryGroup(groupId, group?.recordName().orEmpty())
        }.toMap()
}

internal fun buildSearchActivityRecords(
    records: List<SearchableBudgetTransaction>,
    accounts: Map<String, String>,
    payees: Map<String, String>,
    categories: Map<String, String>,
    categoryGroups: Map<String, ActivityCategoryGroup>,
    missing: MissingNames,
    counted: SearchCounting,
    offBudgetAccounts: Set<String> = emptySet(),
    categoryTransfers: Map<String, String> = emptyMap(),
    transferPayees: Set<String> = emptySet(),
): List<ActivitySearchRecord> =
    records.mapNotNull { record ->
        val amount = record.amountMinor ?: return@mapNotNull null
        val payee = record.payeeId?.let { payees[it] ?: missing.deletedPayee } ?: missing.payee
        val categoryId = record.categoryId?.let { categoryTransfers[it] ?: it }
        val category =
            if (record.isParent) {
                ""
            } else {
                transactionCategoryName(
                    categoryId,
                    record.accountId,
                    categories,
                    offBudgetAccounts,
                    missing.deletedCategory,
                )
            }
        val group = categoryId?.let(categoryGroups::get)
        ActivitySearchRecord(
            payee = payee,
            payeeId = record.payeeId,
            account = record.accountId?.let { accounts[it] ?: missing.deletedAccount } ?: missing.account,
            accountId = record.accountId,
            category = category,
            categoryId = categoryId,
            notes = record.notes.orEmpty(),
            dateIso = record.recordDate.orEmpty(),
            amountMinorUnits = amount,
            cleared = record.cleared,
            reconciled = record.reconciled,
            approved = record.approved,
            matched = record.matched,
            transfer = record.transfer == true || (!record.isParent && record.payeeId in transferPayees),
            recordId = record.recordId,
            categoryGroupId = group?.groupId,
            categoryGroup = group?.groupName.orEmpty(),
            needsCategory = record.recordId in counted.needsCategory,
            flowKind = counted.kinds[record.recordId],
            splitPartIds = record.splitPartIds(),
        )
    }

/** How counting sees each row: whether it still needs a category, and how it counts as income or spending. */
internal class SearchCounting(
    val needsCategory: Set<String>,
    val kinds: Map<String, FlowKind>,
)

/** [records] as counting sees them: Actual's rule for what needs a category, and [options] for what counts as income or spending. */
internal fun searchCounting(
    records: List<SearchableBudgetTransaction>,
    recordSet: CountingRecordSet,
    options: CountingOptions,
): SearchCounting {
    val book = countingBook(records, recordSet.sources(), emptyMap(), emptyMap())
    return SearchCounting(
        book.transactions.filter { Counting.needsCategory(book, it) }.mapTo(HashSet()) { it.id },
        book.flowKinds(options),
    )
}

internal fun ActivitySearchRecord.toTransactionItem(
    displaySettings: BudgetDisplaySettings?,
    merchantIconMatcher: MerchantIconMatcherPack?,
    todayIso: String = platformTodayIsoDate(),
    dateLabels: TransactionDateLabels = ENGLISH_TRANSACTION_DATE_LABELS,
): TransactionItem =
    TransactionItem(
        payee = payee,
        category = if (splitPartIds == null) category else SPLIT_CATEGORY,
        dateLabel = formatTransactionListDate(dateIso, todayIso, dateLabels),
        amountMinorUnits = amountMinorUnits,
        icon = payee.take(1).uppercase(),
        categoryIcon = financeIcon(category),
        merchantIcon = merchantIconMatcher?.iconFor(payee),
        account = account,
        accountId = accountId,
        recordId = recordId,
        notes = notes,
        displaySettings = displaySettings,
        dateIso = dateIso,
        payeeId = payeeId,
        categoryId = categoryId,
        cleared = cleared,
        reconciled = reconciled,
        approved = approved,
        matched = matched,
        isTransfer = transfer,
        isSplitParent = splitPartIds != null,
        takesCategory = !transfer || needsCategory,
    )

internal data class SavedActivitySearch(
    val budgetId: String,
    val name: String,
    val query: String,
    val filters: List<ActivitySearchFilter>,
)

/** The search for the planning store, with each filter's label in the language it was saved in. */
internal suspend fun SavedActivitySearch.toSavedSearch(id: String): SavedSearch =
    SavedSearch(
        id,
        name.take(MAX_SAVED_SEARCH_NAME_LENGTH),
        query.take(MAX_SAVED_SEARCH_QUERY_LENGTH),
        filters.take(MAX_SAVED_SEARCH_FILTERS).map { SavedSearchFilter(it.field.name, it.value, it.label.load(maskNames = false)) },
    )

/** The search's filters, skipping any whose field this version of Tandem doesn't know. */
internal fun SavedSearch.activityFilters(): List<ActivitySearchFilter> =
    filters.mapNotNull { filter ->
        ActivitySearchField.entries.firstOrNull { it.name == filter.field }?.let {
            ActivitySearchFilter(
                it,
                filter.value,
                if (it in NAME_FIELDS) named(filter.label) else filter.label.asUiText(),
            )
        }
    }

/** What the saved search looks for, under its name: its text unless the name already says it, and how many filters it has. */
internal fun SavedSearch.summary(): List<UiText> {
    val text = query.trim()
    if (text.isEmpty() && filters.isEmpty()) return listOf(uiText(Res.string.activity_search_all_transactions))
    return listOfNotNull(
        text.takeIf { it.isNotEmpty() && !it.equals(name.trim(), ignoreCase = true) }?.let { "“$it”".asUiText() },
        filters.size.takeIf { it > 0 }?.let { pluralUiText(Res.plurals.activity_saved_search_filters, it, it) },
    )
}

@OptIn(ExperimentalUuidApi::class)
internal fun newSavedSearchId(): String = Uuid.random().toString()

private val NAME_FIELDS =
    setOf(
        ActivitySearchField.TAG,
        ActivitySearchField.TAG_SET,
        ActivitySearchField.ACCOUNT,
        ActivitySearchField.CATEGORY,
        ActivitySearchField.CATEGORY_GROUP,
        ActivitySearchField.CATEGORY_IN,
        ActivitySearchField.CATEGORY_GROUP_IN,
        ActivitySearchField.PAYEE_IN,
        ActivitySearchField.ACCOUNT_IN,
        ActivitySearchField.RECORD_IN,
        ActivitySearchField.CATEGORY_NOT_IN,
        ActivitySearchField.ACCOUNT_NOT_IN,
    )

private const val MAX_SAVED_SEARCH_QUERY_LENGTH = 300

private const val MAX_SAVED_SEARCH_FILTERS = 20
