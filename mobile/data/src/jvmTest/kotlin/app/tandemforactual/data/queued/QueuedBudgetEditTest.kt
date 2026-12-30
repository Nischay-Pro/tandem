package app.tandemforactual.data.queued

import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class QueuedBudgetEditTest {
    @Test
    fun aSavedQueueEntryDecodesToTheEditItHolds() {
        val edit = queuedBudgetEdit("op", encoded("DELETE_CATEGORY", "coffee", "rent", """{\"month\":\"2026-12\"}"""))!!

        assertEquals(QueuedEditKind.DELETE_CATEGORY, edit.kind)
        assertEquals("coffee", edit.itemId)
        assertEquals("rent", edit.targetId)
        assertEquals("2026-12", edit.month)
        assertEquals("op", edit.operationId)
        assertNull(queuedBudgetEdit("op", encoded("RESET_BUDGET_HOLD", "hold", null, null))!!.month)
        assertNull(queuedBudgetEdit("op", null))
        assertNull(queuedBudgetEdit("op", "not json"))
        assertNull(queuedBudgetEdit("op", "[]"))
        assertNull(queuedBudgetEdit("op", """{"moves":[]}"""))
        assertNull(queuedBudgetEdit("op", """{"moves":[{"kind":"RENAME_CATEGORY","itemId":"coffee"}]}"""))
        assertEquals(
            QueuedEditKind.HIDE_CATEGORY,
            queuedBudgetEdit("op", """{"moves":[{"kind":"HIDE_CATEGORY","itemId":"coffee"}]}""")!!.kind,
        )
        assertNull(queuedBudgetEdit("op", """{"moves":[{"kind":"DELETE_CATEGORY","itemId":" "}]}"""))
        assertNull(queuedEditKind("RENAME_CATEGORY"))
    }

    @Test
    fun aSavedMoveOrNewGroupKeepsWhereItGoes() {
        val move = queuedBudgetEdit("op", """{"moves":[{"kind":"MOVE_CATEGORY_TO_GROUP","itemId":"gym","parentGroupId":"food"}]}""")!!
        val group =
            queuedBudgetEdit("op", """{"moves":[{"kind":"CREATE_CATEGORY_GROUP","itemId":"side","name":"Side","isIncome":true}]}""")!!

        assertEquals("food", move.groupId)
        assertNull(move.name)
        assertFalse(move.income)
        assertNull(group.groupId)
        assertEquals("Side", group.name)
        assertTrue(group.income)
    }

    @Test
    fun theQueueRunsInItsSavedOrderThenOldestFirst() {
        val order = budgetMutationOperationOrder("""{"operationOrder":["c",{"x":1},"a"]}""")
        val items = listOf("a" to 5L, "b" to 2L, "c" to 9L, "d" to 2L, "e" to 1L)

        assertEquals(listOf("c", "a"), order)
        assertEquals(listOf("c", "a", "e", "b", "d"), orderBudgetMutations(items, order, { it.first }, { it.second }).map { it.first })
        val tied = listOf("z" to 2L, "a" to 2L)
        assertEquals(listOf("z", "a"), orderBudgetMutations(tied, emptyList(), { it.first }, { it.second }).map { it.first })
        assertEquals(emptyList(), budgetMutationOperationOrder(null))
        assertEquals(emptyList(), budgetMutationOperationOrder("""{"operationOrder":"a"}"""))
    }

    @Test
    fun aRestoreQueuedBehindItsDeleteTakesItBack() {
        val edits =
            listOf(
                edit(QueuedEditKind.DELETE_CATEGORY, "coffee", op = "d1"),
                edit(QueuedEditKind.RESTORE_CATEGORY, "coffee", op = "r1"),
                edit(QueuedEditKind.RESTORE_CATEGORY, "rent", op = "r2"),
                edit(QueuedEditKind.DELETE_CATEGORY, "coffee", op = "d2"),
            )

        assertEquals(listOf("r2", "d2"), edits.withoutUndoneDeletes().map { it.operationId })
    }

    @Test
    fun payloadsReadTheirAmountsAndTheMoveTheyUndo() {
        val undo =
            payload(
                """{"fromCategoryId":"rent","toCategoryId":"coffee","amountMinor":500,"noteAmount":"5.00","assignments":[""" +
                    """{"categoryId":"coffee","amountMinor":700},{"amountMinor":1},{"categoryId":"x","amountMinor":"y"}]}""",
            )

        assertEquals(listOf("coffee" to 700L), undo.queuedAssignments())
        assertEquals(MovedMoney("coffee", "rent", 500, 700, 0, "5.00"), undo.queuedUndoneMove())
        assertNull(payload("""{"fromCategoryId":"rent","toCategoryId":"coffee","amountMinor":500}""").queuedUndoneMove())
        val assignments = """"assignments":[{"categoryId":"coffee","amountMinor":700}]"""
        assertNull(payload("""{"toCategoryId":"coffee","amountMinor":500,$assignments}""").queuedUndoneMove())
        assertNull(payload("""{"fromCategoryId":"rent","amountMinor":500,$assignments}""").queuedUndoneMove())
        assertNull(payload("""{"fromCategoryId":"rent","toCategoryId":"coffee",$assignments}""").queuedUndoneMove())
    }

    @Test
    fun monthFiguresReadEitherFieldName() {
        val category = payload("""{"assigned":300,"spent":-100,"long":"12","hidden":false,"deleted":true}""")

        assertEquals(300L, category.assignedMinor())
        assertEquals(-100L, category.activityMinor())
        assertEquals(200L, category.balanceMinor())
        assertEquals(12L, category.long("long"))
        assertTrue(category.isHiddenCategory())
        assertFalse(payload("""{"hidden":false}""").isHiddenCategory())
        assertTrue(payload("""{"hidden":true}""").isHiddenCategory())
        assertEquals(40L, payload("""{"received":40}""").activityMinor())
        assertEquals(0L, payload("{}").activityMinor())
        assertEquals(true, payload("""{"isIncome":true}""").isIncomeGroup())
        assertNull(payload("{}").isIncomeGroup())
        assertEquals(1, payload("""{"categoryGroups":[{"id":"a"},1]}""").objects("categoryGroups").size)
        assertEquals("{}", record(local = "{}", remote = """{"a":1}""").monthBody().toString())
        assertEquals("""{"a":1}""", record(local = null, remote = """{"a":1}""").monthBody().toString())
        assertNull(parseObject("{"))
    }

    @Test
    fun holdsAndMovesOutOfToBudgetAreCappedAsActualCapsThem() {
        assertEquals(3_000L, heldAfterHold(2_000, 1_000, 5_000))
        assertEquals(0L, heldAfterHold(2_000, 1_000, -5_000))
        assertEquals(1_000L, heldAfterHold(0, 1_000, 5_000))
        assertEquals(400L, toBudgetCap(400, 900))
        assertEquals(900L, toBudgetCap(1_000, 900))
        assertEquals(0L, toBudgetCap(1_000, null))
        assertEquals(0L, toBudgetCap(1_000, -5))

        assertTrue(edit(QueuedEditKind.HOLD_BUDGET_NEXT_MONTH, "hold", null).capped())
        assertTrue(move("to-budget", "coffee").capped())
        assertFalse(move("rent", "coffee").capped())
        assertFalse(edit(QueuedEditKind.MOVE_BUDGET_MONEY, "move", null).capped())
        assertFalse(edit(QueuedEditKind.SET_CATEGORY_AMOUNT, "coffee", """{"month":"2026-12"}""").capped())
        val undo =
            """{"month":"2026-12","fromCategoryId":"to-budget","toCategoryId":"coffee","amountMinor":5,""" +
                """"assignments":[{"categoryId":"coffee","amountMinor":0}]}"""
        assertFalse(edit(QueuedEditKind.MOVE_BUDGET_MONEY, "move", undo).capped())
    }

    @Test
    fun queuedEditsGiveTheCategoriesTheyBudgetARow() {
        val edits =
            listOf(
                edit(QueuedEditKind.SET_CATEGORY_AMOUNT, "coffee", """{"month":"2026-12","amountMinor":5}"""),
                edit(QueuedEditKind.SET_CATEGORY_AMOUNT, "later", """{"month":"2027-01","amountMinor":5}"""),
                edit(QueuedEditKind.SET_CATEGORY_AMOUNT, "nothing", null),
                edit(
                    QueuedEditKind.APPLY_GOAL_TEMPLATES,
                    "goals",
                    """{"month":"2026-12","assignments":[{"categoryId":"fun","amountMinor":5}]}""",
                ),
                move("to-budget", "dining"),
                edit(QueuedEditKind.COPY_BUDGET_MONTH, "copy", """{"month":"2026-12","categoryIds":["copied"]}"""),
                edit(QueuedEditKind.SET_CATEGORY_CARRYOVER, "rolled", """{"month":"2026-11","enabled":true}"""),
                edit(QueuedEditKind.SET_CATEGORY_CARRYOVER, "soon", """{"month":"2027-01","enabled":true}"""),
                edit(QueuedEditKind.SET_CATEGORY_CARRYOVER, "never", """{"enabled":true}"""),
                edit(QueuedEditKind.DELETE_CATEGORY, "gone", null, target = "rent"),
                edit(QueuedEditKind.DELETE_CATEGORY_GROUP, "group", null),
                edit(QueuedEditKind.HOLD_BUDGET_NEXT_MONTH, "hold", """{"month":"2026-12","amountMinor":5}"""),
            )

        assertEquals(setOf("coffee", "fun", "dining", "copied", "rolled", "rent"), queuedBudgetRows(edits, "2026-12"))
    }

    @Test
    fun aDeleteMovesABudgetByTheCategorysOwnIncomeFlagAsActualDoes() {
        val month =
            payload(
                """{"categoryGroups":[{"id":"bills","categories":[{"id":"refund","is_income":true},{"id":"rent","is_income":false}]},""" +
                    """{"id":"income","is_income":true,"categories":[{"id":"salary"},{"id":"odd","is_income":false}]}]}""",
            )
        val homes = categoryHomes(month, mapOf("new" to "income"), emptyMap())
        val synced = mapOf("refund" to 300L, "odd" to 700L, "rent" to 100L, "salary" to 0L)
        val budgets = mutableMapOf<String, Long>()

        assertEquals(setOf("refund", "salary", "new"), homes.incomeCategoryIds)
        budgets.transferDeletedBudget(edit(QueuedEditKind.DELETE_CATEGORY, "refund", null, target = "rent"), synced, homes)
        budgets.transferDeletedBudget(edit(QueuedEditKind.DELETE_CATEGORY, "odd", null, target = "salary"), synced, homes)
        assertEquals(mapOf("rent" to 100L, "salary" to 700L), budgets)
    }

    @Test
    fun deletesMoveBudgetsAndSendTransactionsToTheirTransferCategory() {
        val month =
            payload(
                """{"categoryGroups":[{"id":"bills","categories":[{"id":"rent"},{"id":"water"},{"name":"no id"}]},""" +
                    """{"id":"income","is_income":true,"categories":[{"id":"salary"}]},{"categories":[{"id":"loose"}]}]}""",
            )
        val homes = categoryHomes(month, mapOf("new" to "bills"), mapOf("water" to "income"))

        assertEquals(mapOf("new" to "bills", "rent" to "bills", "water" to "income", "salary" to "income", "loose" to ""), homes.groupOf)
        assertEquals(setOf("income"), homes.incomeGroupIds)

        val budgets = mutableMapOf("rent" to 100L)
        val synced = mapOf("rent" to 100L, "salary" to 40L, "new" to 7L)
        assertEquals(
            setOf("salary"),
            budgets.transferDeletedBudget(edit(QueuedEditKind.DELETE_CATEGORY, "salary", null, target = "rent"), synced, homes),
        )
        assertEquals(100L, budgets["rent"])
        assertEquals(setOf("new"), budgets.transferDeletedBudget(edit(QueuedEditKind.DELETE_CATEGORY, "new", null), synced, homes))
        assertEquals(
            setOf("water"),
            budgets.transferDeletedBudget(edit(QueuedEditKind.DELETE_CATEGORY_GROUP, "income", null, target = "rent"), synced, homes),
        )
        assertEquals(100L, budgets["rent"])

        val transfers =
            pendingCategoryTransfers(
                listOf(
                    edit(QueuedEditKind.DELETE_CATEGORY, "water", null, target = "rent"),
                    edit(QueuedEditKind.DELETE_CATEGORY, "rent", null, target = "loose"),
                    edit(QueuedEditKind.DELETE_CATEGORY_GROUP, "income", null, target = "salary"),
                    edit(QueuedEditKind.RESTORE_CATEGORY, "x", null, target = "y"),
                    edit(QueuedEditKind.DELETE_CATEGORY, "new", null),
                ),
                mapOf("water" to "bills", "rent" to "bills", "salary" to "income", "pay" to "income"),
            )
        assertEquals(mapOf("water" to "loose", "rent" to "loose", "pay" to "salary"), transfers)
        val incoming = payload("""{"budgeted":1,"activity":2,"balance":3}""").withIncoming(TransferredFigures(1, 2, 3))
        assertEquals(listOf(2L, 4L, 6L), listOf(incoming.assignedMinor, incoming.activityMinor, incoming.balanceMinor))
        assertEquals(3L, payload("""{"balance":3}""").withIncoming(null).balanceMinor)
    }

    private fun encoded(
        kind: String,
        itemId: String,
        targetId: String?,
        payload: String?,
    ) = """{"moves":[{"kind":"$kind","itemId":"$itemId",""" +
        (targetId?.let { """"targetId":"$it",""" } ?: "") +
        (payload?.let { """"payloadJson":"$it",""" } ?: "") +
        """"desiredOrder":[]}]}"""

    private fun move(
        from: String,
        to: String,
    ) = edit(
        QueuedEditKind.MOVE_BUDGET_MONEY,
        "move",
        """{"month":"2026-12","fromCategoryId":"$from","toCategoryId":"$to","amountMinor":5}""",
    )

    private fun record(
        local: String?,
        remote: String?,
    ) = BudgetRecordEntity("budget", "budget-month", "2026-12", remote, "r", local, false, false, "g", null, null, null, null, null, null)
}

internal fun payload(json: String) = Json.parseToJsonElement(json).jsonObject

internal fun edit(
    kind: QueuedEditKind,
    itemId: String,
    payload: String? = null,
    target: String? = null,
    op: String = "$kind:$itemId:${payload.hashCode()}",
) = QueuedBudgetEdit(kind, itemId, target, payload?.let(::payload), op)
