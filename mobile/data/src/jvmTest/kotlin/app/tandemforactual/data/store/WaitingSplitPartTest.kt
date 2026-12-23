package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.WaitingActivity
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A synced split of 30 in Rent and 20 in Gifts, with 10 in Books in one case: a waiting delete or recategorization of
 * a part counts once whichever order a change to the split comes in, a delete of the whole split counts every line
 * once, and nothing stays in a category once the split leaves the budget or becomes a transfer between budget accounts.
 */
class WaitingSplitPartTest {
    @Test
    fun anEditAfterALineIsDeletedLeavesThatLineToItsDelete() =
        split(
            lineDelete("gifts-line", at = 2L),
            parentWrite("edit", at = 3L, lines = listOf(line("rent-line", "travel", 3_000L))),
        ) { activity -> assertEquals(spent("rent" to -3_000L, "travel" to 3_000L, "gifts" to -2_000L), activity) }

    @Test
    fun aLineDeletedAfterAnEditCountsOnce() =
        split(
            parentWrite("edit", at = 2L, lines = listOf(line("rent-line", "travel", 3_000L), GIFTS)),
            lineDelete("gifts-line", at = 3L),
        ) { activity -> assertEquals(spent("rent" to -3_000L, "travel" to 3_000L, "gifts" to -2_000L), activity) }

    @Test
    fun twoDeletedLinesEachCountOnce() =
        split(
            lineDelete("gifts-line", at = 2L),
            lineDelete("books-line", at = 3L, json = BOOKS),
            parentWrite("edit", at = 4L, lines = listOf(line("rent-line", "travel", 3_000L))),
            base = listOf(RENT, GIFTS, BOOKS),
        ) { activity ->
            assertEquals(spent("rent" to -3_000L, "travel" to 3_000L, "gifts" to -2_000L, "books" to -1_000L), activity)
        }

    @Test
    fun deletingTheWholeSplitAfterALineDeleteWasDiscardedCountsEveryLineOnce() =
        split(
            lineDelete("gifts-line", at = 2L).copy(status = "discarded"),
            parentWrite("gone", at = 3L, lines = null),
        ) { activity -> assertEquals(spent("rent" to -3_000L, "gifts" to -2_000L), activity) }

    @Test
    fun aRecategorizedPartLeavesTheBudgetWithItsSplitInEitherOrder() {
        for (moved in listOf(parent(listOf(RENT, GIFTS), account = "brokerage"), parent(listOf(RENT, GIFTS), payee = "to-savings"))) {
            val leaves = spent("rent" to -3_000L, "gifts" to -2_000L)
            split(recategorize(at = 2L), parentWrite("move", at = 3L, json = moved)) { assertEquals(leaves, it) }
            split(parentWrite("move", at = 2L, json = moved), recategorize(at = 3L)) { assertEquals(leaves, it) }
        }
    }

    @Test
    fun aPartChangedAfterItsSplitWasDeletedAddsNothing() =
        split(parentWrite("gone", at = 2L), recategorize(at = 3L)) { activity ->
            assertEquals(spent("rent" to -3_000L, "gifts" to -2_000L), activity)
        }

    @Test
    fun aNewPartAndAPartOfAnUnknownSplitCountOnTheirOwn() =
        split(
            write("books-line", at = 2L, "CREATE", base = null, after = BOOKS),
            write("other-line", at = 3L, "UPDATE", base = OTHER, after = OTHER.replace("rent", "travel")),
        ) { activity -> assertEquals(spent("books" to 1_000L, "rent" to -500L, "travel" to 500L), activity) }

    @Test
    fun aPartChangedAfterAnUnknownSplitChangeCountsFromWhatThatLeft() =
        split(
            parentWrite("unknown", at = 2L, lines = listOf(line("rent-line", "books", 3_000L), GIFTS))
                .copy(status = "committed", serverOperationId = "op-unknown", updatedAtEpochMs = 5L),
            recategorize(at = 3L),
        ) { activity -> assertEquals(spent("books" to -3_000L, "travel" to 3_000L), activity) }

    @Test
    fun aPartAppliedHereWhoseAnswerTurnedUnknownStillCounts() =
        split(recategorize(at = 2L).copy(status = "uncertain", appliedAtEpochMs = 5L)) { activity ->
            assertEquals(spent("rent" to -3_000L, "travel" to 3_000L), activity)
        }

    @Test
    fun aPartTurnedIntoATransferBetweenBudgetAccountsLeavesItsCategory() =
        split(write("rent-line", at = 2L, "UPDATE", base = RENT, after = RENT.replace("}", ""","payee":"to-savings"}"""))) { activity ->
            assertEquals(spent("rent" to -3_000L), activity)
        }

    @Test
    fun aLineWhoseCategoryTheSplitClearsLeavesIt() =
        split(parentWrite("clear", at = 2L, lines = listOf(RENT.replace(""""category":"rent",""", ""), GIFTS))) { activity ->
            assertEquals(spent("rent" to -3_000L), activity)
        }

    @Test
    fun aLineTheSplitAddsCountsInItsCategory() =
        split(parentWrite("add", at = 2L, lines = listOf(RENT, GIFTS, BOOKS))) { activity ->
            assertEquals(spent("books" to 1_000L), activity)
        }

    @Test
    fun aRecategorizedPartCountsOnceWhenItsSplitIsCleared() =
        split(
            recategorize(at = 2L),
            parentWrite("clear", at = 3L, json = parent(listOf(RENT, GIFTS), cleared = true)),
        ) { activity -> assertEquals(spent("rent" to -3_000L, "travel" to 3_000L), activity) }

    private fun split(
        vararg writes: OutboxOperationEntity,
        base: List<String> = listOf(RENT, GIFTS),
        check: (WaitingActivity) -> Unit,
    ) = withStoredBudget(
        listOf(
            storedRecord("account", "checking", """{"id":"checking","name":"Checking"}"""),
            storedRecord("account", "savings", """{"id":"savings","name":"Savings"}"""),
            storedRecord("account", "brokerage", """{"id":"brokerage","name":"Brokerage","offbudget":true}"""),
            storedRecord("payee", "to-savings", """{"id":"to-savings","name":"","transfer_acct":"savings"}"""),
            storedRecord("transaction", "t", parent(base)),
        ),
    ) { repository ->
        val outbox = repository.database.outboxDao()
        writes.forEach { outbox.put(it.copy(baseSnapshotJson = it.baseSnapshotJson ?: parent(base))) }
        check(repository.waitingActivityTotal("budget"))
    }

    private fun lineDelete(
        id: String,
        at: Long,
        json: String = GIFTS,
    ) = write(id, at, "DELETE", base = json, after = null)

    private fun parentWrite(
        id: String,
        at: Long,
        lines: List<String>? = null,
        json: String? = lines?.let { parent(it) },
    ) = write("t", at, if (json == null) "DELETE" else "UPDATE", base = null, after = json, operation = id)

    private fun recategorize(at: Long) = write("rent-line", at, "UPDATE", base = RENT, after = line("rent-line", "travel", 3_000L))

    private fun write(
        recordId: String,
        at: Long,
        action: String,
        base: String?,
        after: String?,
        operation: String = recordId,
    ) = OutboxOperationEntity(
        operationId = "op-$operation",
        idempotencyKey = "key-$operation",
        budgetId = "budget",
        recordType = "transaction",
        recordId = recordId,
        action = action,
        baseRevision = "r-$recordId",
        baseSnapshotJson = base,
        patchJson = "{}",
        optimisticJson = after,
        optimisticRecordDate = null,
        optimisticAccountId = null,
        optimisticCategoryId = null,
        optimisticPayeeId = null,
        optimisticAmountMinor = null,
        optimisticBudgetMonth = null,
        status = "queued",
        attemptCount = 0,
        serverOperationId = null,
        lastErrorCode = null,
        createdAtEpochMs = at,
        updatedAtEpochMs = at,
    )

    private fun spent(vararg categories: Pair<String, Long>) = WaitingActivity(mapOf("2026-11" to mapOf(*categories)))

    private companion object {
        fun line(
            id: String,
            category: String,
            amount: Long,
        ) = """{"id":"$id","date":"2026-11-10","account":"checking","category":"$category","amount":$amount,"parentId":"t"}"""

        fun parent(
            lines: List<String>,
            account: String = "checking",
            payee: String? = null,
            cleared: Boolean = false,
        ) = """{"id":"t","date":"2026-11-10","account":"$account","payee":${payee?.let { "\"$it\"" }},"cleared":$cleared,""" +
            """"isParent":true,"subtransactions":[${lines.joinToString(",")}]}"""

        val RENT = line("rent-line", "rent", 3_000L)
        val GIFTS = line("gifts-line", "gifts", 2_000L)
        val BOOKS = line("books-line", "books", 1_000L)
        val OTHER = line("other-line", "rent", 500L).replace("\"t\"}", "\"elsewhere\"}")
    }
}
