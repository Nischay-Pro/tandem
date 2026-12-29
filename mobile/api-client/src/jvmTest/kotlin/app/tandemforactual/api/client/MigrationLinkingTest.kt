package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualTransactions
import app.tandemforactual.data.migration.MigrationSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlinx.coroutines.runBlocking

private const val SENT = "Joint Checking,11/07/2026,Transfer : Rainy Day,,,500.00,0"
private const val RECEIVED = "Rainy Day,11/07/2026,Transfer : Joint Checking,,,0,500.00"
private const val GROCERIES = "Joint Checking,11/08/2026,Corner Market,Everyday: Groceries,,40.00,0"
private const val INTEREST = "Rainy Day,11/09/2026,Credit Union,Inflow: Ready to Assign,,0,2.00"
private const val SENT_ID = "SELECT id FROM v_transactions WHERE amount = -50000 AND imported_id LIKE 'ynab-%'"

class MigrationLinkingTest {
    private val server = FakeActualServer()
    private val files = TempBudgetFiles()

    private suspend fun TandemApiClient.importRegister(vararg lines: String) =
        importMigrationToBudget("group", null, MigrationSource.YNAB, register(*lines))

    private suspend fun TandemApiClient.count(sql: String): Int = budget("group", null).db.query(sql).size

    @Test
    fun aSmallFileThenTheFullOneLinksWhatWasAlreadyThere(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            client.importRegister(SENT, GROCERIES)
            assertEquals(FIXTURE_HALF_LINKED, client.count(HALF_LINKED_ROWS))

            val full = client.importRegister(SENT, GROCERIES, RECEIVED, INTEREST)
            assertEquals(2, full.transactionsImported)
            assertEquals(2, full.skippedCount)
            assertEquals(FIXTURE_LINKED + 2, client.count(LINKED_ROWS))
            assertEquals(FIXTURE_HALF_LINKED, client.count(HALF_LINKED_ROWS))
        }

    @Test
    fun theOtherSideImportedFirstIsLinkedToo(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            client.importRegister(RECEIVED)
            val full = client.importRegister(SENT, RECEIVED)
            assertEquals(1, full.transactionsImported)
            assertEquals(FIXTURE_LINKED + 2, client.count(LINKED_ROWS))
            assertEquals(FIXTURE_HALF_LINKED, client.count(HALF_LINKED_ROWS))
        }

    @Test
    fun separateFilesForEachAccountAreLinked(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            client.importRegister(SENT, SENT)
            val other = client.importRegister(RECEIVED, RECEIVED)

            assertEquals(2, other.transactionsImported)
            assertEquals(FIXTURE_LINKED + 4, client.count(LINKED_ROWS))
            assertEquals(FIXTURE_HALF_LINKED, client.count(HALF_LINKED_ROWS))
        }

    @Test
    fun aSideTheUserAlreadyMadeIntoATransferIsNotAddedAgain(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            client.importRegister(SENT)
            client.importRegister("Rainy Day,11/01/2026,Starting Balance,Inflow: Ready to Assign,,0,10.00")
            client.pointSentAt("Rainy Day")

            val full = client.importRegister(SENT, RECEIVED)
            assertEquals(0, full.transactionsImported)
            assertEquals(2, full.skippedCount)
            assertEquals(FIXTURE_LINKED + 2, client.count(LINKED_ROWS))
        }

    @Test
    fun aSideTheUserHasTouchedStaysAsItIsAndTheOtherArrivesPlain(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val amounts = listOf(10, 20, 30)
            val sent = amounts.map { "Joint Checking,11/07/2026,Transfer : Rainy Day,,,$it.00,0" }
            val received = amounts.map { "Rainy Day,11/07/2026,Transfer : Joint Checking,,,0,$it.00" }
            client.importRegister(*sent.toTypedArray(), GROCERIES)
            val budget = client.budget("group", null)
            val dining = budget.db.first("SELECT id FROM categories WHERE name = 'Dining'")!!["id"]
            budget.db.execute("UPDATE transactions SET category = ? WHERE amount = -1000", dining)
            budget.db.execute("UPDATE transactions SET reconciled = 1 WHERE amount = -2000")
            budget.db.execute(
                "UPDATE transactions SET description = (SELECT description FROM transactions WHERE amount = -4000) " +
                    "WHERE amount = -3000",
            )
            val before = "SELECT id, description, category, reconciled FROM transactions WHERE amount < 0 ORDER BY amount"
            val untouched = budget.db.query(before)

            val full = client.importRegister(*(sent + received).toTypedArray(), GROCERIES)

            assertEquals(3, full.transactionsImported)
            assertEquals(untouched, budget.db.query(before))
            assertEquals(FIXTURE_LINKED, client.count(LINKED_ROWS))
            assertEquals(FIXTURE_HALF_LINKED, client.count(HALF_LINKED_ROWS))
        }

    /** The user makes the imported Joint Checking row a transfer to [account], which adds its other side there. */
    private suspend fun TandemApiClient.pointSentAt(account: String) {
        val budget = budget("group", null)
        val sent = budget.db.first(SENT_ID)!!["id"] as String
        val payee =
            budget.db.first(
                "SELECT p.id FROM payees p JOIN accounts a ON a.id = p.transfer_acct WHERE a.name = ?",
                account,
            )!!["id"] as String
        budget.edit("2026-11-21", once = null) {
            ActualTransactions(budget.writer).batchUpdate(updated = listOf(mapOf("id" to sent, "payee" to payee)))
        }
    }

    @Test
    fun aSideMovedToAnotherAccountDoesNotSwallowTheRow(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            client.importRegister(SENT)
            client.pointSentAt("Brokerage")

            val full = client.importRegister(SENT, RECEIVED)

            assertEquals(1, full.transactionsImported)
            assertEquals(1, client.count("SELECT id FROM v_transactions WHERE amount = 50000 AND imported_id LIKE 'ynab-%'"))
            assertEquals(FIXTURE_LINKED + 2, client.count(LINKED_ROWS))
            assertEquals(FIXTURE_HALF_LINKED, client.count(HALF_LINKED_ROWS))
        }

    @Test
    fun theOtherAccountsFileFindsTheSideTheUserMade(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            client.importRegister(SENT)
            client.importRegister("Rainy Day,11/01/2026,Starting Balance,Inflow: Ready to Assign,,0,10.00")
            client.pointSentAt("Rainy Day")

            val first = client.importRegister(RECEIVED, RECEIVED)
            val again = client.importRegister(RECEIVED, RECEIVED)

            assertEquals(1, first.transactionsImported)
            assertEquals(0, again.transactionsImported)
            assertEquals(2, client.count("SELECT id FROM v_transactions WHERE amount = 50000"))
        }

    @Test
    fun aChangedSideOrAnAccountWithoutATransferPayeeIsLeftUnlinked(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            client.importRegister(SENT)
            val budget = client.budget("group", null)
            budget.db.execute("UPDATE transactions SET amount = -45000 WHERE amount = -50000")
            client.importRegister(SENT, RECEIVED)
            assertEquals(FIXTURE_LINKED, client.count(LINKED_ROWS))
            assertEquals(FIXTURE_HALF_LINKED, client.count(HALF_LINKED_ROWS))

            budget.db.execute(
                "UPDATE payees SET tombstone = 1 WHERE transfer_acct = (SELECT id FROM accounts WHERE name = 'Rainy Day')",
            )
            val pair =
                client.importRegister(
                    "Joint Checking,11/12/2026,Transfer : Rainy Day,,,75.00,0",
                    "Rainy Day,11/12/2026,Transfer : Joint Checking,,,0,75.00",
                )
            assertEquals(2, pair.transactionsImported)
            assertEquals(FIXTURE_LINKED, client.count(LINKED_ROWS))
        }

    @Test
    fun anImportStoppedHalfwayAndRunAgainLeavesEveryTransferWhole(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val sent = (1..600).map { "Joint Checking,11/07/2026,Transfer : Rainy Day,,,$it.00,0" }
            val received = (1..600).map { "Rainy Day,11/07/2026,Transfer : Joint Checking,,,0,$it.00" }
            val csv = register(*(sent + received).toTypedArray())

            assertFails {
                client.importMigrationToBudget("group", null, MigrationSource.YNAB, csv) { error("stopped") }
            }
            assertEquals(FIXTURE_HALF_LINKED, client.count(HALF_LINKED_ROWS))
            assertEquals(FIXTURE_LINKED + 1000, client.count(LINKED_ROWS))

            val again = client.importMigrationToBudget("group", null, MigrationSource.YNAB, csv)
            assertEquals(200, again.transactionsImported)
            assertEquals(FIXTURE_LINKED + 1200, client.count(LINKED_ROWS))
            assertEquals(FIXTURE_HALF_LINKED, client.count(HALF_LINKED_ROWS))
        }

    @Test
    fun existingAccountsKeepTheirBudgetStatus(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            client.importRegister(
                "Checking,11/02/2026,Transfer : Savings,Goals: Rainy day,,10.00,0",
                "Savings,11/02/2026,Transfer : Checking,,,0,10.00",
                "Checking,11/03/2026,Transfer : Brokerage,Goals: Retirement,,20.00,0",
                "Brokerage,11/03/2026,Transfer : Checking,,,0,20.00",
            )
            val imported = "SELECT id FROM v_transactions WHERE imported_id LIKE 'ynab-%'"
            assertEquals(FIXTURE_LINKED + 4, client.count(LINKED_ROWS))
            assertEquals(1, client.count("$imported AND category IS NOT NULL"))
            assertEquals(1, client.count("$imported AND category IS NOT NULL AND amount = -2000"))
        }
}
