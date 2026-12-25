package app.tandemforactual.ui.core.state

import app.tandemforactual.data.actual.ShortMonths
import app.tandemforactual.data.actual.markDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class QueuedScheduleRuleTest {
    private val monthly = """{"frequency":"monthly","start":"2026-01-31","patterns":[]}"""

    private fun summary(dateJson: String) =
        LiveScheduleSummary("bill", "Bill", "2026-01-31", dateJson, null, null, null, -10_00, null, "is", true)

    private fun edit(date: String): JsonObject = buildJsonObject { put("date", Json.parseToJsonElement(date)) }

    @Test
    fun anEditedScheduleKeepsTheRuleOfItsBudget() {
        val last = summary(ShortMonths.LAST_DAY.markDate(monthly))
        assertEquals(ShortMonths.LAST_DAY, ShortMonths.markedInJson(last.withQueuedEdit(edit(monthly), emptyMap()).dateValueJson))
        val skip = summary(monthly)
        assertEquals(ShortMonths.SKIP, ShortMonths.markedInJson(skip.withQueuedEdit(edit(monthly), emptyMap()).dateValueJson))
    }

    @Test
    fun anEditedScheduleTakesTheRuleItIsGiven() {
        val plain = summary("\"2026-01-31\"")
        val edited = plain.withQueuedEdit(edit(monthly), emptyMap(), ShortMonths.LAST_DAY)
        assertEquals(ShortMonths.LAST_DAY, ShortMonths.markedInJson(edited.dateValueJson))
    }

    @Test
    fun aDateThatIsNotJsonSkips() {
        assertEquals(ShortMonths.SKIP, ShortMonths.markedInJson("not json"))
    }
}
