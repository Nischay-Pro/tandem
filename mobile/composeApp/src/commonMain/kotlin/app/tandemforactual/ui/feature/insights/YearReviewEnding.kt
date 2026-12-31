@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_ending_debt
import app.tandemforactual.ui.generated.resources.insights_year_review_ending_kept
import app.tandemforactual.ui.generated.resources.insights_year_review_ending_kept_hidden
import app.tandemforactual.ui.generated.resources.insights_year_review_ending_spent_less
import app.tandemforactual.ui.generated.resources.insights_year_review_ending_spent_less_hidden
import app.tandemforactual.ui.generated.resources.insights_year_review_ending_tracked
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The one good, true thing to end the year on. */
internal sealed interface YearReviewEnding {
    data class Kept(
        val percent: Int,
    ) : YearReviewEnding

    data object DebtDown : YearReviewEnding

    data class SpentLess(
        val percent: Int,
    ) : YearReviewEnding

    data class Tracked(
        val days: Int,
    ) : YearReviewEnding
}

/** The share of income left over, 0 when nothing was or it can't be told. */
private fun yearReviewKeptPercent(report: YearReviewFigures): Int =
    yearReviewPercent(report.netAfterSpendingMinor, report.incomeMinor)
        .takeIf { report.unconvertedTransactionCurrencies.isEmpty() } ?: 0

/** Money left over and no more card debt, both for certain. Loans and mortgages don't count. */
internal fun yearReviewClearlyGoodYear(report: YearReviewFigures): Boolean =
    yearReviewKeptPercent(report) >= WORTH_SAYING_PERCENT && report.cardDebtGrew == false

/** Little or nothing left over, or more card debt. A year without income or a needed rate can't be told by its money. */
internal fun yearReviewHardYear(report: YearReviewFigures): Boolean {
    val moneyKnown = report.incomeMinor > 0 && report.unconvertedTransactionCurrencies.isEmpty()
    return report.cardDebtGrew == true || (moneyKnown && yearReviewKeptPercent(report) < WORTH_SAYING_PERCENT)
}

/** The most worth saying of what is true; money is only claimed when every amount could be converted. */
internal fun yearReviewEnding(report: YearReviewFigures): YearReviewEnding? {
    val complete = report.unconvertedTransactionCurrencies.isEmpty()
    // Money left over is no praise while the cards owe more.
    val kept = yearReviewKeptPercent(report).takeIf { report.cardDebtGrew != true } ?: 0
    val before = report.previousYear?.spendingMinor ?: 0L
    val less = yearReviewPercent(before - report.spendingMinor, before).takeIf { complete } ?: 0
    return when {
        kept >= GREAT_KEPT_PERCENT -> YearReviewEnding.Kept(kept)
        report.debtBalanceReductionMinor != null -> YearReviewEnding.DebtDown
        less >= WORTH_SAYING_PERCENT -> YearReviewEnding.SpentLess(less)
        kept >= WORTH_SAYING_PERCENT -> YearReviewEnding.Kept(kept)
        report.purchaseDayCount > 0 -> YearReviewEnding.Tracked(report.purchaseDayCount)
        else -> null
    }
}

@Composable
internal fun YearReviewEndingSentence(
    report: YearReviewFigures,
    amountsHidden: Boolean,
) {
    val sentence =
        when (val ending = yearReviewEnding(report)) {
            is YearReviewEnding.Kept -> {
                if (amountsHidden) {
                    stringResource(Res.string.insights_year_review_ending_kept_hidden)
                } else {
                    stringResource(Res.string.insights_year_review_ending_kept, ending.percent)
                }
            }

            is YearReviewEnding.SpentLess -> {
                if (amountsHidden) {
                    stringResource(Res.string.insights_year_review_ending_spent_less_hidden)
                } else {
                    stringResource(Res.string.insights_year_review_ending_spent_less, ending.percent)
                }
            }

            is YearReviewEnding.Tracked -> {
                pluralStringResource(Res.plurals.insights_year_review_ending_tracked, ending.days, ending.days)
            }

            YearReviewEnding.DebtDown -> {
                stringResource(Res.string.insights_year_review_ending_debt)
            }

            null -> {
                return
            }
        }
    Text(
        sentence,
        color = yearReviewScene.content,
        fontSize = TandemTypography.pageTitle,
        fontFamily = tandemAlloFamily(),
        fontWeight = FontWeight.Medium,
        lineHeight = TandemTypography.textLineHeight,
    )
}

private const val GREAT_KEPT_PERCENT = 20
private const val WORTH_SAYING_PERCENT = 5
