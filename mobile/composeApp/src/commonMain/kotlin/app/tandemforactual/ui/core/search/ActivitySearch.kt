package app.tandemforactual.ui.core.search

import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.ui.core.ACTIVITY_SEARCH_VALUE_SEPARATOR
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_sort_highest_amount
import app.tandemforactual.ui.generated.resources.activity_sort_lowest_amount
import app.tandemforactual.ui.generated.resources.activity_sort_newest_first
import app.tandemforactual.ui.generated.resources.activity_sort_oldest_first
import app.tandemforactual.ui.generated.resources.activity_sort_payee_a_to_z
import org.jetbrains.compose.resources.StringResource

internal enum class ActivitySearchField {
    ANY_CONTAINS,
    PAYEE_CONTAINS,
    NOTES_CONTAIN,
    TAG,
    TAG_SET,
    ACCOUNT,
    CATEGORY,
    CATEGORY_GROUP,
    CATEGORY_IN,
    CATEGORY_GROUP_IN,
    PAYEE_IN,
    ACCOUNT_IN,
    CATEGORY_NOT_IN,
    ACCOUNT_NOT_IN,
    INCOME,
    SPENDING,
    DATE_MONTH,
    DATE_ON,
    DATE_RANGE,
    DATE_MONTH_OF_YEAR,
    DATE_MONTH_DAY,
    CLEARED,
    UNCLEARED,
    RECONCILED,
    UNRECONCILED,
    APPROVED,
    UNAPPROVED,
    MATCHED,
    UNMATCHED,
    TRANSFER,
    OUTFLOW_IS,
    OUTFLOW_AT_LEAST,
    OUTFLOW_AT_MOST,
    INFLOW_IS,
    INFLOW_AT_LEAST,
    INFLOW_AT_MOST,
    HAS_RECEIPT,
    NO_RECEIPT,
}

/** How Activity orders transactions; only date orders group rows under date headers, others show each row's date. */
internal enum class ActivitySortOrder(
    val label: StringResource,
    val groupsByDate: Boolean,
) {
    NEWEST_FIRST(Res.string.activity_sort_newest_first, groupsByDate = true),
    OLDEST_FIRST(Res.string.activity_sort_oldest_first, groupsByDate = true),
    AMOUNT_HIGH_TO_LOW(Res.string.activity_sort_highest_amount, groupsByDate = false),
    AMOUNT_LOW_TO_HIGH(Res.string.activity_sort_lowest_amount, groupsByDate = false),
    PAYEE_A_TO_Z(Res.string.activity_sort_payee_a_to_z, groupsByDate = false),
}

private val activitySearchMonthIdPattern = Regex("\\d{4}-\\d{2}")

internal fun isActivitySearchMonthId(value: String): Boolean {
    if (!activitySearchMonthIdPattern.matches(value)) return false
    val month = value.takeLast(2).toIntOrNull() ?: return false
    return month in 1..MONTHS_PER_YEAR
}

private val SET_FIELDS =
    setOf(
        ActivitySearchField.CATEGORY_IN,
        ActivitySearchField.CATEGORY_GROUP_IN,
        ActivitySearchField.PAYEE_IN,
        ActivitySearchField.ACCOUNT_IN,
        ActivitySearchField.CATEGORY_NOT_IN,
        ActivitySearchField.ACCOUNT_NOT_IN,
    )

internal data class ActivitySearchFilter(
    val field: ActivitySearchField,
    val value: String,
    val label: UiText,
)

internal data class ActivitySearchRecord(
    val payee: String,
    val payeeId: String?,
    val account: String,
    val accountId: String?,
    val category: String,
    val categoryId: String?,
    val notes: String,
    val dateIso: String,
    val amountMinorUnits: Long,
    val cleared: Boolean? = null,
    val reconciled: Boolean? = null,
    val approved: Boolean? = null,
    val matched: Boolean? = null,
    val transfer: Boolean = false,
    val recordId: String? = null,
    val hasReceipt: Boolean = false,
    val categoryGroupId: String? = null,
    val categoryGroup: String = "",
    val needsCategory: Boolean = false,
    val flowKind: FlowKind? = null,
) {
    val tagNames: List<String> = parseActivitySearchTags(notes)

    /** Whether the row is in the category with [value] as its id or name; only rows needing one are Uncategorized. */
    fun inCategory(value: String): Boolean =
        categoryId == value || ((categoryId != null || needsCategory) && category.equals(value, ignoreCase = true))

    val normalizedSearchText: String =
        buildString {
            append(payee.lowercase())
            append('\u0000')
            append(account.lowercase())
            append('\u0000')
            append(category.lowercase())
            append('\u0000')
            append(notes.lowercase())
            append('\u0000')
            append(dateIso.lowercase())
        }
}

/** The records with whether each has a receipt photo, by [receiptKeys]; unchanged records are kept as they are. */
internal fun List<ActivitySearchRecord>.withReceipts(receiptKeys: Set<String>): List<ActivitySearchRecord> =
    map { record ->
        val hasReceipt = record.recordId?.let { it in receiptKeys } == true
        if (record.hasReceipt == hasReceipt) record else record.copy(hasReceipt = hasReceipt)
    }

internal data class PreparedActivitySearchFilter(
    val filter: ActivitySearchFilter,
    val expectedAmount: Long?,
    val textAmount: Long?,
    val textDatePrefixes: List<String>,
    val values: Set<String>,
)

internal data class PreparedActivitySearch(
    val normalizedQuery: String,
    val queryTag: String?,
    val queryAmount: Long?,
    val queryDatePrefixes: List<String>,
    val queryDate: ActivitySearchDateQuery?,
    val hasExplicitDatePrefix: Boolean,
    val filters: List<PreparedActivitySearchFilter>,
)

internal fun prepareActivitySearch(
    query: String,
    filters: List<ActivitySearchFilter>,
    currencyCode: String? = null,
    numberFormat: String? = null,
): PreparedActivitySearch =
    PreparedActivitySearch(
        normalizedQuery =
            if (hasExplicitActivitySearchDatePrefix(query) || parseExplicitActivitySearchTag(query) != null) {
                ""
            } else {
                query.trim().lowercase()
            },
        queryTag = parseExplicitActivitySearchTag(query),
        queryAmount = parseActivitySearchAmount(query, currencyCode, numberFormat),
        queryDatePrefixes = parseActivitySearchDatePrefixes(query),
        queryDate = parseActivitySearchDateQuery(query),
        hasExplicitDatePrefix = hasExplicitActivitySearchDatePrefix(query),
        filters =
            filters.map { filter ->
                PreparedActivitySearchFilter(
                    filter = filter,
                    expectedAmount = filter.value.toLongOrNull(),
                    textAmount =
                        if (filter.field == ActivitySearchField.ANY_CONTAINS) {
                            parseActivitySearchAmount(filter.value, currencyCode, numberFormat)
                        } else {
                            null
                        },
                    textDatePrefixes =
                        if (filter.field == ActivitySearchField.ANY_CONTAINS) {
                            parseActivitySearchDatePrefixes(filter.value)
                        } else {
                            emptyList()
                        },
                    values = if (filter.field in SET_FIELDS) filter.value.split(ACTIVITY_SEARCH_VALUE_SEPARATOR).toSet() else emptySet(),
                )
            },
    )

private fun parseExplicitActivitySearchTag(query: String): String? {
    val normalized = query.trim()
    if (!normalized.startsWith("tag:", ignoreCase = true)) return null
    return normalized.substringAfter(':').removePrefix("#").takeIf { it.isNotBlank() }
}

internal fun parseActivitySearchTags(notes: String): List<String> {
    val tags = linkedSetOf<String>()
    var index = 0
    while (index < notes.length) {
        if (notes[index] != '#' || (index > 0 && notes[index - 1] == '#')) {
            index++
            continue
        }
        val start = index + 1
        var end = start
        while (end < notes.length && notes[end] != '#' && !notes[end].isWhitespace()) end++
        if (end > start) tags += notes.substring(start, end)
        index = end.coerceAtLeast(index + 1)
    }
    return tags.toList()
}
