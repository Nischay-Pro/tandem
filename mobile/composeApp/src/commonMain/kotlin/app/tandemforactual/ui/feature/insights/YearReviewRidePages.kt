@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.currency_missing_rates
import app.tandemforactual.ui.generated.resources.insights_year_review_empty
import app.tandemforactual.ui.generated.resources.insights_year_review_empty_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_highest_month
import app.tandemforactual.ui.generated.resources.insights_year_review_left_after_spending
import app.tandemforactual.ui.generated.resources.insights_year_review_next_year
import app.tandemforactual.ui.generated.resources.insights_year_review_over_income
import app.tandemforactual.ui.generated.resources.insights_year_review_payments
import app.tandemforactual.ui.generated.resources.insights_year_review_ride_title
import app.tandemforactual.ui.generated.resources.insights_year_review_share_tandem
import app.tandemforactual.ui.generated.resources.insights_year_review_swipe_hint
import app.tandemforactual.ui.generated.resources.insights_year_review_tagline
import app.tandemforactual.ui.generated.resources.insights_year_review_through_date
import app.tandemforactual.ui.generated.resources.insights_year_review_top_category
import app.tandemforactual.ui.generated.resources.insights_year_review_top_payee
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import kotlin.math.abs
import org.jetbrains.compose.resources.stringResource

/** The start of the ride. [report] is null while the year is being read. */
@Composable
internal fun YearReviewCoverPage(
    year: Int,
    report: YearReviewFigures?,
    archive: @Composable () -> Unit,
) {
    val hero: @Composable ColumnScope.() -> Unit = {
        YearReviewCaption(stringResource(Res.string.insights_year_review_tagline))
        YearReviewPosterYear(year)
    }
    val detail: @Composable () -> List<YearReviewAtom> = {
        when {
            report == null -> listOf(YearReviewAtom { SkeletonRows(count = 1) })
            report.hasCountedActivity -> yearReviewCoverDetail(year, report)
            else -> yearReviewEmptyDetail(year, archive)
        }
    }
    val page = LocalYearReviewPage.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val flat = page?.takeIf { it.compact && it.hinge == null && it.fold == null && maxWidth > maxHeight }
        if (flat != null) {
            YearReviewCoverAside(flat, hero, detail())
        } else {
            // A window that was wide a moment ago may have left its words' box behind.
            LaunchedEffect(Unit) { page?.onBeside(Offset.Zero) }
            YearReviewPageLayout(title = "", hero = hero) { detail() }
        }
    }
}

/** A low, wide cover: the words stand on one side and the scene keeps its full size. */
@Composable
private fun YearReviewCoverAside(
    page: YearReviewPageContext,
    hero: @Composable ColumnScope.() -> Unit,
    detail: List<YearReviewAtom>,
) {
    val reveal = rememberYearReviewReveal()
    val top = with(LocalDensity.current) { page.topReserve.toPx() }
    val gap = with(LocalDensity.current) { (TandemSpacing.small + TandemSpacing.medium).toPx() }
    var words by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(top) { page.onMeasured(false, top) }
    LaunchedEffect(top, words) { page.onBeside(Offset(words.width.toFloat(), top + gap + words.height)) }
    val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = page.topReserve)) {
        val width = constraints.maxWidth
        YearReviewViews(
            listOf(YearReviewAtom { YearReviewHero("", reveal, hero) }) + detail,
            Modifier
                .fillMaxWidth(ASIDE_SHARE)
                .fillMaxHeight()
                .wrapContentHeight(Alignment.Top)
                .padding(horizontal = TandemSpacing.extraLarge)
                .padding(top = TandemSpacing.small),
            foot,
            foot,
            YearReviewClosing.NEVER,
        ) { _, px -> words = IntSize((width * ASIDE_SHARE).toInt(), px) }
    }
}

@Composable
private fun yearReviewEmptyDetail(
    year: Int,
    archive: @Composable () -> Unit,
): List<YearReviewAtom> =
    listOf(
        YearReviewAtom {
            Text(
                stringResource(Res.string.insights_year_review_empty, year),
                color = yearReviewScene.content,
                fontSize = TandemTypography.pageTitle,
                fontWeight = FontWeight.SemiBold,
                lineHeight = TandemTypography.textLineHeight,
            )
        },
        YearReviewAtom { YearReviewCaption(stringResource(Res.string.insights_year_review_empty_detail)) },
        YearReviewAtom { archive() },
    )

@Composable
private fun yearReviewCoverDetail(
    year: Int,
    report: YearReviewFigures,
): List<YearReviewAtom> {
    val through =
        if (report.throughDate < "$year-12-31") {
            YearReviewAtom {
                YearReviewCaption(
                    stringResource(Res.string.insights_year_review_through_date, formatLiveDate(report.throughDate)),
                )
            }
        } else {
            null
        }
    val hint =
        YearReviewAtom {
            Text(
                stringResource(Res.string.insights_year_review_swipe_hint),
                color = yearReviewScene.highlight,
                fontSize = TandemTypography.cardTitle,
                fontWeight = FontWeight.SemiBold,
            )
        }
    return listOfNotNull(through, hint, yearReviewMissingRates(report))
}

@Composable
private fun YearReviewPosterYear(year: Int) {
    val low = LocalYearReviewPage.current?.compact == true
    // Drawn in for room, the year gives way before the riders do.
    val largest =
        when {
            low -> TandemTypography.posterFigureCompact
            LocalYearReviewSqueeze.current < 1f -> TandemTypography.posterFigure
            else -> TandemTypography.posterYear
        }
    key(largest) {
        BasicText(
            year.toString(),
            modifier = Modifier.fillMaxWidth(),
            style = TextStyle(color = yearReviewScene.content, fontFamily = tandemAlloFamily(), fontWeight = FontWeight.Medium),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(TandemTypography.posterFigureMin, largest),
        )
    }
}

@Composable
private fun yearReviewMissingRates(report: YearReviewFigures): YearReviewAtom? {
    if (report.missingRateCurrencies.isEmpty()) return null
    return YearReviewAtom {
        Text(
            stringResource(Res.string.currency_missing_rates, report.missingRateCurrencies.sorted().joinToString()),
            color = yearReviewScene.secondary,
            fontSize = TandemTypography.body,
        )
    }
}

/** The year's spending as hills, to scale, with the chosen month's figure above. */
@Composable
internal fun YearReviewRidePage(
    state: AppState,
    report: YearReviewFigures,
) {
    val spending = report.months.map { it.spendingMinor }
    val peak = spending.indices.maxByOrNull { spending[it] } ?: return
    var chosen by rememberSaveable(report.year) { mutableIntStateOf(peak) }
    val selected = chosen.coerceIn(0, spending.lastIndex)
    val month = formatShortMonthName(report.months[selected].month)
    val title = stringResource(Res.string.insights_year_review_ride_title)
    // One size for every month's figure, so that choosing one never changes how much room the words take.
    val longest = spending.maxBy { state.formatCurrency(it).length }
    val figure: @Composable ColumnScope.() -> Unit = {
        YearReviewAmountFigure(state, spending[selected], color = yearReviewScene.highlight, sizedByMinor = longest)
    }
    val highest =
        stringResource(Res.string.insights_year_review_highest_month, formatShortMonthName(report.months[peak].month))
    val sentence: @Composable ColumnScope.() -> Unit = {
        YearReviewCaption(if (selected == peak) highest else month)
    }
    // The highest month has the most to say, so it alone decides how many views the page takes.
    val tallest: @Composable ColumnScope.() -> Unit = {
        YearReviewAmountFigure(state, spending[peak], color = yearReviewScene.highlight, sizedByMinor = longest)
        YearReviewCaption(highest)
    }
    if (LocalYearReviewPage.current != null) {
        YearReviewFullChart(state, report.months, selected, title, figure, sentence, tallest) { chosen = it }
    } else {
        YearReviewPageLayout(
            title = title,
            hero = figure,
            sentence = sentence,
        ) {
            listOf(
                YearReviewAtom {
                    YearReviewMonthChart(state, report.months, selected, Modifier.height(CHART_HEIGHT), 0.dp) { chosen = it }
                },
            )
        }
    }
}

/** The end of the ride: the year on one card, the other years and sharing. The header closes it. */
@Composable
internal fun YearReviewFinishPage(
    state: AppState,
    report: YearReviewFigures,
    actions: YearReviewStoryActions,
) {
    YearReviewPageLayout(
        title = "",
        hero = {
            Text(
                stringResource(Res.string.insights_year_review_next_year, report.year + 1),
                color = yearReviewScene.content,
                fontSize = TandemTypography.posterFigureMin,
                fontFamily = tandemAlloFamily(),
                fontWeight = FontWeight.Medium,
                lineHeight = TandemTypography.posterLineHeight,
            )
        },
        aside =
            listOf(
                YearReviewAtom { actions.archive() },
                YearReviewAtom {
                    TandemActionButton(
                        stringResource(Res.string.insights_year_review_share_tandem),
                        TandemActionButtonTone.PRIMARY,
                        modifier = Modifier.fillMaxWidth(),
                        icon = Lucide.Share2,
                        onClick = actions.onShare,
                    )
                },
            ),
    ) {
        yearReviewSummary(state, report)
    }
}

/** How the year ended in a sentence, then its figures on one card. */
@Composable
private fun yearReviewSummary(
    state: AppState,
    report: YearReviewFigures,
): List<YearReviewAtom> {
    val rates = yearReviewMissingRates(report)
    if (!report.hasCountedActivity) return listOfNotNull(rates)
    val card =
        YearReviewCard { rows ->
            YearReviewGlass {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TandemShapes.large))
                        .background(yearReviewScene.card),
                ) { rows() }
            }
        }

    fun row(content: @Composable () -> Unit) =
        YearReviewAtom(card) {
            val vertical = TandemSpacing.small.yearReviewDrawnIn()
            YearReviewGlass {
                Box(Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = vertical)) { content() }
            }
        }
    val kept = report.netAfterSpendingMinor
    val keptLabel =
        if (kept < 0L) Res.string.insights_year_review_over_income else Res.string.insights_year_review_left_after_spending
    val rows = mutableListOf(YearReviewAtom { YearReviewGlass { YearReviewEndingSentence(report, state.privacyModeEnabled) } })
    rows +=
        row {
            YearReviewSummaryLine(
                stringResource(keptLabel),
                state.maskedCurrency(abs(kept)),
                yearReviewSpokenAmount(state, abs(kept)),
                isAmount = true,
            )
        }
    report.categories.firstOrNull()?.let {
        rows += row { YearReviewSummaryLine(stringResource(Res.string.insights_year_review_top_category), maskedName(it.name)) }
    }
    yearReviewNamedPayees(report).firstOrNull()?.let {
        rows += row { YearReviewSummaryLine(stringResource(Res.string.insights_year_review_top_payee), maskedName(it.name)) }
    }
    rows +=
        row { YearReviewSummaryLine(stringResource(Res.string.insights_year_review_payments), report.purchaseCount.toString()) }
    return rows + listOfNotNull(rates)
}

/** A label and its value, the value moving under the label when both don't fit on a line. */
@Composable
private fun YearReviewSummaryLine(
    label: String,
    value: String,
    spoken: String = value,
    isAmount: Boolean = false,
) {
    YearReviewPair(
        first = {
            Text(
                label,
                modifier = Modifier.clearAndSetSemantics {},
                color = yearReviewScene.secondary,
                fontSize = TandemTypography.body,
            )
        },
        second = {
            val silent = Modifier.clearAndSetSemantics {}
            if (isAmount) {
                YearReviewOneLine(value, TandemTypography.cardTitle, yearReviewScene.content, silent, FontWeight.SemiBold)
            } else {
                Text(
                    value,
                    modifier = silent,
                    color = yearReviewScene.content,
                    fontSize = TandemTypography.cardTitle,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$label: $spoken" },
    )
}

private val CHART_HEIGHT = 260.dp
private const val ASIDE_SHARE = 0.5f
