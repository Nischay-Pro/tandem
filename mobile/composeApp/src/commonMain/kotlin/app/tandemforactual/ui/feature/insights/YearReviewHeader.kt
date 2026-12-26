@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_show_all_years
import app.tandemforactual.ui.generated.resources.insights_year_review_show_recent_years
import app.tandemforactual.ui.generated.resources.insights_year_review_title
import app.tandemforactual.ui.generated.resources.insights_year_review_unlocking_soon
import app.tandemforactual.ui.generated.resources.insights_year_review_year_subtitle
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun YearReviewHeader(
    availableYears: List<Int>,
    selectedYear: Int,
    showingAllYears: Boolean,
    currentYear: Int,
    currentYearAvailable: Boolean,
    daysUntilUnlock: Int,
    onSelected: (Int) -> Unit,
    onToggle: () -> Unit,
) {
    YearReviewHeading()
    if (!currentYearAvailable) {
        InlineMessage(
            pluralStringResource(
                Res.plurals.insights_year_review_unlocking_soon,
                daysUntilUnlock,
                currentYear,
                daysUntilUnlock,
            ),
            InlineMessageKind.INFO,
        )
    }
    YearReviewYearPicker(availableYears, selectedYear, showingAllYears, onSelected, onToggle)
}

@Composable
internal fun YearReviewHeading() {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            stringResource(Res.string.insights_year_review_title),
            modifier = Modifier.semantics { heading() },
            color = tandemPalette.text,
            fontSize = TandemTypography.pageTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(Res.string.insights_year_review_year_subtitle),
            color = tandemPalette.muted,
            fontSize = TandemTypography.body,
        )
    }
}

@Composable
private fun YearReviewYearPicker(
    years: List<Int>,
    selectedYear: Int,
    showAll: Boolean,
    onSelected: (Int) -> Unit,
    onToggle: () -> Unit,
) {
    val recent = years.take(RECENT_YEAR_PICKER_COUNT)
    val visibleYears =
        when {
            showAll -> years
            selectedYear in recent -> recent
            else -> (recent.take(RECENT_YEAR_PICKER_COUNT - 1) + selectedYear).distinct().sortedDescending()
        }
    WrappingFilterPills(visibleYears.map { it to it.toString() }, selectedYear, onSelected)
    if (years.size > RECENT_YEAR_PICKER_COUNT) {
        val label =
            if (showAll) {
                stringResource(Res.string.insights_year_review_show_recent_years)
            } else {
                stringResource(Res.string.insights_year_review_show_all_years, years.size)
            }
        TandemActionButton(
            label,
            TandemActionButtonTone.NEUTRAL,
            onClick = onToggle,
        )
    }
}

private const val RECENT_YEAR_PICKER_COUNT = 5
