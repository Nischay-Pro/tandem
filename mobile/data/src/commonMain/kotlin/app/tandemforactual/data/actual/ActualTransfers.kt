package app.tandemforactual.data.actual

/** Actual's transfer bookkeeping (`transfer.ts`): keeps each transfer's counterpart in step with its transaction. */
internal class ActualTransfers(
    private val writer: ActualWriter,
    private val transactions: ActualTransactions,
) {
    private val db get() = writer.db

    private fun transferredAccount(transaction: Map<String, Any?>): String? {
        val payee = transaction["payee"] as String? ?: return null
        return db.first("SELECT transfer_acct FROM v_payees WHERE id = ?", payee)?.get("transfer_acct") as String?
    }

    private fun clearCategory(
        transaction: Map<String, Any?>,
        transferAccount: String,
    ) {
        val from = db.first("SELECT offbudget FROM accounts WHERE id = ?", transaction["account"])?.get("offbudget")
        val to = db.first("SELECT offbudget FROM accounts WHERE id = ?", transferAccount)?.get("offbudget")
        if (truthy(from) == truthy(to)) {
            transactions.update(transaction["id"] as String, mapOf("category" to null))
            (transaction["transfer_id"] as String?)?.let { transactions.update(it, mapOf("category" to null)) }
        }
    }

    private fun addTransfer(
        transaction: Map<String, Any?>,
        transferAccount: String,
    ) {
        if (truthy(transaction["is_parent"])) return
        val fromPayee = db.first("SELECT id FROM payees WHERE transfer_acct = ?", transaction["account"])?.get("id")
        val counterpart =
            linkedMapOf(
                "account" to transferAccount,
                "amount" to -((transaction["amount"] as Number).toLong()),
                "payee" to fromPayee,
                "date" to transaction["date"],
                "transfer_id" to transaction["id"],
                "notes" to (transaction["notes"] as String?)?.ifEmpty { null },
                "schedule" to transaction["schedule"],
                "cleared" to false,
            )
        val ruled = transactions.runRules(counterpart)
        val schedule = ruled["schedule"] ?: transaction["schedule"]
        val otherId = writer.rowIds.next(RowRole.OTHER_SIDE, transaction["id"] as String)
        val fromRules = mapOf("notes" to ruled["notes"], "cleared" to ruled["cleared"], "schedule" to schedule)
        val id = transactions.insert(counterpart + fromRules + ("id" to otherId))
        transactions.update(
            transaction["id"] as String,
            mapOf("transfer_id" to id) + (if (schedule != null) mapOf("schedule" to schedule) else emptyMap()),
        )
        clearCategory(transaction + ("transfer_id" to id), transferAccount)
    }

    private fun removeTransfer(transaction: Map<String, Any?>) {
        val counterpartId = transaction["transfer_id"] as String?
        val counterpart = counterpartId?.let { db.first("SELECT is_child FROM v_transactions WHERE id = ?", it) }
        if (counterpart != null) {
            if (truthy(counterpart["is_child"])) {
                transactions.update(counterpartId, mapOf("transfer_id" to null, "payee" to null))
            } else {
                writer.delete("transactions", counterpartId)
            }
        }
        transactions.update(transaction["id"] as String, mapOf("transfer_id" to null))
    }

    private fun updateTransfer(
        transaction: Map<String, Any?>,
        transferAccount: String,
    ) {
        val payee = db.first("SELECT * FROM payees WHERE transfer_acct = ?", transaction["account"])?.get("id")
        transactions.update(
            transaction["transfer_id"] as String,
            linkedMapOf(
                "account" to transferAccount,
                "payee" to payee,
                "notes" to transaction["notes"],
                "amount" to -((transaction["amount"] as Number).toLong()),
                "schedule" to transaction["schedule"],
            ),
        )
        clearCategory(transaction, transferAccount)
    }

    fun onInsert(transaction: Map<String, Any?>) {
        transferredAccount(transaction)?.let { addTransfer(transaction, it) }
    }

    fun onDelete(transaction: Map<String, Any?>) {
        if (transaction["transfer_id"] != null) removeTransfer(transaction)
    }

    fun onUpdate(transaction: Map<String, Any?>) {
        val transferAccount = transferredAccount(transaction)
        val transferId = transaction["transfer_id"]
        when {
            truthy(transaction["is_parent"]) -> if (transferId != null) removeTransfer(transaction)
            transferAccount != null && transferId == null -> addTransfer(transaction, transferAccount)
            transferAccount == null && transferId != null -> removeTransfer(transaction)
            transferAccount != null -> updateTransfer(transaction, transferAccount)
        }
    }
}
