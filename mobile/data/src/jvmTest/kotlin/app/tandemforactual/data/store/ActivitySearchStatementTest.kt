package app.tandemforactual.data.store

import androidx.room3.useReaderConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the search statements ask of the database: the values they bind and the indexes they read through. */
class ActivitySearchStatementTest : ActivitySearchFixtures() {
    @Test
    fun everySearchStatementAsksForExactlyTheValuesItBinds() {
        val groups =
            listOf(
                null,
                ActivityScanGroup(listOf(ActivityScanFilter.Payees(setOf("p-cafe")), ActivityScanFilter.NoPayee)),
                ActivityScanGroup(listOf(ActivityScanFilter.UnknownPayee(setOf("p-cafe")), ActivityScanFilter.AbsAmount(450L))),
                ActivityScanGroup(listOf(ActivityScanFilter.AbsAmount(0L))),
            )
        val labelled =
            ActivitySearchLabels(
                payees = setOf("p-cafe"),
                accounts = setOf("checking"),
                categories = setOf("food"),
                offBudgetAccounts = setOf("savings"),
                transferPayees = setOf("p-market"),
                categoryRemap = mapOf("food" to "fun"),
            )
        val deleted =
            "deleted payee, account and category" to
                ActivitySearchSpec(
                    text = ActivitySearchText("x", payeeDeleted = true, accountDeleted = true, accountNone = true, categoryDeleted = true),
                    labels = ActivitySearchLabels(payees = setOf("p-cafe"), accounts = setOf("checking"), categories = setOf("food")),
                )
        val everySpec =
            (specs() + deleted).flatMap { entry ->
                listOf(entry, "${entry.first} labelled" to entry.second.copy(labels = labelled))
            }
        for ((name, spec) in everySpec) {
            for (group in groups) {
                for (key in listOf(ActivityScanKey("2026-10-02", 3.0, "x"), ActivityScanKey(null, 3.0, "x"))) {
                    val statement = stepStatement(BUDGET, spec, older = true, key = key, size = 4, group = group)
                    assertEquals(statement.sql.count { it == '?' }, statement.parts.binds.size, "$name $group")
                }
            }
        }
    }

    @Test
    fun everySearchStatementReadsOnlyTheRowsAfterTheKeyThroughAnIndex() =
        onBudget { repository ->
            val keys =
                listOf(
                    ActivityScanKey("2026-10-02", 3.0, "x") to true,
                    ActivityScanKey("2026-10-02", 3.0, "x") to false,
                    ActivityScanKey(null, 3.0, "x") to true,
                    ActivityScanKey(null, 3.0, "x") to false,
                )
            val spec = ActivitySearchSpec(text = ActivitySearchText("cafe", payeeIds = setOf("p-cafe")), tag = "Treat")
            for ((key, older) in keys) {
                val statement = stepStatement(BUDGET, spec, older, key, ACTIVITY_SEARCH_STEP)
                val plan =
                    repository.database.useReaderConnection { connection ->
                        connection.usePrepared("EXPLAIN QUERY PLAN ${statement.sql}") { rows ->
                            buildList {
                                while (rows.step()) add(rows.getText(PLAN_DETAIL_COLUMN))
                            }.joinToString("\n")
                        }
                    }
                assertFalse("TEMP B-TREE" in plan, plan)
                assertTrue(plan.lines().filter { "budget_records" in it }.all { "USING" in it }, plan)
            }
        }
}
