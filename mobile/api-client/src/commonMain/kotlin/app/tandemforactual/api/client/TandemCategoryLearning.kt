package app.tandemforactual.api.client

import app.tandemforactual.data.actual.CategoryLearningSwitches
import app.tandemforactual.data.actual.setLearnCategories
import app.tandemforactual.data.actual.setPayeeLearnsCategories

/** Whether Actual learns each payee's category from the entries saved, the budget-wide switch. */
suspend fun TandemApiClient.budgetLearnsCategories(
    budgetId: String,
    encryptionPassword: String?,
): Boolean = call { budget(budgetId, encryptionPassword).learnsCategories() }

suspend fun TandemApiClient.setBudgetLearnsCategories(
    budgetId: String,
    on: Boolean,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.setLearnCategories(on) }

/** Whether learning is on for one payee. */
suspend fun TandemApiClient.payeeLearnsCategories(
    budgetId: String,
    payeeId: String,
    encryptionPassword: String?,
): Boolean = call { budget(budgetId, encryptionPassword).payeeLearns(payeeId) }

suspend fun TandemApiClient.setPayeeLearnsCategories(
    budgetId: String,
    payeeId: String,
    on: Boolean,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.setPayeeLearnsCategories(payeeId, on) }

internal suspend fun ActualDirectBudget.learnsCategories(): Boolean = locked { CategoryLearningSwitches(writer).enabled() }

internal suspend fun ActualDirectBudget.payeeLearns(payeeId: String): Boolean =
    locked { CategoryLearningSwitches(writer).payeeLearns(payeeId) }
