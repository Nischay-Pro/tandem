package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.cleanMerchantText
import app.tandemforactual.data.store.learnPayeeBoilerplate
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.format.TransactionDateValidationStatus
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.validateTransactionDate
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_account_closed
import app.tandemforactual.ui.generated.resources.automation_account_missing
import app.tandemforactual.ui.generated.resources.automation_account_unknown
import app.tandemforactual.ui.generated.resources.automation_cleared_value
import app.tandemforactual.ui.generated.resources.automation_date_format
import app.tandemforactual.ui.generated.resources.automation_date_too_far
import app.tandemforactual.ui.generated.resources.automation_transfer_payee
import app.tandemforactual.ui.generated.resources.automation_transfer_same
import app.tandemforactual.ui.generated.resources.automation_transfer_unknown

internal fun automationAccount(
    accounts: List<BudgetRecordEntity>,
    text: String?,
): BudgetRecordEntity {
    val name = text ?: throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_account_missing))
    val account =
        accounts.matching(name)
            ?: throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_account_unknown, named(name)))
    return openAccount(account, name)
}

private fun openAccount(
    account: BudgetRecordEntity,
    name: String,
): BudgetRecordEntity {
    if (account.recordBody()?.booleanValue(CLOSED_FIELD) == true) {
        val shown = named(account.recordName() ?: name)
        throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_account_closed, shown))
    }
    return account
}

/** Which payee automation text means, the name for a new one, and the text as it came when that was cleaned up. */
internal data class AutomationPayeeChoice(
    val payee: BudgetRecordEntity?,
    val newName: String?,
    val importedText: String?,
)

/**
 * An exact payee first; otherwise the text with a card processor's tag and bank detail taken off, matched again or
 * used as the new payee's name. The original text stays as the imported payee so rules still see it.
 */
internal fun automationPayeeChoice(
    payees: List<BudgetRecordEntity>,
    text: String,
): AutomationPayeeChoice = automationPayee(payees, text)?.let { AutomationPayeeChoice(it, null, null) } ?: cleanedPayeeChoice(payees, text)

private fun cleanedPayeeChoice(
    payees: List<BudgetRecordEntity>,
    text: String,
): AutomationPayeeChoice {
    val cleaned = cleanMerchantText(text, learnPayeeBoilerplate(payees.mapNotNull { it.recordName() }))
    if (cleaned == text) return AutomationPayeeChoice(null, text, null)
    val matched = automationPayee(payees, cleaned)
    return AutomationPayeeChoice(matched, cleaned.takeIf { matched == null }, text)
}

/** The payee that moves money into [destination]; Actual adds the matching transaction there. */
internal fun transferPayee(
    payees: List<BudgetRecordEntity>,
    account: BudgetRecordEntity,
    destination: BudgetRecordEntity,
): BudgetRecordEntity {
    if (destination.recordId == account.recordId) {
        throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_transfer_same))
    }
    return payees.firstOrNull { !it.localDeleted && it.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN) == destination.recordId }
        ?: throw AutomationException(
            AutomationErrorCode.ACCOUNT,
            uiText(Res.string.automation_transfer_unknown, named(destination.recordName() ?: destination.recordId)),
        )
}

/** An existing payee by id or name, or null to create one with that name; transfer payees are refused. */
internal fun automationPayee(
    payees: List<BudgetRecordEntity>,
    text: String,
): BudgetRecordEntity? {
    val payee = payees.matching(text) ?: return null
    if (!payee.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN).isNullOrBlank()) {
        throw AutomationException(AutomationErrorCode.PAYEE, uiText(Res.string.automation_transfer_payee))
    }
    return payee
}

internal fun automationDate(
    text: String?,
    todayIso: String,
): String {
    val value = automationInput(text) ?: return todayIso
    val validation = validateTransactionDate(value, todayIso, confirmedFutureDate = null)
    return when (validation.status) {
        TransactionDateValidationStatus.VALID -> {
            checkNotNull(validation.date)
        }

        TransactionDateValidationStatus.CONFIRMATION_REQUIRED -> {
            throw AutomationException(AutomationErrorCode.DATE, uiText(Res.string.automation_date_too_far))
        }

        else -> {
            throw AutomationException(AutomationErrorCode.DATE, uiText(Res.string.automation_date_format, todayIso))
        }
    }
}

internal fun automationCleared(text: String?): Boolean =
    when (automationInput(text)?.lowercase()) {
        null, "false", "no", "0", "off" -> false
        "true", "yes", "1", "on" -> true
        else -> throw AutomationException(AutomationErrorCode.CLEARED, uiText(Res.string.automation_cleared_value))
    }

/** The record with this id, or else the first with this name, ignoring case. */
internal fun List<BudgetRecordEntity>.matching(text: String): BudgetRecordEntity? =
    firstOrNull { it.recordId == text } ?: firstOrNull { it.recordName()?.trim().equals(text, ignoreCase = true) }
