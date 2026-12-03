package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.ui.core.session.BackgroundBudgetKey

/** What Settings → Automation lets other apps do; both stay off until the user turns them on. */
object AutomationAccess {
    const val WRITES = "automationWritesEnabled"
    const val READS = "automationReadsEnabled"
    const val REVIEW = "automationReviewFirst"

    fun writesAllowed(preferences: Map<String, String>): Boolean = preferences[WRITES] == "true"

    /** Whether added transactions wait under To approve on their account instead of going straight into the register. */
    fun reviewFirst(preferences: Map<String, String>): Boolean = preferences[REVIEW] == "true"

    fun readsAllowed(preferences: Map<String, String>): Boolean = preferences[READS] == "true"
}

/** A failed automation call; [code] and the message reach the caller, such as Tasker's %err and %errmsg. */
class AutomationException(
    val code: Int,
    message: String,
) : Exception(message)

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
    when (kind) {
        AutomationKind.WRITE -> {
            if (!AutomationAccess.writesAllowed(preferences)) {
                throw AutomationException(
                    AutomationErrorCode.WRITES_OFF,
                    "Adding transactions is off. Turn it on in Tandem under Settings → Automation.",
                )
            }
        }

        AutomationKind.READ -> {
            if (!AutomationAccess.readsAllowed(preferences)) {
                throw AutomationException(
                    AutomationErrorCode.READS_OFF,
                    "Reading budget numbers is off. Turn it on in Tandem under Settings → Automation.",
                )
            }
        }
    }
    val selected =
        preferences["selectedBudgetId"]?.takeIf(String::isNotBlank)
            ?: throw AutomationException(AutomationErrorCode.NO_BUDGET, "No budget is open. Open a budget in Tandem first.")
    if (isDemoBudgetId(selected)) {
        throw AutomationException(
            AutomationErrorCode.NO_BUDGET,
            "The sample budget stays inside Tandem. Open one of your own budgets to use it from other apps.",
        )
    }
    val chosen = automationInput(budgetId)?.takeIf { it != selected }?.let { AutomationBudgets.find(preferences, it) }
    if (kind == AutomationKind.WRITE && preferences["readOnlyMode"] == "true") {
        throw AutomationException(
            AutomationErrorCode.READ_ONLY,
            "Lock editing is on in Tandem. Turn it off under Settings → Security and privacy to add transactions.",
        )
    }
    if (kind == AutomationKind.READ) requireAmountsVisible(preferences)
    return chosen?.let { AutomationTarget(it.id, it.encrypted) }
        ?: AutomationTarget(selected, preferences["selectedBudgetEncrypted"] == "true")
}

/**
 * The budget whose account and category names may be offered, the open one unless [budgetId] names another known
 * budget: only once either opt-in is on, and for an encrypted budget only when [encryptedReadable], because the person
 * let automation read it while it's locked.
 */
fun automationNamesTarget(
    preferences: Map<String, String>,
    encryptedReadable: Boolean = false,
    budgetId: String? = null,
): AutomationTarget? {
    if (!AutomationAccess.writesAllowed(preferences) && !AutomationAccess.readsAllowed(preferences)) return null
    val selected = sharedBudgetId(preferences)
    val chosen =
        budgetId
            ?.takeIf { it.isNotBlank() && it != selected }
            ?.let { id -> AutomationBudgets.decode(preferences).firstOrNull { it.id == id } }
    val target =
        chosen?.let { AutomationTarget(it.id, it.encrypted) }
            ?: AutomationTarget(selected ?: return null, preferences["selectedBudgetEncrypted"] == "true")
    return target.takeUnless { it.encrypted && !encryptedReadable }
}

/** Reads stay closed whenever the home-screen widget would hide amounts too. */
private fun requireAmountsVisible(preferences: Map<String, String>) {
    if (preferences["biometricLockEnabled"] == "true") {
        throw AutomationException(AutomationErrorCode.APP_LOCKED, "Tandem is locked. Turn off app lock in Tandem to read budget numbers.")
    }
    if (preferences["privacyModeEnabled"] == "true") {
        throw AutomationException(
            AutomationErrorCode.AMOUNTS_HIDDEN,
            "Amounts are hidden in Tandem. Turn off Hide budget amounts to read them.",
        )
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
        ?: throw AutomationException(
            AutomationErrorCode.BUDGET_LOCKED,
            "This encrypted budget is locked. In Tandem, turn on Schedule background sync for it so automation apps can use it while it’s locked.",
        )
}

private val UNSET_VARIABLE = Regex("^%[A-Za-z0-9_]+$")

/** A caller's text input, or null when it's blank or a Tasker variable that was never set, such as `%payee`. */
fun automationInput(value: String?): String? = value?.trim()?.takeUnless { it.isEmpty() || UNSET_VARIABLE.matches(it) }
