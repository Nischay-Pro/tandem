@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.formatGroupedNumber
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformDeviceRegion
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_debt
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_hot_dogs
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_most_in_a_day
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_purchase_days
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_purchases
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_quiet_days
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_weekends
import app.tandemforactual.ui.generated.resources.insights_year_review_price_about
import app.tandemforactual.ui.generated.resources.insights_year_review_share
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A fact ready to draw: its big [figure], or [amountMinor] when the figure is money. */
internal class FactContent(
    val art: YearReviewArt,
    val figure: String,
    val caption: String,
    val amountMinor: Long? = null,
    val note: String? = null,
    /** Drawn in place of the round picture when the fact leads. */
    val tower: (@Composable (Modifier) -> Unit)? = null,
    val explanation: FactExplanation? = null,
)

/** What a sheet says about a fact, under its title. */
internal class FactExplanation(
    val title: StringResource,
    val text: StringResource,
)

internal fun yearReviewHasFacts(
    state: AppState,
    report: YearReviewFigures,
): Boolean = yearReviewFacts(report, state.factPrivacy()).isNotEmpty()

private fun AppState.factPrivacy() =
    YearReviewFactPrivacy(
        namesHidden,
        privacyModeEnabled,
        budgetDisplaySettings?.currencyCode.orEmpty(),
        platformDeviceRegion().orEmpty(),
    )

@Composable
internal fun YearReviewFactsPage(
    state: AppState,
    report: YearReviewFigures,
) {
    val facts = yearReviewFacts(report, state.factPrivacy()).map { factContent(state, it) }
    val lead = facts.firstOrNull() ?: return
    // Large text leaves no view for the drawing, its figure and its sentence at once.
    val apart = LocalDensity.current.fontScale >= YEAR_REVIEW_LARGE_TEXT_SCALE
    YearReviewPageLayout(
        title = stringResource(Res.string.insights_year_review_trivia_title),
        hero = { LeadFact(state, lead, apart, whole = false) },
        sentence = (lead.note != null || !apart).takeIf { it }?.let { { LeadFactRest(lead, apart) } },
        together = { LeadFact(state, lead, apart, whole = true) },
    ) {
        val sentence = if (apart) listOf(YearReviewAtom { LeadFactSentence(lead) }) else emptyList()
        sentence + facts.drop(1).map { YearReviewAtom { FactCard(state, it) } }
    }
}

@Composable
private fun factContent(
    state: AppState,
    fact: YearReviewFact,
): FactContent =
    when (fact) {
        is YearReviewFact.Coins -> {
            coinContent(state, fact)
        }

        is YearReviewFact.CupStack -> {
            cupStackContent(state, fact)
        }

        is YearReviewFact.DebtReduced -> {
            FactContent(
                YearReviewArt.COINS,
                state.maskedCurrency(fact.amountMinor),
                stringResource(Res.string.insights_year_review_fact_debt),
                fact.amountMinor,
            )
        }

        is YearReviewFact.LocalTreats -> {
            val separators = state.budgetDisplaySettings.numberSeparators()
            val price = fact.local.symbol + state.formatAmount(fact.local.priceMinor)
            FactContent(
                YearReviewArt.HOTDOG,
                formatGroupedNumber(fact.count * HUNDREDTHS, 0, separators),
                stringResource(Res.string.insights_year_review_fact_hot_dogs, fact.category, price),
                explanation = FactExplanation(Res.string.insights_year_review_price_about, fact.local.source),
            )
        }

        is YearReviewFact.QuietStreak -> {
            FactContent(
                YearReviewArt.CALENDAR,
                formatInteger(fact.days),
                stringResource(Res.string.insights_year_review_fact_quiet_days),
            )
        }

        is YearReviewFact.MostInADay -> {
            FactContent(
                YearReviewArt.BAG,
                formatInteger(fact.purchases),
                stringResource(Res.string.insights_year_review_fact_most_in_a_day),
            )
        }

        is YearReviewFact.Weekends -> {
            FactContent(
                YearReviewArt.CALENDAR,
                stringResource(Res.string.insights_year_review_share, fact.percent),
                stringResource(Res.string.insights_year_review_fact_weekends),
            )
        }

        is YearReviewFact.PurchaseDays -> {
            FactContent(
                YearReviewArt.CALENDAR,
                formatInteger(fact.days),
                stringResource(Res.string.insights_year_review_fact_purchase_days),
            )
        }

        is YearReviewFact.Purchases -> {
            FactContent(YearReviewArt.BAG, formatInteger(fact.count), stringResource(Res.string.insights_year_review_fact_purchases))
        }
    }

@Composable
private fun LeadFact(
    state: AppState,
    fact: FactContent,
    apart: Boolean,
    /** Whether what is said of the figure stands with it. */
    whole: Boolean,
) {
    val low = LocalYearReviewPage.current?.compact == true
    val drawing: @Composable (Modifier) -> Unit = { modifier ->
        if (fact.tower != null) {
            fact.tower.invoke(modifier.height((if (low) LOW_TOWER_HEIGHT else TOWER_HEIGHT).yearReviewDrawnIn()))
        } else {
            Box(
                modifier
                    .wrapContentWidth()
                    .size((if (low) CARD_ART_SIZE else LEAD_ART_SIZE).yearReviewDrawnIn())
                    .background(yearReviewPaper(tandemPalette).paper, CircleShape)
                    .padding(if (low) TandemSpacing.small else TandemSpacing.large),
            ) {
                YearReviewIllustration(fact.art, Modifier.fillMaxSize())
            }
        }
    }
    val merged = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
    // Half a folded screen and a low window have the drawing beside what it says, level at the top: a view's edge can
    // move a part down only where that does not move the others.
    if (low || (apart && LocalYearReviewPage.current?.fold != null)) {
        Row(merged) {
            drawing(Modifier.weight(LOW_DRAWING_SHARE))
            Column(Modifier.weight(1f - LOW_DRAWING_SHARE), horizontalAlignment = Alignment.CenterHorizontally) {
                LeadFactWords(state, fact, apart, whole)
            }
        }
    } else {
        Column(
            merged,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        ) {
            drawing(Modifier.fillMaxWidth())
            LeadFactWords(state, fact, apart, whole)
        }
    }
}

@Composable
private fun LeadFactWords(
    state: AppState,
    fact: FactContent,
    apart: Boolean,
    whole: Boolean,
) {
    val amount = fact.amountMinor
    if (amount == null) YearReviewFigure(fact.figure) else YearReviewAmountFigure(state, amount)
    if (!whole) return
    LeadFactNote(fact)
    if (!apart) LeadFactSentence(fact)
}

/** What stands under the figure where the two are apart. */
@Composable
private fun LeadFactRest(
    fact: FactContent,
    apart: Boolean,
) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        LeadFactNote(fact)
        if (!apart) LeadFactSentence(fact)
    }
}

@Composable
private fun LeadFactNote(fact: FactContent) {
    fact.note?.let {
        Text(
            it,
            Modifier,
            color = yearReviewScene.content,
            fontSize = TandemTypography.sectionTitle,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LeadFactSentence(fact: FactContent) {
    Row(Modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            fact.caption,
            Modifier.weight(1f, fill = false),
            color = yearReviewScene.secondary,
            fontSize = TandemTypography.cardTitle,
            lineHeight = TandemTypography.textLineHeight,
            textAlign = TextAlign.Center,
        )
        fact.explanation?.let {
            YearReviewExplanation(stringResource(it.title), stringResource(it.text), yearReviewScene.secondary)
        }
    }
}

@Composable
private fun FactCard(
    state: AppState,
    fact: FactContent,
) {
    val colors = yearReviewPaper(tandemPalette)
    val shape = RoundedCornerShape(TandemShapes.large)
    YearReviewBeside(
        figure = if (fact.amountMinor == null) fact.figure else yearReviewSizingText(state.privacyModeEnabled, fact.figure),
        figureStyle = TextStyle(fontSize = TandemTypography.amountField, fontWeight = FontWeight.Bold),
        artSize = CARD_ART_SIZE.yearReviewDrawnIn(),
        art = { YearReviewIllustration(fact.art, Modifier.size(CARD_ART_SIZE.yearReviewDrawnIn())) },
        modifier =
            Modifier
                // The shadow stays within the card's part, so that a view's edge never cuts it.
                .padding(bottom = CARD_ELEVATION)
                .testTag(YEAR_REVIEW_CARD_TAG)
                .shadow(CARD_ELEVATION, shape)
                .background(colors.paper, shape)
                .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small.yearReviewDrawnIn())
                .semantics(mergeDescendants = true) {},
    ) { space ->
        FactCardWords(state, fact, colors, space)
    }
}

@Composable
private fun FactCardWords(
    state: AppState,
    fact: FactContent,
    colors: YearReviewPaper,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        if (fact.amountMinor == null) {
            YearReviewOneLine(
                fact.figure,
                TandemTypography.amountField,
                colors.ink,
                weight = FontWeight.Bold,
                family = tandemAlloFamily(),
            )
        } else {
            YearReviewTicketAmount(state, fact.figure)
        }
        fact.note?.let { Text(it, color = colors.ink, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(fact.caption, Modifier.weight(1f), color = colors.faded, fontSize = TandemTypography.body)
            fact.explanation?.let { YearReviewExplanation(stringResource(it.title), stringResource(it.text), colors.faded) }
        }
    }
}

private val LEAD_ART_SIZE = 104.dp
private val TOWER_HEIGHT = 180.dp
private val LOW_TOWER_HEIGHT = 120.dp
private const val LOW_DRAWING_SHARE = 0.35f
private val CARD_ART_SIZE = 64.dp
private val CARD_ELEVATION = 6.dp
internal const val HUNDREDTHS = 100L
