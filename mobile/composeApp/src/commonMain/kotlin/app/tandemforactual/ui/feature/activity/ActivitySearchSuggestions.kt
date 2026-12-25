package app.tandemforactual.ui.feature.activity

import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.containsText
import app.tandemforactual.data.actual.matches
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchDateQuery
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.hasExplicitActivitySearchDatePrefix
import app.tandemforactual.ui.core.search.isActivitySearchMonthId
import app.tandemforactual.ui.core.search.parseActivitySearchAmount
import app.tandemforactual.ui.core.search.parseActivitySearchDatePrefixes
import app.tandemforactual.ui.core.search.parseActivitySearchDateQuery
import app.tandemforactual.ui.core.search.searchDateMonthId
import app.tandemforactual.ui.core.search.stripActivitySearchDatePrefix
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_action_matched
import app.tandemforactual.ui.generated.resources.activity_search_account_is
import app.tandemforactual.ui.generated.resources.activity_search_anything_contains
import app.tandemforactual.ui.generated.resources.activity_search_approved
import app.tandemforactual.ui.generated.resources.activity_search_category_group_is
import app.tandemforactual.ui.generated.resources.activity_search_category_is
import app.tandemforactual.ui.generated.resources.activity_search_date_is
import app.tandemforactual.ui.generated.resources.activity_search_has_receipt
import app.tandemforactual.ui.generated.resources.activity_search_income_at_least
import app.tandemforactual.ui.generated.resources.activity_search_income_at_most
import app.tandemforactual.ui.generated.resources.activity_search_income_is
import app.tandemforactual.ui.generated.resources.activity_search_no_receipt
import app.tandemforactual.ui.generated.resources.activity_search_notes_contain
import app.tandemforactual.ui.generated.resources.activity_search_payee_contains
import app.tandemforactual.ui.generated.resources.activity_search_payee_is
import app.tandemforactual.ui.generated.resources.activity_search_spending_at_least
import app.tandemforactual.ui.generated.resources.activity_search_spending_at_most
import app.tandemforactual.ui.generated.resources.activity_search_spending_is
import app.tandemforactual.ui.generated.resources.activity_search_tag
import app.tandemforactual.ui.generated.resources.activity_search_unapproved
import app.tandemforactual.ui.generated.resources.activity_search_unmatched
import app.tandemforactual.ui.generated.resources.activity_search_unreconciled
import app.tandemforactual.ui.generated.resources.sync_value_cleared
import app.tandemforactual.ui.generated.resources.sync_value_reconciled
import app.tandemforactual.ui.generated.resources.sync_value_uncleared
import app.tandemforactual.ui.generated.resources.transactions_type_transfer

internal fun activitySearchSuggestions(
    query: String,
    records: List<ActivitySearchRecord>,
    currencyCode: String? = null,
    numberFormat: String? = null,
    formatAmount: (Long) -> String = { formatCurrency(it) },
): List<ActivitySearchFilter> {
    val value = query.trim()
    if (value.isEmpty()) return emptyList()
    if (value.startsWith("tag:", ignoreCase = true) || (value.startsWith("#") && !value.startsWith("##"))) {
        return tagSuggestions(value, records)
    }
    val explicitDatePrefix = hasExplicitActivitySearchDatePrefix(value)
    val dateQuery = parseActivitySearchDateQuery(value)
    val rawDateLabel = stripActivitySearchDatePrefix(value)
    val bareMonthQuery = dateQuery?.monthOfYear != null && !explicitDatePrefix
    val dateLabel = rawDateLabel
    if (explicitDatePrefix && dateQuery == null && dateLabel.isBlank()) return emptyList()

    val suggestions = ActivitySearchSuggestionList()
    if (dateQuery != null && !bareMonthQuery) {
        suggestions.addDateQuery(dateQuery)
        return suggestions.items
    }
    if (!explicitDatePrefix) {
        suggestions.add(ActivitySearchField.ANY_CONTAINS, value, uiText(Res.string.activity_search_anything_contains, value))
        suggestions.add(ActivitySearchField.PAYEE_CONTAINS, value, uiText(Res.string.activity_search_payee_contains, value))
        suggestions.add(ActivitySearchField.NOTES_CONTAIN, value, uiText(Res.string.activity_search_notes_contain, value))
    }
    suggestions.addRecordMatches(records, dateLabel)
    suggestions.addDateMatches(records, dateLabel)
    if (!explicitDatePrefix) suggestions.addAmounts(value, currencyCode, numberFormat, formatAmount)
    if (explicitDatePrefix) return suggestions.items
    suggestions.addStatus(value, records)
    return suggestions.items
}

private class ActivitySearchSuggestionList {
    val items = mutableListOf<ActivitySearchFilter>()

    fun add(
        field: ActivitySearchField,
        filterValue: String,
        label: UiText,
    ) {
        if (items.none { it.field == field && it.value == filterValue }) {
            items += ActivitySearchFilter(field, filterValue, label)
        }
    }
}

private fun tagSuggestions(
    value: String,
    records: List<ActivitySearchRecord>,
): List<ActivitySearchFilter> {
    val requestedTag = value.substringAfter(':').removePrefix("#")
    if (requestedTag.isBlank()) return emptyList()
    return ActualPickerSearch.TAGS
        .matches(records.flatMap { it.tagNames }.distinct(), requestedTag, { it })
        .take(MAX_TAG_SUGGESTIONS)
        .map { ActivitySearchFilter(ActivitySearchField.TAG, it, uiText(Res.string.activity_search_tag, named(it))) }
}

private fun ActivitySearchSuggestionList.addDateQuery(dateQuery: ActivitySearchDateQuery) {
    when {
        dateQuery.monthOfYear != null -> {
            add(ActivitySearchField.DATE_MONTH_OF_YEAR, dateQuery.monthOfYear.toString(), dateQuery.label)
        }

        dateQuery.monthDay != null -> {
            add(ActivitySearchField.DATE_MONTH_DAY, dateQuery.monthDay, dateQuery.label)
        }

        dateQuery.startInclusive == dateQuery.endInclusive && dateQuery.startInclusive != null -> {
            add(ActivitySearchField.DATE_ON, dateQuery.startInclusive, dateQuery.label)
        }

        dateQuery.startInclusive != null && dateQuery.endInclusive != null -> {
            searchDateMonthId(dateQuery)?.let { monthId ->
                add(ActivitySearchField.DATE_MONTH, monthId, dateQuery.label)
            } ?: add(
                ActivitySearchField.DATE_RANGE,
                "${dateQuery.startInclusive}..${dateQuery.endInclusive}",
                dateQuery.label,
            )
        }
    }
}

/** Accounts, categories, groups, payees and tags named like [dateLabel], each matched and ordered as Actual's picker for it. */
private fun ActivitySearchSuggestionList.addRecordMatches(
    records: List<ActivitySearchRecord>,
    dateLabel: String,
) {
    ActualPickerSearch.NAMES
        .matches(records.map { it.account to it.accountId }.distinct(), dateLabel, { it.first })
        .take(MAX_ACCOUNT_MATCHES)
        .forEach { (name, id) -> add(ActivitySearchField.ACCOUNT, id ?: name, uiText(Res.string.activity_search_account_is, named(name))) }
    ActualPickerSearch.CATEGORIES
        .matches(records.distinctBy { it.category to it.categoryId }, dateLabel, { it.category }) { it.categoryGroup.ifEmpty { null } }
        .take(MAX_CATEGORY_MATCHES)
        .forEach {
            add(
                ActivitySearchField.CATEGORY,
                it.categoryId ?: it.category,
                uiText(Res.string.activity_search_category_is, named(it.category)),
            )
        }
    val groups = records.filter { it.categoryGroup.isNotEmpty() }.map { it.categoryGroup to it.categoryGroupId }.distinct()
    ActualPickerSearch.NAMES
        .matches(groups, dateLabel, { it.first })
        .take(MAX_CATEGORY_GROUP_MATCHES)
        .forEach { (name, id) ->
            add(ActivitySearchField.CATEGORY_GROUP, id ?: name, uiText(Res.string.activity_search_category_group_is, named(name)))
        }
    ActualPickerSearch.PAYEES
        .matches(records.map { it.payee to it.payeeId }.distinct(), dateLabel, { it.first })
        .take(MAX_PAYEE_MATCHES)
        .forEach { (name, id) ->
            add(ActivitySearchField.PAYEE_CONTAINS, id ?: name, uiText(Res.string.activity_search_payee_is, named(name)))
        }
    ActualPickerSearch.TAGS
        .matches(records.flatMap { it.tagNames }.distinct(), dateLabel, { it })
        .take(MAX_TAG_MATCHES)
        .forEach { tag -> add(ActivitySearchField.TAG, tag, uiText(Res.string.activity_search_tag, named(tag))) }
}

private fun ActivitySearchSuggestionList.addDateMatches(
    records: List<ActivitySearchRecord>,
    dateLabel: String,
) {
    val month = dateLabel.takeIf(::isActivitySearchMonthId)
    val date = dateLabel.takeIf { it.matches(Regex("""\d{4}-\d{2}-\d{2}""")) }
    if (month != null) add(ActivitySearchField.DATE_MONTH, month, uiText(Res.string.activity_search_date_is, month))
    if (date != null) add(ActivitySearchField.DATE_ON, date, uiText(Res.string.activity_search_date_is, date))
    parseActivitySearchDatePrefixes(dateLabel)
        .filterNot { it == date }
        .forEach { datePrefix ->
            add(ActivitySearchField.DATE_ON, datePrefix, uiText(Res.string.activity_search_date_is, datePrefix))
        }
    if (month == null && date == null) {
        val needle = normalisedText(dateLabel)
        records
            .asSequence()
            .map { monthIdOf(it.dateIso) }
            .distinct()
            .filter { monthId ->
                val parts = monthId.split('-')
                val year = parts.getOrNull(0)?.toIntOrNull()
                val monthNumber = parts.getOrNull(1)?.toIntOrNull()
                year != null && monthNumber != null && formatMonth(year, monthNumber).containsText(needle)
            }.take(MAX_MONTH_NAME_MATCHES)
            .forEach { monthId ->
                val (year, monthNumber) = monthId.split('-').map(String::toInt)
                add(ActivitySearchField.DATE_MONTH, monthId, uiText(Res.string.activity_search_date_is, formatMonth(year, monthNumber)))
            }
    }
}

private fun ActivitySearchSuggestionList.addAmounts(
    value: String,
    currencyCode: String?,
    numberFormat: String?,
    formatAmount: (Long) -> String,
) {
    parseActivitySearchAmount(value, currencyCode, numberFormat)?.let { amount ->
        val amountText = formatAmount(amount)
        add(ActivitySearchField.OUTFLOW_IS, amount.toString(), uiText(Res.string.activity_search_spending_is, amountText))
        add(ActivitySearchField.OUTFLOW_AT_LEAST, amount.toString(), uiText(Res.string.activity_search_spending_at_least, amountText))
        add(ActivitySearchField.OUTFLOW_AT_MOST, amount.toString(), uiText(Res.string.activity_search_spending_at_most, amountText))
        add(ActivitySearchField.INFLOW_IS, amount.toString(), uiText(Res.string.activity_search_income_is, amountText))
        add(ActivitySearchField.INFLOW_AT_LEAST, amount.toString(), uiText(Res.string.activity_search_income_at_least, amountText))
        add(ActivitySearchField.INFLOW_AT_MOST, amount.toString(), uiText(Res.string.activity_search_income_at_most, amountText))
    }
}

private fun ActivitySearchSuggestionList.addStatus(
    value: String,
    records: List<ActivitySearchRecord>,
) {
    val hasCleared = records.any { it.cleared != null }
    val hasReconciled = records.any { it.reconciled != null }
    val status =
        when (value.lowercase()) {
            "cleared" -> (ActivitySearchField.CLEARED to Res.string.sync_value_cleared).takeIf { hasCleared }
            "uncleared" -> (ActivitySearchField.UNCLEARED to Res.string.sync_value_uncleared).takeIf { hasCleared }
            "reconciled" -> (ActivitySearchField.RECONCILED to Res.string.sync_value_reconciled).takeIf { hasReconciled }
            "unreconciled" -> (ActivitySearchField.UNRECONCILED to Res.string.activity_search_unreconciled).takeIf { hasReconciled }
            "approved" -> ActivitySearchField.APPROVED to Res.string.activity_search_approved
            "unapproved" -> ActivitySearchField.UNAPPROVED to Res.string.activity_search_unapproved
            "matched" -> ActivitySearchField.MATCHED to Res.string.accounts_import_action_matched
            "unmatched" -> ActivitySearchField.UNMATCHED to Res.string.activity_search_unmatched
            "transfer", "transfers" -> ActivitySearchField.TRANSFER to Res.string.transactions_type_transfer
            "receipt", "receipts", "has receipt" -> ActivitySearchField.HAS_RECEIPT to Res.string.activity_search_has_receipt
            "no receipt" -> ActivitySearchField.NO_RECEIPT to Res.string.activity_search_no_receipt
            else -> null
        }
    status?.let { (field, label) -> add(field, "", uiText(label)) }
}

private const val MAX_TAG_SUGGESTIONS = 8

private const val MAX_ACCOUNT_MATCHES = 3

private const val MAX_CATEGORY_MATCHES = 4

private const val MAX_CATEGORY_GROUP_MATCHES = 2

private const val MAX_PAYEE_MATCHES = 3

private const val MAX_TAG_MATCHES = 4

private const val MAX_MONTH_NAME_MATCHES = 3
