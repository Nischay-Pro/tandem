package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.store.BudgetDisplaySettings
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class ActualReaderOptionsTest {
    private fun fixtureDb(): ActualDatabase {
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/parity-envelope/budget.zip")).readBytes())
        val file = File.createTempFile("actual-options", ".sqlite").apply { writeBytes(entries.getValue("db.sqlite")) }
        file.deleteOnExit()
        return ActualDatabase(BundledSQLiteDriver().open(file.path))
    }

    @Test
    fun readsAccountGroupsAndCurrencyPreferences() {
        val db = fixtureDb()
        db.execute("INSERT INTO account_groups (id, name, sort_order, tombstone) VALUES ('g1', 'Everyday', 1, 0)")
        db.execute(
            "INSERT INTO preferences (id, value) VALUES ('flags.currency', 'true'), ('defaultCurrencyCode', 'EUR'), ('flags.formulaMode', 'false')",
        )
        val euro = ActualBudgetReader(db).read("2026-11-21")
        assertTrue("currency" in euro.displaySettings.enabledFlags)
        assertFalse("formulaMode" in euro.displaySettings.enabledFlags)
        assertFalse(euro.displaySettings.enabledFlags.any { it.startsWith("flags.") })
        assertEquals(JsonPrimitive("Everyday"), euro.records.single { it.type == "account-group" }.body["name"])
        assertEquals("EUR", euro.displaySettings.currencyCode)
        assertEquals("before", euro.displaySettings.currencySymbolPosition)
        assertEquals("comma-dot", euro.displaySettings.numberFormat)
        assertFalse(euro.displaySettings.currencySpaceBetweenAmountAndSymbol)
        db.execute(
            "INSERT INTO preferences (id, value) VALUES ('currencySymbolPosition', 'after'), ('currencySpaceBetweenAmountAndSymbol', 'true')",
        )
        val after = ActualBudgetReader(db).read("2026-11-21")
        assertEquals("after", after.displaySettings.currencySymbolPosition)
        assertTrue(after.displaySettings.currencySpaceBetweenAmountAndSymbol)
        val account =
            db
                .first(
                    "SELECT account FROM v_transactions WHERE amount > 0 AND starting_balance_flag = 0",
                )?.get("account") as String?
        if (account != null) {
            val movements = ActualBudgetReader(db).accountMovements(account)
            assertTrue(movements.isNotEmpty() && movements.all { it.amountMinor != 0L && Regex("""\d{4}-\d{2}-\d{2}""").matches(it.date) })
            assertEquals(movements.sortedBy { it.date }, movements)
        }
        val transfer =
            db.first(
                "SELECT t.account, p.transfer_acct AS other FROM v_transactions t JOIN payees p ON p.id = t.payee WHERE p.transfer_acct IS NOT NULL",
            )
        if (transfer != null) {
            assertTrue(
                ActualBudgetReader(db).accountMovements(transfer["account"] as String).any { it.otherAccountId == transfer["other"] },
            )
        }
        assertEquals(emptyList(), ActualBudgetReader(db).accountMovements("missing"))
        assertNull(ActualBudgetReader(db).accountStartDate("missing"))
        if (account != null) {
            val start = ActualBudgetReader(db).accountStartDate(account)!!
            assertTrue(ActualBudgetReader(db).accountMovements(account).all { it.date >= start })
        }
        val id = db.first("SELECT id FROM transactions WHERE isParent = 0 AND tombstone = 0")!!["id"] as String
        db.execute("UPDATE transactions SET notes = 'Lunch, with \"Sam\"', reconciled = 1, cleared = 1 WHERE id = ?", id)
        val other = db.first("SELECT id FROM transactions WHERE isParent = 0 AND tombstone = 0 AND id != ?", id)?.get("id")
        if (other != null) db.execute("UPDATE transactions SET cleared = 1, reconciled = 0 WHERE id = ?", other)
        db.execute("UPDATE transactions SET cleared = 0, reconciled = 0 WHERE id NOT IN (?, ?) AND isParent = 0", id, other)
        db.execute("UPDATE transactions SET amount = -1234 WHERE id = ?", id)
        val csv = ActualBudgetReader(db).exportCsv("2000-01-01", "2099-12-31")
        assertTrue(csv.startsWith("Date,Account,Payee,Category,Amount,Notes,Status\n"))
        assertTrue(""""Lunch, with ""Sam"""""" in csv)
        assertTrue(",-12.34," in csv && "Reconciled" in csv)
        assertTrue("Cleared" in csv.replace("Reconciled", "") || other == null)
        assertTrue("Not cleared" in csv || db.first("SELECT count(*) AS n FROM v_transactions")!!["n"] == 2L)
        db.close()
    }

    @Test
    fun readsTheFirstDayOfTheWeek() {
        val db = fixtureDb()
        assertEquals(0, ActualBudgetReader(db).read("2026-11-21").displaySettings.firstDayOfWeekIdx)
        db.execute("INSERT INTO preferences (id, value) VALUES ('firstDayOfWeekIdx', '1')")
        assertEquals(1, ActualBudgetReader(db).read("2026-11-21").displaySettings.firstDayOfWeekIdx)
        db.execute("UPDATE preferences SET value = '7' WHERE id = 'firstDayOfWeekIdx'")
        assertEquals(0, ActualBudgetReader(db).read("2026-11-21").displaySettings.firstDayOfWeekIdx)
        db.close()
    }

    @Test
    fun anAccountStartsAtItsStartingBalance() {
        val db = fixtureDb()
        val row = db.first("SELECT id, acct FROM transactions WHERE isParent = 0 AND tombstone = 0 AND amount != 0")!!
        val account = row["acct"] as String
        db.execute("UPDATE transactions SET starting_balance_flag = 1, date = 19000101 WHERE id = ?", row["id"])
        val reader = ActualBudgetReader(db)
        assertEquals("1900-01-01", reader.accountStartDate(account))
        assertTrue(reader.accountMovements(account).none { it.date == "1900-01-01" })
        db.close()
    }

    @Test
    fun currencyDisplayMatchesActualsCurrencyTable() {
        val db = fixtureDb()
        db.execute("INSERT INTO preferences (id, value) VALUES ('flags.currency', 'true')")

        fun settings(code: String): BudgetDisplaySettings {
            db.execute("INSERT OR REPLACE INTO preferences (id, value) VALUES ('defaultCurrencyCode', ?)", code)
            return ActualBudgetReader(db).read("2026-11-21").displaySettings
        }
        val norway = settings("NOK")
        assertEquals(
            listOf("NOK", "kr", "comma-dot", "before"),
            listOf(norway.currencyCode, norway.currencySymbol, norway.numberFormat, norway.currencySymbolPosition),
        )
        assertEquals(2, norway.currencyFractionDigits)
        assertEquals("CHF", settings("CHF").currencySymbol)
        assertEquals(listOf("R", "before"), settings("ZAR").let { listOf(it.currencySymbol, it.currencySymbolPosition) })
        assertEquals("TSh", settings("TZS").currencySymbol)
        assertEquals(listOf("৳", "comma-dot"), settings("BDT").let { listOf(it.currencySymbol, it.numberFormat) })
        assertEquals(0, settings("JPY").currencyFractionDigits)
        assertEquals(0, settings("KRW").currencyFractionDigits)
        val unknown = settings("XYZ")
        assertEquals(listOf("", ""), listOf(unknown.currencyCode, unknown.currencySymbol))
        assertEquals(2, unknown.currencyFractionDigits)
        db.close()
    }

    @Test
    fun displaySettingsReadThePreferencesAsActualsUseFormatDoes() {
        val none = budgetDisplaySettings(emptyMap())
        assertEquals(
            listOf("", "", "comma-dot", "before"),
            listOf(none.currencyCode, none.currencySymbol, none.numberFormat, none.currencySymbolPosition),
        )
        assertFalse(none.hideFraction || none.currencySpaceBetweenAmountAndSymbol)
        val euro =
            budgetDisplaySettings(
                mapOf(
                    "flags.currency" to "false",
                    "defaultCurrencyCode" to "EUR",
                    "numberFormat" to "dot-comma",
                    "hideFraction" to "true",
                    "currencySymbolPosition" to "after",
                    "currencySpaceBetweenAmountAndSymbol" to "true",
                ),
            )
        assertEquals(
            listOf("EUR", "€", "dot-comma", "after"),
            listOf(euro.currencyCode, euro.currencySymbol, euro.numberFormat, euro.currencySymbolPosition),
        )
        assertTrue(euro.hideFraction && euro.currencySpaceBetweenAmountAndSymbol)
        val odd = budgetDisplaySettings(mapOf("defaultCurrencyCode" to "eur", "numberFormat" to "dots", "currencySymbolPosition" to "left"))
        assertEquals(listOf("", "comma-dot", "before"), listOf(odd.currencyCode, odd.numberFormat, odd.currencySymbolPosition))
    }

    @Test
    fun anotherCurrencyKeepsTheBudgetsNumberFormatWithActualsPlacementForIt() {
        val budget = budgetDisplaySettings(mapOf("defaultCurrencyCode" to "USD", "numberFormat" to "dot-comma", "hideFraction" to "true"))
        assertEquals(budget, budget.forCurrency("USD"))
        val euro = budget.forCurrency("EUR")
        assertEquals(
            listOf("EUR", "€", "after", "dot-comma"),
            listOf(euro.currencyCode, euro.currencySymbol, euro.currencySymbolPosition, euro.numberFormat),
        )
        assertTrue(euro.currencySpaceBetweenAmountAndSymbol && euro.hideFraction)
        val franc = budget.forCurrency("CHF")
        assertEquals(listOf("before", "true"), listOf(franc.currencySymbolPosition, franc.currencySpaceBetweenAmountAndSymbol.toString()))
        val pound = budget.forCurrency("GBP")
        assertEquals(
            listOf("£", "before", "false"),
            listOf(pound.currencySymbol, pound.currencySymbolPosition, pound.currencySpaceBetweenAmountAndSymbol.toString()),
        )
        val noBudget: BudgetDisplaySettings? = null
        val yen = noBudget.forCurrency("JPY")
        assertEquals(listOf("¥", "0", "comma-dot"), listOf(yen.currencySymbol, yen.currencyFractionDigits.toString(), yen.numberFormat))
        val unknown = noBudget.forCurrency("XAU")
        assertEquals(
            listOf("XAU", "before", "true"),
            listOf(unknown.currencySymbol, unknown.currencySymbolPosition, unknown.currencySpaceBetweenAmountAndSymbol.toString()),
        )
    }

    @Test
    fun exportNeutralisesFormulaTextButKeepsNegativeAmountsNumeric() {
        val db = fixtureDb()
        val row =
            db.first(
                "SELECT id, acct, description AS payee FROM transactions WHERE isParent = 0 AND tombstone = 0 AND description IS NOT NULL",
            )!!
        val id = row["id"] as String
        db.execute("UPDATE transactions SET notes = '=HYPERLINK(\"http://x\")', amount = -1234 WHERE id = ?", id)
        db.execute("UPDATE accounts SET name = '@SUM(A1)' WHERE id = ?", row["acct"])
        db.execute("UPDATE payees SET name = '+1+1' WHERE id = ?", row["payee"])
        db.execute("UPDATE transactions SET notes = '\tcmd' WHERE id != ? AND isParent = 0 AND tombstone = 0", id)
        val csv = ActualBudgetReader(db).exportCsv("2000-01-01", "2099-12-31")
        val line = csv.lines().single { "HYPERLINK" in it }
        assertTrue("'@SUM(A1),'+1+1," in line, line)
        assertTrue(""",-12.34,"'=HYPERLINK(""http://x"")",""" in line, line)
        assertTrue(csv.lines().none { it.split(",").any { cell -> cell.startsWith("=") || cell.startsWith("@") || cell.startsWith("\t") } })
        db.close()
    }

    @Test
    fun emptyBudgetsStartFromTheCurrentMonth() {
        val db = fixtureDb()
        db.execute("DELETE FROM transactions")
        val months =
            ActualBudgetReader(db)
                .read("2026-11-21")
                .records
                .filter { it.type == "budget-month" }
                .map { it.id }
        assertEquals("2026-08", months.first())
        assertEquals("2027-10", months.last())
        db.close()
    }

    @Test
    fun rulesFollowActualValidation() {
        fun row(
            conditions: String?,
            actions: String? = """[{"op":"set","field":"notes","value":"x"}]""",
            stage: String? = null,
            op: String? = "and",
        ) = mapOf("id" to "r", "stage" to stage, "conditions_op" to op, "conditions" to conditions, "actions" to actions)
        val mappings = mapOf("old" to "new")
        val loaded =
            ActualRules
                .load(
                    listOf(
                        row(
                            """[{"op":"oneOf","field":"description","value":["old","new","x"]},{"op":"contains","field":"imported_description","value":"a","options":{"x":1}},{"op":"matches","field":"description","value":"o.*"}]""",
                            """[{"op":"set-split-amount","value":5,"options":{"splitIndex":1}},{"op":"append-notes","value":"n"},{"op":"delete-transaction"},{"op":"set","field":"category","value":"old"}]""",
                            stage = "modify",
                            op = null,
                        ),
                    ),
                    mappings,
                ).single()
        assertEquals(JsonPrimitive("pre"), loaded["stage"])
        assertTrue("conditionsOp" !in loaded)
        val conditions = loaded.getValue("conditions").jsonArray.map { it.jsonObject }
        assertEquals("""["new","x"]""", conditions[0].getValue("value").toString())
        assertEquals(JsonPrimitive("imported_payee"), conditions[1]["field"])
        val actions = loaded.getValue("actions").jsonArray.map { it.jsonObject }
        assertEquals(listOf("number", "id", null, "id"), actions.map { (it["type"] as JsonPrimitive?)?.content })
        assertEquals(JsonPrimitive("new"), actions[3]["value"])
        assertEquals(
            0,
            ActualRules
                .load(
                    listOf(
                        row(null),
                        row("not json"),
                        row("[1]"),
                        row("""[{"op":"is","field":"nope","value":1}]"""),
                        row("""[{"op":"onBudget","field":"payee","value":"a"}]"""),
                        row("""[{"field":"payee","value":"a"}]"""),
                        row("""[{"op":"is","field":"amount","value":null}]"""),
                        row("""[{"op":"oneOf","field":"payee","value":"a"}]"""),
                        row("[]", """[{"op":"explode"}]"""),
                        row("[]", """[{"op":"set","field":"nope","value":1}]"""),
                        row("[]", """[{"op":"set","field":"account","value":""}]"""),
                    ),
                    mappings,
                ).size,
        )
    }
}
