@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.ExtraMoneyGuide
import app.tandemforactual.data.planning.GoalGap
import app.tandemforactual.data.planning.RetirementContributions
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.TypicalMonth
import app.tandemforactual.data.planning.UkPensionPayees
import app.tandemforactual.data.planning.YearMovements
import app.tandemforactual.data.planning.movementsIn
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.DECIMAL_BASE
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.planningInputs
import app.tandemforactual.ui.core.state.updatePlanningInputs
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.saved
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageColumns
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_amount
import app.tandemforactual.ui.generated.resources.planning_debt_extra_each_month
import app.tandemforactual.ui.generated.resources.planning_extra_intro
import app.tandemforactual.ui.generated.resources.planning_extra_open_month_detail
import app.tandemforactual.ui.generated.resources.planning_extra_thin_buffer
import app.tandemforactual.ui.generated.resources.planning_open_month_first
import org.jetbrains.compose.resources.stringResource

/** Compares where an extra amount each month would do the most, without moving any money. */
@Composable
internal fun ExtraMoneyScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveAccounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
    thisMonth: LiveBudgetMonthSummary?,
) {
    if (month == null) {
        PageColumn {
            EmptyState(stringResource(Res.string.planning_open_month_first), stringResource(Res.string.planning_extra_open_month_detail))
        }
        return
    }
    val typical = rememberTypicalMonth(state, mobileSession)
    if (typical == null) {
        PageColumn(verticalSpacing = TandemSpacing.large) { SkeletonRows() }
        return
    }
    ExtraMoneyContent(state, mobileSession, navigation, liveAccounts, thisMonth, typical)
}

@Composable
private fun ExtraMoneyContent(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveAccounts: List<LiveAccountSummary>,
    thisMonth: LiveBudgetMonthSummary?,
    typical: TypicalMonth,
) {
    val settings = state.budgetDisplaySettings
    val spending = typical.money.spendingMinor
    val draft = state.planningInputs.extraMoney ?: formatAmount(WhatIfStart.of(spending), settings)
    val converter = mobileSession.budgetCurrencyConverter(state)
    val accounts = remember(liveAccounts, converter) { converter.inBudgetCurrency(liveAccounts) }
    val extra = parseAmountMinorUnits(draft, settings)?.coerceAtLeast(0) ?: 0
    val (matchGain, matchMissingRates) = rememberMatchGain(state, mobileSession, extra)
    val comparison =
        ExtraMoneyGuide.compare(
            extraMinor = extra,
            matchGainMinor = matchGain,
            debts = whatIfDebts(accounts, mobileSession.planning.debtTerms),
            cashMinor = accounts.filter { !it.offBudget && !it.closed }.sumOf { (it.balanceMinor ?: 0).coerceAtLeast(0) },
            monthlySpendingMinor = spending,
            goals =
                mobileSession.planning.savingsGoals.map {
                    GoalGap(
                        it.id,
                        it.name,
                        it.targetMinor - (it.saved(thisMonth, accounts) ?: 0),
                    )
                },
        )
    NumberKeypadPage(settings.numberSeparators()) {
        PageColumns(
            primary = {
                SectionCard(stringResource(Res.string.planning_debt_extra_each_month), stringResource(Res.string.planning_extra_intro)) {
                    Column(Modifier.padding(TandemSpacing.large)) {
                        AmountTextField(
                            settings,
                            "extra.amount",
                            stringResource(Res.string.budget_amount),
                            draft,
                            { state.updatePlanningInputs { copy(extraMoney = it) } },
                        )
                    }
                }
                if (comparison.thinBuffer) {
                    InlineMessage(
                        stringResource(Res.string.planning_extra_thin_buffer),
                        InlineMessageKind.INFO,
                    )
                }
                val accountRates = converter.missingRates(liveAccounts.filterNot(LiveAccountSummary::closed))
                MissingRatesMessage(typical.missingRates(accountRates + matchMissingRates))
            },
            secondary = { ExtraMoneyOptions(comparison, { state.maskedCurrency(it) }, navigation.open) },
        )
    }
}

/** A starting amount: about 5% of the month's spending, rounded to an amount people would type. */
internal object WhatIfStart {
    fun of(spendingMinor: Long): Long {
        val unit = (1..STORED_AMOUNT_DIGITS).fold(1L) { acc, _ -> acc * 10 }
        val major = (spendingMinor / unit / 20).coerceAtLeast(1)
        var magnitude = 1L
        while (magnitude * DECIMAL_BASE <= major) magnitude *= DECIMAL_BASE
        return (major / magnitude) * magnitude * unit
    }
}

/**
 * Employer match gained this year by adding [extraMinor] a month across the 401(k)s with a match set up, null without one, and
 * the currencies of linked accounts left out for want of a rate to US dollars.
 */
@Composable
private fun rememberMatchGain(
    state: AppState,
    session: TandemMobileSession,
    extraMinor: Long,
): Pair<Long?, List<String>> {
    val profiles = session.planning.retirementProfiles.filter { it.planId == K401.id && it.match != null && it.salaryMinor != null }
    var movements by remember(state.selectedBudgetId) { mutableStateOf<Map<String, List<AccountMovement>>>(emptyMap()) }
    val planAccounts = RetirementContributions.linkedPlans(session.planning.retirementProfiles)
    val accountIds = profiles.flatMap { it.accountIds }
    LaunchedEffect(state.selectedBudgetId, accountIds) {
        movements =
            session.insights.loadAccountMovements(state.selectedBudgetId, accountIds, state.encryptedPassword.takeIf { it.isNotBlank() })
    }
    if (profiles.isEmpty()) return null to emptyList()
    val currencies = session.budgetCurrencyConverter(state)
    val converted = movementsIn(K401.currency, movements, currencies.accountCurrencies, currencies.rates)
    val today = platformTodayIsoDate()
    val year = today.take(4).toInt()
    val monthsLeft = 13 - today.substring(5, 7).toInt()
    val gains =
        profiles.map { profile ->
            val years =
                RetirementContributions.acrossAccounts(K401, profile.accountIds, converted.movements, planAccounts, UkPensionPayees())
            val totals = years[year] ?: YearMovements()
            val gain: (Long) -> Long = { added -> matchGain(profile, year, totals, added) }
            gain
        }
    return bestMatchGain(extraMinor * monthsLeft, gains) to converted.missingRates.toList()
}

/**
 * The match [poolMinor] earns when split across plans, where each of [gains] is a plan's match for an added amount. Each plan
 * only takes what still adds match, and the plans matching the most per unit are filled first.
 */
internal fun bestMatchGain(
    poolMinor: Long,
    gains: List<(Long) -> Long>,
): Long {
    if (poolMinor <= 0) return 0
    val plans =
        gains
            .map { gain -> gain to usefulRoom(poolMinor, gain) }
            .sortedByDescending { (gain, room) -> if (room == 0L) 0.0 else gain(room).toDouble() / room }
    var left = poolMinor
    var total = 0L
    for ((gain, room) in plans) {
        val added = minOf(left, room)
        total += gain(added)
        left -= added
    }
    return total
}

/** The least of [poolMinor] that already earns all the match [gain] can give from it. */
private fun usefulRoom(
    poolMinor: Long,
    gain: (Long) -> Long,
): Long {
    val most = gain(poolMinor)
    var low = 0L
    var high = poolMinor
    while (low < high) {
        val mid = low + (high - low) / 2
        if (gain(mid) >= most) high = mid else low = mid + 1
    }
    return low
}

private fun matchGain(
    profile: RetirementProfile,
    year: Int,
    totals: YearMovements,
    addedMinor: Long,
): Long {
    val match = profile.match!!
    val salary = profile.salaryMinor!!
    val yours = totals.ownMinor
    val age = profile.ageIn(year)
    val now = K401.match(year, age, salary, yours, match).employerMinor
    return K401.match(year, age, salary, yours + addedMinor, match).employerMinor - now
}
