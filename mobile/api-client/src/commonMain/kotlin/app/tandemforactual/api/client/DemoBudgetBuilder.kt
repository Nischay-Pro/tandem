package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualBudgetReader
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualTransactions
import app.tandemforactual.data.actual.ActualWriter
import app.tandemforactual.data.actual.create
import app.tandemforactual.data.actual.createAccount
import app.tandemforactual.data.actual.createCategory
import app.tandemforactual.data.actual.createCategoryGroup
import app.tandemforactual.data.actual.createRule
import app.tandemforactual.data.actual.holdBudgetForNextMonth
import app.tandemforactual.data.actual.renameCategory
import app.tandemforactual.data.actual.setBudgetAmount
import app.tandemforactual.data.actual.setBudgetCarryover
import app.tandemforactual.data.actual.setBudgetType
import app.tandemforactual.data.counting.STARTING_BALANCES_CATEGORY
import app.tandemforactual.data.counting.STARTING_BALANCE_PAYEE
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.json.long
import app.tandemforactual.data.store.RemoteBudgetSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Builds the built-in sample budget on this device without a server: Actual's empty budget is filled with the
 * generated demo household through the same edits the app makes, every date moved forward so the history ends this
 * month, and read back as the records the app keeps. The Actual file is removed again afterwards.
 */
class DemoBudgetBuilder(
    private val files: ActualBudgetFiles,
    private val now: () -> Long,
    private val newId: () -> String,
) {
    /** [variant] is `envelope` or `tracking`, a key of [demoJson]; [today] is the device's date as `YYYY-MM-DD`. */
    fun build(
        budgetId: String,
        variant: String,
        emptyBudget: ByteArray,
        demoJson: String,
        today: String,
    ): RemoteBudgetSnapshot {
        val demo =
            Json
                .parseToJsonElement(demoJson)
                .jsonObject
                .getValue(variant)
                .jsonObject
        val db = files.install(budgetId, emptyBudget)
        try {
            val store = ActualMessageStore(db)
            val clock = store.loadClock()
            store.resetNode(clock)
            val writer = ActualWriter(store, clock, now, newId)
            DemoFiller(db, writer, ActualBudgetEdits(writer, { today }), demo, today, newId).fill()
            return BudgetSyncJson.projectDirectSnapshot(ActualBudgetReader(db).read(today), budgetId, DEMO_GENERATION, DEMO_GENERATION)
        } finally {
            db.close()
            files.remove(budgetId)
        }
    }
}

private const val DEMO_GENERATION = "sample"
private const val MONTHS_PER_YEAR = 12

private class DemoFiller(
    private val db: ActualDatabase,
    private val writer: ActualWriter,
    private val edits: ActualBudgetEdits,
    private val demo: JsonObject,
    private val today: String,
    private val newId: () -> String,
) {
    private val transactions = ActualTransactions(writer)
    private val shift = monthIndex(today.take(7)) - monthIndex(demo.text("today").take(7))
    private val categories = mutableMapOf<String, String>()
    private val accounts = mutableMapOf<String, String>()

    fun fill() {
        if (demo.text("budgetType") == "tracking") edits.setBudgetType("tracking")
        makeCategories()
        makeAccounts()
        addTransactions()
        demo.list("budget").forEach { edits.setBudgetAmount(category(it), month(it), it.amount()) }
        demo.list("carryover").forEach { edits.setBudgetCarryover(category(it), month(it), true) }
        demo.list("holds").forEach { edits.holdBudgetForNextMonth(month(it), it.amount()) }
        val payees = ids("SELECT id, name FROM payees WHERE tombstone = 0 AND transfer_acct IS NULL")
        demo.list("schedules").forEach { edits.schedules.create(newId(), schedule(it, payees)) }
        demo.list("rules").forEach { edits.createRule(rule(it, payees)) }
    }

    private fun makeCategories() {
        val groups = db.query("SELECT id, is_income FROM category_groups WHERE tombstone = 0")
        val income = groups.first { it["is_income"] == 1L }["id"] as String
        groups.filter { it["id"] != income }.forEach { group ->
            db.query("SELECT id FROM categories WHERE cat_group = ?", group["id"]).forEach { retire("categories", it["id"] as String) }
            retire("category_groups", group["id"] as String)
        }
        val defaultIncome = ids("SELECT id, name FROM categories WHERE cat_group = ? AND tombstone = 0", income)
        categories[STARTING_BALANCES_CATEGORY] = defaultIncome.getValue(STARTING_BALANCES_CATEGORY)
        demo.list("categoryGroups").forEach { group ->
            val names = group.getValue("categories").jsonArray.map { it.jsonPrimitive.content }
            if (group.getValue("isIncome").jsonPrimitive.boolean) {
                edits.renameCategory(defaultIncome.getValue("Income"), names.first())
                categories[names.first()] = defaultIncome.getValue("Income")
                names.drop(1).forEach { categories[it] = edits.createCategory(income, it) }
            } else {
                val id = edits.createCategoryGroup(group.text("name"), isIncome = false)
                names.forEach { categories[it] = edits.createCategory(id, it) }
            }
        }
    }

    private fun makeAccounts() {
        demo.list("accounts").forEach { account ->
            val offBudget = account.getValue("offbudget").jsonPrimitive.boolean
            val id = edits.createAccount(account.text("name"), offBudget, null)
            accounts[account.text("key")] = id
            val opening =
                mapOf(
                    "date" to shiftDate(demo.text("openingDate"), shift),
                    "amount" to account.getValue("opening").jsonPrimitive.long,
                    "payee_name" to STARTING_BALANCE_PAYEE,
                    "category" to categories.getValue(STARTING_BALANCES_CATEGORY).takeUnless { offBudget },
                    "cleared" to true,
                )
            transactions.addTransactions(id, listOf(opening), runTransfers = false)
        }
    }

    private fun addTransactions() {
        val transferPayees = ids("SELECT transfer_acct AS name, id FROM payees WHERE transfer_acct IS NOT NULL AND tombstone = 0")
        demo
            .list("transactions")
            .map { it to shiftDate(it.text("date"), shift) }
            .filter { (_, date) -> date <= today }
            .groupBy({ (it, _) -> it.text("account") }) { (it, date) -> transaction(it, date, transferPayees) }
            .forEach { (account, rows) -> transactions.addTransactions(accounts.getValue(account), rows, runTransfers = true) }
    }

    private fun transaction(
        item: JsonObject,
        date: String,
        transferPayees: Map<String, String>,
    ): Map<String, Any?> {
        val transfer = item.optionalText("transfer")
        val payee = transfer?.let { "payee" to transferPayees.getValue(accounts.getValue(it)) } ?: ("payee_name" to item.text("payee"))
        val splits =
            item["subtransactions"]?.jsonArray?.map { line ->
                val split = line.jsonObject
                mapOf("amount" to split.amount(), "category" to categories[split.text("category")], "notes" to split.optionalText("notes"))
            }
        return mapOf(
            "date" to date,
            "amount" to item.amount(),
            payee,
            "imported_payee" to item.optionalText("imported_payee"),
            "category" to item.optionalText("category")?.let(categories::getValue),
            "notes" to item.optionalText("notes"),
            "cleared" to (item["cleared"]?.jsonPrimitive?.booleanOrNull == true),
            "reconciled" to (item["reconciled"]?.jsonPrimitive?.booleanOrNull == true),
        ) + listOfNotNull(splits?.let { "subtransactions" to it })
    }

    private fun schedule(
        item: JsonObject,
        payees: Map<String, String>,
    ): JsonObject {
        val date = item.getValue("date").jsonObject
        return buildJsonObject {
            put("name", item.text("name"))
            put("accountId", accounts.getValue(item.text("account")))
            put("payeeId", payees.getValue(item.text("payee")))
            put("amountOp", item.text("amountOp"))
            put("amountMinor", item.amount())
            put("date", JsonObject(date + ("start" to JsonPrimitive(shiftDate(date.text("start"), shift)))))
        }
    }

    private fun rule(
        item: JsonObject,
        payees: Map<String, String>,
    ): JsonObject {
        fun resolved(entry: JsonElement): JsonObject {
            val part = entry.jsonObject
            val value = part.getValue("value")
            val id =
                (value as? JsonObject)?.let { named ->
                    named["payee"]?.let { payees.getValue(it.jsonPrimitive.content) }
                        ?: categories.getValue(named.getValue("category").jsonPrimitive.content)
                }
            return JsonObject(part + ("value" to (id?.let(::JsonPrimitive) ?: value)))
        }
        return JsonObject(
            item +
                mapOf(
                    "conditions" to JsonArray(item.getValue("conditions").jsonArray.map(::resolved)),
                    "actions" to JsonArray(item.getValue("actions").jsonArray.map(::resolved)),
                ),
        )
    }

    private fun retire(
        table: String,
        id: String,
    ) = writer.update(table, id, mapOf("tombstone" to 1L))

    private fun ids(
        sql: String,
        vararg args: Any?,
    ): Map<String, String> = db.query(sql, *args).associate { it["name"] as String to it["id"] as String }

    private fun category(item: JsonObject) = categories.getValue(item.text("category"))

    private fun month(item: JsonObject) = shiftMonth(item.text("month"), shift)
}

private const val FEBRUARY = 2
private const val YEAR_DIGITS = 4
private val MONTH_DIGITS = 5..6
private const val LEAP_FEBRUARY_DAYS = 29
private const val FEBRUARY_DAYS = 28
private const val SHORT_MONTH_DAYS = 30
private const val LONG_MONTH_DAYS = 31
private val THIRTY_DAY_MONTHS = setOf(4, 6, 9, 11)

private fun monthIndex(month: String): Int = month.take(YEAR_DIGITS).toInt() * MONTHS_PER_YEAR + month.substring(MONTH_DIGITS).toInt() - 1

private fun daysIn(month: String): Int {
    val year = month.take(YEAR_DIGITS).toInt()
    val number = month.substring(MONTH_DIGITS).toInt()
    val leap = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
    return when {
        number == FEBRUARY -> if (leap) LEAP_FEBRUARY_DAYS else FEBRUARY_DAYS
        number in THIRTY_DAY_MONTHS -> SHORT_MONTH_DAYS
        else -> LONG_MONTH_DAYS
    }
}

private fun JsonObject.text(name: String): String = getValue(name).jsonPrimitive.content

private fun JsonObject.optionalText(name: String): String? = (get(name) as? JsonPrimitive)?.contentOrNull

private fun JsonObject.amount(): Long = getValue("amount").jsonPrimitive.long

private fun JsonObject.list(name: String): List<JsonObject> = getValue(name).jsonArray.map { it.jsonObject }

private fun shiftMonth(
    month: String,
    shift: Int,
): String {
    val index = monthIndex(month) + shift
    return "${index / MONTHS_PER_YEAR}-${(index % MONTHS_PER_YEAR + 1).toString().padStart(2, '0')}"
}

private fun shiftDate(
    date: String,
    shift: Int,
): String {
    val month = shiftMonth(date.take(7), shift)
    val day = minOf(date.substring(8).toInt(), daysIn(month))
    return "$month-${day.toString().padStart(2, '0')}"
}
