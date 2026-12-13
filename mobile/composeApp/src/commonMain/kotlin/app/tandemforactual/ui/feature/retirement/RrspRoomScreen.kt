@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.RetirementContributions
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementRoom
import app.tandemforactual.data.planning.RoomStart
import app.tandemforactual.data.planning.RrspInputs
import app.tandemforactual.data.planning.UkPensionPayees
import app.tandemforactual.data.planning.YearMovements
import app.tandemforactual.data.planning.movementsIn
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.debt_terms_save
import app.tandemforactual.ui.generated.resources.retirement_rrsp_assessment_note
import app.tandemforactual.ui.generated.resources.retirement_rrsp_carried_note
import app.tandemforactual.ui.generated.resources.retirement_rrsp_earned_income
import app.tandemforactual.ui.generated.resources.retirement_rrsp_fhsa_contributed
import app.tandemforactual.ui.generated.resources.retirement_rrsp_fhsa_opened
import app.tandemforactual.ui.generated.resources.retirement_rrsp_fhsa_room
import app.tandemforactual.ui.generated.resources.retirement_rrsp_first_days
import app.tandemforactual.ui.generated.resources.retirement_rrsp_intro
import app.tandemforactual.ui.generated.resources.retirement_rrsp_pension_adjustment
import app.tandemforactual.ui.generated.resources.retirement_rrsp_room_for
import app.tandemforactual.ui.generated.resources.retirement_rrsp_tfsa_room
import app.tandemforactual.ui.generated.resources.retirement_rrsp_unused_contributions
import app.tandemforactual.ui.generated.resources.retirement_rrsp_unused_contributions_kept
import app.tandemforactual.ui.generated.resources.retirement_rrsp_unused_room
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits_confirm
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits_dismiss
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits_message
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits_title
import app.tandemforactual.ui.generated.resources.retirement_rrsp_year_choice
import org.jetbrains.compose.resources.stringResource

private val dollars = TextFieldOptions(placeholder = "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
private val yearDigits = TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

/** Room CRA shows: RRSP room worked out from last year's figures, and TFSA and FHSA room to carry forward from. */
@Composable
internal fun RrspRoomScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    val submit = rememberSubmitOnce()
    val profiles = mobileSession.planning.retirementProfiles
    val year = yearOf(platformTodayIsoDate()).toInt()
    val rrsp = profiles.firstOrNull { it.planId == Rrsp.id } ?: profiles.firstOrNull { it.planId == GroupRrsp.id }
    val carried = listOfNotNull(profiles.firstOrNull { it.planId == Tfsa.id }, profiles.firstOrNull { it.planId == Fhsa.id })
    val rrspYears = listOf(year, year - 1)
    var rrspYear by remember { mutableStateOf(year) }
    val rrspDrafts = remember { rrspYears.associateWith { RrspDraft(rrsp?.rrspInputs?.get(it)) } }
    val movements = rememberRrspMovements(state, mobileSession, profiles, rrsp)
    val starts = rememberRoomStarts(carried, year)
    val fhsa = carried.firstOrNull { it.planId == Fhsa.id }
    val fhsaBefore = remember { mutableStateOf(fhsa?.fhsaContributedBefore.dollarsIn(year)) }
    val fhsaOpened = remember { mutableStateOf(fhsa?.fhsaOpenedYear?.toString().orEmpty()) }
    PageColumn(verticalSpacing = TandemSpacing.large) {
        if (rrsp != null || carried.isEmpty()) {
            val kept = rrsp.firstDaysKept(rrspYear, rrspDrafts, movements, year)
            RrspFields(rrspYears, rrspYear, { rrspYear = it }, rrspDrafts.getValue(rrspYear), kept)
        }
        carried.forEach { profile ->
            val field = starts.getValue(profile.planId)
            TextFieldCard(
                stringResource(
                    if (profile.planId == Tfsa.id) Res.string.retirement_rrsp_tfsa_room else Res.string.retirement_rrsp_fhsa_room,
                    year.toString(),
                ),
                field.value,
                { field.value = it.filter(Char::isDigit).take(9) },
                dollars,
            )
            if (profile.planId == Fhsa.id) {
                TextFieldCard(
                    stringResource(Res.string.retirement_rrsp_fhsa_opened),
                    fhsaOpened.value,
                    { fhsaOpened.value = it.filter(Char::isDigit).take(YEAR_LENGTH) },
                    yearDigits,
                )
                TextFieldCard(
                    stringResource(Res.string.retirement_rrsp_fhsa_contributed, year.toString()),
                    fhsaBefore.value,
                    { fhsaBefore.value = it.filter(Char::isDigit).take(9) },
                    dollars,
                )
            }
        }
        if (carried.isNotEmpty()) {
            Text(
                stringResource(Res.string.retirement_rrsp_carried_note),
                color = tandemPalette.muted,
                fontSize = TandemTypography.label,
            )
        }
        val save = stringResource(Res.string.debt_terms_save)
        val enabled = !state.readOnlyMode
        TandemActionButton(save, TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), enabled = enabled, loading = submit.running) {
            val rrspBase = rrsp ?: RetirementProfile(Rrsp.id)
            val rrspSaved = rrspBase.copy(rrspInputs = rrspBase.rrspInputs.withDrafts(rrspDrafts))
            val fhsaTyped = FhsaTyped(fhsaBefore.value, fhsaOpened.value)
            val changed =
                listOfNotNull(rrspSaved.takeIf { rrsp != null || carried.isEmpty() }) +
                    carried.map { withCraFigures(it, year, starts.getValue(it.planId).value, fhsaTyped) }
            submit.attempt { if (mobileSession.planning.saveRetirementProfiles(state.selectedBudgetId, changed)) navigation.back() }
        }
        val craFigures = carried.any { it.roomStart != null || it.fhsaContributedBefore != null || it.fhsaOpenedYear != null }
        if (rrsp?.rrspInputs?.isNotEmpty() == true || craFigures) {
            UseLimitsButton(enabled && !submit.running) {
                val cleared =
                    listOfNotNull(rrsp?.copy(rrspInputs = emptyMap())) +
                        carried.map { it.copy(roomStart = null, fhsaContributedBefore = null, fhsaOpenedYear = null) }
                submit.attempt { if (mobileSession.planning.saveRetirementProfiles(state.selectedBudgetId, cleared)) navigation.back() }
            }
        }
    }
}

/** These notice figures with [year]'s replaced by [inputs], or removed when the fields are blank; other years stay as they are. */
internal fun Map<Int, RrspInputs>.withYear(
    year: Int,
    inputs: RrspInputs?,
): Map<Int, RrspInputs> = if (inputs == null) this - year else this + (year to inputs)

/** These notice figures with each year's draft applied where it was changed; untouched years stay as they are. */
private fun Map<Int, RrspInputs>.withDrafts(drafts: Map<Int, RrspDraft>): Map<Int, RrspInputs> =
    drafts.entries.fold(this) { figures, (draftYear, draft) ->
        if (draft.changed()) figures.withYear(draftYear, draft.inputs()) else figures
    }

/** RRSP deposits from [year]'s first 60 days that Tandem counts toward [year], with the figures as typed so far. */
private fun RetirementProfile?.firstDaysKept(
    year: Int,
    drafts: Map<Int, RrspDraft>,
    movements: Map<Int, YearMovements>,
    currentYear: Int,
): Long {
    val profile = this ?: return 0L
    val plan = RetirementPlans.byId(profile.planId) ?: Rrsp
    val typed = profile.copy(rrspInputs = profile.rrspInputs.withDrafts(drafts))
    return RetirementRoom.rrspFirstDaysKept(plan, typed, year, movements, currentYear)
}

/** Yearly totals across the accounts linked to [rrsp] and the plans that share its room, in Canadian dollars. */
@Composable
private fun rememberRrspMovements(
    state: AppState,
    mobileSession: TandemMobileSession,
    profiles: List<RetirementProfile>,
    rrsp: RetirementProfile?,
): Map<Int, YearMovements> {
    val sharing = profiles.filter { rrsp != null && RetirementPlans.byId(it.planId)?.usesRoomOf(rrsp.planId) == true }
    val linked = listOfNotNull(rrsp) + sharing
    val history = rememberAccountHistory(state, mobileSession, linked)
    val currencies = mobileSession.budgetCurrencyConverter(state)
    return remember(history, linked, profiles, currencies) {
        val plan = rrsp?.let { RetirementPlans.byId(it.planId) } ?: Rrsp
        val ids = linked.flatMap { it.accountIds }
        val inIds = history.movements.filterKeys { it in ids }
        val converted = movementsIn(plan.currency, inIds, currencies.accountCurrencies, currencies.rates)
        val planAccounts = RetirementContributions.linkedPlans(profiles)
        RetirementContributions.acrossAccounts(plan, ids, converted.movements, planAccounts, UkPensionPayees())
    }
}

/** An FHSA's figures as typed: what went in before this year, and the year the first FHSA was opened. */
private data class FhsaTyped(
    val before: String,
    val opened: String,
)

/**
 * [profile] with CRA's room for [year] as typed, and for an FHSA what went in before [year] and its opening year; a blank
 * room field keeps other years.
 */
private fun withCraFigures(
    profile: RetirementProfile,
    year: Int,
    room: String,
    fhsa: FhsaTyped,
): RetirementProfile {
    fun RoomStart?.updated(typed: String) =
        typed.toLongOrNull()?.let { RoomStart(year, it * HUNDREDTHS_PER_UNIT) } ?: this?.takeIf { it.year != year }
    val isFhsa = profile.planId == Fhsa.id
    return profile.copy(
        roomStart = profile.roomStart.updated(room),
        fhsaContributedBefore = profile.fhsaContributedBefore.updated(fhsa.before).takeIf { isFhsa },
        fhsaOpenedYear = fhsa.opened.toIntOrNull()?.takeIf { isFhsa && it in Fhsa.FIRST_YEAR..year },
    )
}

private fun RoomStart?.dollarsIn(year: Int): String =
    this
        ?.takeIf { it.year == year }
        ?.amountMinor
        ?.let { (it / HUNDREDTHS_PER_UNIT).toString() }
        .orEmpty()

@Composable
private fun UseLimitsButton(
    enabled: Boolean,
    onConfirm: () -> Unit,
) {
    ConfirmedDestructiveButton(
        stringResource(Res.string.retirement_rrsp_use_limits),
        DestructiveConfirmation(
            stringResource(Res.string.retirement_rrsp_use_limits_title),
            stringResource(Res.string.retirement_rrsp_use_limits_message),
            stringResource(Res.string.retirement_rrsp_use_limits_confirm),
            stringResource(Res.string.retirement_rrsp_use_limits_dismiss),
        ),
        Modifier.fillMaxWidth(),
        enabled = enabled,
        onConfirm = onConfirm,
    )
}

@Composable
private fun rememberRoomStarts(
    carried: List<RetirementProfile>,
    year: Int,
): Map<String, MutableState<String>> =
    remember {
        carried.associate {
            it.planId to mutableStateOf(it.roomStart.dollarsIn(year))
        }
    }

/** Last year's figures from the notice of assessment, as typed. */
private class RrspDraft(
    inputs: RrspInputs?,
) {
    var income by mutableStateOf(inputs?.earnedIncomeMinor?.let { (it / HUNDREDTHS_PER_UNIT).toString() }.orEmpty())
    var adjustment by mutableStateOf(
        inputs
            ?.pensionAdjustmentMinor
            ?.takeIf { it > 0 }
            ?.let { (it / HUNDREDTHS_PER_UNIT).toString() }
            .orEmpty(),
    )
    var carried by mutableStateOf(
        inputs
            ?.carryForwardMinor
            ?.takeIf { it > 0 }
            ?.let { (it / HUNDREDTHS_PER_UNIT).toString() }
            .orEmpty(),
    )

    private val typedAtStart = inputs()

    fun inputs(): RrspInputs? =
        income.toLongOrNull()?.let {
            RrspInputs(
                it * HUNDREDTHS_PER_UNIT,
                (adjustment.toLongOrNull() ?: 0) * HUNDREDTHS_PER_UNIT,
                (carried.toLongOrNull() ?: 0) * HUNDREDTHS_PER_UNIT,
            )
        }

    fun changed() = inputs() != typedAtStart
}

/** The notice figures for [year], one of [years] the person can pick from. */
@Composable
private fun RrspFields(
    years: List<Int>,
    year: Int,
    onYear: (Int) -> Unit,
    draft: RrspDraft,
    keptMinor: Long,
) {
    val palette = tandemPalette
    Text(
        stringResource(Res.string.retirement_rrsp_intro),
        color = palette.muted,
        fontSize = TandemTypography.compactBody,
    )
    SegmentedSelector(years.map { stringResource(Res.string.retirement_rrsp_year_choice, it.toString()) to (it == year) }) {
        onYear(years[it])
    }
    TextFieldCard(
        stringResource(Res.string.retirement_rrsp_earned_income, (year - 1).toString()),
        draft.income,
        { draft.income = it.filter(Char::isDigit).take(9) },
        dollars,
    )
    TextFieldCard(
        stringResource(Res.string.retirement_rrsp_pension_adjustment),
        draft.adjustment,
        { draft.adjustment = it.filter(Char::isDigit).take(9) },
        dollars,
    )
    TextFieldCard(
        stringResource(Res.string.retirement_rrsp_unused_room),
        draft.carried,
        { draft.carried = it.filter(Char::isDigit).take(9) },
        dollars,
    )
    draft.inputs()?.let { entered ->
        Text(
            stringResource(
                Res.string.retirement_rrsp_room_for,
                year.toString(),
                planMoney(
                    Rrsp.personalRoom(year, entered.earnedIncomeMinor, entered.pensionAdjustmentMinor, entered.carryForwardMinor),
                    Rrsp.currency,
                ),
            ),
            color = palette.text,
            fontSize = TandemTypography.cardTitle,
            fontWeight = FontWeight.SemiBold,
            style = tabularTextStyle,
        )
    }
    Text(
        stringResource(Res.string.retirement_rrsp_assessment_note),
        color = palette.muted,
        fontSize = TandemTypography.label,
    )
    Text(
        stringResource(Res.string.retirement_rrsp_first_days),
        color = palette.muted,
        fontSize = TandemTypography.label,
    )
    Text(
        if (keptMinor > 0) {
            stringResource(Res.string.retirement_rrsp_unused_contributions_kept, planMoney(keptMinor, Rrsp.currency), year.toString())
        } else {
            stringResource(Res.string.retirement_rrsp_unused_contributions)
        },
        color = palette.muted,
        fontSize = TandemTypography.label,
        style = tabularTextStyle,
    )
}
