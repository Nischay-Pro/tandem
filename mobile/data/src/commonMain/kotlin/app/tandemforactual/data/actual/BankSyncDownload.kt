package app.tandemforactual.data.actual

import app.tandemforactual.data.regions.global.bank.BankProviders
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

internal fun backfillPref(accountId: String) = "sync-history-backfill-pending-$accountId"

/** `processBankSyncDownload`: one provider download applied to its account. */
internal class BankSyncDownload(
    private val writer: ActualWriter,
    private val account: LinkedAccount,
    download: JsonObject,
    private val flips: Boolean,
    private val today: () -> String,
) {
    private val db = writer.db
    private val transactions =
        download["transactions"]
            ?.let {
                (it as? JsonArray) ?: it.jsonObject["all"]?.jsonArray
            }.orEmpty()
            .map { it.jsonObject }
    private val current = (download["startingBalance"] as? JsonPrimitive)?.longOrNull
    private val backfilling = db.booleanPref(backfillPref(account.id), false)

    fun apply(): ImportResult {
        val initial = !hasTransactions()
        val rows = BankSyncRows(db, account.id, flips).normalize(transactions)
        return if (initial) firstDownload(rows) else laterDownload(rows)
    }

    private fun reconcile(
        rows: List<ImportRow>,
        tagNewForReview: Boolean,
    ): ImportResult =
        ActualImport(writer).reconcile(
            account.id,
            rows,
            titleCasePayees = false,
            reimportDeleted = db.booleanPref("sync-reimport-deleted-${account.id}", true),
            strictIdChecking = false,
            updateDates = db.booleanPref("sync-update-dates-${account.id}", false),
            bankSync = true,
            tagNewForReview = tagNewForReview,
        )

    private fun firstDownload(rows: List<ImportRow>): ImportResult {
        val balance = startingBalance()
        val date = transactions.lastOrNull()?.let { (it["date"] as? JsonPrimitive)?.contentOrNull } ?: today()
        val payee = startingBalancePayee()
        val offBudget =
            (db.first("SELECT offbudget FROM accounts WHERE id = ?", account.id)?.get("offbudget") as Number?)?.toLong() == 1L
        return writer.batch {
            val startingId =
                ActualTransactions(writer)
                    .batchUpdate(
                        added =
                            listOf(
                                mapOf(
                                    "id" to writer.uuid(),
                                    "account" to account.id,
                                    "amount" to balance,
                                    "category" to if (offBudget) null else payee.second,
                                    "payee" to payee.first,
                                    "date" to date,
                                    "cleared" to true,
                                    "starting_balance_flag" to true,
                                    "sort_order" to writer.nowMillis(),
                                ),
                            ),
                    ).first()
            val result = reconcile(rows, false)
            if (backfilling) writer.update("preferences", backfillPref(account.id), mapOf("value" to "false"))
            writer.update("accounts", account.id, mapOf("last_sync" to writer.nowMillis().toString()))
            result.copy(added = listOf(startingId) + result.added)
        }
    }

    private fun laterDownload(rows: List<ImportRow>): ImportResult {
        val importing = db.booleanPref("sync-import-transactions-${account.id}", true)
        return writer.batch {
            val reviewing = !backfilling && db.booleanPref(ActualBankSync.REVIEW_NEW_PREF, false)
            val result = reconcile(if (importing) rows else emptyList(), reviewing)
            if (backfilling && importing) writer.update("preferences", backfillPref(account.id), mapOf("value" to "false"))
            writer.update(
                "accounts",
                account.id,
                buildMap {
                    if (current != null) put("balance_current", current)
                    put("last_sync", writer.nowMillis().toString())
                },
            )
            result
        }
    }

    private fun hasTransactions() =
        db.first("SELECT 1 AS x FROM v_transactions WHERE account = ? AND date <= ? LIMIT 1", account.id, ActualDates.toInt(today())) !=
            null

    /** The balance before the first download: the provider's current balance, less what the download brings in. */
    private fun startingBalance(): Long {
        val provider = BankProviders.forSource(account.source)
        if (provider.startsFromCurrentBalance) return current ?: 0
        val counted =
            if (provider.startingBalanceSkipsUnimportedPending && !db.booleanPref("sync-import-pending-${account.id}", true)) {
                transactions.filter { (it["booked"] as? JsonPrimitive)?.booleanOrNull == true }
            } else {
                transactions
            }
        val sign = if (flips) -1 else 1
        return counted.fold(current ?: 0) { total, t -> total - sign * bankAmount(t) }
    }

    private fun startingBalancePayee(): Pair<String, String?> {
        val category =
            db
                .first(
                    "SELECT id FROM categories WHERE is_income = 1 AND LOWER(name) = 'starting balances' AND tombstone = 0",
                )?.get("id") as String?
                ?: db.first("SELECT id FROM categories WHERE is_income = 1 AND tombstone = 0")?.get("id") as String?
        val payee =
            db.first("SELECT id FROM payees WHERE LOWER(name) = 'starting balance' AND tombstone = 0")?.get("id") as String?
                ?: ActualTransactions(writer).insertPayee("Starting Balance")
        return payee to category
    }
}

/** A provider transaction's amount in Actual's hundredths. */
internal fun bankAmount(transaction: JsonObject): Long =
    ActualBankSync.amountToInteger(
        (transaction["amount"] as? JsonPrimitive)?.contentOrNull?.takeUnless { it.isEmpty() }
            ?: (transaction["transactionAmount"] as? JsonObject)
                ?.get("amount")
                ?.let { it as? JsonPrimitive }
                ?.contentOrNull
            ?: error("`amount` is required when adding a transaction"),
    )

/** `normalizeBankSyncTransactions` for one account: booked rows are cleared, pending rows follow its setting. */
internal class BankSyncRows(
    private val db: ActualDatabase,
    private val accountId: String,
    flips: Boolean,
) {
    private val sign = if (flips) -1 else 1
    private val importNotes = db.booleanPref("sync-import-notes-$accountId", true)
    private val mappings =
        (db.first("SELECT value FROM preferences WHERE id = ?", "custom-sync-mappings-$accountId")?.get("value") as String?)
            ?.let(::parseMappings)
    private val categories = db.query("SELECT id FROM categories WHERE tombstone = 0").map { it["id"] as String }.toSet()

    fun normalize(transactions: List<JsonObject>): List<ImportRow> {
        val importPending = db.booleanPref("sync-import-pending-$accountId", true)
        return transactions
            .filter { importPending || isBooked(it) }
            .map(::row)
    }

    private fun isBooked(t: JsonObject) = (t["booked"] as? JsonPrimitive)?.booleanOrNull == true

    private fun row(t: JsonObject): ImportRow {
        val cleared = isBooked(t)
        val amount = sign * bankAmount(t)
        val mapping = mappings?.get(if (amount <= 0) "payment" else "deposit")

        fun field(
            key: String,
            default: String,
        ) = (t[mapping?.get(key) ?: default] as? JsonPrimitive)?.contentOrNull

        fun text(key: String) = (t[key] as? JsonPrimitive)?.contentOrNull
        val date = field("date", "date") ?: text("date") ?: error("`date` is required when adding a transaction")
        val payee = field("payee", "payeeName") ?: text("payeeName") ?: error("`payeeName` is required when adding a transaction")
        val notes = field("notes", "notes")
        val internalId = text("internalTransactionId")
        return ImportRow(
            date = date,
            amount = amount,
            payeeName = payee,
            notes = notes?.takeIf { importNotes }?.trim()?.replace("#", "##"),
            importedId = text("transactionId") ?: internalId?.takeIf { cleared }?.let { "${text("account")}-$it" },
            category = text("category")?.takeIf { it in categories },
            cleared = cleared,
            rawSyncedData = t.toString(),
        )
    }

    private fun parseMappings(raw: String): Map<String, Map<String, String>>? =
        runCatching {
            Json.parseToJsonElement(raw).jsonObject.mapValues { (_, v) -> v.jsonObject.mapValues { it.value.jsonPrimitive.content } }
        }.getOrNull()
}
