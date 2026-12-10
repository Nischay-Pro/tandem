package app.tandemforactual.ui.design.templates

import androidx.compose.ui.unit.Dp
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.WindowWidthClass

/** Card columns that fit the width, capped by the window class so phones and narrow panes keep one column. */
internal fun dashboardColumnCount(
    widthClass: WindowWidthClass,
    availableWidth: Dp,
    gap: Dp,
): Int {
    val most =
        when {
            widthClass >= WindowWidthClass.LARGE -> 3
            widthClass >= WindowWidthClass.EXPANDED -> 2
            else -> 1
        }
    val fit = ((availableWidth + gap) / (TandemLayout.dashboardMinColumnWidth + gap)).toInt()
    return fit.coerceIn(1, most)
}

/** Side padding that centres one readable column, or a wider dashboard once it has more than one column. */
internal fun dashboardPadding(
    availableWidth: Dp,
    minimumPadding: Dp,
    columns: Int,
): Dp =
    readablePadding(
        availableWidth,
        minimumPadding,
        if (columns > 1) TandemLayout.dashboardContentWidth else TandemLayout.readableContentWidth,
    )

internal data class DashboardSlot(
    val lane: Int,
    val top: Int,
    val lanes: Int = 1,
)

/**
 * Places each card in the shortest lane, preferring the leftmost lane that is nearly as short, so cards read
 * left to right and the columns end close together. Full-width cards start below everything before them. When the
 * lanes are level and fewer cards are left before the next full-width card than there are lanes, those cards share
 * the whole width instead of leaving empty lanes beside them. [measure] gives a card's height for its lane count.
 */
internal fun dashboardSlots(
    fullWidth: List<Boolean>,
    lanes: Int,
    gap: Int,
    measure: (index: Int, lanes: Int) -> Int,
): List<DashboardSlot> {
    val most = lanes.coerceAtLeast(1)
    val bottoms = IntArray(most)
    val tolerance = gap * 3 / 2
    var shared = most
    return fullWidth.indices.map { index ->
        val row = bottoms.copyOf(shared)
        if (fullWidth[index] || row.max() - row.min() <= tolerance) {
            val fewer = if (fullWidth[index]) 1 else minOf(shared, fullWidth.drop(index).takeWhile { !it }.size)
            if (fewer < shared) bottoms.fill(row.max())
            shared = fewer
        }
        val height = measure(index, shared)
        val spacing = if (height > 0) gap else 0
        val slot =
            if (shared == 1) {
                val top = bottoms.max()
                bottoms.fill(top + height + spacing)
                DashboardSlot(0, top)
            } else {
                val open = bottoms.copyOf(shared)
                val lowest = open.min()
                val lane = open.indexOfFirst { it - lowest <= tolerance }
                val top = bottoms[lane]
                bottoms[lane] = top + height + spacing
                DashboardSlot(lane, top, shared)
            }
        if (fullWidth[index]) shared = most
        slot
    }
}

/** The width of one of [lanes] equal lanes across [width]. */
internal fun dashboardLaneWidth(
    width: Int,
    lanes: Int,
    gap: Int,
): Int = ((width - gap * (lanes - 1)) / lanes).coerceAtLeast(0)

internal fun dashboardHeight(
    slots: List<DashboardSlot>,
    heights: List<Int>,
): Int = slots.indices.maxOfOrNull { slots[it].top + heights[it] } ?: 0
