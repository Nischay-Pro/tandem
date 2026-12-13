package app.tandemforactual.ui.core.session.banking

import app.tandemforactual.api.client.BankCredentialSource
import app.tandemforactual.api.client.BankProviderAccess
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.bankInstitutions
import app.tandemforactual.api.client.bankLinkStatus
import app.tandemforactual.api.client.bankProviderAccounts
import app.tandemforactual.api.client.canManageServerBankCredentials
import app.tandemforactual.api.client.removeSimpleFinBudgetToken
import app.tandemforactual.api.client.saveSimpleFinToken
import app.tandemforactual.api.client.startBankLink
import app.tandemforactual.data.regions.global.bank.BankInstitution
import app.tandemforactual.data.regions.global.bank.BankProvider
import app.tandemforactual.data.regions.global.bank.BrowserBankProvider
import app.tandemforactual.data.regions.global.bank.BrowserLink
import app.tandemforactual.data.regions.global.bank.BrowserLinkStatus
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.TIMEOUT_LINK_FAILURE
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.recoverExpected
import kotlinx.coroutines.delay

private const val BANK_LINK_TIMEOUT_MILLIS = 10 * MILLIS_PER_MINUTE
private const val BANK_LINK_POLL_MILLIS = 3 * MILLIS_PER_SECOND

internal interface BankLinkSetup {
    suspend fun loadBankProviderAccounts(
        provider: BankProvider,
        budgetId: String,
    ): BankProviderAccess

    suspend fun canManageServerBankCredentials(): Boolean

    /** Hands the token to the Actual server, which keeps it; nothing is stored on the device. */
    suspend fun saveSimpleFinToken(
        budgetId: String,
        token: String,
        scope: BankCredentialSource,
    )

    suspend fun removeSimpleFinBudgetToken(budgetId: String)

    suspend fun loadBankInstitutions(
        provider: BrowserBankProvider,
        country: String,
    ): List<BankInstitution>

    suspend fun startBankLink(
        provider: BrowserBankProvider,
        institution: BankInstitution,
    ): BrowserLink

    /** Asks the server until the bank sign-in finishes, fails, or ten minutes pass; a dropped request just asks again. */
    suspend fun awaitBankLink(
        provider: BrowserBankProvider,
        handle: String,
    ): BrowserLinkStatus
}

internal class ApiBankLinkSetup(
    private val apiClient: TandemApiClient,
    private val nowEpochMillis: () -> Long,
) : BankLinkSetup {
    override suspend fun loadBankProviderAccounts(
        provider: BankProvider,
        budgetId: String,
    ): BankProviderAccess = apiClient.bankProviderAccounts(provider, budgetId)

    override suspend fun canManageServerBankCredentials(): Boolean = apiClient.canManageServerBankCredentials()

    override suspend fun saveSimpleFinToken(
        budgetId: String,
        token: String,
        scope: BankCredentialSource,
    ) = apiClient.saveSimpleFinToken(budgetId, token, scope)

    override suspend fun removeSimpleFinBudgetToken(budgetId: String) = apiClient.removeSimpleFinBudgetToken(budgetId)

    override suspend fun loadBankInstitutions(
        provider: BrowserBankProvider,
        country: String,
    ): List<BankInstitution> = apiClient.bankInstitutions(provider, country)

    override suspend fun startBankLink(
        provider: BrowserBankProvider,
        institution: BankInstitution,
    ): BrowserLink = apiClient.startBankLink(provider, institution)

    override suspend fun awaitBankLink(
        provider: BrowserBankProvider,
        handle: String,
    ): BrowserLinkStatus {
        val deadline = nowEpochMillis() + BANK_LINK_TIMEOUT_MILLIS
        var status: BrowserLinkStatus = BrowserLinkStatus.Pending
        while (status == BrowserLinkStatus.Pending && nowEpochMillis() < deadline) {
            status = checkBankLink(provider, handle)
            if (status == BrowserLinkStatus.Pending) delay(BANK_LINK_POLL_MILLIS)
        }
        return if (status == BrowserLinkStatus.Pending) BrowserLinkStatus.Failed(TIMEOUT_LINK_FAILURE) else status
    }

    private suspend fun checkBankLink(
        provider: BrowserBankProvider,
        handle: String,
    ): BrowserLinkStatus =
        expectedResult { apiClient.bankLinkStatus(provider, handle) }.getOrElse { error ->
            when {
                error !is TandemApiException -> BrowserLinkStatus.Failed("unexpected_error")
                isRetryableBankLinkStatusFailure(error) -> BrowserLinkStatus.Pending
                else -> BrowserLinkStatus.Failed(error.errorCode)
            }
        }
}
