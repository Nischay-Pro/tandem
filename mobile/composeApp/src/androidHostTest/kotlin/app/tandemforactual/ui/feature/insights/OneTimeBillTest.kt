package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualBudgetReader
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualScheduleEdits
import app.tandemforactual.data.actual.ActualWriter
import app.tandemforactual.data.actual.create
import app.tandemforactual.data.actual.createAccount
import app.tandemforactual.data.actual.createPayee
import app.tandemforactual.data.actual.schedules
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.EMPTY_BUDGET
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.liveScheduleSummaries
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.BillsStillDue
import app.tandemforactual.ui.feature.budget.billsStillDue
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A one-time schedule followed from a real Actual budget file to the screens that count it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class OneTimeBillTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val today = platformTodayIsoDate()

    @Test
    fun aOneTimeBillIsStillDue() {
        assertEquals(BillsStillDue(63_480, 0), billsStillDue(readOneTimeBill(), today))
    }

    @Test
    fun aOneTimeBillIsOnTheBillCalendar() {
        val schedules = readOneTimeBill()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BillCalendarScreen(AppState(), emptyList(), schedules, BudgetCurrencyConverter(emptyMap(), "USD", emptyList()))
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(1, composeTestRule.onAllNodes(hasText("Car insurance", substring = true)).fetchSemanticsNodes().size)
    }

    private fun readOneTimeBill(): List<LiveScheduleSummary> {
        val file = File.createTempFile("one-time-bill", ".sqlite")
        file.writeBytes(File("src/commonMain/composeResources/$EMPTY_BUDGET").readBytes())
        val db = ActualDatabase(AndroidSQLiteDriver().open(file.path))
        val records =
            try {
                createBill(db)
                ActualBudgetReader(db).schedules().map(::record)
            } finally {
                db.close()
                file.delete()
            }
        return liveScheduleSummaries(records, emptyList(), emptyList(), emptyList(), unnamed = "Unnamed schedule")
    }

    private fun createBill(db: ActualDatabase) {
        val store = ActualMessageStore(db)
        val clock = store.loadClock().also(store::resetNode)
        val writer = ActualWriter(store, clock, System::currentTimeMillis) { UUID.randomUUID().toString() }
        val edits = ActualBudgetEdits(writer, { today })
        val fields =
            buildJsonObject {
                put("name", "Car insurance")
                put("accountId", edits.createAccount("Joint checking", false, null))
                put("payeeId", edits.createPayee("State Farm"))
                put("amountOp", "isapprox")
                put("amountMinor", -63_480)
                put("date", today)
            }
        ActualScheduleEdits(writer, { today }).create("insurance", fields)
    }

    private fun record(body: JsonObject) =
        BudgetRecordEntity(
            budgetId = "budget-1",
            recordType = "schedule",
            recordId = "insurance",
            remoteJson = body.toString(),
            remoteRevision = "revision-1",
            localJson = null,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = "generation-1",
            recordDate = today,
            accountId = null,
            categoryId = null,
            payeeId = null,
            amountMinor = null,
            budgetMonth = null,
        )
}
