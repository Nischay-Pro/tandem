package app.tandemforactual.ui.feature.tags

import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.ui.core.session.budget.TagDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TagEditorRestoreTest {
    private val groceries = BudgetTag("tag-1", "groceries", "#2e7d32", "Weekly shop", false)

    private fun restoredFrom(editor: TagEditorState): TagEditorState =
        TagEditorState().also { it.pending = editor.snapshot()?.let(TagRestore::decode) }

    @Test
    fun anEditedTagComesBackOnceItsTagIsRead() {
        val editor = TagEditorState()
        editor.openExisting(groceries)
        editor.draft = editor.draft.copy(description = "Weekly shop and market")
        val restored = restoredFrom(editor)

        assertNull(restored.target)
        assertFalse(restored.settle(emptyList(), read = false))
        assertNotNull(restored.pending)
        assertFalse(restored.settle(listOf(groceries), read = true))

        assertSame(groceries, restored.target)
        assertEquals("Weekly shop and market", restored.draft.description)
        assertNull(restored.pending)
    }

    @Test
    fun aTagChangedOnAnotherDeviceDropsTheEdit() {
        val editor = TagEditorState()
        editor.openExisting(groceries)
        val restored = restoredFrom(editor)

        assertTrue(restored.settle(listOf(groceries.copy(color = "#1565c0")), read = true))

        assertNull(restored.target)
        assertNull(restored.pending)
    }

    @Test
    fun aTagThatIsGoneClosesQuietly() {
        val editor = TagEditorState()
        editor.openExisting(groceries)
        val restored = restoredFrom(editor)

        assertFalse(restored.settle(emptyList(), read = true))

        assertNull(restored.target)
        assertNull(restored.pending)
    }

    @Test
    fun aNewTagComesBackWithWhatWasTyped() {
        val editor = TagEditorState()
        editor.openNew()
        editor.draft = TagDraft("holiday", null, "")
        val restored = restoredFrom(editor)

        assertFalse(restored.settle(emptyList(), read = false))

        assertTrue(restored.isNew)
        assertEquals("holiday", restored.draft.name)
    }

    @Test
    fun malformedValuesGiveNoEditor() {
        assertNull(TagRestore.decode(listOf("tag-1", "bad")))
        assertNull(TagRestore.decode(emptyList()))
    }
}
