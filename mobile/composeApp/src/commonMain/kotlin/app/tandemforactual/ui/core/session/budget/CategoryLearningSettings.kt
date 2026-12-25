package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.budgetLearnsCategories
import app.tandemforactual.api.client.payeeLearnsCategories
import app.tandemforactual.api.client.setBudgetLearnsCategories
import app.tandemforactual.api.client.setPayeeLearnsCategories
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.banking.BudgetScopedValue
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_learning_save_failed

/** Whether Actual learns a payee's category from saved entries, for the open budget and for each payee. */
internal class CategoryLearningSettings(
    private val apiClient: TandemApiClient,
    private val performBudgetAction: suspend (String, String?, UiText, suspend () -> Unit) -> Boolean,
) {
    private var budgetState by mutableStateOf<BudgetScopedValue<Boolean>?>(null)
    private var payeeStates by mutableStateOf<Map<Pair<String, String>, Boolean>>(emptyMap())
    private var unreadable by mutableStateOf<Set<Pair<String, String?>>>(emptySet())

    /** Whether the last try to read the budget switch, or one payee's, failed, so the row can say why it is waiting. */
    fun failedToLoad(
        budgetId: String,
        payeeId: String? = null,
    ): Boolean = (budgetId to payeeId) in unreadable

    /** The budget-wide switch, null until loaded. */
    fun enabledForBudget(budgetId: String): Boolean? = budgetState?.forBudget(budgetId)

    /** One payee's switch, null until loaded. */
    fun payeeLearns(
        budgetId: String,
        payeeId: String,
    ): Boolean? = payeeStates[budgetId to payeeId]

    suspend fun load(
        budgetId: String,
        encryptionPassword: String?,
    ) {
        expectedResult { apiClient.budgetLearnsCategories(budgetId, encryptionPassword) }
            .onSuccess { budgetState = BudgetScopedValue(budgetId, it) }
            .also { unreadable = if (it.isSuccess) unreadable - (budgetId to null) else unreadable + (budgetId to null) }
    }

    suspend fun loadPayee(
        budgetId: String,
        payeeId: String,
        encryptionPassword: String?,
    ) {
        expectedResult { apiClient.payeeLearnsCategories(budgetId, payeeId, encryptionPassword) }
            .onSuccess { payeeStates = payeeStates + ((budgetId to payeeId) to it) }
            .also { unreadable = if (it.isSuccess) unreadable - (budgetId to payeeId) else unreadable + (budgetId to payeeId) }
    }

    suspend fun setEnabled(
        budgetId: String,
        on: Boolean,
        encryptionPassword: String?,
    ): Boolean =
        performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_learning_save_failed)) {
            apiClient.setBudgetLearnsCategories(budgetId, on, encryptionPassword)
        }.also { saved -> if (saved) budgetState = BudgetScopedValue(budgetId, on) }

    suspend fun setPayee(
        budgetId: String,
        payeeId: String,
        on: Boolean,
        encryptionPassword: String?,
    ): Boolean =
        performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_learning_save_failed)) {
            apiClient.setPayeeLearnsCategories(budgetId, payeeId, on, encryptionPassword)
        }.also { saved -> if (saved) payeeStates = payeeStates + ((budgetId to payeeId) to on) }
}
