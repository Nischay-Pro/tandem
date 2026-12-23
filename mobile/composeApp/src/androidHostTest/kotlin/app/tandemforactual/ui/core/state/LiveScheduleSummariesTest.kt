package app.tandemforactual.ui.core.state

import app.tandemforactual.data.actual.MAX_UPCOMING_DATES
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.COMPLETE_ACTION
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.RESTART_ACTION
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.UNPOST_ACTION
import app.tandemforactual.ui.core.UNSKIP_ACTION
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveScheduleSummariesTest {
    @Test
    fun mapsUpcomingSchedulesAndOmitsCompletedOrUndatedRows() {
        val schedules =
            listOf(
                record(
                    type = "schedule",
                    id = "rent",
                    json =
                        """
                        {"id":"rent","name":"Rent","payee":"landlord","account":"checking",
                         "amount":150000,"next_date":"2026-11-15","completed":false,
                         "date":{"frequency":"monthly","start":"2026-11-15"},"custom_upcoming_length":"2-week"}
                        """.trimIndent(),
                ),
                record(
                    type = "schedule",
                    id = "variable",
                    json =
                        """
                        {"id":"variable","payee":"utility","account":"checking",
                         "amount":{"num1":5000,"num2":12000},"next_date":"2026-11-18",
                         "date":"2026-11-18"}
                        """.trimIndent(),
                ),
                record(
                    type = "schedule",
                    id = "completed",
                    json = """{"id":"completed","next_date":"2026-11-01","completed":true}""",
                ),
                record(type = "schedule", id = "undated", json = """{"id":"undated"}"""),
            )

        val upcoming =
            liveScheduleSummaries(
                schedules,
                listOf(
                    record(type = "payee", id = "landlord", name = "North Apartments"),
                    record(type = "payee", id = "utility", name = "Electric Company"),
                ),
                listOf(record(type = "account", id = "checking", name = "Household Checking")),
                emptyList(),
                unnamed = UNNAMED_SCHEDULE,
            )

        assertEquals(listOf("rent", "variable"), upcoming.map { it.id })
        assertEquals("Rent", upcoming.first().name)
        assertEquals("Household Checking", upcoming.first().accountName)
        assertEquals(150_000, upcoming.first().amountMinor)
        assertEquals(5_000L to 12_000L, upcoming.last().amountRangeMinor)
        assertTrue(upcoming.first().canSkip)
        assertFalse(upcoming.last().canSkip)
        assertEquals(listOf("2-week", null), upcoming.map { it.customUpcomingLength })
    }

    @Test
    fun appliesQueuedScheduleEditsAndDeletesToTheLocalUpcomingList() {
        val schedules =
            listOf(
                record(
                    type = "schedule",
                    id = "rent",
                    json =
                        """{"id":"rent","name":"Rent","payee":"landlord","account":"checking","amount":150000,"next_date":"2026-11-15","date":{"frequency":"monthly","start":"2026-11-15"}}""",
                ),
                record(
                    type = "schedule",
                    id = "utility",
                    json =
                        """{"id":"utility","name":"Power","payee":"utility","account":"checking","amount":5000,"next_date":"2026-11-18","date":{"frequency":"monthly","start":"2026-11-18"}}""",
                ),
            )
        val queuedActions =
            listOf(
                scheduleAction(
                    id = "edit-rent",
                    recordId = "rent",
                    action = "edit",
                    patchJson =
                        """{"fields":{"name":"New Rent","accountId":"checking","payeeId":"landlord","amountMinor":165000,"amountOp":"is","date":{"frequency":"monthly","start":"2026-11-20"}}}""",
                ),
                scheduleAction(id = "delete-utility", recordId = "utility", action = "delete", patchJson = "{}"),
            )

        val upcoming =
            liveScheduleSummaries(
                schedules,
                listOf(record(type = "payee", id = "landlord", name = "North Apartments")),
                listOf(record(type = "account", id = "checking", name = "Household Checking")),
                emptyList(),
                queuedActions,
                UNNAMED_SCHEDULE,
            )

        assertEquals(listOf("rent"), upcoming.map { it.id })
        assertEquals("New Rent", upcoming.single().name)
        assertEquals("2026-11-20", upcoming.single().nextDate)
        assertEquals(165_000L, upcoming.single().amountMinor)
    }

    @Test
    fun aRestoreQueuedWhileTheDeleteIsBeingSentShowsTheScheduleAgainAtOnce() {
        val schedules =
            listOf(
                record(
                    type = "schedule",
                    id = "utility",
                    json = """{"id":"utility","name":"Power","amount":5000,"next_date":"2026-11-18"}""",
                ),
            )
        val upcoming = { actions: List<OutboxOperationEntity> ->
            liveScheduleSummaries(schedules, emptyList(), emptyList(), emptyList(), actions, UNNAMED_SCHEDULE).map { it.id }
        }
        val sending = scheduleAction(id = "delete", recordId = "utility", action = "delete", patchJson = "{}").copy(status = "sending")
        val restore = scheduleAction(id = "restore", recordId = "utility", action = "restore", patchJson = "{}")
        val again = scheduleAction(id = "again", recordId = "utility", action = "delete", patchJson = "{}")

        assertEquals(emptyList(), upcoming(listOf(sending)))
        assertEquals(listOf("utility"), upcoming(listOf(sending, restore)))
        assertEquals(emptyList(), upcoming(listOf(sending, restore, again)))
        assertEquals(emptyList(), upcoming(listOf(restore, again)))
        assertEquals(listOf("utility"), upcoming(listOf(sending.copy(status = "rejected"))))
    }

    @Test
    fun theRegisterShowsMissedDueAndComingScheduledTransactions() {
        fun schedule(
            id: String,
            next: String,
            date: String,
            account: String = "checking",
        ) = LiveScheduleSummary(id, id, next, date, account, null, null, -1_000, null, "is", true)
        val schedules =
            listOf(
                schedule("rent", "2026-11-18", """{"frequency":"monthly","start":"2026-08-18"}"""),
                schedule("gym", "2026-11-21", """{"frequency":"weekly","start":"2026-11-07"}"""),
                schedule("paid", "2026-11-22", "\"2026-11-22\""),
                schedule("far", "2026-12-20", "\"2026-12-20\""),
                schedule("other", "2026-11-21", "\"2026-11-21\"", account = "savings"),
            )
        val transactions = listOf(record(type = "transaction", id = "t1", json = """{"id":"t1","schedule":"paid","date":"2026-11-20"}"""))

        val shown = scheduledOccurrences(schedules, transactions, "checking", "2026-11-21")

        assertEquals(
            listOf(
                Triple("rent", "2026-11-18", OccurrenceStatus.MISSED),
                Triple("gym", "2026-11-21", OccurrenceStatus.DUE),
                Triple("gym", "2026-11-28", OccurrenceStatus.UPCOMING),
            ),
            shown.map { Triple(it.schedule.id, it.date, it.status) },
        )
        assertTrue(scheduledOccurrences(schedules, transactions, "checking", "soon").isEmpty())
        val paid = schedules.first { it.id == "paid" }
        assertEquals(listOf("2026-11-20"), linkedScheduleDates(transactions, "paid"))
        assertTrue(paid.isPaidBy(linkedScheduleDates(transactions, "paid")))
        assertFalse(paid.isPaidBy(listOf("2026-11-19")))
        assertFalse(paid.copy(dateOp = "is").isPaidBy(listOf("2026-11-20")))
        assertTrue(paid.copy(dateOp = "is").isPaidBy(listOf("2026-11-22")))
        assertFalse(paid.copy(nextDate = "soon").isPaidBy(listOf("2026-11-22")))
    }

    @Test
    fun theRegisterLooksAheadByTheUpcomingLengthOrTheSchedulesOwn() {
        fun schedule(
            id: String,
            next: String,
            date: String,
        ) = LiveScheduleSummary(id, id, next, date, "checking", null, null, -1_000, null, "is", true)
        val schedules =
            listOf(
                schedule("rent", "2026-11-18", """{"frequency":"monthly","start":"2026-08-18"}"""),
                schedule("gym", "2026-11-21", """{"frequency":"weekly","start":"2026-11-07"}"""),
                schedule("far", "2026-12-20", "\"2026-12-20\""),
            )

        fun shown(
            list: List<LiveScheduleSummary>,
            length: String,
        ) = scheduledOccurrences(list, emptyList(), "checking", "2026-11-21", length).map { it.schedule.id to it.date }

        assertEquals(listOf("rent" to "2026-11-18", "gym" to "2026-11-21"), shown(schedules, "1"))
        assertEquals(
            listOf(
                "rent" to "2026-11-18",
                "gym" to "2026-11-21",
                "gym" to "2026-11-28",
                "gym" to "2026-12-05",
                "gym" to "2026-12-12",
                "rent" to "2026-12-18",
                "gym" to "2026-12-19",
                "far" to "2026-12-20",
            ),
            shown(schedules, "1-month"),
        )
        val ownLength = schedules.map { if (it.id == "gym") it.copy(customUpcomingLength = "1") else it }
        assertEquals(
            listOf("rent" to "2026-11-18", "gym" to "2026-11-21", "rent" to "2026-12-18", "far" to "2026-12-20"),
            shown(ownLength, "1-month"),
        )
    }

    @Test
    fun theRegisterListsMissedDatesKeepsAPaidSchedulesLaterDatesAndStaysBounded() {
        fun schedule(
            id: String,
            next: String,
            date: String,
        ) = LiveScheduleSummary(id, id, next, date, "checking", null, null, -1_000, null, "is", true)
        val gym = schedule("gym", "2026-11-07", """{"frequency":"weekly","start":"2026-10-31"}""")
        val club = schedule("club", "2026-11-24", """{"frequency":"weekly","start":"2026-11-03"}""")
        val coffee = schedule("coffee", "2026-11-21", """{"frequency":"daily","start":"2026-11-01"}""")
        val paidClub = listOf(record(type = "transaction", id = "t1", json = """{"id":"t1","schedule":"club","date":"2026-11-23"}"""))

        assertEquals(
            listOf(
                "2026-11-07" to OccurrenceStatus.MISSED,
                "2026-11-14" to OccurrenceStatus.MISSED,
                "2026-11-21" to OccurrenceStatus.UPCOMING,
                "2026-11-28" to OccurrenceStatus.UPCOMING,
            ),
            scheduledOccurrences(listOf(gym), emptyList(), "checking", "2026-11-21").map { it.date to it.status },
        )
        val lateClub = club.copy(nextDate = "2026-11-10")
        val paidLate = listOf(record(type = "transaction", id = "t2", json = """{"id":"t2","schedule":"club","date":"2026-11-10"}"""))
        assertEquals(
            listOf("2026-11-17" to OccurrenceStatus.PAID, "2026-11-24" to OccurrenceStatus.UPCOMING),
            scheduledOccurrences(listOf(lateClub), paidLate, "checking", "2026-11-21").map { it.date to it.status },
        )
        val brokenRule = gym.copy(dateValueJson = """{"frequency":"weekly","start":"soon"}""")
        assertEquals(emptyList(), scheduledOccurrences(listOf(brokenRule), emptyList(), "checking", "2026-11-21"))
        assertEquals(emptyList(), scheduledOccurrences(listOf(club), paidClub, "checking", "2026-11-21"))
        assertEquals(
            listOf("2026-12-01"),
            scheduledOccurrences(listOf(club), paidClub, "checking", "2026-11-21", "2-week").map { it.date },
        )
        val endless = scheduledOccurrences(listOf(coffee), emptyList(), "checking", "2026-11-21", "99999999-day")
        assertEquals(MAX_UPCOMING_DATES, endless.size)
        assertEquals("2026-11-21" to "2027-12-25", endless.first().date to endless.last().date)
    }

    @Test
    fun anExactDateScheduleIsOwedAlikeInTheAccountCardAndUpcoming() {
        val monthly = """{"frequency":"monthly","start":"2026-11-15"}"""
        val schedules =
            listOf("exact", "approx").map { id ->
                record(
                    type = "schedule",
                    id = id,
                    json =
                        """{"id":"$id","name":"$id","account":"checking","amount":-1000,""" +
                            """"next_date":"2026-12-15","date":$monthly,"rule":"r-$id"}""",
                )
            }
        val rules =
            listOf(
                record(type = "rule", id = "r-exact", json = """{"conditions":[{"field":"date","op":"is","value":$monthly}]}"""),
                record(type = "rule", id = "r-approx", json = """{"conditions":[{"field":"date","op":"isapprox","value":$monthly}]}"""),
                record(type = "rule", id = "r-amount", json = """{"conditions":[{"field":"amount","op":"is","value":-1000}]}"""),
                record(type = "rule", id = "r-plain", json = """{"stage":null}"""),
            )
        val transactions =
            listOf("exact", "approx").map { id ->
                record(type = "transaction", id = "t-$id", json = """{"id":"t-$id","schedule":"$id","date":"2026-12-14"}""")
            }

        val summaries = liveScheduleSummaries(schedules, emptyList(), emptyList(), rules, unnamed = UNNAMED_SCHEDULE)
        val card = scheduledOccurrences(summaries, transactions, "checking", "2026-12-14")
        val linked = summaries.associate { it.id to linkedScheduleDates(transactions, it.id) }
        val upcoming = summaries.owedBy(linked, "2026-12-14")

        assertEquals(mapOf("exact" to "is", "approx" to "isapprox"), summaries.associate { it.id to it.dateOp })
        assertEquals(listOf("exact" to "2026-12-15"), card.map { it.schedule.id to it.date })
        assertEquals(listOf("exact"), upcoming.filter { it.nextDate == "2026-12-15" }.map { it.id })
    }

    @Test
    fun completingAndRestartingShowBeforeTheyReachActual() {
        val schedules =
            listOf("open" to false, "done" to true).map { (id, completed) ->
                record(type = "schedule", id = id, json = """{"id":"$id","next_date":"2026-12-05","completed":$completed}""")
            }

        fun completed(vararg actions: Pair<String, String>) =
            allScheduleSummaries(
                schedules,
                emptyList(),
                emptyList(),
                emptyList(),
                actions.mapIndexed { index, (id, action) -> scheduleAction("op-$index", id, action, "{}") },
                UNNAMED_SCHEDULE,
            ).filter { it.completed }.map { it.id }

        assertEquals(listOf("done"), completed())
        assertEquals(listOf("open"), completed("open" to COMPLETE_ACTION, "done" to RESTART_ACTION))
        assertEquals(listOf("done"), completed("open" to COMPLETE_ACTION, "open" to RESTART_ACTION))
    }

    @Test
    fun aQueuedSkipOrPostMovesTheDateAtOnceAndItsUndoMovesItBack() {
        val schedules =
            listOf(
                record(
                    type = "schedule",
                    id = "rent",
                    json = """{"id":"rent","next_date":"2026-12-05","date":{"frequency":"monthly","start":"2026-11-05"}}""",
                ),
                record(type = "schedule", id = "once", json = """{"id":"once","next_date":"2026-12-05","date":"2026-12-05"}"""),
            )

        fun dates(vararg actions: OutboxOperationEntity) =
            allScheduleSummaries(schedules, emptyList(), emptyList(), emptyList(), actions.toList(), UNNAMED_SCHEDULE)
                .associate { it.id to (it.nextDate to it.completed) }

        assertEquals("2026-12-05" to false, dates().getValue("rent"))
        assertEquals("2027-01-05" to false, dates(scheduleAction("a", "rent", SKIP_ACTION, "{}")).getValue("rent"))
        assertEquals("2027-01-05" to false, dates(scheduleAction("a", "rent", POST_ACTION, "{}")).getValue("rent"))
        assertEquals("2026-12-05" to true, dates(scheduleAction("a", "once", POST_ACTION, "{}")).getValue("once"))
        assertEquals("2026-12-05" to false, dates(scheduleAction("a", "once", SKIP_ACTION, "{}")).getValue("once"))
        assertEquals(
            "2026-12-05" to false,
            dates(
                scheduleAction("a", "rent", SKIP_ACTION, "{}"),
                scheduleAction("b", "rent", UNSKIP_ACTION, """{"expectedNextDate":"2026-12-05"}""", createdAt = 2L),
            ).getValue("rent"),
        )
        assertEquals("2026-12-05" to false, dates(scheduleAction("a", "rent", SKIP_ACTION, "{}", status = "rejected")).getValue("rent"))
        assertEquals("2026-12-05" to false, dates(scheduleAction("a", "rent", UNPOST_ACTION, "{}")).getValue("rent"))
    }

    @Test
    fun onlyAnAutomaticScheduleWithAnUnreadableRuleIsLeftToActual() {
        val schedules =
            listOf("auto" to true, "manual" to false).map { (id, posts) ->
                val json = """{"id":"$id","next_date":"2026-12-05","posts_transaction":$posts,"rule_unreadable":true}"""
                record(type = "schedule", id = id, json = json)
            } + record(type = "schedule", id = "fine", json = """{"id":"fine","next_date":"2026-12-05","posts_transaction":true}""")

        val summaries = liveScheduleSummaries(schedules, emptyList(), emptyList(), emptyList(), unnamed = UNNAMED_SCHEDULE)
        assertEquals(mapOf("auto" to true, "manual" to false, "fine" to false), summaries.associate { it.id to it.leftToActual })
    }

    @Test
    fun aScheduleToATransferPayeeKnowsTheAccountItMovesMoneyTo() {
        val schedules =
            listOf(
                record(
                    type = "schedule",
                    id = "save",
                    json = """{"id":"save","payee":"to-savings","account":"checking","amount":-5000,"next_date":"2026-12-05"}""",
                ),
                record(type = "schedule", id = "rent", json = """{"id":"rent","payee":"landlord","next_date":"2026-12-01"}"""),
            )
        val payees =
            listOf(
                record(type = "payee", id = "to-savings", name = "Savings", json = """{"id":"to-savings","transfer_acct":"savings"}"""),
                record(type = "payee", id = "landlord", name = "North Apartments"),
            )

        val upcoming = liveScheduleSummaries(schedules, payees, emptyList(), emptyList(), unnamed = UNNAMED_SCHEDULE)

        assertEquals(listOf(null, "savings"), upcoming.map { it.transferAccountId })
    }

    @Test
    fun aScheduleWithoutANameOrPayeeUsesTheGivenName() {
        val schedules = listOf(record(type = "schedule", id = "bare", json = """{"id":"bare","next_date":"2026-12-01"}"""))

        val upcoming = liveScheduleSummaries(schedules, emptyList(), emptyList(), emptyList(), unnamed = UNNAMED_SCHEDULE)

        assertEquals(listOf(UNNAMED_SCHEDULE), upcoming.map { it.name })
    }

    @Test
    fun showsAScheduleCreatedOnThisDeviceUntilActualHasIt() {
        val queued =
            listOf(
                scheduleAction(
                    id = "create-gym",
                    recordId = "gym",
                    action = "create",
                    patchJson =
                        """{"fields":{"accountId":"checking","payeeId":"club","amountOp":"isbetween",""" +
                            """"amountRangeMinor":{"num1":-5000,"num2":-4000},"postsTransaction":true,"dateOp":"is",""" +
                            """"date":{"frequency":"monthly","start":"2026-12-03"}}}""",
                ),
                scheduleAction(id = "create-broken", recordId = "broken", action = "create", patchJson = """{"fields":{}}"""),
            )
        val payees = listOf(record(type = "payee", id = "club", name = "Climbing club"))
        val accounts = listOf(record(type = "account", id = "checking", name = "Household Checking"))

        val gym = liveScheduleSummaries(emptyList(), payees, accounts, emptyList(), queued, UNNAMED_SCHEDULE).single()

        assertEquals("Climbing club", gym.name)
        assertEquals("2026-12-03", gym.nextDate)
        assertEquals(-5_000L to -4_000L, gym.amountRangeMinor)
        assertEquals("Household Checking", gym.accountName)
        assertTrue(gym.postsTransaction)
        assertEquals("is", gym.dateOp)
        val confirmed = record(type = "schedule", id = "gym", json = """{"id":"gym","name":"Gym","next_date":"2026-12-03"}""")
        assertEquals("Gym", liveScheduleSummaries(listOf(confirmed), payees, accounts, emptyList(), queued, UNNAMED_SCHEDULE).single().name)
    }
}

private const val UNNAMED_SCHEDULE = "Unnamed schedule"

private fun scheduleAction(
    id: String,
    recordId: String,
    action: String,
    patchJson: String,
    status: String = "queued",
    createdAt: Long = 1L,
) = OutboxOperationEntity(
    operationId = id,
    idempotencyKey = "schedule-action:$id",
    budgetId = "budget",
    recordType = "schedule-action",
    recordId = recordId,
    action = action,
    baseRevision = null,
    baseSnapshotJson = null,
    patchJson = patchJson,
    optimisticJson = null,
    optimisticRecordDate = null,
    optimisticAccountId = null,
    optimisticCategoryId = null,
    optimisticPayeeId = null,
    optimisticAmountMinor = null,
    optimisticBudgetMonth = null,
    status = status,
    attemptCount = 0,
    serverOperationId = null,
    lastErrorCode = null,
    createdAtEpochMs = createdAt,
    updatedAtEpochMs = createdAt,
)
