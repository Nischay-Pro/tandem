@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.home

import androidx.compose.runtime.Composable
import app.tandemforactual.data.counting.CountedBalances
import app.tandemforactual.data.counting.CountedMoney
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.HOME_TOP_SPENDING_CATEGORIES
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.rememberBuiltCounting
import app.tandemforactual.ui.core.ui.accountTypeIcon
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_net_worth_missing_rates
import app.tandemforactual.ui.generated.resources.accounts_see_all
import app.tandemforactual.ui.generated.resources.home_card_accounts
import app.tandemforactual.ui.generated.resources.home_card_budget
import app.tandemforactual.ui.generated.resources.home_card_reports
import app.tandemforactual.ui.generated.resources.home_category_left
import app.tandemforactual.ui.generated.resources.home_category_over_by
import app.tandemforactual.ui.generated.resources.home_month_budgeted
import app.tandemforactual.ui.generated.resources.home_month_income
import app.tandemforactual.ui.generated.resources.home_month_spent
import app.tandemforactual.ui.generated.resources.home_total
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The categories with the most spending this month. */
@Composable
internal fun CategoryProgressCard(
    module: HomeModule,
    state: AppState,
    navigation: AppNavigation,
    month: LiveBudgetMonthSummary?,
    settings: BudgetDisplaySettings?,
    money: @Composable (Long) -> Unit,
) {
    val categories = topSpendingCategories(month)
    SectionCard(
        stringResource(module.title()),
        stringResource(module.detail()),
        stringResource(Res.string.home_card_budget),
        onClick = { navigation.selectTab(AppRoute.BUDGET) },
    ) {
        categories.forEachIndexed { index, category ->
            if (index > 0) DividerLine()
            ListRow(
                maskedName(category.name),
                categoryBalanceLine(category.balanceMinor, state.privacyModeEnabled)?.let { (line, amount) ->
                    stringResource(line, formatCurrency(amount, settings))
                },
                trailingContent = { SpentAmount { money(-category.activityMinor) } },
                leading = RowLeading.Category(category.id, category.name),
                options = ListRowOptions(showChevron = false),
            )
        }
    }
}

/** The four spending categories that spent the most; income categories never count as spending. */
internal fun topSpendingCategories(month: LiveBudgetMonthSummary?): List<LiveCategorySummary> =
    month
        ?.groups
        .orEmpty()
        .filterNot { it.isIncome }
        .flatMap { it.categories }
        .filter { it.activityMinor < 0 }
        .sortedBy { it.activityMinor }
        .take(HOME_TOP_SPENDING_CATEGORIES)

/** What is left in a category, or how far over it is; nothing while budget amounts are hidden. */
internal fun categoryBalanceLine(
    balanceMinor: Long,
    hidden: Boolean,
): Pair<StringResource, Long>? =
    when {
        hidden -> null
        balanceMinor < 0 -> Res.string.home_category_over_by to -balanceMinor
        else -> Res.string.home_category_left to balanceMinor
    }

/** The month's income, budgeted and net spending; refunds beyond spending show as nothing spent. */
internal fun monthSummaryRows(month: LiveBudgetMonthSummary?): List<Pair<StringResource, Long>> =
    listOfNotNull(
        month?.totalIncomeMinor?.let { Res.string.home_month_income to it },
        month?.totalBudgetedMinor?.let { Res.string.home_month_budgeted to kotlin.math.abs(it) },
        month?.totalSpentMinor?.let { Res.string.home_month_spent to (-it).coerceAtLeast(0) },
    )

/** Income, budgeted and spent for the month. */
@Composable
internal fun MonthSummaryCard(
    module: HomeModule,
    navigation: AppNavigation,
    month: LiveBudgetMonthSummary?,
    money: @Composable (Long) -> Unit,
) {
    SectionCard(
        stringResource(module.title()),
        stringResource(module.detail()),
        stringResource(Res.string.home_card_reports),
        onClick = { navigation.selectTab(AppRoute.REPORTS) },
    ) {
        monthSummaryRows(month).forEachIndexed { index, (label, amount) ->
            if (index > 0) DividerLine()
            ListRow(
                stringResource(label),
                trailingContent = { money(amount) },
                leading = RowLeading.None,
                options = ListRowOptions(showChevron = false),
            )
        }
    }
}

/**
 * The accounts the card lists and the total under them: every on-budget account, or for net worth just the total. The
 * total is the counting module's, so closed accounts and amounts without a rate are left out the same way everywhere.
 */
internal fun homeAccountRows(
    module: HomeModule,
    open: List<LiveAccountSummary>,
    balances: CountedBalances,
): Pair<List<LiveAccountSummary>, CountedMoney> =
    if (module == HomeModule.NET_WORTH) {
        emptyList<LiveAccountSummary>() to balances.netWorth
    } else {
        open.filterNot { it.offBudget } to balances.onBudget
    }

/** Today's balances from the counting module, or null until the budget's transactions have loaded. */
@Composable
internal fun rememberHomeBalances(
    state: AppState,
    mobileSession: TandemMobileSession,
): CountedBalances? = rememberBuiltCounting(state, mobileSession)?.todayBalances

/** The note for a total that leaves out [money]'s currencies with no rate, or null when nothing was left out. */
@Composable
internal fun MissingRatesNote(money: CountedMoney?) {
    val missing =
        money
            ?.unconverted
            ?.keys
            ?.filter { it.isNotEmpty() }
            ?.sorted()
            .orEmpty()
    if (missing.isNotEmpty()) {
        InlineMessage(stringResource(Res.string.accounts_net_worth_missing_rates, missing.joinToString()), InlineMessageKind.INFO)
    }
}

/** Every open on-budget account and their total, or the net worth total alone. */
@Composable
internal fun AccountsSummaryCard(
    module: HomeModule,
    state: AppState,
    navigation: AppNavigation,
    open: List<LiveAccountSummary>,
    balances: CountedBalances?,
    money: @Composable (Long) -> Unit,
) {
    val shown = if (module == HomeModule.NET_WORTH) emptyList() else open.filterNot { it.offBudget }
    val total = balances?.let { homeAccountRows(module, open, it).second }
    SectionCard(
        stringResource(module.title()),
        stringResource(module.detail()),
        stringResource(if (module == HomeModule.NET_WORTH) Res.string.home_card_accounts else Res.string.accounts_see_all),
        onClick = { navigation.selectTab(AppRoute.ACCOUNTS) },
    ) {
        shown.forEach { account ->
            ListRow(
                maskedName(account.name),
                leading = RowLeading.Account(maskedName(account.name), fallback = accountTypeIcon(account.name, account.kind)),
                trailingContent = { money(account.balanceMinor ?: 0) },
                onClick = {
                    state.selectedAccountId = account.id
                    navigation.open(AppRoute.ACCOUNT_DETAIL)
                },
            )
            DividerLine()
        }
        total?.let {
            ListRow(
                stringResource(Res.string.home_total),
                trailingContent = { money(it.totalMinor) },
                leading = RowLeading.None,
                options = ListRowOptions(showChevron = false),
            )
        }
        MissingRatesNote(total)
    }
}
