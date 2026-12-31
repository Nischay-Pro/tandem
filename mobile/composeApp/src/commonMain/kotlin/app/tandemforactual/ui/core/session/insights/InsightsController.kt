package app.tandemforactual.ui.core.session.insights

import app.tandemforactual.api.client.BudgetChangeHistory
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.budgetAccountMovements
import app.tandemforactual.api.client.budgetAccountStartDates
import app.tandemforactual.api.client.budgetChangeHistory
import app.tandemforactual.api.client.budgetTaggedPayments
import app.tandemforactual.api.client.deviceChangeHistory
import app.tandemforactual.api.client.discoverBudgetSchedules
import app.tandemforactual.api.client.exportBudgetTransactions
import app.tandemforactual.api.client.fetchBudgetChanges
import app.tandemforactual.api.client.undoBudgetChange
import app.tandemforactual.data.actual.DiscoveredSchedule
import app.tandemforactual.data.actual.OwnEdit
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_undo_change_failed

/** Read-only views of the budget: checkup, change history with undo, rule preview, CSV export and account inflows. */
internal class InsightsController(
    private val apiClient: TandemApiClient,
    private val ownEdits: suspend (String, List<String>) -> List<OwnEdit>,
    private val waitingTexts: suspend (String) -> Set<String>?,
    private val undoCall: suspend (String, String, String?) -> UndoResult = { budgetId, changeId, password ->
        apiClient.undoBudgetChange(budgetId, changeId, password, { waitingTexts(budgetId) }) { ids -> ownEdits(budgetId, ids) }
    },
    private val performBudgetAction: suspend (String, String?, UiText, suspend () -> Unit) -> Boolean,
) : BudgetCheckup by ApiBudgetCheckup(apiClient) {
    suspend fun loadAccountMovements(
        budgetId: String,
        accountIds: List<String>,
        encryptionPassword: String?,
    ): Map<String, List<AccountMovement>> = tryLoadAccountMovements(budgetId, accountIds, encryptionPassword).orEmpty()

    /** Like [loadAccountMovements], but null when they couldn't be loaded. */
    suspend fun tryLoadAccountMovements(
        budgetId: String,
        accountIds: List<String>,
        encryptionPassword: String?,
    ): Map<String, List<AccountMovement>>? =
        expectedResult { apiClient.budgetAccountMovements(budgetId, accountIds, encryptionPassword) }.getOrNull()

    /** Each account's first transaction date, its starting balance included; null when they couldn't be loaded. */
    suspend fun tryLoadAccountStartDates(
        budgetId: String,
        accountIds: List<String>,
        encryptionPassword: String?,
    ): Map<String, String>? = expectedResult { apiClient.budgetAccountStartDates(budgetId, accountIds, encryptionPassword) }.getOrNull()

    suspend fun loadTaggedPayments(
        budgetId: String,
        tag: String,
        fromDate: String,
        encryptionPassword: String?,
    ): List<TaggedPayment>? = expectedResult { apiClient.budgetTaggedPayments(budgetId, tag, fromDate, encryptionPassword) }.getOrNull()

    suspend fun loadChangeHistory(
        budgetId: String,
        encryptionPassword: String?,
    ): BudgetChangeHistory? = expectedResult { apiClient.budgetChangeHistory(budgetId, encryptionPassword) }.getOrNull()

    /** The history this device holds, or null when it has no copy to read. */
    suspend fun loadDeviceChangeHistory(
        budgetId: String,
        encryptionPassword: String?,
    ): BudgetChangeHistory? = expectedResult { apiClient.deviceChangeHistory(budgetId, encryptionPassword) }.getOrNull()

    /** Brings Actual's newer changes to the device; false when they couldn't be fetched. */
    suspend fun fetchNewerChanges(
        budgetId: String,
        encryptionPassword: String?,
    ): Boolean = expectedResult { apiClient.fetchBudgetChanges(budgetId, encryptionPassword) }.isSuccess

    suspend fun exportTransactions(
        budgetId: String,
        from: String,
        to: String,
        encryptionPassword: String?,
    ): Result<String> = expectedResult { apiClient.exportBudgetTransactions(budgetId, from, to, encryptionPassword) }

    /** Recurring payments that could become schedules, or null when the budget couldn't be read. */
    suspend fun discoverSchedules(
        budgetId: String,
        encryptionPassword: String?,
    ): List<DiscoveredSchedule>? = expectedResult { apiClient.discoverBudgetSchedules(budgetId, encryptionPassword) }.getOrNull()

    suspend fun undoChange(
        budgetId: String,
        changeId: String,
        encryptionPassword: String?,
    ): UndoResult? {
        var result: UndoResult? = null
        // A refresh that fails afterwards doesn't take back an undo that already happened.
        performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_undo_change_failed)) {
            result = undoCall(budgetId, changeId, encryptionPassword)
        }
        return result
    }
}
