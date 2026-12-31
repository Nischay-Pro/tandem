package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.TRANSACTION_SORT_ORDER_FIELD
import app.tandemforactual.data.counting.CountedTransaction
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.countingBook
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The budget read one transaction at a time equals the budget the way it was first read: every row, as lists. */
class FormulaBudgetReaderTest {
    private fun json(text: String) = Json.parseToJsonElement(text) as JsonObject

    private val categories =
        listOf(
            json("""{"id":"groceries","name":"Groceries","group_id":"living"}"""),
            json("""{"id":"salary","name":"Salary","group_id":"income","is_income":true}"""),
            json("""{"id":"rent","name":"Rent","group_id":"living"}"""),
        )
    private val groups = listOf(json("""{"id":"living","name":"Living"}"""), json("""{"id":"income","name":"Income","is_income":true}"""))
    private val payees =
        listOf(
            json("""{"id":"trader","name":"Trader Joe's"}"""),
            json("""{"id":"toSavings","name":"Transfer: Savings","transfer_acct":"savings"}"""),
            json("""{"id":"opening","name":"Starting Balance"}"""),
        )
    private val accounts =
        listOf(
            json("""{"id":"checking","name":"Joint checking"}"""),
            json("""{"id":"savings","name":"Emergency fund","offbudget":true}"""),
            json("""{"id":"brokerage","name":"Brokerage","offBudget":1}"""),
        )

    private val transactions =
        listOf(
            """{"id":"a","account":"checking","amount":-6348,"date":"2026-03-01","payee":"trader","category":"groceries","notes":"Weekly shop","imported_payee":"TRADER JOES #12","cleared":true}""",
            """{"id":"b","account":"checking","amount":300000,"date":"2026-03-02","category":"salary","reconciled":true,"schedule":"s1"}""",
            """{"id":"c","account":"checking","amount":-50000,"date":"2026-03-03","payee":"toSavings","transferId":"d"}""",
            """{"id":"d","account":"savings","amount":50000,"date":"2026-03-03","transfer_id":"c"}""",
            """{"id":"e","account":"checking","amount":-9000,"date":"2026-03-04","transferId":"later"}""",
            """{"id":"later","account":"brokerage","amount":9000,"date":"2026-03-04"}""",
            """{"id":"p","account":"checking","amount":-3000,"date":"2026-03-05","isParent":true,"schedule":"s2"}""",
            """{"id":"p1","account":"checking","amount":-1000,"date":"2026-03-05","category":"groceries","is_child":true}""",
            """{"id":"q","account":"checking","amount":-2000,"date":"2026-03-05","is_parent":"1","category":"rent"}""",
            """{"id":"o","account":"checking","amount":100000,"date":"2026-01-01","payee":"opening","startingBalance":true}""",
            """{"id":"f","account":"checking","amount":-1,"date":"2026-03-06","starting_balance_flag":1,"importedPayee":"CAFÉ ROMA"}""",
            """{"id":"g","account":"checking","amount":"text","date":"2026-03-06"}""",
            """{"id":"h","account":"checking","amount":-1,"date":"2026"}""",
            """{"account":"checking","amount":-1,"date":"2026-03-07"}""",
            """{"id":"i","account":"gone","amount":-1,"date":"2026-03-08","payee":"unknown","category":"missing","sortOrder":1}""",
            """{"id":"j","account":"checking","amount":-700,"date":"2026-03-09","category":"rent","$TRANSACTION_SORT_ORDER_FIELD":4.5}""",
            """{"id":"j","account":"savings","amount":-800,"date":"2026-03-09","category":"rent"}""",
        ).map(::json)

    private val unsent = mapOf("a" to true, "j" to false)

    @Test
    fun transactionsReadOneAtATimeAreTheRowsTheCardsReadBefore() {
        val budget = FormulaBudget(transactions, categories, groups, payees, accounts, emptyList(), "2026-03-20", unsent)

        assertEquals(transactions.filter { !it.reportParent() }.map(::reference), budget.transactions)
        assertEquals(
            transactions.mapNotNull { row -> row.text("schedule")?.let { Triple(row.text("id"), it, row.text("date").orEmpty()) } },
            budget.scheduled,
        )
        val sources = CountingSources(transactions, categories, groups, payees, accounts)
        val expected = countingBook(sources, emptyMap(), mapOf("brokerage" to "EUR"))
        val book = budget.forCounting(mapOf("brokerage" to "EUR"))
        assertEquals(expected.copy(transactions = referenceCounted()), book)
        assertEquals(referenceCounted(), book.transactions)
    }

    @Test
    fun namesAreLookedUpAsAMapWouldHoldThem() {
        val row = FormulaBudget(transactions, categories, groups, payees, accounts, emptyList(), "2026-03-20").transactions.first()

        assertEquals(
            mapOf(
                "account" to "Joint checking",
                "payee" to "Trader Joe's",
                "category" to "Groceries",
                "category_group" to "Living",
                "account_group" to null,
            ),
            row.names,
        )
        assertEquals(5, row.names.size)
        assertEquals(true, row.names.containsKey("payee"))
        assertEquals(false, row.names.containsKey("tag"))
        assertNull(row.names["tag"])
    }

    @Test
    fun aTransactionThatWaitsToSyncKeepsItsTransferStateForHypotheticalRows() {
        val budget = FormulaBudget(transactions, categories, groups, payees, accounts, emptyList(), "2026-03-20", unsent)

        assertEquals(true, budget.reportTransaction(json("""{"id":"a"}""")).transfer)
        assertEquals(false, budget.reportTransaction(json("""{"id":"j","transferId":"x"}""")).transfer)
        assertEquals(true, budget.reportTransaction(json("""{"id":"new","transfer_id":"x"}""")).transfer)
        assertEquals("Emergency fund", budget.transferAccount("toSavings")?.let { (it["name"] as JsonPrimitive).content })
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.reportParent() =
        (this["isParent"] as? JsonPrimitive)?.content == "true" || (this["is_parent"] as? JsonPrimitive)?.content == "true"

    private fun JsonObject.countedParent() =
        (this["isParent"] as? JsonPrimitive)?.content == "true" || (this["is_parent"] as? JsonPrimitive)?.content == "1"

    private fun reference(row: JsonObject): ReportTransaction {
        val account = row.text("account")
        val category = row.text("category")
        val group = categories.firstOrNull { it.text("id") == category }?.text("group_id")
        val accountRecord = accounts.firstOrNull { it.text("id") == account }
        val transferId = row.text("transferId") ?: row.text("transfer_id")
        val payee = row.text("payee")
        return ReportTransaction(
            account = account,
            amount =
                (row["amount"] as? JsonPrimitive)
                    ?.takeIf { !it.isString }
                    ?.content
                    ?.toDoubleOrNull()
                    ?.toLong() ?: 0L,
            date = row.text("date").orEmpty(),
            payee = payee,
            category = category,
            categoryGroup = group,
            notes = row.text("notes"),
            importedPayee = row.text("importedPayee") ?: row.text("imported_payee"),
            cleared = (row["cleared"] as? JsonPrimitive)?.content == "true",
            reconciled = (row["reconciled"] as? JsonPrimitive)?.content == "true",
            transfer = unsent[row.text("id")] ?: (transferId != null),
            parent = false,
            accountOffBudget = accountRecord?.let { (it["offbudget"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() },
            names =
                mapOf(
                    "account" to accountRecord?.text("name"),
                    "payee" to payees.firstOrNull { it.text("id") == payee }?.text("name"),
                    "category" to categories.firstOrNull { it.text("id") == category }?.text("name"),
                    "category_group" to groups.firstOrNull { it.text("id") == group }?.text("name"),
                    "account_group" to null,
                ),
            id = row.text("id"),
            transferId = transferId,
            sortOrder = (row[TRANSACTION_SORT_ORDER_FIELD] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0,
            startingBalance = (row["startingBalance"] as? JsonPrimitive)?.content == "true",
        )
    }

    private fun referenceCounted(): List<CountedTransaction> {
        val accountOf = transactions.mapNotNull { tx -> tx.text("id")?.let { id -> tx.text("account")?.let { id to it } } }.toMap()
        return transactions.mapNotNull { tx ->
            val id = tx.text("id") ?: return@mapNotNull null
            val date = tx.text("date")?.takeIf { it.length >= 10 } ?: return@mapNotNull null
            val amount = (tx["amount"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toLongOrNull() ?: return@mapNotNull null
            val payee = payees.firstOrNull { it.text("id") == tx.text("payee") }
            CountedTransaction(
                id = id,
                accountId = tx.text("account"),
                date = date.take(10),
                amountMinor = amount,
                categoryId = tx.text("category"),
                transferAccountId = payee?.text("transfer_acct") ?: (tx.text("transferId") ?: tx.text("transfer_id"))?.let(accountOf::get),
                isParent = tx.countedParent(),
                startingBalance =
                    (tx["startingBalance"] as? JsonPrimitive)?.content == "true" ||
                        (tx["starting_balance_flag"] as? JsonPrimitive)?.content == "1" ||
                        payee?.text("name") == "Starting Balance",
                payeeId = tx.text("payee"),
            )
        }
    }
}
