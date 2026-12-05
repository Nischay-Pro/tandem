package app.tandemforactual.android.tasker

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.android.TandemProcess
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.automation.AutomationAccess
import app.tandemforactual.ui.core.automation.AutomationEvent
import app.tandemforactual.ui.core.automation.AutomationEventKind
import app.tandemforactual.ui.core.automation.AutomationEventStore
import app.tandemforactual.ui.core.automation.AutomationEventValue
import com.joaomgcd.taskerpluginlibrary.input.TaskerInput
import com.joaomgcd.taskerpluginlibrary.runner.TaskerPluginResultConditionSatisfied
import com.joaomgcd.taskerpluginlibrary.runner.TaskerPluginResultConditionUnsatisfied
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TaskerConditionKeyTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var database: TandemDatabase

    @Before
    fun openBudget() =
        runBlocking {
            database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            TandemProcess.useDatabase(database)
            preferences("selectedBudgetId" to "budget-1", AutomationAccess.READS to "true")
            val failed = AutomationEvent("event-1", AutomationEventKind.SYNC_FAILED, mapOf(AutomationEventValue.ERROR to "Offline"), now())
            AutomationEventStore(database).add(listOf(failed), now())
        }

    @After
    fun closeBudget() = database.close()

    @Test
    fun eventsReachOnlyConditionsThatCarryTheKey() {
        val update = TaskerEventUpdate("event-1")
        val key = TaskerKey.forApp(context, "net.dinglisch.android.taskerm")
        val keyed = TaskerSyncFailedRunner().getSatisfiedCondition(context, TaskerInput(TaskerKeyInput(key)), update)
        assertEquals("Offline", (keyed as TaskerPluginResultConditionSatisfied).regular?.error)
        listOf(null, "not-the-key", "com.example.spy:not-the-key").forEach { key ->
            val refused = TaskerSyncFailedRunner().getSatisfiedCondition(context, TaskerInput(TaskerKeyInput(key)), update)
            assertTrue(refused is TaskerPluginResultConditionUnsatisfied)
        }
        val schedule = TaskerScheduleDueRunner().getSatisfiedCondition(context, TaskerInput(TaskerKeyInput()), update)
        val overspent = TaskerOverspentRunner().getSatisfiedCondition(context, TaskerInput(TaskerCategoryInput()), update)
        val overBudget = TaskerOverBudgetRunner().getSatisfiedCondition(context, TaskerInput(TaskerCategoryInput()), null)
        listOf(schedule, overspent, overBudget).forEach { assertTrue(it is TaskerPluginResultConditionUnsatisfied) }
    }

    @Test
    fun setupNamesStayHiddenUntilAutomationIsOnAndAmountsAreShown() =
        runBlocking {
            assertNotNull(AutomationCalls.choices(context))
            preferences("privacyModeEnabled" to "true")
            assertNull(AutomationCalls.choices(context))
            preferences("privacyModeEnabled" to "false", "biometricLockEnabled" to "true")
            assertNull(AutomationCalls.choices(context))
            preferences("biometricLockEnabled" to "false", AutomationAccess.READS to "false")
            assertNull(AutomationCalls.choices(context))
        }

    private fun now() = System.currentTimeMillis()

    private suspend fun preferences(vararg values: Pair<String, String>) {
        val store = AppPreferencesStore(database)
        values.forEach { (name, value) -> store.putValue(name, value) }
    }
}
