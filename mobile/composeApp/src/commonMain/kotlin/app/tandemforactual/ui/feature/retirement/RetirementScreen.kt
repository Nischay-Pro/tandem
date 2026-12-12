@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.ConversionRates
import app.tandemforactual.data.planning.JurisdictionTimeline
import app.tandemforactual.data.planning.PlanYearRoom
import app.tandemforactual.data.planning.RetirementContributions
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementProgress
import app.tandemforactual.data.planning.RetirementRoom
import app.tandemforactual.data.planning.Salary
import app.tandemforactual.data.planning.SuperBalance
import app.tandemforactual.data.planning.SuperYear
import app.tandemforactual.data.planning.UkPensionPayees
import app.tandemforactual.data.planning.UkReliefSetting
import app.tandemforactual.data.planning.YearMovements
import app.tandemforactual.data.planning.movementsIn
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.de.retirement.riester.Riester
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.displayName
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.retirementTargets
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_set_up
import app.tandemforactual.ui.generated.resources.retirement_advanced
import app.tandemforactual.ui.generated.resources.retirement_birth_year_notice
import app.tandemforactual.ui.generated.resources.retirement_change_accounts
import app.tandemforactual.ui.generated.resources.retirement_empty_detail
import app.tandemforactual.ui.generated.resources.retirement_empty_title
import app.tandemforactual.ui.generated.resources.retirement_financial_year
import app.tandemforactual.ui.generated.resources.retirement_from_you_and_employer
import app.tandemforactual.ui.generated.resources.retirement_limits_note
import app.tandemforactual.ui.generated.resources.retirement_limits_unpublished
import app.tandemforactual.ui.generated.resources.retirement_link_account
import app.tandemforactual.ui.generated.resources.retirement_linked_to
import app.tandemforactual.ui.generated.resources.retirement_match_on_track
import app.tandemforactual.ui.generated.resources.retirement_match_set_up
import app.tandemforactual.ui.generated.resources.retirement_match_still_available
import app.tandemforactual.ui.generated.resources.retirement_no_account_linked
import app.tandemforactual.ui.generated.resources.retirement_not_living_here
import app.tandemforactual.ui.generated.resources.retirement_put_in
import app.tandemforactual.ui.generated.resources.retirement_room_fhsa_own
import app.tandemforactual.ui.generated.resources.retirement_room_left
import app.tandemforactual.ui.generated.resources.retirement_room_rrsp_own
import app.tandemforactual.ui.generated.resources.retirement_room_rrsp_work_out
import app.tandemforactual.ui.generated.resources.retirement_room_tfsa_add
import app.tandemforactual.ui.generated.resources.retirement_room_tfsa_own
import app.tandemforactual.ui.generated.resources.retirement_shared_room
import app.tandemforactual.ui.generated.resources.retirement_using_your_limit
import app.tandemforactual.ui.generated.resources.retirement_vested_so_far
import app.tandemforactual.ui.generated.resources.retirement_vested_so_far_until
import app.tandemforactual.ui.generated.resources.retirement_your_limit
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
    val palette = tandemPalette
    if (profiles.isEmpty()) {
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
        return
    }
    val today = platformTodayIsoDate()
    val currentYear = today.take(4).toInt()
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
        if (profiles.any { it.needsBirthYear }) BirthYearNotice { navigation.open(AppRoute.RETIREMENT_SETUP) }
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
                RegionPlans(region, regionProfiles, JurisdictionTimeline.livesOutside(periods, region, today.take(7)), context)
            }
        RetirementLink(Res.string.retirement_change_accounts, Lucide.Settings2) { navigation.open(AppRoute.RETIREMENT_SETUP) }
        RetirementLink(Res.string.retirement_advanced, Lucide.Settings) { navigation.open(AppRoute.RETIREMENT_LIMITS) }
        PublicPensionsSummary(mobileSession, currencies.budgetCurrency, state.privacyModeEnabled) {
            navigation.open(AppRoute.PUBLIC_PENSIONS)
        }
        RetirementLink(Res.string.route_relocation, Lucide.Plane) { navigation.open(AppRoute.RELOCATION) }
        Text(
            stringResource(Res.string.retirement_limits_note),
            color = palette.muted,
            fontSize = TandemTypography.label,
        )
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
    return RetirementProgress.targetsSalaryIn(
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

/** Asks for a birth year once, for ages saved before Tandem kept birth years. */
@Composable
private fun BirthYearNotice(onOpen: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.control))
            .clickable(role = Role.Button, onClick = onOpen),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            stringResource(Res.string.retirement_birth_year_notice),
            color = tandemPalette.warning,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.Medium,
        )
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
    Text(region.displayName().uppercase(), color = palette.muted, fontSize = TandemTypography.caption)
    if (livesOutside) {
        Text(
            stringResource(Res.string.retirement_not_living_here),
            color = palette.muted,
            fontSize = TandemTypography.label,
        )
    }
    val profiles = context.profiles
    val setUp = profiles.map { it.planId }.toSet()
    regionProfiles.filter { RetirementPlans.byId(it.planId)?.sharesRoomWith !in setUp }.forEach { profile ->
        val plan = RetirementPlans.byId(profile.planId)!!
        val sharing = profiles.filter { RetirementPlans.byId(it.planId)?.usesRoomOf(plan.id) == true }
        val accountName =
            profile.accountIds
                .mapNotNull { id -> context.liveAccounts.firstOrNull { it.id == id }?.name }
                .takeIf { it.isNotEmpty() }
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
        uiText(Res.string.retirement_financial_year, year.toString(), ((year + 1) % 100).toString().padStart(2, '0'))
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
    SectionCard(
        plan.displayName,
        accountName?.let { stringResource(Res.string.retirement_linked_to, it) } ?: stringResource(Res.string.retirement_no_account_linked),
    ) {
        Column(
            Modifier.padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            Text(planYearDates(plan, year), color = palette.muted, fontSize = TandemTypography.caption)
            if ((!plan.entersOwnLimits || custom) && (superCard == null || superCard.load == HistoryLoad.LOADED)) {
                PlanRoomHeader(label, money(result.roomMinor), money(result.allowanceMinor))
                ProgressBar(RetirementRoom.barUsed(plan, result).toFloat() / result.allowanceMinor.coerceAtLeast(1), palette.accent)
            }
            if (change != null) LimitReasonNote(change, profile.sharePercent)
            Text(
                when {
                    accountName == null -> stringResource(Res.string.retirement_link_account)
                    employer > 0 -> stringResource(Res.string.retirement_from_you_and_employer, money(yours), money(employer))
                    else -> stringResource(Res.string.retirement_put_in, money(yours))
                },
                color = palette.muted,
                fontSize = TandemTypography.caption,
            )
            MissingRatesMessage(missingRates)
            if (custom) {
                Text(
                    stringResource(Res.string.retirement_using_your_limit, label),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            } else if (!lookup.published && !plan.entersOwnLimits) {
                Text(
                    stringResource(Res.string.retirement_limits_unpublished, label, planYearLabel(plan, lookup.limit.year).resolve()),
                    color = palette.warning,
                    fontSize = TandemTypography.caption,
                )
            }
            if (plan == K401) EmployerMatchStatus(year, profile, yours, ::money) { context.navigation.open(AppRoute.RETIREMENT_MATCH) }
            PlanRoomNotes(plan, result.carriesForward && !custom, sharedWith.map { it.displayName }) {
                context.navigation.open(AppRoute.RRSP_ROOM)
            }
            val pay = RetirementRoom.k401Pay(profile, context.yearlySalary)
            RegionPlanNotes(plan, profile, year, result, custom, pay, Sipp in sharedWith, superCard, ::money) {
                context.navigation.open(AppRoute.RETIREMENT_LIMITS)
            }
            spouseNote(plan, context.status)?.let { note ->
                val minimum = planMoney(Riester.spouseMinimumMinor(year), Riester.currency)
                Text(stringResource(note, minimum), color = palette.muted, fontSize = TandemTypography.caption)
            }
            if (plan == K401) {
                val asOf = if (year == context.today.take(4).toInt()) context.today else "$year-12-31"
                VestingStatus(profile.match, asOf, RetirementRoom.employerThrough(years, year), ::money)
            }
        }
    }
}

@Composable
private fun PlanRoomHeader(
    label: String,
    room: String,
    allowance: String,
) {
    val palette = tandemPalette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.retirement_room_left, label), color = palette.muted, fontSize = TandemTypography.label)
            Text(
                room,
                color = palette.text,
                fontSize = TandemTypography.cardTitle,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(stringResource(Res.string.retirement_your_limit), color = palette.muted, fontSize = TandemTypography.label)
            Text(
                allowance,
                color = palette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** Whether the full 401(k) employer match is on track, tapping through to edit the match. */
@Composable
private fun EmployerMatchStatus(
    year: Int,
    profile: RetirementProfile,
    yours: Long,
    money: (Long) -> String,
    onEditMatch: () -> Unit,
) {
    val palette = tandemPalette
    val match = profile.match
    val salary = profile.salaryMinor
    val result = if (match != null && salary != null) K401.match(year, profile.ageIn(year), salary, yours, match) else null
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.control))
            .clickable(role = Role.Button, onClick = onEditMatch),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            when {
                result == null -> stringResource(Res.string.retirement_match_set_up)
                result.missedMinor > 0 -> stringResource(Res.string.retirement_match_still_available, money(result.missedMinor))
                else -> stringResource(Res.string.retirement_match_on_track)
            },
            color =
                when {
                    result == null -> palette.accent
                    result.missedMinor > 0 -> palette.warning
                    else -> palette.positive
                },
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** Which plans share this room, and for RRSP, TFSA and FHSA, a link to enter the room CRA shows. */
@Composable
private fun PlanRoomNotes(
    plan: RetirementPlan,
    ownRoom: Boolean,
    sharedWith: List<String>,
    onEditRoom: () -> Unit,
) {
    val palette = tandemPalette
    if (sharedWith.isNotEmpty()) {
        Text(
            stringResource(Res.string.retirement_shared_room, sharedWith.joinToString()),
            color = palette.muted,
            fontSize = TandemTypography.caption,
        )
    }
    val rrspRoom = plan == Rrsp || plan.sharesRoomWith == Rrsp.id
    val prompt =
        when {
            rrspRoom && ownRoom -> stringResource(Res.string.retirement_room_rrsp_own)
            rrspRoom -> stringResource(Res.string.retirement_room_rrsp_work_out)
            plan == Tfsa && ownRoom -> stringResource(Res.string.retirement_room_tfsa_own)
            plan == Tfsa -> stringResource(Res.string.retirement_room_tfsa_add)
            plan == Fhsa && ownRoom -> stringResource(Res.string.retirement_room_fhsa_own)
            else -> null
        } ?: return
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.control))
            .clickable(role = Role.Button, onClick = onEditRoom),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            prompt,
            color = palette.accent,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** How much of the employer's money, from every year so far, is yours yet when the match vests over time. */
@Composable
private fun VestingStatus(
    match: EmployerMatch?,
    asOf: String,
    employerMinor: Long,
    money: (Long) -> String,
) {
    if (employerMinor <= 0) return
    val vested = match?.vestedBasisPoints(asOf)?.takeIf { it < 10_000 } ?: return
    val fully = match.fullyVestedMonth?.let { formatMonth(it.take(4).toInt(), it.substring(5, 7).toInt()) }
    Text(
        if (fully == null) {
            stringResource(Res.string.retirement_vested_so_far, money(employerMinor * vested / 10_000), money(employerMinor))
        } else {
            stringResource(Res.string.retirement_vested_so_far_until, money(employerMinor * vested / 10_000), money(employerMinor), fully)
        },
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
    )
}

/** Whole-unit amounts in the plan's own currency, grouped the way that country writes them. */
internal fun planMoney(
    minor: Long,
    currency: String,
): String {
    val digits = (kotlin.math.abs(minor) / 100).toString()
    val grouped =
        if (currency == "INR" && digits.length > 3) {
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
