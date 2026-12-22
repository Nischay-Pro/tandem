package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualRecord
import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.data.actual.OperationStatus
import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Runs only with ACTUAL_TWIN_URLS set: plays Tandem as the offline phone of `scripts/actual-fixtures/twin-run.mjs`,
 * making the edits listed there under the same names. That script then compares the budget with one Actual's own client
 * edited. The budget opens as it was on Monday, and the edits go out on Wednesday, after Tuesday's changes arrived.
 */
class ConvergenceWithActualTest {
    private val servers =
        System
            .getenv("ACTUAL_TWIN_URLS")
            ?.split(' ')
            .orEmpty()

    @Test
    fun sendsWhatThePhoneChangedOffline(): Unit =
        runBlocking {
            servers.forEach { url ->
                val client = TandemApiClient(allowInsecurePrivateNetwork = true, http = HttpClient(Java), budgetFiles = TempBudgetFiles())
                client.signInWithPassword(url, System.getenv("ACTUAL_TEST_PASSWORD") ?: "demo-password", "Phone")
                val twins = client.listBudgets().filter { it.name.startsWith("Twin played by Tandem") }
                assertTrue(twins.isNotEmpty())
                twins.forEach { OfflinePhone.open(client, it).play() }
                client.close()
            }
        }
}

/** Monday's edits to [budgetId], made against the [monday] records, that leave when the phone is back on Wednesday. */
private class OfflinePhone(
    private val client: TandemApiClient,
    private val budgetId: String,
    private val password: String?,
    private val monday: List<ActualRecord>,
) {
    private val thisMonth = System.getenv("ACTUAL_TWIN_MONTH")?.let(YearMonth::parse) ?: YearMonth.now(ZoneOffset.UTC)

    private fun record(
        type: String,
        name: String,
        field: String = "name",
    ) = monday.single { it.type == type && it.body[field] == JsonPrimitive(name) }

    private fun category(name: String) = record("category", name).id

    private fun month(offset: Long) = thisMonth.plusMonths(offset).toString()

    suspend fun play() {
        assignMoney()
        moveMoney()
        fillMonths()
        changeCategories()
        changeTransactions()
        changeSchedules()
        client.budget(budgetId, password).sync()
    }

    private suspend fun assignMoney() {
        listOf("Amount", "Old amount", "Only the phone", "Third amount").forEach {
            client.setBudgetCategoryAmount(budgetId, category(it), month(0), 20_000, password, "amount $it")
        }
    }

    private suspend fun moveMoney() {
        client.moveMoneyBetweenCategories(budgetId, month(0), category("Move from"), category("Move to"), 500, password, "move")
        val undone = MovedMoney(category("Undo from"), category("Undo to"), amount = 500, fromAssigned = 5_000, toAssigned = 1_000)
        client.moveMoneyBetweenCategories(budgetId, month(4), undone.fromCategoryId, undone.toCategoryId, undone.amount, password, "moved")
        client.undoMoneyMove(budgetId, month(4), undone, password, "undone")
    }

    private suspend fun fillMonths() {
        client.copyBudgetMonth(budgetId, month(2), password, "copy")
        client.applyBudgetGoalTemplates(budgetId, month(3), false, null, emptySet(), password, "templates")
        client.holdBudgetForNextMonth(budgetId, month(0), 1_000, password, "hold")
    }

    private suspend fun changeCategories() {
        client.setBudgetCategoryNote(budgetId, category("Note"), "Phone", password, "note")
        client.renameBudgetCategory(budgetId, category("Renamed"), "Renamed by phone", password, "rename")
        mapOf(
            "Deleted source" to "Deleted source into",
            "Deleted target" to "Deleted target into",
            "Deleted and renamed" to null,
        ).forEach { (name, into) ->
            client.deleteBudgetCategory(budgetId, category(name), into?.let(::category), password, "delete $name")
        }
        val group = record("category-group", "Twin group A").id
        client.manageBudgetCategory(budgetId, category("Regrouped"), "move", null, password, group, "regroup")
        client.manageBudgetCategory(budgetId, category("Third"), "move", category("First"), password, null, "reorder")
    }

    private suspend fun changeTransactions() {
        assertEquals(OperationStatus.CONFLICT, changeAmount("Same field"))
        assertEquals(OperationStatus.COMMITTED, changeAmount("Two fields"))
        assertEquals(OperationStatus.COMMITTED, changeAmount("Third transaction"))
        assertEquals(OperationStatus.CONFLICT, submit("Deleted", "delete", JsonObject(emptyMap())))
    }

    private suspend fun changeAmount(notes: String) = submit(notes, "update", buildJsonObject { put("amount", -2_000) })

    private suspend fun submit(
        notes: String,
        action: String,
        patch: JsonObject,
    ): OperationStatus {
        val transaction = record("transaction", notes, field = "notes")
        val budget = client.budget(budgetId, password).also { it.sync() }
        return budget.submit("$action $notes", transaction.id, action, patch, transaction.body).status
    }

    private suspend fun changeSchedules() {
        val amount =
            buildJsonObject {
                put("amountMinor", -2_000)
                put("amountOp", "is")
            }
        schedule("Edited schedule", "edit", amount)
        schedule("Deleted schedule", "delete")
        listOf("Skipped schedule" to "skip", "Posted schedule" to "post").forEach { (name, action) ->
            assertEquals("schedule_changed", assertFailsWith<TandemApiException> { schedule(name, action) }.errorCode)
        }
    }

    private suspend fun schedule(
        name: String,
        action: String,
        fields: JsonObject? = null,
    ) {
        val schedule = record("schedule", name)
        val next = (schedule.body.getValue("next_date") as JsonPrimitive).content
        client.manageBudgetSchedule(budgetId, schedule.id, action, null, password, fields, next, "$action $name")
    }

    companion object {
        suspend fun open(
            client: TandemApiClient,
            budget: BudgetCatalogItem,
        ): OfflinePhone {
            val password = (System.getenv("ACTUAL_TEST_BUDGET_PASSWORD") ?: "budget-secret").takeIf { budget.isEncrypted }
            val monday = client.budget(budget.budgetId, password).snapshot(LocalDate.now().toString()).records
            return OfflinePhone(client, budget.budgetId, password, monday)
        }
    }
}
