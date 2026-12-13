package app.tandemforactual.android.tasker

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.fragment.app.FragmentActivity
import app.tandemforactual.android.AndroidDeviceAuthenticator
import app.tandemforactual.android.R
import app.tandemforactual.android.applyAppSwitcherPrivacy
import app.tandemforactual.android.hidesInAppSwitcher
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.automation.AutomationAccess
import app.tandemforactual.ui.core.automation.AutomationChoices
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.feature.automation.AutomationSetupContent
import app.tandemforactual.ui.feature.automation.AutomationSetupField
import app.tandemforactual.ui.feature.automation.AutomationSetupScreen
import com.joaomgcd.taskerpluginlibrary.config.TaskerPluginConfig
import com.joaomgcd.taskerpluginlibrary.config.TaskerPluginConfigHelper
import com.joaomgcd.taskerpluginlibrary.input.TaskerInput
import com.joaomgcd.taskerpluginlibrary.runner.TaskerPluginRunner
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

private class SetupState(
    val preferences: Map<String, String>,
    val choices: AutomationChoices?,
)

/** Tasker opens this to set up an action; Save hands the settings back to Tasker. */
abstract class TaskerSettingsActivity<I : Any, O : Any, R : TaskerPluginRunner<I, O>> :
    FragmentActivity(),
    TaskerPluginConfig<I> {
    override val context: Context get() = applicationContext
    protected abstract val helper: TaskerPluginConfigHelper<I, O, R>
    protected abstract var input: I

    protected abstract fun content(
        preferences: Map<String, String>,
        choices: AutomationChoices?,
        variables: List<String>,
    ): AutomationSetupContent

    protected abstract fun inputFrom(values: Map<String, String>): I

    override fun assignFromInput(input: TaskerInput<I>) {
        this.input = input.regular
    }

    override val inputForTasker: TaskerInput<I> get() = TaskerInput(input)

    /** The calling app's own key, only for a known automation app that opened this screen to get the settings back. */
    protected fun callerKey(): String? = TaskerKey.forApp(this, callingPackage)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        applyAppSwitcherPrivacy(true)
        helper.onCreate()
        val variables = inputVariables(helper.relevantVariables)
        val caller = callingPackage?.let { SetupCaller(appLabel(it), TaskerKey.allows(it)) }
        setContent {
            val state by produceState<SetupState?>(null) {
                val preferences = AutomationCalls.preferences(applicationContext)
                applyAppSwitcherPrivacy(hidesInAppSwitcher(preferences))
                if (!unlocked(this@TaskerSettingsActivity, preferences)) return@produceState finish()
                value = SetupState(preferences, AutomationCalls.choices(applicationContext))
            }
            state?.let { loaded ->
                val shown =
                    content(loaded.preferences, loaded.choices, variables)
                        .forOpenBudget(this, loaded.preferences)
                        .forCaller(this, caller)
                AutomationSetupScreen(loaded.preferences, shown, ::finish) { values ->
                    input = inputFrom(values)
                    helper.finishForTasker()
                }
            }
        }
    }
}

private val TASKER_SYSTEM_VARIABLE = Regex("""^%(err|errmsg|caller|priority|tasker_\w*)(\(\))?$""", RegexOption.IGNORE_CASE)

/** Variables worth typing into a field: Tasker's own error and run-state variables never hold an amount or a name. */
internal fun inputVariables(variables: Array<String>): List<String> =
    variables
        .map { it.substringBefore('\n').trim() }
        .filter { it.startsWith('%') && !TASKER_SYSTEM_VARIABLE.matches(it) }
        .distinct()

/** The app that opened a setup screen, and whether it's a known automation app that may get a key. */
internal class SetupCaller(
    val name: String,
    val allowed: Boolean,
)

/** App lock covers setup screens too, so they open only after the person unlocks. */
internal fun setupNeedsUnlock(preferences: Map<String, String>): Boolean = preferences["biometricLockEnabled"] == "true"

private suspend fun unlocked(
    activity: FragmentActivity,
    preferences: Map<String, String>,
): Boolean =
    !setupNeedsUnlock(preferences) ||
        suspendCancellableCoroutine { done ->
            AndroidDeviceAuthenticator(activity).authenticate(activity.getString(R.string.tasker_unlock_title)) { result ->
                if (done.isActive) done.resume(result == DeviceAuthResult.SUCCESS)
            }
        }

/** Says which app Save hands the settings to, or that it gets nothing because it isn't a known automation app. */
internal fun AutomationSetupContent.forCaller(
    context: Context,
    caller: SetupCaller?,
): AutomationSetupContent {
    caller ?: return this
    val line =
        context.getString(if (caller.allowed) R.string.tasker_setup_caller else R.string.tasker_setup_caller_unsupported, caller.name)
    return copy(intro = intro + "\n\n" + line)
}

internal fun AutomationSetupContent.forOpenBudget(
    context: Context,
    preferences: Map<String, String>,
): AutomationSetupContent =
    if (isDemoBudgetId(preferences["selectedBudgetId"])) {
        copy(notice = context.getString(R.string.tasker_notice_sample))
    } else {
        this
    }

private fun Context.lockedNotice(
    preferences: Map<String, String>,
    choices: AutomationChoices?,
): String? =
    when {
        choices != null -> null
        namesHidden(preferences) -> getString(R.string.tasker_notice_names_hidden)
        else -> getString(R.string.tasker_notice_no_choices)
    }

private fun namesHidden(preferences: Map<String, String>): Boolean =
    preferences["biometricLockEnabled"] == "true" || preferences["privacyModeEnabled"] == "true"

class TaskerAddTransactionActivity :
    TaskerSettingsActivity<TaskerAddTransactionInput, TaskerAddTransactionOutput, TaskerAddTransactionRunner>() {
    override val helper by lazy { TaskerAddTransactionHelper(this) }
    override var input = TaskerAddTransactionInput()

    override fun inputFrom(values: Map<String, String>) = TaskerAddTransactionInput.from(values, callerKey())

    override fun content(
        preferences: Map<String, String>,
        choices: AutomationChoices?,
        variables: List<String>,
    ) = AutomationSetupContent(
        title = getString(R.string.tasker_add_transaction),
        intro = getString(R.string.tasker_setup_add_intro),
        fields =
            listOf(
                setupField("amount", R.string.tasker_amount, R.string.tasker_field_amount_hint, variables),
                setupField("payee", R.string.tasker_field_payee, R.string.tasker_field_payee_hint, choices?.payees.orEmpty() + variables),
                setupField(
                    "category",
                    R.string.tasker_field_category,
                    R.string.tasker_field_category_add_hint,
                    choices?.categories.orEmpty() + variables,
                ),
                setupField("account", R.string.tasker_account, R.string.tasker_field_account_hint, choices?.accounts.orEmpty() + variables),
                setupField("date", R.string.tasker_field_date, R.string.tasker_field_date_hint, variables),
                AutomationSetupField("notes", getString(R.string.tasker_field_notes), "", variables),
                setupField("cleared", R.string.tasker_field_cleared, R.string.tasker_field_cleared_hint, listOf("true", "false")),
                setupField("external_id", R.string.tasker_field_external_id, R.string.tasker_field_external_id_hint, variables),
            ),
        initial = input.values().mapValues { it.value.orEmpty() },
        notice =
            if (!AutomationAccess.writesAllowed(preferences)) {
                getString(R.string.tasker_notice_writes_off)
            } else {
                lockedNotice(preferences, choices)
            },
    )
}

class TaskerReadBudgetActivity : TaskerSettingsActivity<TaskerReadBudgetInput, TaskerReadBudgetOutput, TaskerReadBudgetRunner>() {
    override val helper by lazy { TaskerReadBudgetHelper(this) }
    override var input = TaskerReadBudgetInput()

    override fun inputFrom(values: Map<String, String>) = TaskerReadBudgetInput.from(values, callerKey())

    override fun content(
        preferences: Map<String, String>,
        choices: AutomationChoices?,
        variables: List<String>,
    ) = AutomationSetupContent(
        title = getString(R.string.tasker_read_budget),
        intro = getString(R.string.tasker_setup_read_intro),
        fields =
            listOf(
                setupField(
                    "category",
                    R.string.tasker_field_category,
                    R.string.tasker_field_category_read_hint,
                    choices?.categories.orEmpty() + variables,
                ),
                setupField(
                    "account",
                    R.string.tasker_field_account,
                    R.string.tasker_field_account_read_hint,
                    choices?.accounts.orEmpty() + variables,
                ),
                setupField("month", R.string.tasker_field_month, R.string.tasker_field_month_hint, variables),
            ),
        initial = input.values().mapValues { it.value.orEmpty() },
        notice =
            readNotice(preferences, R.string.tasker_notice_reads_off_action, R.string.tasker_notice_hidden_action)
                ?: lockedNotice(preferences, choices),
    )
}

private fun Context.readNotice(
    preferences: Map<String, String>,
    @StringRes whenOff: Int,
    @StringRes whenHidden: Int?,
): String? =
    when {
        !AutomationAccess.readsAllowed(preferences) -> getString(whenOff)
        whenHidden != null && namesHidden(preferences) -> getString(whenHidden)
        else -> null
    }

private fun Context.setupField(
    id: String,
    @StringRes label: Int,
    @StringRes hint: Int,
    suggestions: List<String>,
) = AutomationSetupField(id, getString(label), getString(hint), suggestions)

private fun Context.categoryField(
    choices: AutomationChoices?,
    variables: List<String>,
) = setupField(
    "category",
    R.string.tasker_field_category,
    R.string.tasker_field_category_event_hint,
    choices?.categories.orEmpty() + variables,
)

class TaskerOverspentActivity : TaskerSettingsActivity<TaskerCategoryInput, TaskerOverspentOutput, TaskerOverspentRunner>() {
    override val helper by lazy { TaskerOverspentHelper(this) }
    override var input = TaskerCategoryInput()

    override fun inputFrom(values: Map<String, String>) = TaskerCategoryInput(values["category"]?.takeIf(String::isNotBlank), callerKey())

    override fun content(
        preferences: Map<String, String>,
        choices: AutomationChoices?,
        variables: List<String>,
    ) = AutomationSetupContent(
        title = getString(R.string.tasker_overspent_event),
        intro = getString(R.string.tasker_setup_overspent_intro),
        fields = listOf(categoryField(choices, variables)),
        initial = mapOf("category" to input.category.orEmpty()),
        notice =
            readNotice(preferences, R.string.tasker_notice_reads_off_event, R.string.tasker_notice_hidden_event)
                ?: lockedNotice(preferences, choices),
    )
}

class TaskerScheduleDueActivity : TaskerSettingsActivity<TaskerKeyInput, TaskerScheduleDueOutput, TaskerScheduleDueRunner>() {
    override val helper by lazy { TaskerScheduleDueHelper(this) }
    override var input = TaskerKeyInput()

    override fun inputFrom(values: Map<String, String>) = TaskerKeyInput(callerKey())

    override fun content(
        preferences: Map<String, String>,
        choices: AutomationChoices?,
        variables: List<String>,
    ) = AutomationSetupContent(
        title = getString(R.string.tasker_schedule_due_event),
        intro = getString(R.string.tasker_setup_schedule_due_intro),
        fields = emptyList(),
        initial = emptyMap(),
        notice = readNotice(preferences, R.string.tasker_notice_reads_off_event, R.string.tasker_notice_hidden_event),
    )
}

class TaskerSyncFailedActivity : TaskerSettingsActivity<TaskerKeyInput, TaskerSyncFailedOutput, TaskerSyncFailedRunner>() {
    override val helper by lazy { TaskerSyncFailedHelper(this) }
    override var input = TaskerKeyInput()

    override fun inputFrom(values: Map<String, String>) = TaskerKeyInput(callerKey())

    override fun content(
        preferences: Map<String, String>,
        choices: AutomationChoices?,
        variables: List<String>,
    ) = AutomationSetupContent(
        title = getString(R.string.tasker_sync_failed_event),
        intro = getString(R.string.tasker_setup_sync_failed_intro),
        fields = emptyList(),
        initial = emptyMap(),
        notice = readNotice(preferences, R.string.tasker_notice_reads_off_event, null),
    )
}

class TaskerOverBudgetActivity : TaskerSettingsActivity<TaskerCategoryInput, TaskerOverspentOutput, TaskerOverBudgetRunner>() {
    override val helper by lazy { TaskerOverBudgetHelper(this) }
    override var input = TaskerCategoryInput()

    override fun inputFrom(values: Map<String, String>) = TaskerCategoryInput(values["category"]?.takeIf(String::isNotBlank), callerKey())

    override fun content(
        preferences: Map<String, String>,
        choices: AutomationChoices?,
        variables: List<String>,
    ) = AutomationSetupContent(
        title = getString(R.string.tasker_over_budget_state),
        intro = getString(R.string.tasker_setup_over_budget_intro),
        fields = listOf(categoryField(choices, variables)),
        initial = mapOf("category" to input.category.orEmpty()),
        notice =
            readNotice(preferences, R.string.tasker_notice_reads_off_state, R.string.tasker_notice_hidden_state)
                ?: lockedNotice(preferences, choices),
    )
}
