package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class MonthEndWriteBackTest {
    private class Budget(
        val db: ActualDatabase,
        val writer: ActualWriter,
    ) {
        var today = "2026-01-31"

        fun edits() = ActualBudgetEdits(writer, { today })

        val schedules get() = edits().schedules

        val savings get() = db.first("SELECT id FROM accounts WHERE name = 'Savings'")!!["id"] as String

        fun nextDate(id: String) = schedules.nextDate(id)
    }

    private fun budget(release: ActualRelease?): Budget {
        val name = "parity-envelope"
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/$name/budget.zip")).readBytes())
        val file =
            File.createTempFile("month-end", ".sqlite").apply {
                writeBytes(entries.getValue("db.sqlite"))
                deleteOnExit()
            }
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        val store = ActualMessageStore(db)
        val clock = store.loadClock()
        val server = SyncProtocol.decodeResponse(checkNotNull(javaClass.getResource("/actual/$name/sync-response.bin")).readBytes())
        runBlocking {
            ActualSyncEngine(
                store,
                { request -> SyncResponse(server.messages.filter { it.timestamp > request.since }, server.merkle) },
                "g",
                "f",
            ) { System.currentTimeMillis() }.fullSync(clock, null)
        }
        db.shortMonths = release?.shortMonths
        return Budget(db, ActualWriter(store, clock, System::currentTimeMillis) { UUID.randomUUID().toString() })
    }

    private fun repeating(
        day: Int,
        start: String = "2026-01-$day",
    ): JsonObject =
        buildJsonObject {
            put("frequency", "monthly")
            put("start", start)
            put("interval", 1)
            put(
                "patterns",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", "day")
                            put("value", day)
                        },
                    )
                },
            )
            put("skipWeekend", false)
            put("weekendSolveMode", "after")
            put("endMode", "never")
        }

    private fun Budget.create(
        id: String,
        date: JsonObject,
    ) = schedules.create(
        id,
        buildJsonObject {
            put("accountId", savings)
            put("amountOp", "isapprox")
            put("amountMinor", -4_321)
            put("date", date)
            put("postsTransaction", true)
            put("name", id)
        },
    )

    private fun advancedNextDate(
        release: ActualRelease?,
        day: Int,
    ): String {
        val budget = budget(release)
        budget.today = "2026-01-$day"
        budget.create("bill", repeating(day))
        budget.schedules.runService(syncSuccess = true)
        budget.today = if (day == 31) "2026-02-01" else "2026-01-${day + 1}"
        budget.schedules.runService(syncSuccess = true)
        return checkNotNull(budget.nextDate("bill"))
    }

    @Test
    fun aPaidJanuary31BillMovesToFebruary28OnActual27_1() {
        assertEquals("2026-02-28", advancedNextDate(ActualRelease.ACTUAL_27_1, 31))
    }

    @Test
    fun aPaidJanuary31BillStillSkipsToMarchOnActual26_12AndEarlier() {
        assertEquals("2026-03-31", advancedNextDate(ActualRelease.ACTUAL_26_12, 31))
        assertEquals("2026-03-31", advancedNextDate(ActualRelease.ACTUAL_26_11, 31))
    }

    @Test
    fun aDateIsNotOverwrittenWhileTheReleaseIsUnknownAndTheRulesDisagree() {
        assertEquals("2026-01-31", advancedNextDate(null, 31))
    }

    @Test
    fun aDateBothRulesAgreeOnStillAdvancesWhileTheReleaseIsUnknown() {
        assertEquals("2026-02-15", advancedNextDate(null, 15))
    }

    @Test
    fun aNewScheduleStartsOnTheClampedDateOnActual27_1() {
        for ((release, expected) in listOf(ActualRelease.ACTUAL_27_1 to "2026-02-28", ActualRelease.ACTUAL_26_12 to "2026-03-31")) {
            val budget = budget(release)
            budget.today = "2026-02-10"
            budget.create("new", repeating(31))
            assertEquals(expected, budget.nextDate("new"), release.name)
        }
    }

    @Test
    fun twoBudgetsOnDifferentServersKeepTheirOwnDatesWhateverOrderTheyAreTouchedIn() {
        val old = budget(ActualRelease.ACTUAL_26_12)
        val new = budget(ActualRelease.ACTUAL_27_1)
        for (round in 0 until 2) {
            for (budget in listOf(old, new)) {
                budget.today = "2026-01-31"
                budget.create("bill$round", repeating(31))
                budget.schedules.runService(syncSuccess = true)
                budget.today = "2026-02-01"
                budget.schedules.runService(syncSuccess = true)
            }
            assertEquals("2026-03-31", old.nextDate("bill$round"))
            assertEquals("2026-02-28", new.nextDate("bill$round"))
            assertEquals(
                listOf(ShortMonths.SKIP, ShortMonths.LAST_DAY),
                listOf(old, new).map { b ->
                    ShortMonths.markedIn(b.schedules.schedules().first { it.value("id") == "bill$round" }["date"])
                },
            )
        }
    }

    @Test
    fun anUnknownReleaseRefusesWhatItWouldHaveToGuess() {
        val budget = budget(null)
        budget.today = "2026-02-10"
        budget.create("mid", repeating(15))
        assertEquals("2026-02-15", budget.nextDate("mid"))
        val refused = assertFailsWith<ActualEditException> { budget.create("late", repeating(31)) }
        assertEquals(UNKNOWN_RELEASE, refused.message)
        assertNull(budget.nextDate("late"))
        val edited = assertFailsWith<ActualEditException> { budget.schedules.edit("mid", buildJsonObject { put("date", repeating(31)) }) }
        assertEquals(UNKNOWN_RELEASE, edited.message)
        assertEquals("2026-02-15", budget.nextDate("mid"))
    }

    @Test
    fun anUndoCheckIsRefusedWhileTheReleaseIsUnknownAndTheRulesDisagree() {
        val budget = budget(ActualRelease.ACTUAL_27_1)
        budget.today = "2026-01-31"
        budget.create("bill", repeating(31))
        budget.schedules.skip("bill", "2026-01-31")
        assertEquals("2026-02-28", budget.nextDate("bill"))
        budget.db.shortMonths = null
        assertFailsWith<ActualEditException> { budget.schedules.unskip("bill", "2026-01-31") }
        budget.db.shortMonths = ActualRelease.ACTUAL_27_1.shortMonths
        budget.schedules.unskip("bill", "2026-01-31")
        assertEquals("2026-01-31", budget.nextDate("bill"))
    }

    @Test
    fun aScheduleSavedFromAMarkedDateIsStoredWithoutTheMark() {
        val budget = budget(ActualRelease.ACTUAL_27_1)
        budget.today = "2026-02-10"
        budget.create("bill", Json.parseToJsonElement(ShortMonths.LAST_DAY.markDate(repeating(31).toString())).jsonObject)
        assertTrue(
            budget.db.query("SELECT conditions FROM rules").none { (it["conditions"] as String?)?.contains(ShortMonths.MARK) == true },
        )
        assertTrue(budget.db.query("SELECT conditions FROM rules").any { (it["conditions"] as String?)?.contains("frequency") == true })
    }
}
