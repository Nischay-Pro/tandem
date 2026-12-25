package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.report_view_transactions
import app.tandemforactual.ui.generated.resources.reports_graph_donut
import app.tandemforactual.ui.generated.resources.reports_grouping_category
import app.tandemforactual.ui.generated.resources.reports_grouping_group
import org.jetbrains.compose.resources.stringResource

/** The same slices the canvas can hit, in inner-to-outer ring order. */
internal fun donutSelectableSlices(rings: List<DonutRing>): List<Pair<Int, Int>> =
    rings.flatMapIndexed { ringIndex, ring ->
        ring.slices.indices
            .filter { ring.slices[it].plotted > 0L }
            .map { ringIndex to it }
    }

@Composable
internal fun donutChartAccessibility(
    state: AppState,
    rings: List<DonutRing>,
    slices: List<Pair<Int, Int>>,
    picked: Pair<Int, Int>,
    onTap: (Pair<Int, Int>) -> Unit,
): ReportChartAccessibility {
    val chartLabel = stringResource(Res.string.reports_graph_donut)
    val groupLabel = stringResource(Res.string.reports_grouping_group)
    val categoryLabel = stringResource(Res.string.reports_grouping_category)
    val position = slices.indexOf(picked).coerceAtLeast(0)
    val descriptions =
        slices.map { (ringIndex, sliceIndex) ->
            val slice = rings[ringIndex].slices[sliceIndex]
            val ringLabel =
                when {
                    rings.size == 1 -> chartLabel
                    ringIndex == 0 -> groupLabel
                    else -> categoryLabel
                }
            "$ringLabel, ${maskedName(slice.name)}, ${state.maskedCurrency(slice.plotted)}"
        }
    val chosenSlice = slices.getOrNull(position)?.let { (ringIndex, sliceIndex) -> rings[ringIndex].slices[sliceIndex] }
    val canDrill = chosenSlice?.drill != null
    return ReportChartAccessibility(
        description = chartLabel,
        selectedDescription = descriptions.getOrNull(position),
        pointCount = slices.size,
        position = position,
        activationLabel = stringResource(Res.string.report_view_transactions),
        activate = if (canDrill) ({ onTap(picked) }) else null,
    ) { next ->
        // Adjusting an already selected slice must not open its transactions.
        slices.getOrNull(next)?.takeIf { it != picked }?.let(onTap)
    }
}
