@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.data.regions.us.retirement.k401.MatchBand
import app.tandemforactual.data.regions.us.retirement.k401.MatchTier
import app.tandemforactual.data.regions.us.retirement.k401.Vesting
import app.tandemforactual.ui.core.BASIS_POINTS_PER_PERCENT
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.MAX_PERCENT_DIGITS
import app.tandemforactual.ui.core.MAX_WHOLE_AMOUNT_DIGITS
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.USD_CURRENCY_CODE
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.session.TandemMobileSession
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
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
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
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.stringResource

private class TierDraft(
    rate: String,
    band: MatchBand,
    size: String,
) {
    var rate by mutableStateOf(rate)
    var band by mutableStateOf(band)
    var size by mutableStateOf(size)

    fun toTier(): MatchTier? {
        val rate = rate.toIntOrNull() ?: return null
        val size = size.toLongOrNull() ?: return null
        return MatchTier(
            rate * BASIS_POINTS_PER_PERCENT,
            band,
            if (band ==
                MatchBand.AMOUNT
            ) {
                size * HUNDREDTHS_PER_UNIT
            } else {
                size * BASIS_POINTS_PER_PERCENT
            },
        )
    }

    companion object {
        fun of(tier: MatchTier) =
            TierDraft(
                (tier.rateBasisPoints / BASIS_POINTS_PER_PERCENT).toString(),
                tier.band,
                (
                    tier.size /
                        tier.band.unitsPerWhole()
                ).toString(),
            )
    }
}

private val numbers = TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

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
    var salary by remember { mutableStateOf(wholeUnits(profile.salaryMinor)) }
    var cap by remember { mutableStateOf(wholeUnits(profile.match?.capMinor)) }
    var percent by remember {
        mutableStateOf(
            profile.contributionBasisPoints?.let { (it / BASIS_POINTS_PER_PERCENT).toString() }.orEmpty(),
        )
    }
    val steps = rememberStepDrafts(profile.match?.vesting)
    val vesting = Vesting(steps.mapNotNull { it.toStep() })
    var joined by remember {
        mutableStateOf(
            profile.match
                ?.joinedYear
                ?.toString()
                .orEmpty(),
        )
    }
    var joinedMonth by remember { mutableStateOf(profile.match?.joinedMonth) }
    val match = employerMatch(tiers, cap, vesting, joined, joinedMonth)
    val salaryMinor = salary.toLongOrNull()?.times(HUNDREDTHS_PER_UNIT)
    val edits = Triple(match, salaryMinor, percent)
    val baseline = remember { edits }
    UnsavedChangesGuard(state, AppRoute.RETIREMENT_MATCH, edits != baseline)
    val year = yearOf(platformTodayIsoDate()).toInt()
    PageColumn(verticalSpacing = TandemSpacing.large) {
        InlineMessage(stringResource(Res.string.retirement_match_intro), InlineMessageKind.INFO)
        MatchPresetPills(tiers, match)
        MatchTiersCard(tiers)
        TextFieldCard(stringResource(Res.string.retirement_match_cap), cap, {
            cap = it.filter(Char::isDigit).take(MAX_WHOLE_AMOUNT_DIGITS)
        }, numbers)
        TextFieldCard(stringResource(Res.string.retirement_match_salary), salary, {
            salary =
                it.filter(Char::isDigit).take(MAX_WHOLE_AMOUNT_DIGITS)
        }, numbers)
        TextFieldCard(
            stringResource(Res.string.retirement_match_plan_percent),
            percent,
            { percent = it.filter(Char::isDigit).take(MAX_PERCENT_DIGITS) },
            numbers,
        )
        AdvancedMatchCard(steps, JoinedDate(joined, { joined = it }, joinedMonth, { joinedMonth = it }))
        if (salaryMinor != null && match.tiers.isNotEmpty()) MatchPreviewCard(year, profile, salaryMinor, percent, match)
        MatchSaveButton(!state.readOnlyMode, submit.running) {
            submit.attempt {
                if (mobileSession.planning.saveRetirementProfile(state.selectedBudgetId, profile.withMatch(match, salaryMinor, percent))) {
                    state.unsavedChangesRoute = null
                    navigation.back()
                }
            }
        }
    }
}

private fun employerMatch(
    tiers: List<TierDraft>,
    cap: String,
    vesting: Vesting,
    joined: String,
    joinedMonth: Int?,
): EmployerMatch =
    EmployerMatch(
        tiers.mapNotNull { it.toTier() },
        cap.toLongOrNull()?.times(HUNDREDTHS_PER_UNIT),
        vesting,
        joined.toIntOrNull()?.takeIf { vesting != Vesting.IMMEDIATE },
        joinedMonth?.takeIf { vesting != Vesting.IMMEDIATE },
    )

private fun RetirementProfile.withMatch(
    match: EmployerMatch,
    salaryMinor: Long?,
    percent: String,
): RetirementProfile =
    copy(
        match = match.takeIf { it.tiers.isNotEmpty() },
        salaryMinor = salaryMinor,
        contributionBasisPoints = percent.toIntOrNull()?.times(BASIS_POINTS_PER_PERCENT),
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

private fun wholeUnits(minor: Long?): String = minor?.let { (it / HUNDREDTHS_PER_UNIT).toString() }.orEmpty()

private fun MatchBand.unitsPerWhole(): Long = if (this == MatchBand.AMOUNT) HUNDREDTHS_PER_UNIT else BASIS_POINTS_PER_PERCENT.toLong()

/** Starts the tiers from a common formula, showing which one they match. */
@Composable
private fun MatchPresetPills(
    tiers: MutableList<TierDraft>,
    match: EmployerMatch,
) {
    WrappingFilterPills(
        matchPresets.mapIndexed { index, (label, _) -> index to stringResource(label) },
        matchPresets.indexOfFirst { it.second.tiers == match.tiers },
        { index ->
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
    val palette = tandemPalette
    SectionCard(stringResource(Res.string.retirement_match_tiers), stringResource(Res.string.retirement_match_tiers_detail)) {
        Column(Modifier.padding(TandemSpacing.medium), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            tiers.forEachIndexed { index, tier ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                        Text(
                            stringResource(if (index == 0) Res.string.retirement_match_first_tier else Res.string.retirement_match_then),
                            color = palette.muted,
                            fontSize = TandemTypography.label,
                        )
                        TextFieldCard(
                            stringResource(Res.string.retirement_match_employer_adds_percent),
                            tier.rate,
                            { tier.rate = it.filter(Char::isDigit).take(MAX_PERCENT_DIGITS) },
                            numbers,
                        )
                        TextFieldCard(
                            stringResource(
                                if (tier.band == MatchBand.AMOUNT) {
                                    Res.string.retirement_match_next_amount
                                } else {
                                    Res.string.retirement_match_next_percent
                                },
                            ),
                            tier.size,
                            { tier.size = it.filter(Char::isDigit).take(MAX_WHOLE_AMOUNT_DIGITS) },
                            numbers,
                        )
                        WrappingFilterPills(
                            listOf(
                                MatchBand.PERCENT_OF_SALARY to stringResource(Res.string.retirement_match_band_percent),
                                MatchBand.AMOUNT to stringResource(Res.string.retirement_match_band_amount),
                            ),
                            tier.band,
                            { tier.band = it },
                        )
                    }
                    TandemIconButton(Lucide.Trash2, stringResource(Res.string.retirement_match_remove_tier)) { tiers.removeAt(index) }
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
    percent: String,
    match: EmployerMatch,
) {
    val palette = tandemPalette
    val planned = percent.toLongOrNull()?.let { salaryMinor * it / PERCENT } ?: 0
    val result = K401.match(year, profile.ageIn(year), salaryMinor, planned, match)
    val full = match.fullMatchAt(salaryMinor)
    SectionCard(stringResource(Res.string.retirement_match_preview, year.toString()), null) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            Text(
                stringResource(
                    Res.string.retirement_match_you_put_in,
                    "${percent.ifBlank { "0" }}%",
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
