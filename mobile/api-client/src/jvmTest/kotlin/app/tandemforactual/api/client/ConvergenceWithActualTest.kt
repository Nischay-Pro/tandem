package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualRecord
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

    /** Sends an edit made on Monday, or [daysAgo], as the app's queue does. */
    private suspend fun sent(
        daysAgo: Int = 2,
        edit: suspend () -> Unit,
    ) = madeAt(System.currentTimeMillis() - daysAgo * DAY_MILLIS, edit)

    /** An edit Tandem asks about instead of sending it, since another device changed the same thing later. Nobody answers. */
    private suspend fun asks(
        daysAgo: Int = 2,
        edit: suspend () -> Unit,
    ) = assertEquals("changed_on_another_device", assertFailsWith<TandemApiException> { sent(daysAgo, edit) }.errorCode)

    private suspend fun assign(name: String) =
        client.setBudgetCategoryAmount(budgetId, category(name), month(0), 20_000, password, "amount $name")

    private suspend fun assignMoney() {
        asks { assign("Amount") }
        asks(daysAgo = 45) { assign("Old amount") }
        listOf("Only the phone", "Third amount").forEach { sent { assign(it) } }
    }

    /** The move that was undone before it was sent never leaves the app's queue, so there's nothing to play. */
    private suspend fun moveMoney() =
        asks {
            client.moveMoneyBetweenCategories(budgetId, month(0), category("Move from"), category("Move to"), 500, password, "move")
        }

    private suspend fun fillMonths() {
        asks { client.copyBudgetMonth(budgetId, month(2), password, "copy") }
        sent { client.applyBudgetGoalTemplates(budgetId, month(3), false, null, emptySet(), password, "templates") }
        asks { client.holdBudgetForNextMonth(budgetId, month(0), 1_000, password, "hold") }
    }

    private suspend fun changeCategories() {
        asks { client.setBudgetCategoryNote(budgetId, category("Note"), "Phone", password, "note") }
        asks { client.renameBudgetCategory(budgetId, category("Renamed"), "Renamed by phone", password, "rename") }
        sent { deleteCategory("Deleted source", into = "Deleted source into") }
        asks { deleteCategory("Deleted target", into = "Deleted target into") }
        asks { deleteCategory("Deleted and renamed", into = null) }
        val group = record("category-group", "Twin group A").id
        asks { client.manageBudgetCategory(budgetId, category("Regrouped"), "move", null, password, group, "regroup") }
        sent { client.manageBudgetCategory(budgetId, category("Third"), "move", category("First"), password, null, "reorder") }
    }

    private suspend fun deleteCategory(
        name: String,
        into: String?,
    ) {
        client.deleteBudgetCategory(budgetId, category(name), into?.let(::category), password, "delete $name")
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
        asks { schedule("Edited schedule", "edit", amount) }
        asks { schedule("Deleted schedule", "delete") }
        listOf("Skipped schedule" to "skip", "Posted schedule" to "post").forEach { (name, action) ->
            assertEquals("schedule_changed", assertFailsWith<TandemApiException> { sent { schedule(name, action) } }.errorCode)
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
        private const val DAY_MILLIS = 86_400_000L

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
