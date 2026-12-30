@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.common_close
import app.tandemforactual.ui.generated.resources.insights_year_review_archive_label
import app.tandemforactual.ui.generated.resources.insights_year_review_chapter_progress
import app.tandemforactual.ui.generated.resources.insights_year_review_next_chapter
import app.tandemforactual.ui.generated.resources.insights_year_review_previous_chapter
import app.tandemforactual.ui.generated.resources.insights_year_review_show_all_years
import app.tandemforactual.ui.generated.resources.insights_year_review_show_recent_years
import app.tandemforactual.ui.generated.resources.insights_year_review_unlocking_soon
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** One segment a page, the year and the way out. */
@Composable
internal fun YearReviewProgressHeader(
    pager: PagerState,
    titles: List<String>,
    yearLabel: String,
    move: (Int) -> Unit,
    low: Boolean,
    onClose: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = TandemSpacing.large, vertical = if (low) 0.dp else TandemSpacing.small),
    ) {
        if (titles.size > 1 && !low) YearReviewSegments(pager, titles, move)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                yearLabel,
                modifier = Modifier.padding(horizontal = TandemSpacing.small),
                color = yearReviewScene.content,
                fontSize = TandemTypography.cardTitle,
                fontWeight = FontWeight.SemiBold,
            )
            // A low window has one row for all three.
            Box(Modifier.weight(1f).padding(horizontal = TandemSpacing.small)) {
                if (titles.size > 1 && low) YearReviewSegments(pager, titles, move)
            }
            YearReviewOptionsMenu()
            TandemIconButton(
                Lucide.X,
                stringResource(Res.string.common_close),
                tint = yearReviewScene.content,
                modalClose = false,
                onClick = onClose,
            )
        }
    }
}

@Composable
private fun YearReviewSegments(
    pager: PagerState,
    titles: List<String>,
    move: (Int) -> Unit,
) {
    val number = pager.currentPage.coerceIn(0, titles.lastIndex) + 1
    val description = stringResource(Res.string.insights_year_review_chapter_progress, number, titles.size, titles[number - 1])
    val previous = stringResource(Res.string.insights_year_review_previous_chapter)
    val next = stringResource(Res.string.insights_year_review_next_chapter)
    val color = yearReviewScene.content
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(vertical = TandemSpacing.small)
            .height(SEGMENT_HEIGHT)
            .semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
                customActions =
                    listOfNotNull(
                        CustomAccessibilityAction(previous) {
                            move(-1)
                            true
                        }.takeIf { number > 1 },
                        CustomAccessibilityAction(next) {
                            move(1)
                            true
                        }.takeIf { number < titles.size },
                    )
            },
    ) {
        val gap = TandemSpacing.extraSmall.toPx()
        val width = (size.width - gap * (titles.size - 1)) / titles.size
        repeat(titles.size) { index ->
            val from = index * (width + gap)
            val x = if (layoutDirection == LayoutDirection.Ltr) from else size.width - from - width
            val corner = CornerRadius(size.height / 2)
            drawRoundRect(color, Offset(x, 0f), Size(width, size.height), corner, alpha = if (index < number) 1f else UNREAD_ALPHA)
        }
    }
}

@Composable
internal fun YearReviewArchive(
    availableYears: List<Int>,
    selectedYear: Int,
    showingAllYears: Boolean,
    currentYear: Int,
    currentYearAvailable: Boolean,
    daysUntilUnlock: Int,
    onSelected: (Int) -> Unit,
    onToggle: () -> Unit,
) {
    Column(Modifier.widthIn(max = ARCHIVE_MAX_WIDTH), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            stringResource(Res.string.insights_year_review_archive_label),
            color = yearReviewScene.content,
            fontSize = TandemTypography.body,
            fontWeight = FontWeight.SemiBold,
        )
        if (!currentYearAvailable) {
            Text(
                pluralStringResource(Res.plurals.insights_year_review_unlocking_soon, daysUntilUnlock, currentYear, daysUntilUnlock),
                color = yearReviewScene.secondary,
                fontSize = TandemTypography.body,
            )
        }
        YearReviewYearPicker(availableYears, selectedYear, showingAllYears, onSelected, onToggle)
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
        TandemActionButton(label, TandemActionButtonTone.NEUTRAL, onClick = onToggle)
    }
}

private const val RECENT_YEAR_PICKER_COUNT = 5
private const val UNREAD_ALPHA = 0.3f
private val SEGMENT_HEIGHT = 4.dp
private val ARCHIVE_MAX_WIDTH = 560.dp
