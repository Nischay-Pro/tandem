package app.tandemforactual.android.tasker

import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import com.joaomgcd.taskerpluginlibrary.input.TaskerInput
import com.joaomgcd.taskerpluginlibrary.runner.TaskerPluginResultErrorWithOutput
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val TASKER = "net.dinglisch.android.taskerm"
private const val MACRODROID = "com.arlosoft.macrodroid"

@RunWith(RobolectricTestRunner::class)
class TaskerKeyTest {
    private val context = RuntimeEnvironment.getApplication()

    @After
    fun forgetKeys() = TaskerKey.holders(context).forEach { TaskerKey.revoke(context, it) }

    @Test
    fun eachAutomationAppKeepsItsOwnKey() {
        val tasker = TaskerKey.forApp(context, TASKER)!!
        val macrodroid = TaskerKey.forApp(context, MACRODROID)!!

        assertEquals(tasker, TaskerKey.forApp(context, TASKER))
        assertNotEquals(tasker, macrodroid)
        assertTrue(TaskerKey.matches(context, tasker))
        assertTrue(TaskerKey.matches(context, macrodroid))
        assertEquals(listOf(MACRODROID, TASKER), TaskerKey.holders(context))
    }

    @Test
    fun onlyKnownAutomationAppsGetAKey() {
        assertNull(TaskerKey.forApp(context, "com.example.spy"))
        assertNull(TaskerKey.forApp(context, null))
        assertTrue(TaskerKey.holders(context).isEmpty())
    }

    @Test
    fun removingAnAppsKeyStopsWhatItSaved() {
        val tasker = TaskerKey.forApp(context, TASKER)!!
        val macrodroid = TaskerKey.forApp(context, MACRODROID)!!

        TaskerKey.revoke(context, TASKER)

        assertFalse(TaskerKey.matches(context, tasker))
        assertTrue(TaskerKey.matches(context, macrodroid))
        assertNotEquals(tasker, TaskerKey.forApp(context, TASKER))
    }

    @Test
    fun aKeyOnlyCountsForTheAppItWasMadeFor() {
        val tasker = TaskerKey.forApp(context, TASKER)!!
        TaskerKey.forApp(context, MACRODROID)

        assertFalse(TaskerKey.matches(context, MACRODROID + ":" + tasker.substringAfter(':')))
    }

    @Test
    fun actionsWithoutAKeyAreTurnedAway() {
        listOf(null, "", "not-the-key", "$TASKER:not-the-key").forEach { given ->
            val refused = assertThrows(AutomationException::class.java) { TaskerKey.check(context, given) }
            assertEquals(AutomationErrorCode.NOT_SET_UP_IN_TANDEM, refused.code)
        }
    }

    @Test
    fun savedActionsCarryTheKey() {
        val key = TaskerKey.forApp(context, TASKER)

        assertEquals(key, TaskerAddTransactionInput.from(mapOf("amount" to "-4"), key).key)
        assertEquals(key, TaskerReadBudgetInput.from(mapOf("month" to "2026-11"), key).key)
    }

    @Test
    fun runnersRefuseAnActionSentWithoutTheKey() {
        val add = TaskerAddTransactionRunner().run(context, TaskerInput(TaskerAddTransactionInput(amount = "-4")))
        val read = TaskerReadBudgetRunner().run(context, TaskerInput(TaskerReadBudgetInput()))

        assertTrue((add as TaskerPluginResultErrorWithOutput).message.contains("save it again"))
        assertTrue((read as TaskerPluginResultErrorWithOutput).message.contains("save it again"))
    }

    @Test
    fun settingsListsTheAppsHoldingAKey() {
        TaskerKey.forApp(context, TASKER)
        val apps = TaskerApps(context)

        assertEquals(listOf(TASKER), apps.list().map { it.id })
        apps.revoke(TASKER)
        assertTrue(apps.list().isEmpty())
    }
}
