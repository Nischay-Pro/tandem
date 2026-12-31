package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.state.formatLiveDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class RuleTextTest {
    private val usd = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, "before", false)

    @Test
    fun amountsReadAsMoneyAndRangesAsTwoAmounts(): Unit =
        runBlocking {
            val text =
                ruleText(
                    rule(
                        """
                        {"conditions":[
                          {"field":"amount","op":"is","value":-1250},
                          {"field":"amount","op":"isbetween","value":{"num1":1000,"num2":5000},"options":{"outflow":true}},
                          {"field":"payee","op":"oneOf","value":["p1","p2"]},
                          {"field":"notes","op":"contains","value":"1250"}
                        ],
                        "actions":[{"field":"amount","op":"set","value":300},{"field":"payee","op":"set","value":"p1"}]}
                        """,
                    ),
                    mapOf("payee" to mapOf("p1" to "Corner Cafe", "p2" to "Bakery")),
                    usd,
                )

            assertEquals(
                "Amount is -$12.50 · Money out is between $10.00 and $50.00 · Payee is one of Corner Cafe or Bakery · Notes contains 1250",
                text.conditions.load(maskNames = false),
            )
            assertEquals("Set amount to $3.00 · Set payee to Corner Cafe", text.actions.load(maskNames = false))
            assertNull(text.stage)
        }

    @Test
    fun unknownObjectValuesAreLeftOutAndMissingValuesStayReadable(): Unit =
        runBlocking {
            val text =
                ruleText(
                    rule(
                        """
                        {"stage":"post","conditions":[{"field":"amount","op":"isbetween","value":{"low":1}},{"field":"notes","op":"is"}]}
                        """,
                    ),
                    emptyMap(),
                    usd,
                )

            assertEquals("Amount is between · Notes is empty", text.conditions.load(maskNames = false))
            assertEquals("No actions", text.actions.load(maskNames = false))
            assertEquals("Runs last", text.stage?.load(maskNames = false))
        }

    @Test
    fun everyActionAndOperatorReadsAsASentence(): Unit =
        runBlocking {
            val text =
                ruleText(
                    rule(
                        """
                        {"stage":"pre","conditions":[
                          {"field":"amount","op":"lte","value":100,"options":{"inflow":true}},
                          {"field":"date","op":"weird","value":"x"}
                        ],
                        "actions":[
                          {"op":"append-notes","value":"a"},{"op":"prepend-notes","value":"b"},
                          {"op":"delete-transaction"},{"op":"link-schedule","value":"s"},{"op":"set-split-amount","value":1},
                          {"field":"cleared","op":"set","value":true},{"field":"cleared","op":"set","value":false},
                          {"field":"date","op":"set","value":"2026-01-01"}
                        ]}
                        """,
                    ),
                    emptyMap(),
                    usd,
                )

            assertEquals("Money in is at most $1.00 · Date weird x", text.conditions.load(maskNames = false))
            assertEquals(
                "Add “a” to end of notes · Add “b” to start of notes · Delete transaction · Link schedule · Split transaction · " +
                    "Mark cleared · Mark not cleared · Set date to ${formatLiveDate("2026-01-01")}",
                text.actions.load(maskNames = false),
            )
            assertEquals("Runs first", text.stage?.load(maskNames = false))
            assertEquals("Every transaction", ruleText(null, emptyMap(), usd).conditions.load(maskNames = false))
            assertEquals("Field", ruleFieldLabel(null).load(maskNames = false))
            assertEquals("Date", ruleFieldLabel("date").load(maskNames = false))
            assertEquals("field", ruleFieldNoun(null).load(maskNames = false))
            assertEquals("imported payee", ruleFieldNoun("imported_payee").load(maskNames = false))
            assertEquals("is about", ruleOperatorLabel("isapprox").load(maskNames = false))
            assertEquals("weird", ruleOperatorLabel("weird").load(maskNames = false))
        }

    @Test
    fun privacyHidesAmountsAndNamedValues(): Unit =
        runBlocking {
            val text =
                ruleText(
                    rule(
                        """
                        {"conditions":[
                          {"field":"amount","op":"isbetween","value":{"num1":1000,"num2":5000}},
                          {"field":"imported_payee","op":"contains","value":"Cafe"},
                          {"field":"notes","op":"contains","value":"rent"}
                        ],
                        "actions":[{"field":"category","op":"set","value":"c1"}]}
                        """,
                    ),
                    mapOf("category" to mapOf("c1" to "Eating out")),
                    usd,
                    RulePrivacy(hideAmounts = true, maskNames = true),
                )

            assertEquals(
                "Amount is between ••• and ••• · Imported payee contains ••••• · Notes contains rent",
                text.conditions.load(maskNames = false),
            )
            assertEquals("Set category to •••••", text.actions.load(maskNames = false))
        }

    private val tagging =
        """{"actions":[{"op":"append-notes","value":" #family-phone-plan #sam"}]}"""

    @Test
    fun hiddenNamesHideTheTagsARuleAddsToNotes(): Unit =
        runBlocking {
            val hidden = ruleText(rule(tagging), emptyMap(), usd, RulePrivacy(maskNames = true))
            assertEquals("Add “ #••••• #•••••” to end of notes", hidden.actions.load(maskNames = false))
            val shown = ruleText(rule(tagging), emptyMap(), usd)
            assertEquals("Add “ #family-phone-plan #sam” to end of notes", shown.actions.load(maskNames = false))
        }

    @Test
    fun aSharedBillMembersTagStaysReadable(): Unit =
        runBlocking {
            val privacy = RulePrivacy(maskNames = true, shownTags = setOf("sam"))
            val text = ruleText(rule(tagging), emptyMap(), usd, privacy)
            assertEquals("Add “ #••••• #sam” to end of notes", text.actions.load(maskNames = false))
        }

    @Test
    fun anyMatchRulesReadWithOrAndScheduleRulesNameTheirSchedule(): Unit =
        runBlocking {
            val names =
                mapOf(
                    "payee" to mapOf("p1" to "Noodle House", "p2" to "Pizza Place", "p3" to "Taco Stand"),
                    "schedule" to mapOf("s1" to "Rent"),
                )
            val oneOf =
                ruleText(
                    rule(
                        """
                        {"conditionsOp":"or","conditions":[
                          {"field":"payee","op":"is","value":"p1"},{"field":"payee","op":"is","value":"p2"},
                          {"field":"payee","op":"is","value":"p3"}
                        ],"actions":[{"op":"link-schedule","value":"s1"}]}
                        """,
                    ),
                    names,
                    usd,
                )
            assertEquals("Payee is one of Noodle House, Pizza Place or Taco Stand", oneOf.conditions.load(maskNames = false))
            assertEquals("Link to the Rent schedule", oneOf.actions.load(maskNames = false))
            val mixed =
                ruleText(
                    rule(
                        """
                        {"conditionsOp":"or","conditions":[
                          {"field":"payee","op":"is","value":"p1"},{"field":"notes","op":"contains","value":"lunch"},
                          {"field":"date","op":"isapprox","value":{"frequency":"monthly","start":"2026-07-05"}}
                        ]}
                        """,
                    ),
                    names,
                    usd,
                )
            assertEquals(
                "Payee is Noodle House or Notes contains lunch or Date is about Every month on the 5th",
                mixed.conditions.load(maskNames = false),
            )
        }

    @Test
    fun tagBudgetAndTextListComparisonsReadAsSentences(): Unit =
        runBlocking {
            val text =
                ruleText(
                    rule(
                        """
                        {"conditions":[
                          {"field":"notes","op":"hasTags","value":"#food #drink"},
                          {"field":"notes","op":"hasAnyTag","value":"#trip"},
                          {"field":"account","op":"onBudget","value":null},
                          {"field":"account","op":"offBudget","value":"a1"},
                          {"field":"imported_payee","op":"oneOf","value":["Cafe One","Cafe Two"]}
                        ]}
                        """,
                    ),
                    mapOf("account" to mapOf("a1" to "Checking")),
                    usd,
                )

            assertEquals(
                "Notes has all tags #food #drink · Notes has any tag #trip · Account is on budget · Account is off budget · " +
                    "Imported payee is one of Cafe One or Cafe Two",
                text.conditions.load(maskNames = false),
            )
            assertEquals("has all tags", ruleOperatorLabel("hasTags").load(maskNames = false))
            val emptyPayee =
                ruleText(
                    rule("""{"conditions":[{"field":"payee","op":"is","value":null},{"field":"payee","op":"isNot"}]}"""),
                    emptyMap(),
                    usd,
                )
            assertEquals("Payee is empty · Payee is not empty", emptyPayee.conditions.load(maskNames = false))
            val unknownSchedule =
                ruleText(rule("""{"conditions":[{"field":"schedule","op":"is","value":"gone"}]}"""), emptyMap(), usd)
            assertEquals("Schedule is", unknownSchedule.conditions.load(maskNames = false))
            assertEquals("is off budget", ruleOperatorLabel("offBudget").load(maskNames = false))
        }

    @Test
    fun textStartingWithAnUnclosedQuoteStaysReadable(): Unit =
        runBlocking {
            val text =
                ruleText(
                    rule(
                        """
                        {"conditions":[
                          {"field":"notes","op":"contains","value":"\"50"},
                          {"field":"amount","op":"is","value":"\"50"}
                        ]}
                        """,
                    ),
                    emptyMap(),
                    usd,
                )

            assertEquals("Notes contains \"50 · Amount is \"50", text.conditions.load(maskNames = false))
        }

    private fun rule(json: String): JsonObject = Json.parseToJsonElement(json.trimIndent()).jsonObject
}
