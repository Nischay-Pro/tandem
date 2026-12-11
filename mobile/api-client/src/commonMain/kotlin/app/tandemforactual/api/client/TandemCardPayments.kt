package app.tandemforactual.api.client

import app.tandemforactual.data.actual.CardPayment
import app.tandemforactual.data.actual.CardPaymentMatches
import app.tandemforactual.data.actual.CardPaymentResult
import app.tandemforactual.data.actual.SignCheckFinding
import app.tandemforactual.data.actual.SignFlipResult
import app.tandemforactual.data.actual.flipImportedSigns
import app.tandemforactual.data.actual.payCard
import app.tandemforactual.data.actual.setFileImportFlip

/** Transactions near [date] that already hold a payment of [amountMinor] from [fundingId] to the card [cardId]. */
suspend fun TandemApiClient.budgetCardPaymentMatches(
    budgetId: String,
    cardId: String,
    fundingId: String,
    amountMinor: Long,
    date: String,
    encryptionPassword: String?,
): CardPaymentMatches = call { budget(budgetId, encryptionPassword).cardPaymentMatches(cardId, fundingId, amountMinor, date) }

suspend fun TandemApiClient.payBudgetCard(
    budgetId: String,
    payment: CardPayment,
    encryptionPassword: String?,
): CardPaymentResult = edit(budgetId, encryptionPassword) { it.payCard(payment) }

/** The account's recent imports when their signs look reversed, or null. */
suspend fun TandemApiClient.budgetSignCheck(
    budgetId: String,
    accountId: String,
    isCard: Boolean,
    encryptionPassword: String?,
): SignCheckFinding? = call { budget(budgetId, encryptionPassword).signCheck(accountId, isCard, today()) }

/** The accounts whose recent imports look reversed, from [accounts] keyed by id with whether each is a card. */
suspend fun TandemApiClient.budgetSignChecks(
    budgetId: String,
    accounts: Map<String, Boolean>,
    encryptionPassword: String?,
): List<SignCheckFinding> = call { budget(budgetId, encryptionPassword).signChecks(accounts, today()) }

/** Stops flagging the account's imports up to [through]; this stays on the device. */
suspend fun TandemApiClient.dismissBudgetSignCheck(
    budgetId: String,
    accountId: String,
    through: String,
    encryptionPassword: String?,
) = call { budget(budgetId, encryptionPassword).dismissSignCheck(accountId, through, today()) }

/** Reverses the signs of [transactionIds]; [autoFlip] also saves whether the account's future imports are reversed. */
suspend fun TandemApiClient.flipBudgetImportedSigns(
    budgetId: String,
    accountId: String,
    transactionIds: List<String>,
    autoFlip: Boolean?,
    encryptionPassword: String?,
): SignFlipResult = edit(budgetId, encryptionPassword) { it.flipImportedSigns(accountId, transactionIds, autoFlip) }

/** Actual's `flip-amount` setting for the account's [fileType] (`csv` or `qif`) imports. */
suspend fun TandemApiClient.budgetFileImportFlip(
    budgetId: String,
    accountId: String,
    fileType: String,
    encryptionPassword: String?,
): Boolean = call { budget(budgetId, encryptionPassword).fileImportFlip(accountId, fileType, today()) }

suspend fun TandemApiClient.setBudgetFileImportFlip(
    budgetId: String,
    accountId: String,
    fileType: String,
    flip: Boolean,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.setFileImportFlip(accountId, fileType, flip) }
