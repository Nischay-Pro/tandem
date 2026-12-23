package app.tandemforactual.data.store

import app.tandemforactual.data.queued.WaitingActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * A bill posted while offline counts as the transaction Actual will add: dated as the post dates it, in the category
 * and split the budget's rules give it, until the months hold that transaction, and never when the post is stopped.
 */
class WaitingPostedBillsTest {
    @Test
    fun aQueuedPostCountsInItsDatesMonthAndCategory() =
        posting { repository ->
            repository.post("op-1", "bill-1", "s1")
            repository.post("op-2", "bill-2", "s1", postDate = "2026-12-03")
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
        posting(
            storedRecord(
                "rule",
                "split",
                """{"id":"split","stage":null,"conditionsOp":"and",""" +
                    """"conditions":[{"op":"is","field":"payee","value":"gym","type":"id"}],""" +
                    """"actions":[{"op":"set","field":"category","value":"rent","options":{"splitIndex":1}},""" +
                    """{"op":"set","field":"category","value":"food","options":{"splitIndex":2}},""" +
                    """{"op":"set-split-amount","value":-30000,"options":{"splitIndex":1,"method":"fixed-amount"}},""" +
                    """{"op":"set-split-amount","options":{"splitIndex":2,"method":"remainder"}}]}""",
            ),
        ) { repository ->
            repository.post("op-1", "bill-1", "s2")

            assertEquals(
                WaitingActivity(mapOf("2026-11" to mapOf("rent" to -30_000L, "food" to -60_000L))),
                repository.waitingActivityTotal(BUDGET),
            )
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

    private var clock = 1L

    private fun posting(
        vararg extra: RemoteBudgetRecord,
        block: suspend (LocalBudgetRepository) -> Unit,
    ) {
        clock = 1L
        withStoredBudget(RECORDS + extra, { clock }) { repository ->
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
                storedRecord("schedule", "s4", SCHEDULE.replace(""""id":"s1"""", """"id":"s4"""")),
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
