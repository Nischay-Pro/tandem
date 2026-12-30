@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette

/** A torn-off ticket: [YearReviewTicketTop] above [YearReviewTicketStub], which also stand alone. */
@Composable
internal fun YearReviewTicket(
    top: @Composable () -> Unit,
    stub: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        top()
        stub()
    }
}

/** One half of a ticket split between views, read as one sentence. */
@Composable
internal fun YearReviewTicketPiece(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) { content() }
}

/** The ticket down to its perforation. */
@Composable
internal fun YearReviewTicketTop(
    art: YearReviewArt,
    figure: String,
    body: @Composable () -> Unit,
) {
    val colors = yearReviewPaper(tandemPalette)
    val top = ticketHalf(with(LocalDensity.current) { NOTCH_RADIUS.toPx() }, top = true)
    YearReviewBeside(
        figure = figure,
        figureStyle = TextStyle(fontSize = TandemTypography.amountField, fontWeight = FontWeight.Bold),
        artSize = TICKET_ART_SIZE.yearReviewDrawnIn(),
        art = { YearReviewIllustration(art, Modifier.size(TICKET_ART_SIZE.yearReviewDrawnIn())) },
        modifier =
            Modifier
                .padding(horizontal = TandemSpacing.small)
                .testTag(YEAR_REVIEW_CARD_TAG)
                .shadow(TICKET_ELEVATION, top)
                .background(colors.paper, top)
                .padding(TandemSpacing.large.yearReviewDrawnIn()),
    ) { space ->
        Column(space, horizontalAlignment = Alignment.CenterHorizontally) { body() }
    }
}

/** The perforation and the [stub] beside its [mark]. */
@Composable
internal fun YearReviewTicketStub(
    stub: @Composable () -> Unit,
    mark: @Composable (Dp) -> Unit,
) {
    val colors = yearReviewPaper(tandemPalette)
    val notch = with(LocalDensity.current) { NOTCH_RADIUS.toPx() }
    val bottom = ticketHalf(notch, top = false)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TandemSpacing.small)
            // The shadow stays within the part, so that a view's edge never cuts it.
            .padding(bottom = TICKET_ELEVATION)
            .testTag(YEAR_REVIEW_CARD_TAG)
            .shadow(TICKET_ELEVATION, bottom)
            .background(colors.paper, bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.fillMaxWidth().height(NOTCH_RADIUS * 2)) {
            val thick = 2.dp.toPx()
            // Half the stroke below the edge: at the top of a view the other half would be cut off.
            drawLine(
                colors.faded,
                Offset(notch * 2, thick / 2),
                Offset(size.width - notch * 2, thick / 2),
                thick,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
            )
        }
        // Large text in a low window needs the mark's width for the names.
        val crowded = LocalYearReviewPage.current?.compact == true && LocalDensity.current.fontScale >= YEAR_REVIEW_LARGE_TEXT_SCALE
        BesideWhereWordsFit(
            words = { Column { stub() } },
            mark = { if (!crowded) mark(TICKET_ART_SIZE) },
            modifier =
                Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium.yearReviewDrawnIn()),
        )
    }
}

/** [mark] at the end of [words], left out where it would leave the longest word too little room to stay whole. */
@Composable
private fun BesideWhereWordsFit(
    words: @Composable () -> Unit,
    mark: @Composable () -> Unit,
    modifier: Modifier,
) {
    Layout(listOf(words, mark), modifier) { (wordParts, marks), constraints ->
        val gap = TandemSpacing.medium.roundToPx()
        val longest = wordParts.first().minIntrinsicWidth(Constraints.Infinity)
        val beside =
            marks.firstOrNull()?.measure(Constraints())?.takeIf { longest + gap + it.width <= constraints.maxWidth }
        val room = constraints.maxWidth - (beside?.let { it.width + gap } ?: 0)
        val text = wordParts.first().measure(Constraints(maxWidth = room))
        val height = maxOf(text.height, beside?.height ?: 0)
        layout(constraints.maxWidth, height) {
            text.placeRelative(0, (height - text.height) / 2)
            beside?.placeRelative(constraints.maxWidth - beside.width, (height - beside.height) / 2)
        }
    }
}

/** Half of the ticket, with a quarter circle bitten out of each corner on the perforated edge. */
private fun ticketHalf(
    notch: Float,
    top: Boolean,
): Shape =
    GenericShape { size, _ ->
        val w = size.width
        val h = size.height

        fun bite(
            x: Float,
            y: Float,
            start: Float,
        ) = arcTo(Rect(Offset(x - notch, y - notch), Size(notch * 2, notch * 2)), start, -QUARTER_TURN, false)
        if (top) {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h - notch)
            bite(w, h, THREE_QUARTER_TURN)
            lineTo(notch, h)
            bite(0f, h, 0f)
        } else {
            moveTo(notch, 0f)
            lineTo(w - notch, 0f)
            bite(w, 0f, 2 * QUARTER_TURN)
            lineTo(w, h)
            lineTo(0f, h)
            lineTo(0f, notch)
            bite(0f, 0f, QUARTER_TURN)
        }
        close()
    }

@Composable
internal fun YearReviewTicketText(
    text: String,
    emphasized: Boolean,
) {
    val colors = yearReviewPaper(tandemPalette)
    Text(
        text,
        color = if (emphasized) colors.ink else colors.faded,
        fontSize = if (emphasized) TandemTypography.cardTitle else TandemTypography.body,
        fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
    )
}

/** A large amount on paper: whole on one line, or masked. */
@Composable
internal fun YearReviewTicketAmount(
    state: AppState,
    amount: String,
) {
    val ink = yearReviewPaper(tandemPalette).ink
    if (state.privacyModeEnabled) {
        PrivacyAmountText(
            amount,
            true,
            color = ink,
            fontSize = TandemTypography.amountField,
            fontWeight = FontWeight.Bold,
            revealOnOneLine = true,
        )
    } else {
        YearReviewOneLine(amount, TandemTypography.amountField, ink, weight = FontWeight.Bold)
    }
}

private val NOTCH_RADIUS = 12.dp
private val TICKET_ELEVATION = 8.dp
private val TICKET_ART_SIZE = 64.dp
private const val THREE_QUARTER_TURN = 270f
private const val QUARTER_TURN = 90f
