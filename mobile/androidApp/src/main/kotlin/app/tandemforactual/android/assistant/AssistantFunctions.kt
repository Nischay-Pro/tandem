package app.tandemforactual.android.assistant

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import app.tandemforactual.android.tasker.AutomationCalls
import app.tandemforactual.ui.core.automation.AutomatedTransaction
import app.tandemforactual.ui.core.automation.AutomationReadInput
import app.tandemforactual.ui.core.automation.accountBalance
import app.tandemforactual.ui.core.automation.automationAverage
import app.tandemforactual.ui.core.automation.automationOverBudget
import app.tandemforactual.ui.core.automation.automationPeriodSpending
import app.tandemforactual.ui.core.automation.automationTopCategories
import app.tandemforactual.ui.core.automation.hidesNames

/** What assistants such as Gemini can do in Tandem on Android 16 and later, under the same Settings › Automation rules as Tasker. */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
@AppFunctionServiceEntryPoint(serviceName = "TandemAppFunctionService", appFunctionXmlFileName = "tandem_app_functions")
abstract class AssistantFunctions : AppFunctionService() {
    /**
     * Logs a transaction in the budget open in Tandem. It syncs to Actual Budget, Actual's rules run on it, and a
     * notification offers Undo. Works only after the user allows automation apps to add transactions in Tandem.
     *
     * @param transaction The amount, account and optional details of the transaction.
     * @return The new transaction, or the earlier one when its external ID was already used.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun logTransaction(transaction: AssistantTransaction): AssistantLoggedTransaction =
        assistantCall(this) {
            val added = AutomationCalls.add(this, transaction.toAutomation(this), ASSISTANT_SOURCE)
            val summary = if (added.repeated) "" else added.summaryFor(this)
            AssistantLoggedTransaction(added.transactionId, summary, added.repeated)
        }

    /**
     * Moves money from one account to another in the budget open in Tandem. Actual adds the matching transaction in
     * the other account. Works only after the user allows automation apps to add transactions in Tandem.
     *
     * @param transfer The amount and the two accounts, plus optional details.
     * @return The new transfer, or the earlier one when its external ID was already used.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun transferMoney(transfer: AssistantTransfer): AssistantLoggedTransaction =
        assistantCall(this) {
            val added = AutomationCalls.add(this, transfer.toAutomation(), ASSISTANT_SOURCE)
            val summary = if (added.repeated) "" else added.summaryFor(this)
            AssistantLoggedTransaction(added.transactionId, summary, added.repeated)
        }

    /**
     * Reads how much is left to spend in a category this month, from this device's copy of the budget open in Tandem.
     * Works only after the user allows automation apps to read balances, and never while Tandem's app lock or Hide
     * budget amounts is on.
     *
     * @param category The category's name, such as Groceries.
     * @param month The month as year-month, such as 2026-11. Leave it out for this month.
     * @return What is left, budgeted and spent in that category.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun leftToSpend(
        category: String,
        month: String? = null,
    ): AssistantLeftToSpend =
        assistantCall(this) {
            val numbers = AutomationCalls.read(this, AutomationReadInput(category = category, month = month))
            val left = numbers.leftToSpend(category.trim())
            AssistantLeftToSpend(
                amount = numbers.text(numbers.leftToSpendMinor),
                budgeted = numbers.text(numbers.budgetedMinor),
                spent = numbers.text(numbers.spentMinor),
                overspent = left.overspent,
                sentence = left.sentence,
            )
        }

    /**
     * Reads an account's balance from this device's copy of the budget open in Tandem, including changes not yet synced.
     * Works only after the user allows automation apps to read balances, and never while Tandem's app lock or Hide
     * budget amounts is on.
     *
     * @param account The account's name, such as Checking.
     * @return The balance and a sentence to say or show.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun accountBalance(account: String): AssistantAccountBalance =
        assistantCall(this) {
            val balance = AutomationCalls.read(this, AutomationReadInput(account = account)).accountBalance(account.trim())
            AssistantAccountBalance(balance = balance.value, sentence = balance.sentence)
        }

    /**
     * Reads what was spent and budgeted over a month, a year or recent months, in one category or across the budget,
     * from this device's copy of the budget open in Tandem. Works only after the user allows automation apps to read
     * balances, and never while Tandem's app lock or Hide budget amounts is on.
     *
     * @param category The category's name, such as Travel. Leave it out for the whole budget.
     * @param period "this" (this month), "last" (last month), a month as year-month such as 2026-11, "last-N" for the
     *   last N months including this one such as last-3, "year" (this year so far), "last-year", or a year such as 2025.
     *   Leave it out for this month.
     * @return What was spent and budgeted, with a short text and a sentence to say.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun spendingSummary(
        category: String? = null,
        period: String? = null,
    ): AssistantSpendingSummary =
        assistantCall(this) {
            val spending =
                AutomationCalls.read(
                    this,
                ) { database, budgetId, today, plan -> automationPeriodSpending(database, budgetId, category, period, today, plan) }
            AssistantSpendingSummary(
                spent = spending.text(spending.total.spentMinor),
                budgeted = spending.text(spending.total.budgetedMinor),
                months = spending.total.months,
                text = spending.answer.text,
                sentence = spending.answer.sentence,
            )
        }

    /**
     * Compares one month's spending with the average of the months before it, in one category or across the budget,
     * from this device's copy of the budget open in Tandem. Works only after the user allows automation apps to read
     * balances, and never while Tandem's app lock or Hide budget amounts is on.
     *
     * @param category The category's name, such as Dining. Leave it out for the whole budget.
     * @param month "this", "last" or a month as year-month such as 2026-11. Leave it out for this month.
     * @param months How many earlier months the average covers, from 1 to 24, such as 3 or 6. Leave it out for 3.
     * @return The month's spending, the average and the difference, with a short text and a sentence to say.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun compareWithAverage(
        category: String? = null,
        month: String? = null,
        months: Int? = null,
    ): AssistantAverageComparison =
        assistantCall(this) {
            val average =
                AutomationCalls.read(this) { database, budgetId, today, plan ->
                    automationAverage(database, budgetId, category, month, months, today, plan)
                }
            AssistantAverageComparison(
                spent = average.text(average.comparison.spentMinor),
                average = average.text(average.comparison.averageMinor),
                difference = average.text(average.comparison.differenceMinor),
                months = average.comparison.months,
                text = average.answer.text,
                sentence = average.answer.sentence,
            )
        }

    /**
     * Lists the categories where the most money went over a month, a year or recent months, biggest first, from this
     * device's copy of the budget open in Tandem. Works only after the user allows automation apps to read balances,
     * and never while Tandem's app lock or Hide budget amounts is on.
     *
     * @param period The same periods as spendingSummary, such as "last" or "year". Leave it out for this month.
     * @param limit How many categories to list, from 1 to 10. Leave it out for 3.
     * @return The categories with what was spent in each, with a short text and a sentence to say.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun topCategories(
        period: String? = null,
        limit: Int? = null,
    ): AssistantTopCategories =
        assistantCall(this) {
            val top =
                AutomationCalls.read(
                    this,
                ) { database, budgetId, today, plan -> automationTopCategories(database, budgetId, period, limit, today, plan) }
            AssistantTopCategories(
                categories = top.categories.map { AssistantCategorySpending(it.name, top.text(it.spentMinor)) },
                text = top.answer.text,
                sentence = top.answer.sentence,
            )
        }

    /**
     * Lists the categories that are or went over budget over a month, a year or recent months, from this device's copy
     * of the budget open in Tandem. Works only after the user allows automation apps to read balances, and never while
     * Tandem's app lock or Hide budget amounts is on.
     *
     * @param period The same periods as spendingSummary, such as "last-3". Leave it out for this month.
     * @return The categories and in how many months each ended over budget, with a short text and a sentence to say.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun overBudgetCategories(period: String? = null): AssistantOverBudget =
        assistantCall(this) {
            val over =
                AutomationCalls.read(
                    this,
                ) { database, budgetId, today, plan -> automationOverBudget(database, budgetId, period, today, plan) }
            AssistantOverBudget(
                categories = over.categories.map { AssistantOverBudgetCategory(it.name, it.months) },
                text = over.answer.text,
                sentence = over.answer.sentence,
            )
        }
}

internal const val ASSISTANT_SOURCE = "Assistant"

private suspend fun AutomatedTransaction.summaryFor(context: Context): String =
    notificationSummary(AutomationCalls.hidesAmounts(context), AutomationCalls.preferences(context).hidesNames())
