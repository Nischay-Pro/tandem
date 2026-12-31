package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ShortMonths
import app.tandemforactual.data.queued.WaitingActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * A bill posted while offline counts as the transaction Actual will add: dated as the post dates it, in the category
 * and split the budget's rules give it, until the months hold that transaction, and never when the post is stopped.
 */
class WaitingPostedBillsTest {
    @Test
    fun aQueuedPostCountsInItsDatesMonthAndCategory() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.post("op-2", "bill-2", "s3", postDate = "2026-12-03")
            val total = repository.waitingActivityTotal(BUDGET)

            assertEquals(WaitingActivity(mapOf("2026-11" to mapOf("rent" to -90_000L), "2026-12" to mapOf("rent" to -90_000L))), total)
            assertEquals(setOf("op-1", "op-2"), repository.waitingTransactionActivity(BUDGET).keys)
        }

    @Test
    fun aPostCountsWhileSendingAndOnceCommittedUntilTheMonthsAreReadAgain() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.beginScheduleAction("op-1")
            assertEquals(RENT, repository.waitingActivityTotal(BUDGET))

            repository.completeScheduleAction("op-1")
            assertEquals(RENT, repository.waitingActivityTotal(BUDGET))

            clock = 9L
            repository.applyFullSnapshot(
                budgetId = BUDGET,
                generation = "g",
                cursor = "2",
                expectedCheckpoint = BudgetSyncCheckpoint("g", "1"),
                records = RECORDS,
            )
            assertEquals(NOTHING, repository.waitingActivityTotal(BUDGET))
        }

    @Test
    fun aPostIsNotCountedAgainOnceTheMonthsHoldItsTransaction() =
        posting(
            storedRecord(
                "transaction",
                "bill-1",
                """{"id":"bill-1","date":"2026-11-25","account":"checking","category":"rent","amount":-90000}""",
            ),
        ) { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.beginScheduleAction("op-1")
            repository.completeScheduleAction("op-1")

            assertEquals(NOTHING, repository.waitingActivityTotal(BUDGET))
        }

    @Test
    fun aStoppedRejectedOrUnansweredPostIsNotCounted() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.beginScheduleAction("op-1")
            repository.markScheduleActionUncertain("op-1", "network-error")
            assertEquals(NOTHING, repository.waitingActivityTotal(BUDGET))

            repository.post("op-2", "bill-2", "s3", postDate = "2026-12-03")
            repository.beginScheduleAction("op-2")
            repository.markScheduleActionConflict("op-2", "schedule_changed")
            assertEquals(NOTHING, repository.waitingActivityTotal(BUDGET))

            repository.post("op-3", "bill-3", "s4", postDate = "2026-12-04")
            repository.markScheduleActionRejected("op-3", "invalid")
            assertEquals(NOTHING, repository.waitingActivityTotal(BUDGET))
        }

    @Test
    fun otherScheduleActionsAndPostsWithoutABillCountNothing() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1", action = "skip")
            repository.post("op-2", "bill-2", "missing")
            repository.post("op-3", "bill-3", "noaccount")
            repository.post("op-4", "bill-4", "s1", fields = """{"postDate":"2026-12-01"}""")
            repository.post("op-5", "bill-5", "s1", fields = """{"transactionId":"bill-5"}""", expectedNextDate = null)
            repository.post("op-6", "bill-6", "s1", fields = null)
            repository.post("op-7", "bill-7", "s1", fields = """{"transactionId":"bill-7"}""")

            assertEquals(RENT, repository.waitingActivityTotal(BUDGET))
            assertEquals(setOf("op-7"), repository.waitingTransactionActivity(BUDGET).keys)
        }

    @Test
    fun aRuleThatSplitsTheBillCountsEachLineInItsCategory() =
        posting(splitRule()) { repository ->
            repository.post("op-1", "bill-1", "s2")

            assertEquals(
                WaitingActivity(mapOf("2026-11" to mapOf("rent" to -30_000L, "food" to -60_000L))),
                repository.waitingActivityTotal(BUDGET),
            )
        }

    @Test
    fun aScheduleThatPaysNobodyPostsWithoutAPayee() {
        val rule =
            """{"id":"api","stage":null,"conditionsOp":"and",""" +
                """"conditions":[{"op":"is","field":"payee","value":"undefined","type":"id"}],"actions":[]}"""
        val schedule =
            SCHEDULE
                .replace(""""id":"s1"""", """"id":"api-made"""")
                .replace(""""rule":null""", """"rule":"api"""")
                .replace(""""payee":"landlord"""", """"payee":null""")
        posting(storedRecord("rule", "api", rule), storedRecord("schedule", "api-made", schedule)) { repository ->
            repository.post("op-1", "bill-1", "api-made")

            assertNull(repository.findRecordsByIds(BUDGET, "transaction", listOf("bill-1")).single().payeeId)
        }
    }

    @Test
    fun aRuleTandemCannotRunLeavesTheBillAsTheScheduleHasIt() {
        val formula =
            """{"id":"f1","stage":null,"conditionsOp":"and",""" +
                """"conditions":[{"op":"is","field":"payee","value":"landlord","type":"id"}],""" +
                """"actions":[{"op":"set","field":"notes","value":"","type":"string","options":{"formula":"=1"}}]}"""
        val schedule = Json.parseToJsonElement(SCHEDULE).jsonObject
        val bills =
            PostedBills(listOf(schedule), listOf(Json.parseToJsonElement(formula).jsonObject), emptyList(), emptyList(), emptyList())

        val bill = assertNotNull(bills.transaction("s1", "bill-1", "2026-11-25"))
        assertNull((bill["category"] as? JsonPrimitive)?.takeIf { it.isString })
        assertEquals("checking", (bill["account"] as JsonPrimitive).content)
        assertEquals(JsonArray(emptyList()), bill["subtransactions"])
        assertTrue(bills.transaction("none", "bill-2", "2026-11-25") == null)
    }

    @Test
    fun aPercentageSplitAddsUpInABudgetThatFollows27_1() {
        val shares =
            listOf(1, 2).joinToString(",") {
                """{"op":"set-split-amount","field":"amount","value":50,"options":{"splitIndex":$it,"method":"fixed-percent"}}"""
            }
        val rule =
            """{"id":"halves","stage":null,"conditionsOp":"and",""" +
                """"conditions":[{"op":"is","field":"payee","value":"landlord","type":"id"}],"actions":[$shares]}"""
        val monthly = """{"start":"2026-11-25","frequency":"monthly"}"""
        val marked = """{"start":"2026-11-25","frequency":"monthly","${ShortMonths.MARK}":"${ShortMonths.LAST_DAY.name}"}"""

        fun lines(date: String): List<Long> {
            val schedule =
                Json
                    .parseToJsonElement(SCHEDULE.replace("-90000", "-90001"))
                    .jsonObject
                    .let { JsonObject(it + ("date" to Json.parseToJsonElement(date))) }
            val bills =
                PostedBills(listOf(schedule), listOf(Json.parseToJsonElement(rule).jsonObject), emptyList(), emptyList(), emptyList())
            val bill = assertNotNull(bills.transaction("s1", "bill-1", "2026-11-25"))
            return bill.getValue("subtransactions").jsonArray.map {
                it.jsonObject
                    .getValue("amount")
                    .jsonPrimitive.long
            }
        }
        assertEquals(listOf(-45_000L, -45_001L), lines(marked))
        assertEquals(listOf(-45_000L, -45_000L), lines(monthly))
    }

    @Test
    fun aQueuedPostShowsItsTransactionAndTheMovedScheduleUntilItStops() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            assertEquals(setOf("bill-1"), repository.overlays("transaction"))
            assertEquals(setOf("s1"), repository.overlays("schedule"))

            repository.beginScheduleAction("op-1")
            repository.markScheduleActionRejected("op-1", "invalid")
            assertEquals(emptySet(), repository.overlays("transaction"))
            assertEquals(emptySet(), repository.overlays("schedule"))
        }

    @Test
    fun aCancelledPostLeavesNothingShown() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.cancelQueuedScheduleAction("op-1")
            repository.post("op-2", "bill-2", "s3")
            repository.discardWrite("op-2")

            assertEquals(emptySet(), repository.overlays("transaction"))
        }

    @Test
    fun aPostActualHasMadeIsReplacedByTheSyncedTransaction() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.beginScheduleAction("op-1")
            repository.completeScheduleAction("op-1")
            assertEquals(setOf("bill-1"), repository.overlays("transaction"))

            clock = 9L
            val remote =
                storedRecord("transaction", "bill-1", """{"id":"bill-1","date":"2026-11-25","account":"checking","amount":-90000}""")
            repository.applyFullSnapshot(BUDGET, "g", "2", BudgetSyncCheckpoint("g", "1"), RECORDS + remote)

            assertEquals(emptySet(), repository.overlays("transaction"))
            assertEquals(1, repository.findRecords(BUDGET, "transaction").size)
        }

    @Test
    fun aPostAnotherDeviceAlreadyMadeLeavesNoDuplicateAfterTheSync() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.beginScheduleAction("op-1")
            repository.completeScheduleAction("op-1")

            clock = 9L
            repository.applyFullSnapshot(BUDGET, "g", "2", BudgetSyncCheckpoint("g", "1"), RECORDS)

            assertEquals(emptyList(), repository.findRecords(BUDGET, "transaction"))
            assertEquals(emptySet(), repository.overlays("schedule"))
        }

    @Test
    fun anUndoWaitingBehindAPostTakesTheTransactionBack() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.beginScheduleAction("op-1")
            repository.completeScheduleAction("op-1")
            repository.post("op-2", "bill-1", "s1", action = "unpost")

            assertEquals(emptySet(), repository.overlays("transaction"))
            assertEquals(NOTHING, repository.waitingActivityTotal(BUDGET))
        }

    @Test
    fun aBillToATransferPayeeShowsBothSidesWithoutACategory() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s5")

            assertEquals(setOf("bill-1", "bill-1-transfer"), repository.overlays("transaction"))
            val rows = repository.findRecords(BUDGET, "transaction").associateBy { it.recordId }
            assertEquals("savings", rows.getValue("bill-1-transfer").accountId)
            assertEquals(90_000L, rows.getValue("bill-1-transfer").amountMinor)
            assertNull(rows.getValue("bill-1").categoryId)
        }

    @Test
    fun aSplitBillShowsItsLines() =
        posting(splitRule()) { repository ->
            repository.post("op-1", "bill-1", "s2")

            assertEquals(3, repository.findRecords(BUDGET, "transaction").size)
        }

    @Test
    fun aWaitingSplitBillKeepsItsLinesThroughLaterSyncs() =
        posting(splitRule()) { repository ->
            repository.post("op-1", "bill-1", "s2")
            val dao = repository.database.budgetRecordDao()

            suspend fun stored() =
                repository
                    .findRecords(BUDGET, "transaction")
                    .associate { it.recordId to Triple(it.amountMinor, it.categoryId, it.parentId) }
            val before = stored()
            assertEquals(setOf("bill-1", "bill-1:split:0", "bill-1:split:1"), before.keys)
            listOf("bill-1:split:0", "bill-1:split:1").forEach { id ->
                val line = checkNotNull(dao.find(BUDGET, "transaction", id))
                assertEquals(null, line.remoteJson)
                assertEquals("bill-1", line.parentId)
            }
            assertEquals(emptyList(), dao.findStrandedSyntheticParts(BUDGET))

            repository.applyChangePage(BudgetChangePage(BUDGET, "g", "1", "2", emptyList()))
            repository.applyChangePage(BudgetChangePage(BUDGET, "g", "2", "3", emptyList()))
            assertEquals(before, stored())
            repository.applyFullSnapshot(budgetId = BUDGET, generation = "g", cursor = "4", expectedCheckpoint = null, records = RECORDS)
            assertEquals(before.keys, stored().keys)
        }

    @Test
    fun linesOfASplitWhoseParentIsSyncedOrGoneAreStrandedAndRemoved() =
        posting(splitRule()) { repository ->
            repository.post("op-1", "bill-1", "s2")
            val dao = repository.database.budgetRecordDao()
            val parent = checkNotNull(dao.find(BUDGET, "transaction", "bill-1"))
            dao.put(parent.copy(remoteJson = "{}", remoteRevision = "r"))
            assertEquals(setOf("bill-1:split:0", "bill-1:split:1"), dao.findStrandedSyntheticParts(BUDGET).map { it.recordId }.toSet())

            dao.put(parent.copy(remoteJson = null, remoteDeleted = true))
            assertEquals(2, dao.findStrandedSyntheticParts(BUDGET).size)
        }

    @Test
    fun onlyTransactionsFromAWaitingBillAreReportedAsWaitingBills() =
        posting(
            splitRule(),
            storedRecord("transaction", "synced-1", """{"id":"synced-1","date":"2026-11-01","account":"checking","amount":-100}"""),
        ) { repository ->
            repository.post("op-1", "bill-1", "s5")
            repository.post("op-2", "bill-2", "s2")
            val ordinary = """{"id":"ordinary-1","date":"2026-11-02","account":"checking","amount":-200}"""
            repository.enqueueWrite(
                LocalWriteRequest(
                    operationId = "w-1",
                    idempotencyKey = "w-1",
                    budgetId = BUDGET,
                    recordType = "transaction",
                    recordId = "ordinary-1",
                    action = LocalWriteAction.CREATE,
                    baseRevision = null,
                    baseSnapshotJson = null,
                    patchJson = ordinary,
                    optimisticJson = ordinary,
                    optimisticProjection = LocalRecordProjection("2026-11-02", "checking", null, null, -200L, null),
                    createdAtEpochMs = clock,
                ),
            )
            val lines =
                repository
                    .findRecords(
                        BUDGET,
                        "transaction",
                    ).map { it.recordId }
                    .filter { it.startsWith("bill-2") || "bill-2" in it }
            val everything = listOf("bill-1", "bill-1-transfer", "bill-2") + lines + listOf("ordinary-1", "synced-1", "unknown")

            assertEquals(
                setOf("bill-1", "bill-1-transfer", "bill-2") + lines,
                repository.waitingPostedBillIds(BUDGET, everything),
            )
            assertEquals(emptySet(), repository.waitingPostedBillIds(BUDGET, emptyList()))
            assertTrue(repository.isWaitingPostedBill(BUDGET, "bill-1-transfer"))
            assertEquals(false, repository.isWaitingPostedBill(BUDGET, "ordinary-1"))
            assertEquals(false, repository.isWaitingPostedBill(BUDGET, "synced-1"))
            assertEquals(false, repository.isWaitingPostedBill(BUDGET, "unknown"))
        }

    @Test
    fun aSkipMovesTheDateOnForEveryReaderAndItsUndoTakesItBack() =
        posting { repository ->
            repository.post("op-1", "x", "m1", action = "skip", fields = null)
            assertEquals("2026-12-25", repository.nextDate("m1"))
            assertEquals(emptyList(), repository.dueKeys("2026-11-25"))
            assertEquals(listOf("m1@2026-12-25"), repository.dueKeys("2026-12-25"))

            repository.post("op-2", "x", "m1", action = "skip", fields = null, expectedNextDate = "2026-12-25")
            assertEquals("2027-01-25", repository.nextDate("m1"))

            repository.post("op-3", "x", "m1", action = "unskip", fields = null, expectedNextDate = "2026-12-25")
            assertEquals("2026-12-25", repository.nextDate("m1"))
            repository.post("op-4", "x", "m1", action = "unskip", fields = null, expectedNextDate = "2026-11-25")
            assertEquals("2026-11-25", repository.nextDate("m1"))
            assertEquals(emptySet(), repository.overlays("schedule"))
        }

    @Test
    fun aPostBeforeItsDateMovesTheDateOnceAndDoesNotAfterItsDay() =
        posting { repository ->
            repository.post("op-1", "bill-1", "m1")
            assertEquals("2026-12-25", repository.nextDate("m1"))

            repository.post("op-2", "bill-2", "m1", action = "unpost", fields = null)
            assertEquals("2026-11-25", repository.nextDate("m1"))
            assertEquals(emptySet(), repository.overlays("schedule"))

            localToday = "2026-11-25"
            repository.post("op-3", "bill-3", "m1")
            assertEquals("2026-11-25", repository.nextDate("m1"))
        }

    @Test
    fun aSkipThenAPostMovesTwoDatesOnAndAOneTimeScheduleEndsWithItsPost() =
        posting { repository ->
            repository.post("op-1", "x", "m1", action = "skip", fields = null)
            repository.post("op-2", "bill-2", "m1", expectedNextDate = "2026-12-25")
            assertEquals("2027-01-25", repository.nextDate("m1"))

            repository.post("op-3", "bill-3", "s3")
            assertEquals(true, repository.scheduleBody("s3")["completed"]?.jsonPrimitive?.booleanOrNull)
            repository.post("op-4", "bill-4", "s3", action = "unpost", fields = null)
            assertEquals(false, repository.scheduleBody("s3")["completed"]?.jsonPrimitive?.booleanOrNull)
        }

    @Test
    fun aChangeMadeElsewhereToTheScheduleShowsAgainWhileASkipWaits() =
        posting { repository ->
            repository.post("op-1", "x", "m1", action = "skip", fields = null)
            repository.syncSchedule(
                "m1",
                """"name":"Rent"""" to """"name":"Flat"""",
                """"next_date":"2026-11-25"""" to """"next_date":"2026-12-25"""",
            )

            assertEquals("Flat", repository.scheduleBody("m1")["name"]?.jsonPrimitive?.content)
            assertEquals("2027-01-25", repository.nextDate("m1"))
        }

    @Test
    fun aChangeMadeElsewhereToTheScheduleShowsAgainWhileAPostWaits() =
        posting { repository ->
            repository.post("op-1", "bill-1", "m1")
            repository.syncSchedule("m1", """"amount":-90000""" to """"amount":-95000""")

            assertEquals(
                -95_000L,
                repository
                    .findRecords(BUDGET, "transaction")
                    .first {
                        it.recordId == "bill-1"
                    }.body()!!["amount"]
                    ?.jsonPrimitive
                    ?.long,
            )
            assertEquals("2026-12-25", repository.nextDate("m1"))
        }

    @Test
    fun aDuePostFollowedByASkipMovesTheDateOnce() =
        posting { repository ->
            localToday = "2026-11-25"
            repository.post("op-1", "bill-1", "m1")
            repository.post("op-2", "x", "m1", action = "skip", fields = null)
            assertEquals("2026-12-25", repository.nextDate("m1"))
        }

    @Test
    fun aCommittedSkipHoldsUntilTheNextSyncAndAnUncertainOneDoesNotCount() =
        posting { repository ->
            repository.post("op-1", "x", "m1", action = "skip", fields = null)
            repository.beginScheduleAction("op-1")
            repository.completeScheduleAction("op-1")
            assertEquals("2026-12-25", repository.nextDate("m1"))

            repository.post("op-2", "x", "m1", action = "skip", fields = null, expectedNextDate = "2026-12-25")
            repository.beginScheduleAction("op-2")
            repository.markScheduleActionUncertain("op-2", "unknown")
            assertEquals("2026-12-25", repository.nextDate("m1"))

            clock = 9L
            repository.applyFullSnapshot(
                budgetId = BUDGET,
                generation = "g",
                cursor = "2",
                expectedCheckpoint = BudgetSyncCheckpoint("g", "1"),
                records = RECORDS,
            )
            assertEquals("2026-11-25", repository.nextDate("m1"))
        }

    @Test
    fun theScheduleMovesOnOnlyWhenTheDeviceDayIsBeforeTheDueDate() =
        posting { repository ->
            localToday = "2026-11-25"
            repository.post("op-1", "bill-1", "s1")
            assertEquals(emptySet(), repository.overlays("schedule"))

            localToday = "2026-11-24"
            repository.post("op-2", "bill-2", "s3")
            assertEquals(setOf("s1", "s3"), repository.overlays("schedule"))
        }

    @Test
    fun aCommittedUndoTakesBackAPostBeforeAnySync() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.beginScheduleAction("op-1")
            repository.completeScheduleAction("op-1")
            repository.post("op-2", "bill-1", "s1", action = "unpost")
            repository.beginScheduleAction("op-2")
            repository.completeScheduleAction("op-2")

            assertEquals(emptySet(), repository.overlays("transaction"))
            assertEquals(NOTHING, repository.waitingActivityTotal(BUDGET))
        }

    @Test
    fun twoPostsOfTheSameBillAndDateCountOnce() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.post("op-2", "bill-2", "s1")

            assertEquals(RENT, repository.waitingActivityTotal(BUDGET))
            assertEquals(setOf("bill-1"), repository.overlays("transaction"))
        }

    @Test
    fun aWaitingPostedTransactionCannotBeEditedOrDeleted() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            val row = repository.findRecords(BUDGET, "transaction").single()
            val edit =
                LocalWriteRequest(
                    "edit-1",
                    "edit-1",
                    BUDGET,
                    "transaction",
                    "bill-1",
                    LocalWriteAction.UPDATE,
                    row.remoteRevision ?: "r",
                    row.localJson,
                    """{"amount":-1}""",
                    row.localJson,
                    7L,
                    row.localJson?.let { Json.parseToJsonElement(it).jsonObject.toProjection() },
                )

            assertFailsWith<WaitingPostedBillException> { repository.enqueueWrite(edit) }
        }

    private suspend fun LocalBudgetRepository.scheduleBody(id: String) =
        findRecords(BUDGET, "schedule").first { it.recordId == id }.body()!!

    private suspend fun LocalBudgetRepository.dueKeys(day: String) =
        dueSchedules(this, BUDGET, day, day).map { it.key }.filter { it.startsWith("m1@") }

    private suspend fun LocalBudgetRepository.syncSchedule(
        id: String,
        vararg changes: Pair<String, String>,
    ) {
        clock = 9L
        val changed = storedRecord("schedule", id, changes.fold(MONTHLY) { json, (from, to) -> json.replace(from, to) })
        applyFullSnapshot(
            budgetId = BUDGET,
            generation = "g",
            cursor = "2",
            expectedCheckpoint = BudgetSyncCheckpoint("g", "1"),
            records = RECORDS.filterNot { it.recordId == id } + changed,
        )
    }

    private suspend fun LocalBudgetRepository.nextDate(id: String) = scheduleBody(id)["next_date"]?.jsonPrimitive?.content

    private suspend fun LocalBudgetRepository.overlays(type: String): Set<String> =
        findRecords(BUDGET, type).filter { it.localJson != null }.mapTo(HashSet()) { it.recordId }

    private fun splitRule() =
        storedRecord(
            "rule",
            "split",
            """{"id":"split","stage":null,"conditionsOp":"and",""" +
                """"conditions":[{"op":"is","field":"payee","value":"gym","type":"id"}],""" +
                """"actions":[{"op":"set","field":"category","value":"rent","options":{"splitIndex":1}},""" +
                """{"op":"set","field":"category","value":"food","options":{"splitIndex":2}},""" +
                """{"op":"set-split-amount","value":-30000,"options":{"splitIndex":1,"method":"fixed-amount"}},""" +
                """{"op":"set-split-amount","options":{"splitIndex":2,"method":"remainder"}}]}""",
        )

    private var clock = 1L
    private var localToday = "2026-11-20"

    private fun posting(
        vararg extra: RemoteBudgetRecord,
        block: suspend (LocalBudgetRepository) -> Unit,
    ) {
        clock = 1L
        localToday = "2026-11-20"
        withStoredBudget(RECORDS + extra, { clock }, { localToday }) { repository ->
            clock = 5L
            block(repository)
        }
    }

    private suspend fun LocalBudgetRepository.post(
        operation: String,
        transaction: String,
        schedule: String,
        postDate: String? = null,
        action: String = "post",
        fields: String? = buildFields(transaction, postDate),
        expectedNextDate: String? = "2026-11-25",
    ) {
        val payload =
            buildString {
                append("{")
                expectedNextDate?.let { append(""""expectedNextDate":"$it",""") }
                fields?.let { append(""""fields":$it,""") }
                append(""""encrypted":false}""")
            }
        enqueueScheduleAction(LocalScheduleActionOutboxItem(operation, BUDGET, schedule, action, payload, clock))
    }

    private fun buildFields(
        transaction: String,
        postDate: String?,
    ) = """{"transactionId":"$transaction"${postDate?.let { ""","postDate":"$it"""" }.orEmpty()}}"""

    private companion object {
        const val BUDGET = "budget"
        const val SCHEDULE =
            """{"id":"s1","name":"Rent","rule":null,"next_date":"2026-11-25","completed":false,"posts_transaction":false,""" +
                """"payee":"landlord","account":"checking","amount":-90000,"amountOp":"is","date":"2026-11-25"}"""
        val MONTHLY =
            SCHEDULE.replace(""""id":"s1"""", """"id":"m1"""").replace(
                """"date":"2026-11-25"""",
                """"date":{"start":"2026-11-25","frequency":"monthly","patterns":[],"skipWeekend":false,""" +
                    """"weekendSolveMode":"after","endMode":"never","endOccurrences":1,"endDate":"2026-11-25","interval":1}""",
            )
        val NOTHING = WaitingActivity(emptyMap())
        val RENT = WaitingActivity(mapOf("2026-11" to mapOf("rent" to -90_000L)))
        val RECORDS =
            listOf(
                storedRecord("account", "checking", """{"id":"checking","name":"Checking"}"""),
                storedRecord("category", "rent", """{"id":"rent","name":"Rent","group_id":"g1"}"""),
                storedRecord("category", "food", """{"id":"food","name":"Food","group_id":"g1"}"""),
                storedRecord("payee", "landlord", """{"id":"landlord","name":"Landlord"}"""),
                storedRecord("schedule", "s1", SCHEDULE),
                storedRecord("schedule", "s2", SCHEDULE.replace(""""id":"s1"""", """"id":"s2"""").replace("landlord", "gym")),
                storedRecord("schedule", "s3", SCHEDULE.replace(""""id":"s1"""", """"id":"s3"""")),
                storedRecord("account", "savings", """{"id":"savings","name":"Savings"}"""),
                storedRecord("payee", "xfer", """{"id":"xfer","name":"Transfer","transfer_acct":"savings"}"""),
                storedRecord("schedule", "s5", SCHEDULE.replace(""""id":"s1"""", """"id":"s5"""").replace("landlord", "xfer")),
                storedRecord("schedule", "s4", SCHEDULE.replace(""""id":"s1"""", """"id":"s4"""")),
                storedRecord("schedule", "m1", MONTHLY),
                storedRecord(
                    "schedule",
                    "noaccount",
                    SCHEDULE.replace(""""id":"s1"""", """"id":"noaccount"""").replace(""""account":"checking",""", ""),
                ),
                storedRecord(
                    "rule",
                    "r1",
                    """{"id":"r1","stage":null,"conditionsOp":"and",""" +
                        """"conditions":[{"op":"is","field":"payee","value":"landlord","type":"id"}],""" +
                        """"actions":[{"op":"set","field":"category","value":"rent","type":"id"}]}""",
                ),
            )
    }
}
