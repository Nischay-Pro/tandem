package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.budgetCardPaymentMatches
import app.tandemforactual.api.client.budgetFileImportFlip
import app.tandemforactual.api.client.budgetSignCheck
import app.tandemforactual.api.client.budgetSignChecks
import app.tandemforactual.api.client.dismissBudgetSignCheck
import app.tandemforactual.api.client.flipBudgetImportedSigns
import app.tandemforactual.api.client.payBudgetCard
import app.tandemforactual.api.client.setBudgetFileImportFlip
import app.tandemforactual.api.client.withExclusiveSession
import app.tandemforactual.data.actual.CardPayment
import app.tandemforactual.data.actual.CardPaymentMatches
import app.tandemforactual.data.actual.SignCheckFinding
import app.tandemforactual.data.actual.SignFlipResult
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.planning.saveBankSyncSignFlip
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_card_payment_failed
import app.tandemforactual.ui.generated.resources.session_sign_flip_failed
import kotlinx.coroutines.withContext

/** What already holds this card payment, read from the device's copy; null when it can't be read. */
internal suspend fun BudgetEdits.cardPaymentMatches(
    budgetId: String,
    cardId: String,
    fundingId: String,
    amountMinor: Long,
    date: String,
    encryptionPassword: String?,
): CardPaymentMatches? =
    expectedResult {
        host.apiClient.withExclusiveSession {
            host.apiClient.budgetCardPaymentMatches(budgetId, cardId, fundingId, amountMinor, date, encryptionPassword)
        }
    }.getOrNull()

internal suspend fun BudgetEdits.payCard(
    budgetId: String,
    payment: CardPayment,
    encryptionPassword: String?,
): Boolean =
    host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_card_payment_failed)) {
        host.apiClient.payBudgetCard(budgetId, payment, encryptionPassword)
    }

/** The account's recent imports when their signs look reversed; null when they look right or can't be read. */
internal suspend fun BudgetEdits.signCheck(
    budgetId: String,
    accountId: String,
    isCard: Boolean,
    encryptionPassword: String?,
): SignCheckFinding? =
    expectedResult {
        host.apiClient.withExclusiveSession { host.apiClient.budgetSignCheck(budgetId, accountId, isCard, encryptionPassword) }
    }.onSuccess { signFlags.put(budgetId, accountId, it) }.getOrNull()

/** Checks every account in [accounts], keyed by id with whether it's a card, for the list's markers and the sync line. */
internal suspend fun BudgetEdits.refreshSignFlags(
    budgetId: String,
    accounts: Map<String, Boolean>,
    encryptionPassword: String?,
) {
    expectedResult {
        host.apiClient.withExclusiveSession { host.apiClient.budgetSignChecks(budgetId, accounts, encryptionPassword) }
    }.onSuccess { signFlags.update(budgetId, it) }
}

internal suspend fun BudgetEdits.dismissSignCheck(
    budgetId: String,
    finding: SignCheckFinding,
    encryptionPassword: String?,
): Boolean {
    signFlags.put(budgetId, finding.accountId, null)
    return expectedResult {
        host.sendForBudget(budgetId) {
            host.apiClient.dismissBudgetSignCheck(budgetId, finding.accountId, finding.newestDate, encryptionPassword)
        }
    }.isSuccess
}

/**
 * Reverses the signs of the finding's imports; [autoFlip] also sets whether the account's future imports are reversed:
 * Actual's own setting for files, and Tandem's planning record for bank sync.
 */
internal suspend fun BudgetEdits.flipImportedSigns(
    budgetId: String,
    finding: SignCheckFinding,
    autoFlip: Boolean?,
    encryptionPassword: String?,
): Boolean {
    var result: SignFlipResult? = null
    val planningDatabase = host.planning.pinned(budgetId)
    val done =
        host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_sign_flip_failed)) {
            result =
                host.apiClient.flipBudgetImportedSigns(budgetId, finding.accountId, finding.transactionIds, autoFlip, encryptionPassword)
        }
    if (!done) return false
    signFlags.put(budgetId, finding.accountId, null)
    if (autoFlip != null && result?.fromBankSync == true) {
        withContext(planningDatabase) { host.planning.saveBankSyncSignFlip(budgetId, finding.accountId, autoFlip) }
    }
    return true
}

/** Actual's per-account setting that reverses [fileType] imports; false when it can't be read. */
internal suspend fun BudgetEdits.fileImportFlip(
    budgetId: String,
    accountId: String,
    fileType: String,
    encryptionPassword: String?,
): Boolean =
    expectedResult {
        host.apiClient.withExclusiveSession { host.apiClient.budgetFileImportFlip(budgetId, accountId, fileType, encryptionPassword) }
    }.getOrDefault(false)

/** Saves the setting for the next import, as Actual does when a file is imported; read-only mode leaves it unchanged. */
internal suspend fun BudgetEdits.saveFileImportFlip(
    budgetId: String,
    accountId: String,
    fileType: String,
    flip: Boolean,
    encryptionPassword: String?,
) {
    expectedResult {
        host.sendForBudget(budgetId) {
            host.apiClient.setBudgetFileImportFlip(budgetId, accountId, fileType, flip, encryptionPassword)
        }
    }
    host.readUnsentInCopy(budgetId)
}
