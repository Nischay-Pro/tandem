package app.tandemforactual.ui.design.rows

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.inputs.noteTagChipSize
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoteTagsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val noUris =
        object : UriHandler {
            override fun openUri(uri: String) = Unit
        }

    private fun plain(text: String) = NotePiece.Plain(text)

    private fun tag(name: String) = NotePiece.Tag(name)

    @Test
    fun tagsStartAtAHashAndEndAtASpaceOrTheNextHash() {
        assertEquals(listOf(plain("Lunch "), tag("food"), plain(" with Sam")), notePieces("Lunch #food with Sam"))
        assertEquals(listOf(tag("food"), plain(" "), tag("work")), notePieces("#food#work"))
        assertEquals(listOf(plain("trip "), tag("2026")), notePieces("trip#2026"))
    }

    @Test
    fun aDoubledHashShowsOneHashAndNoTag() {
        assertEquals(listOf(plain("Item #1")), notePieces("Item ##1"))
        assertEquals(listOf(plain("## Heading")), notePieces("## Heading"))
        assertEquals(listOf(plain("# and a lone #")), notePieces("# and a lone #"))
    }

    @Test
    fun tagsEndOnlyAtJavaScriptWhitespaceAsInActual() {
        assertEquals(listOf(tag("trip.day")), notePieces("#trip.day"))
        assertEquals(listOf(tag("a"), plain(" "), tag("b")), notePieces("#a#b"))
        assertEquals(listOf(tag("trip"), plain("\uFEFFlunch")), notePieces("#trip\uFEFFlunch"))
        assertEquals(listOf(plain("x\uFEFF"), tag("food")), notePieces("x\uFEFF#food"))
        assertEquals(listOf(tag("trip\u0085x")), notePieces("#trip\u0085x"))
        assertEquals(listOf(tag("a"), plain(" #b")), notePieces("#a##b"))
        assertEquals(listOf(plain("Item ##1")), notePieces("Item ###1"))
        assertEquals(listOf(tag("Food"), plain(" "), tag("food")), notePieces("#Food #food"))
    }

    @Test
    fun textWithoutTagsIsUnchanged() {
        assertEquals(listOf(plain("Pay rent\nby the 1st")), notePieces("Pay rent\nby the 1st"))
        assertEquals(emptyList(), notePieces(""))
    }

    @Test
    fun chipsAreSizedToTheirLabel() {
        val size = with(Density(1f)) { noteTagChipSize(IntSize(40, 15)) }
        assertEquals(40.dp + 8.dp * 2 + 6.dp + 4.dp, size.width)
        assertEquals(19.dp, size.height)
    }

    @Test
    fun tagsShowAsChipsBesideLinks() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NoteText(
                    "See https://x.io/#top for #bills and #hidden",
                    tags = mapOf("bills" to NoteTagLook(Color.Red, false), "hidden" to NoteTagLook(null, true)),
                )
            }
        }
        composeTestRule.onNodeWithText("See https://x.io/#top for #bills and #hidden").assertExists()
        val text = linkedNote("See https://x.io/#top for #bills", Color.Blue, noUris, showTags = true)
        assertEquals("See https://x.io/#top for #bills", text.text)
        assertEquals(1, text.getLinkAnnotations(0, text.length).size)
    }
}
