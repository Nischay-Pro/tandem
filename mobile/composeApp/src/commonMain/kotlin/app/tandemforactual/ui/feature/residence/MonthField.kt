@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.residence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.ui.core.EARLIEST_TYPED_YEAR
import app.tandemforactual.ui.core.LATEST_TYPED_YEAR
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.MONTH_START
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.formatShortMonth
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.wholeSpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.residence_since
import app.tandemforactual.ui.generated.resources.residence_span
import app.tandemforactual.ui.generated.resources.residence_year
import org.jetbrains.compose.resources.stringResource

private const val MONTH_PILL_COLUMNS = 4

/** A month typed as a year and picked from the twelve months, kept as yyyy-MM once the year is complete. */
@Composable
internal fun MonthField(
    id: String,
    label: String,
    year: String,
    month: Int,
    onYear: (String) -> Unit,
    onMonth: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Text(label, color = tandemPalette.muted, fontSize = TandemTypography.label)
        FormNumberField(
            id,
            stringResource(Res.string.residence_year),
            wholeSpec(YEAR_LENGTH),
            year.ifEmpty { null },
            { onYear(it.orEmpty()) },
            placeholder = "e.g. 2021",
        )
        PillGrid((1..MONTHS_PER_YEAR).map { it to monthName(it) }, month, onMonth, columns = MONTH_PILL_COLUMNS)
    }
}

internal fun monthName(month: Int): String = formatShortMonthName(month)

internal fun monthId(
    year: String,
    month: Int,
): String? =
    year
        .takeIf {
            it.length == YEAR_LENGTH && it.toInt() in EARLIEST_TYPED_YEAR..LATEST_TYPED_YEAR
        }?.let { "$it-${month.toString().padStart(2, '0')}" }

internal fun monthText(monthId: String): String = formatShortMonth(monthId.take(YEAR_LENGTH).toInt(), monthId.drop(MONTH_START).toInt())

/** "Jan 2018 to Jun 2023" or "Since Jul 2023". */
@Composable
internal fun spanText(period: JurisdictionPeriod): String =
    period.through?.let { stringResource(Res.string.residence_span, monthText(period.from), monthText(it)) }
        ?: stringResource(Res.string.residence_since, monthText(period.from))
