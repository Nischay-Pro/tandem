package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CardReadiness
import app.tandemforactual.data.planning.CardReadinessMath
import app.tandemforactual.data.planning.CardStatus
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.card_ready_carried_amount
import app.tandemforactual.ui.generated.resources.card_ready_clear
import app.tandemforactual.ui.generated.resources.card_ready_fully_covered
import app.tandemforactual.ui.generated.resources.card_ready_no_rate
import app.tandemforactual.ui.generated.resources.card_ready_owed
import app.tandemforactual.ui.generated.resources.card_ready_unknown
import org.jetbrains.compose.resources.stringResource

/** One card's readiness in the budget's currency, or the currency that has no rate to get there. */
internal data class CardReadinessRow(
    val account: LiveAccountSummary,
    val terms: DebtTerms?,
    val readiness: CardReadiness?,
    val missingRate: String? = null,
    val envelope: Boolean = true,
)

internal fun LiveAccountSummary.isCreditCard(terms: List<DebtTerms>): Boolean =
    kind == AccountKind.CREDIT_CARD || terms.any { it.accountId == id && it.kind == DebtKind.CARD }

/** Category balances for this month, only when the month on screen is this month. */
internal fun currentCategoryBalances(
    selectedMonthId: String,
    month: LiveBudgetMonthSummary?,
    thisMonth: String = currentMonthId(),
): Map<String, Long>? =
    month
        ?.takeIf { selectedMonthId == thisMonth }
        ?.groups
        ?.flatMap { it.categories }
        ?.associate { it.id to it.balanceMinor }

/** Each open credit card with a known balance, converted to the budget's currency before it is compared with categories. */
internal fun cardReadinessRows(
    accounts: List<LiveAccountSummary>,
    terms: List<DebtTerms>,
    converter: BudgetCurrencyConverter,
    tracking: Boolean,
    categoryBalances: Map<String, Long>?,
    today: String,
): List<CardReadinessRow> =
    accounts
        .filter { !it.closed && it.isCreditCard(terms) }
        .mapNotNull { account ->
            val balance = account.balanceMinor ?: return@mapNotNull null
            val term = terms.firstOrNull { it.accountId == account.id }
            val envelope = !tracking && !account.offBudget
            val converted =
                converter.convert(account.id, balance)
                    ?: return@mapNotNull CardReadinessRow(account, term, null, converter.accountCurrencies[account.id], envelope)
            val debtBalance = term?.debtCategoryId?.let { categoryBalances?.get(it) }
            CardReadinessRow(account, term, CardReadinessMath.readiness(converted, envelope, debtBalance, term, today), envelope = envelope)
        }

internal fun TandemMobileSession.cardReadinessRows(
    state: AppState,
    accounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
): List<CardReadinessRow> =
    cardReadinessRows(
        accounts,
        planning.debtTerms,
        budgetCurrencyConverter(state),
        state.isTrackingBudget,
        currentCategoryBalances(state.selectedMonthId, month),
        platformTodayIsoDate(),
    )

/** One line on where the card stands: nothing owed, covered, how much is carried, or what's missing to tell. */
@Composable
internal fun cardReadinessStatus(
    row: CardReadinessRow,
    money: (Long) -> String,
): String {
    val readiness = row.readiness ?: return stringResource(Res.string.card_ready_no_rate, row.missingRate.orEmpty())
    return when (readiness.status) {
        CardStatus.CLEAR -> stringResource(Res.string.card_ready_clear)
        CardStatus.COVERED -> stringResource(Res.string.card_ready_fully_covered)
        CardStatus.CARRYING -> stringResource(Res.string.card_ready_carried_amount, money(readiness.carriedMinor ?: 0))
        CardStatus.UNKNOWN -> stringResource(if (row.envelope) Res.string.card_ready_unknown else Res.string.card_ready_owed)
    }
}
