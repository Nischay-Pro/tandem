package app.tandemforactual.android.tasker

import android.content.Context
import app.tandemforactual.android.R
import app.tandemforactual.ui.core.automation.AutomationException
import app.tandemforactual.ui.core.automation.hidesNames
import com.joaomgcd.taskerpluginlibrary.runner.TaskerPluginResult
import com.joaomgcd.taskerpluginlibrary.runner.TaskerPluginResultErrorWithOutput
import com.joaomgcd.taskerpluginlibrary.runner.TaskerPluginResultSucess
import kotlinx.coroutines.runBlocking

internal const val TASKER_SOURCE = "Tasker"
private const val UNEXPECTED_ERROR = 99

/** Runs a plugin action; a refusal or failure reaches Tasker as %err and %errmsg instead of crashing the task. */
internal fun <T> taskerResult(
    context: Context,
    block: () -> T,
): TaskerPluginResult<T> =
    try {
        TaskerPluginResultSucess(block())
    } catch (error: AutomationException) {
        TaskerPluginResultErrorWithOutput(error.code, runBlocking { error.loadMessage(AutomationCalls.preferences(context).hidesNames()) })
    } catch (_: Exception) {
        TaskerPluginResultErrorWithOutput(UNEXPECTED_ERROR, context.getString(R.string.tasker_failed))
    }
