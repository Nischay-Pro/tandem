@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.data.regions.us.retirement.k401.MatchBand
import app.tandemforactual.data.regions.us.retirement.k401.MatchTier
import app.tandemforactual.data.regions.us.retirement.k401.Vesting
import app.tandemforactual.ui.core.BASIS_POINTS_PER_PERCENT
import app.tandemforactual.ui.core.MAX_MATCH_RATE_PERCENT
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.USD_CURRENCY_CODE
import app.tandemforactual.ui.core.format.formatPlainNumber
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.UnsavedChangesGuard
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.templates.newRowId
import app.tandemforactual.ui.design.templates.percentSpec
import app.tandemforactual.ui.design.templates.planMoneySpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_match_add_tier
import app.tandemforactual.ui.generated.resources.retirement_match_band_amount
import app.tandemforactual.ui.generated.resources.retirement_match_band_percent
import app.tandemforactual.ui.generated.resources.retirement_match_cap
import app.tandemforactual.ui.generated.resources.retirement_match_employer_adds
import app.tandemforactual.ui.generated.resources.retirement_match_employer_adds_percent
import app.tandemforactual.ui.generated.resources.retirement_match_first_tier
import app.tandemforactual.ui.generated.resources.retirement_match_full
import app.tandemforactual.ui.generated.resources.retirement_match_intro
import app.tandemforactual.ui.generated.resources.retirement_match_next_amount
import app.tandemforactual.ui.generated.resources.retirement_match_next_percent
import app.tandemforactual.ui.generated.resources.retirement_match_plan_percent
import app.tandemforactual.ui.generated.resources.retirement_match_preview
import app.tandemforactual.ui.generated.resources.retirement_match_put_in_more
import app.tandemforactual.ui.generated.resources.retirement_match_remove_tier
import app.tandemforactual.ui.generated.resources.retirement_match_salary
import app.tandemforactual.ui.generated.resources.retirement_match_save
import app.tandemforactual.ui.generated.resources.retirement_match_then
import app.tandemforactual.ui.generated.resources.retirement_match_tiers
import app.tandemforactual.ui.generated.resources.retirement_match_tiers_detail
import app.tandemforactual.ui.generated.resources.retirement_match_you_put_in
import app.tandemforactual.ui.generated.resources.retirement_optional
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.stringResource

private class PlanDrafts(
    profile: RetirementProfile,
) {
    var salary by mutableStateOf(profile.salaryMinor?.hundredthsText())
    var cap by mutableStateOf(profile.match?.capMinor?.hundredthsText())
    var percent by mutableStateOf(profile.contributionBasisPoints?.toLong()?.hundredthsText())
}

@Composable
private fun PlanFields(plan: PlanDrafts) {
    val optional = stringResource(Res.string.retirement_optional)
    FormNumberField("match.cap", stringResource(Res.string.retirement_match_cap), planMoneySpec(), plan.cap, {
        plan.cap = it
    }, placeholder = optional)
    FormNumberField(
        "match.salary",
        stringResource(Res.string.retirement_match_salary),
        planMoneySpec(),
        plan.salary,
        { plan.salary = it },
        placeholder = optional,
    )
    FormNumberField(
        "match.percent",
        stringResource(Res.string.retirement_match_plan_percent),
        percentSpec(),
        plan.percent,
        { plan.percent = it },
        placeholder = optional,
    )
}

private class TierDraft(
    rate: String?,
    band: MatchBand,
    size: String?,
) {
    val id = newRowId()
    var rate by mutableStateOf(rate)
    var band by mutableStateOf(band)
    var size by mutableStateOf(size)

    fun switchBand(next: MatchBand) {
        if (next == band) return
        band = next
        size = null
    }

    fun toTier(): MatchTier? {
        val rate = rate.toHundredths()?.toInt() ?: return null
        val size = size.toHundredths() ?: return null
        return MatchTier(rate, band, size)
    }

    companion object {
        fun of(tier: MatchTier) = TierDraft(tier.rateBasisPoints.toLong().hundredthsText(), tier.band, tier.size.hundredthsText())
    }
}

/** Defines a 401(k) employer match tier by tier, from a preset or from scratch, with a live preview of what it adds. */
@Composable
internal fun MatchEditorScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    val submit = rememberSubmitOnce()
    val profile = mobileSession.planning.retirementProfiles.firstOrNull { it.planId == K401.id } ?: RetirementProfile(K401.id)
    val tiers = rememberTierDrafts(profile.match)
    val plan = remember { PlanDrafts(profile) }
    val steps = rememberStepDrafts(profile.match?.vesting)
    val vesting = Vesting(steps.mapNotNull { it.toStep() })
    var joined by remember { mutableStateOf(profile.match?.joinedYear?.toString()) }
    var joinedMonth by remember { mutableStateOf(profile.match?.joinedMonth) }
    val match = employerMatch(tiers, plan.cap, vesting, joined, joinedMonth)
    val salaryMinor = plan.salary.toHundredths()
    val edits = Triple(match, salaryMinor, plan.percent)
    val baseline = remember { edits }
    val year = yearOf(platformTodayIsoDate()).toInt()
    val separators = state.budgetDisplaySettings.numberSeparators()
    NumberKeypadPage(separators) { keypad ->
        UnsavedChangesGuard(state, AppRoute.RETIREMENT_MATCH, edits != baseline || keypad.sumWaiting)
        PageColumn(verticalSpacing = TandemSpacing.large) {
            InlineMessage(stringResource(Res.string.retirement_match_intro), InlineMessageKind.INFO)
            MatchPresetPills(tiers, match)
            MatchTiersCard(tiers)
            PlanFields(plan)
            AdvancedMatchCard(steps, JoinedDate(joined, { joined = it }, joinedMonth, { joinedMonth = it }))
            if (salaryMinor != null && match.tiers.isNotEmpty()) {
                MatchPreviewCard(
                    year,
                    profile,
                    salaryMinor,
                    plan.percent.orEmpty().formatPlainNumber(separators, false),
                    plan.percent.toHundredths(),
                    match,
                )
            }
            MatchSaveButton(!state.readOnlyMode, submit.running) {
                if (keypad.commit()) {
                    submit.attempt {
                        val saved =
                            profile.withMatch(
                                employerMatch(tiers, plan.cap, vesting, joined, joinedMonth),
                                plan.salary.toHundredths(),
                                plan.percent,
                            )
                        if (mobileSession.finishing(
                                state.selectedBudgetId,
                            ) { budget -> mobileSession.planning.saveRetirementProfile(budget, saved) }
                        ) {
                            state.unsavedChangesRoute = null
                            navigation.back()
                        }
                    }
                }
            }
        }
    }
}

private fun employerMatch(
    tiers: List<TierDraft>,
    cap: String?,
    vesting: Vesting,
    joined: String?,
    joinedMonth: Int?,
): EmployerMatch =
    EmployerMatch(
        tiers.mapNotNull { it.toTier() },
        cap.toHundredths(),
        vesting,
        joined?.toIntOrNull()?.takeIf { vesting != Vesting.IMMEDIATE },
        joinedMonth?.takeIf { vesting != Vesting.IMMEDIATE },
    )

private fun RetirementProfile.withMatch(
    match: EmployerMatch,
    salaryMinor: Long?,
    percent: String?,
): RetirementProfile =
    copy(
        match = match.takeIf { it.tiers.isNotEmpty() },
        salaryMinor = salaryMinor,
        contributionBasisPoints = percent.toHundredths()?.toInt(),
    )

@Composable
private fun rememberTierDrafts(match: EmployerMatch?): MutableList<TierDraft> =
    remember {
        mutableStateListOf<TierDraft>().apply {
            addAll(
                match
                    ?.tiers
                    .orEmpty()
                    .map(TierDraft::of),
            )
        }
    }

@Composable
private fun MatchSaveButton(
    enabled: Boolean,
    loading: Boolean,
    onSave: () -> Unit,
) {
    TandemActionButton(
        stringResource(Res.string.retirement_match_save),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = enabled,
        loading = loading,
        onClick = onSave,
    )
}

/** Starts the tiers from a common formula, showing which one they match. */
@Composable
private fun MatchPresetPills(
    tiers: MutableList<TierDraft>,
    match: EmployerMatch,
) {
    val keypad = currentNumberKeypad()
    WrappingFilterPills(
        matchPresets.mapIndexed { index, (label, _) -> index to stringResource(label) },
        matchPresets.indexOfFirst { it.second.tiers == match.tiers },
        { index ->
            keypad.close()
            tiers.clear()
            tiers.addAll(
                matchPresets[index]
                    .second.tiers
                    .map(TierDraft::of),
            )
        },
    )
}

/** Each match tier with its rate, band and size, and a button to add another. */
@Composable
private fun MatchTiersCard(tiers: MutableList<TierDraft>) {
    val keypad = currentNumberKeypad()
    SectionCard(stringResource(Res.string.retirement_match_tiers), stringResource(Res.string.retirement_match_tiers_detail)) {
        Column(Modifier.padding(TandemSpacing.medium), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            tiers.forEachIndexed { index, tier ->
                key(tier.id) {
                    TierRow(tier, index == 0) {
                        keypad.commit()
                        tiers.removeAt(index)
                    }
                }
            }
            TandemActionButton(
                stringResource(Res.string.retirement_match_add_tier),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.Plus,
            ) {
                tiers.add(TierDraft("50", MatchBand.PERCENT_OF_SALARY, "2"))
            }
        }
    }
}

/** What you and your employer put in this year at the planned contribution. */
@Composable
private fun MatchPreviewCard(
    year: Int,
    profile: RetirementProfile,
    salaryMinor: Long,
    percentText: String,
    plannedBasisPoints: Long?,
    match: EmployerMatch,
) {
    val palette = tandemPalette
    val planned = plannedBasisPoints?.let { salaryMinor * it / (PERCENT * BASIS_POINTS_PER_PERCENT) } ?: 0
    val result = K401.match(year, profile.ageIn(year), salaryMinor, planned, match)
    val full = match.fullMatchAt(salaryMinor)
    SectionCard(stringResource(Res.string.retirement_match_preview, year.toString()), null) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            Text(
                stringResource(
                    Res.string.retirement_match_you_put_in,
                    "${percentText.ifBlank { "0" }}%",
                    planMoney(result.employeeMinor, USD_CURRENCY_CODE),
                ),
                color = palette.text,
                fontSize = TandemTypography.body,
                style = tabularTextStyle,
            )
            Text(
                stringResource(Res.string.retirement_match_employer_adds, planMoney(result.employerMinor, USD_CURRENCY_CODE)),
                color = palette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.SemiBold,
                style = tabularTextStyle,
            )
            Text(
                if (result.missedMinor > 0) {
                    stringResource(
                        Res.string.retirement_match_put_in_more,
                        planMoney(full, USD_CURRENCY_CODE),
                        planMoney(result.missedMinor, USD_CURRENCY_CODE),
                    )
                } else {
                    stringResource(Res.string.retirement_match_full)
                },
                color = if (result.missedMinor > 0) palette.warning else palette.positive,
                fontSize = TandemTypography.compactBody,
                style = tabularTextStyle,
            )
        }
    }
}

@Composable
private fun TierRow(
    tier: TierDraft,
    first: Boolean,
    onRemove: () -> Unit,
) {
    val palette = tandemPalette
    val optional = stringResource(Res.string.retirement_optional)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            Text(
                stringResource(if (first) Res.string.retirement_match_first_tier else Res.string.retirement_match_then),
                color = palette.muted,
                fontSize = TandemTypography.label,
            )
            FormNumberField(
                "match.tier.${tier.id}.rate",
                stringResource(Res.string.retirement_match_employer_adds_percent),
                percentSpec(MAX_MATCH_RATE_PERCENT),
                tier.rate,
                { tier.rate = it },
                placeholder = optional,
            )
            FormNumberField(
                "match.tier.${tier.id}.size",
                stringResource(
                    if (tier.band ==
                        MatchBand.AMOUNT
                    ) {
                        Res.string.retirement_match_next_amount
                    } else {
                        Res.string.retirement_match_next_percent
                    },
                ),
                if (tier.band == MatchBand.AMOUNT) planMoneySpec() else percentSpec(),
                tier.size,
                { tier.size = it },
                placeholder = optional,
            )
            WrappingFilterPills(
                listOf(
                    MatchBand.PERCENT_OF_SALARY to stringResource(Res.string.retirement_match_band_percent),
                    MatchBand.AMOUNT to stringResource(Res.string.retirement_match_band_amount),
                ),
                tier.band,
                tier::switchBand,
            )
        }
        TandemIconButton(Lucide.Trash2, stringResource(Res.string.retirement_match_remove_tier), onClick = onRemove)
    }
}
