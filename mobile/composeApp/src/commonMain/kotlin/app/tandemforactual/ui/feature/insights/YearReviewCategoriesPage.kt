@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.categoryIconFor
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.SelectedIcon
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_by_category
import app.tandemforactual.ui.generated.resources.insights_year_review_of_spending
import app.tandemforactual.ui.generated.resources.insights_year_review_row
import app.tandemforactual.ui.generated.resources.insights_year_review_row_share
import org.jetbrains.compose.resources.stringResource

/** Page 4: the top category as the hero and the next four below, shown as the Budget screen shows them. */
@Composable
internal fun YearReviewCategoriesPage(
    state: AppState,
    report: YearReviewFigures,
) {
    val categories = report.categories
    val totalSpendingMinor = yearReviewShareBase(report.spendingMinor, report.allCategorySpending.map { it.spendingMinor })
    val reveal = rememberYearReviewReveal()
    val top = categories.firstOrNull()
    val first = yearReviewSurfaceCard()
    val others = yearReviewSurfaceCard()

    fun row(
        index: Int,
        category: YearReviewCategory,
        card: YearReviewCard,
    ) = YearReviewAtom(card) {
        YearReviewCategoryRow(state, category, totalSpendingMinor, reveal, showShare = index > 0, yearReviewItemColor(index))
    }
    val share = top?.let { yearReviewShareText(state, it.spendingMinor, totalSpendingMinor) }
    YearReviewPageLayout(
        title = stringResource(Res.string.insights_year_review_by_category),
        hero = { share?.let { YearReviewFigure(it) } },
        sentence = share?.let { { YearReviewCaption(stringResource(Res.string.insights_year_review_of_spending)) } },
        lead = listOfNotNull(top?.let { row(0, it, first) }),
    ) {
        categories.drop(1).mapIndexed { index, category -> row(index + 1, category, others) }
    }
}

/** The app's card, shared by the rows that name it. */
internal fun yearReviewSurfaceCard(ruled: Boolean = true): YearReviewCard =
    YearReviewCard(ruled) { rows ->
        SurfaceCard(Modifier.fillMaxWidth(), animateSizeChanges = false) { rows() }
    }

/** A row's place in its card: as far from the card's top and bottom as from its sides, and closer to its neighbours. */
@Composable
internal fun YearReviewCardInset(
    first: Boolean,
    last: Boolean,
    content: @Composable () -> Unit,
) {
    val low = LocalYearReviewPage.current?.compact == true
    val between = (if (low) TandemSpacing.small else TandemSpacing.medium).yearReviewDrawnIn()
    val edge = TandemSpacing.large.yearReviewDrawnIn()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TandemSpacing.large)
            .padding(top = if (first) edge else between, bottom = if (last) edge else between),
    ) { content() }
}

@Composable
private fun YearReviewCategoryRow(
    state: AppState,
    category: YearReviewCategory,
    totalSpendingMinor: Long,
    reveal: State<Float>,
    showShare: Boolean,
    color: Color,
) {
    val name = maskedName(category.name)
    val spoken = yearReviewSpokenAmount(state, category.spendingMinor)
    val share = yearReviewShareText(state, category.spendingMinor, totalSpendingMinor)
    val sentence =
        if (share == null) {
            stringResource(Res.string.insights_year_review_row, name, spoken)
        } else {
            stringResource(Res.string.insights_year_review_row_share, name, spoken, share)
        }
    // A low window has its rows closer, the share at the end of the bar.
    val low = LocalYearReviewPage.current?.compact == true
    val vertical = if (low) TandemSpacing.extraSmall else TandemSpacing.medium.yearReviewDrawnIn()
    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = sentence }
            .padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = vertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
    ) {
        YearReviewCategoryIcon(state, category, color)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            YearReviewPair(
                first = {
                    Text(name, color = tandemPalette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
                },
                second = {
                    YearReviewOneLine(
                        state.maskedCurrency(category.spendingMinor),
                        TandemTypography.compactBody,
                        tandemPalette.text,
                        weight = FontWeight.SemiBold,
                    )
                },
            )
            val beside = share.takeIf { showShare }
            if (!low && beside != null) YearReviewShare(beside)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                ProgressBar(
                    yearReviewFraction(category.spendingMinor, totalSpendingMinor) * reveal.grown(),
                    color,
                    Modifier.weight(1f),
                    style = yearReviewBarStyle(track = yearReviewTrackOf(color)),
                )
                if (low && beside != null) YearReviewShare(beside)
            }
        }
    }
}

@Composable
private fun YearReviewShare(share: String) {
    Text(share, color = tandemPalette.muted, fontSize = TandemTypography.caption)
}

@Composable
private fun YearReviewCategoryIcon(
    state: AppState,
    category: YearReviewCategory,
    color: Color,
) {
    Box(
        Modifier
            .size(TandemLayout.listRowLeadingSize)
            .clip(RoundedCornerShape(TandemShapes.medium))
            .background(tandemPalette.raised),
        contentAlignment = Alignment.Center,
    ) {
        val (choice, icon) = state.yearReviewCategoryIcon(category)
        SelectedIcon(
            choice,
            icon,
            Modifier.size(TandemLayout.listRowIconSize),
            color,
            tandemPalette.raised,
        )
    }
}

/** The chosen icon and the one to draw without it; both generic while names are hidden, as they would give the name away. */
internal fun AppState.yearReviewCategoryIcon(category: YearReviewCategory): Pair<String?, ImageVector> =
    if (namesHidden) {
        null to ConceptIcons.category
    } else {
        categoryIconChoice(category.id) to categoryIconFor(category.id, category.name)
    }
