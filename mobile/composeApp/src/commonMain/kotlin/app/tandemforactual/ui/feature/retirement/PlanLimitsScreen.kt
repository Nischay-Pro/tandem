@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.planMoneySpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_limits_field
import app.tandemforactual.ui.generated.resources.retirement_limits_intro
import app.tandemforactual.ui.generated.resources.retirement_limits_last_known
import app.tandemforactual.ui.generated.resources.retirement_limits_none
import app.tandemforactual.ui.generated.resources.retirement_limits_published
import app.tandemforactual.ui.generated.resources.retirement_limits_save
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_loading_payees
import org.jetbrains.compose.resources.stringResource

/** Lets the person enter a year's limit themselves when the rules change before Tandem's published figures do. */
@Composable
internal fun PlanLimitsScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    val submit = rememberSubmitOnce()
    val palette = tandemPalette
    val all = mobileSession.planning.retirementProfiles
    val setUp = all.map { it.planId }.toSet()
    val status = mobileSession.planning.maritalStatus
    val profiles = all.filter { RetirementPlans.byId(it.planId)?.let { plan -> plan.sharesRoomWith !in setUp } == true }
    val today = platformTodayIsoDate()
    var step by remember { mutableStateOf(0) }
    val drafts = remember(step) { mutableStateMapOf<String, String?>() }
    val allowances = remember { AllowanceDrafts(profiles, today) }
    val planning = mobileSession.planning
    val reliefLoaded = planning.ukPensionReliefBudget == state.selectedBudgetId
    val relief = remember(state.selectedBudgetId) { UkReliefDraft { planning.ukPensionRelief } }
    NumberKeypadPage(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        PageColumn(verticalSpacing = TandemSpacing.large) {
            InlineMessage(stringResource(Res.string.retirement_limits_intro), InlineMessageKind.INFO)
            WrappingFilterPills(listOf(0, 1).map { it to planYearPillLabel(it).resolve() }, step, { step = it })
            profiles.forEach { profile -> PlanLimitField(profile, step, today, status, drafts) }
            if (allowances.uk != null) {
                UkAllowanceFields(allowances)
                val ukProfiles = all.filter { it.planId == UkPension.id || it.planId == Sipp.id }
                if (reliefLoaded) {
                    UkPensionPayeeFields(relief, rememberUkPensionPayees(state, mobileSession, ukProfiles, relief))
                } else {
                    Text(
                        stringResource(Res.string.retirement_limits_uk_loading_payees),
                        color = palette.muted,
                        fontSize = TandemTypography.label,
                    )
                }
            }
            if (allowances.superProfile != null) SuperCarryForwardField(allowances)
            if (allowances.hasSuper) SuperBalanceField(allowances)
            if (allowances.hasSuper) SuperDeductionFields(allowances)
            TandemActionButton(
                stringResource(Res.string.retirement_limits_save),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = !state.readOnlyMode,
                loading = submit.running,
            ) {
                if (!keypad.commit()) return@TandemActionButton
                val changed = profiles.map { allowances.applyTo(withLimitDraft(it, drafts, step, today)) }.filter { it !in profiles }
                val reliefSettings = relief.settings()
                submit.attempt {
                    val saved =
                        mobileSession.finishing(state.selectedBudgetId) { budget ->
                            planning.saveRetirementProfiles(budget, changed) &&
                                planning.saveUkPensionRelief(budget, reliefSettings)
                        }
                    if (saved) navigation.back()
                }
            }
        }
    }
}

@Composable
private fun PlanLimitField(
    profile: RetirementProfile,
    step: Int,
    today: String,
    status: MaritalStatus?,
    drafts: MutableMap<String, String?>,
) {
    val palette = tandemPalette
    val plan = RetirementPlans.byId(profile.planId)!!
    val year = plan.planYear(today) + step
    val lookup = plan.limitFor(year)
    val change = profile.limitChange(plan, year, status)
    val published = planMoney(profile.publishedAllowance(plan, year, status), plan.currency)
    FormNumberField(
        "limit.${plan.id}.$year",
        stringResource(Res.string.retirement_limits_field, plan.displayName, planYearLabel(plan, year).resolve()),
        planMoneySpec(),
        if (plan.id in drafts) drafts[plan.id] else profile.limitOverrides[year]?.hundredthsText(),
        { drafts[plan.id] = it },
        placeholder =
            when {
                plan.entersOwnLimits -> stringResource(Res.string.retirement_limits_none)
                lookup.published -> stringResource(Res.string.retirement_limits_published, published)
                else -> stringResource(Res.string.retirement_limits_last_known, published)
            },
    )
    Text(planYearDates(plan, year), color = palette.muted, fontSize = TandemTypography.caption)
    if (change != null) LimitReasonNote(change, profile.sharePercent)
}

/** [profile] with the limit typed for the plan year [step] years after today's, or without one when the field was cleared. */
private fun withLimitDraft(
    profile: RetirementProfile,
    drafts: Map<String, String?>,
    step: Int,
    today: String,
): RetirementProfile {
    if (profile.planId !in drafts) return profile
    val year = RetirementPlans.byId(profile.planId)!!.planYear(today) + step
    val entered = drafts[profile.planId].toHundredths()
    val overrides = if (entered == null) profile.limitOverrides - year else profile.limitOverrides + (year to entered)
    return profile.copy(limitOverrides = overrides)
}
