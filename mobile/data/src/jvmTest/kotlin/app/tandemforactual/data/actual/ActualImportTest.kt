package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

class ActualImportTest {
    private fun resource(name: String) = checkNotNull(javaClass.getResource("/actual/import-parity/$name")).readBytes()

    private fun fixture(): Pair<ActualDatabase, ActualWriter> {
        val file =
            File
                .createTempFile(
                    "import",
                    ".sqlite",
                ).apply { writeBytes(ZipArchive.read(resource("budget.zip")).getValue("db.sqlite")) }
        file.deleteOnExit()
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        val store = ActualMessageStore(db)
        val clock = store.loadClock()
        val server = SyncProtocol.decodeResponse(resource("sync-response.bin"))
        runBlocking {
            ActualSyncEngine(store, { r -> SyncResponse(server.messages.filter { it.timestamp > r.since }, server.merkle) }, "g", "f") {
                System.currentTimeMillis()
            }.fullSync(clock, null)
        }
        return db to ActualWriter(store, clock, System::currentTimeMillis) { UUID.randomUUID().toString() }
    }

    private fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull

    @Test
    fun aStatementRowMatchesATransactionAnEarlierVersionAddedAndGivesItTheBanksId() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        val tandemId = "tandem:${UUID.randomUUID()}"
        ActualTransactions(writer).addTransactions(
            account,
            listOf(mapOf("date" to "2026-10-02", "amount" to -5_555L, "payee_name" to "Bakery", "imported_id" to tandemId)),
            runTransfers = false,
        )
        val import = ActualImport(writer)
        val row = ImportRow(date = "2026-10-03", amount = -5_555, payeeName = "BAKERY 123", importedId = "bank-bakery-1")

        assertEquals(listOf(ImportOutcome.UPDATE), import.reconcile(account, listOf(row)).outcomes)
        assertEquals(
            listOf("bank-bakery-1"),
            db.query("SELECT imported_id FROM v_transactions WHERE amount = -5555 AND account = ?", account).map { it["imported_id"] },
        )
        assertEquals(listOf(ImportOutcome.UNCHANGED), import.reconcile(account, listOf(row)).outcomes)
    }

    @Test
    fun aRowWithoutAnIdKeepsTheBankIdOfTheTransactionItMatches() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        ActualTransactions(writer).addTransactions(
            account,
            listOf(mapOf("date" to "2026-10-02", "amount" to -6_543L, "payee_name" to "Grocer", "imported_id" to "bank-grocer-1")),
            runTransfers = false,
        )
        val row = ImportRow(date = "2026-10-03", amount = -6_543, payeeName = "Grocer", notes = "from csv")

        assertEquals(listOf(ImportOutcome.UPDATE), ActualImport(writer).reconcile(account, listOf(row)).outcomes)
        assertEquals(
            listOf("bank-grocer-1"),
            db.query("SELECT imported_id FROM v_transactions WHERE amount = -6543 AND account = ?", account).map { it["imported_id"] },
        )
    }

    // Actual's `sync.test.ts` cases for overlapping imports (#9911).
    @Test
    fun aSecondPurchaseStaysSeparateAfterAnImportWithoutItsBankId() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        val import = ActualImport(writer)
        val purchase = ImportRow(date = "2026-04-05", amount = -1_234, payeeName = "Grocer")

        import.reconcile(account, listOf(purchase.copy(importedId = "bank-A")))
        import.reconcile(account, listOf(purchase))
        import.reconcile(account, listOf(purchase.copy(importedId = "bank-B")))

        assertEquals(
            listOf("bank-A", "bank-B"),
            db
                .query("SELECT imported_id FROM v_transactions WHERE amount = -1234 AND account = ? ORDER BY imported_id", account)
                .map { it["imported_id"] },
        )
    }

    @Test
    fun rowsWithDifferentBankIdsAreNeverMerged() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        val import = ActualImport(writer)

        import.reconcile(account, listOf(ImportRow("2026-04-05", -1_239, "Acme Inc.", importedId = "bank-first")))
        import.reconcile(account, listOf(ImportRow("2026-04-06", -1_239, "Acme Inc.", importedId = "bank-second")))

        assertEquals(
            listOf("bank-first", "bank-second"),
            db
                .query("SELECT imported_id FROM v_transactions WHERE amount = -1239 AND account = ? ORDER BY imported_id", account)
                .map { it["imported_id"] },
        )
    }

    @Test
    fun previewingAnImportCreatesNoPayeeARuleNames() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        db.execute(
            "INSERT INTO rules (id, stage, conditions, actions, conditions_op, tombstone) VALUES ('rename', NULL, ?, ?, 'and', 0)",
            """[{"op":"is","field":"amount","value":-3210}]""",
            """[{"op":"set","field":"payee_name","value":"Renamed Shop"}]""",
        )
        val rows = listOf(ImportRow(date = "2026-10-01", amount = -3_210, payeeName = "Shop", importedId = "bank-rename-1"))

        fun payees() = db.first("SELECT COUNT(*) AS n FROM payees WHERE name = 'Renamed Shop' AND tombstone = 0")!!["n"]
        val crdt = db.first("SELECT COUNT(*) AS n FROM messages_crdt")!!["n"]
        assertEquals(listOf(ImportOutcome.ADD), ActualImport(writer).reconcile(account, rows, preview = true).outcomes)
        assertEquals(0L, payees())
        assertEquals(crdt, db.first("SELECT COUNT(*) AS n FROM messages_crdt")!!["n"])
        assertEquals(listOf(ImportOutcome.ADD), ActualImport(writer).reconcile(account, rows).outcomes)
        assertEquals(1L, payees())
    }

    @Test
    fun offBudgetTransactionsNeverKeepACategory() {
        val (db, writer) = fixture()
        val transactions = ActualTransactions(writer)
        val checking = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        val brokerage = ActualBudgetEdits(writer, { "2026-11-21" }).createAccount("Brokerage", true, null)
        val category = db.first("SELECT id FROM categories WHERE tombstone = 0")!!["id"] as String

        fun add(account: String) =
            transactions.addTransactions(account, listOf(mapOf("date" to "2026-10-04", "amount" to -100L)), false).single()

        fun categoryOf(id: String) = db.first("SELECT category FROM v_transactions WHERE id = ?", id)!!["category"]
        val off = add(brokerage)
        val on = add(checking)
        transactions.batchUpdate(updated = listOf(mapOf("id" to off, "category" to category), mapOf("id" to on, "category" to category)))
        assertEquals(null, categoryOf(off))
        assertEquals(category, categoryOf(on))
    }

    @Test
    fun aTransferBetweenOnBudgetAccountsDropsItsCategoryWhenOneFlagIsUnset() {
        val (db, writer) = fixture()
        val checking = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        val savings = ActualBudgetEdits(writer, { "2026-11-21" }).createAccount("Savings", false, null)
        db.execute("UPDATE accounts SET offbudget = NULL WHERE id = ?", checking)
        val category = db.first("SELECT id FROM categories WHERE tombstone = 0")!!["id"]
        val toSavings = db.first("SELECT id FROM payees WHERE transfer_acct = ?", savings)!!["id"]
        val id = UUID.randomUUID().toString()
        ActualTransactions(writer).batchUpdate(
            added =
                listOf(
                    mapOf(
                        "id" to id,
                        "account" to checking,
                        "amount" to -500L,
                        "payee" to toSavings,
                        "category" to category,
                        "date" to "2026-10-05",
                    ),
                ),
        )
        assertEquals(null, db.first("SELECT category FROM v_transactions WHERE id = ?", id)!!["category"])
    }

    @Test
    fun rulesThatSplitOrDeleteANewRowApplyLikeAddingIt() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String

        fun rule(
            amount: Long,
            actions: String,
        ) = db.execute(
            "INSERT INTO rules (id, stage, conditions, actions, conditions_op, tombstone) VALUES (?, NULL, ?, ?, 'and', 0)",
            UUID.randomUUID().toString(),
            """[{"op":"is","field":"amount","value":$amount}]""",
            actions,
        )
        rule(-9_000, """[{"op":"set-split-amount","value":-4000,"options":{"splitIndex":1,"method":"fixed-amount"}}]""")
        rule(-7_000, """[{"op":"delete-transaction"}]""")

        val result =
            ActualImport(writer).reconcile(
                account,
                listOf(
                    ImportRow(date = "2026-10-01", amount = -9_000, payeeName = "Split Shop", importedId = "bank-split-1"),
                    ImportRow(date = "2026-10-01", amount = -7_000, payeeName = "Ignored Shop", importedId = "bank-delete-1"),
                ),
            )

        assertEquals(listOf(ImportOutcome.ADD, ImportOutcome.UNCHANGED), result.outcomes)
        val parent = db.first("SELECT id, is_parent FROM v_transactions WHERE imported_id = 'bank-split-1'")!!
        assertEquals(listOf(parent["id"]), result.added)
        assertEquals(1L, parent["is_parent"])
        assertEquals(
            listOf(-4_000L),
            db.query("SELECT amount FROM v_transactions WHERE parent_id = ?", parent["id"]).map { (it["amount"] as Number).toLong() },
        )
        assertEquals(0L, db.first("SELECT COUNT(*) AS n FROM transactions WHERE financial_id = 'bank-delete-1'")!!["n"])
    }

    @Test
    fun updatingDatesMovesTheMatchedTransactionAndKeepsSyncing() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        val import = ActualImport(writer)

        fun row(date: String) = ImportRow(date = date, amount = -4_321, payeeName = "Corner Shop", importedId = "bank-date-1")

        fun storedDate() =
            db.first("SELECT date FROM v_transactions WHERE imported_id = 'bank-date-1'")!!["date"].let {
                ActualMonths.dateString((it as Number).toLong())
            }

        import.reconcile(account, listOf(row("2026-10-01")))
        val moved = import.reconcile(account, listOf(row("2026-10-03")), updateDates = true)
        assertEquals(listOf(ImportOutcome.UPDATE), moved.outcomes)
        assertEquals("2026-10-03", storedDate())

        assertEquals(listOf(ImportOutcome.UNCHANGED), import.reconcile(account, listOf(row("2026-10-03")), updateDates = true).outcomes)
        assertEquals(listOf(ImportOutcome.UNCHANGED), import.reconcile(account, listOf(row("2026-10-05"))).outcomes)
        assertEquals("2026-10-03", storedDate())
    }

    @Test
    fun importsLikeActual() {
        val cases = Json.parseToJsonElement(resource("import-cases.json").decodeToString()).jsonObject
        val rows = importRows(cases)
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        val import = ActualImport(writer)
        val preview = import.reconcile(account, rows, preview = true)
        assertEquals(cases.firstRun("added"), preview.added.size)
        assertEquals(
            listOf(
                ImportOutcome.UPDATE,
                ImportOutcome.UPDATE,
                ImportOutcome.UPDATE,
                ImportOutcome.RECONCILED,
                ImportOutcome.ADD,
                ImportOutcome.ADD,
                ImportOutcome.ADD,
            ),
            preview.outcomes,
        )
        assertEquals(4L, db.first("SELECT COUNT(*) AS n FROM v_transactions WHERE amount < 0")!!["n"])
        val first = import.reconcile(account, rows)
        assertEquals(cases.firstRun("added"), first.added.size)
        assertEquals(cases.firstRun("updated"), first.updated.size)
        val again = import.reconcile(account, rows)
        assertEquals(0, again.added.size)
        assertEquals(0, again.updated.size)

        assertEquals(expectedTransactions(cases), storedTransactions(db, account))
    }

    @Test
    fun clearingASplitParentClearsItsChildren() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        ActualTransactions(writer).addTransactions(
            account,
            listOf(
                mapOf(
                    "date" to "2026-11-15",
                    "amount" to -3_000L,
                    "imported_id" to "split-1",
                    "cleared" to false,
                    "subtransactions" to listOf(mapOf("amount" to -1_000L), mapOf("amount" to -2_000L)),
                ),
            ),
            runTransfers = true,
        )
        val result =
            ActualBudgetEdits(writer, {
                "2026-11-21"
            }).importTransactions(account, listOf(ImportRow("2026-11-15", -3_000, "Split shop", importedId = "split-1", cleared = true)))
        assertEquals(3, result.updated.size)
        assertEquals(
            listOf(
                1L,
                1L,
            ),
            db.query("SELECT cleared FROM v_transactions WHERE parent_id IS NOT NULL AND account = ?", account).map {
                it["cleared"]
            },
        )
    }

    @Test
    fun reviewedRowsOnlyPairWithTheChosenTransactionOrAddNew() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        val transactions = ActualTransactions(writer)
        transactions.addTransactions(
            account,
            listOf(
                mapOf("date" to "2026-10-02", "amount" to -1_200L, "payee_name" to "Uber", "imported_id" to "bank-sync-uber"),
                mapOf("date" to "2026-10-02", "amount" to -1_200L, "payee_name" to "Uber"),
            ),
            runTransfers = false,
        )
        val ledger = ActualImport(writer).ledger(account, "2026-10-01", "2026-10-03").filter { it.amount == -1_200L }
        assertEquals(2, ledger.size)
        assertEquals(listOf("Uber", "Uber"), ledger.map { it.payeeName })
        val synced = ledger.first { it.importedId == "bank-sync-uber" }

        val result =
            ActualImport(writer).reconcile(
                account,
                listOf(
                    ImportRow("2026-10-02", -1_200, "UBER TRIP", importedId = "tandem-import-a-1", cleared = true, matchId = synced.id),
                    ImportRow("2026-10-02", -1_200, "UBER TRIP", importedId = "tandem-import-a-2"),
                    ImportRow("2026-10-02", -1_200, "UBER TRIP", importedId = "tandem-import-a-3", matchId = "deleted-meanwhile"),
                ),
                reviewed = true,
            )

        assertEquals(listOf(ImportOutcome.UPDATE, ImportOutcome.ADD, ImportOutcome.UNCHANGED), result.outcomes)
        val after = ActualImport(writer).ledger(account, "2026-10-02", "2026-10-02").filter { it.amount == -1_200L }
        assertEquals(3, after.size)
        assertEquals("bank-sync-uber", after.first { it.id == synced.id }.importedId)
        assertEquals(true, after.first { it.id == synced.id }.cleared)
        assertEquals("Uber Trip", after.first { it.id == synced.id }.importedPayee)
        assertEquals(false, after.first { it.id == synced.id }.reconciled)
        assertEquals(1, after.count { it.importedId == "tandem-import-a-2" })
    }

    @Test
    fun theLedgerSaysWhatFileOrBankSyncEachTransactionCameFrom() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String

        fun add(fields: Map<String, Any?>) =
            ActualTransactions(writer)
                .addTransactions(account, listOf(mapOf("date" to "2026-10-05", "amount" to -7_777L) + fields), runTransfers = false)
                .single()
        val typed = add(emptyMap())
        val locked = add(mapOf("reconciled" to true))
        val synced = add(mapOf("raw_synced_data" to "{}"))
        val rows =
            listOf(
                ImportRow("2026-10-07", -7_777, "SHOP ONE", cleared = true, matchId = typed),
                ImportRow("2026-10-08", -7_777, "SHOP TWO", matchId = locked),
                ImportRow("2026-10-09", -8_888, "SHOP NEW", cleared = true),
                ImportRow("2026-10-09", -9_999, "GONE", matchId = "missing"),
            )
        val result = ActualBudgetEdits(writer, { "2026-11-21" }).importTransactions(account, rows, reviewed = true)

        assertEquals(
            listOf(ImportOutcome.UPDATE, ImportOutcome.RECONCILED, ImportOutcome.ADD, ImportOutcome.UNCHANGED),
            result.outcomes,
        )
        val ledger = ActualImport(writer).ledger(account, "2026-10-05", "2026-10-09").associateBy { it.id }
        assertEquals(
            listOf("2026-10-07", -7_777L, "SHOP ONE"),
            ledger.getValue(typed).let { listOf(it.fileDate, it.fileAmount, it.filePayee) },
        )
        assertEquals(
            listOf("2026-10-08", -7_777L, "SHOP TWO"),
            ledger.getValue(locked).let { listOf(it.fileDate, it.fileAmount, it.filePayee) },
        )
        assertEquals(
            listOf("2026-10-09", -8_888L, "SHOP NEW"),
            ledger.getValue(result.added.single()).let {
                listOf(it.fileDate, it.fileAmount, it.filePayee)
            },
        )
        assertEquals(listOf(null, null, null), ledger.getValue(synced).let { listOf(it.fileDate, it.fileAmount, it.filePayee) })
        assertEquals(listOf(synced), ledger.values.filter { it.bankSynced }.map { it.id })
    }

    @Test
    fun undoingOrUnclearingAnImportForgetsWhatTheFileSaid() {
        val (db, writer) = fixture()
        val account = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String

        fun read(date: String): String {
            val typed = mapOf("date" to "2026-10-05", "amount" to -7_777L, "cleared" to true)
            val id = ActualTransactions(writer).addTransactions(account, listOf(typed), runTransfers = false).single()
            val row = ImportRow(date, -7_777, "SHOP", cleared = true, matchId = id)
            Thread.sleep(2)
            ActualBudgetEdits(writer, { "2026-11-21" }).importTransactions(account, listOf(row), reviewed = true)
            return id
        }

        fun fileDate(id: String) = ActualImport(writer).ledger(account, "2026-10-05", "2026-10-05").single { it.id == id }.fileDate
        val undone = read("2026-10-07")
        assertEquals("2026-10-07", fileDate(undone))
        val history = ActualChangeHistory(writer)
        history.undo(history.recent().first { set -> set.rows.any { it.row == undone } })
        assertEquals(null, fileDate(undone))

        val uncleared = read("2026-10-08")
        ActualTransactions(writer).update(uncleared, mapOf("cleared" to false))
        assertEquals(null, fileDate(uncleared))
        ActualTransactions(writer).update(uncleared, mapOf("cleared" to true))
        assertEquals("2026-10-08", fileDate(uncleared))
    }

    @Test
    fun titleCasesLikeActual() {
        assertEquals("The Lord of the Rings Shop", ActualImport.titleCase("the lord of the rings shop"))
        assertEquals("Acme Payroll (API)", ActualImport.titleCase("ACME PAYROLL (API)"))
        assertEquals("Shop - For You", ActualImport.titleCase("shop - for you"))
        assertEquals("GitHub Sponsors", ActualImport.titleCase("github sponsors"))
        assertEquals("Mcdonald's", ActualImport.titleCase("McDonald's"))
    }

    @Test
    fun titleCasesTheNamesActualsOwnImportChanged() {
        val actual =
            mapOf(
                "Imp A" to "Imp a",
                "ABC Corp" to "Abc Corp",
                "mr x" to "Mr X",
                "AT&T" to "At&T",
                "O'BRIEN & SONS LTD" to "O'brien & Sons Ltd",
                "PAYPAL *STEAM GAMES" to "Paypal *Steam Games",
                "amazon.com/bill" to "Amazon.Com/Bill",
                "TO THE STORE" to "To the Store",
                "7-ELEVEN" to "7-Eleven",
                "USPS" to "Usps",
                "Dr. pepper" to "Dr. Pepper",
                "x of y" to "X of Y",
            )
        actual.forEach { (name, expected) -> assertEquals(expected, ActualImport.titleCase(name), name) }
    }

    @Test
    fun datesAddAcrossMonthsAndYears() {
        assertEquals("2027-01-03", ActualDates.addDays("2026-12-27", 7))
        assertEquals("2024-02-29", ActualDates.addDays("2024-03-07", -7))
        assertEquals(1L, ActualDates.dayNumber(19700102) - ActualDates.dayNumber(19700101))
        assertEquals(20261121L, ActualDates.toInt("2026-11-21"))
    }

    private fun importRows(cases: JsonObject) =
        cases.getValue("rows").jsonArray.map {
            val row = it.jsonObject
            ImportRow(
                date = row.text("date")!!,
                amount = row.getValue("amount").jsonPrimitive.long,
                payeeName = row.text("payee_name"),
                notes = row.text("notes"),
                importedId = row.text("imported_id"),
                cleared = (row["cleared"] as? JsonPrimitive)?.booleanOrNull,
            )
        }

    private fun JsonObject.firstRun(count: String) =
        getValue("first")
            .jsonObject
            .getValue(count)
            .jsonPrimitive.int

    private fun storedTransactions(
        db: ActualDatabase,
        account: String,
    ) = db
        .query(
            "SELECT t.date, t.amount, p.name AS payee, t.notes, t.imported_id, t.imported_payee, t.cleared, t.reconciled " +
                "FROM v_transactions t LEFT JOIN payees p ON p.id = t.payee WHERE t.account = ?",
            account,
        ).map { row ->
            listOf(
                ActualMonths.dateString((row["date"] as Number).toLong()),
                (row["amount"] as Number).toLong(),
                row["payee"],
                row["notes"],
                row["imported_id"],
                row["imported_payee"],
                row["cleared"] == 1L,
                row["reconciled"] == 1L,
            )
        }.sortedBy { "${it[0]}${it[1]}${it[2]}" }

    private fun expectedTransactions(cases: JsonObject) =
        cases
            .getValue("transactions")
            .jsonArray
            .map {
                val t = it.jsonObject
                listOf(
                    t.text("date"),
                    t.getValue("amount").jsonPrimitive.long,
                    t.text("payee"),
                    t.text("notes"),
                    t.text("imported_id"),
                    t.text("imported_payee"),
                    t["cleared"] != JsonNull && t.getValue("cleared").jsonPrimitive.booleanOrNull == true,
                    t["reconciled"] != JsonNull && t.getValue("reconciled").jsonPrimitive.booleanOrNull == true,
                )
            }.sortedBy { "${it[0]}${it[1]}${it[2]}" }
}
