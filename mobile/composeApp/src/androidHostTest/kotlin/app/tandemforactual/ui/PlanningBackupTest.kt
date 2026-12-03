package app.tandemforactual.ui

import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.BackupLog
import app.tandemforactual.ui.core.state.decodeBackupLogs
import app.tandemforactual.ui.core.state.encodeBackupLogs
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.feature.export.describeBackup
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_check_budget
import app.tandemforactual.ui.generated.resources.backup_check_budget_and
import app.tandemforactual.ui.generated.resources.backup_check_extras
import app.tandemforactual.ui.generated.resources.backup_check_from_named
import app.tandemforactual.ui.generated.resources.backup_check_from_other
import app.tandemforactual.ui.generated.resources.backup_check_holds
import app.tandemforactual.ui.generated.resources.backup_check_holds_from
import app.tandemforactual.ui.generated.resources.backup_check_holds_made
import app.tandemforactual.ui.generated.resources.backup_check_holds_made_from
import app.tandemforactual.ui.generated.resources.backup_check_nothing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningBackupTest {
    private fun contents(
        database: ByteArray?,
        records: List<Triple<String, String, JsonObject>>?,
        budgetId: String? = "b1",
    ) = OpenedBackup.Contents(database, null, records, budgetId, "Cabin", "2026-11-20", null)

    @Test
    fun saysWhatABackupHolds() {
        val goal = Triple("g1", "planning.savings_goal", JsonObject(emptyMap()))
        val made = formatLiveDate("2026-11-20")
        val one = pluralUiText(Res.plurals.backup_check_extras, 1, "1")
        assertEquals(
            uiText(Res.string.backup_check_holds_made, uiText(Res.string.backup_check_budget_and, one), made),
            describeBackup(contents(byteArrayOf(1), listOf(goal)), "b1"),
        )
        assertEquals(
            uiText(Res.string.backup_check_holds_made, pluralUiText(Res.plurals.backup_check_extras, 2, "2"), made),
            describeBackup(contents(null, listOf(goal, goal)), "b1"),
        )
        assertEquals(
            uiText(Res.string.backup_check_holds_made, uiText(Res.string.backup_check_budget), made),
            describeBackup(contents(byteArrayOf(1), null), "b1"),
        )
        assertEquals(
            uiText(Res.string.backup_check_holds_made_from, one, made, uiText(Res.string.backup_check_from_named, "Cabin")),
            describeBackup(contents(null, listOf(goal), "b2"), "b1"),
        )
        val undated = OpenedBackup.Contents(byteArrayOf(1), null, null, "b2", null, null, null)
        assertEquals(
            uiText(Res.string.backup_check_holds_from, uiText(Res.string.backup_check_budget), uiText(Res.string.backup_check_from_other)),
            describeBackup(undated, "b1"),
        )
        assertEquals(
            uiText(Res.string.backup_check_holds, uiText(Res.string.backup_check_nothing)),
            describeBackup(OpenedBackup.Contents(null, null, null, null, null, null, null), "b1"),
        )
    }

    @Test
    fun backupLogRoundTrips() {
        val logs = mapOf("b1" to BackupLog("2026-11-20"), "b2" to BackupLog(null))
        assertEquals(logs, decodeBackupLogs(encodeBackupLogs(logs)))
        assertEquals(mapOf("b1" to BackupLog("2026-11-19")), decodeBackupLogs("""{"b1":{"backedUpOn":"2026-11-19"}}"""))
        assertEquals(emptyMap(), decodeBackupLogs("broken"))
    }
}
