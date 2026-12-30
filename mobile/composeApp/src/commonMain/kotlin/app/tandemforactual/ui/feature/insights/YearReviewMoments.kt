@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.fullWeekdayName
import app.tandemforactual.ui.core.format.weekdaysInLocaleOrder
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_biggest_one_off
import app.tandemforactual.ui.generated.resources.insights_year_review_biggest_purchase
import app.tandemforactual.ui.generated.resources.insights_year_review_multiple_categories
import app.tandemforactual.ui.generated.resources.insights_year_review_multiple_payees
import app.tandemforactual.ui.generated.resources.insights_year_review_row
import app.tandemforactual.ui.generated.resources.insights_year_review_story_highlights
import app.tandemforactual.ui.generated.resources.insights_year_review_weekday_habit
import app.tandemforactual.ui.generated.resources.insights_year_review_weekday_habit_tied
import org.jetbrains.compose.resources.stringResource

internal fun yearReviewHasMoments(report: YearReviewFigures): Boolean = report.biggestPurchase != null

@Composable
internal fun YearReviewMomentsPage(
    state: AppState,
    report: YearReviewFigures,
) {
    if (!yearReviewHasMoments(report)) return
    val hidden = yearReviewHiddenHere(report)
    val moments =
        Moments(
            weekday = report.mostTransactionsWeekday?.takeIf { report.mostTransactionsWeekdayCount >= MIN_WEEKDAY_PURCHASES },
            purchase = report.largestPurchases.firstOrNull { it.id !in hidden },
            hidden = hidden,
            undoable = LocalYearReviewHiding.current?.justHidden?.takeIf { it in hidden },
        )
    val weekday = moments.weekday
    YearReviewPageLayout(
        title = stringResource(Res.string.insights_year_review_story_highlights),
        hero = { MomentsHero(state, report, moments) },
        // Away from its figure the sentence is read with the day it speaks of.
        sentence = weekday?.let { { WeekdayHabit(report.weekdayPurchaseCounts, fullWeekdayName(it)) } },
        together =
            weekday?.let {
                {
                    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                        YearReviewFigure(fullWeekdayName(it))
                        WeekdayHabit(report.weekdayPurchaseCounts)
                    }
                }
            },
    ) { momentsDetail(state, report, moments) }
}

/** What the page has to show: a day, a purchase that isn't hidden, and the ways back to the ones that are. */
private class Moments(
    val weekday: Int?,
    val purchase: YearReviewPurchase?,
    val hidden: Set<String>,
    val undoable: String?,
)

@Composable
private fun MomentsHero(
    state: AppState,
    report: YearReviewFigures,
    moments: Moments,
) {
    when {
        moments.weekday != null -> {
            YearReviewFigure(fullWeekdayName(moments.weekday))
        }

        moments.purchase != null -> {
            PurchaseWithHide(state, moments.purchase, report, moments.undoable)
        }

        else -> {
            NothingLeft(state, moments)
        }
    }
}

@Composable
private fun momentsDetail(
    state: AppState,
    report: YearReviewFigures,
    moments: Moments,
): List<YearReviewAtom> {
    if (moments.weekday == null) return emptyList()
    val weekdays =
        yearReviewWeekdayAtom(
            report.weekdayPurchaseCounts,
            yearReviewWeekOrder(state.budgetDisplaySettings?.firstDayOfWeekIdx, weekdaysInLocaleOrder()),
        )
    val last =
        moments.purchase?.let { purchaseAtom(state, it, report, moments.undoable) }
            ?: YearReviewAtom { NothingLeft(state, moments) }
    return listOf(weekdays, last)
}

/** In the card's place once every purchase is hidden. */
@Composable
private fun NothingLeft(
    state: AppState,
    moments: Moments,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        YearReviewHideSlot(state, null, moments.undoable)
        YearReviewShowHidden(moments.hidden)
    }
}

private fun purchaseAtom(
    state: AppState,
    purchase: YearReviewPurchase,
    report: YearReviewFigures,
    undoable: String?,
): YearReviewAtom =
    YearReviewAtom(
        pieces =
            listOf(
                YearReviewAtom { YearReviewTicketPiece { PurchaseTicketTop(state, purchase) } },
                YearReviewAtom { YearReviewTicketPiece { PurchaseTicketStub(state, report, purchase) } },
                YearReviewAtom { YearReviewHideSlot(state, purchase, undoable) },
            ),
    ) { PurchaseWithHide(state, purchase, report, undoable) }

@Composable
private fun PurchaseWithHide(
    state: AppState,
    purchase: YearReviewPurchase,
    report: YearReviewFigures,
    undoable: String?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        PurchaseTicket(state, purchase, report)
        YearReviewHideSlot(state, purchase, undoable)
    }
}

@Composable
private fun PurchaseTicket(
    state: AppState,
    purchase: YearReviewPurchase,
    report: YearReviewFigures,
) {
    YearReviewTicket(
        top = { PurchaseTicketTop(state, purchase) },
        stub = { PurchaseTicketStub(state, report, purchase) },
    )
}

@Composable
private fun PurchaseTicketTop(
    state: AppState,
    purchase: YearReviewPurchase,
) {
    val secret = state.namesHidden || state.privacyModeEnabled
    val art =
        if (secret) {
            YearReviewArt.SHOPPING_BAG
        } else {
            yearReviewPurchaseArt(purchase.category, purchase.multipleCategories)
        }
    YearReviewTicketTop(art, yearReviewSizingText(state.privacyModeEnabled, state.maskedCurrency(purchase.amountMinor))) {
        val label =
            if (purchase.oneOff) {
                Res.string.insights_year_review_biggest_one_off
            } else {
                Res.string.insights_year_review_biggest_purchase
            }
        YearReviewTicketText(stringResource(label), emphasized = false)
        YearReviewTicketAmount(state, state.maskedCurrency(purchase.amountMinor))
    }
}

@Composable
private fun PurchaseTicketStub(
    state: AppState,
    report: YearReviewFigures,
    purchase: YearReviewPurchase,
) {
    val secret = state.namesHidden || state.privacyModeEnabled
    val named = report.allCategorySpending.firstOrNull { !purchase.multipleCategories && it.name == purchase.category }
    val payee =
        if (purchase.multiplePayees) {
            stringResource(Res.string.insights_year_review_multiple_payees)
        } else {
            maskedName(purchase.payee)
        }
    val category =
        if (purchase.multipleCategories) {
            stringResource(Res.string.insights_year_review_multiple_categories)
        } else {
            maskedName(purchase.category)
        }
    YearReviewTicketStub(
        stub = {
            YearReviewTicketText(payee, emphasized = true)
            YearReviewTicketText(category, emphasized = false)
            YearReviewTicketText(formatLiveDate(purchase.date), emphasized = false)
        },
        mark = { size ->
            YearReviewPayeeDisc(
                state,
                name = if (secret || purchase.multiplePayees) "" else purchase.payee,
                rank = null,
                size = size,
                tint = yearReviewItemColor(yearReviewColorIndex(named.takeUnless { secret }?.id, report.categories.map { it.id }, 0)),
                category = named.takeUnless { secret },
            )
        },
    )
}

/** How often the busiest weekday, the page's headline, was bought on. */
@Composable
private fun WeekdayHabit(
    counts: List<Int>,
    day: String? = null,
) {
    val most = counts.maxOrNull() ?: return
    val habit =
        if (counts.count { it == most } == 1) {
            Res.string.insights_year_review_weekday_habit
        } else {
            Res.string.insights_year_review_weekday_habit_tied
        }
    val sentence = stringResource(habit, formatInteger(most))
    val spoken = day?.let { stringResource(Res.string.insights_year_review_row, it, sentence) }
    YearReviewCaption(sentence, Modifier.semantics { spoken?.let { contentDescription = it } })
}

private const val MIN_WEEKDAY_PURCHASES = 3
