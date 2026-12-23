@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette

/**
 * What saving found missing in a picker row, or null while nothing is. The row takes the error colour and shows it under
 * its label. Rows that can go wrong always carry one, so the message comes and goes smoothly.
 */
internal data class RowProblem(
    val message: String?,
)

/** A [problem]'s words, starting where the row's label starts and part of the row's own tap area. */
@Composable
internal fun RowProblemText(problem: RowProblem) {
    var words by remember { mutableStateOf(problem.message.orEmpty()) }
    if (problem.message != null) words = problem.message
    AnimatedReveal(visible = problem.message != null) {
        Text(
            words,
            Modifier.padding(top = TandemSpacing.extraSmall),
            color = tandemPalette.negative,
            fontSize = TandemTypography.compactBody,
            lineHeight = TandemTypography.bodyLineHeight,
        )
    }
}

/** Reads the row out as soon as it has a [problem]. */
internal fun Modifier.announcing(problem: RowProblem?): Modifier =
    if (problem?.message == null) this else semantics { liveRegion = LiveRegionMode.Assertive }

/** The row's icon in the error colour while there is a [problem]. */
internal fun RowLeading.marking(
    problem: RowProblem?,
    palette: TandemPalette,
): RowLeading = if (problem?.message != null && this is RowLeading.Icon) copy(tint = palette.negative) else this

internal fun ListRowOptions.shownTitleColor(palette: TandemPalette): Color =
    when {
        muted -> palette.muted
        problem?.message != null -> palette.negative
        else -> titleColor ?: palette.text
    }
