package app.tandemforactual.ui.feature.schedules

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.ScheduleSeed
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftProblem
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.SchedulePattern
import app.tandemforactual.ui.feature.schedules.components.savedAmounts
import app.tandemforactual.ui.feature.schedules.components.scheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.scheduleFields
import app.tandemforactual.ui.feature.schedules.components.typedAmountProblem
import app.tandemforactual.ui.feature.schedules.components.validationError
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_amount_too_many_decimals
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

class ScheduleDraftMappingTest {
    private fun format(minor: Long) = "%d.%02d".format(minor / 100, minor % 100)

    @Test
    fun aSpendingRangeIsEnteredWithoutSignsAndSavedSmallestFirst() {
        val schedule =
            LiveScheduleSummary(
                "power",
                "Power",
                "2026-12-03",
                """{"frequency":"monthly","start":"2026-11-03","interval":1,"custom":"kept","patterns":[{"type":"FR","value":-1}]}""",
                "checking",
                "Checking",
                "utility",
                null,
                -9_000L to -6_000L,
                "isbetween",
                true,
                postsTransaction = true,
            )
        val date = Json.parseToJsonElement(schedule.dateValueJson).jsonObject
        val values = scheduleDraftValues(schedule, date, "bills", ::format)
        assertEquals("60.00", values.amount)
        assertEquals("90.00", values.amountMax)
        assertEquals(listOf(SchedulePattern("FR", -1)), values.patterns)
        assertEquals("bills", values.categoryId)

        val fields = ScheduleEditDraft(values).scheduleFields(date, 6_000, 9_000, creating = false)

        assertEquals(Json.parseToJsonElement("""{"num1":-9000,"num2":-6000}"""), fields["amountRangeMinor"])
        val rule = fields["date"] as JsonObject
        assertEquals("\"kept\"", rule["custom"].toString())
        assertEquals("""[{"type":"FR","value":-1}]""", rule["patterns"].toString())
        assertEquals("\"bills\"", fields["categoryId"].toString())
        assertEquals("true", fields["postsTransaction"].toString())
    }

    @Test
    fun aRangeAcrossZeroKeepsItsSignsWhenSaved() {
        val schedule =
            LiveScheduleSummary(
                "refunds",
                "Refunds",
                "2026-12-03",
                "\"2026-12-03\"",
                "checking",
                "Checking",
                "shop",
                null,
                -5_000L to 5_000L,
                "isbetween",
                true,
            )
        val values = scheduleDraftValues(schedule, null, null, ::format)
        assertEquals("-50.00", values.amount)
        assertEquals("50.00", values.amountMax)
        val draft = ScheduleEditDraft(values)
        assertEquals(-5_000L to 5_000L, draft.savedAmounts(-5_000, 5_000))
        assertNull(draft.validationError(-5_000, 5_000, nameRequired = false))
        val fields = draft.scheduleFields(null, -5_000, 5_000, creating = false)
        assertEquals(Json.parseToJsonElement("""{"num1":-5000,"num2":5000}"""), fields["amountRangeMinor"])
        val spending = ScheduleEditDraft(values.copy(outflow = true))
        val spendingFields = spending.scheduleFields(null, -5_000, 3_000, creating = false)
        assertEquals(Json.parseToJsonElement("""{"num1":-5000,"num2":3000}"""), spendingFields["amountRangeMinor"])
        assertEquals(6_000L to 9_000L, spending.savedAmounts(-6_000, -9_000))
        assertEquals(5_000L to 5_000L, ScheduleEditDraft(values.copy(amountRule = "is")).savedAmounts(-5_000, 5_000))
    }

    @Test
    fun aRangeStoredLargerEndFirstOpensAndSavesInOrder() {
        fun opened(range: Pair<Long, Long>) =
            scheduleDraftValues(
                LiveScheduleSummary("gym", "Gym", "2026-12-03", "\"2026-12-03\"", "checking", null, "shop", null, range, "isbetween", true),
                null,
                null,
                ::format,
            )

        val spending = opened(-1_500L to -3_000L)
        assertEquals(listOf("15.00", "30.00"), listOf(spending.amount, spending.amountMax))
        assertNull(ScheduleEditDraft(spending).validationError(1_500, 3_000, nameRequired = false))
        assertEquals(
            Json.parseToJsonElement("""{"num1":-3000,"num2":-1500}"""),
            ScheduleEditDraft(spending).scheduleFields(null, 1_500, 3_000, creating = false)["amountRangeMinor"],
        )

        val acrossZero = opened(1_000L to -500L)
        assertEquals(listOf("-5.00", "10.00"), listOf(acrossZero.amount, acrossZero.amountMax))
        assertEquals(
            Json.parseToJsonElement("""{"num1":-500,"num2":1000}"""),
            ScheduleEditDraft(acrossZero).scheduleFields(null, -500, 1_000, creating = false)["amountRangeMinor"],
        )
    }

    @Test
    fun aTransactionStartsAMonthlyScheduleThatLeavesOutAnEmptyNameAndCategory() {
        val values = scheduleDraftValues(ScheduleSeed("t1", "checking", "gym", "", 4_550, "2026-11-20", "Gym"), ::format)
        val draft = ScheduleEditDraft(values)
        assertNull(draft.validationError(4_550, null, nameRequired = false))
        assertEquals("name", draft.validationError(4_550, null, nameRequired = true)?.field)
        assertEquals(ScheduleDraftProblem.NAME_MISSING, draft.validationError(4_550, null, nameRequired = true)?.problem)

        val fields = draft.scheduleFields(null, 4_550, null, creating = true)

        assertFalse("name" in fields || "categoryId" in fields)
        assertEquals("4550", fields["amountMinor"].toString())
        assertEquals("\"isapprox\"", fields["amountOp"].toString())
        assertEquals(
            Json.parseToJsonElement(
                """{"frequency":"monthly","interval":1,"start":"2026-11-20","patterns":[],"skipWeekend":false,""" +
                    """"weekendSolveMode":"after","endMode":"never"}""",
            ),
            fields["date"],
        )
    }

    @Test
    fun theDraftSurvivesBeingSavedAndRestored() {
        val values = ScheduleDraftValues(patterns = listOf(SchedulePattern("day", -1), SchedulePattern("MO", 2)), postsTransaction = true)
        assertEquals(values, ScheduleDraftValues.decode(values.encode()))
        val endsTooEarly =
            values.copy(accountId = "checking", payeeId = "gym", date = "2026-12-01", endMode = "on_date", endDate = "2026-11-01")
        assertEquals("endDate", ScheduleEditDraft(endsTooEarly).validationError(100, null, nameRequired = false)?.field)
        assertEquals(
            ScheduleDraftProblem.END_DATE_BEFORE_START,
            ScheduleEditDraft(endsTooEarly).validationError(100, null, nameRequired = false)?.problem,
        )
    }

    @Test
    fun scheduleAmountsStayWithinTheWriterLimit() {
        val draft = ScheduleEditDraft(ScheduleDraftValues(amountRule = "isbetween"))
        val limit = 1_000_000_000L

        assertEquals("amount", draft.validationError(limit + 1, null, nameRequired = false)?.field)
        assertEquals("maximum", draft.validationError(100, limit + 1, nameRequired = false)?.field)
        assertEquals("amount", draft.validationError(Long.MIN_VALUE, null, nameRequired = false)?.field)
    }

    @Test
    fun anAmountWithTooManyDecimalsIsFlaggedAsItIsTyped() {
        val usd = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, "before", false)
        assertNull(typedAmountProblem("", usd))
        assertNull(typedAmountProblem("45.00", usd))
        assertEquals(uiText(Res.string.transactions_amount_too_many_decimals, "12.00"), typedAmountProblem("45.006", usd))
    }

    @Test
    fun anUnchangedEditSendsTheFieldsTheScheduleAlreadyHad() {
        val schedule =
            LiveScheduleSummary(
                "rent",
                "Rent",
                "2026-12-03",
                """{"frequency":"monthly","start":"2026-11-03","interval":1}""",
                "checking",
                "Checking",
                "landlord",
                null,
                -120_000L to -120_000L,
                "is",
                true,
                postsTransaction = true,
            )
        val date = Json.parseToJsonElement(schedule.dateValueJson).jsonObject
        val draft = ScheduleEditDraft(scheduleDraftValues(schedule, date, "housing", ::format))

        assertFalse(draft.hasChanges)
        val fields = draft.scheduleFields(date, 120_000, 120_000, creating = false)

        assertEquals("\"Rent\"", fields["name"].toString())
        assertEquals("\"landlord\"", fields["payeeId"].toString())
        assertEquals("\"checking\"", fields["accountId"].toString())
        assertEquals("\"housing\"", fields["categoryId"].toString())
        assertEquals("-120000", fields["amountMinor"].toString())
        assertEquals("true", fields["postsTransaction"].toString())
    }

    private val monthlyRule =
        """{"frequency":"monthly","start":"2026-11-03","interval":2,"patterns":[{"type":"day","value":5},{"type":"day","value":20}],"skipWeekend":true,"weekendSolveMode":"before","endMode":"after_n_occurrences","endOccurrences":6}"""

    private fun monthlySchedule() =
        LiveScheduleSummary(
            "rent",
            "Rent",
            "2026-12-03",
            monthlyRule,
            "checking",
            "Checking",
            "landlord",
            null,
            -120_000L to -120_000L,
            "is",
            true,
        )

    @Test
    fun anUnchangedEditKeepsTheWholeDateRule() {
        val schedule = monthlySchedule()
        val date = Json.parseToJsonElement(monthlyRule).jsonObject
        val draft = ScheduleEditDraft(scheduleDraftValues(schedule, date, null, ::format))

        assertEquals(date, draft.scheduleFields(date, 120_000, 120_000, creating = false)["date"])
    }

    @Test
    fun editingTheIntervalChangesOnlyThatKeyOfTheDateRule() {
        val schedule = monthlySchedule()
        val date = Json.parseToJsonElement(monthlyRule).jsonObject
        val draft = ScheduleEditDraft(scheduleDraftValues(schedule, date, null, ::format))
        draft.intervalDraft = "3"

        val expected = JsonObject(date + ("interval" to Json.parseToJsonElement("3")))
        assertEquals(expected, draft.scheduleFields(date, 120_000, 120_000, creating = false)["date"])
    }

    @Test
    fun theDraftKnowsWhenItWasEdited() {
        val draft = ScheduleEditDraft(ScheduleDraftValues(amount = "45.00"))
        assertFalse(draft.hasChanges)
        draft.amountDraft = "45.01"
        assertTrue(draft.hasChanges)
    }
}
