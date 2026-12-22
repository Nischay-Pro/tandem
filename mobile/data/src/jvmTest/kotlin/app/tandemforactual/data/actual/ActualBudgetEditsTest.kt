package app.tandemforactual.data.actual

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class ActualBudgetEditsTest {
    private val today = EDITS_TODAY

    @Test
    fun newAccountsStartFromTheirBalanceAsActualAdds() {
        val f = editsFixture()
        val cash = f.edits.createAccount("Cash", false, null, 12_345L)
        val opening = f.one("SELECT * FROM v_transactions WHERE account = ? AND starting_balance_flag = 1", cash)!!
        assertEquals(12_345L, opening["amount"])
        assertEquals(EDITS_TODAY.replace("-", "").toLong(), opening["date"])
        assertEquals(1L, opening["cleared"])
        assertEquals("Starting Balance", f.one("SELECT name FROM payees WHERE id = ?", opening["payee"])!!["name"])
        val startingBalances =
            f.one("SELECT id FROM categories WHERE is_income = 1 AND LOWER(name) = 'starting balances' AND tombstone = 0")
                ?: f.one("SELECT id FROM categories WHERE is_income = 1 AND tombstone = 0")
        assertEquals(startingBalances?.get("id"), opening["category"])

        val house = f.edits.createAccount("House", true, null, -50_000L)
        val offBudget = f.one("SELECT * FROM v_transactions WHERE account = ? AND starting_balance_flag = 1", house)!!
        assertEquals(-50_000L, offBudget["amount"])
        assertNull(offBudget["category"])
        assertEquals(opening["payee"], offBudget["payee"])
        assertEquals(1L, f.one("SELECT count(*) AS n FROM payees WHERE name = 'Starting Balance' AND tombstone = 0")!!["n"])

        val empty = f.edits.createAccount("Empty", false, null, 0L)
        assertNull(f.one("SELECT id FROM v_transactions WHERE account = ?", empty))
    }

    @Test
    fun accountsFollowActual() {
        val f = editsFixture()
        val checking = f.id("accounts", "Checking")
        val savings = f.id("accounts", "Savings")
        val brokerage = f.id("accounts", "Brokerage")
        val wallet = f.edits.createAccount("Wallet", false, null)
        assertEquals(1L, f.one("SELECT count(*) AS n FROM payees WHERE transfer_acct = ?", wallet)!!["n"])
        f.db.execute("INSERT INTO account_groups (id, name, sort_order, tombstone) VALUES ('g1', 'Group', 1, 0)")
        val grouped = f.edits.createAccount("Grouped", true, "g1")
        assertEquals("g1", f.one("SELECT account_group_id FROM accounts WHERE id = ?", grouped)!!["account_group_id"])
        f.rejects("Choose an account group in this budget") { createAccount("X", false, "missing") }
        f.edits.renameAccount(wallet, "Pocket")
        f.rejects("Account does not exist in this budget") { renameAccount("missing", "x") }
        f.edits.moveAccount(wallet, checking)
        assertTrue((f.one("SELECT sort_order FROM accounts WHERE id = ?", wallet)!!["sort_order"] as Number).toDouble() < 16384.0)
        f.edits.moveAccount(wallet, null)
        f.rejects("Account does not exist in this budget") { moveAccount("missing", null) }
        f.rejects("Choose an account in this budget") { moveAccount(wallet, "missing") }
        f.rejects("Choose a different account position") { moveAccount(wallet, wallet) }
        f.rejects("Accounts can only be reordered within the same section") { moveAccount(wallet, brokerage) }
        f.db.execute("UPDATE accounts SET sort_order = 1 WHERE id = ?", checking)
        f.db.execute("UPDATE accounts SET sort_order = 2 WHERE id = ?", savings)
        f.edits.moveAccount(wallet, savings)
        assertEquals(16386.0, (f.one("SELECT sort_order FROM accounts WHERE id = ?", savings)!!["sort_order"] as Number).toDouble())

        f.rejects("Account does not exist in this budget") { closeAccount("missing", null, null) }
        f.rejects("Choose an account to move this balance before closing it") { closeAccount(checking, null, null) }
        f.rejects("Choose a different open account in this budget") { closeAccount(checking, checking, null) }
        f.rejects("Choose a different open account in this budget") { closeAccount(checking, "missing", null) }
        f.rejects("Choose a category in this budget") { closeAccount(checking, savings, "missing") }
        f.edits.closeAccount(wallet, null, null)
        assertEquals(1L, f.one("SELECT tombstone FROM accounts WHERE id = ?", wallet)!!["tombstone"])
        f.db.execute("UPDATE accounts SET bank = 'b1' WHERE id = ?", savings)
        f.edits.closeAccount(savings, checking, f.id("categories", "Groceries"))
        assertEquals(1L, f.one("SELECT closed FROM accounts WHERE id = ?", savings)!!["closed"])
        assertNull(f.one("SELECT bank FROM accounts WHERE id = ?", savings)!!["bank"])
        assertEquals(0L, f.edits.accountBalance(savings, "2100-01-01"))
        f.rejects("Choose a different open account in this budget") { closeAccount(checking, savings, null) }
        f.rejects("This account is already open") { reopenAccount(checking) }
        f.rejects("Account does not exist in this budget") { reopenAccount("missing") }
        f.edits.reopenAccount(savings)
        assertEquals(0L, f.one("SELECT closed FROM accounts WHERE id = ?", savings)!!["closed"])
        f.db.execute("UPDATE accounts SET closed = 1 WHERE id = ?", savings)
        f.edits.closeAccount(savings, null, null)
        val old = f.id("accounts", "Old wallet")
        f.edits.moveAccount(old, null)
        f.db.execute("UPDATE accounts SET tombstone = 1 WHERE id = ?", grouped)
    }

    @Test
    fun closeAccountUsesTheWholeBalanceLikeActual() {
        val f = editsFixture()
        val checking = f.id("accounts", "Checking")
        val wallet = f.edits.createAccount("Wallet", false, null)
        val card = f.edits.createAccount("Card", false, null)
        f.edits.transactions.batchUpdate(
            added =
                listOf(
                    linkedMapOf("id" to UUID.randomUUID().toString(), "account" to wallet, "amount" to 5000L, "date" to today),
                    linkedMapOf("id" to UUID.randomUUID().toString(), "account" to wallet, "amount" to -5000L, "date" to "2026-12-15"),
                    linkedMapOf("id" to UUID.randomUUID().toString(), "account" to card, "amount" to 2500L, "date" to "2026-12-15"),
                ),
        )
        assertEquals(0L, f.edits.accountBalance(card, today))
        f.rejects("Choose an account to move this balance before closing it") { closeAccount(card, null, null) }
        assertEquals(0L, f.one("SELECT closed FROM accounts WHERE id = ?", card)!!["closed"])
        f.edits.closeAccount(card, checking, null)
        assertEquals(1L, f.one("SELECT closed FROM accounts WHERE id = ?", card)!!["closed"])
        assertEquals(0L, f.edits.accountBalance(card, "2100-01-01"))
        f.edits.closeAccount(wallet, null, null)
        assertEquals(1L, f.one("SELECT closed FROM accounts WHERE id = ?", wallet)!!["closed"])
        assertEquals(5000L, f.edits.accountBalance(wallet, today))
    }

    @Test
    fun aBalanceThatLeavesTheBudgetNeedsACategoryAsInActual() {
        val f = editsFixture()
        val brokerage = f.id("accounts", "Brokerage")
        val groceries = f.id("categories", "Groceries")
        val cash = f.edits.createAccount("Cash", false, null, 2_500L)
        f.rejects("Choose a category for the balance you move") { closeAccount(cash, brokerage, null) }
        assertEquals(0L, f.one("SELECT closed FROM accounts WHERE id = ?", cash)!!["closed"])

        f.edits.closeAccount(cash, brokerage, groceries)

        assertEquals(groceries, f.one("SELECT category FROM v_transactions WHERE account = ? AND amount = -2500", cash)!!["category"])
        val house = f.edits.createAccount("House", true, null, 7_000L)
        f.edits.closeAccount(house, f.id("accounts", "Checking"), null)
        assertEquals(1L, f.one("SELECT closed FROM accounts WHERE id = ?", house)!!["closed"])
    }

    @Test
    fun rulesFollowActual() {
        val f = editsFixture()

        fun rule(
            stage: String? = null,
            op: String? = "and",
            conditions: JsonArray? =
                JsonArray(
                    listOf(
                        buildJsonObject {
                            put("field", "notes")
                            put("op", "contains")
                            put("value", "x")
                        },
                    ),
                ),
            actions: JsonArray? =
                JsonArray(
                    listOf(
                        buildJsonObject {
                            put("field", "cleared")
                            put("op", "set")
                            put("value", true)
                        },
                    ),
                ),
        ) = JsonObject(
            buildMap {
                if (stage != null) put("stage", JsonPrimitive(stage))
                if (op != null) put("conditionsOp", JsonPrimitive(op))
                if (conditions != null) put("conditions", conditions)
                if (actions != null) put("actions", actions)
            },
        )
        val id = f.edits.createRule(rule(stage = "post", op = null))
        f.edits.updateRule(id, rule(stage = "pre"))
        assertEquals("pre", f.one("SELECT stage FROM rules WHERE id = ?", id)!!["stage"])
        f.rejects("Invalid rule stage: later") { createRule(rule(stage = "later")) }
        f.rejects("Invalid rule conditionsOp: xor") { createRule(rule(op = "xor")) }
        f.rejects("A rule needs conditions") { createRule(rule(conditions = null)) }
        f.rejects("A rule needs actions") { createRule(rule(actions = null)) }
        f.rejects("This rule has an invalid condition or action") {
            createRule(rule(actions = JsonArray(listOf(buildJsonObject { put("op", "explode") }))))
        }
        f.rejects("Rule does not exist in this budget") { updateRule("missing", rule()) }
        f.rejects("A rule needs conditions") { updateRule(id, rule(conditions = null)) }
        f.rejects("A rule needs actions") { updateRule(id, rule(actions = null)) }
        val wire =
            kotlinx.serialization.json.Json
                .parseToJsonElement(
                    """{"conditionsOp":"and","conditions":[{"field":"notes","op":"contains","text":"coffee"},""" +
                        """{"field":"amount","op":"gt","amountMinor":500,"outflow":true}],""" +
                        """"actions":[{"field":"cleared","op":"set","cleared":true},{"field":"notes","op":"append-notes","text":" #coffee"}]}""",
                ).jsonObject
        val fromWire = f.edits.createRule(wire)
        val stored = f.one("SELECT conditions, actions FROM rules WHERE id = ?", fromWire)!!
        assertTrue(""""value":"coffee"""" in (stored["conditions"] as String))
        assertTrue("\"outflow\":true" in (stored["conditions"] as String))
        assertTrue("\"value\":true" in (stored["actions"] as String))
        assertEquals(RuleWire.toActual(JsonObject(emptyMap())), JsonObject(emptyMap()))
        assertTrue(f.edits.deleteRule(fromWire))
        assertTrue(f.edits.deleteRule(id))
        val scheduled = f.one("SELECT rule FROM schedules WHERE tombstone = 0")!!["rule"] as String
        assertFalse(f.edits.deleteRule(scheduled))
    }
}
