package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class TeachingWritesTest {
    @Test
    fun aMarkedWriteKeepsItsFieldsAndAddsTheMark() {
        val request =
            LocalWriteRequest(
                operationId = "op-1",
                idempotencyKey = "op-1",
                budgetId = "budget-1",
                recordType = "transaction",
                recordId = "tx-1",
                action = LocalWriteAction.CREATE,
                baseRevision = null,
                baseSnapshotJson = null,
                patchJson = """{"amount":-1250,"category":"cat-groceries"}""",
                optimisticJson = null,
                createdAtEpochMs = 1L,
            )

        assertEquals("""{"amount":-1250,"category":"cat-groceries","teaches_categories":true}""", request.teachingCategories().patchJson)
    }

    @Test
    fun theMarkIsLeftOutOfTheFieldsAWriteChanged() {
        val fields = Json.parseToJsonElement("""{"amount":-1250,"teaches_categories":true}""").jsonObject

        assertEquals("""{"amount":-1250}""", fields.withoutTeachMark().toString())
    }
}
