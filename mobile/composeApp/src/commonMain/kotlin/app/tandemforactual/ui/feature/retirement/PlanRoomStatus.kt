@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.AgeCutoff
import app.tandemforactual.data.planning.PlanYearRoom
import app.tandemforactual.data.planning.RetirementRoom
import app.tandemforactual.data.planning.RoomStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_au_closed
import app.tandemforactual.ui.generated.resources.retirement_fhsa_before_18
import app.tandemforactual.ui.generated.resources.retirement_fhsa_closed
import app.tandemforactual.ui.generated.resources.retirement_lisa_before_18
import app.tandemforactual.ui.generated.resources.retirement_lisa_closed
import app.tandemforactual.ui.generated.resources.retirement_over_limit_in
import app.tandemforactual.ui.generated.resources.retirement_over_limit_tax
import app.tandemforactual.ui.generated.resources.retirement_room_left
import app.tandemforactual.ui.generated.resources.retirement_rrsp_closed
import app.tandemforactual.ui.generated.resources.retirement_tfsa_before_18
import app.tandemforactual.ui.generated.resources.retirement_your_limit
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** A plan year's room as the card shows it: the amount, or how far over, against the limit. */
internal class RoomFigures(
    val label: String,
    val room: String,
    val over: String,
    val allowance: String,
    val usedFraction: Float,
)

/** [plan]'s figures for [room] with [status], in [money]'s format. */
internal fun roomFigures(
    plan: RetirementPlan,
    room: PlanYearRoom,
    status: RoomStatus,
    label: String,
    money: (Long) -> String,
): RoomFigures =
    RoomFigures(
        label,
        money(room.roomMinor),
        money((status as? RoomStatus.Over)?.overMinor ?: 0L),
        money(room.allowanceMinor),
        RetirementRoom.barUsed(plan, room).toFloat() / room.allowanceMinor.coerceAtLeast(1),
    )

/**
 * A plan card's room: what's left of the limit with a bar, how far past the limit with a full bar in the error colour, or, when
 * an age limit or the end of the participation period leaves no room, why, in place of the limit.
 */
@Composable
internal fun PlanRoomStatus(
    status: RoomStatus,
    figures: RoomFigures?,
) {
    val palette = tandemPalette
    when (status) {
        is RoomStatus.Cutoff -> {
            NoRoomReason(ageCutoffNote(status.cutoff))
        }

        RoomStatus.Closed -> {
            NoRoomReason(stringResource(Res.string.retirement_fhsa_closed))
        }

        RoomStatus.Open -> {
            if (figures != null) {
                PlanRoomHeader(stringResource(Res.string.retirement_room_left, figures.label), figures.room, figures.allowance, false)
                ProgressBar(figures.usedFraction, palette.accent)
            }
        }

        is RoomStatus.Over -> {
            if (figures != null) {
                PlanRoomHeader(stringResource(Res.string.retirement_over_limit_in, figures.label), figures.over, figures.allowance, true)
                ProgressBar(1f, palette.negative)
                PlanNote(stringResource(Res.string.retirement_over_limit_tax))
            }
        }
    }
}

@Composable
private fun NoRoomReason(text: String) {
    Text(text, color = tandemPalette.text, fontSize = TandemTypography.compactBody, fontWeight = FontWeight.Medium)
}

@Composable
private fun PlanRoomHeader(
    title: String,
    amount: String,
    allowance: String,
    over: Boolean,
) {
    val palette = tandemPalette
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (over) palette.negative else palette.muted, fontSize = TandemTypography.label)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                if (over) {
                    Icon(Lucide.CircleAlert, null, Modifier.size(TandemIconSize.small), tint = palette.negative)
                }
                Text(
                    amount,
                    color = if (over) palette.negative else palette.text,
                    fontSize = TandemTypography.cardTitle,
                    fontWeight = FontWeight.SemiBold,
                    style = tabularTextStyle,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(stringResource(Res.string.retirement_your_limit), color = palette.muted, fontSize = TandemTypography.label)
            Text(
                allowance,
                color = palette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.Medium,
                style = tabularTextStyle,
            )
        }
    }
}

@Composable
internal fun ageCutoffNote(cutoff: AgeCutoff): String =
    stringResource(
        when (cutoff) {
            AgeCutoff.TFSA_BEFORE_18 -> Res.string.retirement_tfsa_before_18
            AgeCutoff.LISA_BEFORE_18 -> Res.string.retirement_lisa_before_18
            AgeCutoff.LISA_FROM_50 -> Res.string.retirement_lisa_closed
            AgeCutoff.RRSP_AFTER_71 -> Res.string.retirement_rrsp_closed
            AgeCutoff.FHSA_BEFORE_18 -> Res.string.retirement_fhsa_before_18
            AgeCutoff.FHSA_AFTER_71 -> Res.string.retirement_fhsa_closed
            AgeCutoff.SUPER_AFTER_75 -> Res.string.retirement_au_closed
        },
    )

/** Whether the card shows a limit for this status, rather than why there's no room. */
internal fun RoomStatus.showsLimit(): Boolean = this is RoomStatus.Open || this is RoomStatus.Over
