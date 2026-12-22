package app.tandemforactual.data.actual

import kotlin.math.sign

/** One transaction's amount and payee, as the sign check compares them. */
data class SignSample(
    val amount: Long,
    val payee: String?,
)

enum class SignFlipReason { CARD_SPENDING_POSITIVE, OPPOSITE_TO_HISTORY }

/** Why imported amounts look reversed: of [compared] imports, [opposite] have the sign the account doesn't expect. */
data class SignVerdict(
    val reason: SignFlipReason,
    val compared: Int,
    val opposite: Int,
)

/**
 * Whether imported amounts look reversed. Payees entered by hand in the same account decide first, and agreeing with
 * them always clears the account; without enough of them, only a credit card whose imports are mostly money coming in is
 * flagged. Small batches are never judged.
 */
object SignCheck {
    const val MIN_IMPORTS = 5
    const val MIN_COMPARED = 3
    const val SHARE_PERCENT = 80

    fun verdict(
        imported: List<SignSample>,
        manual: List<SignSample>,
        isCard: Boolean,
    ): SignVerdict? {
        val moving = imported.filter { it.amount != 0L }
        if (moving.size < MIN_IMPORTS) return null
        val usual =
            manual
                .filter { it.amount != 0L && it.payee != null }
                .groupBy { it.payee }
                .mapValues { (_, rows) -> rows.map { it.amount.sign }.distinct() }
                .filterValues { it.size == 1 }
        val agrees = moving.mapNotNull { sample -> usual[sample.payee]?.let { it.single() == sample.amount.sign } }
        if (agrees.size >= MIN_COMPARED) {
            val opposite = agrees.count { !it }
            return SignVerdict(SignFlipReason.OPPOSITE_TO_HISTORY, agrees.size, opposite).takeIf { mostly(opposite, agrees.size) }
        }
        val incoming = moving.count { it.amount > 0 }
        return SignVerdict(SignFlipReason.CARD_SPENDING_POSITIVE, moving.size, incoming).takeIf { isCard && mostly(incoming, moving.size) }
    }

    private fun mostly(
        part: Int,
        whole: Int,
    ) = part * PERCENT >= whole * SHARE_PERCENT
}

/** Imports in one account whose signs look reversed, and the newest date among them. */
data class SignCheckFinding(
    val accountId: String,
    val verdict: SignVerdict,
    val transactionIds: List<String>,
    val newestDate: String,
)

/** How many amounts were reversed, and whether any came from bank sync, whose setting Tandem keeps in planning records. */
data class SignFlipResult(
    val reversed: Int,
    val fromBankSync: Boolean,
)

/**
 * Checks an account's recent imports for reversed signs, flips them when asked, and keeps Actual's own per-account
 * `flip-amount-<account>-<csv|qif>` setting that flips future file imports. Actual has no such setting for bank sync, so
 * the result says when the caller should save Tandem's own.
 */
class ActualSignCheck(
    private val writer: ActualWriter,
    private val today: () -> String,
) {
    private val db get() = writer.db

    init {
        TandemFileImports(db)
    }

    fun check(
        accountId: String,
        isCard: Boolean,
    ): SignCheckFinding? {
        val window = ActualDates.addDays(today(), -WINDOW_DAYS)
        val since = dismissedThrough(accountId)?.let { maxOf(window, ActualDates.addDays(it, 1)) } ?: window
        val imported = rows(accountId, since, IMPORTED_ROWS)
        val manual = rows(accountId, ActualDates.addDays(today(), -HISTORY_DAYS), MANUAL_ROWS)
        val verdict = SignCheck.verdict(imported.map { it.sample }, manual.map { it.sample }, isCard) ?: return null
        val moving = imported.filter { it.sample.amount != 0L }
        return SignCheckFinding(accountId, verdict, moving.map { it.id }, moving.last().date)
    }

    /** The findings for each of [accounts], keyed by id with whether it's a card, in the order given. */
    fun checkAll(accounts: Map<String, Boolean>): List<SignCheckFinding> = accounts.mapNotNull { (id, isCard) -> check(id, isCard) }

    /** Stops asking about imports up to [through]; newer imports are checked again. */
    fun dismiss(
        accountId: String,
        through: String,
    ) {
        ensurePrefs()
        db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES (?, ?)", "$DISMISSED$accountId", through)
    }

    private fun dismissedThrough(accountId: String): String? {
        ensurePrefs()
        return db.first("SELECT value FROM tandem_prefs WHERE id = ?", "$DISMISSED$accountId")?.get("value") as String?
    }

    private fun ensurePrefs() = db.execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")

    private fun rows(
        accountId: String,
        since: String,
        filter: String,
    ): List<DatedSample> =
        db
            .query(
                "SELECT id, date, amount, payee FROM v_transactions WHERE account = ? AND date >= ? AND date <= ? AND $PLAIN AND $filter " +
                    "ORDER BY date, id",
                accountId,
                ActualDates.toInt(since),
                ActualDates.toInt(today()),
            ).map {
                DatedSample(
                    it["id"] as String,
                    ActualDates.fromInt((it["date"] as Number).toLong()),
                    SignSample((it["amount"] as Number).toLong(), it["payee"] as String?),
                )
            }

    /**
     * Reverses the sign of each of [ids] still in the account and unreconciled, and with [autoFlip] saves whether the
     * account's future imports from the same source flip too. Flipping the same ids again undoes it.
     */
    fun flip(
        accountId: String,
        ids: List<String>,
        autoFlip: Boolean?,
    ): SignFlipResult =
        writer.batch {
            val rows =
                ids.chunked(CHUNK).flatMap { chunk ->
                    db.query(
                        "SELECT id, amount, raw_synced_data FROM v_transactions WHERE account = ? AND $PLAIN AND reconciled = 0 " +
                            "AND id IN (${chunk.joinToString { "?" }})",
                        accountId,
                        *chunk.toTypedArray(),
                    )
                }
            val transactions = ActualTransactions(writer)
            rows.forEach { transactions.update(it["id"] as String, mapOf("amount" to -(it["amount"] as Number).toLong())) }
            val linked = linked(accountId)
            val synced = rows.map { it["raw_synced_data"] != null }
            if (autoFlip != null && (!linked || false in synced)) {
                if (fileFlip(accountId, "csv") != autoFlip) TandemFileImports(db).reverseAmounts(rows.map { it["id"] as String })
                listOf("csv", "qif").forEach { setPref("flip-amount-$accountId-$it", autoFlip) }
            }
            SignFlipResult(rows.size, linked && true in synced)
        }

    /** Whether Actual's import for this file type reverses the account's amounts. */
    fun fileFlip(
        accountId: String,
        fileType: String,
    ): Boolean = db.booleanPref("flip-amount-$accountId-$fileType", false)

    fun setFileFlip(
        accountId: String,
        fileType: String,
        flip: Boolean,
    ) = setPref("flip-amount-$accountId-$fileType", flip)

    private fun linked(accountId: String) =
        db.first("SELECT 1 AS x FROM accounts WHERE id = ? AND account_id IS NOT NULL AND bank IS NOT NULL", accountId) != null

    private fun setPref(
        id: String,
        value: Boolean,
    ) = writer.update("preferences", id, mapOf("value" to value.toString()))

    private class DatedSample(
        val id: String,
        val date: String,
        val sample: SignSample,
    )

    private companion object {
        const val WINDOW_DAYS = 60
        const val HISTORY_DAYS = 365
        const val CHUNK = 500
        const val DISMISSED = "signCheckDismissed:"
        const val PLAIN = "is_parent = 0 AND is_child = 0 AND transfer_id IS NULL AND starting_balance_flag = 0"
    }
}

fun ActualBudgetEdits.flipImportedSigns(
    accountId: String,
    ids: List<String>,
    autoFlip: Boolean?,
): SignFlipResult = ActualSignCheck(writer, today).flip(accountId, ids, autoFlip)

fun ActualBudgetEdits.setFileImportFlip(
    accountId: String,
    fileType: String,
    flip: Boolean,
) = ActualSignCheck(writer, today).setFileFlip(accountId, fileType, flip)

private val IMPORTED_ROWS = "(id $READ_FROM_A_FILE OR (imported_id IS NOT NULL AND imported_id NOT GLOB '$TANDEM_ID_GLOB'))"
private val MANUAL_ROWS = "((imported_id IS NULL AND imported_payee IS NULL) OR imported_id GLOB '$TANDEM_ID_GLOB')"

private const val PERCENT = 100
