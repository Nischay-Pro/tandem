package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.actual.GoalTemplate
import app.tandemforactual.data.actual.GoalTemplateLimit
import app.tandemforactual.ui.core.format.load
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class GoalTemplateWordsTest {
    @Test
    fun templatesReadAsPlainWords(): Unit =
        runBlocking {
            val money: (Double) -> String = { "$" + it.toString().removeSuffix(".0") }
            assertEquals(
                "$50 a month, up to $200 a week, keeping any extra",
                describeGoalTemplate(
                    GoalTemplate("simple", monthly = 50.0, limit = GoalTemplateLimit(200.0, true, "weekly", "2027-01-04")),
                    money,
                ).load(maskNames = false),
            )
            assertEquals(
                "Top up to $5 a day · priority 2",
                describeGoalTemplate(
                    GoalTemplate("simple", priority = 2, limit = GoalTemplateLimit(5.0, period = "daily")),
                    money,
                ).load(maskNames = false),
            )
            assertEquals(
                "Save $300 by December 2026, spending from September 2026 · repeats every year",
                describeGoalTemplate(
                    GoalTemplate("spend", amount = 300.0, month = "2026-12", from = "2026-09", annual = true),
                    money,
                ).load(maskNames = false),
            )
            assertEquals(
                "Average of the last 3 months plus 10%",
                describeGoalTemplate(
                    GoalTemplate("average", numMonths = 3, adjustment = 10.0, adjustmentType = "percent"),
                    money,
                ).load(maskNames = false),
            )
            assertEquals(
                "Cover “Phone” minus $5",
                describeGoalTemplate(
                    GoalTemplate("schedule", name = "Phone", adjustment = -5.0, adjustmentType = "fixed"),
                    money,
                ).load(maskNames = false),
            )
            assertEquals(
                "$10 every 2 weeks from Jan 1, 2027",
                describeGoalTemplate(
                    GoalTemplate("periodic", amount = 10.0, period = "week", periodCount = 2, starting = "2027-01-01"),
                    money,
                ).load(maskNames = false),
            )
            assertEquals(
                "Can’t read “#template ?”",
                describeGoalTemplate(
                    GoalTemplate("error", directive = "error", priority = null, line = "#template ?"),
                    money,
                ).load(maskNames = false),
            )
        }

    @Test
    fun otherTemplatesReadAsPlainWords(): Unit =
        runBlocking {
            val money: (Double) -> String = { "$" + it.toString().removeSuffix(".0") }

            suspend fun words(template: GoalTemplate) = describeGoalTemplate(template, money).load(maskNames = false)

            assertEquals(
                "Save $40 by March 2027 · repeats every 2 months",
                words(GoalTemplate("by", amount = 40.0, month = "2027-03", annual = false, repeat = 2)),
            )
            assertEquals("Same as 1 month ago", words(GoalTemplate("copy", lookBack = 1)))
            assertEquals("12% of last month’s Pay", words(GoalTemplate("percentage", percent = 12.0, previous = true, category = "Pay")))
            assertEquals("Share of what’s left ×3", words(GoalTemplate("remainder", weight = 3)))
            assertEquals("Keep a balance of $900", words(GoalTemplate("goal", amount = 900.0)))
            assertEquals("Cover “Rent” in full", words(GoalTemplate("schedule", name = "Rent", full = true)))
            assertEquals(
                "$5 every week from Jan 1, 2027",
                words(GoalTemplate("periodic", amount = 5.0, period = "week", periodCount = 1, starting = "2027-01-01")),
            )
            assertEquals("Set in Actual", words(GoalTemplate("unknown")))
            assertEquals("$5 a month", words(GoalTemplate("periodic", amount = 5.0, periodCount = 1)))
            assertEquals("Hold no more than $60 a week", words(GoalTemplate("limit", limit = GoalTemplateLimit(60.0, period = "weekly"))))
            assertEquals("Hold no more than $60", words(GoalTemplate("limit", limit = GoalTemplateLimit(60.0))))
            assertEquals("Top up to the limit", words(GoalTemplate("refill")))
            assertEquals("Average weekly spending over the last 4 weeks", words(GoalTemplate("weeklyAverage", numWeeks = 4)))
            assertEquals(
                "Save $40 by March 2027 · repeats every month",
                words(GoalTemplate("by", amount = 40.0, month = "2027-03", annual = false)),
            )
            assertEquals("$20 a month, up to $60", words(GoalTemplate("simple", monthly = 20.0, limit = GoalTemplateLimit(60.0))))
            assertEquals("Top up to $60, keeping any extra", words(GoalTemplate("simple", limit = GoalTemplateLimit(60.0, hold = true))))
            assertEquals(
                "$7 every day from Jan 1, 2027",
                words(GoalTemplate("periodic", amount = 7.0, period = "day", periodCount = 1, starting = "2027-01-01")),
            )
        }
}
