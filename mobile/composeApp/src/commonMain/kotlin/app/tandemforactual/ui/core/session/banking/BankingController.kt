package app.tandemforactual.ui.core.session.banking

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetLinkedAccounts
import app.tandemforactual.api.client.claimDueBankSync
import app.tandemforactual.api.client.linkBudgetBankAccount
import app.tandemforactual.api.client.linkBudgetBankAccountToNewAccount
import app.tandemforactual.api.client.runBudgetBankSync
import app.tandemforactual.api.client.unlinkBudgetBankAccount
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.regions.global.bank.BankProvider
import app.tandemforactual.data.regions.global.bank.BankProviderAccount
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.ADDRESS_UNREACHABLE_ERROR_CODE
import app.tandemforactual.ui.core.SERVER_TIMEOUT_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.HttpStatus
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bank_create_link_failed
import app.tandemforactual.ui.generated.resources.session_bank_link_failed
import app.tandemforactual.ui.generated.resources.session_bank_sync_failed
import app.tandemforactual.ui.generated.resources.session_bank_unlink_failed

/** A server value that should only be shown while its budget is selected. */
internal data class BudgetScopedValue<T>(
    val budgetId: String,
    val value: T,
) {
    fun forBudget(selectedBudgetId: String): T? = value.takeIf { budgetId == selectedBudgetId }
}

internal fun isRetryableBankLinkStatusFailure(error: TandemApiException): Boolean =
    error.errorCode in setOf(ADDRESS_UNREACHABLE_ERROR_CODE, SERVER_TIMEOUT_ERROR_CODE) ||
        error.httpStatus?.let { it in HttpStatus.SERVER_ERROR } == true

/** Bank links for the open budget: providers, browser sign-in, linking and bank sync through the Actual server. */
internal class BankingController(
    private val apiClient: TandemApiClient,
    private val nowEpochMillis: () -> Long,
    private val preferences: () -> AppPreferencesStore?,
    private val bankSyncSignFlips: suspend (String) -> Set<String> = { emptySet() },
    private val performBudgetAction: suspend (String, String?, UiText, suspend () -> Unit) -> Boolean,
) : BankLinkSetup by ApiBankLinkSetup(apiClient, nowEpochMillis),
    BankSyncSettings by ApiBankSyncSettings(apiClient, performBudgetAction) {
    /** Bank links for the last budget loaded, with when each last synced and whether its last sync failed. */
    private var bankLinksState by mutableStateOf<BudgetScopedValue<List<LinkedAccount>>?>(null)

    fun linkedAccountsForBudget(budgetId: String): List<LinkedAccount> = bankLinksState?.forBudget(budgetId).orEmpty()

    /** Runs bank sync when Actual's schedule says it's due, once per interval at most even when a bank keeps failing. */
    suspend fun runAutomaticBankSyncIfDue(
        budgetId: String,
        encryptionPassword: String?,
    ): Boolean {
        val store = preferences() ?: return false
        if (!apiClient.claimDueBankSync(budgetId, encryptionPassword, store, nowEpochMillis())) return false
        return runBankSync(budgetId, encryptionPassword)
    }

    suspend fun loadLinkedAccounts(
        budgetId: String,
        encryptionPassword: String?,
    ): List<LinkedAccount> =
        apiClient.budgetLinkedAccounts(budgetId, encryptionPassword).also { bankLinksState = BudgetScopedValue(budgetId, it) }

    suspend fun linkBankAccount(
        budgetId: String,
        accountId: String,
        provider: BankProvider,
        account: BankProviderAccount,
        encryptionPassword: String?,
    ): Boolean =
        performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_bank_link_failed)) {
            apiClient.linkBudgetBankAccount(budgetId, accountId, provider, account, encryptionPassword)
        }

    suspend fun linkBankAccountToNewAccount(
        budgetId: String,
        offBudget: Boolean,
        provider: BankProvider,
        account: BankProviderAccount,
        encryptionPassword: String?,
    ): Boolean =
        performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_bank_create_link_failed)) {
            apiClient.linkBudgetBankAccountToNewAccount(budgetId, offBudget, provider, account, encryptionPassword)
        }

    suspend fun unlinkBankAccount(
        budgetId: String,
        accountId: String,
        encryptionPassword: String?,
    ): Boolean =
        performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_bank_unlink_failed)) {
            apiClient.unlinkBudgetBankAccount(budgetId, accountId, encryptionPassword)
        }

    suspend fun runBankSync(
        budgetId: String,
        encryptionPassword: String?,
    ): Boolean =
        performBudgetAction(
            budgetId,
            encryptionPassword,
            uiText(Res.string.session_bank_sync_failed),
        ) {
            try {
                apiClient.runBudgetBankSync(budgetId, encryptionPassword, bankSyncSignFlips(budgetId))
            } finally {
                expectedResult { loadLinkedAccounts(budgetId, encryptionPassword) }
            }
        }
}
