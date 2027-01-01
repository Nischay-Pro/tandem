package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ACCOUNT_GROUP_FIELD
import app.tandemforactual.data.actual.EngineRule
import app.tandemforactual.data.actual.Row
import app.tandemforactual.data.actual.ScheduleScope
import app.tandemforactual.data.actual.applyActions
import app.tandemforactual.data.actual.engineRules
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlinx.serialization.json.JsonObject

/**
 * Actual's `runRules` over the records on this device, for the transactions a forecast imagines. A rule that names a
 * payee the budget doesn't have gets a payee by that name for this forecast only: Actual adds it to the budget, which
 * only viewing a report shouldn't do, so nothing is saved.
 */
internal class ForecastRules(
    rules: List<JsonObject>,
    schedules: List<JsonObject>,
    budget: FormulaBudget,
    private val percentSplitsAddUp: Boolean,
) {
    private val ranked = EngineRule.rank(engineRules(rules, null))
    private val scheduleRows: List<Row> =
        schedules.map { schedule ->
            mapOf(
                "id" to schedule.field("id"),
                "rule" to schedule.field("rule"),
                "completed" to if (schedule.flag("completed") == true) 1L else 0L,
                "tombstone" to 0L,
            )
        }
    private val payeeNames = budget.payees.associate { it.field("id") to it.field("name") }
    private val payeesByName = HashMap<String, String>()
    private val newPayees = HashMap<String, String>()
    private val categories = budget.categories.associateBy { it.field("id") }
    private val accounts: Map<String?, Row> =
        budget.accounts.associate { account ->
            account.field("id") to
                mapOf(
                    "id" to account.field("id"),
                    "name" to account.field("name"),
                    "offbudget" to if (account.flag("offbudget") == true) 1L else 0L,
                    "closed" to if (account.flag("closed") == true) 1L else 0L,
                    "account_group_id" to account.field("account_group_id"),
                )
        } + (UNASSIGNED_ACCOUNT to mapOf("id" to UNASSIGNED_ACCOUNT, "name" to "", "offbudget" to 0L, "closed" to 0L))
    private var splitIds = 0

    init {
        budget.payees.forEach { payee ->
            val id = payee.field("id")
            val name = payee.field("name")
            if (id != null && name != null) payeesByName.getOrPut(name.lowercase()) { id }
        }
    }

    /** The name of [payee] when it's one a rule named that the budget doesn't have. */
    fun newPayeeName(payee: String?): String? = newPayees[payee]

    /** The transaction with every rule that applies run on it, in Actual's order; a schedule's own rule always runs. */
    fun run(transaction: Map<String, Any?>): Map<String, Any?> {
        val scope = ScheduleScope(scheduleRows, transaction["schedule"] as String?)
        var current = prepared(transaction)
        var lastCategory = current["category"] as String?
        var lastAccount = current["account"] as String?
        for (rule in ranked.filter(scope::considers)) {
            if (scope.runs(rule) { rule.matches(current) }) {
                current = applyActions(rule.actions, current, percentSplitsAddUp) { "forecast-split-${splitIds++}" }
            }
            current = withPayee(current)
            val category = current["category"] as String?
            if (category != lastCategory) {
                current = withCategory(current, category)
                lastCategory = category
            }
            val account = current["account"] as String?
            if (account != lastAccount) {
                current = withAccountGroup(current, account)
                lastAccount = account
            }
        }
        return withPayee(current)
    }

    /** `prepareTransactionForRules`: the payee's name, the account and the category's name and group, as rules read them. */
    private fun prepared(transaction: Map<String, Any?>): Map<String, Any?> {
        val prepared = LinkedHashMap(transaction)
        listOf("payee", "category").filterNot(prepared::containsKey).forEach { prepared[it] = null }
        val payee = prepared["payee"] as String?
        if (payee != null && payee in payeeNames) prepared["payee_name"] = payeeNames[payee]
        prepared["balance"] = 0L
        (prepared["account"] as String?)?.let { account ->
            val row = accounts[account]
            prepared["_account"] = row
            prepared["_account_name"] = row?.get("name") ?: ""
        }
        return withCategory(withAccountGroup(prepared, prepared["account"] as String?), prepared["category"] as String?)
    }

    private fun withAccountGroup(
        transaction: Map<String, Any?>,
        account: String?,
    ): Map<String, Any?> = transaction + (ACCOUNT_GROUP_FIELD to accounts[account]?.get("account_group_id"))

    private fun withCategory(
        transaction: Map<String, Any?>,
        category: String?,
    ): Map<String, Any?> =
        LinkedHashMap(transaction).apply {
            val record = category?.let(categories::get)
            if (record != null) {
                this["_category_name"] = record.field("name")
                this["category_group"] = record.field("group_id")
            } else {
                remove("category_group")
            }
        }

    private fun withPayee(transaction: Map<String, Any?>): Map<String, Any?> {
        if (!transaction.containsKey("payee_name") || transaction["payee"] != "new") return transaction
        val name = (transaction["payee_name"] as String?)?.takeIf(String::isNotEmpty)
        return LinkedHashMap(transaction).apply { this["payee"] = name?.let(::payeeNamed) }
    }

    private fun payeeNamed(name: String): String =
        payeesByName.getOrPut(name.lowercase()) {
            "$NEW_PAYEE${newPayees.size}".also { newPayees[it] = name }
        }
}

private const val NEW_PAYEE = "forecast-payee-"
