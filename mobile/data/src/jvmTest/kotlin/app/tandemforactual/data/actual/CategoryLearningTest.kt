package app.tandemforactual.data.actual

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Learning a payee's category from the entries a form saves, as Actual's `updateCategoryRules` does. */
class CategoryLearningTest {
    private val fixture = editsFixture()
    private val groceries = fixture.id("categories", "Groceries")
    private val checking = fixture.id("accounts", "Checking")
    private val bakery = fixture.edits.createPayee("Corner Bakery")
    private val other = fixture.id("categories", "Dining")
    private val ours = mutableSetOf(bakery)
    private val fixtureRules = fixture.edits.loadRules().toSet()

    @Test
    fun theThirdAgreeingEntryCreatesTheRule() {
        add("2026-11-10", groceries)
        add("2026-11-11", groceries)
        assertEquals(emptyList(), rules())

        add("2026-11-12", groceries)

        assertEquals(listOf(groceries), rules().map { setCategory(it) })
        assertEquals(bakery, conditionPayee(rules().single()))
        assertFixtureRulesUntouched()
    }

    @Test
    fun aRuleThatSetsAnotherCategoryIsChangedAndOneThatAgreesIsLeftAlone() {
        val rule = insertSetter("is", other)
        learnThree()
        assertEquals(listOf(rule to groceries), rules().map { it.value("id") as String to setCategory(it) })

        val before = ruleMessages()
        add("2026-11-13", groceries)
        assertEquals(before, ruleMessages())
    }

    @Test
    fun aRuleForAnyOtherSortOfConditionDoesNotCountAsTheOnesForThePayee() {
        insertSetter("contains", other)

        learnThree()

        assertEquals(2, rules().size)
        assertEquals(setOf(other, groceries), rules().map { setCategory(it) }.toSet())
    }

    @Test
    fun aRuleOneOfSeveralPayeesThatAlreadySetsTheCategoryIsEnough() {
        fixture.edits.createRule(
            buildJsonObject {
                put("conditionsOp", "and")
                put(
                    "conditions",
                    JsonArray(
                        listOf(
                            buildJsonObject {
                                put("op", "oneOf")
                                put("field", "payee")
                                put("value", JsonArray(listOf(JsonPrimitive(bakery))))
                            },
                        ),
                    ),
                )
                put("actions", JsonArray(listOf(setAction(groceries))))
            },
        )

        learnThree()

        assertEquals(1, rules().size)
    }

    @Test
    fun aOneOfRuleForAnotherCategoryDoesNotStopTheRule() {
        insertSetter("oneOf", other)

        learnThree()

        assertEquals(setOf(other, groceries), rules().map { setCategory(it) }.toSet())
    }

    @Test
    fun nothingIsLearnedFromAnEntryNotSavedFromTheForm() {
        repeat(3) { add("2026-11-1$it", groceries, learn = false) }

        assertEquals(emptyList(), rules())
    }

    @Test
    fun nothingIsLearnedWhileTheBudgetSwitchIsOff() {
        fixture.writer.update("preferences", LEARN_CATEGORIES_PREFERENCE, mapOf("value" to "false"))

        learnThree()

        assertEquals(emptyList(), rules())
    }

    @Test
    fun nothingIsLearnedForAPayeeWithLearningOff() {
        fixture.writer.update("payees", bakery, mapOf("learn_categories" to 0L))

        learnThree()

        assertEquals(emptyList(), rules())
    }

    @Test
    fun entriesInAClosedAccountDoNotCount() {
        val old = fixture.id("accounts", "Savings")
        repeat(2) { add("2026-11-1$it", groceries, account = old, learn = false) }
        fixture.writer.update("accounts", old, mapOf("closed" to 1L))

        add("2026-11-12", groceries)

        assertEquals(emptyList(), rules())
    }

    @Test
    fun onlyTheFiveNewestEntriesAreLookedAt() {
        repeat(5) { add("2026-11-2$it", other, learn = false) }
        repeat(2) { add("2026-11-0${it + 1}", groceries) }

        assertEquals(emptyList(), rules())
    }

    @Test
    fun anEntryOutsideTheNewestFiveTeachesNothingEvenWhenItsCategoryIsCommon() {
        repeat(3) { add("2026-11-2$it", groceries, learn = false) }
        repeat(2) { add("2026-11-1$it", groceries, learn = false) }

        add("2026-11-01", groceries)

        assertEquals(emptyList(), rules())
    }

    @Test
    fun entriesMoreThanHalfAYearOlderThanTheSavedOneDoNotCount() {
        add("2025-01-10", groceries, learn = false)
        add("2025-01-11", groceries, learn = false)

        add("2026-11-12", groceries)

        assertEquals(emptyList(), rules())
    }

    @Test
    fun aNewestEntryWithoutACategoryLearnsNothing() {
        repeat(3) { add("2026-11-1$it", groceries, learn = false) }
        add("2026-11-20", null, learn = false)

        add("2026-11-05", groceries)

        assertEquals(emptyList(), rules())
    }

    @Test
    fun aChangeThatLeavesTheCategoryAloneTeachesNothing() {
        val entries = (0 until 3).map { add("2026-11-1$it", groceries, learn = false) }

        submit(entries.first(), "update", buildJsonObject { put("notes", "Rye loaf") })

        assertEquals(emptyList(), rules())
    }

    @Test
    fun aDeleteTeachesNothing() {
        val entries = (0 until 3).map { add("2026-11-1$it", groceries, learn = false) }

        submit(entries.first(), "delete", JsonObject(emptyMap()))

        assertEquals(emptyList(), rules())
    }

    @Test
    fun anEntryAddedWithoutACategoryTeachesNothing() {
        repeat(3) { add("2026-11-1$it", groceries, learn = false) }

        add("2026-11-05", null)

        assertEquals(emptyList(), rules())
    }

    @Test
    fun aChangedCategoryOnAnEntryTeachesTheNewOne() {
        repeat(2) { add("2026-11-1$it", groceries, learn = false) }
        val entry = add("2026-11-12", other, learn = false)

        submit(entry, "update", buildJsonObject { put("category", groceries) })

        assertEquals(listOf(groceries), rules().map { setCategory(it) })
    }

    @Test
    fun theLinesOfASplitCountAsEntries() {
        val parent = UUID.randomUUID().toString()
        add("2026-11-12", null, id = parent, amount = -900L, lines = splitLines(3))

        assertEquals(listOf(groceries), rules().map { setCategory(it) })
    }

    @Test
    fun aRepeatedOperationTeachesNothingNew() {
        learnThree()
        val operation = UUID.randomUUID().toString()
        val entry = add("2026-11-14", groceries, operation = operation)
        fixture.db.execute("UPDATE rules SET tombstone = 1")

        add("2026-11-14", groceries, id = entry, operation = operation)

        assertEquals(emptyList(), rules())
    }

    @Test
    fun aLearnedRuleLeavesAnEntrySavedWithAnotherCategoryAsItWas() {
        learnThree()

        val entry = add("2026-11-15", other)

        assertEquals(other, ActualBudgetReader(fixture.db).transaction(entry)!!.value("category"))
        assertEquals(listOf(groceries), rules().map { setCategory(it) })
    }

    @Test
    fun aDeadAccountDoesNotCount() {
        val old = fixture.id("accounts", "Savings")
        repeat(2) { add("2026-11-1$it", groceries, account = old, learn = false) }
        fixture.writer.delete("accounts", old)

        add("2026-11-12", groceries)

        assertEquals(emptyList(), rules())
    }

    @Test
    fun aDeadCategoryDoesNotCountNorIsLearned() {
        repeat(3) { add("2026-11-0${it + 1}", other, learn = false) }
        fixture.writer.delete("categories", other)

        add("2026-11-12", groceries)

        assertEquals(emptyList(), rules())
    }

    @Test
    fun aSplitSaveLearnsOnlyFromTheLinesItGaveACategory() {
        val parent = UUID.randomUUID().toString()
        add("2026-11-12", null, learn = false, id = parent, amount = -900L, lines = splitLines(3))
        val lineIds = (transactionOrNull(parent)!!["subtransactions"] as JsonArray).map { (it as JsonObject).value("id") as String }

        val resplit =
            JsonArray(
                lineIds.map { id ->
                    buildJsonObject {
                        put("id", id)
                        put("amount", -300L)
                    }
                },
            )
        submit(parent, "update", buildJsonObject { put("subtransactions", resplit) })

        assertEquals(emptyList(), rules())
    }

    @Test
    fun aRuleOnAPayeeThatWasMergedAwayIsChangedInsteadOfDuplicated() {
        val merged = fixture.edits.createPayee("Corner Bakery and Café")
        ours += merged
        insertSetter("is", other)
        fixture.db.execute("UPDATE payee_mapping SET targetId = ? WHERE id = ?", merged, bakery)

        repeat(3) { add("2026-11-1$it", groceries, payee = merged) }

        val rule = rules().single()
        assertEquals(groceries, setCategory(rule))
        assertEquals(merged, conditionPayee(rule))
        assertFixtureRulesUntouched()
    }

    @Test
    fun aRuleSettingACategoryThatWasMovedAlreadyAgreesAndIsLeftAlone() {
        insertSetter("is", other)
        fixture.db.execute("UPDATE category_mapping SET transferId = ? WHERE id = ?", groceries, other)
        val before = ruleMessages()

        learnThree()

        assertEquals(before, ruleMessages())
        assertEquals(1, rules().size)
    }

    @Test
    fun anAmountOnlySplitEditThatSendsTheSameCategoriesTeachesNothing() {
        val parent = UUID.randomUUID().toString()
        add("2026-11-12", null, learn = false, id = parent, amount = -900L, lines = splitLines(3))
        val lineIds = (transactionOrNull(parent)!!["subtransactions"] as JsonArray).map { (it as JsonObject).value("id") as String }

        val resplit =
            JsonArray(
                lineIds.map { id ->
                    buildJsonObject {
                        put("id", id)
                        put("amount", -300L)
                        put("category", groceries)
                    }
                },
            )
        submit(parent, "update", buildJsonObject { put("subtransactions", resplit) })

        assertEquals(emptyList(), rules())
        assertFixtureRulesUntouched()
    }

    @Test
    fun theMostCommonCategoryAmongTheNewestEntriesWins() {
        assertNull(probableCategory(emptyList()))
        assertNull(probableCategory(listOf(null, "a", "a", "a")))
        assertNull(probableCategory(listOf("a", "a", "b", "b", "c")))
        assertEquals("b", probableCategory(listOf("a", "b", "b", "b", "a")))
        assertEquals("a", probableCategory(listOf("a", "b", "a", null, "a")))
    }

    private fun splitLines(count: Int) =
        JsonArray(
            (0 until count).map {
                buildJsonObject {
                    put("amount", -300L)
                    put("category", groceries)
                }
            },
        )

    private fun learnThree() = repeat(3) { add("2026-11-1$it", groceries) }

    private fun add(
        date: String,
        category: String?,
        learn: Boolean = true,
        account: String = checking,
        payee: String = bakery,
        id: String = UUID.randomUUID().toString(),
        amount: Long = -1250L,
        lines: JsonArray? = null,
        operation: String = UUID.randomUUID().toString(),
    ): String {
        val patch =
            buildJsonObject {
                put("account", account)
                put("amount", amount)
                put("date", date)
                put("payee", payee)
                put("category", category?.let(::JsonPrimitive) ?: JsonNull)
                put("notes", JsonNull)
                put("cleared", false)
                lines?.let { put("subtransactions", it) }
            }
        submit(id, "create", patch, learn = learn, operation = operation)
        return id
    }

    private fun submit(
        id: String,
        action: String,
        patch: JsonObject,
        base: JsonObject? = null,
        learn: Boolean = true,
        operation: String = UUID.randomUUID().toString(),
    ) {
        val outcome = fixture.transactions.submit(operation, id, action, patch, base ?: transactionOrNull(id), learnCategories = learn)
        assertEquals(OperationStatus.COMMITTED, outcome.status, outcome.toString())
    }

    private fun transactionOrNull(id: String) = ActualBudgetReader(fixture.db).transaction(id)

    private fun insertSetter(
        op: String,
        category: String,
    ): String =
        fixture.edits.createRule(
            buildJsonObject {
                put("conditionsOp", "and")
                put(
                    "conditions",
                    JsonArray(
                        listOf(
                            buildJsonObject {
                                put("op", op)
                                put("field", "payee")
                                put("value", if (op == "oneOf") JsonArray(listOf(JsonPrimitive(bakery))) else JsonPrimitive(bakery))
                            },
                        ),
                    ),
                )
                put("actions", JsonArray(listOf(setAction(category))))
            },
        )

    private fun setAction(category: String) =
        buildJsonObject {
            put("op", "set")
            put("field", "category")
            put("value", category)
        }

    private fun rules(): List<JsonObject> = fixture.edits.loadRules().filter { it.isOurs() }

    private fun JsonObject.isOurs() = ours.any { it in getValue("conditions").toString() }

    private fun assertFixtureRulesUntouched() {
        val others = fixture.edits.loadRules().filterNot { it.isOurs() }
        assertEquals(fixtureRules, others.toSet())
    }

    private fun setCategory(rule: JsonObject) = ((rule.getValue("actions") as JsonArray).single() as JsonObject).value("value")

    private fun conditionPayee(rule: JsonObject) = ((rule.getValue("conditions") as JsonArray).single() as JsonObject).value("value")

    private fun ruleMessages() = (fixture.one("SELECT COUNT(*) AS n FROM messages_crdt WHERE dataset = 'rules'")!!["n"] as Number).toLong()
}
