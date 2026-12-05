package app.tandemforactual.android.assistant

import android.content.Context
import androidx.appfunctions.AppFunctionSerializable
import app.tandemforactual.android.R
import app.tandemforactual.ui.core.automation.AutomationAmountFormat
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import app.tandemforactual.ui.core.automation.AutomationTransactionInput

/**
 * A transaction to log.
 *
 * @property amount The amount as a decimal number with a dot, such as -12.40. Start it with - for money spent or + for
 *   money received, or leave out the sign and set direction.
 * @property direction "out" for money spent or "in" for money received, when the amount has no sign.
 * @property account The account's name, such as Checking. It must already exist in the budget.
 * @property payee Who was paid or who paid, such as Corner Café. A new name becomes a new payee.
 * @property category The category's name, such as Groceries. An unknown name leaves the transaction uncategorized.
 * @property date The date as year-month-day, such as 2026-11-27. Leave it out for today.
 * @property notes Notes to keep with the transaction.
 * @property cleared Whether the transaction has already cleared the bank.
 * @property externalId An ID from the source, such as a notification's ID. Logging the same ID again within 30 days
 *   adds nothing.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantTransaction(
    val amount: String,
    val direction: String? = null,
    val account: String,
    val payee: String? = null,
    val category: String? = null,
    val date: String? = null,
    val notes: String? = null,
    val cleared: Boolean = false,
    val externalId: String? = null,
) {
    internal fun toAutomation(context: Context) =
        AutomationTransactionInput(
            amount = signedAmount(context),
            payee = payee,
            category = category,
            account = account,
            date = date,
            notes = notes,
            cleared = cleared.toString(),
            externalId = externalId,
            amountFormat = AutomationAmountFormat.PLAIN,
        )

    private fun signedAmount(context: Context): String {
        val text = amount.trim()
        val sign =
            when (direction?.trim()?.lowercase()) {
                null, "" -> return text
                "out" -> "-"
                "in" -> "+"
                else -> throw AutomationException(AutomationErrorCode.AMOUNT, context.getString(R.string.assistant_direction_invalid))
            }
        val signed = text.firstOrNull()?.takeIf { it in "+-−" }?.let { if (it == '+') "+" else "-" }
        if (signed != null && signed != sign) {
            throw AutomationException(AutomationErrorCode.AMOUNT, context.getString(R.string.assistant_direction_conflict))
        }
        return if (signed == null) sign + text else text
    }
}

/**
 * Money moved between two accounts.
 *
 * @property amount The amount to move as a decimal number with a dot, such as 250.00.
 * @property fromAccount The account the money leaves, such as Checking.
 * @property toAccount The account the money goes to, such as Savings.
 * @property date The date as year-month-day, such as 2026-11-27. Leave it out for today.
 * @property notes Notes to keep with the transfer.
 * @property externalId An ID from the source. Moving money with the same ID again within 30 days adds nothing.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantTransfer(
    val amount: String,
    val fromAccount: String,
    val toAccount: String,
    val date: String? = null,
    val notes: String? = null,
    val externalId: String? = null,
) {
    internal fun toAutomation() =
        AutomationTransactionInput(
            amount = amount.trim().trimStart('+', '-', '−'),
            account = fromAccount,
            date = date,
            notes = notes,
            externalId = externalId,
            amountFormat = AutomationAmountFormat.PLAIN,
            transferTo = toAccount,
        )
}

/**
 * A logged transaction.
 *
 * @property transactionId The transaction's ID in Tandem.
 * @property summary What was added, such as "Added −€12.40 · Corner Café · Groceries"; empty when nothing new was added.
 * @property repeated Whether the external ID was already used, so nothing new was added.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantLoggedTransaction(
    val transactionId: String,
    val summary: String,
    val repeated: Boolean,
)

/**
 * A category's numbers for one month, as decimal numbers with a dot in the budget's currency.
 *
 * @property amount What is left to spend; negative when the category is over budget.
 * @property budgeted What was budgeted.
 * @property spent What was spent; refunds make it smaller.
 * @property overspent Whether the category is over budget.
 * @property sentence The numbers as a sentence to say or show, such as "€42.10 left for Groceries."
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantLeftToSpend(
    val amount: String,
    val budgeted: String,
    val spent: String,
    val overspent: Boolean,
    val sentence: String,
)

/**
 * An account's balance.
 *
 * @property balance The balance as a decimal number with a dot in the budget's currency; negative when the account owes.
 * @property sentence The balance as a sentence to say or show, such as "Checking has $1,240.00."
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantAccountBalance(
    val balance: String,
    val sentence: String,
)

/**
 * Spending over a period, as decimal numbers with a dot in the budget's currency.
 *
 * @property spent What was spent; refunds make it smaller.
 * @property budgeted What was budgeted.
 * @property months How many months of the period this device has.
 * @property text A short summary to show, such as "Travel: $1,240.00 spent · $1,500.00 budgeted".
 * @property sentence The answer as a sentence to say, such as "You spent $1,240.00 on Travel this year."
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantSpendingSummary(
    val spent: String,
    val budgeted: String,
    val months: Int,
    val text: String,
    val sentence: String,
)

/**
 * One month's spending against the average of the months before it, as decimal numbers with a dot.
 *
 * @property spent What was spent in the month.
 * @property average The average of the earlier months this device has.
 * @property difference How much more was spent than the average; negative when less.
 * @property months How many earlier months the average covers.
 * @property text A short summary to show, such as "Dining: $320.00 · average $250.00".
 * @property sentence The answer as a sentence to say.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantAverageComparison(
    val spent: String,
    val average: String,
    val difference: String,
    val months: Int,
    val text: String,
    val sentence: String,
)

/**
 * A category and what was spent in it.
 *
 * @property name The category's name.
 * @property spent What was spent, as a decimal number with a dot.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantCategorySpending(
    val name: String,
    val spent: String,
)

/**
 * The categories where the most money went, biggest first.
 *
 * @property categories The categories with what was spent in each.
 * @property text A short summary to show.
 * @property sentence The answer as a sentence to say.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantTopCategories(
    val categories: List<AssistantCategorySpending>,
    val text: String,
    val sentence: String,
)

/**
 * A category that ended one or more months over budget.
 *
 * @property name The category's name.
 * @property months In how many months of the period it ended over budget.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantOverBudgetCategory(
    val name: String,
    val months: Int,
)

/**
 * The categories that are or went over budget.
 *
 * @property categories The categories, the ones over budget most often first.
 * @property text A short summary to show.
 * @property sentence The answer as a sentence to say.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantOverBudget(
    val categories: List<AssistantOverBudgetCategory>,
    val text: String,
    val sentence: String,
)
