package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

class ActualRuleEngineTest {
    private fun fixtureDb(): ActualDatabase {
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/rules-parity/budget.zip")).readBytes())
        val file =
            File.createTempFile("rules", ".sqlite").apply {
                writeBytes(entries.getValue("db.sqlite"))
                deleteOnExit()
            }
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        val store = ActualMessageStore(db)
        val clock = store.loadClock()
        val server = SyncProtocol.decodeResponse(checkNotNull(javaClass.getResource("/actual/rules-parity/sync-response.bin")).readBytes())
        runBlocking {
            ActualSyncEngine(
                store,
                { request -> SyncResponse(server.messages.filter { it.timestamp > request.since }, server.merkle) },
                "g",
                "f",
            ) {
                System.currentTimeMillis()
            }.fullSync(clock, null)
        }
        return db
    }

    private fun toKotlin(element: JsonElement): Any? =
        when (element) {
            JsonNull -> {
                null
            }

            is JsonPrimitive -> {
                if (element.isString) {
                    element.content
                } else {
                    element.booleanOrNull ?: element.longOrNull
                        ?: element.content.toDouble()
                }
            }

            is JsonArray -> {
                element.map(::toKotlin)
            }

            is JsonObject -> {
                element.mapValues { toKotlin(it.value) }
            }
        }

    private fun toJson(value: Any?): JsonElement =
        when (value) {
            null -> JsonNull
            is Boolean -> JsonPrimitive(value)
            is Number -> JsonPrimitive(value.toLong())
            is String -> JsonPrimitive(value)
            is List<*> -> JsonArray(value.map(::toJson))
            is Map<*, *> -> JsonObject(value.entries.associate { it.key as String to toJson(it.value) })
            else -> error("unexpected $value")
        }

    private fun normalize(element: JsonElement): JsonElement =
        when (element) {
            is JsonObject -> {
                JsonObject(
                    element.filterKeys { !it.startsWith("_") }.mapValues { (key, value) ->
                        if (key == "id" &&
                            element["is_child"] == JsonPrimitive(true)
                        ) {
                            JsonPrimitive("child")
                        } else {
                            normalize(value)
                        }
                    },
                )
            }

            is JsonArray -> {
                JsonArray(element.map(::normalize))
            }

            else -> {
                element
            }
        }

    @Test
    fun findsPaymentsCarryingATag() {
        val db = fixtureDb()
        val account = db.first("SELECT id FROM accounts WHERE tombstone = 0")!!["id"]
        db.execute(
            "INSERT INTO transactions (id, acct, amount, date, notes, isParent, isChild, tombstone, cleared, sort_order) VALUES " +
                "('zelle-1', ?, 4000, 20261103, 'Zelle #phone-plan #alex', 0, 0, 0, 1, 1), " +
                "('zelle-2', ?, 4000, 20261104, '#phone-plan2', 0, 0, 0, 1, 2), " +
                "('zelle-3', ?, 4000, 20250104, '#phone-plan', 0, 0, 0, 1, 3)",
            account,
            account,
            account,
        )
        val found = ActualBudgetReader(db).taggedPayments("phone-plan", "2026-01-01")
        assertEquals(listOf("zelle-1"), found.map { it.id })
        assertEquals("2026-11-03", found.single().date)
        assertEquals(4000, found.single().amountMinor)
    }

    @Test
    fun previewsWhichTransactionsARuleMatches() {
        val db = fixtureDb()
        val engine = ActualRuleEngine(db) { error("unused") }
        val account = db.first("SELECT id FROM accounts WHERE tombstone = 0")!!["id"]
        db.execute(
            "INSERT INTO transactions (id, acct, amount, date, isParent, isChild, tombstone, cleared, sort_order) " +
                "VALUES ('preview-1', ?, -4321, 20261120, 0, 0, 0, 1, 1)",
            account,
        )
        val row = db.first("SELECT id, amount FROM v_transactions WHERE is_parent = 0 ORDER BY date DESC")!!
        val rule =
            kotlinx.serialization.json.Json
                .parseToJsonElement(
                    """{"conditionsOp":"and","conditions":[{"op":"is","field":"amount","type":"number","value":${row["amount"]}}]}""",
                ).jsonObject
        assertTrue(row["id"] in engine.preview(rule))
        assertEquals(emptyList(), engine.preview(kotlinx.serialization.json.JsonObject(emptyMap())))
        assertEquals(1, engine.preview(rule, limit = 1).size)
        val wire =
            kotlinx.serialization.json.Json
                .parseToJsonElement(
                    """{"conditionsOp":"or","conditions":[{"field":"amount","op":"is","amountMinor":-4321},""" +
                        """{"field":"notes","op":"is","ids":["x"]},""" +
                        """{"field":"notes","op":"contains","range":{"num1":1,"num2":2},"inflow":true},{"field":"notes","op":"is"}]}""",
                ).jsonObject
        assertTrue("preview-1" in engine.preview(wire))
        val health = ActualDataHealth(db).rows(listOf(row["id"] as String))
        assertEquals(row["amount"], health.single().amount)
    }

    @Test
    fun matchesDateBetweenRulesInclusively() {
        val db = fixtureDb()
        val engine = ActualRuleEngine(db) { error("unused") }
        db.execute(
            "INSERT INTO rules (id, stage, conditions_op, conditions, actions, tombstone) VALUES ('date-range', 'post', 'and', ?, ?, 0)",
            """[{"op":"isbetween","field":"date","value":{"num1":"2026-11-30","num2":"2026-11-01"}}]""",
            """[{"op":"set","field":"notes","value":"November"}]""",
        )

        fun notes(date: String?) = engine.run(mapOf("id" to "t", "date" to date, "amount" to -100L)) { "generated" }["notes"]
        assertEquals(listOf("November", "November", "November"), listOf("2026-11-01", "2026-11-15", "2026-11-30").map(::notes))
        assertEquals(listOf(null, null, null), listOf("2026-10-31", "2026-12-01", null).map(::notes))
    }

    @Test
    fun aRuleWithAConditionTandemDoesNotKnowNeverMatches() {
        val db = fixtureDb()
        val engine = ActualRuleEngine(db) { error("unused") }
        val matching = """{"op":"is","field":"amount","value":-777}"""
        val unknown =
            listOf(
                """{"op":"is","field":"account_group","value":"g1"}""",
                """{"op":"isNot","field":"account_group","value":"g1"}""",
                """{"op":"soundsLike","field":"notes","value":"x"}""",
            )
        val rules = unknown.flatMap { condition -> listOf("and", "or").map { op -> op to "[$matching,$condition]" } }
        rules.forEachIndexed { index, (op, conditions) ->
            db.execute(
                "INSERT INTO rules (id, stage, conditions_op, conditions, actions, tombstone) VALUES (?, 'post', ?, ?, ?, 0)",
                "unknown-$index",
                op,
                conditions,
                """[{"op":"set","field":"notes","value":"Matched"}]""",
            )
            val preview = Json.parseToJsonElement("""{"conditionsOp":"$op","conditions":$conditions}""").jsonObject
            assertEquals(emptyList(), engine.preview(preview), conditions)
        }
        assertEquals(null, engine.run(mapOf("id" to "t", "date" to "2026-11-02", "amount" to -777L)) { "generated" }["notes"])
        assertTrue(engine.rankedIds().none { it.startsWith("unknown-") })
    }

    @Test
    fun idConditionsKeepTheCaseOfTheIdsTheyCompare() {
        val db = fixtureDb()
        val engine = ActualRuleEngine(db) { error("unused") }
        db.execute(
            "INSERT INTO rules (id, stage, conditions_op, conditions, actions, tombstone) VALUES ('mixed-case', 'post', 'and', ?, ?, 0)",
            """[{"op":"is","field":"payee","value":"Payee-AB"},{"op":"oneOf","field":"account","value":["Acct-1"]},""" +
                """{"op":"is","field":"imported_payee","value":"Shop"}]""",
            """[{"op":"set","field":"notes","value":"Matched"}]""",
        )

        fun notes(payee: String) =
            engine.run(
                mapOf(
                    "id" to "t",
                    "date" to "2026-11-02",
                    "amount" to -1L,
                    "payee" to payee,
                    "account" to "Acct-1",
                    "imported_payee" to "SHOP",
                ),
            ) {
                "generated"
            }["notes"]
        assertEquals("Matched", notes("Payee-AB"))
        assertEquals(null, notes("payee-ab"))
    }

    @Test
    fun approximateAmountsAndSplitPercentagesRoundLikeJavaScript() {
        val db = fixtureDb()
        val engine = ActualRuleEngine(db) { error("unused") }
        db.execute(
            "INSERT INTO rules (id, stage, conditions_op, conditions, actions, tombstone) VALUES ('approx', 'post', 'and', ?, ?, 0)",
            """[{"op":"isapprox","field":"amount","value":-300}]""",
            """[{"op":"set","field":"notes","value":"About 3"}]""",
        )
        db.execute(
            "INSERT INTO rules (id, stage, conditions_op, conditions, actions, tombstone) VALUES ('split', 'post', 'and', ?, ?, 0)",
            """[{"op":"is","field":"amount","value":-103}]""",
            """[{"op":"set-split-amount","field":"amount","value":50,"options":{"splitIndex":1,"method":"fixed-percent"}},""" +
                """{"op":"set-split-amount","field":"amount","options":{"splitIndex":2,"method":"remainder"}}]""",
        )

        fun notes(amount: Long) = engine.run(mapOf("id" to "t", "date" to "2026-11-02", "amount" to amount)) { "generated" }["notes"]
        assertEquals(listOf("About 3", "About 3", null), listOf(-323L, -277L, -324L).map(::notes))

        var next = 0
        val split = engine.run(mapOf("id" to "t", "date" to "2026-11-02", "amount" to -103L)) { "child-${next++}" }

        @Suppress("UNCHECKED_CAST")
        val children = split["subtransactions"] as List<Map<String, Any?>>
        assertEquals(listOf(-51L, -52L), children.map { it["amount"] })
    }

    private fun percentSplit(
        amount: Long,
        vararg percents: Pair<Int, Double>,
        fixed: Long? = null,
        release: ActualRelease = ActualRelease.ACTUAL_27_1,
    ): Pair<List<Any?>, Any?> {
        val db = fixtureDb()
        db.percentSplitsAddUp = release.percentSplitsAddUp
        val shares =
            percents.map { (index, percent) ->
                """{"op":"set-split-amount","field":"amount","value":$percent,""" +
                    """"options":{"splitIndex":$index,"method":"fixed-percent"}}"""
            }
        val first =
            fixed?.let {
                """{"op":"set-split-amount","field":"amount","value":$it,"options":{"splitIndex":1,"method":"fixed-amount"}}"""
            }
        db.execute(
            "INSERT INTO rules (id, stage, conditions_op, conditions, actions, tombstone) VALUES ('share', 'post', 'and', ?, ?, 0)",
            """[{"op":"is","field":"imported_description","value":"James"}]""",
            (listOfNotNull(first) + shares).joinToString(",", "[", "]"),
        )
        val result =
            ActualRuleEngine(db) { error("unused") }
                .run(mapOf("id" to "t", "date" to "2026-11-02", "amount" to amount, "imported_payee" to "James")) { "child" }
        val lines = (result["subtransactions"] as List<*>).map { (it as Map<*, *>)["amount"] }
        return lines to (result["error"] as Map<*, *>?)?.get("difference")
    }

    /** Cases from Actual's `rules/index.test.ts`, "fixed-percent splits that add up to 100%". */
    @Test
    fun percentagesThatMake100LoseNoCentFrom27_1() {
        val halves = arrayOf(1 to 50.0, 2 to 50.0)
        val thirds = arrayOf(1 to 33.33, 2 to 33.33, 3 to 33.34)
        assertEquals(listOf(-500L, -501L) to null, percentSplit(-1001, *halves))
        assertEquals(listOf(501L, 500L) to null, percentSplit(1001, *halves))
        assertEquals(listOf(333L, 334L, 333L) to null, percentSplit(1000, *thirds))
        assertEquals(listOf(1L, 0L, 1L, 0L) to null, percentSplit(2, 1 to 25.0, 2 to 25.0, 3 to 25.0, 4 to 25.0))
        assertEquals(listOf(2L, 1537L, 858L) to null, percentSplit(2397, 1 to 0.1, 2 to 64.1, 3 to 35.8))
        assertEquals(listOf(100L, 501L, 500L) to null, percentSplit(1101, 2 to 50.0, 3 to 50.0, fixed = 100))
        assertEquals(listOf(1L, 1L) to null, percentSplit(2, 1 to 25.0, 1 to 25.0, 2 to 50.0))
        assertEquals(listOf(501L, 400L) to 100L, percentSplit(1001, 1 to 50.0, 2 to 40.0))
        listOf(ActualRelease.ACTUAL_26_11, ActualRelease.ACTUAL_26_12).forEach {
            assertEquals(listOf(501L, 501L) to -1L, percentSplit(1001, *halves, release = it), it.name)
            assertEquals(listOf(-500L, -500L) to -1L, percentSplit(-1001, *halves, release = it), it.name)
        }
    }

    @Test
    fun splitActionsWithGapsOrNegativeIndexesDoNotCrash() {
        val db = fixtureDb()
        val engine = ActualRuleEngine(db) { error("unused") }
        db.execute(
            "INSERT INTO rules (id, stage, conditions_op, conditions, actions, tombstone) VALUES ('gap', 'post', 'and', ?, ?, 0)",
            """[{"op":"is","field":"amount","value":-300}]""",
            """[{"op":"set-split-amount","field":"amount","value":-100,"options":{"splitIndex":3,"method":"fixed-amount"}}]""",
        )
        db.execute(
            "INSERT INTO rules (id, stage, conditions_op, conditions, actions, tombstone) VALUES ('negative', 'post', 'and', ?, ?, 0)",
            """[{"op":"is","field":"amount","value":-400}]""",
            """[{"op":"set","field":"notes","value":"Ignored","options":{"splitIndex":-1}}]""",
        )

        @Suppress("UNCHECKED_CAST")
        val children =
            engine.run(mapOf("id" to "t", "date" to "2026-11-02", "amount" to -300L)) {
                "child"
            }["subtransactions"] as List<Map<String, Any?>>
        assertEquals(listOf(0L, 0L, -100L), children.map { it["amount"] })
        val unsplit = engine.run(mapOf("id" to "t", "date" to "2026-11-02", "amount" to -400L)) { "child" }
        assertEquals(null, unsplit["subtransactions"])
        assertEquals(null, unsplit["notes"])
    }

    @Test
    fun previewsDateBetweenRulesAndDropsInvalidRanges() {
        val db = fixtureDb()
        val engine = ActualRuleEngine(db) { error("unused") }
        val account = db.first("SELECT id FROM accounts WHERE tombstone = 0")!!["id"]
        db.execute(
            "INSERT INTO transactions (id, acct, amount, date, isParent, isChild, tombstone, cleared, sort_order) VALUES " +
                "('range-before', ?, -1, 20261031, 0, 0, 0, 1, 1), ('range-start', ?, -1, 20261101, 0, 0, 0, 1, 2), " +
                "('range-end', ?, -1, 20261130, 0, 0, 0, 1, 3), ('range-after', ?, -1, 20261201, 0, 0, 0, 1, 4)",
            account,
            account,
            account,
            account,
        )

        fun preview(range: String) =
            engine
                .preview(
                    Json
                        .parseToJsonElement("""{"conditions":[{"field":"date","op":"isbetween","range":$range}]}""")
                        .jsonObject,
                ).filter { it.startsWith("range-") }
        assertEquals(listOf("range-end", "range-start"), preview("""{"num1":"2026-11-01","num2":"2026-11-30"}"""))
        listOf(
            """{"num1":"2026-11","num2":"2026-11-30"}""",
            """{"num1":"2026-11-01","num2":"2026-02-30"}""",
            """{"num1":20261101,"num2":"2026-11-30"}""",
            """{"num1":"2026-11-01"}""",
            "\"2026-11-01\"",
        ).forEach { assertEquals(emptyList(), preview(it), it) }
    }

    @Test
    fun previewsTheEditorsTagBudgetAndTextListComparisons() {
        val db = fixtureDb()
        val engine = ActualRuleEngine(db) { error("unused") }
        val account = db.first("SELECT id FROM accounts WHERE tombstone = 0 AND offbudget = 0")!!["id"]
        db.execute("INSERT INTO accounts (id, name, offbudget, closed, tombstone) VALUES ('ops-off', 'Off', 1, 0, 0)")
        db.execute(
            "INSERT INTO transactions (id, acct, amount, date, isParent, isChild, tombstone, cleared, sort_order, notes, " +
                "imported_description) VALUES ('ops-on', ?, -1, 20261210, 0, 0, 0, 1, 1, 'Lunch #Food #drink', 'CAFE ONE'), " +
                "('ops-off-1', 'ops-off', -1, 20261210, 0, 0, 0, 1, 2, '#foodie', 'Cafe Two')",
            account,
        )

        fun preview(condition: String) =
            engine
                .preview(Json.parseToJsonElement("""{"conditions":[$condition]}""").jsonObject)
                .filter { it.startsWith("ops-") }
        assertEquals(listOf("ops-on"), preview("""{"field":"account","op":"onBudget"}"""))
        assertEquals(listOf("ops-off-1"), preview("""{"field":"account","op":"offBudget"}"""))
        assertEquals(listOf("ops-on"), preview("""{"field":"notes","op":"hasTags","text":"food #DRINK"}"""))
        assertEquals(emptyList(), preview("""{"field":"notes","op":"hasTags","text":"#food #snack"}"""))
        assertEquals(listOf("ops-on"), preview("""{"field":"notes","op":"hasAnyTag","text":"#food #snack"}"""))
        assertEquals(listOf("ops-off-1"), preview("""{"field":"imported_payee","op":"oneOf","text":["cafe two","Cafe Three"]}"""))
        assertEquals(listOf("ops-on"), preview("""{"field":"imported_payee","op":"notOneOf","text":["Cafe Two"]}"""))
        assertEquals(emptyList(), preview("""{"field":"imported_payee","op":"hasTags","text":"#food"}"""))
    }

    @Test
    fun rulesMatchActualsOwnEngine() {
        val db = fixtureDb()
        val engine = ActualRuleEngine(db) { error("Actual already created every payee these cases need") }
        val cases = Json.parseToJsonElement(checkNotNull(javaClass.getResource("/actual/rules-cases.json")).readText()).jsonArray
        cases.forEachIndexed { index, case ->
            @Suppress("UNCHECKED_CAST")
            val input = toKotlin(case.jsonObject.getValue("input")) as Map<String, Any?>
            val result = engine.run(input) { "generated" }
            assertEquals(normalize(case.jsonObject.getValue("output")), normalize(toJson(result)), "case $index")
        }
        db.close()
    }
}
