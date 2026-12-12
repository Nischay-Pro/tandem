@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import app.tandemforactual.data.planning.CardReadinessMath
import app.tandemforactual.data.planning.CardStatus
import app.tandemforactual.ui.core.format.formatAccountMoney
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.ui.CardPaymentLaunch
import app.tandemforactual.ui.core.ui.CardReadinessRow
import app.tandemforactual.ui.core.ui.DebtOverviewCard
import app.tandemforactual.ui.core.ui.PlanningEditors
import app.tandemforactual.ui.core.ui.accountTypeIcon
import app.tandemforactual.ui.core.ui.cardReadinessRows
import app.tandemforactual.ui.core.ui.cardReadinessStatus
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.payableCards
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.card_pay_home_row
import app.tandemforactual.ui.generated.resources.card_pay_home_row_detail
import app.tandemforactual.ui.generated.resources.card_ready_carried_amount
import app.tandemforactual.ui.generated.resources.card_ready_interest_short
import app.tandemforactual.ui.generated.resources.card_ready_pick_category
import app.tandemforactual.ui.generated.resources.currency_missing_rates
import app.tandemforactual.ui.generated.resources.home_cards_all_covered
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** Debt overview or card payments on Home. */
@Composable
internal fun HomeDebtEntry(
    module: HomeModule,
    state: AppState,
    mobileSession: TandemMobileSession,
    editors: PlanningEditors,
    navigation: AppNavigation,
    open: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
    money: @Composable (Long) -> Unit,
) {
    if (module == HomeModule.CARD_READINESS) {
        CardReadinessHomeCard(module, state, mobileSession, navigation, open, month)
        return
    }
    DebtOverviewCard(
        open.filter { (it.balanceMinor ?: 0) < 0 },
        mobileSession.planning.debtTerms,
        mobileSession.budgetDisplaySettings,
        state.privacyModeEnabled,
        money,
    ) { editors.debtAccount = it }
}

/** Each credit card with what the budget has set aside for it and what is carried as debt, opening the card on tap. */
@Composable
internal fun CardReadinessHomeCard(
    module: HomeModule,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    accounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
) {
    val rows = mobileSession.cardReadinessRows(state, accounts, month)
    val settings = mobileSession.budgetDisplaySettings
    val text = { minor: Long -> state.maskAmount(formatCurrency(minor, settings)) }
    val total = CardReadinessMath.total(rows.mapNotNull { it.readiness })
    val detail =
        when {
            (total.carriedMinor ?: 0) > 0 -> stringResource(Res.string.card_ready_carried_amount, text(total.carriedMinor ?: 0))
            rows.all { it.readiness?.status in READY } -> stringResource(Res.string.home_cards_all_covered)
            else -> stringResource(module.detail())
        }
    SectionCard(stringResource(module.title()), detail) {
        rows.forEachIndexed { index, row ->
            if (index > 0) DividerLine()
            key(row.account.id) {
                CardReadinessHomeRow(state, row, mobileSession.planning.accountCurrencies[row.account.id], text) {
                    state.selectedAccountId = row.account.id
                    navigation.open(AppRoute.ACCOUNT_DETAIL)
                }
            }
        }
        payableCards(rows).firstOrNull()?.takeIf { !state.readOnlyMode }?.let { card ->
            DividerLine()
            ListRow(
                stringResource(Res.string.card_pay_home_row),
                stringResource(Res.string.card_pay_home_row_detail),
                leading = RowLeading.Icon(Lucide.ArrowUpRight),
                onClick = {
                    CardPaymentLaunch.accountId = card.account.id
                    state.selectedAccountId = card.account.id
                    navigation.open(AppRoute.ACCOUNT_DETAIL)
                },
            )
        }
        val missing = rows.mapNotNull { it.missingRate }.distinct().sorted()
        if (missing.isNotEmpty()) {
            SectionCardBody {
                InlineMessage(stringResource(Res.string.currency_missing_rates, missing.joinToString()), InlineMessageKind.WARNING)
            }
        }
    }
}

@Composable
private fun CardReadinessHomeRow(
    state: AppState,
    row: CardReadinessRow,
    currency: String?,
    text: (Long) -> String,
    onClick: () -> Unit,
) {
    val readiness = row.readiness
    val status =
        if (readiness?.status == CardStatus.UNKNOWN && row.envelope) {
            stringResource(Res.string.card_ready_pick_category)
        } else {
            cardReadinessStatus(row, text)
        }
    val interest =
        readiness?.monthlyInterestMinor?.takeIf { it > 0 }?.let { stringResource(Res.string.card_ready_interest_short, text(it)) }
    val name = maskedName(row.account.name)
    ListRow(
        name,
        listOfNotNull(status, interest).joinToString(" · "),
        leading = RowLeading.Account(name, fallback = accountTypeIcon(row.account.name, row.account.kind)),
        trailingContent = {
            val owed =
                readiness?.owedMinor?.let(state::formatCurrency)
                    ?: state.formatAccountMoney((-(row.account.balanceMinor ?: 0)).coerceAtLeast(0), currency)
            PrivacyAmountText(owed, state.privacyModeEnabled, color = tandemPalette.muted)
        },
        onClick = onClick,
    )
}

private val READY = setOf(CardStatus.CLEAR, CardStatus.COVERED)
