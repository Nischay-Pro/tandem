package app.tandemforactual.ui.core.session.banking

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.BankCredentialSource
import app.tandemforactual.api.client.BankProviderAccess
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.bankInstitutions
import app.tandemforactual.api.client.bankLinkStatus
import app.tandemforactual.api.client.bankProviderAccounts
import app.tandemforactual.api.client.budgetBankSyncInterval
import app.tandemforactual.api.client.budgetLinkedAccounts
import app.tandemforactual.api.client.budgetReviewsNewBankTransactions
import app.tandemforactual.api.client.canManageServerBankCredentials
import app.tandemforactual.api.client.claimDueBankSync
import app.tandemforactual.api.client.linkBudgetBankAccount
import app.tandemforactual.api.client.linkBudgetBankAccountToNewAccount
import app.tandemforactual.api.client.removeSimpleFinBudgetToken
import app.tandemforactual.api.client.runBudgetBankSync
import app.tandemforactual.api.client.saveSimpleFinToken
import app.tandemforactual.api.client.setBudgetBankSyncInterval
import app.tandemforactual.api.client.setBudgetReviewsNewBankTransactions
import app.tandemforactual.api.client.startBankLink
import app.tandemforactual.api.client.unlinkBudgetBankAccount
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.regions.global.bank.BankInstitution
import app.tandemforactual.data.regions.global.bank.BankProvider
import app.tandemforactual.data.regions.global.bank.BankProviderAccount
import app.tandemforactual.data.regions.global.bank.BrowserBankProvider
import app.tandemforactual.data.regions.global.bank.BrowserLink
import app.tandemforactual.data.regions.global.bank.BrowserLinkStatus
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.banking.BankingController
import app.tandemforactual.ui.core.session.runCatchingExceptCancellation
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bank_create_link_failed
import app.tandemforactual.ui.generated.resources.session_bank_link_failed
import app.tandemforactual.ui.generated.resources.session_bank_review_save_failed
import app.tandemforactual.ui.generated.resources.session_bank_schedule_save_failed
import app.tandemforactual.ui.generated.resources.session_bank_sync_failed
import app.tandemforactual.ui.generated.resources.session_bank_unlink_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** A server value that should only be shown while its budget is selected. */
internal data class BudgetScopedValue<T>(
    val budgetId: String,
    val value: T,
) {
    fun forBudget(selectedBudgetId: String): T? = value.takeIf { budgetId == selectedBudgetId }
}

internal fun isRetryableBankLinkStatusFailure(error: TandemApiException): Boolean =
    error.errorCode in setOf("address_unreachable", "server_timeout") || error.httpStatus?.let { it in 500..599 } == true

/** Bank links for the open budget: providers, browser sign-in, linking and bank sync through the Actual server. */
internal class BankingController(
    private val apiClient: TandemApiClient,
    private val nowEpochMillis: () -> Long,
    private val preferences: () -> AppPreferencesStore?,
    private val bankSyncSignFlips: suspend (String) -> Set<String> = { emptySet() },
    private val performBudgetAction: suspend (String, String?, UiText, suspend () -> Unit) -> Boolean,
) {
    suspend fun loadBankProviderAccounts(
        provider: BankProvider,
        budgetId: String,
    ): BankProviderAccess = apiClient.bankProviderAccounts(provider, budgetId)

    suspend fun canManageServerBankCredentials(): Boolean = apiClient.canManageServerBankCredentials()

    /** Hands the token to the Actual server, which keeps it; nothing is stored on the device. */
    suspend fun saveSimpleFinToken(
        budgetId: String,
        token: String,
        scope: BankCredentialSource,
    ) = apiClient.saveSimpleFinToken(budgetId, token, scope)

    suspend fun removeSimpleFinBudgetToken(budgetId: String) = apiClient.removeSimpleFinBudgetToken(budgetId)

    suspend fun loadBankInstitutions(
        provider: BrowserBankProvider,
        country: String,
    ): List<BankInstitution> = apiClient.bankInstitutions(provider, country)

    suspend fun startBankLink(
        provider: BrowserBankProvider,
        institution: BankInstitution,
    ): BrowserLink = apiClient.startBankLink(provider, institution)

    /** Asks the server until the bank sign-in finishes, fails, or ten minutes pass; a dropped request just asks again. */
    suspend fun awaitBankLink(
        provider: BrowserBankProvider,
        handle: String,
    ): BrowserLinkStatus {
        val deadline = nowEpochMillis() + BANK_LINK_TIMEOUT_MILLIS
        while (nowEpochMillis() < deadline) {
            val status =
                try {
                    apiClient.bankLinkStatus(provider, handle)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: TandemApiException) {
                    if (isRetryableBankLinkStatusFailure(error)) {
                        BrowserLinkStatus.Pending
                    } else {
                        return BrowserLinkStatus.Failed(error.errorCode)
                    }
                } catch (_: Exception) {
                    return BrowserLinkStatus.Failed("unexpected_error")
                }
            if (status != BrowserLinkStatus.Pending) return status
            delay(BANK_LINK_POLL_MILLIS)
        }
        return BrowserLinkStatus.Failed("timeout")
    }

    /** Bank links for the last budget loaded, with when each last synced and whether its last sync failed. */
    private var bankLinksState by mutableStateOf<BudgetScopedValue<List<LinkedAccount>>?>(null)

    /** Actual's Automatic syncing interval for the open budget in minutes, 0 when off, null until loaded. */
    private var syncIntervalState by mutableStateOf<BudgetScopedValue<Int>?>(null)

    fun linkedAccountsForBudget(budgetId: String): List<LinkedAccount> = bankLinksState?.forBudget(budgetId).orEmpty()

    fun syncIntervalMinutesForBudget(budgetId: String): Int? = syncIntervalState?.forBudget(budgetId)

    suspend fun loadSyncInterval(
        budgetId: String,
        encryptionPassword: String?,
    ) {
        syncIntervalState = BudgetScopedValue(budgetId, apiClient.budgetBankSyncInterval(budgetId, encryptionPassword))
    }

    suspend fun setSyncInterval(
        budgetId: String,
        minutes: Int,
        encryptionPassword: String?,
    ): Boolean {
        val saved =
            performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_bank_schedule_save_failed)) {
                apiClient.setBudgetBankSyncInterval(budgetId, minutes, encryptionPassword)
                syncIntervalState = BudgetScopedValue(budgetId, minutes)
            }
        if (saved) runCatchingExceptCancellation { loadSyncInterval(budgetId, encryptionPassword) }
        return saved
    }

    /** Actual's flag for tagging new bank transactions `#unreviewed`, for the open budget; null until loaded. */
    private var reviewNewState by mutableStateOf<BudgetScopedValue<Boolean>?>(null)

    fun reviewsNewTransactionsForBudget(budgetId: String): Boolean? = reviewNewState?.forBudget(budgetId)

    suspend fun loadReviewNewTransactions(
        budgetId: String,
        encryptionPassword: String?,
    ) {
        reviewNewState = BudgetScopedValue(budgetId, apiClient.budgetReviewsNewBankTransactions(budgetId, encryptionPassword))
    }

    suspend fun setReviewNewTransactions(
        budgetId: String,
        on: Boolean,
        encryptionPassword: String?,
    ): Boolean =
        performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_bank_review_save_failed)) {
            apiClient.setBudgetReviewsNewBankTransactions(budgetId, on, encryptionPassword)
            reviewNewState = BudgetScopedValue(budgetId, on)
        }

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
                runCatchingExceptCancellation { loadLinkedAccounts(budgetId, encryptionPassword) }
            }
        }

    private companion object {
        const val BANK_LINK_TIMEOUT_MILLIS = 10 * MILLIS_PER_MINUTE
        const val BANK_LINK_POLL_MILLIS = 3 * MILLIS_PER_SECOND
    }
}
