package app.tandemforactual.api.client

import app.tandemforactual.data.store.INVALID_REQUEST

data class AuthenticatedDevice(
    val deviceId: String,
    val principalId: String,
    val budgetIds: List<String>,
    /** False for a sign-in saved before Tandem recorded the person, until the server says who it belongs to. */
    val personConfirmed: Boolean = true,
)

/** What the server says about the budgets it lists, read to decide whose the saved ones are. */
data class BudgetAccess(
    val listed: Set<String>,
    /** Budgets that name the signed-in person as owner or as someone given access; an admin's list also holds others. */
    val granted: Set<String>,
    /** Budgets more than one person can open. */
    val shared: Set<String>,
    /**
     * Budgets no person owns: Actual leaves the ones made before OpenID with its unnamed password account, and a removed
     * person's have no owner left.
     */
    val unowned: Set<String>,
    /** Everyone in the server's user directory; null when it can't be read. */
    val people: Set<String>?,
)

data class BudgetCatalogItem(
    val budgetId: String,
    val name: String,
    val isEncrypted: Boolean,
)

data class ActualLoginMethodOption(
    val method: String,
    val displayName: String,
    val active: Boolean,
)

data class ActualLoginMethods(
    /** The server's Actual opens budgets with an API key. */
    val apiKeys: Boolean,
    val bootstrapped: Boolean,
    val loginMethod: String?,
    val availableLoginMethods: List<ActualLoginMethodOption>,
)

data class StatementImportItem(
    val date: String,
    val amountMinor: Long,
    val payeeName: String,
    val notes: String?,
    /** The bank's own id for the row, or null when its file has none. */
    val importedId: String?,
    val matchId: String? = null,
    /** The amount as the file wrote it, before any reversal of its signs. */
    val fileAmountMinor: Long = amountMinor,
)

data class StatementLedgerTransaction(
    val id: String,
    val date: String,
    val amountMinor: Long,
    val payeeName: String?,
    val importedPayee: String?,
    val notes: String?,
    val importedId: String?,
    val cleared: Boolean,
    val reconciled: Boolean,
    val bankSynced: Boolean,
    val fileDate: String?,
    val fileAmountMinor: Long?,
    val filePayee: String?,
)

data class StatementImportSummary(
    val added: Int,
    val updated: Int,
    val errorCount: Int,
)

data class StatementImportPreview(
    val existingImportedIds: Set<String>,
    val serverChecked: Boolean = true,
) {
    fun newRowCount(totalRows: Int): Int = (totalRows - existingImportedIds.size).coerceAtLeast(0)
}

/** The error code for a budget whose encryption key this version of Tandem can't read. */
const val BUDGET_KEY_UNSUPPORTED_ERROR = "budget_key_unsupported"

private val errorMessages =
    mapOf(
        DEVICE_COPY_UNREADABLE_ERROR to "Tandem can’t read its copy of this budget. Download it again.",
        "address_unreachable" to "Tandem can’t reach an Actual server at this address. Check the server address.",
        "certificate_untrusted" to "This server’s certificate isn’t one this device trusts. Check its fingerprint before trusting it.",
        "server_unavailable" to "The Actual server isn’t responding right now. Try again shortly.",
        "rate_limited" to "The Actual server is busy. Wait a moment and try again.",
        "sign_in_required" to "Sign in to open your budgets.",
        "sign_in_expired" to "Your sign-in is no longer active. Sign in again.",
        "invalid_credentials" to "That password doesn’t match this Actual server. Check the password.",
        "budget_unavailable" to "This budget isn’t on the Actual server any more.",
        "encrypted_budget" to "Tandem can’t open encrypted budgets yet.",
        BUDGET_KEY_UNSUPPORTED_ERROR to "Tandem can’t read this budget’s encryption key. Update Tandem, then try again.",
        "file_has_reset" to "This budget’s sync history was reset in Actual. Remove it from this device and open it again.",
        "file_has_new_key" to "This budget’s encryption key changed in Actual. Remove it from this device and open it again.",
        "out_of_sync" to "Tandem and Actual couldn’t agree on this budget’s changes. Try syncing again.",
        "clock_drift" to "This device’s clock is too far from the server’s. Check the date and time.",
        "not_supported" to "Use Actual for this until Tandem supports it.",
        "rule_unsupported" to "A rule uses a formula or template that Tandem can’t run yet. Make this change in Actual.",
        INVALID_REQUEST to "Tandem couldn’t use those details. Check the form.",
        "invalid-server-url" to "Enter a server address that starts with https://.",
        "server_timeout" to "The Actual server took too long to answer. Try again.",
        "budget_too_large" to "This budget is too large for Tandem to open.",
        "not_enough_memory" to "This encrypted budget is too large to open on this device.",
        "invalid_budget_archive" to "The downloaded budget is damaged. Try again.",
        "storage_failed" to "Tandem couldn’t save the budget on this device. Free up some space and try again.",
        "invalid_sync_reply" to "The Actual server sent more than Tandem can read. Try again later.",
    )

class TandemApiException(
    val errorCode: String,
    val httpStatus: Int? = null,
    cause: Throwable? = null,
    safeMessageOverride: String? = null,
) : Exception(
        safeMessageOverride ?: errorMessages[errorCode] ?: "Tandem couldn’t reach Actual. Check your connection and try again.",
        cause,
    )

class TandemApiProtocolException(
    message: String,
) : IllegalStateException(message)
