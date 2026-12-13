package app.tandemforactual.ui.core.session.banking

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.budgetBankSyncInterval
import app.tandemforactual.api.client.budgetReviewsNewBankTransactions
import app.tandemforactual.api.client.setBudgetBankSyncInterval
import app.tandemforactual.api.client.setBudgetReviewsNewBankTransactions
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bank_review_save_failed
import app.tandemforactual.ui.generated.resources.session_bank_schedule_save_failed

/** Actual's bank sync settings for the open budget: how often it syncs and whether new transactions need review. */
internal interface BankSyncSettings {
    fun syncIntervalMinutesForBudget(budgetId: String): Int?

    suspend fun loadSyncInterval(
        budgetId: String,
        encryptionPassword: String?,
    )

    suspend fun setSyncInterval(
        budgetId: String,
        minutes: Int,
        encryptionPassword: String?,
    ): Boolean

    fun reviewsNewTransactionsForBudget(budgetId: String): Boolean?

    suspend fun loadReviewNewTransactions(
        budgetId: String,
        encryptionPassword: String?,
    )

    suspend fun setReviewNewTransactions(
        budgetId: String,
        on: Boolean,
        encryptionPassword: String?,
    ): Boolean
}

internal class ApiBankSyncSettings(
    private val apiClient: TandemApiClient,
    private val performBudgetAction: suspend (String, String?, UiText, suspend () -> Unit) -> Boolean,
) : BankSyncSettings {
    /** Actual's Automatic syncing interval for the open budget in minutes, 0 when off, null until loaded. */
    private var syncIntervalState by mutableStateOf<BudgetScopedValue<Int>?>(null)

    /** Actual's flag for tagging new bank transactions `#unreviewed`, for the open budget; null until loaded. */
    private var reviewNewState by mutableStateOf<BudgetScopedValue<Boolean>?>(null)

    override fun syncIntervalMinutesForBudget(budgetId: String): Int? = syncIntervalState?.forBudget(budgetId)

    override suspend fun loadSyncInterval(
        budgetId: String,
        encryptionPassword: String?,
    ) {
        syncIntervalState = BudgetScopedValue(budgetId, apiClient.budgetBankSyncInterval(budgetId, encryptionPassword))
    }

    override suspend fun setSyncInterval(
        budgetId: String,
        minutes: Int,
        encryptionPassword: String?,
    ): Boolean {
        val saved =
            performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_bank_schedule_save_failed)) {
                apiClient.setBudgetBankSyncInterval(budgetId, minutes, encryptionPassword)
                syncIntervalState = BudgetScopedValue(budgetId, minutes)
            }
        if (saved) expectedResult { loadSyncInterval(budgetId, encryptionPassword) }
        return saved
    }

    override fun reviewsNewTransactionsForBudget(budgetId: String): Boolean? = reviewNewState?.forBudget(budgetId)

    override suspend fun loadReviewNewTransactions(
        budgetId: String,
        encryptionPassword: String?,
    ) {
        reviewNewState = BudgetScopedValue(budgetId, apiClient.budgetReviewsNewBankTransactions(budgetId, encryptionPassword))
    }

    override suspend fun setReviewNewTransactions(
        budgetId: String,
        on: Boolean,
        encryptionPassword: String?,
    ): Boolean =
        performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_bank_review_save_failed)) {
            apiClient.setBudgetReviewsNewBankTransactions(budgetId, on, encryptionPassword)
            reviewNewState = BudgetScopedValue(budgetId, on)
        }
}
