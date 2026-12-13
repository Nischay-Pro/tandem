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
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.de.retirement.riester.Riester
import app.tandemforactual.data.regions.global.retirement.LimitLookup
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.BASIS_POINTS_PER_PERCENT
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.MONTH_START
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_from_you_and_employer
import app.tandemforactual.ui.generated.resources.retirement_limits_unpublished
import app.tandemforactual.ui.generated.resources.retirement_link_account
import app.tandemforactual.ui.generated.resources.retirement_linked_to
import app.tandemforactual.ui.generated.resources.retirement_match_on_track
import app.tandemforactual.ui.generated.resources.retirement_match_set_up
import app.tandemforactual.ui.generated.resources.retirement_match_still_available
import app.tandemforactual.ui.generated.resources.retirement_no_account_linked
import app.tandemforactual.ui.generated.resources.retirement_put_in
import app.tandemforactual.ui.generated.resources.retirement_room_fhsa_own
import app.tandemforactual.ui.generated.resources.retirement_room_rrsp_own
import app.tandemforactual.ui.generated.resources.retirement_room_rrsp_work_out
import app.tandemforactual.ui.generated.resources.retirement_room_tfsa_add
import app.tandemforactual.ui.generated.resources.retirement_room_tfsa_own
import app.tandemforactual.ui.generated.resources.retirement_shared_room
import app.tandemforactual.ui.generated.resources.retirement_using_your_limit
import app.tandemforactual.ui.generated.resources.retirement_vested_so_far
import app.tandemforactual.ui.generated.resources.retirement_vested_so_far_until
import org.jetbrains.compose.resources.stringResource

private const val FULLY_VESTED_BASIS_POINTS = PERCENT * BASIS_POINTS_PER_PERCENT

@Composable
internal fun linkedAccountText(accountName: String?): String =
    accountName?.let { stringResource(Res.string.retirement_linked_to, it) } ?: stringResource(Res.string.retirement_no_account_linked)

@Composable
internal fun PutInLine(
    accountName: String?,
    yours: Long,
    employer: Long,
    money: (Long) -> String,
) {
    Text(
        when {
            accountName == null -> stringResource(Res.string.retirement_link_account)
            employer > 0 -> stringResource(Res.string.retirement_from_you_and_employer, money(yours), money(employer))
            else -> stringResource(Res.string.retirement_put_in, money(yours))
        },
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
        style = tabularTextStyle,
    )
}

@Composable
internal fun LimitSourceNote(
    plan: RetirementPlan,
    lookup: LimitLookup,
    custom: Boolean,
    label: String,
) {
    if (custom) {
        Text(
            stringResource(Res.string.retirement_using_your_limit, label),
            color = tandemPalette.muted,
            fontSize = TandemTypography.caption,
        )
    } else if (!lookup.published && !plan.entersOwnLimits) {
        Text(
            stringResource(Res.string.retirement_limits_unpublished, label, planYearLabel(plan, lookup.limit.year).resolve()),
            color = tandemPalette.warning,
            fontSize = TandemTypography.caption,
        )
    }
}

@Composable
internal fun PlanSpouseNote(
    plan: RetirementPlan,
    status: MaritalStatus?,
    year: Int,
) {
    spouseNote(plan, status)?.let { note ->
        val minimum = planMoney(Riester.spouseMinimumMinor(year), Riester.currency)
        Text(stringResource(note, minimum), color = tandemPalette.muted, fontSize = TandemTypography.caption, style = tabularTextStyle)
    }
}

/** Whether the full 401(k) employer match is on track, tapping through to edit the match. */
@Composable
internal fun EmployerMatchStatus(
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
            style = tabularTextStyle,
        )
    }
}

/** Which plans share this room, and for RRSP, TFSA and FHSA, a link to enter the room CRA shows. */
@Composable
internal fun PlanRoomNotes(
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
internal fun VestingStatus(
    match: EmployerMatch?,
    asOf: String,
    employerMinor: Long,
    money: (Long) -> String,
) {
    if (employerMinor <= 0) return
    val vested = match?.vestedBasisPoints(asOf)?.takeIf { it < FULLY_VESTED_BASIS_POINTS } ?: return
    val fully = match.fullyVestedMonth?.let { formatMonth(yearOf(it).toInt(), it.substring(MONTH_START, MONTH_LENGTH).toInt()) }
    Text(
        if (fully == null) {
            stringResource(
                Res.string.retirement_vested_so_far,
                money(employerMinor * vested / FULLY_VESTED_BASIS_POINTS),
                money(employerMinor),
            )
        } else {
            stringResource(
                Res.string.retirement_vested_so_far_until,
                money(employerMinor * vested / FULLY_VESTED_BASIS_POINTS),
                money(employerMinor),
                fully,
            )
        },
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
        style = tabularTextStyle,
    )
}
