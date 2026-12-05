package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

class ActualTagEditsTest {
    private class Budget(
        val db: ActualDatabase,
        val edits: ActualBudgetEdits,
    ) {
        fun tag(id: String) = db.first("SELECT * FROM tags WHERE id = ?", id)!!

        fun notes(id: String) = db.first("SELECT notes FROM transactions WHERE id = ?", id)!!["notes"]

        fun transaction(
            notes: String?,
            tombstone: Int = 0,
        ): String {
            val id = UUID.randomUUID().toString()
            db.execute(
                "INSERT INTO transactions (id, acct, date, amount, notes, tombstone) VALUES (?, 'a', 20261121, 0, ?, ?)",
                id,
                notes,
                tombstone,
            )
            return id
        }

        fun rejects(
            message: String,
            block: ActualBudgetEdits.() -> Unit,
        ) = assertEquals(message, assertFailsWith<ActualEditException> { edits.block() }.message)
    }

    private fun budget(): Budget {
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/parity-envelope/budget.zip")).readBytes())
        val file = File.createTempFile("actual-tags", ".sqlite").apply { writeBytes(entries.getValue("db.sqlite")) }
        file.deleteOnExit()
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        val store = ActualMessageStore(db)
        val clock = store.loadClock()
        store.resetNode(clock)
        val writer = ActualWriter(store, clock, System::currentTimeMillis) { UUID.randomUUID().toString() }
        return Budget(db, ActualBudgetEdits(writer, { "2026-11-21" }))
    }

    @Test
    fun createsTagsAndRevivesDeletedOnesLikeActual() {
        val b = budget()
        val food = b.edits.createTag(" food ", "#690cb0", " Meals out ")
        assertEquals("food", b.tag(food)["tag"])
        assertEquals("#690CB0", b.tag(food)["color"])
        assertEquals("Meals out", b.tag(food)["description"])
        assertEquals(0L, b.tag(food)["hidden"])
        val plain = b.edits.createTag("trip", null, null)
        assertNull(b.tag(plain)["color"])
        assertNull(b.tag(plain)["description"])
        b.rejects("A tag with that name already exists") { createTag("food", null, null) }
        b.rejects("Tag names can't be empty or contain spaces or #") { createTag(" ", null, null) }
        b.rejects("Tag names can't be empty or contain spaces or #") { createTag("two words", null, null) }
        b.rejects("Tag names can't be empty or contain spaces or #") { createTag("a#b", null, null) }
        b.rejects("Tag names can't be empty or contain spaces or #") { createTag("no\u00A0break", null, null) }
        b.rejects("Choose a tag color") { createTag("x", "red", null) }
        b.edits.deleteTag(food)
        assertEquals(1L, b.tag(food)["tombstone"])
        assertEquals(food, b.edits.createTag("food", null, ""))
        assertEquals(0L, b.tag(food)["tombstone"])
        assertNull(b.tag(food)["color"])
        assertNull(b.tag(food)["description"])
    }

    @Test
    fun savingRenamesTheTagInEveryNoteAndKeepsDetails() {
        val b = budget()
        val food = b.edits.createTag("food", null, null)
        b.edits.createTag("gone", null, null).also { b.edits.deleteTag(it) }
        val tagged = b.transaction("Lunch #food #foodie ##food #food#work")
        val untouched = b.transaction("No tags here")
        val deleted = b.transaction("#food", tombstone = 1)
        val unrelated = b.transaction("#foodie only")
        b.edits.saveTag(food, " meals ", "#1976D2", "Eating", hidden = true)
        assertEquals("Lunch #meals #foodie ##food #meals#work", b.notes(tagged))
        assertEquals("No tags here", b.notes(untouched))
        assertEquals("#food", b.notes(deleted))
        assertEquals("#foodie only", b.notes(unrelated))
        assertEquals("meals", b.tag(food)["tag"])
        assertEquals("#1976D2", b.tag(food)["color"])
        assertEquals(1L, b.tag(food)["hidden"])
        b.edits.saveTag(food, "meals", null, null, hidden = false)
        assertNull(b.tag(food)["color"])
        assertEquals(0L, b.tag(food)["hidden"])
        b.edits.createTag("trip", null, null)
        b.rejects("A tag with that name already exists") { renameTag(food, "trip") }
        b.rejects("A tag with that name already exists") { renameTag(food, "gone") }
        b.rejects("Choose a tag in this budget") { renameTag("missing", "x") }
        b.rejects("Choose a tag in this budget") { updateTag("missing", null, null, false) }
        b.rejects("Choose a tag in this budget") { deleteTag("missing") }
        b.rejects("Tag names can't be empty or contain spaces or #") { renameTag(food, "#meals") }
    }

    @Test
    fun discoversTagsUsedInNotes() {
        val b = budget()
        b.edits.createTag("saved", null, null)
        val old = b.edits.createTag("old", null, null).also { b.edits.deleteTag(it) }
        b.transaction("#saved #new ##escaped #old")
        b.transaction("#new#also")
        b.transaction("#hidden", tombstone = 1)
        b.transaction(null)
        assertEquals(3, b.edits.discoverTags())
        val names =
            b.db
                .query("SELECT tag FROM tags WHERE tombstone = 0")
                .map { it["tag"] }
                .toSet()
        assertEquals(setOf("saved", "new", "old", "also"), names)
        assertEquals(0L, b.tag(old)["tombstone"])
        assertEquals(0, b.edits.discoverTags())
    }

    @Test
    fun readsSavedTagsIntoRecords() {
        val b = budget()
        val trip = b.edits.createTag("trip", "#388E3C", "Holidays")
        b.edits.createTag("gone", null, null).also { b.edits.deleteTag(it) }
        b.edits.updateTag(b.edits.createTag("food", null, null), null, null, hidden = true)
        val tags = ActualBudgetReader(b.db).read("2026-11-21").records.filter { it.type == "tag" }
        assertEquals(listOf("food", "trip"), tags.map { (it.body["tag"] as JsonPrimitive).content })
        assertEquals(JsonPrimitive(true), tags[0].body["hidden"])
        assertEquals(JsonNull, tags[0].body["color"])
        assertEquals(trip, tags[1].id)
        assertEquals(JsonPrimitive("#388E3C"), tags[1].body["color"])
        assertEquals(JsonPrimitive("Holidays"), tags[1].body["description"])
    }

    @Test
    fun budgetsWithoutTheTagsTableHaveNoTags() {
        val b = budget()
        b.db.execute("DROP TABLE tags")
        assertTrue(ActualBudgetReader(b.db).read("2026-11-21").records.none { it.type == "tag" })
        val message = "Open this budget in Actual once to start using tags"
        b.rejects(message) { createTag("x", null, null) }
        b.rejects(message) { updateTag("x", null, null, false) }
        b.rejects(message) { renameTag("x", "y") }
        b.rejects(message) { deleteTag("x") }
        b.rejects(message) { discoverTags() }
    }

    @Test
    fun everyPickerSwatchIsAStoredColor() {
        val b = budget()
        assertEquals(20, ACTUAL_TAG_COLORS.distinct().size)
        ACTUAL_TAG_COLORS.forEachIndexed { i, color ->
            assertEquals(color, b.tag(b.edits.createTag("t$i", color, null))["color"])
        }
    }

    @Test
    fun notesHelpersMatchActual() {
        assertEquals("#b x ##a #b#c", renameTagInNotes("#a x ##a #a#c", "a", "b"))
        assertEquals("#\$1 #\$1 #axb", renameTagInNotes("#a.b #a.b #axb", "a.b", "\$1"))
        assertEquals("#x\u00A0rest", renameTagInNotes("#a\u00A0rest", "a", "x"))
        assertEquals(listOf("a", "b"), extractTagsFromText("#a ##skip #b #a"))
    }
}
