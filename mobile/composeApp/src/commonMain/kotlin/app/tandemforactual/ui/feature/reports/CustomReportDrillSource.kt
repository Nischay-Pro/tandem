package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportBalance
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportSpecialRow
import app.tandemforactual.ui.core.ACTIVITY_SEARCH_VALUE_SEPARATOR
import app.tandemforactual.ui.core.TAG_SET_EXCLUDED
import app.tandemforactual.ui.core.TAG_SET_SEPARATOR
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_account_is
import app.tandemforactual.ui.generated.resources.activity_search_account_is_not
import app.tandemforactual.ui.generated.resources.activity_search_any_of
import app.tandemforactual.ui.generated.resources.activity_search_category
import app.tandemforactual.ui.generated.resources.activity_search_category_group
import app.tandemforactual.ui.generated.resources.activity_search_category_is_not
import app.tandemforactual.ui.generated.resources.activity_search_date_between
import app.tandemforactual.ui.generated.resources.activity_search_income_at_least
import app.tandemforactual.ui.generated.resources.activity_search_payee_is
import app.tandemforactual.ui.generated.resources.activity_search_spending_at_least
import app.tandemforactual.ui.generated.resources.activity_search_tag_set
import app.tandemforactual.ui.generated.resources.transactions_type_transfer
import org.jetbrains.compose.resources.StringResource

/** A custom report's graph as its slices drill down: the [report], the [result] it drew and the [names] it used. */
internal class CustomReportDrillSource(
    val report: CustomReport,
    val result: CustomReportResult,
    val names: ReportNames,
)

/**
 * The Activity filters for [drill] named [name], as Actual's showActivity builds them: the report's own account,
 * category and payee filters, always all of them together, the slice, the report's or the interval's dates, payments
 * or deposits alone by the balance type, written with [zero] as the amount, and the hidden categories and off-budget
 * accounts the report leaves out.
 */
internal fun customReportActivityFilters(
    source: CustomReportDrillSource,
    drill: ReportDrill,
    name: String,
    zero: String,
    named: Boolean = true,
): List<ActivitySearchFilter> {
    val report = source.report
    val result = source.result
    val names = source.names

    fun nameFor(grouping: ReportGrouping): (String) -> String = { names.group(grouping, it) }
    val anyOf = Res.string.activity_search_any_of
    val notCategory = Res.string.activity_search_category_is_not
    val notAccount = Res.string.activity_search_account_is_not
    return listOfNotNull(
        idsFilter(
            ActivitySearchField.ACCOUNT_IN,
            report.accountIds,
            Res.string.activity_search_account_is to anyOf,
            nameFor(ReportGrouping.ACCOUNT),
        ),
        idsFilter(
            ActivitySearchField.CATEGORY_IN,
            report.categoryIds,
            Res.string.activity_search_category to anyOf,
            nameFor(ReportGrouping.CATEGORY),
        ),
        idsFilter(
            ActivitySearchField.PAYEE_IN,
            report.payeeIds,
            Res.string.activity_search_payee_is to anyOf,
            nameFor(ReportGrouping.PAYEE),
        ),
        sliceFilter(drill, name, named, result.tagScope),
        dateFilter(
            drill.key?.takeIf { drill.grouping == ReportGrouping.INTERVAL }?.let(result.intervalDays::get) ?: (result.from to result.to),
        ),
        signFilter(report.balanceType, zero),
        idsFilter(
            ActivitySearchField.CATEGORY_NOT_IN,
            result.hidden.categoryIds,
            notCategory to notCategory,
            nameFor(ReportGrouping.CATEGORY),
        ),
        idsFilter(ActivitySearchField.ACCOUNT_NOT_IN, result.hidden.accountIds, notAccount to notAccount, nameFor(ReportGrouping.ACCOUNT)),
    )
}

/**
 * The slice's own filter: its record, "transfer is true" for Actual's Transfers row, or by tag exactly its set of the
 * report's tags. Actual's Uncategorized and Off budget rows, their group and an interval have no record, so they add
 * none.
 */
private fun sliceFilter(
    drill: ReportDrill,
    name: String,
    named: Boolean,
    tagScope: List<String>,
): ActivitySearchFilter? {
    if (drill.special == ReportSpecialRow.TRANSFERS) {
        return ActivitySearchFilter(ActivitySearchField.TRANSFER, "", uiText(Res.string.transactions_type_transfer))
    }
    if (drill.grouping == ReportGrouping.TAG) {
        val others = tagScope.filterNot(drill.tags::contains)
        return ActivitySearchFilter(
            ActivitySearchField.TAG_SET,
            drill.tags.joinToString(TAG_SET_SEPARATOR) + TAG_SET_EXCLUDED + others.joinToString(TAG_SET_SEPARATOR),
            uiText(Res.string.activity_search_tag_set, if (named) named(name) else name.asUiText()),
        )
    }
    val key = drill.key ?: return null
    val (field, label) =
        when (drill.grouping) {
            ReportGrouping.CATEGORY -> {
                ActivitySearchField.CATEGORY_IN to Res.string.activity_search_category
            }

            ReportGrouping.GROUP, ReportGrouping.CATEGORY_GROUP -> {
                ActivitySearchField.CATEGORY_GROUP_IN to
                    Res.string.activity_search_category_group
            }

            ReportGrouping.PAYEE -> {
                ActivitySearchField.PAYEE_IN to Res.string.activity_search_payee_is
            }

            ReportGrouping.ACCOUNT -> {
                ActivitySearchField.ACCOUNT_IN to Res.string.activity_search_account_is
            }

            ReportGrouping.TAG, ReportGrouping.INTERVAL -> {
                return null
            }
        }
    return ActivitySearchFilter(field, key, uiText(label, named(name)))
}

/** The days a slice opens on: the report's, or by interval the interval's own. */
private fun dateFilter(days: Pair<String, String>): ActivitySearchFilter =
    ActivitySearchFilter(
        ActivitySearchField.DATE_RANGE,
        "${days.first}..${days.second}",
        uiText(Res.string.activity_search_date_between, formatLiveDate(days.first), formatLiveDate(days.second)),
    )

/** Actual keeps a payment report's money out and a deposit report's money in, and leaves net figures unsigned. */
private fun signFilter(
    balance: ReportBalance,
    zero: String,
): ActivitySearchFilter? =
    when (balance) {
        ReportBalance.PAYMENT -> {
            ActivitySearchFilter(
                ActivitySearchField.OUTFLOW_AT_LEAST,
                "0",
                uiText(Res.string.activity_search_spending_at_least, zero),
            )
        }

        ReportBalance.DEPOSIT -> {
            ActivitySearchFilter(
                ActivitySearchField.INFLOW_AT_LEAST,
                "0",
                uiText(Res.string.activity_search_income_at_least, zero),
            )
        }

        ReportBalance.NET, ReportBalance.NET_PAYMENT, ReportBalance.NET_DEPOSIT, ReportBalance.BUDGETED -> {
            null
        }
    }

/** A filter on [ids], labelled by [labels] for one id and for several, naming each with [nameOf]; none without ids. */
private fun idsFilter(
    field: ActivitySearchField,
    ids: List<String>,
    labels: Pair<StringResource, StringResource>,
    nameOf: (String) -> String,
): ActivitySearchFilter? =
    ids.takeIf { it.isNotEmpty() }?.let {
        ActivitySearchFilter(
            field,
            ids.joinToString(ACTIVITY_SEARCH_VALUE_SEPARATOR),
            uiText(if (ids.size == 1) labels.first else labels.second, ids.joinToString(transform = nameOf).let(::named)),
        )
    }
