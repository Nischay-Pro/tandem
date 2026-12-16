@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.jsMathRound
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDashboardPage
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.SummaryCard
import app.tandemforactual.data.store.SummaryCurrencies
import app.tandemforactual.data.store.SummaryKind
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.data.store.readFormulaBudget
import app.tandemforactual.data.store.summaryCard
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.NoteText
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_net_worth_missing_rates
import app.tandemforactual.ui.generated.resources.money_flow_card_unsupported
import app.tandemforactual.ui.generated.resources.reports_no_period_data
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** A summary card from Actual's dashboards: one total or average over the card's months and filters. */
@Composable
internal fun SummaryCardView(
    card: BudgetDashboardCard,
    result: SummaryCard?,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
) {
    SectionCard(card.title, result?.let { summaryCardMonths(it) }) {
        SectionCardBody {
            val value = result?.value
            when {
                result == null -> {
                    ReportChartSkeleton(SUMMARY_SKELETON_HEIGHT)
                }

                value == null -> {
                    NoteText(stringResource(Res.string.money_flow_card_unsupported))
                }

                !value.isFinite() -> {
                    NoteText(stringResource(Res.string.reports_no_period_data))
                }

                else -> {
                    SummaryValue(result, value, displaySettings, hideAmounts)
                }
            }
        }
    }
}

@Composable
private fun SummaryValue(
    result: SummaryCard,
    value: Double,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        PrivacyAmountText(
            text = summaryText(result.meta.kind, value, displaySettings),
            privacyModeEnabled = hideAmounts,
            modifier = Modifier.fillMaxWidth(),
            color = summaryColor(value, tandemPalette),
            fontSize = TandemTypography.amount,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        if (result.missingRates.isNotEmpty()) {
            InlineMessage(
                stringResource(Res.string.accounts_net_worth_missing_rates, result.missingRates.sorted().joinToString()),
                InlineMessageKind.INFO,
            )
        }
    }
}

/** The months a card covers, as Actual writes them under the card's name: one month in full, or a range. */
internal fun summaryCardMonths(card: SummaryCard): String =
    if (card.startMonth == card.endMonth) {
        parseReportMonth(card.endMonth)?.let { formatMonth(it.year, it.month) } ?: card.endMonth
    } else {
        reportMonthRangeLabel(card.startMonth, card.endMonth)
    }

/** The number as Actual's summary card shows it: no sign, money rounded to the cent, or a percentage to two places. */
internal fun summaryText(
    kind: SummaryKind?,
    value: Double,
    displaySettings: BudgetDisplaySettings?,
): String =
    if (kind == SummaryKind.PERCENTAGE) {
        val hundredths = jsMathRound(abs(value) * STORED_MINOR_UNITS_PER_UNIT).toLong()
        formatAmount(hundredths, displaySettings?.copy(currencyFractionDigits = STORED_AMOUNT_DIGITS)) + "%"
    } else {
        formatCurrency(abs(jsMathRound(value)).toLong(), displaySettings)
    }

/** Actual's summary colours: positive and negative numbers in their own colour, zero subdued. */
internal fun summaryColor(
    value: Double,
    palette: TandemPalette,
): Color =
    when {
        value > 0.0 -> palette.positive
        value < 0.0 -> palette.negative
        else -> palette.muted
    }

/** Every summary card on the dashboards worked out from this device's budget, again whenever its transactions change. */
@Composable
internal fun rememberSummaryCards(
    state: AppState,
    mobileSession: TandemMobileSession,
    pages: List<BudgetDashboardPage>?,
): State<Map<String, SummaryCard>> {
    val budgetId = state.selectedBudgetId
    val planning = mobileSession.planning
    val currencyCode = state.budgetCurrencyCode
    val currencies =
        remember(currencyCode, planning.exchangeRates, planning.accountCurrencies) {
            SummaryCurrencies(CountingCurrency(currencyCode, planning.exchangeRates), planning.accountCurrencies)
        }
    return produceState(emptyMap(), budgetId, mobileSession.repository, pages, currencies) {
        val repository = mobileSession.repository ?: return@produceState
        val cards = pages.orEmpty().flatMap { it.cards }.filter { it.summary != null }
        if (cards.isEmpty()) return@produceState
        repository.observeRecords(budgetId, TRANSACTION_RECORD).collect {
            val budget = repository.readFormulaBudget(budgetId, platformTodayIsoDate())
            value =
                withContext(Dispatchers.Default) {
                    cards.associate { card -> card.id to summaryCard(checkNotNull(card.summary), budget, currencies) }
                }
        }
    }
}

private val SUMMARY_SKELETON_HEIGHT = 48.dp
