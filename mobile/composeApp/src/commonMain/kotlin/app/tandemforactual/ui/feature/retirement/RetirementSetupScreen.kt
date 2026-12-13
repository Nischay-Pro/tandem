@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.displayName
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.regionNames
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.buttons.SetupPrimaryButton
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.inputs.ToggleFilterPills
import app.tandemforactual.ui.design.rows.FlagTile
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.templates.OnboardingLayout
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemFadeEnter
import app.tandemforactual.ui.design.theme.tandemFadeExit
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.common_back
import app.tandemforactual.ui.generated.resources.retirement_advanced
import app.tandemforactual.ui.generated.resources.retirement_optional
import app.tandemforactual.ui.generated.resources.retirement_setup_about_you
import app.tandemforactual.ui.generated.resources.retirement_setup_about_you_detail
import app.tandemforactual.ui.generated.resources.retirement_setup_birth_year
import app.tandemforactual.ui.generated.resources.retirement_setup_browse_countries
import app.tandemforactual.ui.generated.resources.retirement_setup_connect_bank_sync
import app.tandemforactual.ui.generated.resources.retirement_setup_connect_it
import app.tandemforactual.ui.generated.resources.retirement_setup_countries_detail
import app.tandemforactual.ui.generated.resources.retirement_setup_countries_title
import app.tandemforactual.ui.generated.resources.retirement_setup_country_detail
import app.tandemforactual.ui.generated.resources.retirement_setup_country_title
import app.tandemforactual.ui.generated.resources.retirement_setup_family
import app.tandemforactual.ui.generated.resources.retirement_setup_find_country
import app.tandemforactual.ui.generated.resources.retirement_setup_find_country_placeholder
import app.tandemforactual.ui.generated.resources.retirement_setup_finish
import app.tandemforactual.ui.generated.resources.retirement_setup_health_coverage
import app.tandemforactual.ui.generated.resources.retirement_setup_hide_countries
import app.tandemforactual.ui.generated.resources.retirement_setup_just_me
import app.tandemforactual.ui.generated.resources.retirement_setup_no_country
import app.tandemforactual.ui.generated.resources.retirement_setup_not_in_actual
import app.tandemforactual.ui.generated.resources.retirement_setup_step
import app.tandemforactual.ui.generated.resources.retirement_setup_suggested
import app.tandemforactual.ui.generated.resources.retirement_setup_tracked_as
import app.tandemforactual.ui.generated.resources.retirement_setup_tracked_detail
import app.tandemforactual.ui.generated.resources.setup_continue
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings2
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private sealed interface SetupStep {
    data object Countries : SetupStep

    data class Country(
        val region: Region,
    ) : SetupStep

    data object AboutYou : SetupStep
}

/** Asks where you live, which accounts you have in each country and where Actual tracks them, then a little about you. */
@Composable
internal fun RetirementSetupScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
) {
    val submit = rememberSubmitOnce()
    val existing = mobileSession.planning.retirementProfiles.associateBy { it.planId }
    val regions = remember { mutableStateListOf<Region>().apply { addAll(savedRegions(mobileSession.planning.settings.regions)) } }
    val chosen =
        remember {
            mutableStateMapOf<String, List<String>>().apply {
                existing.forEach { (id, profile) ->
                    put(id, profile.accountIds)
                }
            }
        }
    val thisYear = yearOf(platformTodayIsoDate()).toInt()
    val about = remember { AboutYouAnswers(existing, mobileSession.planning.maritalStatus, thisYear) }
    var stepIndex by remember { mutableStateOf(0) }
    val steps = listOf(SetupStep.Countries) + regions.map { SetupStep.Country(it) } + SetupStep.AboutYou
    val step = steps[stepIndex.coerceIn(0, steps.lastIndex)]
    val lived =
        mobileSession.planning.jurisdictionPeriods
            .sortedByDescending { it.isCurrent }
            .map { it.region }
    val accounts = liveAccounts.filter { !it.closed }.sortedByDescending { it.offBudget }
    val palette = tandemPalette
    val stepLabel = stringResource(Res.string.retirement_setup_step, stepIndex + 1, steps.size)
    OnboardingLayout(
        content = {
            Text(stepLabel, color = palette.muted, fontSize = TandemTypography.label)
            val reduce = tandemReduceMotion
            AnimatedContent(step, transitionSpec = {
                tandemFadeEnter(reduce) togetherWith tandemFadeExit(reduce)
            }, label = "retirement-step") { current ->
                Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                    when (current) {
                        SetupStep.Countries -> {
                            CountriesStep(regions, lived, state.budgetCurrencyCode)
                        }

                        is SetupStep.Country -> {
                            CountryStep(current.region, accounts, chosen, navigation)
                        }

                        SetupStep.AboutYou -> {
                            AboutYouStep(about, needsFamilyCoverage(chosen.keys), Region.US in regions, Hsa.id in chosen)
                        }
                    }
                }
            }
        },
        actions = {
            RetirementSetupActions(
                isLastStep = step == SetupStep.AboutYou,
                enabled = step != SetupStep.Countries || regions.isNotEmpty(),
                saving = submit.running,
                showBack = stepIndex > 0,
                onContinue = { stepIndex++ },
                onBack = { stepIndex-- },
            ) {
                val profiles = setupProfiles(chosen, regions, existing, about)
                submit.attempt {
                    val saved =
                        mobileSession.planning.saveRetirementSetup(state.selectedBudgetId, regions.map { it.name }, profiles, about.status)
                    if (saved) navigation.back()
                }
            }
        },
    )
}

/** The birth year an earlier setup worked out, or blank. */
private fun savedBirthYear(profiles: Collection<RetirementProfile>): String =
    profiles
        .firstNotNullOfOrNull { it.birthYear }
        ?.toString()
        .orEmpty()

/** Continue or finish, plus back once past the first step. */
@Composable
private fun RetirementSetupActions(
    isLastStep: Boolean,
    enabled: Boolean,
    saving: Boolean,
    showBack: Boolean,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    onFinish: () -> Unit,
) {
    SetupPrimaryButton(
        stringResource(if (isLastStep) Res.string.retirement_setup_finish else Res.string.setup_continue),
        enabled = enabled && !saving,
        loading = saving,
    ) {
        if (!isLastStep) {
            onContinue()
            return@SetupPrimaryButton
        }
        onFinish()
    }
    if (showBack) SecondaryButton(stringResource(Res.string.common_back), Modifier.fillMaxWidth()) { onBack() }
}

private fun savedRegions(codes: List<String>): List<Region> = codes.mapNotNull { code -> Region.entries.firstOrNull { it.name == code } }

private fun needsFamilyCoverage(planIds: Set<String>): Boolean =
    planIds.any { id -> RetirementPlans.byId(id)?.limits?.any { it.familyMinor != null } == true }

/** What the last step asks: birth year, health coverage, marital status and your share of an HSA family limit. */
private class AboutYouAnswers(
    existing: Map<String, RetirementProfile>,
    status: MaritalStatus?,
    private val thisYear: Int,
) {
    var birthYear by mutableStateOf(savedBirthYear(existing.values))
    var family by mutableStateOf(existing.values.any { it.family })
    var status by mutableStateOf(status)
    var hsaShare by mutableStateOf((existing[Hsa.id]?.familySharePercent ?: RetirementPlan.EVEN_SHARE).toString())

    val validBirthYear: Int? get() = birthYear.toIntOrNull()?.takeIf { it in 1900..thisYear }

    /** True when a spouse shares the HSA family limit, so the split is asked. */
    val sharesFamilyLimit: Boolean get() = family && status != null && status != MaritalStatus.SINGLE
}

private fun setupProfiles(
    chosen: Map<String, List<String>>,
    regions: List<Region>,
    existing: Map<String, RetirementProfile>,
    answers: AboutYouAnswers,
): List<RetirementProfile> {
    val inRegions = chosen.filterKeys { id -> RetirementPlans.byId(id)?.region in regions }
    return inRegions.map { (id, accountIds) ->
        val profile = existing[id] ?: RetirementProfile(id)
        val share =
            if (id == Hsa.id) parsedShare(answers.hsaShare)?.takeIf { it != RetirementPlan.EVEN_SHARE } else profile.familySharePercent
        profile.copy(
            accountIds = accountIds,
            birthYear = answers.validBirthYear,
            family = answers.family,
            familySharePercent = share,
        )
    }
}

/** Picks every country the person has retirement accounts in: chosen ones, a few suggestions, and search for the rest. */
@Composable
private fun CountriesStep(
    regions: MutableList<Region>,
    lived: List<Region>,
    currencyCode: String,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var browsing by rememberSaveable { mutableStateOf(false) }
    val available = RetirementPlans.regions
    val toggle: (Region) -> Unit = { region -> if (region in regions) regions.remove(region) else regions.add(region) }
    Heading(stringResource(Res.string.retirement_setup_countries_title))
    BodyText(stringResource(Res.string.retirement_setup_countries_detail))
    regions.forEach { CountryCard(it, true, toggle) }
    TextFieldCard(
        stringResource(Res.string.retirement_setup_find_country),
        query,
        { query = it },
        TextFieldOptions(placeholder = stringResource(Res.string.retirement_setup_find_country_placeholder), leadingIcon = Lucide.Search),
    )
    val names = regionNames()
    if (query.isNotBlank()) {
        val found = searchRegions(available, query, names::getValue)
        if (found.isEmpty()) {
            BodyText(
                stringResource(Res.string.retirement_setup_no_country, query.trim()),
            )
        }
        found.forEach { CountryCard(it, it in regions, toggle) }
        return
    }
    val suggested = suggestedRegions(available, lived, currencyCode, regions)
    if (suggested.isNotEmpty()) SetupLabel(stringResource(Res.string.retirement_setup_suggested))
    suggested.forEach { CountryCard(it, false, toggle) }
    val rest = available.filter { it !in regions && it !in suggested }
    if (rest.isEmpty()) return
    SecondaryButton(
        when {
            browsing -> stringResource(Res.string.retirement_setup_hide_countries)
            else -> pluralStringResource(Res.plurals.retirement_setup_browse_countries, rest.size, rest.size)
        },
        Modifier.fillMaxWidth(),
    ) {
        browsing = !browsing
    }
    if (browsing) rest.forEach { CountryCard(it, false, toggle) }
}

@Composable
private fun CountryCard(
    region: Region,
    picked: Boolean,
    toggle: (Region) -> Unit,
) {
    CheckCard(
        region.displayName(),
        RetirementPlans.forRegion(region).filterNot { it.advanced }.joinToString(", ") { it.displayName },
        picked,
        leading = { FlagTile(region.flagCode, Lucide.Globe) },
    ) {
        toggle(region)
    }
}

@Composable
private fun SetupLabel(text: String) {
    Text(
        text,
        Modifier.semantics { heading() },
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = TandemTypography.eyebrowLetterSpacing,
    )
}

/** Picks the retirement accounts held in one country. */
@Composable
private fun CountryStep(
    region: Region,
    accounts: List<LiveAccountSummary>,
    chosen: MutableMap<String, List<String>>,
    navigation: AppNavigation,
) {
    Flagged(region, TandemTypography.pageTitle) { Heading(stringResource(Res.string.retirement_setup_country_title, region.displayName())) }
    BodyText(stringResource(Res.string.retirement_setup_country_detail))
    val (advanced, common) = RetirementPlans.forRegion(region).partition { it.advanced }
    common.forEach { PlanChoice(it, accounts, chosen, navigation) }
    if (advanced.isEmpty()) return
    var showAdvanced by remember(region) { mutableStateOf(advanced.any { chosen.containsKey(it.id) }) }
    AdvancedToggle(advanced.joinToString(", ") { it.displayName }, showAdvanced) { showAdvanced = !showAdvanced }
    if (showAdvanced) advanced.forEach { PlanChoice(it, accounts, chosen, navigation) }
}

@Composable
private fun PlanChoice(
    plan: RetirementPlan,
    accounts: List<LiveAccountSummary>,
    chosen: MutableMap<String, List<String>>,
    navigation: AppNavigation,
) {
    val picked = chosen.containsKey(plan.id)
    CheckCard(plan.displayName, stringResource(plan.descriptionResource), picked) {
        if (picked) {
            chosen.remove(plan.id)
        } else {
            chosen[plan.id] = listOfNotNull(accounts.firstOrNull { plan.matchesAccount(it.name) }?.id)
        }
    }
    if (picked) TrackedAccountPicker(plan.id, accounts, chosen, navigation)
}

/** Shows or hides the less common plans behind a settings gear. */
@Composable
private fun AdvancedToggle(
    names: String,
    open: Boolean,
    onToggle: () -> Unit,
) {
    val palette = tandemPalette
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TandemLayout.listRowMinHeight)
            .clip(RoundedCornerShape(TandemShapes.large))
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Icon(Lucide.Settings2, null, Modifier.size(TandemIconSize.medium), tint = palette.muted)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.retirement_advanced),
                color = palette.text,
                fontSize = TandemTypography.action,
                fontWeight = FontWeight.Medium,
            )
            Text(names, color = palette.muted, fontSize = TandemTypography.compactBody)
        }
        Icon(if (open) Lucide.ChevronUp else Lucide.ChevronDown, null, Modifier.size(TandemIconSize.medium), tint = palette.muted)
    }
}

/** Chooses the Actual accounts that track a retirement account, such as two TFSAs at different banks, or offers to connect one. */
@Composable
private fun TrackedAccountPicker(
    planId: String,
    accounts: List<LiveAccountSummary>,
    chosen: MutableMap<String, List<String>>,
    navigation: AppNavigation,
) {
    val palette = tandemPalette
    Column(
        Modifier.padding(start = TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(stringResource(Res.string.retirement_setup_tracked_as), color = palette.muted, fontSize = TandemTypography.label)
        if (accounts.size > 1) {
            Text(stringResource(Res.string.retirement_setup_tracked_detail), color = palette.muted, fontSize = TandemTypography.label)
        }
        val linked = chosen[planId].orEmpty()
        ToggleFilterPills(
            listOf<Pair<String?, String>>(null to stringResource(Res.string.retirement_setup_not_in_actual)) +
                accounts.map { it.id to it.name },
            linked.ifEmpty { listOf(null) }.toSet(),
        ) { id ->
            chosen[planId] =
                when {
                    id == null -> emptyList()
                    id in linked -> linked - id
                    else -> linked + id
                }
        }
        if (linked.isEmpty()) {
            Text(
                stringResource(Res.string.retirement_setup_connect_bank_sync),
                color = palette.muted,
                fontSize = TandemTypography.label,
            )
            SecondaryButton(stringResource(Res.string.retirement_setup_connect_it)) { navigation.open(AppRoute.BANK_CONNECTIONS) }
        }
    }
}

/** Asks for the person's birth year, marital status and, when a plan needs it, their health coverage. */
@Composable
private fun AboutYouStep(
    answers: AboutYouAnswers,
    showFamily: Boolean,
    filingStatus: Boolean,
    hasHsa: Boolean,
) {
    val palette = tandemPalette
    Heading(stringResource(Res.string.retirement_setup_about_you))
    BodyText(stringResource(Res.string.retirement_setup_about_you_detail))
    TextFieldCard(
        stringResource(Res.string.retirement_setup_birth_year),
        answers.birthYear,
        { answers.birthYear = it.filter(Char::isDigit).take(YEAR_LENGTH) },
        TextFieldOptions(
            placeholder = stringResource(Res.string.retirement_optional),
            keyboardOptions =
                androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                ),
        ),
    )
    if (showFamily) {
        Text(stringResource(Res.string.retirement_setup_health_coverage), color = palette.muted, fontSize = TandemTypography.label)
        FilterPills(
            listOf(
                false to stringResource(Res.string.retirement_setup_just_me),
                true to stringResource(Res.string.retirement_setup_family),
            ),
            answers.family,
            { answers.family = it },
        )
    }
    MaritalStatusFields(
        status = answers.status,
        onStatusChange = { answers.status = it },
        filingStatus = filingStatus,
        showHsaShare = hasHsa && answers.sharesFamilyLimit,
        hsaShare = answers.hsaShare,
        onHsaShareChange = { answers.hsaShare = it },
    )
}

@Composable
private fun CheckCard(
    title: String,
    detail: String,
    checked: Boolean,
    leading: (@Composable () -> Unit)? = null,
    onToggle: () -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.large)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TandemLayout.listRowMinHeight)
            .clip(shape)
            .background(if (checked) palette.accentSurface else palette.surface)
            .border(1.dp, if (checked) palette.accent else palette.outline, shape)
            .toggleable(value = checked, role = Role.Checkbox) { onToggle() }
            .padding(TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.text, fontSize = TandemTypography.action, fontWeight = FontWeight.SemiBold)
            Text(detail, color = palette.muted, fontSize = TandemTypography.compactBody)
        }
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (checked) palette.accent else palette.raised),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Lucide.Check, null, Modifier.size(TandemIconSize.small), tint = palette.accentContent)
        }
    }
}
