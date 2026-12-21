package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.planning.CategoryForecast
import app.tandemforactual.data.planning.ForecastBasis
import app.tandemforactual.data.planning.ForecastStatus
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_forecast_from_history
import app.tandemforactual.ui.generated.resources.insights_forecast_from_pace
import app.tandemforactual.ui.generated.resources.insights_forecast_spent
import app.tandemforactual.ui.generated.resources.insights_forecast_spent_of
import app.tandemforactual.ui.generated.resources.insights_nothing_budgeted
import kotlin.test.Test
import kotlin.test.assertEquals

class ForecastRowDetailsTest {
    private fun category(
        limit: Long?,
        basis: ForecastBasis,
    ) = CategoryForecast("rent", 185_000, 185_000, limit, basis, 6, ForecastStatus.ON_TRACK, null)

    private val money = { minor: Long -> "$$minor" }

    @Test
    fun aBudgetedCategoryShowsSpentOutOfWhatItHadNotWhatIsLeft() {
        assertEquals(
            listOf(
                uiText(Res.string.insights_forecast_spent_of, "$185000", "$185000"),
                pluralUiText(Res.plurals.insights_forecast_from_history, 6, 6),
            ),
            forecastRowDetails(category(185_000, ForecastBasis.HISTORY), money),
        )
    }

    @Test
    fun aCategoryWithNothingToSpendSaysSo() {
        assertEquals(
            listOf(
                uiText(Res.string.insights_forecast_spent, "$185000"),
                uiText(Res.string.insights_nothing_budgeted),
                uiText(Res.string.insights_forecast_from_pace),
            ),
            forecastRowDetails(category(null, ForecastBasis.PACE), money),
        )
        assertEquals(
            listOf(uiText(Res.string.insights_forecast_spent_of, "$185000", "$200")),
            forecastRowDetails(category(200, ForecastBasis.FINAL), money),
        )
    }
}
