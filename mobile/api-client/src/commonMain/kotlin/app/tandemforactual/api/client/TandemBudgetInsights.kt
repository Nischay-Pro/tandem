package app.tandemforactual.api.client

import app.tandemforactual.data.actual.DiscoveredSchedule
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.data.actual.OwnEdit
import app.tandemforactual.data.actual.RuleFinding
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.TaggedPayment
import kotlinx.serialization.json.JsonObject

suspend fun TandemApiClient.budgetChangeHistory(
    budgetId: String,
    encryptionPassword: String?,
    limit: Int = 60,
): BudgetChangeHistory =
    call {
        val budget = budget(budgetId, encryptionPassword)
        BudgetChangeHistory(budget.deviceNode, budget.changeHistory(limit))
    }

/** Each account's transactions, keyed by account id, for sorting contributions from growth and withdrawals. */
suspend fun TandemApiClient.budgetAccountMovements(
    budgetId: String,
    accountIds: List<String>,
    encryptionPassword: String?,
): Map<String, List<AccountMovement>> =
    call {
        val budget = budget(budgetId, encryptionPassword)
        accountIds.associateWith { budget.accountMovements(it) }
    }

/** The date of each account's first transaction, its starting balance included; accounts without any are left out. */
suspend fun TandemApiClient.budgetAccountStartDates(
    budgetId: String,
    accountIds: List<String>,
    encryptionPassword: String?,
): Map<String, String> =
    call {
        val budget = budget(budgetId, encryptionPassword)
        accountIds.mapNotNull { id -> budget.accountStartDate(id)?.let { id to it } }.toMap()
    }

/** Money-in transactions since [fromDate] tagged `#`[tag] in their notes, newest first. */
suspend fun TandemApiClient.budgetTaggedPayments(
    budgetId: String,
    tag: String,
    fromDate: String,
    encryptionPassword: String?,
): List<TaggedPayment> = call { budget(budgetId, encryptionPassword).taggedPayments(tag, fromDate) }

suspend fun TandemApiClient.exportBudgetTransactions(
    budgetId: String,
    from: String,
    to: String,
    encryptionPassword: String?,
): String = call { budget(budgetId, encryptionPassword).exportCsv(from, to) }

/** Recurring payments with no schedule yet, offered as new schedules. */
suspend fun TandemApiClient.discoverBudgetSchedules(
    budgetId: String,
    encryptionPassword: String?,
): List<DiscoveredSchedule> = call { budget(budgetId, encryptionPassword).discoverSchedules(today()) }

suspend fun TandemApiClient.previewBudgetRule(
    budgetId: String,
    rule: JsonObject,
    encryptionPassword: String?,
    limit: Int,
): List<HealthRow> = call { budget(budgetId, encryptionPassword).previewRule(rule, limit) }

suspend fun TandemApiClient.budgetDataHealth(
    budgetId: String,
    encryptionPassword: String?,
): List<HealthIssue> = call { budget(budgetId, encryptionPassword).dataHealth(today()) }

/** Rule checks run against the copy already synced by [budgetDataHealth]. */
suspend fun TandemApiClient.budgetRuleDiagnostics(
    budgetId: String,
    encryptionPassword: String?,
): List<RuleFinding> = call { budget(budgetId, encryptionPassword).ruleDiagnostics() }

suspend fun TandemApiClient.undoBudgetChange(
    budgetId: String,
    changeId: String,
    encryptionPassword: String?,
    waiting: suspend () -> Set<String>? = { emptySet() },
    own: suspend (List<String>) -> List<OwnEdit> = { emptyList() },
): UndoResult = call { budget(budgetId, encryptionPassword).undoChange(changeId, waiting, own) }

/** The transaction each of [tandemIds], from an earlier version of Tandem, was added as; those not in the budget are left out. */
suspend fun TandemApiClient.addedTransactionIds(
    budgetId: String,
    tandemIds: Set<String>,
): Map<String, String> = call { budget(budgetId).transactionIds(tandemIds) }
