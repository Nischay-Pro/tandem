package app.tandemforactual.ui.core.ui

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
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.ui.OVERDUE_DATE
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.EMPTY_BUDGET
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.session.signedOutSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import java.io.File
import java.util.UUID
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An automatic schedule followed from a real Actual budget file to its row on the account's page. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class UnreadableScheduleRuleTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Test
    fun aRuleTandemCanReadIsAddedAutomatically() {
        showAccount(extraCondition = null)
        assertEquals(1, shown("Adds automatically"))
        assertEquals(0, shown("Tandem can’t add it automatically"))
    }

    @Test
    fun aRuleWithANewerConditionSaysTandemCannotAddIt() {
        showAccount(extraCondition = """{"op":"is","field":"account_group","value":"g1"}""")
        assertEquals(0, shown("Adds automatically"))
        assertEquals(1, shown("Tandem can’t add it automatically"))
    }

    private fun shown(text: String) = composeTestRule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size

    private fun showAccount(extraCondition: String?) {
        val file = File.createTempFile("unreadable-rule", ".sqlite")
        file.writeBytes(File("src/commonMain/composeResources/$EMPTY_BUDGET").readBytes())
        val db = ActualDatabase(AndroidSQLiteDriver().open(file.path))
        val (checking, records) =
            try {
                val account = createRent(db)
                ActualBudgetReader(db).read(OVERDUE_DATE)
                if (extraCondition != null) addRuleCondition(db, extraCondition)
                account to records(db)
            } finally {
                db.close()
                file.delete()
            }
        val session = signedOutSession(databases.open().also { runBlocking { seedOwnedBudget(it, records) } })
        runBlocking { session.loadLocalRecords(records.first().budgetId) }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ScheduledOccurrencesCard(AppState(), session, navigation, rememberRegisterOccurrences(session, checking))
            }
        }
        composeTestRule.waitForIdle()
    }

    /** Creates an account with an overdue schedule set to be added automatically, and returns the account. */
    private fun createRent(db: ActualDatabase): String {
        val store = ActualMessageStore(db)
        val clock = store.loadClock().also(store::resetNode)
        val writer = ActualWriter(store, clock, System::currentTimeMillis) { UUID.randomUUID().toString() }
        val edits = ActualBudgetEdits(writer, { OVERDUE_DATE })
        val account = edits.createAccount("Checking", false, null)
        val fields =
            buildJsonObject {
                put("name", "Rent")
                put("accountId", account)
                put("payeeId", edits.createPayee("Landlord"))
                put("amountOp", "is")
                put("amountMinor", -1_000)
                put("date", OVERDUE_DATE)
                put("postsTransaction", true)
            }
        ActualScheduleEdits(writer, { OVERDUE_DATE }).create("rent", fields)
        return account
    }

    private fun addRuleCondition(
        db: ActualDatabase,
        condition: String,
    ) {
        val rule = checkNotNull(db.first("SELECT r.id, r.conditions FROM rules r JOIN schedules s ON s.rule = r.id"))
        val conditions = (rule["conditions"] as String).removeSuffix("]") + ",$condition]"
        db.execute("UPDATE rules SET conditions = ? WHERE id = ?", conditions, rule["id"])
    }

    private fun records(db: ActualDatabase): List<RemoteBudgetRecord> =
        ActualBudgetReader(db)
            .read(OVERDUE_DATE)
            .records
            .filter { it.type in setOf("account", "payee", "schedule", "rule") }
            .map { cachedRecord(it.type, it.id, it.revision, it.body.toString()) }
}
