package app.tandemforactual.ui

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.ui.core.session.banking.isRetryableBankLinkStatusFailure
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BankLinkPollingRecoveryTest {
    @Test
    fun retriesOnlyTransientBankLinkStatusFailures() {
        assertTrue(isRetryableBankLinkStatusFailure(TandemApiException("address_unreachable")))
        assertTrue(isRetryableBankLinkStatusFailure(TandemApiException("server_timeout")))
        assertTrue(isRetryableBankLinkStatusFailure(TandemApiException("server_unavailable", 503)))

        assertFalse(isRetryableBankLinkStatusFailure(TandemApiException("sign_in_expired", 401)))
        assertFalse(isRetryableBankLinkStatusFailure(TandemApiException("bank_sync_failed")))
    }
}
