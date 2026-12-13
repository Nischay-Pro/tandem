package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Payee edits and default categories, with the gateway's checks and Actual's handlers. */
class ActualPayeeEditsTest {
    @Test
    fun payeesFollowActual() {
        val f = editsFixture()
        val payee = f.edits.createPayee("Bakery")
        f.rejects("A payee with this name already exists") { createPayee(" bakery ") }
        f.edits.renamePayee(payee, " Bread shop ")
        assertEquals("Bread shop", f.one("SELECT name FROM payees WHERE id = ?", payee)!!["name"])
        f.rejects("Payee names must be between 1 and 100 characters") { renamePayee(payee, " ") }
        f.rejects("Choose a payee in this budget") { renamePayee("missing", "x") }
        val other = f.edits.createPayee("Cafe")
        f.rejects("Choose a different payee to merge into") { mergePayee(other, other) }
        f.rejects("Choose two payees in this budget") { mergePayee(other, "missing") }
        val alias = f.edits.createPayee("Alias")
        f.edits.mergePayee(alias, other)
        f.edits.mergePayee(other, payee)
        assertEquals(payee, f.one("SELECT targetId FROM payee_mapping WHERE id = ?", alias)!!["targetId"])
        f.rejects("Choose a payee in this budget") { deletePayee("missing") }
        val gone = f.edits.createPayee("Gone")
        f.edits.deletePayee(gone)
    }

    @Test
    fun aPayeesDefaultCategoryIsASingleRuleLikeActual() {
        val f = editsFixture()
        val payee = f.edits.createPayee("Bakery")
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        f.rejects("Choose a category or clear the default") { setPayeeDefaultCategory(payee, " ") }
        f.rejects("Choose a regular payee in this budget") { setPayeeDefaultCategory("missing", null) }
        f.rejects("Choose an active category in this budget") { setPayeeDefaultCategory(payee, "missing") }
        f.edits.setPayeeDefaultCategory(payee, null)
        f.edits.setPayeeDefaultCategory(payee, groceries)
        f.edits.setPayeeDefaultCategory(payee, dining)

        fun rules() = f.db.query("SELECT actions FROM rules WHERE tombstone = 0 AND conditions LIKE ?", "%$payee%")
        assertTrue(rules().single()["actions"].toString().contains(dining))
        f.edits.setPayeeDefaultCategory(payee, null)
        assertTrue(rules().isEmpty())
        val ruleId =
            f.edits.createRule(
                payeeRule(payee, setCategory(groceries), set("notes", "x"), first = "conditionsOp" to "and"),
            )
        f.edits.setPayeeDefaultCategory(payee, dining)
        assertTrue(rules().single()["actions"].toString().contains("notes"))
        f.edits.setPayeeDefaultCategory(payee, null)
        assertFalse(rules().single()["actions"].toString().contains(groceries))
        f.edits.updateRule(ruleId, payeeRule(payee, setCategory(groceries), setCategory(dining)))
        f.rejects("This payee has multiple category actions. Edit the rule in Actual first.") { setPayeeDefaultCategory(payee, dining) }
        f.edits.createRule(payeeRule(payee, setCategory(dining), first = "stage" to "default"))
        f.rejects("This payee has multiple category rules. Edit them in Actual first.") { setPayeeDefaultCategory(payee, dining) }
    }

    private fun set(
        field: String,
        value: String,
    ) = buildJsonObject {
        put("field", field)
        put("op", "set")
        put("value", value)
    }

    private fun setCategory(category: String) = set("category", category)

    private fun payeeRule(
        payee: String,
        vararg actions: JsonObject,
        first: Pair<String, String>? = null,
    ) = buildJsonObject {
        first?.let { (key, value) -> put(key, value) }
        put(
            "conditions",
            JsonArray(
                listOf(
                    buildJsonObject {
                        put("field", "payee")
                        put("op", "is")
                        put("value", payee)
                    },
                ),
            ),
        )
        put("actions", JsonArray(actions.toList()))
    }
}
