package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualCardPayments
import app.tandemforactual.data.actual.ActualDataHealth
import app.tandemforactual.data.actual.ActualImport
import app.tandemforactual.data.actual.ActualRuleEngine
import app.tandemforactual.data.actual.CardPaymentMatches
import app.tandemforactual.data.actual.DiscoveredSchedule
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.data.actual.LedgerTransaction
import app.tandemforactual.data.actual.copiedBudgets as plannedCopy
import app.tandemforactual.data.actual.discoverSchedules as findSchedules
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.TaggedPayment
import kotlinx.serialization.json.JsonObject

suspend fun ActualDirectBudget.transactionRecord(id: String) = locked { reader.transactionRecord(id) }

/** Which of these statement ids the account already holds, so an import can say how many rows are new. */
suspend fun ActualDirectBudget.importedIds(
    accountId: String,
    ids: List<String>,
): Set<String> =
    locked {
        ids.chunked(QUERY_CHUNK).flatMapTo(HashSet()) { chunk ->
            db
                .query(
                    "SELECT imported_id FROM v_transactions WHERE account = ? AND imported_id IN (${chunk.joinToString { "?" }})",
                    accountId,
                    *chunk.toTypedArray(),
                ).map { it["imported_id"] as String }
        }
    }

suspend fun ActualDirectBudget.ledger(
    accountId: String,
    from: String,
    to: String,
): List<LedgerTransaction> = locked { ActualImport(writer).ledger(accountId, from, to) }

/** The amounts Copy last month would write into [month], read with the same rules the copy applies. */
suspend fun ActualDirectBudget.copiedBudgets(
    today: String,
    month: String,
): Map<String, Long> = locked { ActualBudgetEdits(writer, { today }, release = { server.knownRelease }).plannedCopy(month) }

suspend fun ActualDirectBudget.cardPaymentMatches(
    cardId: String,
    fundingId: String,
    amount: Long,
    date: String,
): CardPaymentMatches = locked { ActualCardPayments(writer).matches(cardId, fundingId, amount, date) }

suspend fun ActualDirectBudget.exportCsv(
    from: String,
    to: String,
): String = locked { reader.exportCsv(from, to) }

suspend fun ActualDirectBudget.accountMovements(accountId: String): List<AccountMovement> = locked { reader.accountMovements(accountId) }

suspend fun ActualDirectBudget.accountStartDate(accountId: String): String? = locked { reader.accountStartDate(accountId) }

suspend fun ActualDirectBudget.taggedPayments(
    tag: String,
    fromDate: String,
): List<TaggedPayment> = locked { reader.taggedPayments(tag, fromDate) }

suspend fun ActualDirectBudget.discoverSchedules(today: String): List<DiscoveredSchedule> = locked { findSchedules(db, today) }

suspend fun ActualDirectBudget.previewRule(rule: JsonObject): List<HealthRow> =
    locked { ActualDataHealth(db).rows(ActualRuleEngine(db) { error("A preview never creates payees") }.preview(rule)) }

private const val QUERY_CHUNK = 500
