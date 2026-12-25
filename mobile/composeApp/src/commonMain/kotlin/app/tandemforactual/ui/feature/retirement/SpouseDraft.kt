package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.ui.core.EARLIEST_TYPED_YEAR
import app.tandemforactual.ui.core.LATEST_TYPED_YEAR
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.toHundredths

/** The spouse's Social Security benefit as typed: dollars a month and an optional birth year. */
internal class SpouseDraft(
    saved: SpouseBenefit?,
) {
    var monthly by mutableStateOf(saved?.monthlyMinor?.hundredthsText())
    var birthYear by mutableStateOf(saved?.birthYear?.toString())

    val birthYearOrNull: Int? get() = birthYear?.toIntOrNull()?.takeIf { it in EARLIEST_TYPED_YEAR..LATEST_TYPED_YEAR }

    /** Typed text that isn't a year the benefit could keep; an empty field is fine. */
    val birthYearInvalid: Boolean get() = !birthYear.isNullOrBlank() && birthYearOrNull == null

    val birthYearOutOfRange: Boolean get() = birthYear?.length == YEAR_LENGTH && birthYearOrNull == null

    fun toBenefit(): SpouseBenefit? = monthly.toHundredths()?.takeIf { it > 0 }?.let { SpouseBenefit(it, birthYearOrNull) }
}
