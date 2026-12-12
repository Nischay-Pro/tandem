@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.CardReadinessMath
import app.tandemforactual.data.planning.CardStatus
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.CardPaymentLaunch
import app.tandemforactual.ui.core.ui.CardReadinessRow
import app.tandemforactual.ui.core.ui.cardReadinessRows
import app.tandemforactual.ui.core.ui.cardReadinessStatus
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
import app.tandemforactual.ui.core.ui.payableCards
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.card_pay_row
import app.tandemforactual.ui.generated.resources.card_pay_row_detail
import app.tandemforactual.ui.generated.resources.card_ready_carried
import app.tandemforactual.ui.generated.resources.card_ready_covered
import app.tandemforactual.ui.generated.resources.card_ready_covered_detail
import app.tandemforactual.ui.generated.resources.card_ready_interest
import app.tandemforactual.ui.generated.resources.card_ready_interest_detail
import app.tandemforactual.ui.generated.resources.card_ready_link_category
import app.tandemforactual.ui.generated.resources.card_ready_no_rate_detail
import app.tandemforactual.ui.generated.resources.card_ready_off_budget
import app.tandemforactual.ui.generated.resources.card_ready_owed
import app.tandemforactual.ui.generated.resources.card_ready_statement_ready
import app.tandemforactual.ui.generated.resources.card_ready_statement_short
import app.tandemforactual.ui.generated.resources.card_ready_title
import app.tandemforactual.ui.generated.resources.card_ready_tracking
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Percent
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.WalletCards
import org.jetbrains.compose.resources.stringResource

/** The latest statement still to pay, and how much more needs setting aside before it is due. */
internal data class StatementReadiness(
    val dueOn: String,
    val shortMinor: Long,
)

internal fun statementReadiness(
    latest: CardStatement?,
    coveredMinor: Long?,
    today: String,
    convert: (Long) -> Long?,
): StatementReadiness? {
    val due = latest?.dueOn?.takeIf { !latest.paid && it >= today } ?: return null
    val owed = convert(latest.stillOwedMinor) ?: return null
    val covered = coveredMinor ?: return null
    return StatementReadiness(due, (owed - covered).coerceAtLeast(0))
}

/** What a credit card owes, how much of it the budget has set aside, what is carried as debt, and its interest. */
@Composable
internal fun CardReadinessCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
    accounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
) {
    val row = mobileSession.cardReadinessRows(state, listOf(account), month).firstOrNull() ?: return
    val money = { minor: Long -> state.maskedCurrency(minor) }
    val statement = rememberStatementReadiness(state, mobileSession, row)
    val payable = payableCards(mobileSession.cardReadinessRows(state, accounts, month))
    val canPay = !state.readOnlyMode && payable.any { it.account.id == account.id }
    var paying by remember(account.id) { mutableStateOf(false) }
    val launch = CardPaymentLaunch.accountId
    LaunchedEffect(launch, account.id, canPay) {
        if (launch == account.id) {
            CardPaymentLaunch.accountId = null
            paying = canPay
        }
    }
    CardPaymentSheet(paying, payable, account.id, state, mobileSession) { paying = false }
    SectionCard(stringResource(Res.string.card_ready_title), detail = cardReadinessStatus(row, money)) {
        if (row.readiness?.status == CardStatus.CLEAR) return@SectionCard
        CardReadinessMessages(row, statement, money)
        CardReadinessRows(state, mobileSession, row, money)
        if (canPay) {
            DividerLine()
            ListRow(
                stringResource(Res.string.card_pay_row),
                stringResource(Res.string.card_pay_row_detail),
                leading = RowLeading.Icon(Lucide.ArrowUpRight),
                onClick = { paying = true },
            )
        }
    }
}

@Composable
private fun rememberStatementReadiness(
    state: AppState,
    mobileSession: TandemMobileSession,
    row: CardReadinessRow,
): StatementReadiness? {
    val closeDay = row.terms?.statementCloseDay ?: return null
    val balance = row.account.balanceMinor ?: return null
    val dated = rememberCardAmounts(mobileSession, row.account.id)
    val today = platformTodayIsoDate()
    val latest =
        remember(dated, closeDay, row.terms.dueDay, balance, today) { cardStatements(dated, balance, closeDay, row.terms.dueDay, today, 1) }
    val converter = mobileSession.budgetCurrencyConverter(state)
    return statementReadiness(latest.firstOrNull(), row.readiness?.coveredMinor, today) { converter.convert(row.account.id, it) }
}

@Composable
private fun CardReadinessMessages(
    row: CardReadinessRow,
    statement: StatementReadiness?,
    money: (Long) -> String,
) {
    val readiness = row.readiness
    val palette = tandemPalette
    val notice =
        when {
            readiness == null -> stringResource(Res.string.card_ready_no_rate_detail, row.missingRate.orEmpty())
            row.account.offBudget -> stringResource(Res.string.card_ready_off_budget)
            !row.envelope -> stringResource(Res.string.card_ready_tracking)
            readiness.status == CardStatus.UNKNOWN -> stringResource(Res.string.card_ready_link_category)
            else -> null
        }
    val covered = readiness?.coveredMinor
    if (notice == null && statement == null && covered == null) return
    SectionCardBody {
        if (readiness != null && covered != null && readiness.owedMinor > 0) {
            val carrying = (readiness.carriedMinor ?: 0) > 0
            ProgressBar(covered.toFloat() / readiness.owedMinor, if (carrying) palette.warning else palette.positive)
        }
        notice?.let { InlineMessage(it, if (readiness == null) InlineMessageKind.WARNING else InlineMessageKind.INFO) }
        statement?.let {
            val due = displayTransactionDate(it.dueOn)
            if (it.shortMinor > 0) {
                InlineMessage(stringResource(Res.string.card_ready_statement_short, money(it.shortMinor), due), InlineMessageKind.WARNING)
            } else {
                InlineMessage(stringResource(Res.string.card_ready_statement_ready, due), InlineMessageKind.SUCCESS)
            }
        }
    }
}

@Composable
private fun CardReadinessRows(
    state: AppState,
    mobileSession: TandemMobileSession,
    row: CardReadinessRow,
    money: (Long) -> String,
) {
    val readiness = row.readiness
    val plain = ListRowOptions(showChevron = false)
    val owed =
        readiness?.owedMinor?.let(money)
            ?: state.maskedAccountMoney(
                (-(row.account.balanceMinor ?: 0)).coerceAtLeast(0),
                mobileSession.planning.accountCurrencies[row.account.id],
            )
    ListRow(stringResource(Res.string.card_ready_owed), trailing = owed, options = plain, leading = RowLeading.Icon(Lucide.WalletCards))
    readiness?.coveredMinor?.let {
        DividerLine()
        ListRow(
            stringResource(Res.string.card_ready_covered),
            stringResource(Res.string.card_ready_covered_detail),
            money(it),
            leading = RowLeading.Icon(Lucide.PiggyBank),
            options = plain,
        )
    }
    readiness?.carriedMinor?.let {
        DividerLine()
        ListRow(
            stringResource(Res.string.card_ready_carried),
            trailing = money(it),
            leading = RowLeading.Icon(Lucide.Hourglass),
            options = plain,
        )
    }
    val apr = row.terms?.let { CardReadinessMath.aprOn(it, platformTodayIsoDate()) }
    readiness?.monthlyInterestMinor?.takeIf { apr != null }?.let {
        DividerLine()
        ListRow(
            stringResource(Res.string.card_ready_interest),
            stringResource(Res.string.card_ready_interest_detail, formatRateBasisPoints(apr ?: 0)),
            money(it),
            leading = RowLeading.Icon(Lucide.Percent),
            options = plain,
        )
    }
}
