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
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RoomStart
import app.tandemforactual.data.planning.RrspInputs
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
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
import app.tandemforactual.ui.generated.resources.retirement_rrsp_fhsa_room
import app.tandemforactual.ui.generated.resources.retirement_rrsp_intro
import app.tandemforactual.ui.generated.resources.retirement_rrsp_pension_adjustment
import app.tandemforactual.ui.generated.resources.retirement_rrsp_room_for
import app.tandemforactual.ui.generated.resources.retirement_rrsp_tfsa_room
import app.tandemforactual.ui.generated.resources.retirement_rrsp_unused_room
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits
import org.jetbrains.compose.resources.stringResource

private val dollars = TextFieldOptions(placeholder = "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

/** Room CRA shows: RRSP room worked out from last year's figures, and TFSA and FHSA room to carry forward from. */
@Composable
internal fun RrspRoomScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    val submit = rememberSubmitOnce()
    val profiles = mobileSession.planning.retirementProfiles
    val year = platformTodayIsoDate().take(4).toInt()
    val rrsp = profiles.firstOrNull { it.planId == Rrsp.id }
    val carried = listOfNotNull(profiles.firstOrNull { it.planId == Tfsa.id }, profiles.firstOrNull { it.planId == Fhsa.id })
    val rrspDraft = remember { RrspDraft(rrsp?.rrspInputs) }
    val starts = rememberRoomStarts(carried, year)
    PageColumn(verticalSpacing = TandemSpacing.large) {
        if (rrsp != null || carried.isEmpty()) RrspFields(year, rrspDraft)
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
        }
        if (carried.isNotEmpty()) {
            Text(
                stringResource(Res.string.retirement_rrsp_carried_note),
                color = tandemPalette.muted,
                fontSize = TandemTypography.label,
            )
        }
        val save = stringResource(Res.string.debt_terms_save)
        TandemActionButton(save, TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), loading = submit.running) {
            submit.launch {
                val planning = mobileSession.planning
                if (rrsp != null || carried.isEmpty()) {
                    planning.saveRetirementProfile(
                        state.selectedBudgetId,
                        (rrsp ?: RetirementProfile(Rrsp.id)).copy(rrspInputs = rrspDraft.inputs()),
                    )
                }
                carried.forEach { profile ->
                    val amount =
                        starts
                            .getValue(profile.planId)
                            .value
                            .toLongOrNull()
                            ?.times(100)
                    val start = amount?.let { RoomStart(year, it) } ?: profile.roomStart?.takeIf { it.year != year }
                    planning.saveRetirementProfile(state.selectedBudgetId, profile.copy(roomStart = start))
                }
                navigation.back()
            }
        }
        if (rrsp?.rrspInputs != null || carried.any { it.roomStart != null }) {
            SecondaryButton(stringResource(Res.string.retirement_rrsp_use_limits), Modifier.fillMaxWidth(), enabled = !submit.running) {
                submit.launch {
                    rrsp?.let { mobileSession.planning.saveRetirementProfile(state.selectedBudgetId, it.copy(rrspInputs = null)) }
                    carried.forEach { mobileSession.planning.saveRetirementProfile(state.selectedBudgetId, it.copy(roomStart = null)) }
                    navigation.back()
                }
            }
        }
    }
}

@Composable
private fun rememberRoomStarts(
    carried: List<RetirementProfile>,
    year: Int,
): Map<String, MutableState<String>> =
    remember {
        carried.associate {
            it.planId to
                mutableStateOf(
                    it.roomStart
                        ?.takeIf { s -> s.year == year }
                        ?.amountMinor
                        ?.let { m -> (m / 100).toString() }
                        .orEmpty(),
                )
        }
    }

/** Last year's figures from the notice of assessment, as typed. */
private class RrspDraft(
    inputs: RrspInputs?,
) {
    var income by mutableStateOf(inputs?.earnedIncomeMinor?.let { (it / 100).toString() }.orEmpty())
    var adjustment by mutableStateOf(
        inputs
            ?.pensionAdjustmentMinor
            ?.takeIf { it > 0 }
            ?.let { (it / 100).toString() }
            .orEmpty(),
    )
    var carried by mutableStateOf(
        inputs
            ?.carryForwardMinor
            ?.takeIf { it > 0 }
            ?.let { (it / 100).toString() }
            .orEmpty(),
    )

    fun inputs(): RrspInputs? =
        income.toLongOrNull()?.let { RrspInputs(it * 100, (adjustment.toLongOrNull() ?: 0) * 100, (carried.toLongOrNull() ?: 0) * 100) }
}

@Composable
private fun RrspFields(
    year: Int,
    draft: RrspDraft,
) {
    val palette = tandemPalette
    Text(
        stringResource(Res.string.retirement_rrsp_intro),
        color = palette.muted,
        fontSize = TandemTypography.compactBody,
    )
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
        )
    }
    Text(
        stringResource(Res.string.retirement_rrsp_assessment_note),
        color = palette.muted,
        fontSize = TandemTypography.label,
    )
}
