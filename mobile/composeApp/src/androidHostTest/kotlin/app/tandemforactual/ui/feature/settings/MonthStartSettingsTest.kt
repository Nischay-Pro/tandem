package app.tandemforactual.ui.feature.settings

import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.settings_month_start_calendar
import app.tandemforactual.ui.generated.resources.settings_month_start_nd
import app.tandemforactual.ui.generated.resources.settings_month_start_rd
import app.tandemforactual.ui.generated.resources.settings_month_start_st
import app.tandemforactual.ui.generated.resources.settings_month_start_th
import kotlin.test.Test
import kotlin.test.assertEquals

class MonthStartSettingsTest {
    @Test
    fun daysReadAsOrdinals() {
        assertEquals(
            listOf(
                uiText(Res.string.settings_month_start_calendar),
                uiText(Res.string.settings_month_start_nd, 2),
                uiText(Res.string.settings_month_start_rd, 3),
                uiText(Res.string.settings_month_start_th, 4),
                uiText(Res.string.settings_month_start_th, 11),
                uiText(Res.string.settings_month_start_st, 21),
                uiText(Res.string.settings_month_start_nd, 22),
                uiText(Res.string.settings_month_start_rd, 23),
            ),
            listOf(1, 2, 3, 4, 11, 21, 22, 23).map(::monthStartLabel),
        )
    }

    @Test
    fun theMonthStartIsKeptWithTheOtherSettings() {
        val state = AppState()
        assertEquals(MonthStart(1, previousWorkingDay = false), state.monthStart)
        state.monthStartDay = 25
        state.monthStartPreviousWorkingDay = true
        val restored = AppState().apply { restorePersistentSettings(state.persistentSettings()) }
        assertEquals(MonthStart(25, previousWorkingDay = true), restored.monthStart)
        restored.restorePersistentSettings(mapOf("monthStartDay" to "31"))
        assertEquals(MonthStart.MAX_DAY, restored.monthStartDay)
    }
}
