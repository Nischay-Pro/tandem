package app.tandemforactual.ui

import app.tandemforactual.data.planning.MonthMoney
import app.tandemforactual.data.planning.TypicalMonth
import app.tandemforactual.data.planning.TypicalMonthSource
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.feature.planning.typicalMonthLabel
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_typical_average
import app.tandemforactual.ui.generated.resources.planning_typical_from_month
import app.tandemforactual.ui.generated.resources.planning_typical_last_month
import app.tandemforactual.ui.generated.resources.planning_typical_so_far
import kotlin.test.Test
import kotlin.test.assertEquals

class TypicalMonthLabelTest {
    private val money = MonthMoney(100, 50)

    @Test
    fun namesWhereTheFiguresComeFrom() {
        assertEquals(
            uiText(Res.string.planning_typical_from_month, "October 2026"),
            typicalMonthLabel(TypicalMonth(money, TypicalMonthSource.CHOSEN_MONTH, 0), "October 2026"),
        )
        assertEquals(
            uiText(Res.string.planning_typical_last_month),
            typicalMonthLabel(TypicalMonth(money, TypicalMonthSource.RECENT_FULL_MONTHS, 1), "November 2026"),
        )
        assertEquals(
            pluralUiText(Res.plurals.planning_typical_average, 3, 3),
            typicalMonthLabel(TypicalMonth(money, TypicalMonthSource.RECENT_FULL_MONTHS, 3), "November 2026"),
        )
        assertEquals(
            uiText(Res.string.planning_typical_so_far, "November 2026"),
            typicalMonthLabel(TypicalMonth(money, TypicalMonthSource.MONTH_SO_FAR, 0), "November 2026"),
        )
    }
}
