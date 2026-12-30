package app.tandemforactual.data.actual

import app.tandemforactual.data.planning.UndoneChange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What undo leaves in place because something else still needs it. */
class UndoKeepsTest : UndoHarmFixtures() {
    @Test
    fun anAddedPayeeUsedByALaterEntryIsKept() =
        withBudget {
            var added = ""
            val addition = change { added = addPayee("Riverside Grocer") }
            entry(more = arrayOf("description" to added))

            assertEquals(UndoResult(0, 0, kept = 1), undo(addition))
            live("payees", added)
        }

    @Test
    fun anAddedAccountUsedByALaterEntryOrTransferIsKept() =
        withBudget {
            listOf(false, true).forEach { transferred ->
                now += 1_000
                val account = ActualBudgetEdits(writer, { "2026-11-21" }).createAccount("Holiday fund $transferred", false, null, 0)
                val addition = history.recent().first()
                val payee = idOf("SELECT id FROM payees WHERE transfer_acct = ?", account)
                if (transferred) entry(more = arrayOf("description" to payee)) else entry(account = account)

                assertEquals(0, undo(addition).reverted)

                live("accounts", account)
                live("payees", payee)
            }
        }

    @Test
    fun anAddedCategoryOrGroupUsedLaterIsKept() =
        withBudget {
            var group = ""
            var category = ""
            val addition = change { group = insert("category_groups", mapOf("name" to "Celebrations", "is_income" to 0L)) }
            val second =
                change {
                    category = insert("categories", mapOf("name" to "Gifts", "cat_group" to group))
                    insert("category_mapping", mapOf("id" to category, "transferId" to category))
                }

            assertEquals(UndoResult(0, 0, kept = 1), undo(addition))
            entry(more = arrayOf("category" to category))
            assertEquals(UndoResult(0, 0, kept = 1), undo(second))

            live("category_groups", group)
            live("categories", category)
        }

    @Test
    fun anAddedPayeeUsedByARuleOrAWaitingEditIsKept() =
        withBudget {
            var ruled = ""
            var waiting = ""
            val first = change { ruled = addPayee("Paper Lantern") }
            val second = change { waiting = addPayee("Riverside Grocer") }
            change { insert("rules", mapOf("conditions" to """[{"field":"payee","value":"$ruled"}]""", "actions" to "[]")) }

            assertEquals(UndoResult(0, 0, kept = 1), undo(first))
            now += 1_000
            assertEquals(UndoResult(0, 0, kept = 1), history.undo(second, waiting = setOf(waiting)))

            live("payees", ruled)
            live("payees", waiting)
        }

    @Test
    fun whatNothingUsesIsStillDeletedByUndoingItsAddition() =
        withBudget {
            var added = ""
            val addition = change { added = addPayee("Paper Lantern") }
            val id = entry(more = arrayOf("description" to added))
            change { delete("transactions", id) }

            assertEquals(UndoResult(1, 0), undo(addition))
        }

    @Test
    fun anUnknownEarlierPayeeIsReportedAsUnknownNotKept() =
        withBudget {
            val id = entry()
            db.execute("DELETE FROM messages_crdt WHERE row = ?", id)
            var added = ""
            val renaming =
                change {
                    added = addPayee("Riverside Grocer")
                    update("transactions", id, mapOf("description" to added))
                }

            assertEquals(UndoResult(0, 0, unknown = 1), undo(renaming))
            assertEquals(added, value(id, "description"))
            live("payees", added)
        }

    @Test
    fun anAddedCategoryWithMoneyACarriedBalanceOrAGoalStays() =
        withBudget {
            listOf(
                "zero_budgets" to ("amount" to 5_000L),
                "zero_budgets" to ("carryover" to 1L),
                "zero_budgets" to ("goal" to 12_000L),
                "reflect_budgets" to ("amount" to 5_000L),
            ).forEachIndexed { index, (table, value) ->
                var category = ""
                val addition = change { category = addCategory("Gifts $index", firstGroup()) }
                change { update(table, "202611-$category", mapOf("month" to 202_611L, "category" to category, value)) }

                assertEquals(UndoResult(0, 0, kept = 1), undo(addition), "$table ${value.first}")
                live("categories", category)
            }
        }

    @Test
    fun anAddedCategoryWhoseBudgetIsBackToNothingIsStillDeleted() =
        withBudget {
            var category = ""
            val addition = change { category = addCategory("Gifts", firstGroup()) }
            val values = mapOf("month" to 202_611L, "category" to category, "amount" to 0L, "carryover" to 0L)
            change { update("zero_budgets", "202611-$category", values) }

            assertEquals(UndoResult(1, 0), undo(addition))
        }

    @Test
    fun anAddedGroupKeepsACategoryThatWasMovedIntoItAndCanNotBeMovedBack() =
        withBudget {
            db.execute("DELETE FROM messages_crdt WHERE row = ?", groceries)
            var group = ""
            val addition =
                change {
                    group = insert("category_groups", mapOf("name" to "Celebrations", "is_income" to 0L))
                    update("categories", groceries, mapOf("cat_group" to group))
                }

            assertEquals(UndoResult(0, 1, kept = 1), undo(addition))
            live("category_groups", group)
            live("categories", groceries)
        }

    @Test
    fun anAddedGroupGoesWhenTheCategoryMovedIntoItGoesBack() =
        withBudget {
            val before = db.first("SELECT cat_group FROM categories WHERE id = ?", dining)!!["cat_group"]
            var group = ""
            val addition =
                change {
                    group = insert("category_groups", mapOf("name" to "Celebrations", "is_income" to 0L))
                    update("categories", dining, mapOf("cat_group" to group))
                }

            assertEquals(UndoResult(2, 0), undo(addition))
            assertEquals(before, db.first("SELECT cat_group FROM categories WHERE id = ?", dining)!!["cat_group"])
        }

    @Test
    fun whatCanNotBeToldAboutWaitingChangesKeepsWhatWasAdded() =
        withBudget {
            var added = ""
            val addition = change { added = addPayee("Paper Lantern") }
            now += 1_000

            assertEquals(UndoResult(0, 0, kept = 1), history.undo(addition, waiting = null))
            live("payees", added)
        }

    @Test
    fun anAddedScheduleWithAWaitingActionStaysWithItsRuleAndPayee() =
        withBudget {
            var payee = ""
            var rule = ""
            var schedule = ""
            val addition =
                change {
                    payee = addPayee("Paper Lantern")
                    val conditions = """[{"field":"payee","value":"$payee"}]"""
                    rule = insert("rules", mapOf("conditions" to conditions, "actions" to "[]"))
                    schedule = insert("schedules", mapOf("rule" to rule))
                }
            now += 1_000

            history.undo(addition, waiting = setOf(schedule))

            listOf("schedules" to schedule, "rules" to rule, "payees" to payee).forEach { (table, id) -> live(table, id) }
        }

    @Test
    fun whatIsLeftForSomethingDeletedSinceIsCountedApart() =
        withBudget {
            val id = entry()
            val set = edit(id, "category" to dining, "notes" to "Gift")
            change { delete("categories", groceries) }

            assertEquals(UndoResult(1, 0, kept = 1, gone = 1), undo(set))
        }

    private fun ActualWriter.addCategory(
        name: String,
        group: String,
    ): String {
        val id = insert("categories", mapOf("name" to name, "cat_group" to group))
        insert("category_mapping", mapOf("id" to id, "transferId" to id))
        return id
    }

    private fun Budget.firstGroup() = idOf("SELECT id FROM category_groups WHERE is_income = 0 AND tombstone = 0")

    private fun ActualWriter.addPayee(name: String): String {
        val id = insert("payees", mapOf("name" to name))
        insert("payee_mapping", mapOf("id" to id, "targetId" to id))
        return id
    }

    private fun Budget.live(
        table: String,
        id: String,
    ) = assertEquals(0L, (db.first("SELECT tombstone FROM $table WHERE id = ?", id)!!["tombstone"] as Number?)?.toLong() ?: 0L, table)

    private fun Budget.toBudget() =
        ActualBudgetReader(db)
            .read("2026-11-21")
            .records
            .first { it.type == "budget-month" && it.id == "2026-11" }
            .body["toBudget"]

    @Test
    fun anAddedAccountStaysWithItsReconciledStartingBalance() =
        withBudget {
            now += 1_000
            val account = ActualBudgetEdits(writer, { "2026-11-21" }).createAccount("Holiday fund", false, null, 500_000)
            val addition = history.recent().first()
            edit(idOf("SELECT id FROM transactions WHERE acct = ?", account), "reconciled" to 1L)
            val available = toBudget()

            val undone = undo(addition)

            assertTrue(undone.kept > 0)
            assertEquals(0, undone.unknown)
            live("accounts", account)
            live("payees", idOf("SELECT id FROM payees WHERE transfer_acct = ?", account))
            val balance = db.first("SELECT SUM(amount) AS total FROM transactions WHERE acct = ? AND tombstone = 0", account)
            assertEquals(500_000L, (balance!!["total"] as Number).toLong())
            assertEquals(available, toBudget())
        }

    @Test
    fun aKeptEntryKeepsWhatTheSameChangeAddedForIt() =
        withBudget {
            val added = mutableMapOf<String, String>()
            var id = ""
            val addition =
                change {
                    val group = insert("category_groups", mapOf("name" to "Celebrations", "is_income" to 0L))
                    val category = insert("categories", mapOf("name" to "Gifts", "cat_group" to group))
                    val payee = insert("payees", mapOf("name" to "Paper Lantern"))
                    val rule = insert("rules", mapOf("conditions" to "[]", "actions" to "[]", "tombstone" to 0L))
                    val schedule = insert("schedules", mapOf("rule" to rule))
                    val row = line(entry(), -6_348, 0) - "isChild" - "parent_id"
                    id = insert("transactions", row + mapOf("category" to category, "description" to payee, "schedule" to schedule))
                    added += mapOf("category_groups" to group, "categories" to category, "payees" to payee)
                    added += mapOf("rules" to rule, "schedules" to schedule)
                }
            edit(id, "reconciled" to 1L)

            undo(addition)

            added.forEach { (table, row) -> live(table, row) }
            live("transactions", id)
        }

    @Test
    fun anAddedPayeeStaysWhileTheEntryStillUsesIt() =
        withBudget {
            val id = entry()
            var added = ""
            val renaming =
                change {
                    added = insert("payees", mapOf("name" to "Riverside Grocer"))
                    insert("payee_mapping", mapOf("id" to added, "targetId" to added))
                    update("transactions", id, mapOf("description" to added))
                }
            change { delete("payees", market) }

            undo(renaming)

            assertEquals(added, value(id, "description"))
            live("payees", added)
        }

    @Test
    fun aDeletedEntryIsNotRestoredIntoADeletedAccount() =
        withBudget {
            val id = entry(account = savings)
            val removal = change { delete("transactions", id) }
            change { delete("accounts", savings) }

            assertEquals(UndoResult(0, 0, kept = 1, gone = 1), undo(removal))
            assertEquals(1L, (value(id, "tombstone") as Number).toLong())
        }

    @Test
    fun aTransferLinkIsNotRestoredOntoASideThatPointsElsewhere() =
        withBudget {
            val id = entry()
            val (_, other) = transfer(id)
            val unlinking =
                change { update("transactions", id, mapOf("transferred_id" to null, "description" to market, "category" to groceries)) }
            val elsewhere = entry(account = savings)
            edit(other, "transferred_id" to elsewhere)

            undo(unlinking)

            assertNull(value(id, "transferred_id"))
        }

    @Test
    fun anUndoSaysWhatItWroteAndWhatItTookBack() =
        withBudget {
            val set = edit(entry(), "notes" to "Birthday cake")

            val (after, upTo) = undo(set).wrote!!

            val mark = UndoneChange(set.id, after, upTo, partly = false, extension = false)
            assertTrue(mark.took(set))
            assertTrue(mark.wrote(history.recent().first()))
            assertTrue(!mark.wrote(set))
        }
}
