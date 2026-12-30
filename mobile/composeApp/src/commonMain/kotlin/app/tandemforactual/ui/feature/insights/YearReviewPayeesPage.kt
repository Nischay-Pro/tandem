@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_by_payee
import app.tandemforactual.ui.generated.resources.insights_year_review_no_payees
import app.tandemforactual.ui.generated.resources.insights_year_review_payees_without_bills
import app.tandemforactual.ui.generated.resources.insights_year_review_row
import app.tandemforactual.ui.generated.resources.insights_year_review_row_share
import org.jetbrains.compose.resources.stringResource

/** Page 5: a street of shops, one for each of the places with the most spent, the first place's the largest. */
@Composable
internal fun YearReviewPayeesPage(
    state: AppState,
    report: YearReviewFigures,
) {
    val places = yearReviewStreetPlaces(state, report)
    YearReviewPageLayout(
        title = stringResource(Res.string.insights_year_review_by_payee),
        hero = {
            val first = places.firstOrNull()
            if (first == null) {
                YearReviewCaption(stringResource(Res.string.insights_year_review_no_payees))
            } else {
                YearReviewPlaceWords(state, first, Modifier.fillMaxWidth(), first = true)
            }
        },
    ) { width ->
        val street = yearReviewStreet(state, places, width, bunting = yearReviewClearlyGoodYear(report))
        if (!report.billsLeftOutOfPayees) {
            street
        } else {
            street +
                YearReviewAtom {
                    Text(
                        stringResource(Res.string.insights_year_review_payees_without_bills),
                        Modifier.fillMaxWidth(),
                        color = yearReviewScene.secondary,
                        fontSize = TandemTypography.body,
                        textAlign = TextAlign.Center,
                    )
                }
        }
    }
}

private data class YearReviewStreetPlace(
    val look: YearReviewShopLook,
    val spendingMinor: Long,
    /** Its shop's height against the first place's. */
    val height: Float,
    val totalSpendingMinor: Long,
)

@Composable
private fun yearReviewStreetPlaces(
    state: AppState,
    report: YearReviewFigures,
): List<YearReviewStreetPlace> {
    val payees = report.payees
    val total = yearReviewShareBase(report.spendingMinor, payees.map { it.spendingMinor })
    val largest = payees.maxOfOrNull { it.spendingMinor } ?: 0L
    val ranked = report.allCategorySpending.map { it.id }
    return payees.mapIndexed { index, payee ->
        val color = yearReviewItemColor(yearReviewColorIndex(payee.categoryId, ranked, index))
        val category = report.allCategorySpending.firstOrNull { it.id == payee.categoryId }
        val height = yearReviewShopHeight(payee.spendingMinor, largest, state.privacyModeEnabled)
        YearReviewStreetPlace(YearReviewShopLook(payee.name, index + 1, color, category), payee.spendingMinor, height, total)
    }
}

/** The first place's shop, then the others two to a row; with large text each stands beside its words instead. */
@Composable
private fun yearReviewStreet(
    state: AppState,
    places: List<YearReviewStreetPlace>,
    width: Dp,
    bunting: Boolean,
): List<YearReviewAtom> {
    val first = places.firstOrNull() ?: return emptyList()
    val reveal = rememberYearReviewReveal()
    val largeText = LocalDensity.current.fontScale >= YEAR_REVIEW_LARGE_TEXT_SCALE
    val low = LocalYearReviewPage.current?.compact == true
    val tallest = if (low) LOW_TALLEST_SHOP else TALLEST_SHOP
    val others = places.drop(1)
    val amountStyle = TextStyle(fontSize = TandemTypography.body)
    val widest = others.maxOfOrNull { yearReviewTextWidth(state.maskedCurrency(it.spendingMinor), amountStyle) } ?: 0.dp
    // A low window has all the smaller shops side by side where their amounts fit.
    val perRow =
        listOf(SHOPS_PER_ROW * 2, SHOPS_PER_ROW)
            .drop(if (low) 0 else 1)
            .firstOrNull { widest <= width / it - TandemSpacing.small * 2 }
    val flagship =
        YearReviewAtom {
            val drawn = tallest.yearReviewDrawnIn()
            Column {
                Box(Modifier.fillMaxWidth().height(drawn + BUNTING_ROOM), contentAlignment = Alignment.BottomCenter) {
                    YearReviewStreetTrimmings(bunting, Modifier.matchParentSize())
                    val size = DpSize(min(width * FLAGSHIP_SHARE, FLAGSHIP_WIDTH), drawn * first.height)
                    YearReviewShop(state, first.look, size, Modifier.rising(reveal))
                }
                YearReviewPavement()
            }
        }
    val rest =
        if (largeText || width < NARROW_STREET || perRow == null) {
            others.map { YearReviewAtom { YearReviewListedShop(state, it, tallest.yearReviewDrawnIn(), reveal) } }
        } else {
            others.chunked(perRow).map { row ->
                YearReviewAtom { YearReviewShopRow(state, row, width / perRow, tallest.yearReviewDrawnIn(), reveal) }
            }
        }
    return listOf(flagship) + rest
}

@Composable
private fun YearReviewShopRow(
    state: AppState,
    places: List<YearReviewStreetPlace>,
    room: Dp,
    tallest: Dp,
    reveal: State<Float>,
) {
    val shopWidth = min(room - TandemSpacing.large, SHOP_WIDTH)
    Column(Modifier, verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Column {
            Box(contentAlignment = Alignment.BottomCenter) {
                Row(verticalAlignment = Alignment.Bottom) {
                    places.forEach {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) {
                            val size = DpSize(shopWidth, tallest * it.height)
                            YearReviewShop(state, it.look, size, Modifier.rising(reveal))
                        }
                    }
                }
                if (places.size > 1) YearReviewStreetLamp(Modifier.matchParentSize())
            }
            YearReviewPavement()
        }
        Row {
            places.forEach { YearReviewPlaceWords(state, it, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun YearReviewListedShop(
    state: AppState,
    place: YearReviewStreetPlace,
    tallest: Dp,
    reveal: State<Float>,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.large),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val size = DpSize(LISTED_SHOP_WIDTH, tallest * place.height)
        YearReviewShop(state, place.look, size, Modifier.rising(reveal))
        YearReviewPlaceWords(state, place, Modifier.weight(1f))
    }
}

/** A place's name and amount, read as one sentence; the first place's is the page's headline and adds its share. */
@Composable
private fun YearReviewPlaceWords(
    state: AppState,
    place: YearReviewStreetPlace,
    modifier: Modifier,
    first: Boolean = false,
) {
    val name = maskedName(place.look.name)
    val spoken = yearReviewSpokenAmount(state, place.spendingMinor)
    val share = yearReviewShareText(state, place.spendingMinor, place.totalSpendingMinor)
    val sentence =
        if (share == null) {
            stringResource(Res.string.insights_year_review_row, name, spoken)
        } else {
            stringResource(Res.string.insights_year_review_row_share, name, spoken, share)
        }
    val amount = state.maskedCurrency(place.spendingMinor)
    Column(
        modifier.padding(horizontal = TandemSpacing.small).clearAndSetSemantics { contentDescription = sentence },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            name,
            color = yearReviewScene.content,
            fontSize = if (first) TandemTypography.heroTitle else TandemTypography.body,
            fontWeight = FontWeight.Bold,
            fontFamily = tandemAlloFamily(),
            textAlign = TextAlign.Center,
        )
        YearReviewOneLine(
            if (share == null || !first) amount else "$amount · $share",
            if (first) TandemTypography.cardTitle else TandemTypography.body,
            yearReviewScene.content,
            textAlign = TextAlign.Center,
        )
    }
}

/** A shop going up from its pavement as the page arrives. */
private fun Modifier.rising(reveal: State<Float>): Modifier =
    graphicsLayer {
        transformOrigin = TransformOrigin(pivotFractionX = 0.5f, pivotFractionY = 1f)
        scaleY = reveal.grown()
    }

private val TALLEST_SHOP = 118.dp
private val BUNTING_ROOM = 14.dp
private val FLAGSHIP_WIDTH = 196.dp
private val SHOP_WIDTH = 116.dp
private val LISTED_SHOP_WIDTH = 80.dp
private val NARROW_STREET = 280.dp
private const val FLAGSHIP_SHARE = 0.56f
private val LOW_TALLEST_SHOP = 84.dp
private const val SHOPS_PER_ROW = 2
