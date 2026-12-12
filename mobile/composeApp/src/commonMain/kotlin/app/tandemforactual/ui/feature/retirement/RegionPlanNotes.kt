@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.AgeCutoff
import app.tandemforactual.data.planning.PaySource
import app.tandemforactual.data.planning.PlanPay
import app.tandemforactual.data.planning.PlanYearRoom
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.ca.retirement.dpsp.Dpsp
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.india.retirement.nps.Nps
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_au_bring_forward
import app.tandemforactual.ui.generated.resources.retirement_au_carry_add
import app.tandemforactual.ui.generated.resources.retirement_au_carry_own
import app.tandemforactual.ui.generated.resources.retirement_au_closed
import app.tandemforactual.ui.generated.resources.retirement_au_guarantee
import app.tandemforactual.ui.generated.resources.retirement_au_preservation
import app.tandemforactual.ui.generated.resources.retirement_dpsp_payout
import app.tandemforactual.ui.generated.resources.retirement_fhsa_closed
import app.tandemforactual.ui.generated.resources.retirement_in_nps_old_regime
import app.tandemforactual.ui.generated.resources.retirement_lisa_before_18
import app.tandemforactual.ui.generated.resources.retirement_lisa_bonus
import app.tandemforactual.ui.generated.resources.retirement_lisa_closed
import app.tandemforactual.ui.generated.resources.retirement_lisa_penalty
import app.tandemforactual.ui.generated.resources.retirement_own_limit_add
import app.tandemforactual.ui.generated.resources.retirement_rrsp_closed
import app.tandemforactual.ui.generated.resources.retirement_tfsa_before_18
import app.tandemforactual.ui.generated.resources.retirement_uk_allowance_own
import app.tandemforactual.ui.generated.resources.retirement_uk_allowance_set
import app.tandemforactual.ui.generated.resources.retirement_uk_net_pay
import app.tandemforactual.ui.generated.resources.retirement_uk_relief_at_source
import app.tandemforactual.ui.generated.resources.retirement_uk_sipp_relief_at_source
import app.tandemforactual.ui.generated.resources.retirement_us_401k_additions_cap
import app.tandemforactual.ui.generated.resources.retirement_us_401k_additions_cap_no_salary
import app.tandemforactual.ui.generated.resources.retirement_us_401k_additions_cap_yearly_salary
import org.jetbrains.compose.resources.stringResource

/**
 * Country rules a plan card explains: the 401(k) cap on everything paid in, UK allowances and relief, Lifetime ISA bonus, super
 * caps, NPS regime, and limits to enter. [withSipp] is a SIPP sharing the card's room.
 */
@Composable
internal fun RegionPlanNotes(
    plan: RetirementPlan,
    profile: RetirementProfile,
    year: Int,
    room: PlanYearRoom,
    custom: Boolean,
    pay: PlanPay?,
    withSipp: Boolean,
    money: (Long) -> String,
    onOpenLimits: () -> Unit,
) {
    val label = planYearLabel(plan, year).resolve()
    val cutoff = AgeCutoff.of(plan, profile.ageIn(year))
    val limitNote = plan.limitNoteResource
    when {
        cutoff != null && plan != Lisa -> NoteText(ageCutoffNote(cutoff))
        plan == UkPension || plan == Sipp -> UkPensionNotes(plan, profile, room, withSipp, money, onOpenLimits)
        plan == Lisa -> LisaNotes(year, cutoff, room.yoursMinor, money)
        plan == AuSuper -> SuperNotes(profile, year, label, room.carriesForward, onOpenLimits)
        limitNote != null -> LimitNotes(plan, stringResource(limitNote), onOpenLimits)
        plan == AuSuperNonConcessional -> NoteText(bringForward(money(AuSuperNonConcessional.bringForwardCap(year))))
        plan == Nps -> NoteText(stringResource(Res.string.retirement_in_nps_old_regime))
        plan == Fhsa && room.closed -> NoteText(stringResource(Res.string.retirement_fhsa_closed))
        plan == K401 && room.employerMinor > 0 -> AdditionsCapNote(year, label, pay, money)
        plan.entersOwnLimits && !custom -> NoteLink(stringResource(Res.string.retirement_own_limit_add, label), onOpenLimits)
        else -> Unit
    }
}

@Composable
private fun LimitNotes(
    plan: RetirementPlan,
    note: String,
    onOpenLimits: () -> Unit,
) {
    NoteLink(note, onOpenLimits)
    if (plan == Dpsp) NoteText(stringResource(Res.string.retirement_dpsp_payout))
}

@Composable
private fun bringForward(amount: String): String = stringResource(Res.string.retirement_au_bring_forward, amount)

@Composable
private fun AdditionsCapNote(
    year: Int,
    label: String,
    pay: PlanPay?,
    money: (Long) -> String,
) {
    val cap = money(K401.additionsLimit(year, pay?.minor))
    val note =
        when (pay?.source) {
            null -> Res.string.retirement_us_401k_additions_cap_no_salary
            PaySource.MATCH -> Res.string.retirement_us_401k_additions_cap
            PaySource.YEARLY -> Res.string.retirement_us_401k_additions_cap_yearly_salary
        }
    NoteText(stringResource(note, label, cap))
}

@Composable
private fun ageCutoffNote(cutoff: AgeCutoff): String =
    stringResource(
        when (cutoff) {
            AgeCutoff.TFSA_BEFORE_18 -> Res.string.retirement_tfsa_before_18
            AgeCutoff.LISA_BEFORE_18 -> Res.string.retirement_lisa_before_18
            AgeCutoff.LISA_FROM_50 -> Res.string.retirement_lisa_closed
            AgeCutoff.RRSP_AFTER_71 -> Res.string.retirement_rrsp_closed
            AgeCutoff.FHSA_AFTER_71 -> Res.string.retirement_fhsa_closed
            AgeCutoff.SUPER_AFTER_75 -> Res.string.retirement_au_closed
        },
    )

@Composable
private fun UkPensionNotes(
    plan: RetirementPlan,
    profile: RetirementProfile,
    room: PlanYearRoom,
    withSipp: Boolean,
    money: (Long) -> String,
    onOpenLimits: () -> Unit,
) {
    val inputs = profile.ukAllowance
    if (room.carriesForward) {
        NoteText(stringResource(Res.string.retirement_uk_allowance_own))
    } else {
        NoteLink(stringResource(Res.string.retirement_uk_allowance_set), onOpenLimits)
    }
    val workplaceRelief = plan == UkPension && inputs?.reliefAtSource == true
    if ((plan == Sipp || withSipp || workplaceRelief) && room.roomMinor > 0) {
        val net = UkPension.netCost(room.roomMinor)
        val note =
            if (plan == UkPension && !workplaceRelief) {
                Res.string.retirement_uk_sipp_relief_at_source
            } else {
                Res.string.retirement_uk_relief_at_source
            }
        NoteText(stringResource(note, money(net), money(room.roomMinor - net)))
    }
    if (plan == UkPension && inputs != null && !workplaceRelief) NoteText(stringResource(Res.string.retirement_uk_net_pay))
}

@Composable
private fun LisaNotes(
    year: Int,
    cutoff: AgeCutoff?,
    yoursMinor: Long,
    money: (Long) -> String,
) {
    if (yoursMinor > 0) NoteText(stringResource(Res.string.retirement_lisa_bonus, money(Lisa.bonus(year, yoursMinor))))
    cutoff?.let { NoteText(ageCutoffNote(it)) }
    NoteText(stringResource(Res.string.retirement_lisa_penalty))
}

@Composable
private fun SuperNotes(
    profile: RetirementProfile,
    year: Int,
    label: String,
    carried: Boolean,
    onOpenLimits: () -> Unit,
) {
    val rate = AuSuper.guaranteeRate(year)
    val percent = if (rate % 100 == 0) "${rate / 100}%" else "${rate / 100}.${rate % 100 / 10}%"
    NoteText(stringResource(Res.string.retirement_au_guarantee, percent, label))
    if (carried) {
        NoteText(stringResource(Res.string.retirement_au_carry_own))
    } else {
        NoteLink(stringResource(Res.string.retirement_au_carry_add), onOpenLimits)
    }
    profile.birthYear?.let { NoteText(stringResource(Res.string.retirement_au_preservation, AuSuper.preservationAge(it))) }
}

@Composable
private fun NoteText(text: String) {
    Text(text, color = tandemPalette.muted, fontSize = TandemTypography.caption)
}

@Composable
private fun NoteLink(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.control))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, color = tandemPalette.accent, fontSize = TandemTypography.compactBody, fontWeight = FontWeight.Medium)
    }
}
