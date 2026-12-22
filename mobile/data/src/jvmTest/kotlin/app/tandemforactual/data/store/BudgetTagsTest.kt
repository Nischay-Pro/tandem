package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BudgetTagsTest {
    private fun record(
        json: String?,
        type: String = "tag",
        local: String? = null,
        localDeleted: Boolean = false,
        remoteDeleted: Boolean = false,
    ) = BudgetRecordEntity(
        budgetId = "b",
        recordType = type,
        recordId = json.hashCode().toString(),
        remoteJson = json,
        remoteRevision = null,
        localJson = local,
        localDeleted = localDeleted,
        remoteDeleted = remoteDeleted,
        syncGeneration = "g",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
    )

    private val tags =
        budgetTags(
            listOf(
                record("""{"id":"2","tag":"trip","color":"#388E3C","description":"Holidays","hidden":false}"""),
                record("""{"id":"1","tag":"Food","color":null,"description":null,"hidden":true}"""),
                record("""{"id":"3","tag":"seafood"}"""),
                record("""{"id":"0","tag":"food"}"""),
                record("""{"id":"4","tag":"gone"}""", localDeleted = true),
                record("""{"id":"5","tag":"gone"}""", remoteDeleted = true),
                record("""{"id":"6","name":"payee"}""", type = "payee"),
                record("""{"tag":"no id"}"""),
                record("""{"id":"7"}"""),
                record("not json"),
            ),
        )

    @Test
    fun readsSavedTagsSortedByName() {
        assertEquals(listOf("food", "Food", "seafood", "trip"), tags.map { it.name })
        assertEquals(BudgetTag("2", "trip", "#388E3C", "Holidays", hidden = false), tags.last())
        assertEquals(BudgetTag("1", "Food", null, null, hidden = true), tags[1])
    }

    @Test
    fun findsTagsByNameAndQuery() {
        assertEquals("1", tags.tagNamed("Food")?.id)
        assertNull(tags.tagNamed("FOOD"))
        assertEquals(listOf("food", "Food", "seafood"), tags.tagsMatching("#fo").map { it.name })
        assertEquals(tags, tags.tagsMatching("#"))
        assertEquals(listOf("trip"), tags.tagsMatching("ri").map { it.name })
        assertEquals(listOf("food", "Food", "seafood"), tags.tagsMatching("#FD").map { it.name })
    }

    @Test
    fun countsTransactionsUsingEachTag() {
        assertEquals(mapOf("a" to 2, "b" to 1), tagUsage(listOf("#a #a #b", "#a", null, "##c")))
    }
}
