package app.tandemforactual.data.actual

/** An existing transaction a card payment can take over, so the payment isn't recorded twice. */
data class CardPaymentCandidate(
    val id: String,
    val accountId: String,
    val date: String,
    val amount: Long,
    val payeeName: String?,
    val imported: Boolean,
)

/** The card's incoming payment and the paying account's outgoing one, when either is already there. */
data class CardPaymentMatches(
    val card: CardPaymentCandidate?,
    val funding: CardPaymentCandidate?,
)

/** Pays [amount] from [fundingId] to the card [cardId]; a match id turns that transaction into its half of the transfer. */
data class CardPayment(
    val cardId: String,
    val fundingId: String,
    val amount: Long,
    val date: String,
    val cardMatchId: String? = null,
    val fundingMatchId: String? = null,
)

/** The two halves of the transfer, linked to each other through `transfer_id`. */
data class CardPaymentResult(
    val cardTransactionId: String,
    val fundingTransactionId: String,
)

/**
 * A credit card payment as Actual records it: a transfer between two on-budget accounts, each half carrying the other's
 * transfer payee and id, with no category, so the money already budgeted for the card's spending isn't budgeted again.
 */
class ActualCardPayments(
    private val writer: ActualWriter,
) {
    private val db get() = writer.db
    private val transactions = ActualTransactions(writer)

    /** The closest transactions within a week of [date] that already hold this payment, preferring imported ones. */
    fun matches(
        cardId: String,
        fundingId: String,
        amount: Long,
        date: String,
    ): CardPaymentMatches = CardPaymentMatches(candidate(cardId, amount, date), candidate(fundingId, -amount, date))

    fun pay(payment: CardPayment): CardPaymentResult =
        writer.batch {
            validate(payment)
            val toCard = transferPayee(payment.cardId)
            val toFunding = transferPayee(payment.fundingId)
            val card = payment.cardMatchId?.let { matched(it, payment.cardId, payment.amount) }
            val funding = payment.fundingMatchId?.let { matched(it, payment.fundingId, -payment.amount) }
            when {
                card != null && funding != null -> link(card, funding, toCard, toFunding)
                card != null -> CardPaymentResult(card, adopt(card, toFunding))
                funding != null -> CardPaymentResult(adopt(funding, toCard), funding)
                else -> add(payment, toCard)
            }
        }

    private fun validate(payment: CardPayment) {
        val accounts =
            listOf(payment.cardId, payment.fundingId).map {
                db.first("SELECT offbudget FROM accounts WHERE id = ? AND tombstone = 0 AND closed = 0", it)
                    ?: fail("Choose open accounts in this budget")
            }
        if (payment.cardId == payment.fundingId) fail("Choose a different account to pay from")
        if (accounts.any { truthy(it["offbudget"]) }) fail("Card payments move money between on-budget accounts")
        if (payment.amount <= 0 || payment.amount > MAX_BUDGET_AMOUNT_MINOR) fail("Enter an amount to pay")
    }

    private fun transferPayee(accountId: String): String =
        db.first("SELECT id FROM payees WHERE transfer_acct = ? AND tombstone = 0", accountId)?.get("id") as String?
            ?: fail("This account has no transfer payee")

    private fun matched(
        id: String,
        accountId: String,
        amount: Long,
    ): String {
        val row = db.first("SELECT id FROM v_transactions WHERE id = ? AND account = ? AND amount = ? AND $UNLINKED", id, accountId, amount)
        return row?.get("id") as String? ?: fail("That payment changed. Check it and try again")
    }

    /** Gives the transaction the other account's transfer payee, which adds its other half as Actual does. */
    private fun adopt(
        id: String,
        payee: String,
    ): String {
        transactions.batchUpdate(updated = listOf(mapOf("id" to id, "payee" to payee)))
        return transactions.get(id)?.get("transfer_id") as String
    }

    /** Pairs two transactions that are already there, the way Actual's "Make transfer" does. */
    private fun link(
        card: String,
        funding: String,
        toCard: String,
        toFunding: String,
    ): CardPaymentResult {
        transactions.batchUpdate(
            updated =
                listOf(
                    mapOf("id" to card, "payee" to toFunding, "transfer_id" to funding, "category" to null),
                    mapOf("id" to funding, "payee" to toCard, "transfer_id" to card, "category" to null),
                ),
            runTransfers = false,
        )
        return CardPaymentResult(card, funding)
    }

    private fun add(
        payment: CardPayment,
        toCard: String,
    ): CardPaymentResult {
        val id =
            transactions
                .batchUpdate(
                    added =
                        listOf(
                            linkedMapOf(
                                "id" to writer.uuid(),
                                "account" to payment.fundingId,
                                "amount" to -payment.amount,
                                "payee" to toCard,
                                "date" to payment.date,
                                "cleared" to false,
                                "sort_order" to writer.nowMillis(),
                            ),
                        ),
                ).first()
        return CardPaymentResult(transactions.get(id)?.get("transfer_id") as String, id)
    }

    private fun candidate(
        accountId: String,
        amount: Long,
        date: String,
    ): CardPaymentCandidate? {
        val day = ActualDates.dayNumber(ActualDates.toInt(date))
        TandemFileImports(db)
        return db
            .query(
                "SELECT t.id, t.date, t.amount, t.imported_id, t.id $READ_FROM_A_FILE AS from_file, p.name AS payee_name " +
                    "FROM v_transactions t " +
                    "LEFT JOIN payees p ON p.id = t.payee WHERE t.account = ? AND t.amount = ? AND t.date >= ? AND t.date <= ? " +
                    "AND $UNLINKED ORDER BY t.id",
                accountId,
                amount,
                ActualDates.toInt(ActualDates.addDays(date, -MATCH_DAYS)),
                ActualDates.toInt(ActualDates.addDays(date, MATCH_DAYS)),
            ).map { row ->
                val imported = truthy(row["from_file"]) || (row["imported_id"] as String?)?.let(::isTandemId) == false
                CardPaymentCandidate(
                    row["id"] as String,
                    accountId,
                    ActualDates.fromInt((row["date"] as Number).toLong()),
                    amount,
                    row["payee_name"] as String?,
                    imported,
                )
            }.minWithOrNull(
                compareBy<CardPaymentCandidate>(
                    { !it.imported },
                    { kotlin.math.abs(ActualDates.dayNumber(ActualDates.toInt(it.date)) - day) },
                ),
            )
    }

    private fun fail(message: String): Nothing = throw ActualEditException(message)

    private companion object {
        const val MATCH_DAYS = 7
        const val UNLINKED =
            "transfer_id IS NULL AND is_parent = 0 AND is_child = 0 AND starting_balance_flag = 0 AND reconciled = 0"
    }
}

/** Records a credit card payment as a transfer, taking over the matched transactions instead of adding new ones. */
fun ActualBudgetEdits.payCard(payment: CardPayment): CardPaymentResult = ActualCardPayments(writer).pay(payment)
