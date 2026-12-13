package app.tandemforactual.ui.feature.retirement

import app.tandemforactual.data.planning.PlanYearRoom
import app.tandemforactual.data.planning.RetirementRoom
import app.tandemforactual.data.planning.RoomStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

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
