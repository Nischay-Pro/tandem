@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.PROJECT_URL
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.fullWeekdayName
import app.tandemforactual.ui.core.format.platformDeviceRegion
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.ui.QrCodeImage
import app.tandemforactual.ui.design.money.withTabularFigures
import app.tandemforactual.ui.design.theme.TandemBicycle
import app.tandemforactual.ui.design.theme.TandemIllustrationColors
import app.tandemforactual.ui.design.theme.TandemScenery
import app.tandemforactual.ui.design.theme.TandemSeason
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemScenery
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_left_after_spending
import app.tandemforactual.ui.generated.resources.insights_year_review_over_income
import app.tandemforactual.ui.generated.resources.insights_year_review_poster_busiest
import app.tandemforactual.ui.generated.resources.insights_year_review_poster_categories
import app.tandemforactual.ui.generated.resources.insights_year_review_poster_money_in
import app.tandemforactual.ui.generated.resources.insights_year_review_poster_purchases
import app.tandemforactual.ui.generated.resources.insights_year_review_poster_tagline
import app.tandemforactual.ui.generated.resources.insights_year_review_poster_title
import app.tandemforactual.ui.generated.resources.insights_year_review_spent
import app.tandemforactual.ui.generated.resources.setup_tandem
import app.tandemforactual.ui.generated.resources.tandem_mark
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The picture that gets shared: a night in every theme, of the season December is where the phone is. It is an image, so it is always laid out at one size in
 * pixels, whatever the screen and the text size setting; what shows here is a scaled view of it, clipped by [modifier].
 * [artwork] goes on the picture at its full size, which is where it is recorded for sharing.
 */
@Composable
internal fun YearReviewPoster(
    state: AppState,
    report: YearReviewFigures,
    includeAmounts: Boolean,
    modifier: Modifier = Modifier,
    artwork: Modifier = Modifier,
    style: YearReviewPosterStyle = YearReviewPosterStyle.CHRISTMAS,
) {
    val palette = tandemPalette.copy(highContrast = false)
    val southern = yearReviewIsSouthern(platformDeviceRegion())
    val scenery = tandemScenery(if (southern) TandemSeason.SUMMER_NIGHT else TandemSeason.WINTER_NIGHT, palette)
    val scene = yearReviewSceneColors(palette, YearReviewTone.BOLD, scenery)
    Box(modifier.scaledPoster()) {
        CompositionLocalProvider(LocalDensity provides Density(POSTER_DENSITY, fontScale = 1f)) {
            Box(artwork.size(POSTER_WIDTH, POSTER_HEIGHT).semantics(mergeDescendants = true) {}) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.verticalGradient(listOf(scenery.skyTop, scenery.skyMiddle, scenery.skyHorizon)))
                }
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(
                        Modifier.fillMaxWidth().height(if (includeAmounts) SANTA_HEIGHT_WITH_AMOUNTS else SANTA_HEIGHT),
                    ) { drawPosterMoon(scenery, style, yearReviewPosterMoon(includeAmounts)) }
                    PosterTitle(report.year, includeAmounts)
                    PosterFigures(state, yearReviewPosterLines(report, includeAmounts), scenery)
                    Canvas(Modifier.fillMaxWidth().weight(1f)) { drawPosterVillage(scenery, scene, style) }
                    PosterFooter(scenery.skyTop)
                }
            }
        }
    }
}

/** Measures the picture at its exported size and shows it shrunk to the room there is. */
private fun Modifier.scaledPoster(): Modifier =
    layout { measurable, constraints ->
        val exportWidth = (POSTER_WIDTH.value * POSTER_DENSITY).roundToInt()
        val exportHeight = (POSTER_HEIGHT.value * POSTER_DENSITY).roundToInt()
        val picture = measurable.measure(Constraints.fixed(exportWidth, exportHeight))
        val fitsAcross = minOf(constraints.maxWidth, POSTER_WIDTH.roundToPx()).toFloat() / exportWidth
        val scale =
            if (constraints.hasBoundedHeight) minOf(fitsAcross, constraints.maxHeight.toFloat() / exportHeight) else fitsAcross
        layout((exportWidth * scale).roundToInt(), (exportHeight * scale).roundToInt()) {
            picture.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }

@Composable
private fun PosterTitle(
    year: Int,
    withAmounts: Boolean,
) {
    Text(
        year.toString(),
        color = TandemBicycle.lineOnDark,
        fontSize = if (withAmounts) TandemTypography.posterFigureWithAmounts else TandemTypography.posterFigure,
        lineHeight = TandemTypography.posterLineHeight,
        fontFamily = tandemAlloFamily(),
        fontWeight = FontWeight.Bold,
    )
    Text(
        stringResource(Res.string.insights_year_review_poster_title),
        color = TandemIllustrationColors.goldShine,
        fontSize = TandemTypography.cardTitle,
        fontFamily = tandemAlloFamily(),
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PosterFigures(
    state: AppState,
    lines: List<YearReviewPosterLine>,
    scenery: TandemScenery,
) {
    val (money, counts) = lines.partition { it.figure in MONEY_FIGURES }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TandemSpacing.medium)
            .padding(top = TandemSpacing.extraSmall, bottom = TandemSpacing.small),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        if (money.size == MONEY_FIGURES.size - 1) {
            val inks = remember(state.colorVision, scenery) { yearReviewPosterInks(state.colorVision, scenery) }
            val (moneyIn, spent, rest) = money.map { posterAmount(state, it, inks) }
            YearReviewPosterAmounts(moneyIn, spent, rest)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            counts.forEach { PosterFigure(posterValue(it), posterLabel(it.figure), Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PosterFigure(
    value: String,
    label: String,
    modifier: Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText(
            value,
            style =
                TextStyle(
                    color = TandemBicycle.lineOnDark,
                    fontFamily = tandemAlloFamily(),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ).withTabularFigures(),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(TandemTypography.label, TandemTypography.cardTitle),
        )
        Text(label, color = TandemBicycle.lineOnDark, fontSize = TandemTypography.label, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PosterFooter(ground: Color) {
    Row(
        Modifier.fillMaxWidth().background(ground).padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(Res.drawable.tandem_mark), contentDescription = null, Modifier.size(LOGO_SIZE))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.setup_tandem),
                color = TandemBicycle.lineOnDark,
                fontSize = TandemTypography.action,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(Res.string.insights_year_review_poster_tagline),
                color = TandemBicycle.lineOnDark,
                fontSize = TandemTypography.compactBody,
                fontWeight = FontWeight.Medium,
            )
            Text(PROJECT_URL.removePrefix("https://"), color = TandemBicycle.lineOnDark, fontSize = TandemTypography.label)
        }
        QrCodeImage(PROJECT_URL, PROJECT_URL, Modifier.width(CODE_SIZE))
    }
}

@Composable
private fun posterLabel(figure: YearReviewPosterFigure): String =
    stringResource(
        when (figure) {
            YearReviewPosterFigure.MONEY_IN -> Res.string.insights_year_review_poster_money_in
            YearReviewPosterFigure.SPENT -> Res.string.insights_year_review_spent
            YearReviewPosterFigure.LEFT -> Res.string.insights_year_review_left_after_spending
            YearReviewPosterFigure.OVER -> Res.string.insights_year_review_over_income
            YearReviewPosterFigure.PURCHASES -> Res.string.insights_year_review_poster_purchases
            YearReviewPosterFigure.CATEGORIES -> Res.string.insights_year_review_poster_categories
            YearReviewPosterFigure.BUSIEST_WEEKDAY -> Res.string.insights_year_review_poster_busiest
        },
    )

private fun posterValue(line: YearReviewPosterLine): String =
    if (line.figure == YearReviewPosterFigure.BUSIEST_WEEKDAY) {
        fullWeekdayName(line.value.toInt())
    } else {
        formatInteger(line.value)
    }

@Composable
private fun posterAmount(
    state: AppState,
    line: YearReviewPosterLine,
    inks: YearReviewPosterInks,
): YearReviewPosterAmount {
    val (symbol, ink) =
        when (line.figure) {
            YearReviewPosterFigure.MONEY_IN -> YearReviewMoneySymbol.MONEY_IN to inks.moneyIn
            YearReviewPosterFigure.SPENT -> YearReviewMoneySymbol.SPENT to inks.spent
            YearReviewPosterFigure.OVER -> YearReviewMoneySymbol.OVER to inks.over
            else -> YearReviewMoneySymbol.LEFT to inks.left
        }
    val value = state.maskAmount(yearReviewWholeAmount(line.value, state.budgetDisplaySettings))
    return YearReviewPosterAmount(posterLabel(line.figure), value, symbol.icon, ink)
}

private val POSTER_WIDTH = 400.dp

/** Pixels to a dp on the exported picture, which makes it 1200 by 1680. */
private const val POSTER_DENSITY = 3f
private val POSTER_HEIGHT = 560.dp
private val SANTA_HEIGHT = 80.dp
private val SANTA_HEIGHT_WITH_AMOUNTS = 52.dp
private val LOGO_SIZE = 24.dp

/** Six pixels a module on the exported picture, so five once a messenger scales it to 1000 pixels across. */
private val CODE_SIZE = 84.dp
private val MONEY_FIGURES =
    setOf(YearReviewPosterFigure.MONEY_IN, YearReviewPosterFigure.SPENT, YearReviewPosterFigure.LEFT, YearReviewPosterFigure.OVER)
