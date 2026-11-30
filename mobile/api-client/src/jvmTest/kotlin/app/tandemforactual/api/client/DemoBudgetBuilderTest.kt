package app.tandemforactual.api.client

import app.tandemforactual.data.store.RemoteBudgetSnapshot
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class DemoBudgetBuilderTest {
    private val resources = File("../composeApp/src/commonMain/composeResources/files")
    private val emptyBudget = resources.resolve("empty-budget.sqlite").readBytes()
    private val demoJson = resources.resolve("demo-budget.json").readText()

    private fun build(
        variant: String,
        today: String,
    ): Pair<RemoteBudgetSnapshot, TempBudgetFiles> {
        val files = TempBudgetFiles()
        val snapshot =
            DemoBudgetBuilder(files, { 1_800_000_000_000L }, { UUID.randomUUID().toString() })
                .build("demo:$variant", variant, emptyBudget, demoJson, today)
        return snapshot to files
    }

    private fun RemoteBudgetSnapshot.named(type: String): Set<String> =
        records
            .filter { it.recordType == type }
            .mapNotNull {
                Json
                    .parseToJsonElement(it.bodyJson)
                    .jsonObject["name"]
                    ?.jsonPrimitive
                    ?.content
            }.toSet()

    @Test
    fun theEnvelopeSampleIsBuiltWithoutAServerAndEndsToday() {
        val (snapshot, files) = build("envelope", "2027-02-10")
        assertEquals("demo:envelope", snapshot.budgetId)
        assertTrue(
            files.directory
                .listFiles()
                .orEmpty()
                .isEmpty(),
        )
        assertEquals(
            setOf("Everyday checking", "High-yield savings", "Rewards credit card", "Cash wallet", "Brokerage", "Car loan"),
            snapshot.named("account"),
        )
        val categories = snapshot.named("category")
        assertTrue("Salary" in categories && "Groceries" in categories && "Starting Balances" in categories, categories.toString())
        assertFalse("Food" in categories)
        assertFalse("Usual Expenses" in snapshot.named("category-group"))
        val dates = snapshot.records.filter { it.recordType == "transaction" }.mapNotNull { it.recordDate }
        assertTrue(dates.size > 400, dates.size.toString())
        assertTrue(dates.all { it <= "2027-02-10" }, dates.max())
        assertTrue(dates.any { it.startsWith("2027-02") })
        assertTrue(dates.min().startsWith("2026-02"), dates.min())
        assertTrue(snapshot.records.any { it.recordType == "budget-month" && it.recordId == "2027-02" })
        assertEquals(6, snapshot.named("schedule").size)
        val rules = snapshot.records.filter { it.recordType == "rule" }.map { it.bodyJson }
        assertTrue(rules.size >= 5, rules.size.toString())
        assertTrue(rules.any { "BIGBOX" in it })
    }

    @Test
    fun theTrackingSampleIsATrackingBudget() {
        val (snapshot, _) = build("tracking", "2026-11-20")
        assertEquals("demo:tracking", snapshot.budgetId)
        assertEquals("tracking", snapshot.displaySettings?.budgetType)
        assertTrue(
            snapshot.records
                .filter { it.recordType == "transaction" }
                .mapNotNull { it.recordDate }
                .all { it <= "2026-11-20" },
        )
    }
}
