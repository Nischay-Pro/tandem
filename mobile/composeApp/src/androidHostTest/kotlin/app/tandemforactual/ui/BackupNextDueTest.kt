package app.tandemforactual.ui

import app.tandemforactual.ui.core.format.platformIsoDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.updateBackupLog
import app.tandemforactual.ui.feature.export.BackupEncryption
import app.tandemforactual.ui.feature.export.lastBackup
import app.tandemforactual.ui.feature.export.nextBackupNote
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_next
import app.tandemforactual.ui.generated.resources.backup_next_soon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupNextDueTest {
    private val encryption = BackupEncryption(null, false)
    private val day = 86_400_000L
    private val on = AutomaticBackupSettings(enabled = true, intervalHours = 24, folder = "content://tree/Documents")

    private fun state(
        settings: AutomaticBackupSettings = on,
        lastRun: Long? = null,
    ) = AppState().apply {
        selectedBudgetId = "b1"
        automaticBackup = settings
        automaticBackupLastRun = lastRun
        automaticBackupLastMade = lastRun
        automaticBackupLastDestination = settings.destination
    }

    @Test
    fun theLastBackupSaysWhetherItWasMadeAutomatically() {
        val now = System.currentTimeMillis()
        val today = platformIsoDateAtEpochMilliseconds(now)
        assertNull(lastBackup(state()))

        val manual = state().apply { updateBackupLog { it.copy(sharedOn = today) } }
        assertFalse(lastBackup(manual)!!.automatic)
        assertEquals(today, lastBackup(manual)!!.date)

        val automatic = state(lastRun = now)
        assertTrue(lastBackup(automatic)!!.automatic)

        val bothNewestManual = state(lastRun = now - 3 * day).apply { updateBackupLog { it.copy(sharedOn = today) } }
        assertFalse(lastBackup(bothNewestManual)!!.automatic)
        val bothNewestAutomatic =
            state(lastRun = now).apply {
                updateBackupLog {
                    it.copy(
                        sharedOn =
                            platformIsoDateAtEpochMilliseconds(now - 3 * day),
                    )
                }
            }
        assertTrue(lastBackup(bothNewestAutomatic)!!.automatic)
    }

    @Test
    fun theCardSaysWhenTheNextBackupIsDue() {
        val now = System.currentTimeMillis()
        val due = platformIsoDateAtEpochMilliseconds(now + day)

        assertEquals(uiText(Res.string.backup_next, formatLiveDate(due)), nextBackupNote(state(lastRun = now), encryption))
        assertEquals(uiText(Res.string.backup_next_soon), nextBackupNote(state(lastRun = null), encryption))
        assertEquals(uiText(Res.string.backup_next_soon), nextBackupNote(state(lastRun = 1_000L), encryption))
        val elsewhere = state(lastRun = now).apply { automaticBackupLastDestination = "content://tree/Old" }
        assertEquals(uiText(Res.string.backup_next_soon), nextBackupNote(elsewhere, encryption))
    }

    @Test
    fun noNextBackupIsShownWhileBackupsAreOffHaveNoPlaceOrAreInTrouble() {
        assertNull(nextBackupNote(state(on.copy(enabled = false)), encryption))
        assertNull(nextBackupNote(state(on.copy(folder = null)), encryption))
        assertNull(nextBackupNote(state(on), BackupEncryption(null, true)))
    }
}
