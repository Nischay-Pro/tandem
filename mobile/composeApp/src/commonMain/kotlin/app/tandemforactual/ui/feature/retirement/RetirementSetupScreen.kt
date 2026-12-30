@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.ui.core.EARLIEST_TYPED_YEAR
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.SetupPrimaryButton
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.templates.FieldProblem
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.NumberKeypadState
import app.tandemforactual.ui.design.templates.OnboardingLayout
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.rememberFieldProblem
import app.tandemforactual.ui.design.templates.wholeSpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemFadeEnter
import app.tandemforactual.ui.design.theme.tandemFadeExit
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.common_back
import app.tandemforactual.ui.generated.resources.retirement_optional
import app.tandemforactual.ui.generated.resources.retirement_setup_about_you
import app.tandemforactual.ui.generated.resources.retirement_setup_about_you_detail
import app.tandemforactual.ui.generated.resources.retirement_setup_birth_year
import app.tandemforactual.ui.generated.resources.retirement_setup_birth_year_range
import app.tandemforactual.ui.generated.resources.retirement_setup_family
import app.tandemforactual.ui.generated.resources.retirement_setup_finish
import app.tandemforactual.ui.generated.resources.retirement_setup_health_coverage
import app.tandemforactual.ui.generated.resources.retirement_setup_just_me
import app.tandemforactual.ui.generated.resources.retirement_setup_step
import app.tandemforactual.ui.generated.resources.setup_continue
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
    val chosen = rememberChosenAccounts(existing)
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
    val stepLabel = stringResource(Res.string.retirement_setup_step, stepIndex + 1, setupStepCount(regions.size))
    val problem = rememberFieldProblem()
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        OnboardingLayout(
            content = {
                Text(stepLabel, color = palette.muted, fontSize = TandemTypography.label)
                val reduce = tandemReduceMotion
                AnimatedContent(step, transitionSpec = {
                    tandemFadeEnter(reduce) togetherWith tandemFadeExit(reduce)
                }, label = "retirement-step") { current ->
                    SetupStepContent(current, regions, lived, accounts, chosen, navigation, about, state.budgetCurrencyCode, problem)
                }
            },
            actions = {
                NumberKeypadSlot()
                RetirementSetupActions(
                    isLastStep = step == SetupStep.AboutYou,
                    enabled = step != SetupStep.Countries || regions.isNotEmpty(),
                    saving = submit.running,
                    showBack = stepIndex > 0,
                    onContinue = { if (keypad.commit()) stepIndex++ },
                    onBack = { stepIndex-- },
                ) {
                    if (!keypad.commit() || about.refuseBirthYear(problem, keypad)) return@RetirementSetupActions
                    val profiles = setupProfiles(chosen, regions, existing, about)
                    submit.attempt {
                        val saved =
                            mobileSession.finishing(state.selectedBudgetId) { budget ->
                                mobileSession.planning.saveRetirementSetup(
                                    budget,
                                    regions.map { it.name },
                                    profiles,
                                    about.status,
                                )
                            }
                        if (saved) navigation.back()
                    }
                }
            },
        )
    }
}

@Composable
private fun SetupStepContent(
    step: SetupStep,
    regions: MutableList<Region>,
    lived: List<Region>,
    accounts: List<LiveAccountSummary>,
    chosen: MutableMap<String, List<String>>,
    navigation: AppNavigation,
    about: AboutYouAnswers,
    budgetCurrency: String,
    problem: FieldProblem,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        when (step) {
            SetupStep.Countries -> {
                CountriesStep(regions, lived, budgetCurrency)
            }

            is SetupStep.Country -> {
                CountryStep(step.region, accounts, chosen, navigation)
            }

            SetupStep.AboutYou -> {
                AboutYouStep(about, needsFamilyCoverage(chosen.keys), Region.US in regions, Hsa.id in chosen, problem)
            }
        }
    }
}

/** Choosing countries, a step for each, and about you. One country is counted before any is chosen, since setup needs one. */
internal fun setupStepCount(countries: Int): Int = countries.coerceAtLeast(1) + STEPS_BESIDE_COUNTRIES

private const val STEPS_BESIDE_COUNTRIES = 2
private const val BIRTH_YEAR_FIELD = "setup.birthYear"

@Composable
private fun rememberChosenAccounts(existing: Map<String, RetirementProfile>): MutableMap<String, List<String>> =
    remember {
        mutableStateMapOf<String, List<String>>().apply {
            existing.forEach { (id, profile) ->
                put(id, profile.accountIds)
            }
        }
    }

/** The birth year an earlier setup worked out, or blank. */
private fun savedBirthYear(profiles: Collection<RetirementProfile>): String? = profiles.firstNotNullOfOrNull { it.birthYear }?.toString()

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
    if (showBack) {
        TandemActionButton(
            stringResource(Res.string.common_back),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
        ) { onBack() }
    }
}

private fun savedRegions(codes: List<String>): List<Region> = codes.mapNotNull { code -> Region.entries.firstOrNull { it.name == code } }

private fun needsFamilyCoverage(planIds: Set<String>): Boolean =
    planIds.any { id -> RetirementPlans.byId(id)?.limits?.any { it.familyMinor != null } == true }

/** What the last step asks: birth year, health coverage, marital status and your share of an HSA family limit. */
private class AboutYouAnswers(
    existing: Map<String, RetirementProfile>,
    status: MaritalStatus?,
    val thisYear: Int,
) {
    var birthYear by mutableStateOf(savedBirthYear(existing.values))
    var family by mutableStateOf(existing.values.any { it.family })
    var status by mutableStateOf(status)
    var hsaShare by mutableStateOf<String?>((existing[Hsa.id]?.familySharePercent ?: RetirementPlan.EVEN_SHARE).toString())

    val validBirthYear: Int? get() = birthYear?.toIntOrNull()?.takeIf { it in EARLIEST_TYPED_YEAR..thisYear }

    val birthYearOutOfRange: Boolean get() = birthYear?.length == YEAR_LENGTH && validBirthYear == null

    /** Typed text that isn't a year Finish could keep; an empty field is fine, since the year is optional. */
    val birthYearInvalid: Boolean get() = !birthYear.isNullOrBlank() && validBirthYear == null

    /** True when a spouse shares the HSA family limit, so the split is asked. */
    val sharesFamilyLimit: Boolean get() = family && status != null && status != MaritalStatus.SINGLE
}

/** Keeps Finish from dropping a typed year that isn't one: marks the field, scrolls to it and opens its keypad. */
private fun AboutYouAnswers.refuseBirthYear(
    problem: FieldProblem,
    keypad: NumberKeypadState,
): Boolean {
    if (!birthYearInvalid) return false
    problem.settle(Res.string.retirement_setup_birth_year_range, BIRTH_YEAR_FIELD)
    keypad.open(BIRTH_YEAR_FIELD)
    return true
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

/** Asks for the person's birth year, marital status and, when a plan needs it, their health coverage. */
@Composable
private fun AboutYouStep(
    answers: AboutYouAnswers,
    showFamily: Boolean,
    filingStatus: Boolean,
    hasHsa: Boolean,
    problem: FieldProblem,
) {
    val palette = tandemPalette
    Heading(stringResource(Res.string.retirement_setup_about_you))
    BodyText(stringResource(Res.string.retirement_setup_about_you_detail))
    FormNumberField(
        BIRTH_YEAR_FIELD,
        stringResource(Res.string.retirement_setup_birth_year),
        wholeSpec(YEAR_LENGTH),
        answers.birthYear,
        { answers.birthYear = it },
        placeholder = stringResource(Res.string.retirement_optional),
        problem = problem,
        error =
            if (answers.birthYearOutOfRange || problem.fieldId == BIRTH_YEAR_FIELD) {
                stringResource(Res.string.retirement_setup_birth_year_range, EARLIEST_TYPED_YEAR, answers.thisYear)
            } else {
                null
            },
    )
    if (showFamily) {
        Text(stringResource(Res.string.retirement_setup_health_coverage), color = palette.muted, fontSize = TandemTypography.label)
        WrappingFilterPills(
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
