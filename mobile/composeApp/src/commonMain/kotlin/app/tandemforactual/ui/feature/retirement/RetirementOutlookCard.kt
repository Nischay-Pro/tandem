@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.RetirementIncome
import app.tandemforactual.data.planning.RetirementOutlook
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementProgress
import app.tandemforactual.data.planning.RetirementScenario
import app.tandemforactual.data.planning.RetirementSimulation
import app.tandemforactual.data.planning.RetirementSimulations
import app.tandemforactual.data.planning.convertMinor
import app.tandemforactual.data.planning.rateBetween
import app.tandemforactual.data.regions.global.pension.PublicPensions
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.charts.BandChart
import app.tandemforactual.ui.design.charts.BandChartLegend
import app.tandemforactual.ui.design.charts.ChartBand
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_set_up
import app.tandemforactual.ui.generated.resources.retirement_outlook_after_age
import app.tandemforactual.ui.generated.resources.retirement_outlook_age
import app.tandemforactual.ui.generated.resources.retirement_outlook_assumptions
import app.tandemforactual.ui.generated.resources.retirement_outlook_band_narrow
import app.tandemforactual.ui.generated.resources.retirement_outlook_band_wide
import app.tandemforactual.ui.generated.resources.retirement_outlook_between
import app.tandemforactual.ui.generated.resources.retirement_outlook_chance
import app.tandemforactual.ui.generated.resources.retirement_outlook_chart
import app.tandemforactual.ui.generated.resources.retirement_outlook_detail
import app.tandemforactual.ui.generated.resources.retirement_outlook_edit
import app.tandemforactual.ui.generated.resources.retirement_outlook_intro
import app.tandemforactual.ui.generated.resources.retirement_outlook_left_after
import app.tandemforactual.ui.generated.resources.retirement_outlook_median
import app.tandemforactual.ui.generated.resources.retirement_outlook_needs_birth_year
import app.tandemforactual.ui.generated.resources.retirement_outlook_percent
import app.tandemforactual.ui.generated.resources.retirement_outlook_running
import app.tandemforactual.ui.generated.resources.retirement_outlook_runs_short
import app.tandemforactual.ui.generated.resources.retirement_outlook_title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Savings in the budget's currency, pensions as yearly income, and the currencies that had no rate to convert them. */
internal class OutlookMoney(
    val savingsMinor: Long,
    val incomes: List<RetirementIncome>,
    val missingRates: List<String>,
)

/**
 * Whether savings are likely to last: a Monte Carlo simulation of the linked accounts' balances under the assumptions kept in
 * Tandem's planning records, with the chance of success and percentile bands by age.
 */
@Composable
internal fun RetirementOutlookCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    profiles: List<RetirementProfile>,
    currentYear: Int,
) {
    var editing by remember { mutableStateOf(false) }
    val submit = rememberSubmitOnce()
    val outlook = mobileSession.planning.retirementOutlook
    val currentAge = profiles.firstNotNullOfOrNull { it.ageIn(currentYear) }
    val money = rememberOutlookMoney(state, mobileSession, liveAccounts, profiles)
    val canEdit = outlook != null && currentAge != null
    SectionCard(
        stringResource(Res.string.retirement_outlook_title),
        stringResource(Res.string.retirement_outlook_detail, RetirementSimulations.DEFAULT_TRIALS),
        action = stringResource(Res.string.retirement_outlook_edit).takeIf { canEdit },
        onClick = if (canEdit) ({ editing = true }) else null,
    ) {
        SectionCardBody {
            when {
                currentAge == null -> OutlookText(stringResource(Res.string.retirement_outlook_needs_birth_year))
                outlook == null -> OutlookIntro { editing = true }
                else -> OutlookResult(state, outlook.scenario(currentAge, money.savingsMinor, money.incomes), outlook)
            }
            MissingRatesMessage(money.missingRates)
        }
    }
    RetirementOutlookSheet(
        editing,
        outlook,
        currentAge ?: 0,
        mobileSession.budgetDisplaySettings,
        SaveState(!state.readOnlyMode, submit.running),
        onDismiss = { editing = false },
    ) {
        submit.attempt { if (mobileSession.planning.saveRetirementOutlook(state.selectedBudgetId, it)) editing = false }
    }
}

@Composable
internal fun rememberOutlookMoney(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    profiles: List<RetirementProfile>,
): OutlookMoney {
    val converter = mobileSession.budgetCurrencyConverter(state)
    val ids = profiles.flatMap { it.accountIds }.toSet()
    val linked = liveAccounts.filter { it.id in ids }
    val pensions = mobileSession.planning.pensionIncomes
    return remember(linked, converter, pensions) {
        val missing = converter.missingRates(linked).toMutableSet()
        val incomes =
            pensions.mapNotNull { estimate ->
                val currency = PublicPensions.byId(estimate.pensionId)?.currencyIn(converter.budgetCurrency) ?: return@mapNotNull null
                val monthly =
                    if (currency == converter.budgetCurrency) {
                        estimate.monthlyMinor
                    } else {
                        rateBetween(currency, converter.budgetCurrency, converter.rates)?.let { convertMinor(estimate.monthlyMinor, it) }
                    }
                if (monthly == null) missing += currency
                monthly?.let { RetirementIncome(estimate.startAge, it * MONTHS_PER_YEAR) }
            }
        OutlookMoney(converter.inBudgetCurrency(linked).sumOf { it.balanceMinor ?: 0 }, incomes, missing.sorted())
    }
}

@Composable
private fun OutlookText(text: String) {
    Text(text, color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
}

@Composable
private fun OutlookIntro(onSetUp: () -> Unit) {
    OutlookText(stringResource(Res.string.retirement_outlook_intro))
    TandemActionButton(stringResource(Res.string.home_set_up), TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), onClick = onSetUp)
}

/** Runs the simulation away from the main thread, keeping the last result on screen while a new one runs. */
@Composable
private fun OutlookResult(
    state: AppState,
    scenario: RetirementScenario,
    outlook: RetirementOutlook,
) {
    var simulation by remember { mutableStateOf<RetirementSimulation?>(null) }
    var scrub by remember(scenario) { mutableStateOf<Int?>(null) }
    LaunchedEffect(scenario) { simulation = withContext(Dispatchers.Default) { RetirementSimulations.simulate(scenario) } }
    val result = simulation
    if (result == null) {
        OutlookText(stringResource(Res.string.retirement_outlook_running))
        return
    }
    OutlookHeadline(state, result, scenario.targetAge, scrub)
    BandChart(
        result.p50,
        listOf(ChartBand(result.p10, result.p90), ChartBand(result.p25, result.p75)),
        stringResource(Res.string.retirement_outlook_chart),
        selected = scrub,
        accessibilityPointDescription = { index ->
            val range = "${state.maskedCurrency(result.p10[index])} – ${state.maskedCurrency(result.p90[index])}"
            "${result.ages[index]}, ${state.maskedCurrency(result.p50[index])}, $range"
        },
        edgeLabels =
            stringResource(Res.string.retirement_outlook_age, result.ages.first()) to
                stringResource(Res.string.retirement_outlook_after_age, scenario.targetAge),
        onScrub = { scrub = it },
    )
    BandChartLegend(
        stringResource(Res.string.retirement_outlook_median),
        listOf(stringResource(Res.string.retirement_outlook_band_wide), stringResource(Res.string.retirement_outlook_band_narrow)),
    )
    OutlookText(
        stringResource(
            Res.string.retirement_outlook_assumptions,
            formatRateBasisPoints(outlook.returnBasisPoints),
            formatRateBasisPoints(outlook.volatilityBasisPoints),
            formatRateBasisPoints(outlook.inflationBasisPoints),
        ),
    )
}

/** The chance the money lasts through [targetAge] and the median left after it, or the median and range at the scrubbed age. */
@Composable
private fun OutlookHeadline(
    state: AppState,
    result: RetirementSimulation,
    targetAge: Int,
    scrub: Int?,
) {
    val palette = tandemPalette
    val percent = RetirementProgress.percent(result)
    val last = result.ages.lastIndex
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        if (scrub == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                Text(
                    stringResource(Res.string.retirement_outlook_percent, percent),
                    Modifier.alignByBaseline(),
                    color = outlookBandColor(RetirementProgress.band(percent)),
                    fontSize = TandemTypography.heroTitle,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = tandemAlloFamily(),
                )
                Text(
                    stringResource(Res.string.retirement_outlook_chance, targetAge),
                    Modifier.alignByBaseline(),
                    color = palette.muted,
                    fontSize = TandemTypography.body,
                )
            }
            OutlookText(stringResource(Res.string.retirement_outlook_left_after, targetAge, state.maskedCurrency(result.p50[last])))
            result.typicalDepletionAge?.let { OutlookText(stringResource(Res.string.retirement_outlook_runs_short, it)) }
        } else {
            Text(
                if (scrub == last) {
                    stringResource(Res.string.retirement_outlook_after_age, targetAge)
                } else {
                    stringResource(Res.string.retirement_outlook_age, result.ages[scrub])
                },
                color = palette.muted,
                fontSize = TandemTypography.body,
            )
            Text(
                state.maskedCurrency(result.p50[scrub]),
                color = palette.text,
                fontSize = TandemTypography.heroTitle,
                fontWeight = FontWeight.SemiBold,
                fontFamily = tandemAlloFamily(),
                style = tabularTextStyle,
            )
            OutlookText(
                stringResource(
                    Res.string.retirement_outlook_between,
                    state.maskedCurrency(result.p10[scrub]),
                    state.maskedCurrency(result.p90[scrub]),
                ),
            )
        }
    }
}
