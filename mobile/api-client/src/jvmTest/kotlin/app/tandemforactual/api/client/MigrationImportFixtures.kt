package app.tandemforactual.api.client

import app.tandemforactual.data.counting.CountedBalances
import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.migration.MigrationSource
import java.io.File

private const val TODAY = "2026-11-21"
private val YEAR = CountingWindow("2026-01-01", "2026-12-31", soFar = false)

internal class ImportedBudget(
    val budget: ActualDirectBudget,
    val flows: CountedFlows,
    private val balances: CountedBalances,
) {
    fun balance(account: String): Long? =
        budget.db
            .first("SELECT id FROM accounts WHERE name = ? AND tombstone = 0", account)
            ?.let { balances.byAccount[it["id"] as String] }

    /** Spending by category name, so a test can say what it expects. */
    fun spending(): Map<String, Long> = flows.spendingByCategory.mapKeys { categoryName(it.key) }

    fun income(): Map<String, Long> = flows.incomeByCategory.mapKeys { categoryName(it.key) }

    fun categoryName(id: String): String = budget.db.first("SELECT name FROM categories WHERE id = ?", id)!!["name"] as String

    fun count(sql: String): Int = budget.db.query(sql).size
}

internal suspend fun migrationClient(
    server: FakeActualServer,
    files: TempBudgetFiles,
) = TandemApiClient(http = server.http, budgetFiles = files, today = { TODAY }).also {
    it.signInWithPassword("https://budget.example", "test", "Phone")
}

internal suspend fun TandemApiClient.importIntoNewBudget(
    source: MigrationSource,
    bytes: ByteArray,
): MigrationCommitResult =
    importMigrationAsNewBudget(
        emptyDatabase = File("../composeApp/src/commonMain/composeResources/files/empty-budget.sqlite").readBytes(),
        newBudgetName = "Household",
        source = source,
        bytes = bytes,
    )

internal suspend fun TandemApiClient.imported(budgetId: String): ImportedBudget {
    val budget = budget(budgetId, null)
    val records = budget.snapshot(TODAY).records.groupBy { it.type }

    fun bodies(type: String) = records[type].orEmpty().map { it.body }
    val book =
        countingBook(
            CountingSources(
                bodies("transaction"),
                bodies("category"),
                bodies("category-group"),
                bodies("payee"),
                bodies("account"),
            ),
            emptyMap(),
            emptyMap(),
        )
    val currency = CountingCurrency("USD", emptyList())
    return ImportedBudget(
        budget,
        Counting.flows(book, YEAR, currency, CountingOptions()),
        Counting.balances(book, TODAY, currency, CountingOptions()),
    )
}

private const val REGISTER_HEADER = "Account,Date,Payee,Category Group/Category,Memo,Outflow,Inflow\n"

/** A YNAB register of [lines], as bytes. */
internal fun register(vararg lines: String): ByteArray = (REGISTER_HEADER + lines.joinToString("\n")).encodeToByteArray()

/** Every imported transaction whose other side points back at it. */
internal const val LINKED_ROWS =
    "SELECT a.id FROM v_transactions a JOIN v_transactions b ON b.id = a.transfer_id WHERE b.transfer_id = a.id"

/** Rows left with a transfer payee but no other side, which a later edit would turn into a second one. */
internal const val HALF_LINKED_ROWS =
    "SELECT t.id FROM v_transactions t JOIN payees p ON p.id = t.payee WHERE p.transfer_acct IS NOT NULL AND t.transfer_id IS NULL"

/** What the fake server's budget already holds of those two, before any import. */
internal const val FIXTURE_LINKED = 2
internal const val FIXTURE_HALF_LINKED = 1
