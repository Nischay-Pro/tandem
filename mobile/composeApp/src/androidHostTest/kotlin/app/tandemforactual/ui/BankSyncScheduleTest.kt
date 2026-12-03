package app.tandemforactual.ui

import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.feature.banking.customSyncInterval
import app.tandemforactual.ui.feature.banking.isCustomSyncInterval
import app.tandemforactual.ui.feature.banking.syncIntervalLabel
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_sync_every_12_hours
import app.tandemforactual.ui.generated.resources.bank_sync_every_day
import app.tandemforactual.ui.generated.resources.bank_sync_every_days
import app.tandemforactual.ui.generated.resources.bank_sync_every_hours
import app.tandemforactual.ui.generated.resources.bank_sync_every_minutes
import app.tandemforactual.ui.generated.resources.bank_sync_every_week
import app.tandemforactual.ui.generated.resources.bank_sync_never
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BankSyncScheduleTest {
    @Test
    fun namesIntervalsTheWayActualDoes() {
        assertEquals(uiText(Res.string.bank_sync_never), syncIntervalLabel(0))
        assertEquals(uiText(Res.string.bank_sync_every_12_hours), syncIntervalLabel(720))
        assertEquals(uiText(Res.string.bank_sync_every_day), syncIntervalLabel(1_440))
        assertEquals(uiText(Res.string.bank_sync_every_week), syncIntervalLabel(10_080))
        assertEquals(pluralUiText(Res.plurals.bank_sync_every_hours, 2, 2), syncIntervalLabel(120))
        assertEquals(pluralUiText(Res.plurals.bank_sync_every_minutes, 90, 90), syncIntervalLabel(90))
        assertEquals(pluralUiText(Res.plurals.bank_sync_every_days, 3, 3), syncIntervalLabel(4_320))
        assertEquals(pluralUiText(Res.plurals.bank_sync_every_hours, 1, 1), syncIntervalLabel(60))
    }

    @Test
    fun customIntervalsKeepActualsFifteenMinuteFloor() {
        assertEquals(180, customSyncInterval("3", 60))
        assertEquals(15, customSyncInterval("5", 1))
        assertNull(customSyncInterval("0", 60))
        assertNull(customSyncInterval("", 60))
    }

    @Test
    fun opensOnCustomOnlyForIntervalsThePresetsDoNotOffer() {
        assertFalse(isCustomSyncInterval(0))
        assertFalse(isCustomSyncInterval(1_440))
        assertTrue(isCustomSyncInterval(90))
    }
}
