@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.data.planning.ConversionRates
import app.tandemforactual.data.planning.JurisdictionTimeline
import app.tandemforactual.data.planning.PlanYearRoom
import app.tandemforactual.data.planning.RetirementContributions
import app.tandemforactual.data.planning.RetirementCurrencies
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementRoom
import app.tandemforactual.data.planning.RoomStatus
import app.tandemforactual.data.planning.Salary
import app.tandemforactual.data.planning.SuperBalance
import app.tandemforactual.data.planning.SuperYear
import app.tandemforactual.data.planning.UkPensionPayees
import app.tandemforactual.data.planning.UkReliefSetting
import app.tandemforactual.data.planning.YearMovements
import app.tandemforactual.data.planning.movementsIn
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.INR_CURRENCY_CODE
import app.tandemforactual.ui.core.YEARS_PER_CENTURY
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.displayName
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.retirementTargets
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_set_up
import app.tandemforactual.ui.generated.resources.retirement_advanced
import app.tandemforactual.ui.generated.resources.retirement_change_accounts
import app.tandemforactual.ui.generated.resources.retirement_empty_detail
import app.tandemforactual.ui.generated.resources.retirement_empty_title
import app.tandemforactual.ui.generated.resources.retirement_financial_year
import app.tandemforactual.ui.generated.resources.retirement_limits_note
import app.tandemforactual.ui.generated.resources.retirement_not_living_here
import app.tandemforactual.ui.generated.resources.route_relocation
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plane
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Settings2
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Contribution room for the plans set up in the wizard. Contributions come from each plan's Actual account, so the years
 * offered are the ones with deposits, plus this year.
 */
@Composable
internal fun RetirementScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
) {
    val profiles = mobileSession.planning.retirementProfiles.filter { RetirementPlans.byId(it.planId) != null }
    if (profiles.isEmpty()) {
        RetirementEmpty(navigation)
        return
    }
    val today = platformTodayIsoDate()
    val currentYear = yearOf(today).toInt()
    val history = rememberAccountHistory(state, mobileSession, profiles)
    val movements = history.movements
    val steps = earlierPlanYearSteps(profiles, movements, today)
    var step by rememberSaveable { mutableStateOf(0) }
    PageColumn(verticalSpacing = TandemSpacing.large) {
        RetirementBetaNotice()
        val openSetup = { navigation.open(AppRoute.RETIREMENT_SETUP) }
        RetirementGlance(state, mobileSession, liveAccounts, profiles, currentYear, openSetup)
        RetirementSavingsCards(state, mobileSession, liveAccounts, profiles, movements, today, openSetup)
        if (steps.size > 1) FilterPills(steps.map { it to planYearPillLabel(it).resolve() }, step, { step = it })
        RetirementOutlookCard(state, mobileSession, liveAccounts, profiles, currentYear)
        val order = mobileSession.planning.settings.regions
        val periods = mobileSession.planning.jurisdictionPeriods
        val status = mobileSession.planning.maritalStatus
        val currencies = mobileSession.budgetCurrencyConverter(state)
        val yearlySalary = rememberYearlySalary(mobileSession, state.selectedBudgetId, profiles, currencies)
        val hide = state.privacyModeEnabled
        val relief = mobileSession.planning.ukPensionRelief
        val context =
            PlanContext(profiles, liveAccounts, history, step, today, navigation, hide, status, currencies, yearlySalary, relief)
        profiles
            .groupBy { RetirementPlans.byId(it.planId)!!.region }
            .entries
            .sortedBy { (region, _) -> order.indexOf(region.name).let { if (it < 0) Int.MAX_VALUE else it } }
            .forEach { (region, regionProfiles) ->
                RegionPlans(region, regionProfiles, JurisdictionTimeline.livesOutside(periods, region, monthIdOf(today)), context)
            }
        RetirementLink(Res.string.retirement_change_accounts, Lucide.Settings2) { navigation.open(AppRoute.RETIREMENT_SETUP) }
        RetirementLink(Res.string.retirement_advanced, Lucide.Settings) { navigation.open(AppRoute.RETIREMENT_LIMITS) }
        PublicPensionsSummary(mobileSession, currencies.budgetCurrency, state.privacyModeEnabled) {
            navigation.open(AppRoute.PUBLIC_PENSIONS)
        }
        RetirementLink(Res.string.route_relocation, Lucide.Plane) { navigation.open(AppRoute.RELOCATION) }
        InlineMessage(stringResource(Res.string.retirement_limits_note), InlineMessageKind.INFO)
        ClearRetirementSetupButton(state.selectedBudgetId, mobileSession)
    }
}

@Composable
private fun RetirementEmpty(navigation: AppNavigation) {
    PageColumn(verticalSpacing = TandemSpacing.large) {
        RetirementBetaNotice()
        EmptyStateCard(
            stringResource(Res.string.retirement_empty_title),
            stringResource(Res.string.retirement_empty_detail),
        )
        TandemActionButton(
            stringResource(Res.string.home_set_up),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            icon = Lucide.Settings2,
        ) {
            navigation.open(AppRoute.RETIREMENT_SETUP)
        }
    }
}

/** The yearly salary entered for the savings rate, in US dollars for a 401(k)'s overall cap; null without one or a rate. */
@Composable
private fun rememberYearlySalary(
    mobileSession: TandemMobileSession,
    budgetId: String,
    profiles: List<RetirementProfile>,
    currencies: BudgetCurrencyConverter,
): Salary? {
    val targets by remember(budgetId) { mobileSession.planning.retirementTargets(budgetId) }.collectAsState(null)
    val entered = targets ?: return null
    return RetirementCurrencies.targetsSalaryIn(
        K401.currency,
        profiles,
        entered,
        currencies.budgetCurrency,
        currencies.accountCurrencies,
        currencies.rates,
    )
}

@Composable
private fun RetirementLink(
    label: StringResource,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    TandemActionButton(stringResource(label), TandemActionButtonTone.NEUTRAL, Modifier.fillMaxWidth(), icon = icon, onClick = onClick)
}

/** What every plan card on the page reads from. */
private class PlanContext(
    val profiles: List<RetirementProfile>,
    val liveAccounts: List<LiveAccountSummary>,
    val history: AccountHistory,
    val step: Int,
    val today: String,
    val navigation: AppNavigation,
    val hideAmounts: Boolean,
    val status: MaritalStatus?,
    val currencies: BudgetCurrencyConverter,
    val yearlySalary: Salary?,
    val ukRelief: UkReliefSetting?,
) {
    val movements = history.movements
    val planAccounts = RetirementContributions.linkedPlans(profiles)
    val ukPayees = UkPensionPayees.of(ukRelief, profiles, movements)

    /** The plan year to show: [step] plan years from the one [plan] is in today, so an April-to-March plan steps by its own year. */
    fun yearFor(plan: RetirementPlan): Int = plan.planYear(today) + step

    /** What an Australian super [plan]'s card shares with the other super card for [year]; null for other plans. */
    fun superCard(
        plan: RetirementPlan,
        year: Int,
    ): SuperCard? {
        if (!SuperBalance.isSuper(plan.id)) return null
        val current = AuSuper.planYear(today)
        val claimable = year in current - 1..current
        if (history.load != HistoryLoad.LOADED) return SuperCard(null, history.load, claimable)
        val balances = liveAccounts.associate { it.id to it.balanceMinor }
        val rates = ConversionRates(currencies.accountCurrencies, currencies.rates)
        val balance = SuperBalance.forYear(year, profiles, balances, movements, history.startDates, rates)
        val inDollars = movementsIn(AuSuper.currency, movements, currencies.accountCurrencies, currencies.rates).movements
        val superYear = SuperYear(balance, SuperYear.personal(year, profiles, inDollars), SuperYear.claim(year, profiles))
        return SuperCard(superYear, HistoryLoad.LOADED, claimable)
    }

    /** [plan]'s room in [year], within what's left of an allowance it also counts toward, and what a super card shares. */
    fun room(
        plan: RetirementPlan,
        profile: RetirementProfile,
        year: Int,
        years: Map<Int, YearMovements>,
    ): Pair<PlanYearRoom, SuperCard?> {
        val card = superCard(plan, year)
        val own = RetirementRoom.forYear(plan, profile, year, years, plan.planYear(today), status, yearlySalary, card?.year)
        return RetirementRoom.within(own, sharedRoom(plan, year)) to card
    }

    /** What's left in [year] of the allowance [plan]'s payments also count toward, such as the ISA allowance for a Lifetime ISA. */
    private fun sharedRoom(
        plan: RetirementPlan,
        year: Int,
    ): PlanYearRoom? {
        val shared = plan.countsToward?.let(RetirementPlans::byId) ?: return null
        val profile = profiles.firstOrNull { it.planId == shared.id } ?: return null
        val linked = listOf(profile) + profiles.filter { RetirementPlans.byId(it.planId)?.usesRoomOf(shared.id) == true }
        return room(shared, profile, year, totals(shared, profile, linked).first).first
    }

    /** The currency [plan]'s amounts are in: its own, or the first linked account's or budget's for a plan without one. */
    fun currencyOf(
        plan: RetirementPlan,
        profile: RetirementProfile,
    ): String = plan.currencyIn(currencies.accountCurrencies[profile.accountIds.firstOrNull()] ?: currencies.budgetCurrency)

    /**
     * Yearly totals across the accounts of [linked] in [profile]'s plan currency, counting an account shared by two plans once,
     * and the currencies left out because they have no rate.
     */
    fun totals(
        plan: RetirementPlan,
        profile: RetirementProfile,
        linked: List<RetirementProfile>,
    ): Pair<Map<Int, YearMovements>, List<String>> {
        val ids = linked.flatMap { it.accountIds }
        val converted =
            movementsIn(
                currencyOf(plan, profile),
                movements.filterKeys { it in ids },
                plan.accountCurrencies(ids, currencies.budgetCurrency, currencies.accountCurrencies),
                currencies.rates,
            )
        val years = RetirementContributions.acrossAccounts(plan, ids, converted.movements, planAccounts, ukPayees)
        return years to converted.missingRates.sorted()
    }
}

/** One country's heading and its plans; plans that share another's room are folded into that plan's card. */
@Composable
private fun RegionPlans(
    region: Region,
    regionProfiles: List<RetirementProfile>,
    livesOutside: Boolean,
    context: PlanContext,
) {
    val palette = tandemPalette
    Flagged(region, TandemTypography.caption) {
        Text(region.displayName().uppercase(), color = palette.muted, fontSize = TandemTypography.caption)
    }
    if (livesOutside) {
        InlineMessage(stringResource(Res.string.retirement_not_living_here), InlineMessageKind.INFO)
    }
    val profiles = context.profiles
    val setUp = profiles.map { it.planId }.toSet()
    regionProfiles.filter { RetirementPlans.byId(it.planId)?.sharesRoomWith !in setUp }.forEach { profile ->
        val plan = RetirementPlans.byId(profile.planId)!!
        val sharing = profiles.filter { RetirementPlans.byId(it.planId)?.usesRoomOf(plan.id) == true }
        val accountName =
            profile.accountIds
                .mapNotNull { id ->
                    context.liveAccounts
                        .firstOrNull { it.id == id }
                        ?.name
                        ?.let { maskedName(it) }
                }.takeIf { it.isNotEmpty() }
                ?.joinToString(", ")
        val (years, missingRates) = context.totals(plan, profile, listOf(profile) + sharing)
        PlanCard(
            plan,
            profile,
            accountName,
            context.yearFor(plan),
            years,
            context,
            sharedWith = sharing.mapNotNull { RetirementPlans.byId(it.planId) },
            missingRates = missingRates,
        )
    }
}

/** A plan year as people write it: the calendar year, or a financial year such as FY 2026–27. */
internal fun planYearLabel(
    plan: RetirementPlan,
    year: Int,
): UiText =
    if (plan.yearStartMonth == 1) {
        year.toString().asUiText()
    } else {
        uiText(Res.string.retirement_financial_year, year.toString(), ((year + 1) % YEARS_PER_CENTURY).toString().padStart(2, '0'))
    }

@Composable
private fun PlanCard(
    plan: RetirementPlan,
    profile: RetirementProfile,
    accountName: String?,
    year: Int,
    years: Map<Int, YearMovements>,
    context: PlanContext,
    sharedWith: List<RetirementPlan>,
    missingRates: List<String>,
) {
    val palette = tandemPalette
    val lookup = plan.limitFor(year)
    val custom = year in profile.limitOverrides
    val (result, superCard) = context.room(plan, profile, year, years)
    val change = profile.limitChange(plan, year, context.status)?.takeUnless { custom || result.carriesForward }
    val yours = result.yoursMinor
    val employer = result.employerMinor
    val label = planYearLabel(plan, year).resolve()

    fun money(minor: Long) = if (context.hideAmounts) HIDDEN_AMOUNT else planMoney(minor, context.currencyOf(plan, profile))
    val pay = RetirementRoom.k401Pay(profile, context.yearlySalary)
    val status = RoomStatus.of(plan, profile, year, result, pay?.minor)
    SectionCard(
        plan.displayName,
        linkedAccountText(accountName),
    ) {
        SectionCardBody {
            Text(planYearDates(plan, year), color = palette.muted, fontSize = TandemTypography.caption)
            val showsRoom = (!plan.entersOwnLimits || custom) && (superCard == null || superCard.load == HistoryLoad.LOADED)
            PlanRoomStatus(status, roomFigures(plan, result, status, label, ::money).takeIf { showsRoom })
            if (change != null && status.showsLimit()) LimitReasonNote(change, profile.sharePercent)
            PutInLine(accountName, yours, employer, ::money)
            MissingRatesMessage(missingRates)
            LimitSourceNote(plan, lookup, custom, label)
            if (plan == K401) EmployerMatchStatus(year, profile, yours, ::money) { context.navigation.open(AppRoute.RETIREMENT_MATCH) }
            PlanRoomNotes(plan, result.carriesForward && !custom, sharedWith.map { it.displayName }) {
                context.navigation.open(AppRoute.RRSP_ROOM)
            }
            RegionPlanNotes(plan, profile, year, result, custom, pay, Sipp in sharedWith, superCard, ::money) {
                context.navigation.open(AppRoute.RETIREMENT_LIMITS)
            }
            PlanSpouseNote(plan, context.status, year)
            if (plan == K401) {
                val asOf = if (year == yearOf(context.today).toInt()) context.today else "$year-12-31"
                VestingStatus(profile.match, asOf, RetirementRoom.employerThrough(years, year), ::money)
            }
        }
    }
}

/** Whole-unit amounts in the plan's own currency, grouped the way that country writes them. */
internal fun planMoney(
    minor: Long,
    currency: String,
): String {
    val digits = (kotlin.math.abs(minor) / HUNDREDTHS_PER_UNIT).toString()
    val grouped =
        if (currency == INR_CURRENCY_CODE && digits.length > 3) {
            digits
                .dropLast(3)
                .reversed()
                .chunked(2)
                .joinToString(",")
                .reversed() + "," + digits.takeLast(3)
        } else {
            digits
                .reversed()
                .chunked(3)
                .joinToString(",")
                .reversed()
        }
    return (if (minor < 0) "-" else "") + (planCurrencySymbol(currency) ?: "$currency ") + grouped
}
