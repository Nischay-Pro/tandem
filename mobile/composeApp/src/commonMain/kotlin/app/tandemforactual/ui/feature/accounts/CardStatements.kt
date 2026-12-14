@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.navigation.openAccountActivity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.observeAccountActivityRecords
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_card_billing_cycle
import app.tandemforactual.ui.generated.resources.accounts_card_closing_day
import app.tandemforactual.ui.generated.resources.accounts_card_current_cycle
import app.tandemforactual.ui.generated.resources.accounts_card_cycle_spend
import app.tandemforactual.ui.generated.resources.accounts_card_due
import app.tandemforactual.ui.generated.resources.accounts_card_due_in
import app.tandemforactual.ui.generated.resources.accounts_card_paid
import app.tandemforactual.ui.generated.resources.accounts_card_statement_due
import app.tandemforactual.ui.generated.resources.accounts_card_statement_summary
import app.tandemforactual.ui.generated.resources.accounts_card_unpaid
import com.composables.icons.lucide.CalendarRange
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ReceiptText
import org.jetbrains.compose.resources.stringResource

private const val CARD_STATEMENT_TRANSACTION_LIMIT = 2_000

/** The account's dated amounts, charges negative, for working out its statements. */
@Composable
internal fun rememberCardAmounts(
    mobileSession: TandemMobileSession,
    accountId: String,
): List<Pair<String, Long>> {
    val budgetId = mobileSession.observedBudgetId.takeIf { it.isNotBlank() }
    val fallbackRecords = mobileSession.transactionRecords
    val accountRecords by
        produceState<List<Pair<String, Long>>?>(initialValue = null, budgetId, accountId, mobileSession) {
            value = null
            val flow =
                budgetId?.let {
                    mobileSession.observeAccountActivityRecords(
                        budgetId = it,
                        accountId = accountId,
                        limit = CARD_STATEMENT_TRANSACTION_LIMIT,
                    )
                }
            if (flow == null) {
                value = null
                return@produceState
            }
            flow.collect { list ->
                value =
                    list
                        .filter { !it.isParent && !it.localDeleted && !it.remoteDeleted }
                        .mapNotNull { record -> record.recordDate?.let { date -> record.amountMinor?.let { date to it } } }
            }
        }
    return accountRecords
        ?: remember(fallbackRecords, accountId) {
            fallbackRecords
                .filter { it.accountId == accountId && !it.isParent && !it.localDeleted && !it.remoteDeleted }
                .mapNotNull { record -> record.recordDate?.let { date -> record.amountMinor?.let { date to it } } }
        }
}

private fun dateRange(
    from: String,
    to: String,
): String = "${displayTransactionDate(from)} – ${displayTransactionDate(to)}"

/** A credit card's billing cycle and recent statements, shown once its closing day is known. */
@Composable
internal fun CardStatementsCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    account: LiveAccountSummary,
) {
    val terms = mobileSession.planning.debtTerms.firstOrNull { it.accountId == account.id }
    val closeDay = terms?.statementCloseDay ?: return
    val balance = account.balanceMinor ?: return
    val today = platformTodayIsoDate()
    val dated = rememberCardAmounts(mobileSession, account.id)
    val statements =
        remember(dated, closeDay, terms.dueDay, balance, today) {
            cardStatements(dated, balance, closeDay, terms.dueDay, today, STATEMENTS_SHOWN)
        }
    val cycle = remember(dated, closeDay, today) { currentCycle(dated, closeDay, today) }
    val money = { minor: Long -> state.maskedCurrency(minor) }
    val due = nextCardDue(statements.firstOrNull(), cycle, terms.dueDay, today)
    val heading =
        due?.let { stringResource(Res.string.accounts_card_due_in, displayTransactionDate(it), daysBetween(today, it)) }
            ?: stringResource(Res.string.accounts_card_closing_day, closeDay)
    SectionCard(stringResource(Res.string.accounts_card_billing_cycle), detail = heading) {
        cycle?.let {
            CycleRow(stringResource(Res.string.accounts_card_current_cycle), dateRange(it.openedOn, it.closesOn))
            DividerLine()
            CycleRow(stringResource(Res.string.accounts_card_statement_due), money(statements.firstOrNull()?.stillOwedMinor ?: 0L))
            DividerLine()
            CycleRow(stringResource(Res.string.accounts_card_cycle_spend), money(it.spentMinor))
        }
        statements.forEach { statement ->
            DividerLine()
            val status =
                if (statement.paid) {
                    stringResource(Res.string.accounts_card_paid)
                } else {
                    statement.dueOn?.let { stringResource(Res.string.accounts_card_due, displayTransactionDate(it)) }
                        ?: stringResource(Res.string.accounts_card_unpaid)
                }
            ListRow(
                dateRange(statement.openedOn, statement.closedOn),
                stringResource(
                    Res.string.accounts_card_statement_summary,
                    status,
                    money(statement.chargesMinor),
                    money(statement.paymentsMinor),
                ),
                trailing = money(statement.owedMinor.coerceAtLeast(0)),
                leading = RowLeading.Icon(Lucide.ReceiptText),
                onClick = { openAccountActivity(state, navigation, account.id, account.name, statement.openedOn to statement.closedOn) },
            )
        }
    }
}

@Composable
private fun CycleRow(
    title: String,
    value: String,
) {
    ListRow(title, trailing = value, leading = RowLeading.Icon(Lucide.CalendarRange), options = ListRowOptions(showChevron = false))
}

private const val STATEMENTS_SHOWN = 6
