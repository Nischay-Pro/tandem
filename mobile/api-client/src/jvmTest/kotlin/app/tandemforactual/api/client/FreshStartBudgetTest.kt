@file:Suppress("LongMethod")

package app.tandemforactual.api.client

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.database.ActualBudgetFiles
import java.io.File
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class FreshStartBudgetTest {
    private val date = "2026-11-21"

    private suspend fun signedIn(
        server: FakeActualServer,
        files: ActualBudgetFiles,
    ) = TandemApiClient(http = server.http, budgetFiles = files, today = { date }).also {
        it.signInWithPassword("https://budget.example", "test", "Phone")
    }

    private fun openTempDb(bytes: ByteArray): Pair<ActualDatabase, File> {
        val file = createTempFile(suffix = ".sqlite").toFile().apply { writeBytes(bytes) }
        return ActualDatabase(BundledSQLiteDriver().open(file.path)) to file
    }

    private fun seedRichBudget(
        db: ActualDatabase,
        includeExtraTables: Boolean = true,
    ) {
        db.transaction {
            db.execute(
                "INSERT INTO category_groups (id, name, is_income, sort_order, hidden, tombstone) VALUES ('g-exp', 'Bills', 0, 1, 0, 0)",
            )
            db.execute(
                "INSERT INTO category_groups (id, name, is_income, sort_order, hidden, tombstone) VALUES ('g-inc', 'Income', 1, 2, 0, 0)",
            )
            db.execute(
                "INSERT INTO categories (id, name, is_income, cat_group, sort_order, hidden, tombstone) " +
                    "VALUES ('c-rent', 'Rent', 0, 'g-exp', 1, 0, 0)",
            )
            db.execute("INSERT INTO category_mapping (id, transferId) VALUES ('c-rent', 'c-rent')")
            db.execute(
                "INSERT INTO categories (id, name, is_income, cat_group, sort_order, hidden, tombstone) " +
                    "VALUES ('c-start', 'Starting Balances', 1, 'g-inc', 1, 0, 0)",
            )
            db.execute("INSERT INTO category_mapping (id, transferId) VALUES ('c-start', 'c-start')")

            // Open on-budget, open off-budget, zero-balance open, and closed accounts
            db.execute(
                "INSERT INTO accounts (id, name, offbudget, closed, tombstone, bank, account_id, " +
                    "balance_current, balance_available, balance_limit, account_sync_source, " +
                    "bank_sync_status, last_sync, last_reconciled) " +
                    "VALUES ('a-chk', 'Checking', 0, 0, 0, 'b-1', 'ext-1', 1000, 900, 5000, " +
                    "'simplefin', 'ok', '2026-11-20', '2026-11-19')",
            )
            db.execute("INSERT INTO accounts (id, name, offbudget, closed, tombstone) VALUES ('a-inv', '401k', 1, 0, 0)")
            db.execute("INSERT INTO accounts (id, name, offbudget, closed, tombstone) VALUES ('a-zero', 'Empty', 0, 0, 0)")
            db.execute("INSERT INTO accounts (id, name, offbudget, closed, tombstone) VALUES ('a-old', 'Old Card', 0, 1, 0)")

            // Payees: normal + transfer payees for open and closed accounts
            db.execute("INSERT INTO payees (id, name, tombstone) VALUES ('p-shop', 'Corner Shop', 0)")
            db.execute("INSERT INTO payee_mapping (id, targetId) VALUES ('p-shop', 'p-shop')")
            db.execute("INSERT INTO payees (id, name, transfer_acct, tombstone) VALUES ('p-t-chk', '', 'a-chk', 0)")
            db.execute("INSERT INTO payee_mapping (id, targetId) VALUES ('p-t-chk', 'p-t-chk')")
            db.execute("INSERT INTO payees (id, name, transfer_acct, tombstone) VALUES ('p-t-old', '', 'a-old', 0)")
            db.execute("INSERT INTO payee_mapping (id, targetId) VALUES ('p-t-old', 'p-t-old')")

            // Split parent (non-zero amount that must NOT be double counted!) + 2 children
            db.execute(
                "INSERT INTO transactions (id, isParent, isChild, acct, amount, date, cleared, tombstone) " +
                    "VALUES ('t-parent', 1, 0, 'a-chk', 50000, 20261001, 1, 0)",
            )
            db.execute(
                "INSERT INTO transactions (id, isParent, isChild, parent_id, acct, category, amount, date, cleared, tombstone) " +
                    "VALUES ('t-c1', 0, 1, 't-parent', 'a-chk', 'c-rent', 30000, 20261001, 1, 0)",
            )
            db.execute(
                "INSERT INTO transactions (id, isParent, isChild, parent_id, acct, category, amount, date, cleared, tombstone) " +
                    "VALUES ('t-c2', 0, 1, 't-parent', 'a-chk', 'c-rent', 20000, 20261001, 1, 0)",
            )
            // Orphaned child of tombstoned parent — must NOT count!
            db.execute(
                "INSERT INTO transactions (id, isParent, isChild, acct, amount, date, cleared, tombstone) " +
                    "VALUES ('t-dead-p', 1, 0, 'a-chk', 99999, 20261002, 1, 1)",
            )
            db.execute(
                "INSERT INTO transactions (id, isParent, isChild, parent_id, acct, amount, date, cleared, tombstone) " +
                    "VALUES ('t-orphan', 0, 1, 't-dead-p', 'a-chk', 99999, 20261002, 1, 0)",
            )
            // Off-budget account balance (-25000) and closed account balance (12345)
            db.execute(
                "INSERT INTO transactions (id, isParent, isChild, acct, amount, date, cleared, tombstone) " +
                    "VALUES ('t-inv', 0, 0, 'a-inv', -25000, 20261005, 1, 0)",
            )
            db.execute(
                "INSERT INTO transactions (id, isParent, isChild, acct, amount, date, cleared, tombstone) " +
                    "VALUES ('t-old', 0, 0, 'a-old', 12345, 20260101, 1, 0)",
            )

            if (includeExtraTables) {
                db.execute("INSERT INTO banks (id, bank_id, name, tombstone) VALUES ('b-1', 'sf-1', 'Main Bank', 0)")
                db.execute("INSERT INTO pending_transactions (id, acct, amount, date) VALUES ('pend-1', 'a-chk', -100, '2026-11-20')")
                db.execute(
                    "INSERT INTO zero_budgets (id, month, category, amount, carryover) VALUES ('202610-c-rent', 202610, 'c-rent', 1000, 1)",
                )
                db.execute(
                    "INSERT INTO zero_budgets (id, month, category, amount, carryover) VALUES ('202611-c-rent', 202611, 'c-rent', 2000, 1)",
                )
                db.execute(
                    "INSERT INTO reflect_budgets (id, month, category, amount, carryover) VALUES ('202610-c-rent', 202610, 'c-rent', 500, 1)",
                )
                db.execute(
                    "INSERT INTO reflect_budgets (id, month, category, amount, carryover) VALUES ('202611-c-rent', 202611, 'c-rent', 700, 1)",
                )
                db.execute("INSERT INTO zero_budget_months (id, buffered) VALUES ('2026-10', 300)")
                db.execute("INSERT INTO zero_budget_months (id, buffered) VALUES ('2026-11', 400)")
                db.execute("INSERT INTO created_budgets (month) VALUES ('2026-10')")
                db.execute("INSERT INTO created_budgets (month) VALUES ('2026-11')")
                db.execute(
                    "INSERT INTO rules (id, stage, conditions_op, conditions, actions, tombstone) VALUES ('r-1', 'pre', 'and', '[]', '[]', 0)",
                )
                db.execute(
                    "INSERT INTO schedules (id, rule, active, completed, posts_transaction, tombstone) VALUES ('s-1', 'r-1', 1, 0, 0, 0)",
                )
                db.execute(
                    "INSERT INTO schedules_next_date (id, schedule_id, local_next_date, base_next_date, tombstone) VALUES ('sn-1', 's-1', 20261201, 20261201, 0)",
                )
                db.execute(
                    "INSERT INTO schedules_json_paths (schedule_id, payee, account, amount) VALUES ('s-1', 'p-shop', 'a-chk', '-100')",
                )
            }
        }
    }

    @Test
    fun defaultFreshStartComputesExactBalancesAndCleansLinksAndHistory(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val client = signedIn(server, files)
            val live = client.budget("group", null)
            val existingOpen = live.db.first("SELECT count(*) AS n FROM accounts WHERE tombstone = 0 AND closed = 0")!!["n"] as Long
            val existingNonZero =
                live.db
                    .query("SELECT account, SUM(amount) AS balance FROM v_transactions_internal_alive WHERE is_parent = 0 GROUP BY account")
                    .count { ((it["balance"] as? Number)?.toLong() ?: 0L) != 0L }
            val existingTxCount = live.db.first("SELECT count(*) AS n FROM transactions")!!["n"] as Long
            seedRichBudget(live.db)

            val result = client.freshStartBudget("group", null, "  Main (2027 Fresh Start)  ")

            val upload = server.uploaded.values.single()
            assertEquals(
                FreshStartResult(
                    upload.groupId,
                    "Main (2027 Fresh Start)",
                    encrypted = false,
                    openAccounts = existingOpen.toInt() + 3,
                    startingBalancesCreated = existingNonZero + 2,
                ),
                result,
            )
            val archive = ZipArchive.read(upload.body)
            val (cloned, file) = openTempDb(archive.getValue("db.sqlite"))
            try {
                // Only 2 starting balance rows for the seeded accounts (zero-balance and closed account skipped)
                val txs =
                    cloned.query(
                        "SELECT acct, category, amount, date, cleared, starting_balance_flag, description " +
                            "FROM transactions WHERE acct IN ('a-chk', 'a-inv', 'a-zero', 'a-old') ORDER BY acct",
                    )
                assertEquals(2, txs.size)
                assertEquals("a-chk", txs[0]["acct"])
                assertEquals(50000L, txs[0]["amount"])
                val expectedStartCat =
                    live.db.first(
                        "SELECT id FROM categories WHERE is_income = 1 AND LOWER(name) = 'starting balances' AND tombstone = 0",
                    )!!["id"]
                assertEquals(expectedStartCat, txs[0]["category"])
                assertEquals(20261121L, (txs[0]["date"] as Number).toLong())
                assertEquals(1L, (txs[0]["cleared"] as Number).toLong())
                assertEquals(1L, (txs[0]["starting_balance_flag"] as Number).toLong())
                assertEquals("a-inv", txs[1]["acct"])
                assertEquals(-25000L, txs[1]["amount"])
                assertNull(txs[1]["category"])

                // Closed account and its transfer payee removed
                assertNull(cloned.first("SELECT id FROM accounts WHERE id = 'a-old'"))
                assertNull(cloned.first("SELECT id FROM payees WHERE id = 'p-t-old'"))
                // Bank links, pending, and budget history cleared
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM banks")!!["n"])
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM pending_transactions")!!["n"])
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM zero_budgets")!!["n"])
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM reflect_budgets")!!["n"])
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM zero_budget_months")!!["n"])
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM created_budgets")!!["n"])
                val chk = cloned.first("SELECT bank, account_id, last_sync, last_reconciled FROM accounts WHERE id = 'a-chk'")!!
                assertNull(chk["bank"])
                assertNull(chk["account_id"])
                assertNull(chk["last_sync"])
                assertNull(chk["last_reconciled"])
                // Kept categories, payees, rules, schedules
                assertEquals(1L, cloned.first("SELECT count(*) AS n FROM categories WHERE id = 'c-rent'")!!["n"])
                assertEquals(1L, cloned.first("SELECT count(*) AS n FROM schedules WHERE id = 's-1'")!!["n"])
                // Source budget untouched
                assertEquals(existingTxCount + 7L, live.db.first("SELECT count(*) AS n FROM transactions")!!["n"])
                assertEquals(1L, live.db.first("SELECT count(*) AS n FROM banks")!!["n"])
                assertTrue(files.directory.listFiles()!!.none { it.name.startsWith("fresh-start-") })
            } finally {
                cloned.close()
                file.delete()
            }
        }

    @Test
    fun freshStartRespectsKeepAndClearToggles(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val client = signedIn(server, files)
            val live = client.budget("group", null)
            seedRichBudget(live.db)

            client.freshStartBudget(
                budgetId = "group",
                encryptionPassword = null,
                name = "Custom Fresh",
                options =
                    FreshStartOptions(
                        keepCategories = false,
                        keepPayeesRulesSchedules = false,
                        keepClosedAccounts = true,
                        keepCurrentMonthBudget = true,
                        clearBankLinks = false,
                    ),
            )

            val (cloned, file) =
                openTempDb(
                    ZipArchive
                        .read(
                            server.uploaded.values
                                .single()
                                .body,
                        ).getValue("db.sqlite"),
                )
            try {
                // Closed account & bank links kept
                assertEquals(1L, cloned.first("SELECT count(*) AS n FROM accounts WHERE id = 'a-old'")!!["n"])
                assertEquals(1L, cloned.first("SELECT count(*) AS n FROM banks")!!["n"])
                assertEquals("b-1", cloned.first("SELECT bank FROM accounts WHERE id = 'a-chk'")!!["bank"])
                // Non-income categories & groups deleted
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM categories WHERE is_income = 0")!!["n"])
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM category_groups WHERE is_income = 0")!!["n"])
                // Payees/rules/schedules cleared, transfer payees & Starting Balance kept
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM schedules")!!["n"])
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM schedules_next_date")!!["n"])
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM schedules_json_paths")!!["n"])
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM rules")!!["n"])
                assertNull(cloned.first("SELECT id FROM payees WHERE id = 'p-shop'"))
                assertEquals(1L, cloned.first("SELECT count(*) AS n FROM payees WHERE id = 'p-t-chk'")!!["n"])
                assertEquals(1L, cloned.first("SELECT count(*) AS n FROM payees WHERE LOWER(name) = 'starting balance'")!!["n"])
                // Only current month budgets kept for surviving categories; deleted c-rent budget rows cleaned up
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM zero_budgets WHERE category = 'c-rent'")!!["n"])
                assertEquals(0L, cloned.first("SELECT count(*) AS n FROM reflect_budgets WHERE category = 'c-rent'")!!["n"])
                assertEquals(1L, cloned.first("SELECT count(*) AS n FROM zero_budget_months")!!["n"])
                assertEquals(1L, cloned.first("SELECT count(*) AS n FROM created_budgets")!!["n"])
            } finally {
                cloned.close()
                file.delete()
            }
        }

    @Test
    fun encryptedBudgetStaysEncryptedUnderTheSameKey(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = SealingBudgetFiles()
            val client = signedIn(server, files)
            val live = client.budget("locked", "secret")
            seedRichBudget(live.db)

            val result = client.freshStartBudget("locked", "secret", "Locked Fresh")

            assertTrue(result.encrypted)
            val upload = server.uploaded.values.single()
            val meta = Json.parseToJsonElement(upload.encryptMeta!!).jsonObject
            assertEquals(JsonPrimitive("key"), meta["keyId"])
            assertEquals(1, server.createdKeys.size)
            assertFalse(files.directory.listFiles()!!.any { it.name.startsWith("fresh-start-") })
        }

    @Test
    fun handlesValidationErrorsZeroBalancesAndMissingOptionalTables(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val client = signedIn(server, files)
            assertEquals(
                "invalid_budget_name",
                assertFailsWith<TandemApiException> { client.freshStartBudget("group", null, "   ") }.errorCode,
            )
            assertEquals(
                "not_supported",
                assertFailsWith<TandemApiException> {
                    signedIn(server, files).apply { budgetFiles = null }.freshStartBudget("group", null, "Copy")
                }.errorCode,
            )
            assertEquals(
                "backup_unreadable",
                assertFailsWith<TandemApiException> {
                    transformFreshStartScratch(files, "bad db".encodeToByteArray(), date, FreshStartOptions()) { "id" }
                }.errorCode,
            )

            // Existing Starting Balance payee + fallback off-budget/no-income-category path
            val empty = client.budget("group", null)
            val baseOpen = empty.db.first("SELECT count(*) AS n FROM accounts WHERE tombstone = 0 AND closed = 0")!!["n"] as Long
            var seq = 0
            val nextId = { "gen-${++seq}" }
            empty.db.execute("DELETE FROM transactions")
            val stats = applyFreshStartTransform(empty.db, date, FreshStartOptions(), nextId)
            assertEquals(FreshStartStats(openAccounts = baseOpen.toInt(), startingBalancesCreated = 0), stats)

            empty.db.transaction {
                empty.db.execute("DELETE FROM payees WHERE LOWER(name) = 'starting balance'")
                empty.db.execute("INSERT INTO accounts (id, name, offbudget, closed, tombstone) VALUES ('a1', 'Cash', 0, 0, 0)")
                empty.db.execute(
                    "INSERT INTO transactions (id, isParent, isChild, acct, amount, date, cleared, tombstone) VALUES ('t1', 0, 0, 'a1', 500, 20261001, 1, 0)",
                )
                empty.db.execute("INSERT INTO payees (id, name, tombstone) VALUES ('p-sb', 'Starting Balance', 0)")
                empty.db.execute("INSERT INTO payee_mapping (id, targetId) VALUES ('p-sb', 'stale-target')")
            }
            val withFallback = applyFreshStartTransform(empty.db, date, FreshStartOptions(), nextId)
            assertEquals(1, withFallback.startingBalancesCreated)
            assertEquals("p-sb", empty.db.first("SELECT targetId FROM payee_mapping WHERE id = 'p-sb'")!!["targetId"])

            // Missing Starting Balance payee and renamed income category (fallback path + auto-created mapping)
            empty.db.transaction {
                empty.db.execute("DELETE FROM payee_mapping")
                empty.db.execute("DELETE FROM payees")
                empty.db.execute("DELETE FROM category_mapping")
                empty.db.execute("UPDATE categories SET name = 'Other Income' WHERE is_income = 1")
                empty.db.execute(
                    "INSERT INTO transactions (id, isParent, isChild, acct, amount, date, cleared, tombstone) VALUES ('t2', 0, 0, 'a1', 750, 20261002, 1, 0)",
                )
            }
            val createdPayee = applyFreshStartTransform(empty.db, date, FreshStartOptions(), nextId)
            assertEquals(1, createdPayee.startingBalancesCreated)
            assertEquals(1L, empty.db.first("SELECT count(*) AS n FROM payees WHERE LOWER(name) = 'starting balance'")!!["n"])
        }
}
