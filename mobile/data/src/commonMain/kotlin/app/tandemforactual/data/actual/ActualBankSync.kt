package app.tandemforactual.data.actual

import app.tandemforactual.data.regions.global.bank.BankProviders
import kotlinx.serialization.json.JsonObject

/** An account linked to a bank through Actual, and what to ask its provider for. */
data class LinkedAccount(
    val id: String,
    val name: String,
    val source: String,
    val providerAccountId: String,
    val bankId: String?,
    val bankName: String?,
    val startDate: String,
    val lastSyncMillis: Long? = null,
    val failure: String? = null,
)

/**
 * Actual's bank sync after the download: `normalizeBankSyncTransactions` and `processBankSyncDownload`. Providers are
 * reached through the Actual server, which holds their secrets; this turns what they return into transactions. Amounts
 * for the [flipped] accounts, set in Tandem's planning records, are reversed as they arrive.
 */
class ActualBankSync(
    private val writer: ActualWriter,
    private val flipped: Set<String> = emptySet(),
    private val today: () -> String,
) {
    private val db get() = writer.db

    /** Actual's synced `bank-sync-interval`: minutes between automatic bank syncs, or 0 when they're off. */
    fun syncIntervalMinutes(): Int =
        (db.first("SELECT value FROM preferences WHERE id = ?", SYNC_INTERVAL_PREF)?.get("value") as String?)
            ?.trim()
            ?.toIntOrNull()
            ?.takeIf { it > 0 } ?: 0

    /** Saves the interval for every device; 0 turns automatic syncing off, and a custom one is at least 15 minutes. */
    fun setSyncIntervalMinutes(minutes: Int) =
        writer.update(
            "preferences",
            SYNC_INTERVAL_PREF,
            mapOf("value" to (if (minutes <= 0) 0 else maxOf(minutes, MIN_SYNC_INTERVAL_MINUTES)).toString()),
        )

    /**
     * `isAutomaticSyncDue`: due once any linked account went the interval without syncing, here or on another device.
     * [lastAutomaticRun] keeps a failing bank from being retried more than once per interval.
     */
    fun automaticSyncDue(
        now: Long,
        lastAutomaticRun: Long?,
    ): Boolean {
        val intervalMillis = syncIntervalMinutes() * MILLIS_PER_MINUTE
        val waitedSinceLastRun = lastAutomaticRun == null || now - lastAutomaticRun >= intervalMillis
        val linked = if (intervalMillis > 0 && waitedSinceLastRun) linkedAccounts() else emptyList()
        return linked.isNotEmpty() && now - linked.minOf { it.lastSyncMillis ?: 0L } >= intervalMillis
    }

    /** Actual's `reviewNewTransactions` flag: bank sync adds `#unreviewed` to the notes of each transaction it creates. */
    fun reviewsNewTransactions(): Boolean = db.booleanPref(REVIEW_NEW_PREF, false)

    fun setReviewsNewTransactions(on: Boolean) = writer.update("preferences", REVIEW_NEW_PREF, mapOf("value" to on.toString()))

    /**
     * `link*Account` with `upgradingId`: points an existing account at a provider account, reusing its bank row. The
     * history the next sync backfills isn't new to the user, so it isn't tagged for review.
     */
    fun linkAccount(
        accountId: String,
        source: String,
        providerAccountId: String,
        bankId: String,
        bankName: String?,
    ) = writer.batch {
        val bank =
            db.first("SELECT id FROM banks WHERE bank_id = ? AND name IS ? AND tombstone = 0", bankId, bankName)?.get("id") as String?
                ?: writer.insert("banks", linkedMapOf("bank_id" to bankId, "name" to bankName))
        writer.update("accounts", accountId, mapOf("account_id" to providerAccountId, "bank" to bank, "account_sync_source" to source))
        writer.update("preferences", backfillPref(accountId), mapOf("value" to "true"))
    }

    /** `unlink-account`: drops the bank link but keeps the account and its transactions. */
    fun unlinkAccount(accountId: String) =
        writer.update(
            "accounts",
            accountId,
            mapOf(
                "account_id" to null,
                "bank" to null,
                "balance_current" to null,
                "balance_available" to null,
                "balance_limit" to null,
                "account_sync_source" to null,
            ),
        )

    /** `accountsBankSync`'s account list: open accounts with a bank link. */
    fun linkedAccounts(): List<LinkedAccount> =
        db
            .query(
                "SELECT a.id, a.name, a.account_id, a.account_sync_source, a.last_sync, b.bank_id, b.name AS bank_name FROM accounts a " +
                    "LEFT JOIN banks b ON a.bank = b.id WHERE a.tombstone = 0 AND a.closed = 0 AND b.bank_id IS NOT NULL " +
                    "AND a.account_id IS NOT NULL ORDER BY a.offbudget, a.sort_order",
            ).map {
                val id = it["id"] as String
                LinkedAccount(
                    id,
                    it["name"] as String,
                    BankProviders.forSource(it["account_sync_source"] as String?).source,
                    it["account_id"] as String,
                    it["bank_id"] as String?,
                    it["bank_name"] as String?,
                    startDate(id),
                    (it["last_sync"] as String?)?.toLongOrNull(),
                )
            }

    /** `getAccountSyncStartDate`: 89 days back, or the oldest transaction when that's later. */
    fun startDate(accountId: String): String {
        val floor = ActualDates.addDays(today(), -SYNC_HISTORY_DAYS)
        val oldest =
            (
                db
                    .first(
                        "SELECT MIN(date) AS d FROM v_transactions WHERE account = ? AND date <= ?",
                        accountId,
                        ActualDates.toInt(today()),
                    )?.get("d") as Number?
            )?.let { ActualMonths.dateString(it.toLong()) }
        return listOfNotNull(floor, oldest).max()
    }

    /** Applies a provider download to the account; the first download also records its starting balance. */
    fun apply(
        account: LinkedAccount,
        download: JsonObject,
    ): ImportResult = BankSyncDownload(writer, account, download, account.id in flipped, today).apply()

    /** `normalizeBankSyncTransactions`: booked rows are cleared, pending rows follow the account's setting. */
    fun normalize(
        accountId: String,
        transactions: List<JsonObject>,
    ): List<ImportRow> = BankSyncRows(db, accountId, accountId in flipped).normalize(transactions)

    companion object {
        const val SYNC_INTERVAL_PREF = "bank-sync-interval"
        const val REVIEW_NEW_PREF = "flags.reviewNewTransactions"
        const val MIN_SYNC_INTERVAL_MINUTES = 15
        private const val MILLIS_PER_MINUTE = 60_000L
        private const val SYNC_HISTORY_DAYS = 89

        private val decimal = Regex("""[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?""")

        /** `amountToInteger`: a decimal amount string or number in cents, rounded like Actual; anything else fails the sync. */
        fun amountToInteger(amount: String): Long {
            val value =
                amount
                    .trim()
                    .takeIf(decimal::matches)
                    ?.toDoubleOrNull()
                    ?.let(ActualAmounts::toMinor)
                    ?.takeIf { it.isFinite() }
                    ?: error("Unreadable bank amount: ${amount.trim()}")
            return jsMathRound(value).toLong()
        }
    }
}
