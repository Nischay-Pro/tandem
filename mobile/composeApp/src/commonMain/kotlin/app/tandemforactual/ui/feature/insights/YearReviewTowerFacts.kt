@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.format.formatGroupedNumber
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformDeviceRegion
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_about
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_thickness
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_weight
import app.tandemforactual.ui.generated.resources.insights_year_review_cup_about
import app.tandemforactual.ui.generated.resources.insights_year_review_cup_size
import app.tandemforactual.ui.generated.resources.insights_year_review_cup_size_inches
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_coin_stack
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_coin_weight
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_cups_coffee
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_cups_tea
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_stack_height
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_stack_height_feet
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_taller_eiffel
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_taller_giraffe
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_taller_hoop
import app.tandemforactual.ui.generated.resources.insights_year_review_fact_taller_whale
import app.tandemforactual.ui.generated.resources.insights_year_review_length_kilometres
import app.tandemforactual.ui.generated.resources.insights_year_review_length_miles
import app.tandemforactual.ui.generated.resources.insights_year_review_share
import app.tandemforactual.ui.generated.resources.insights_year_review_share_of_height
import app.tandemforactual.ui.generated.resources.insights_year_review_taller_than
import app.tandemforactual.ui.generated.resources.insights_year_review_times_height
import app.tandemforactual.ui.generated.resources.insights_year_review_weight_kilograms
import app.tandemforactual.ui.generated.resources.insights_year_review_weight_pounds
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun cupStackContent(
    state: AppState,
    fact: YearReviewFact.CupStack,
): FactContent {
    val feet = yearReviewUsesFeet(platformDeviceRegion())
    val cups = if (fact.tea) Res.string.insights_year_review_fact_cups_tea else Res.string.insights_year_review_fact_cups_coffee
    val perCup = if (feet) Res.string.insights_year_review_cup_size_inches else Res.string.insights_year_review_cup_size
    val local = fact.local
    val note =
        if (local != null) {
            stringResource(Res.string.insights_year_review_taller_than, stringResource(local.name))
        } else {
            fact.tallerThan?.let { stringResource(it.sentence()) }
        }
    val beside = if (local != null) local.beside() else fact.tallerThan?.beside()
    return FactContent(
        YearReviewArt.CUP,
        heightText(state, fact.heightCm, feet),
        stringResource(cups, formatInteger(fact.count)),
        note = note,
        tower = { YearReviewTower(YearReviewPiece.CUP, fact.count.toLong(), fact.heightCm, beside, it) },
        explanation = FactExplanation(Res.string.insights_year_review_cup_about, perCup),
    )
}

@Composable
internal fun coinContent(
    state: AppState,
    fact: YearReviewFact.Coins,
): FactContent {
    val imperial = yearReviewUsesFeet(platformDeviceRegion())
    val coin = stringResource(fact.coin.name)
    val height = fact.pile.heightCm
    if (height == null) {
        return FactContent(
            YearReviewArt.COIN_STACK,
            weightText(state, fact.pile.weightGrams ?: 0L, imperial),
            stringResource(Res.string.insights_year_review_fact_coin_weight, coin),
            explanation = FactExplanation(Res.string.insights_year_review_coin_about, Res.string.insights_year_review_coin_weight),
        )
    }
    val landmark = fact.comparison?.landmark
    val beside = if (landmark != null) landmark.beside() else fact.tallerThan?.beside()
    return FactContent(
        YearReviewArt.COIN_STACK,
        heightText(state, height, imperial),
        stringResource(Res.string.insights_year_review_fact_coin_stack, coin),
        note = fact.comparison?.words() ?: fact.tallerThan?.let { stringResource(it.sentence()) },
        tower = { YearReviewTower(YearReviewPiece.COIN, fact.pile.count, height, beside, it) },
        explanation = FactExplanation(Res.string.insights_year_review_coin_about, Res.string.insights_year_review_coin_thickness),
    )
}

@Composable
private fun YearReviewHeightComparison.words(): String {
    val name = stringResource(landmark.name)
    return when (this) {
        is YearReviewHeightComparison.Taller -> {
            stringResource(Res.string.insights_year_review_taller_than, name)
        }

        is YearReviewHeightComparison.Times -> {
            stringResource(Res.string.insights_year_review_times_height, formatInteger(times.toInt()), name)
        }

        is YearReviewHeightComparison.Percent -> {
            val share = stringResource(Res.string.insights_year_review_share, percent)
            stringResource(Res.string.insights_year_review_share_of_height, share, name)
        }
    }
}

private fun YearReviewLocalLandmark.beside(): YearReviewBeside? = silhouette?.let { YearReviewBeside(it, heightCm) }

private fun YearReviewLandmark.beside(): YearReviewBeside =
    YearReviewBeside(
        when (this) {
            YearReviewLandmark.BASKETBALL_HOOP -> YearReviewSilhouette.HOOP
            YearReviewLandmark.GIRAFFE -> YearReviewSilhouette.GIRAFFE
            YearReviewLandmark.BLUE_WHALE_LENGTH -> YearReviewSilhouette.WHALE
            YearReviewLandmark.EIFFEL_TOWER -> YearReviewSilhouette.EIFFEL_TOWER
        },
        heightCm,
    )

/** A height in metres or feet, or from a kilometre or a mile on in those. */
@Composable
private fun heightText(
    state: AppState,
    centimetres: Long,
    feet: Boolean,
): String {
    val separators = state.budgetDisplaySettings.numberSeparators()
    if (!yearReviewIsLong(centimetres, feet)) {
        val unit = if (feet) Res.string.insights_year_review_fact_stack_height_feet else Res.string.insights_year_review_fact_stack_height
        return stringResource(unit, yearReviewHeightNumber(centimetres, feet, separators))
    }
    val unit = if (feet) Res.string.insights_year_review_length_miles else Res.string.insights_year_review_length_kilometres
    return stringResource(unit, formatGroupedNumber(yearReviewLongTenths(centimetres, feet) * TENTH_AS_HUNDREDTHS, 1, separators))
}

@Composable
private fun weightText(
    state: AppState,
    grams: Long,
    pounds: Boolean,
): String {
    val unit = if (pounds) Res.string.insights_year_review_weight_pounds else Res.string.insights_year_review_weight_kilograms
    val whole = yearReviewWholeWeight(grams, pounds) * HUNDREDTHS
    return stringResource(unit, formatGroupedNumber(whole, 0, state.budgetDisplaySettings.numberSeparators()))
}

private fun YearReviewLandmark.sentence(): StringResource =
    when (this) {
        YearReviewLandmark.BASKETBALL_HOOP -> Res.string.insights_year_review_fact_taller_hoop
        YearReviewLandmark.GIRAFFE -> Res.string.insights_year_review_fact_taller_giraffe
        YearReviewLandmark.BLUE_WHALE_LENGTH -> Res.string.insights_year_review_fact_taller_whale
        YearReviewLandmark.EIFFEL_TOWER -> Res.string.insights_year_review_fact_taller_eiffel
    }

private const val TENTH_AS_HUNDREDTHS = 10L
