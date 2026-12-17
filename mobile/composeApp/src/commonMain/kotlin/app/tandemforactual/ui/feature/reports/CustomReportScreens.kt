@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.ReportBalance
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportInterval
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.data.planning.ReportRow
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
import app.tandemforactual.ui.generated.resources.module_accounts
import app.tandemforactual.ui.generated.resources.module_month_summary
import app.tandemforactual.ui.generated.resources.report_range_last_year
import app.tandemforactual.ui.generated.resources.report_range_year_to_date
import app.tandemforactual.ui.generated.resources.reports_balance_deposit
import app.tandemforactual.ui.generated.resources.reports_balance_net_deposit
import app.tandemforactual.ui.generated.resources.reports_balance_net_payment
import app.tandemforactual.ui.generated.resources.reports_balance_payment
import app.tandemforactual.ui.generated.resources.reports_by_account
import app.tandemforactual.ui.generated.resources.reports_by_category
import app.tandemforactual.ui.generated.resources.reports_by_group
import app.tandemforactual.ui.generated.resources.reports_by_payee
import app.tandemforactual.ui.generated.resources.reports_filter_accounts
import app.tandemforactual.ui.generated.resources.reports_filter_all_accounts
import app.tandemforactual.ui.generated.resources.reports_filter_all_categories
import app.tandemforactual.ui.generated.resources.reports_filter_all_payees
import app.tandemforactual.ui.generated.resources.reports_filter_categories
import app.tandemforactual.ui.generated.resources.reports_filter_payees
import app.tandemforactual.ui.generated.resources.reports_filters
import app.tandemforactual.ui.generated.resources.reports_flow_net
import app.tandemforactual.ui.generated.resources.reports_grouping_account
import app.tandemforactual.ui.generated.resources.reports_grouping_category
import app.tandemforactual.ui.generated.resources.reports_grouping_group
import app.tandemforactual.ui.generated.resources.reports_grouping_payee
import app.tandemforactual.ui.generated.resources.reports_range_custom
import app.tandemforactual.ui.generated.resources.reports_range_last_12_months
import app.tandemforactual.ui.generated.resources.reports_range_last_3_months
import app.tandemforactual.ui.generated.resources.reports_range_last_6_months
import app.tandemforactual.ui.generated.resources.reports_range_last_month
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

internal val ReportRange.label: StringResource
    get() =
        when (this) {
            ReportRange.THIS_MONTH -> Res.string.module_month_summary
            ReportRange.LAST_MONTH -> Res.string.reports_range_last_month
            ReportRange.LAST_3_MONTHS -> Res.string.reports_range_last_3_months
            ReportRange.LAST_6_MONTHS -> Res.string.reports_range_last_6_months
            ReportRange.LAST_12_MONTHS -> Res.string.reports_range_last_12_months
            ReportRange.YEAR_TO_DATE -> Res.string.report_range_year_to_date
            ReportRange.LAST_YEAR -> Res.string.report_range_last_year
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
        }

internal val ReportGrouping.label: StringResource
    get() =
        when (this) {
            ReportGrouping.CATEGORY -> Res.string.reports_grouping_category
            ReportGrouping.GROUP -> Res.string.reports_grouping_group
            ReportGrouping.PAYEE -> Res.string.reports_grouping_payee
            ReportGrouping.ACCOUNT -> Res.string.reports_grouping_account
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
            ReportGrouping.PAYEE -> Res.string.reports_by_payee
            ReportGrouping.ACCOUNT -> Res.string.reports_by_account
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
        interval.takeIf { it != ReportInterval.NONE }?.let { uiText(it.label) },
        filters.takeIf { it > 0 }?.let { pluralUiText(Res.plurals.reports_filters, it, it) },
    )
}

/** Names for a custom report's rows: [records] for categories, payees and accounts, [groups] by id, and Actual's own rows. */
internal class ReportNames(
    val records: RecordNames,
    private val groups: Map<String, String>,
    private val own: Map<ReportSpecialRow, String>,
) {
    fun group(
        grouping: ReportGrouping,
        key: String?,
    ): String =
        when (grouping) {
            ReportGrouping.CATEGORY -> records.category(key)
            ReportGrouping.GROUP -> key?.let(groups::get) ?: records.fallbacks.deletedCategory
            ReportGrouping.PAYEE -> key?.let { records.payees[it] ?: records.fallbacks.deletedPayee } ?: records.fallbacks.noPayee
            ReportGrouping.ACCOUNT -> key?.let { records.accounts[it] ?: records.fallbacks.deletedAccount } ?: records.fallbacks.noAccount
        }

    fun row(
        grouping: ReportGrouping,
        row: ReportRow,
    ): String = row.special?.let(own::getValue) ?: group(grouping, row.key)
}

internal enum class ReportFilterKind(
    val title: StringResource,
    val all: StringResource,
    val chosenCount: PluralStringResource,
) {
    ACCOUNTS(Res.string.module_accounts, Res.string.reports_filter_all_accounts, Res.plurals.reports_filter_accounts),
    CATEGORIES(Res.string.budget_categories, Res.string.reports_filter_all_categories, Res.plurals.reports_filter_categories),
    PAYEES(Res.string.menu_payees, Res.string.reports_filter_all_payees, Res.plurals.reports_filter_payees),
    ;

    fun selected(report: CustomReport): List<String> =
        when (this) {
            ACCOUNTS -> report.accountIds
            CATEGORIES -> report.categoryIds
            PAYEES -> report.payeeIds
        }

    fun apply(
        report: CustomReport,
        ids: List<String>,
    ): CustomReport =
        when (this) {
            ACCOUNTS -> report.copy(accountIds = ids)
            CATEGORIES -> report.copy(categoryIds = ids)
            PAYEES -> report.copy(payeeIds = ids)
        }
}
