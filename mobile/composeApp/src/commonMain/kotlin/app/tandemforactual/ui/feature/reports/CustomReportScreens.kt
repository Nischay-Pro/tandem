@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.ReportBalance
import app.tandemforactual.data.planning.ReportGraph
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportMode
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.data.planning.ReportSort
import app.tandemforactual.data.planning.ReportSpecialRow
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_categories
import app.tandemforactual.ui.generated.resources.menu_payees
import app.tandemforactual.ui.generated.resources.menu_tags
import app.tandemforactual.ui.generated.resources.module_accounts
import app.tandemforactual.ui.generated.resources.module_month_summary
import app.tandemforactual.ui.generated.resources.report_range_last_year
import app.tandemforactual.ui.generated.resources.report_range_year_to_date
import app.tandemforactual.ui.generated.resources.reports_balance_budgeted
import app.tandemforactual.ui.generated.resources.reports_balance_deposit
import app.tandemforactual.ui.generated.resources.reports_balance_net_deposit
import app.tandemforactual.ui.generated.resources.reports_balance_net_payment
import app.tandemforactual.ui.generated.resources.reports_balance_payment
import app.tandemforactual.ui.generated.resources.reports_by_account
import app.tandemforactual.ui.generated.resources.reports_by_category
import app.tandemforactual.ui.generated.resources.reports_by_category_group
import app.tandemforactual.ui.generated.resources.reports_by_group
import app.tandemforactual.ui.generated.resources.reports_by_interval
import app.tandemforactual.ui.generated.resources.reports_by_payee
import app.tandemforactual.ui.generated.resources.reports_by_tag
import app.tandemforactual.ui.generated.resources.reports_filter_accounts
import app.tandemforactual.ui.generated.resources.reports_filter_all_accounts
import app.tandemforactual.ui.generated.resources.reports_filter_all_categories
import app.tandemforactual.ui.generated.resources.reports_filter_all_payees
import app.tandemforactual.ui.generated.resources.reports_filter_all_tags
import app.tandemforactual.ui.generated.resources.reports_filter_categories
import app.tandemforactual.ui.generated.resources.reports_filter_payees
import app.tandemforactual.ui.generated.resources.reports_filter_tags
import app.tandemforactual.ui.generated.resources.reports_filters
import app.tandemforactual.ui.generated.resources.reports_flow_net
import app.tandemforactual.ui.generated.resources.reports_graph_area
import app.tandemforactual.ui.generated.resources.reports_graph_bar
import app.tandemforactual.ui.generated.resources.reports_graph_donut
import app.tandemforactual.ui.generated.resources.reports_graph_line
import app.tandemforactual.ui.generated.resources.reports_graph_stacked_bar
import app.tandemforactual.ui.generated.resources.reports_graph_table
import app.tandemforactual.ui.generated.resources.reports_grouping_account
import app.tandemforactual.ui.generated.resources.reports_grouping_category
import app.tandemforactual.ui.generated.resources.reports_grouping_category_group
import app.tandemforactual.ui.generated.resources.reports_grouping_group
import app.tandemforactual.ui.generated.resources.reports_grouping_interval
import app.tandemforactual.ui.generated.resources.reports_grouping_payee
import app.tandemforactual.ui.generated.resources.reports_grouping_tag
import app.tandemforactual.ui.generated.resources.reports_mode_time
import app.tandemforactual.ui.generated.resources.reports_mode_total
import app.tandemforactual.ui.generated.resources.reports_range_all_time
import app.tandemforactual.ui.generated.resources.reports_range_current_quarter
import app.tandemforactual.ui.generated.resources.reports_range_custom
import app.tandemforactual.ui.generated.resources.reports_range_last_12_months
import app.tandemforactual.ui.generated.resources.reports_range_last_30_days
import app.tandemforactual.ui.generated.resources.reports_range_last_3_months
import app.tandemforactual.ui.generated.resources.reports_range_last_6_months
import app.tandemforactual.ui.generated.resources.reports_range_last_month
import app.tandemforactual.ui.generated.resources.reports_range_last_week
import app.tandemforactual.ui.generated.resources.reports_range_previous_quarter
import app.tandemforactual.ui.generated.resources.reports_range_prior_year_to_date
import app.tandemforactual.ui.generated.resources.reports_range_this_week
import app.tandemforactual.ui.generated.resources.reports_sort_ascending
import app.tandemforactual.ui.generated.resources.reports_sort_budget
import app.tandemforactual.ui.generated.resources.reports_sort_descending
import app.tandemforactual.ui.generated.resources.reports_sort_name
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

internal val ReportRange.label: StringResource
    get() =
        when (this) {
            ReportRange.THIS_WEEK -> Res.string.reports_range_this_week
            ReportRange.LAST_WEEK -> Res.string.reports_range_last_week
            ReportRange.THIS_MONTH -> Res.string.module_month_summary
            ReportRange.LAST_MONTH -> Res.string.reports_range_last_month
            ReportRange.CURRENT_QUARTER -> Res.string.reports_range_current_quarter
            ReportRange.PREVIOUS_QUARTER -> Res.string.reports_range_previous_quarter
            ReportRange.LAST_30_DAYS -> Res.string.reports_range_last_30_days
            ReportRange.LAST_3_MONTHS -> Res.string.reports_range_last_3_months
            ReportRange.LAST_6_MONTHS -> Res.string.reports_range_last_6_months
            ReportRange.LAST_12_MONTHS -> Res.string.reports_range_last_12_months
            ReportRange.YEAR_TO_DATE -> Res.string.report_range_year_to_date
            ReportRange.LAST_YEAR -> Res.string.report_range_last_year
            ReportRange.PRIOR_YEAR_TO_DATE -> Res.string.reports_range_prior_year_to_date
            ReportRange.ALL_TIME -> Res.string.reports_range_all_time
            ReportRange.CUSTOM -> Res.string.reports_range_custom
        }

internal val ReportBalance.label: StringResource
    get() =
        when (this) {
            ReportBalance.PAYMENT -> Res.string.reports_balance_payment
            ReportBalance.DEPOSIT -> Res.string.reports_balance_deposit
            ReportBalance.NET -> Res.string.reports_flow_net
            ReportBalance.NET_PAYMENT -> Res.string.reports_balance_net_payment
            ReportBalance.NET_DEPOSIT -> Res.string.reports_balance_net_deposit
            ReportBalance.BUDGETED -> Res.string.reports_balance_budgeted
        }

internal val ReportGrouping.label: StringResource
    get() =
        when (this) {
            ReportGrouping.CATEGORY -> Res.string.reports_grouping_category
            ReportGrouping.GROUP -> Res.string.reports_grouping_group
            ReportGrouping.CATEGORY_GROUP -> Res.string.reports_grouping_category_group
            ReportGrouping.PAYEE -> Res.string.reports_grouping_payee
            ReportGrouping.ACCOUNT -> Res.string.reports_grouping_account
            ReportGrouping.TAG -> Res.string.reports_grouping_tag
            ReportGrouping.INTERVAL -> Res.string.reports_grouping_interval
        }

internal val ReportMode.label: StringResource
    get() =
        when (this) {
            ReportMode.TOTAL -> Res.string.reports_mode_total
            ReportMode.TIME -> Res.string.reports_mode_time
        }

internal val ReportGraph.label: StringResource
    get() =
        when (this) {
            ReportGraph.TABLE -> Res.string.reports_graph_table
            ReportGraph.BAR -> Res.string.reports_graph_bar
            ReportGraph.STACKED_BAR -> Res.string.reports_graph_stacked_bar
            ReportGraph.LINE -> Res.string.reports_graph_line
            ReportGraph.AREA -> Res.string.reports_graph_area
            ReportGraph.DONUT -> Res.string.reports_graph_donut
        }

internal val ReportSort.label: StringResource
    get() =
        when (this) {
            ReportSort.ASCENDING -> Res.string.reports_sort_ascending
            ReportSort.DESCENDING -> Res.string.reports_sort_descending
            ReportSort.NAME -> Res.string.reports_sort_name
            ReportSort.BUDGET -> Res.string.reports_sort_budget
        }

/** Whether the figures can be either sign, so a negative one is shown as money out. */
internal val ReportBalance.signed: Boolean
    get() = this == ReportBalance.NET

/** The grouping as it reads after "by", such as "Deposit by payee". */
internal val ReportGrouping.byLabel: StringResource
    get() =
        when (this) {
            ReportGrouping.CATEGORY -> Res.string.reports_by_category
            ReportGrouping.GROUP -> Res.string.reports_by_group
            ReportGrouping.CATEGORY_GROUP -> Res.string.reports_by_category_group
            ReportGrouping.PAYEE -> Res.string.reports_by_payee
            ReportGrouping.ACCOUNT -> Res.string.reports_by_account
            ReportGrouping.TAG -> Res.string.reports_by_tag
            ReportGrouping.INTERVAL -> Res.string.reports_by_interval
        }

/** A name such as "Deposit by payee" for a report that has none yet. */
internal fun CustomReport.defaultName(): UiText = uiText(grouping.byLabel, uiText(balanceType.label))

/** The parts of a saved report's one-line summary, joined with " · " where shown. */
internal fun CustomReport.summary(): List<UiText> {
    val filters = accountIds.size + categoryIds.size + payeeIds.size
    return listOfNotNull(
        defaultName(),
        if (range == ReportRange.CUSTOM) {
            dates(platformTodayIsoDate()).let { (from, to) -> "${formatLiveDate(from)} – ${formatLiveDate(to)}".asUiText() }
        } else {
            uiText(range.label)
        },
        interval.takeIf { mode == ReportMode.TIME }?.let { uiText(it.label) },
        filters.takeIf { it > 0 }?.let { pluralUiText(Res.plurals.reports_filters, it, it) },
    )
}

/**
 * Names for a custom report's rows: [records] for categories, payees and accounts, [groups] by id, tag sets as Actual
 * writes them, and Actual's own rows; an interval row's name is its interval key. [tags] are the visible tags by id.
 */
internal class ReportNames(
    val records: RecordNames,
    private val groups: Map<String, String>,
    private val own: Map<ReportSpecialRow, String>,
    private val tags: Map<String, String> = emptyMap(),
) {
    /** What [kind] can pick from, by id, in name order. */
    fun options(
        kind: ReportFilterKind,
        selected: List<String> = emptyList(),
    ): List<Pair<String, String>> {
        val existing =
            when (kind) {
                ReportFilterKind.ACCOUNTS -> records.accounts
                ReportFilterKind.CATEGORIES -> records.categories
                ReportFilterKind.PAYEES -> records.payees
                ReportFilterKind.TAGS -> tags.mapValues { "#${it.value}" }
            }
        // Picks whose record was deleted are listed too, as in Actual 27.1, so they can be seen and removed.
        // A tag missing here may only be hidden, and has no name to show.
        val gone = if (kind == ReportFilterKind.TAGS) emptyList() else selected.distinct().filterNot { it in existing }
        val deleted = gone.map { it to picked(kind, it) }
        return existing.entries.sortedBy { it.value.lowercase() }.map { it.key to it.value } + deleted
    }

    /** The name of [id], one of [kind]'s picks. */
    fun picked(
        kind: ReportFilterKind,
        id: String,
    ): String =
        when (kind) {
            ReportFilterKind.ACCOUNTS -> group(ReportGrouping.ACCOUNT, id)
            ReportFilterKind.CATEGORIES -> records.category(id)
            ReportFilterKind.PAYEES -> group(ReportGrouping.PAYEE, id)
            ReportFilterKind.TAGS -> "#${tags[id] ?: id}"
        }

    fun group(
        grouping: ReportGrouping,
        key: String?,
    ): String =
        when (grouping) {
            ReportGrouping.CATEGORY -> records.category(key)
            ReportGrouping.GROUP, ReportGrouping.CATEGORY_GROUP -> key?.let(groups::get) ?: records.fallbacks.deletedCategory
            ReportGrouping.PAYEE -> key?.let { records.payees[it] ?: records.fallbacks.deletedPayee } ?: records.fallbacks.noPayee
            ReportGrouping.ACCOUNT -> key?.let { records.accounts[it] ?: records.fallbacks.deletedAccount } ?: records.fallbacks.noAccount
            ReportGrouping.TAG, ReportGrouping.INTERVAL -> key.orEmpty()
        }

    /** Whether [row] stands for something the user named, not one of Actual's own rows or a missing name. */
    fun isName(
        grouping: ReportGrouping,
        row: ReportRow,
    ): Boolean =
        row.special == null &&
            when (grouping) {
                ReportGrouping.CATEGORY -> row.key in records.categories
                ReportGrouping.GROUP, ReportGrouping.CATEGORY_GROUP -> row.key in groups
                ReportGrouping.PAYEE -> row.key in records.payees
                ReportGrouping.ACCOUNT -> row.key in records.accounts
                ReportGrouping.TAG -> row.tags.isNotEmpty() || !row.key.isNullOrEmpty()
                ReportGrouping.INTERVAL -> false
            }

    fun row(
        grouping: ReportGrouping,
        row: ReportRow,
    ): String =
        row.special?.let(own::getValue)
            ?: row.tags.takeIf { grouping == ReportGrouping.TAG }?.joinToString(" + ") { "#$it" }
            ?: group(grouping, row.key)
}

internal enum class ReportFilterKind(
    val title: StringResource,
    val all: StringResource,
    val chosenCount: PluralStringResource,
    val search: ActualPickerSearch,
) {
    ACCOUNTS(
        Res.string.module_accounts,
        Res.string.reports_filter_all_accounts,
        Res.plurals.reports_filter_accounts,
        ActualPickerSearch.NAMES,
    ),
    CATEGORIES(
        Res.string.budget_categories,
        Res.string.reports_filter_all_categories,
        Res.plurals.reports_filter_categories,
        ActualPickerSearch.CATEGORIES,
    ),
    PAYEES(Res.string.menu_payees, Res.string.reports_filter_all_payees, Res.plurals.reports_filter_payees, ActualPickerSearch.PAYEES),
    TAGS(Res.string.menu_tags, Res.string.reports_filter_all_tags, Res.plurals.reports_filter_tags, ActualPickerSearch.TAGS),
    ;

    /** Whether [report] offers this filter: Budgeted reads categories only, and tags narrow a report grouped by tag. */
    fun offered(report: CustomReport): Boolean =
        when (this) {
            ACCOUNTS, PAYEES -> report.balanceType != ReportBalance.BUDGETED
            CATEGORIES -> true
            TAGS -> report.grouping == ReportGrouping.TAG
        }

    fun selected(report: CustomReport): List<String> =
        when (this) {
            ACCOUNTS -> report.accountIds
            CATEGORIES -> report.categoryIds
            PAYEES -> report.payeeIds
            TAGS -> report.tagIds
        }

    fun apply(
        report: CustomReport,
        ids: List<String>,
    ): CustomReport =
        when (this) {
            ACCOUNTS -> report.copy(accountIds = ids)
            CATEGORIES -> report.copy(categoryIds = ids)
            PAYEES -> report.copy(payeeIds = ids)
            TAGS -> report.copy(tagIds = ids)
        }
}
