package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.ui.core.EARLIEST_TYPED_YEAR
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.LATEST_TYPED_YEAR

/** The spouse's Social Security benefit as typed: whole dollars a month and an optional birth year. */
internal class SpouseDraft(
    saved: SpouseBenefit?,
) {
    var monthly by mutableStateOf(saved?.let { (it.monthlyMinor / HUNDREDTHS_PER_UNIT).toString() }.orEmpty())
    var birthYear by mutableStateOf(saved?.birthYear?.toString().orEmpty())

    val birthYearOrNull: Int? get() = birthYear.toIntOrNull()?.takeIf { it in EARLIEST_TYPED_YEAR..LATEST_TYPED_YEAR }

    fun toBenefit(): SpouseBenefit? =
        monthly
            .toLongOrNull()
            ?.takeIf {
                it > 0
            }?.let { SpouseBenefit(it * HUNDREDTHS_PER_UNIT, birthYearOrNull) }
}
