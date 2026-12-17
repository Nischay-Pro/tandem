package app.tandemforactual.data.store

import app.tandemforactual.data.actual.truthy
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportTransaction
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.transferAccountsByPayee
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** An account a forecast covers, with every transaction in it added up, as Actual's forecast reads it. */
internal class ForecastAccount(
    val id: String,
    val offBudget: Boolean,
    val balance: Long,
)

/**
 * One scheduled payment a forecast imagines, after the budget's rules ran on it: [transaction] as the card's filters
 * read it, and the date the schedule had it on, which rules can move.
 */
internal class ForecastOccurrence(
    val transaction: ReportTransaction,
    val scheduleId: String,
    val occurrenceDate: String,
)

/**
 * `buildFutureScheduleOccurrences`: every occurrence of [schedules] up to the forecast's last day that hasn't been paid,
 * with the budget's rules run on it, and for a transfer the matching transaction in the other account. A transfer between
 * two accounts on the same side of the budget loses its category, as a real transfer does.
 */
internal class ForecastOccurrences(
    private val rules: ForecastRules,
    private val budget: FormulaBudget,
    private val accounts: Map<String, ForecastAccount>,
) {
    private val transferAccountOf = transferAccountsByPayee(budget.payees)
    private val transferPayeeOf = transferAccountOf.entries.filter { it.value != null }.associate { (payee, account) -> account to payee }

    fun of(
        schedules: List<ForecastSchedule>,
        end: String,
        linked: Map<String, List<String>>,
    ): List<ForecastOccurrence> =
        schedules.flatMap { schedule ->
            forecastOccurrenceDates(schedule, end)
                .filterNot { forecastOccurrencePosted(schedule, it, linked[schedule.id].orEmpty()) }
                .flatMap { date -> legs(schedule, date).map { ForecastOccurrence(filterable(it), schedule.id, date) } }
        }

    private fun legs(
        schedule: ForecastSchedule,
        date: String,
    ): List<Map<String, Any?>> {
        val source =
            LinkedHashMap(
                rules.run(
                    mapOf(
                        "id" to "forecast-${schedule.id}-$date",
                        "account" to schedule.account,
                        "amount" to schedule.amount,
                        "payee" to schedule.payee,
                        "date" to date,
                        "schedule" to schedule.id,
                        "cleared" to false,
                    ),
                ),
            )
        val account = source["account"] as String?
        val target = transferAccountOf[source["payee"] as String?]
        if (account == UNASSIGNED_ACCOUNT || target == null || target == account) return listOf(source)
        val leg =
            LinkedHashMap(
                rules.run(
                    mapOf(
                        "id" to "${source["id"]}-transfer",
                        "account" to target,
                        "amount" to -amountOf(source),
                        "payee" to transferPayeeOf[account],
                        "date" to source["date"],
                        "transfer_id" to source["id"],
                        "notes" to source["notes"],
                        "schedule" to source["schedule"],
                        "cleared" to false,
                    ),
                ),
            )
        val from = accounts[account]
        val to = accounts[leg["account"] as String?]
        if (from != null && to != null && from.offBudget == to.offBudget) {
            source["category"] = null
            leg["category"] = null
        }
        source["transfer_id"] = leg["id"]
        return listOf(source, leg)
    }

    /** `enrichForecastFilterObjects`: the imagined transaction as the card's filters read a real one. */
    private fun filterable(transaction: Map<String, Any?>): ReportTransaction {
        val text = TEXT_FIELDS.associate { (key, field) -> key to JsonPrimitive(transaction[field] as? String) }
        val flags = FLAG_FIELDS.associateWith { JsonPrimitive(truthy(transaction[it])) }
        val filterable = budget.reportTransaction(JsonObject(text + flags + ("amount" to JsonPrimitive(amountOf(transaction)))))
        val newPayee = rules.newPayeeName(filterable.payee) ?: return filterable
        return filterable.copy(names = filterable.names + ("payee" to newPayee))
    }

    private fun amountOf(transaction: Map<String, Any?>): Long = (transaction["amount"] as? Number)?.toLong() ?: 0L
}

private val TEXT_FIELDS =
    listOf(
        "id" to "id",
        "account" to "account",
        "payee" to "payee",
        "category" to "category",
        "notes" to "notes",
        "date" to "date",
        "importedPayee" to "imported_payee",
        "transferId" to "transfer_id",
    )
private val FLAG_FIELDS = listOf("cleared", "reconciled")
