package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_failure_account_missing
import app.tandemforactual.ui.generated.resources.bank_failure_message_reconnect
import app.tandemforactual.ui.generated.resources.bank_failure_message_sign_in
import app.tandemforactual.ui.generated.resources.bank_failure_message_unreadable
import app.tandemforactual.ui.generated.resources.bank_failure_needs_attention
import app.tandemforactual.ui.generated.resources.bank_failure_rate_limited
import app.tandemforactual.ui.generated.resources.bank_failure_sign_in_required
import app.tandemforactual.ui.generated.resources.bank_failure_unknown
import app.tandemforactual.ui.generated.resources.bank_failure_unreadable_transaction
import kotlin.test.Test
import kotlin.test.assertEquals

class BankingLabelsTest {
    @Test
    fun anUnreadableTransactionDoesNotAskToReconnect() {
        val expected = uiText(Res.string.bank_failure_message_unreadable, uiText(Res.string.bank_failure_unreadable_transaction))
        assertEquals(expected, bankFailureMessage("unreadable_transaction", browser = false))
        assertEquals(expected, bankFailureMessage("unreadable_transaction", browser = true))
    }

    @Test
    fun otherFailuresKeepTheirReconnectAdvice() {
        assertEquals(
            uiText(Res.string.bank_failure_message_sign_in, uiText(Res.string.bank_failure_sign_in_required)),
            bankFailureMessage("item_login_required", browser = true),
        )
        assertEquals(
            uiText(Res.string.bank_failure_message_reconnect, uiText(Res.string.bank_failure_account_missing)),
            bankFailureMessage("account_missing", browser = false),
        )
        assertEquals(
            uiText(Res.string.bank_failure_message_sign_in, uiText(Res.string.bank_failure_unknown)),
            bankFailureMessage("SOME_CODE", true),
        )
    }

    @Test
    fun eachKnownCodeHasItsOwnWords() {
        assertEquals(uiText(Res.string.bank_failure_sign_in_required), bankFailureLabel("INVALID_ACCESS_TOKEN"))
        assertEquals(uiText(Res.string.bank_failure_rate_limited), bankFailureLabel("rate_limit_exceeded"))
        assertEquals(uiText(Res.string.bank_failure_needs_attention), bankFailureLabel("ACCOUNT_NEEDS_ATTENTION"))
        assertEquals(uiText(Res.string.bank_failure_account_missing), bankFailureLabel("NO_ACCOUNTS"))
        assertEquals(uiText(Res.string.bank_failure_unknown), bankFailureLabel("INTERNAL_ERROR"))
    }
}
