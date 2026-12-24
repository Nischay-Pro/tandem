package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.data.store.ownedByAnotherServer
import app.tandemforactual.data.store.readOnlyReason
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.ui.core.BIOMETRIC_LOCK_ENABLED_KEY
import app.tandemforactual.ui.core.PRIVACY_MODE_ENABLED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ID_KEY
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BackgroundBudgetKey
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_error_actual_unsupported
import app.tandemforactual.ui.generated.resources.automation_error_amounts_hidden
import app.tandemforactual.ui.generated.resources.automation_error_app_locked
import app.tandemforactual.ui.generated.resources.automation_error_needs_background_sync
import app.tandemforactual.ui.generated.resources.automation_error_no_budget
import app.tandemforactual.ui.generated.resources.automation_error_other_server
import app.tandemforactual.ui.generated.resources.automation_error_read_only
import app.tandemforactual.ui.generated.resources.automation_error_reads_off
import app.tandemforactual.ui.generated.resources.automation_error_sample_budget
import app.tandemforactual.ui.generated.resources.automation_error_writes_off

/** What Settings → Automation lets other apps do; both stay off until the user turns them on. */
object AutomationAccess {
    const val WRITES = "automationWritesEnabled"
    const val READS = "automationReadsEnabled"
    const val REVIEW = "automationReviewFirst"

    fun writesAllowed(preferences: Map<String, String>): Boolean = preferences[WRITES]?.toBooleanStrictOrNull() == true

    /** Whether added transactions wait under To approve on their account instead of going straight into the register. */
    fun reviewFirst(preferences: Map<String, String>): Boolean = preferences[REVIEW]?.toBooleanStrictOrNull() == true

    fun readsAllowed(preferences: Map<String, String>): Boolean = preferences[READS]?.toBooleanStrictOrNull() == true
}

/** A failed automation call; [code] and the message reach the caller, such as Tasker's %err and %errmsg. */
class AutomationException internal constructor(
    val code: Int,
    internal val text: UiText,
    cause: Throwable? = null,
) : Exception((text as? UiText.Plain)?.text, cause) {
    constructor(code: Int, message: String) : this(code, message.asUiText())

    /** The message in the device language. */
    suspend fun loadMessage(maskNames: Boolean): String = text.load(maskNames)
}

object AutomationErrorCode {
    const val WRITES_OFF = 1
    const val READS_OFF = 2
    const val NO_BUDGET = 3
    const val BUDGET_LOCKED = 4
    const val READ_ONLY = 5
    const val AMOUNT = 6
    const val ACCOUNT = 7
    const val DATE = 8
    const val PAYEE = 9
    const val CLEARED = 10
    const val MONTH = 11
    const val CATEGORY = 12
    const val NOT_ON_DEVICE = 13
    const val SAVE_FAILED = 14
    const val APP_LOCKED = 15
    const val AMOUNTS_HIDDEN = 16
    const val NOT_SET_UP_IN_TANDEM = 17
}

enum class AutomationKind { WRITE, READ }

/** The refusal an automation gets while the budget is read-only. */
fun readOnlyAutomationError(reason: ReadOnlyReason): AutomationException =
    when (reason) {
        ReadOnlyReason.SAMPLE_BUDGET -> {
            AutomationException(AutomationErrorCode.NO_BUDGET, uiText(Res.string.automation_error_sample_budget))
        }

        ReadOnlyReason.ACTUAL_UNSUPPORTED -> {
            AutomationException(AutomationErrorCode.READ_ONLY, uiText(Res.string.automation_error_actual_unsupported))
        }

        ReadOnlyReason.LOCKED -> {
            AutomationException(AutomationErrorCode.READ_ONLY, uiText(Res.string.automation_error_read_only))
        }

        ReadOnlyReason.OTHER_SERVER -> {
            AutomationException(AutomationErrorCode.READ_ONLY, uiText(Res.string.automation_error_other_server))
        }
    }

/** Refuses an automated change while [budgetId] is read-only, as [automationTarget] does from the saved settings. */
suspend fun WriteLock.requireAutomationWritable(budgetId: String) {
    reasonFor(budgetId)?.let { throw readOnlyAutomationError(it) }
}

/** The open budget an automation call works on. */
data class AutomationTarget(
    val budgetId: String,
    val encrypted: Boolean,
)

/**
 * The selected budget, or [budgetId] when the caller chose one of the budgets this device knows, once the user's
 * Automation settings allow [kind]; otherwise the reason it can't run.
 */
fun automationTarget(
    preferences: Map<String, String>,
    kind: AutomationKind,
    budgetId: String? = null,
): AutomationTarget {
    requireKindAllowed(preferences, kind)
    val selected = selectedRealBudgetId(preferences)
    val chosen = automationInput(budgetId)?.takeIf { it != selected }?.let { AutomationBudgets.find(preferences, it) }
    val target =
        chosen?.let { AutomationTarget(it.id, it.encrypted) }
            ?: AutomationTarget(selected, preferences[SELECTED_BUDGET_ENCRYPTED_KEY]?.toBooleanStrictOrNull() == true)
    if (ownedByAnotherServer(preferences, target.budgetId)) throw readOnlyAutomationError(ReadOnlyReason.OTHER_SERVER)
    if (kind == AutomationKind.WRITE) readOnlyReason(preferences, target.budgetId)?.let { throw readOnlyAutomationError(it) }
    if (kind == AutomationKind.READ) requireAmountsVisible(preferences)
    return target
}

private fun requireKindAllowed(
    preferences: Map<String, String>,
    kind: AutomationKind,
) {
    when (kind) {
        AutomationKind.WRITE -> {
            if (!AutomationAccess.writesAllowed(preferences)) {
                throw AutomationException(AutomationErrorCode.WRITES_OFF, uiText(Res.string.automation_error_writes_off))
            }
        }

        AutomationKind.READ -> {
            if (!AutomationAccess.readsAllowed(preferences)) {
                throw AutomationException(AutomationErrorCode.READS_OFF, uiText(Res.string.automation_error_reads_off))
            }
        }
    }
}

private fun selectedRealBudgetId(preferences: Map<String, String>): String {
    val selected =
        preferences[SELECTED_BUDGET_ID_KEY]?.takeIf(String::isNotBlank)
            ?: throw AutomationException(AutomationErrorCode.NO_BUDGET, uiText(Res.string.automation_error_no_budget))
    if (isDemoBudgetId(selected)) {
        throw AutomationException(AutomationErrorCode.NO_BUDGET, uiText(Res.string.automation_error_sample_budget))
    }
    return selected
}

/**
 * The budget whose account and category names may be offered, the open one unless [budgetId] names another known
 * budget: only once either opt-in is on and neither app lock nor Hide budget amounts is, and for an encrypted budget
 * only when [encryptedReadable], because the person let automation read it while it's locked.
 */
fun automationNamesTarget(
    preferences: Map<String, String>,
    encryptedReadable: Boolean = false,
    budgetId: String? = null,
): AutomationTarget? {
    if (!AutomationAccess.writesAllowed(preferences) && !AutomationAccess.readsAllowed(preferences)) return null
    if (preferences[BIOMETRIC_LOCK_ENABLED_KEY]?.toBooleanStrictOrNull() == true ||
        preferences[PRIVACY_MODE_ENABLED_KEY]?.toBooleanStrictOrNull() == true
    ) {
        return null
    }
    val selected = sharedBudgetId(preferences)
    val chosen =
        budgetId
            ?.takeIf { it.isNotBlank() && it != selected }
            ?.let { id -> AutomationBudgets.decode(preferences).firstOrNull { it.id == id } }
    val target =
        chosen?.let { AutomationTarget(it.id, it.encrypted) }
            ?: AutomationTarget(selected ?: return null, preferences[SELECTED_BUDGET_ENCRYPTED_KEY]?.toBooleanStrictOrNull() == true)
    return target.takeUnless { it.encrypted && !encryptedReadable }
}

/** Reads stay closed whenever the home-screen widget would hide amounts too. */
private fun requireAmountsVisible(preferences: Map<String, String>) {
    if (preferences[BIOMETRIC_LOCK_ENABLED_KEY]?.toBooleanStrictOrNull() == true) {
        throw AutomationException(AutomationErrorCode.APP_LOCKED, uiText(Res.string.automation_error_app_locked))
    }
    if (preferences[PRIVACY_MODE_ENABLED_KEY]?.toBooleanStrictOrNull() == true) {
        throw AutomationException(AutomationErrorCode.AMOUNTS_HIDDEN, uiText(Res.string.automation_error_amounts_hidden))
    }
}

/**
 * The database [target] lives in. An encrypted budget opens only with the password kept for background sync; without
 * it the call fails, because a background call can never ask for the password.
 */
suspend fun automationDatabase(
    target: AutomationTarget,
    mainDatabase: TandemDatabase,
    backgroundKey: String?,
    openVault: suspend (budgetId: String, password: String) -> TandemDatabase?,
): TandemDatabase {
    if (!target.encrypted) return mainDatabase
    val password = BackgroundBudgetKey.decode(backgroundKey)?.takeIf { it.first == target.budgetId }?.second
    return password?.let { openVault(target.budgetId, it) }
        ?: throw AutomationException(AutomationErrorCode.BUDGET_LOCKED, uiText(Res.string.automation_error_needs_background_sync))
}

private val UNSET_VARIABLE = Regex("^%[A-Za-z0-9_]+$")

/** A caller's text input, or null when it's blank or a Tasker variable that was never set, such as `%payee`. */
fun automationInput(value: String?): String? = value?.trim()?.takeUnless { it.isEmpty() || UNSET_VARIABLE.matches(it) }
