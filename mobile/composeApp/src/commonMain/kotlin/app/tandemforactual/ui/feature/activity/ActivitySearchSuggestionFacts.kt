package app.tandemforactual.ui.feature.activity

import app.tandemforactual.data.store.ActivitySearchFacts
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.search.ActivitySearchNames
import app.tandemforactual.ui.core.search.ActivitySearchRecord

/** A category as a row shows it, with the group it sits in. */
internal data class SearchCategoryFact(
    val category: String,
    val categoryId: String?,
    val group: String,
    val groupId: String?,
)

/**
 * What the suggestions and quick filters read of the transactions, each name once and in the order the list first shows
 * it. It is the whole of what they take from the records, so it can come from the records or from the database.
 */
internal data class SearchSuggestionFacts(
    val accounts: List<Pair<String, String?>> = emptyList(),
    val categories: List<SearchCategoryFact> = emptyList(),
    val payees: List<Pair<String, String?>> = emptyList(),
    val tags: List<String> = emptyList(),
    val months: List<String> = emptyList(),
    val hasCleared: Boolean = false,
    val hasReconciled: Boolean = false,
    val hasApproved: Boolean = false,
    val hasMatched: Boolean = false,
    val hasTransfer: Boolean = false,
    val hasReceipt: Boolean = false,
) {
    val groups: List<Pair<String, String?>>
        get() = categories.filter { it.group.isNotEmpty() }.map { it.group to it.groupId }.distinct()
}

internal fun List<ActivitySearchRecord>.toSuggestionFacts(): SearchSuggestionFacts =
    SearchSuggestionFacts(
        accounts = map { it.account to it.accountId }.distinct(),
        categories =
            distinctBy { it.category to it.categoryId }
                .map { SearchCategoryFact(it.category, it.categoryId, it.categoryGroup, it.categoryGroupId) },
        payees = map { it.payee to it.payeeId }.distinct(),
        tags = flatMap { it.tagNames }.distinct(),
        months = map { monthIdOf(it.dateIso) }.distinct(),
        hasCleared = any { it.cleared != null },
        hasReconciled = any { it.reconciled != null },
        hasApproved = any { it.approved != null },
        hasMatched = any { it.matched != null },
        hasTransfer = any { it.transfer },
        hasReceipt = any { it.hasReceipt },
    )

/** The facts the database read, named as the rows show them. */
internal fun ActivitySearchFacts.toSuggestionFacts(names: ActivitySearchNames): SearchSuggestionFacts {
    val fallbacks = names.fallbacks
    val categories =
        categoryUses
            .map { use ->
                val id = use.categoryId?.let { names.categoryRemap[it] ?: it }
                val label =
                    when {
                        use.isParent -> ""
                        id != null -> names.categories[id] ?: fallbacks.deletedCategory
                        use.offBudget -> ""
                        else -> fallbacks.uncategorized
                    }
                val group = id?.let(names.categoryGroups::get)
                SearchCategoryFact(label, id, group?.name.orEmpty(), group?.id)
            }.distinctBy { it.category to it.categoryId }
    return SearchSuggestionFacts(
        accounts =
            accountIds
                .map { id ->
                    (id?.let { names.accounts[it] ?: fallbacks.deletedAccount } ?: fallbacks.noAccount) to id
                }.distinct(),
        categories = categories,
        payees = payeeIds.map { id -> (id?.let { names.payees[it] ?: fallbacks.deletedPayee } ?: fallbacks.noPayee) to id }.distinct(),
        tags = tags.toList(),
        months = months.toList(),
        hasCleared = hasCleared,
        hasReconciled = hasReconciled,
        hasApproved = hasApproved,
        hasMatched = hasMatched,
        hasTransfer = hasTransfer,
        hasReceipt = hasReceipt,
    )
}
