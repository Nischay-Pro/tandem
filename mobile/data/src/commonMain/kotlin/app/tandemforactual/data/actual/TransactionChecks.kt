package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject

/** The checks Tandem's API made before writing a transaction; each returns the error code it rejects with, or null. */
internal class TransactionChecks(
    private val db: ActualDatabase,
) {
    fun validateCreate(input: Map<String, Any?>): String? {
        val accounts = accounts()
        return accountIssue(accounts[input["account"]])
            ?: createPayeeIssue(input, accounts)
            ?: (input["category"] as String?)?.let(::categoryIssue)
    }

    private fun createPayeeIssue(
        input: Map<String, Any?>,
        accounts: Map<String, Row>,
    ): String? {
        val payeeId = input["payee"] as String? ?: return null
        val payee = payees()[payeeId] ?: return "payee-not-found"
        return transferIssue(input["account"] as String, payee["transfer_acct"] as String?, accounts)
    }

    fun validateUpdate(
        fields: Map<String, Any?>,
        current: JsonObject,
    ): String? {
        val accounts = accounts()
        return (if ("account" in fields) accountIssue(accounts[fields["account"]]) else null)
            ?: updatePayeeIssue(fields, current, accounts)
            ?: scheduleIssue(fields["schedule"] as String?)
            ?: (fields["category"] as String?)?.let(::categoryIssue)
    }

    /** A payee the update sets must exist, and a transfer payee, new or kept on a moved transaction, must be usable. */
    private fun updatePayeeIssue(
        fields: Map<String, Any?>,
        current: JsonObject,
        accounts: Map<String, Row>,
    ): String? {
        val payeeChanged = "payee" in fields
        val newPayee = payeeChanged && fields["payee"] != null
        val accountId = fields["account"] as String? ?: current.value("account") as String
        val checked = newPayee || ("account" in fields && current.value("payee") != null)
        val payeeId = if (payeeChanged) fields["payee"] as String? else current.value("payee") as String?
        val payee = if (checked) payees()[payeeId] else null
        return if (newPayee && payee == null) {
            "payee-not-found"
        } else {
            (payee?.get("transfer_acct") as String?)?.let { transferIssue(accountId, it, accounts) }
        }
    }

    private fun scheduleIssue(schedule: String?): String? =
        "schedule-not-found".takeIf {
            schedule != null &&
                db.first("SELECT id FROM schedules WHERE id = ? AND tombstone = 0", schedule) == null
        }

    private fun accounts(): Map<String, Row> = db.query("SELECT * FROM accounts WHERE tombstone = 0").associateBy { it["id"] as String }

    private fun payees(): Map<String, Row> =
        db
            .query(
                "SELECT p.* FROM payees p LEFT JOIN accounts a ON (p.transfer_acct = a.id AND a.tombstone = 0) " +
                    "WHERE p.tombstone = 0 AND (p.transfer_acct IS NULL OR a.id IS NOT NULL)",
            ).associateBy { it["id"] as String }

    fun categoryIssue(categoryId: String): String? {
        val category = db.first("SELECT hidden FROM categories WHERE id = ? AND tombstone = 0", categoryId) ?: return "category-not-found"
        return if (truthy(category["hidden"])) "category-hidden" else null
    }

    fun splitIssue(lines: List<Map<String, Any?>>): String? =
        lines.firstNotNullOfOrNull { (it["category"] as String?)?.let(::categoryIssue) }

    private fun transferIssue(
        source: String,
        destination: String?,
        accounts: Map<String, Row>,
    ): String? {
        if (destination == null) return null
        val account = accounts[destination] ?: return "account-not-found"
        if (truthy(account["closed"])) return "transfer-account-closed"
        return if (destination == source) "transfer-account-same-as-source" else null
    }
}

private fun accountIssue(account: Row?): String? =
    when {
        account == null -> "account-not-found"
        truthy(account["closed"]) -> "account-closed"
        else -> null
    }
