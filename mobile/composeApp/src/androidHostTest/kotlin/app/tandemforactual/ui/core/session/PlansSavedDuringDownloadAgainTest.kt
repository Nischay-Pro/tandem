package app.tandemforactual.ui.core.session

import android.os.Looper
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.rememberPlanningEditors
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.pressNumber
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val BUDGET_ID = "budget-1"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlansSavedDuringDownloadAgainTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val oldVault = databases.open()
    private val newVault = databases.open()
    private val main = databases.open()
    private val swapping = CompletableDeferred<Unit>()
    private val release = CompletableDeferred<Unit>()

    private val vault =
        object : EncryptedBudgetVault {
            override fun hasStore(budgetId: String) = true

            override suspend fun open(
                budgetId: String,
                password: String,
            ): TandemDatabase? = null

            override suspend fun create(
                budgetId: String,
                password: String,
            ) = object : PendingEncryptedBudget {
                override val database = newVault

                override suspend fun commit() {
                    swapping.complete(Unit)
                    release.await()
                }

                override suspend fun discard() = Unit
            }

            override fun delete(budgetId: String) = Unit

            override fun deleteAll() = Unit
        }

    @Test
    fun aGoalSavedFromItsSheetWhileTheBudgetIsDownloadedAgainIsKept() {
        val session = databases.track(TandemMobileSession(TandemApiClient(), main, { 2_000L }))
        runBlocking {
            seedCachedBudget(LocalBudgetRepository(oldVault) { 1_000L }, AppPreferencesStore(oldVault), withPendingWrite = false)
            session.bindEncryptedBudgetDatabase(BUDGET_ID, oldVault)
            session.planning.writableStore(BUDGET_ID)?.put("goal-0", SavingsGoal.TYPE, JsonObject(emptyMap()))
        }
        val state = AppState().apply { selectedBudgetId = BUDGET_ID }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val editors = rememberPlanningEditors(state, session, null, "home")
                LaunchedEffect(Unit) { editors.goalVisible = true }
            }
        }
        composeTestRule.onNodeWithContentDescription("Name").performTextInput("Holiday")
        composeTestRule.pressNumber("Target", "500.")
        val download = CoroutineScope(Dispatchers.Main).async { session.downloadBudgetAgain(BUDGET_ID, vault, password = "secret") }
        waitOnTheMainLooper { swapping.isCompleted }

        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitForIdle()
        release.complete(Unit)

        waitOnTheMainLooper {
            download.isCompleted && runBlocking { newVault.planningRecordDao().all(BUDGET_ID).size == 2 }
        }
        runBlocking { assertEquals(0, main.planningRecordDao().all(BUDGET_ID).size) }
    }

    /** The rule's waiting alone doesn't run what's posted to the main looper, as the app's own always does. */
    private fun waitOnTheMainLooper(done: () -> Boolean) =
        composeTestRule.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            done()
        }
}
