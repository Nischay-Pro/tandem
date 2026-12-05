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

/** Plain words for the bank error codes Actual's providers return. */
internal fun bankFailureLabel(code: String): UiText =
    when (code.uppercase()) {
        "ITEM_LOGIN_REQUIRED", "INVALID_ACCESS_TOKEN" -> uiText(Res.string.bank_failure_sign_in_required)
        "RATE_LIMIT_EXCEEDED" -> uiText(Res.string.bank_failure_rate_limited)
        "ACCOUNT_NEEDS_ATTENTION" -> uiText(Res.string.bank_failure_needs_attention)
        "NO_ACCOUNTS", "ACCOUNT_MISSING" -> uiText(Res.string.bank_failure_account_missing)
        "UNREADABLE_TRANSACTION" -> uiText(Res.string.bank_failure_unreadable_transaction)
        else -> uiText(Res.string.bank_failure_unknown)
    }

/** Why a linked account's last sync failed, and what to do about it; [browser] banks are relinked by signing in again. */
internal fun bankFailureMessage(
    code: String,
    browser: Boolean,
): UiText =
    uiText(
        when {
            code.uppercase() == "UNREADABLE_TRANSACTION" -> Res.string.bank_failure_message_unreadable
            browser -> Res.string.bank_failure_message_sign_in
            else -> Res.string.bank_failure_message_reconnect
        },
        bankFailureLabel(code),
    )
