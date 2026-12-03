package app.tandemforactual.android.tasker

import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import com.joaomgcd.taskerpluginlibrary.input.TaskerInput
import com.joaomgcd.taskerpluginlibrary.runner.TaskerPluginResultErrorWithOutput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TaskerKeyTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theKeyStaysTheSameOnceMade() {
        val key = TaskerKey.get(context)

        assertEquals(64, key.length)
        assertEquals(key, TaskerKey.get(context))
        TaskerKey.check(context, key)
    }

    @Test
    fun actionsWithoutTandemsKeyAreTurnedAway() {
        listOf(null, "", "not-the-key").forEach { given ->
            val refused = assertThrows(AutomationException::class.java) { TaskerKey.check(context, given) }
            assertEquals(AutomationErrorCode.NOT_SET_UP_IN_TANDEM, refused.code)
        }
    }

    @Test
    fun savedActionsCarryTheKey() {
        val key = TaskerKey.get(context)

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
}
