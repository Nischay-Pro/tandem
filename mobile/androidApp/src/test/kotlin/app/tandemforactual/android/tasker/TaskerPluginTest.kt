package app.tandemforactual.android.tasker

import android.content.Context
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import app.tandemforactual.ui.feature.automation.AutomationSetupContent
import com.joaomgcd.taskerpluginlibrary.runner.TaskerPluginResultErrorWithOutput
import com.joaomgcd.taskerpluginlibrary.runner.TaskerPluginResultSucess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TaskerPluginTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun refusalsReachTaskerAsErrors() {
        val refused =
            taskerResult<String>(context) { throw AutomationException(AutomationErrorCode.WRITES_OFF, "Adding transactions is off.") }
        assertEquals("Adding transactions is off.", (refused as TaskerPluginResultErrorWithOutput).message)
        val failed = taskerResult<String>(context) { error("disk full") }
        assertTrue((failed as TaskerPluginResultErrorWithOutput).message.contains("Open Tandem and try again"))
        assertEquals("id", (taskerResult(context) { "id" } as TaskerPluginResultSucess).regular)
    }

    @Test
    fun settingsRoundTripThroughTheirFields() {
        val input =
            TaskerAddTransactionInput.from(
                mapOf("amount" to "%amount", "payee" to "Café", "notes" to "", "external_id" to "%sms_id"),
            )
        assertEquals("%amount", input.amount)
        assertEquals(null, input.notes)
        assertEquals("%sms_id", input.toAutomation().externalId)
        assertEquals("Café", input.values()["payee"])
        assertEquals("2026-11", TaskerReadBudgetInput.from(mapOf("month" to "2026-11")).toAutomation().month)
    }

    @Test
    fun offersOnlyVariablesThatCanHoldAValue() {
        val offered =
            inputVariables(
                arrayOf(
                    "%err",
                    "%errmsg",
                    "%tasker_current_action_number",
                    "%caller()",
                    "%amount\nAmount",
                    "%tandem_transaction_id",
                    "%amount",
                ),
            )
        assertEquals(listOf("%amount", "%tandem_transaction_id"), offered)
    }

    @Test
    fun explainsThatTheSampleBudgetStaysInsideTandem() {
        val content = AutomationSetupContent("Add transaction", "", emptyList(), emptyMap(), notice = "Adding transactions is off.")
        assertTrue(content.forOpenBudget(context, mapOf("selectedBudgetId" to "demo-envelope")).notice?.contains("not the sample") == true)
        assertEquals(content, content.forOpenBudget(context, mapOf("selectedBudgetId" to "budget-1")))
    }

    @Test
    fun namesTheAppThatSaveHandsTheSettingsTo() {
        val content = AutomationSetupContent("Add transaction", "Adds a transaction.", emptyList(), emptyMap())
        assertTrue(content.forCaller(context, SetupCaller("Tasker", allowed = true)).intro.endsWith("opened this from Tasker."))
        assertTrue(content.forCaller(context, SetupCaller("Spy", allowed = false)).intro.contains("Spy isn’t a supported automation app"))
        assertEquals(content, content.forCaller(context, null))
    }

    @Test
    fun appLockCoversSetupScreens() {
        assertTrue(setupNeedsUnlock(mapOf("biometricLockEnabled" to "true")))
        assertFalse(setupNeedsUnlock(mapOf("biometricLockEnabled" to "false")))
        assertFalse(setupNeedsUnlock(emptyMap()))
    }
}
