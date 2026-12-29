@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_balances_title
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage
import app.tandemforactual.ui.generated.resources.insights_year_review_card_debt_down
import app.tandemforactual.ui.generated.resources.insights_year_review_card_debt_up
import app.tandemforactual.ui.generated.resources.insights_year_review_credit_cards
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_down
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_unchanged
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_up
import app.tandemforactual.ui.generated.resources.insights_year_review_investment_history_note
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_change
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_down
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_steady
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_up
import app.tandemforactual.ui.generated.resources.insights_year_review_other_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_part_down
import app.tandemforactual.ui.generated.resources.insights_year_review_part_up
import app.tandemforactual.ui.generated.resources.insights_year_review_retirement_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_row
import kotlin.math.abs
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Page 9: how net worth moved, the account classes behind it, and the plans as they stand today. */
@Composable
internal fun YearReviewBalancesPage(
    state: AppState,
    report: YearReviewFigures,
    snapshot: YearReviewTandemSnapshot,
    navigation: AppNavigation,
) {
    YearReviewPageLayout(
        title = stringResource(Res.string.insights_year_review_balances_title),
        hero = { YearReviewNetWorthFigure(state, report) },
        sentence = report.netWorthChangeMinor?.let { change -> { YearReviewNetWorthSentence(change, report.year) } },
    ) {
        yearReviewClassSteps(state, report) + yearReviewPlanAtoms(state, snapshot, navigation)
    }
}

@Composable
private fun YearReviewNetWorthFigure(
    state: AppState,
    report: YearReviewFigures,
) {
    val change = report.netWorthChangeMinor ?: return
    if (change != 0L) YearReviewAmountFigure(state, change)
}

@Composable
private fun YearReviewNetWorthSentence(
    change: Long,
    year: Int,
) {
    YearReviewCaption(
        when {
            change == 0L -> stringResource(Res.string.insights_year_review_net_worth_steady)
            change < 0L -> stringResource(Res.string.insights_year_review_net_worth_down, year)
            else -> stringResource(Res.string.insights_year_review_net_worth_up, year)
        },
    )
}

private fun accountClassLabel(accountClass: AccountClass): StringResource? =
    when (accountClass) {
        AccountClass.EVERYDAY -> null
        AccountClass.INVESTMENT -> Res.string.insights_year_review_brokerage
        AccountClass.RETIREMENT -> Res.string.insights_year_review_retirement_accounts
        AccountClass.CRYPTO -> Res.string.insights_year_review_crypto_accounts
        AccountClass.DEBT -> Res.string.insights_year_review_debt_accounts
    }

/** A part of the net worth change: its words, and the change as net worth felt it. */
private data class YearReviewSwing(
    val label: String,
    val amount: String,
    val spoken: String,
    val changeMinor: Long,
    val color: Color,
    val amountColor: Color,
)

@Composable
private fun yearReviewSwings(
    state: AppState,
    report: YearReviewFigures,
): List<YearReviewSwing> {
    val changes = report.accountClassChanges.filter { it.accountClass != AccountClass.EVERYDAY }
    val classes =
        changes.mapNotNull { change ->
            val label = accountClassLabel(change.accountClass)?.let { stringResource(it) } ?: return@mapNotNull null
            if (change.accountClass == AccountClass.DEBT) {
                yearReviewDebtSwing(state, change.changeMinor, YearReviewDebtWords.LOANS)
            } else {
                yearReviewSwing(state, label, change.changeMinor)
            }
        }
    val card = report.cardChange?.takeIf { it.balanceChangeMinor != 0L }
    val parts = classes + listOfNotNull(card?.let { yearReviewCardSwing(state, it) })
    val listed = changes.sumOf { it.changeMinor } + (card?.balanceChangeMinor ?: 0L)
    val remainder = yearReviewRemainder(report.netWorthChangeMinor, listOf(listed))
    if (parts.isEmpty() || remainder == null || remainder == 0L) return parts
    val label = stringResource(Res.string.insights_year_review_other_accounts)
    return parts + yearReviewSwing(state, label, remainder)
}

/** Up or down in words, so a part reads without its colour and while the amount is hidden. */
@Composable
private fun yearReviewSwing(
    state: AppState,
    label: String,
    changeMinor: Long,
): YearReviewSwing {
    val trend = yearReviewTrend(changeMinor)
    val color = if (trend == YearReviewTrend.DOWN) tandemPalette.warning else tandemPalette.positive

    @Composable
    fun words(amount: String): String =
        when (trend) {
            YearReviewTrend.UP -> stringResource(Res.string.insights_year_review_part_up, amount)
            YearReviewTrend.DOWN -> stringResource(Res.string.insights_year_review_part_down, amount)
            YearReviewTrend.SAME -> amount
        }

    val spoken = words(yearReviewSpokenAmount(state, abs(changeMinor)))
    return YearReviewSwing(
        label = label,
        amount = words(state.maskedCurrency(abs(changeMinor))),
        spoken = stringResource(Res.string.insights_year_review_row, label, spoken),
        changeMinor = changeMinor,
        color = color,
        amountColor = tandemPalette.text,
    )
}

@Composable
private fun yearReviewCardSwing(
    state: AppState,
    change: YearReviewCardChange,
): YearReviewSwing =
    if (yearReviewCardReadsAsDebt(change)) {
        yearReviewDebtSwing(state, change.balanceChangeMinor, YearReviewDebtWords.CARDS)
    } else {
        yearReviewSwing(state, stringResource(Res.string.insights_year_review_credit_cards), change.balanceChangeMinor)
    }

private enum class YearReviewDebtWords(
    val down: StringResource,
    val up: StringResource,
) {
    LOANS(Res.string.insights_year_review_debt_down, Res.string.insights_year_review_debt_up),
    CARDS(Res.string.insights_year_review_card_debt_down, Res.string.insights_year_review_card_debt_up),
}

/** Debt says which way what is owed went. */
@Composable
private fun yearReviewDebtSwing(
    state: AppState,
    changeMinor: Long,
    words: YearReviewDebtWords,
): YearReviewSwing {
    val trend = yearReviewDebtTrend(changeMinor)
    val label =
        stringResource(
            when (trend) {
                YearReviewTrend.DOWN -> words.down
                YearReviewTrend.UP -> words.up
                YearReviewTrend.SAME -> Res.string.insights_year_review_debt_unchanged
            },
        )
    val color =
        when (trend) {
            YearReviewTrend.DOWN -> tandemPalette.positive
            YearReviewTrend.UP -> tandemPalette.warning
            YearReviewTrend.SAME -> tandemPalette.text
        }
    return YearReviewSwing(
        label = label,
        amount = state.maskedCurrency(abs(changeMinor)),
        spoken = stringResource(Res.string.insights_year_review_row, label, yearReviewSpokenAmount(state, abs(changeMinor))),
        changeMinor = changeMinor,
        color = color,
        amountColor = color,
    )
}

/** One picture: each part starts where the one before ended, and together they make the net worth change. */
@Composable
private fun yearReviewClassSteps(
    state: AppState,
    report: YearReviewFigures,
): List<YearReviewAtom> {
    val swings = yearReviewSwings(state, report)
    if (swings.isEmpty()) return emptyList()
    val total = report.netWorthChangeMinor
    val steps = yearReviewWaterfall(swings.map { it.changeMinor })
    val zero = steps.first().start
    val reveal = rememberYearReviewReveal()
    val invested =
        report.accountClassChanges.any { it.accountClass == AccountClass.INVESTMENT || it.accountClass == AccountClass.CRYPTO }
    val card = yearReviewSurfaceCard(ruled = false)

    fun row(content: @Composable () -> Unit) =
        YearReviewAtom(card) {
            val vertical = TandemSpacing.small.yearReviewDrawnIn()
            Box(Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = vertical)) { content() }
        }
    val rows = mutableListOf<YearReviewAtom>()
    swings.forEachIndexed { index, swing -> rows += row { YearReviewStepRow(swing, steps[index], zero, reveal) } }
    if (total != null) {
        rows += row { YearReviewNetStep(state, total, YearReviewStep(zero, steps.last().end), zero, reveal) }
    }
    if (invested) {
        rows +=
            row {
                Text(
                    stringResource(Res.string.insights_year_review_investment_history_note),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
    }
    return rows
}

/** The whole change under the parts that make it up. */
@Composable
private fun YearReviewNetStep(
    state: AppState,
    total: Long,
    step: YearReviewStep,
    zero: Float,
    reveal: State<Float>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium.yearReviewDrawnIn())) {
        if (!LocalYearReviewFirstRow.current) DividerLine()
        val label = stringResource(Res.string.insights_year_review_net_worth_change)
        val spoken = stringResource(Res.string.insights_year_review_row, label, yearReviewSpokenAmount(state, total))
        val whole = YearReviewSwing(label, "", spoken, total, tandemPalette.accent, tandemPalette.text)
        YearReviewStepRow(whole, step, zero, reveal)
    }
}

@Composable
private fun YearReviewStepRow(
    swing: YearReviewSwing,
    step: YearReviewStep,
    zero: Float,
    reveal: State<Float>,
) {
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = swing.spoken },
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        YearReviewPair(
            first = {
                Text(swing.label, color = tandemPalette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
            },
            second = {
                YearReviewOneLine(swing.amount, TandemTypography.compactBody, swing.amountColor, weight = FontWeight.SemiBold)
            },
        )
        val low = minOf(step.start, step.end)
        val span = if (swing.changeMinor == 0L) 0f else maxOf(abs(step.end - step.start), STEP_MIN_SHARE)
        val from = minOf(low, 1f - span)
        ProgressBar(
            from + span * reveal.grown(),
            swing.color,
            marker = zero.takeIf { it > 0f },
            style = yearReviewBarStyle(),
            start = from,
        )
    }
}

private const val STEP_MIN_SHARE = 0.02f
