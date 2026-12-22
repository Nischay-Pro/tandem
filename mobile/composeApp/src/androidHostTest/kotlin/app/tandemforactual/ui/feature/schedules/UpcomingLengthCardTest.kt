package app.tandemforactual.ui.feature.schedules

import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_current_month
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_custom
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_days
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_months
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_one_day
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_one_month
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_one_week
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_two_weeks
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_weeks
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_years
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UpcomingLengthCardTest {
    @Test
    fun namesLengthsTheWayActualDoes() {
        assertEquals(uiText(Res.string.schedules_upcoming_length_one_day), upcomingLengthLabel("1"))
        assertEquals(uiText(Res.string.schedules_upcoming_length_one_week), upcomingLengthLabel("7"))
        assertEquals(uiText(Res.string.schedules_upcoming_length_two_weeks), upcomingLengthLabel("14"))
        assertEquals(uiText(Res.string.schedules_upcoming_length_one_month), upcomingLengthLabel("oneMonth"))
        assertEquals(uiText(Res.string.schedules_upcoming_length_current_month), upcomingLengthLabel("currentMonth"))
        assertEquals(pluralUiText(Res.plurals.schedules_upcoming_length_weeks, 3, 3), upcomingLengthLabel("3-week"))
        assertEquals(pluralUiText(Res.plurals.schedules_upcoming_length_months, 2, 2), upcomingLengthLabel("2-month"))
        assertEquals(pluralUiText(Res.plurals.schedules_upcoming_length_years, 1, 1), upcomingLengthLabel("1-year"))
        assertEquals(pluralUiText(Res.plurals.schedules_upcoming_length_days, 30, 30), upcomingLengthLabel("30"))
        assertEquals(uiText(Res.string.schedules_upcoming_length_custom), upcomingLengthLabel("2-fortnight"))
    }

    @Test
    fun customLengthsNeedAWholeNumberOfAtLeastOne() {
        assertEquals("3-week", customUpcomingLength("3", "week"))
        assertEquals("12-month", customUpcomingLength("12", "month"))
        assertNull(customUpcomingLength("0", "day"))
        assertNull(customUpcomingLength("", "day"))
    }
}
