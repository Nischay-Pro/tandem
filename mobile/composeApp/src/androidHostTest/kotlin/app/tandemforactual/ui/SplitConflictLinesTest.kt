package app.tandemforactual.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.sync.ConflictFieldNameLookup
import app.tandemforactual.ui.feature.sync.SplitLineDifferences
import app.tandemforactual.ui.feature.sync.splitLineDifferences
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SplitConflictLinesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val names = ConflictFieldNameLookup(categories = mapOf("food" to "Food", "general" to "General", "home" to "Household"))

    private fun split(vararg lines: String) = """{"id":"edeka","amount":-8500,"subtransactions":[${lines.joinToString(",")}]}"""

    private fun line(
        id: String,
        category: String,
        amount: Long,
        notes: String? = null,
    ) = """{"id":"$id","category":"$category","amount":$amount${notes?.let { ""","notes":"$it"""" }.orEmpty()}}"""

    private fun differences(
        thisDevice: String?,
        actual: String?,
        state: AppState = AppState(),
    ): SplitLineDifferences? {
        var result: SplitLineDifferences? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                result =
                    splitLineDifferences(
                        thisDevice?.let { Json.parseToJsonElement(it).jsonObject },
                        actual?.let { Json.parseToJsonElement(it).jsonObject },
                        names,
                        state,
                    )
            }
        }
        return result
    }

    private fun hiding(
        names: Boolean,
        amounts: Boolean = true,
    ): AppState {
        val state = AppState()
        state.privacyModeEnabled = amounts
        state.privacyMaskNames = names
        return state
    }

    private val mine = split(line("l1", "food", -5500), line("l2", "general", -3000))
    private val theirs = split(line("l1", "food", -6000), line("l2", "home", -2500))

    @Test
    fun eachCardListsTheLinesThatDifferWithTheirAmountsAndCategories() {
        val result = checkNotNull(differences(mine, theirs))

        assertEquals(2, result.thisDevice.size)
        assertTrue(result.thisDevice[0].startsWith("Food · ") && "55.00" in result.thisDevice[0])
        assertTrue(result.thisDevice[1].startsWith("General · ") && "30.00" in result.thisDevice[1])
        assertTrue(result.actual[0].startsWith("Food · ") && "60.00" in result.actual[0])
        assertTrue(result.actual[1].startsWith("Household · ") && "25.00" in result.actual[1])
    }

    @Test
    fun aLineThatIsTheSameOnBothSidesIsLeftOut() {
        val result = checkNotNull(differences(mine, split(line("l1", "food", -5500), line("l2", "home", -2500))))

        assertEquals(1, result.thisDevice.size)
        assertTrue(result.thisDevice.single().startsWith("General"))
        assertTrue(result.actual.single().startsWith("Household"))
    }

    @Test
    fun anAddedAndARemovedLineAreMarked() {
        val result =
            checkNotNull(
                differences(
                    split(line("l1", "food", -6000), line("new", "general", -2500, "Batterien")),
                    split(line("l1", "food", -6000), line("l3", "home", -2500)),
                ),
            )

        assertEquals(2, result.thisDevice.size)
        assertTrue(result.thisDevice.any { it.startsWith("General · ") && it.endsWith(" · Batterien") })
        assertTrue(result.thisDevice.any { it == "Household · Not in this version" })
        assertTrue(result.actual.any { it == "General · Not in this version" })
        assertTrue(result.actual.any { it.startsWith("Household · ") })
    }

    @Test
    fun noLinesAreComparedWhileActualsVersionIsNotLoaded() {
        assertNull(differences(mine, null))
    }

    @Test
    fun aChangedNoteIsADifference() {
        val result =
            checkNotNull(
                differences(split(line("l1", "food", -8500, "Wocheneinkauf")), split(line("l1", "food", -8500, "Grillabend"))),
            )

        assertTrue(result.thisDevice.single().endsWith("Wocheneinkauf"))
        assertTrue(result.actual.single().endsWith("Grillabend"))
    }

    @Test
    fun hiddenNamesShowNeitherCategoriesNorNotes() {
        val mine = split(line("l1", "food", -8500, "Wocheneinkauf"))
        val theirs = split(line("l1", "home", -8500, "Grillabend"))
        val result = checkNotNull(differences(mine, theirs, hiding(names = true)))

        val shown = (result.thisDevice + result.actual).joinToString(" ")
        assertTrue(MASKED_NAME in shown)
        listOf("Food", "Household", "Wocheneinkauf", "Grillabend").forEach { assertTrue(it !in shown, it) }
    }

    @Test
    fun hiddenAmountsStillListAChangedLine() {
        val result = checkNotNull(differences(mine, theirs, hiding(names = false)))

        assertEquals(2, result.thisDevice.size)
        assertTrue(result.thisDevice.all { HIDDEN_AMOUNT in it })
        assertTrue(result.actual.none { "60" in it || "25" in it })
        assertTrue(result.thisDevice[0].startsWith("Food"))
    }

    @Test
    fun identicalVersionsHaveNothingToList() {
        assertNull(differences(mine, mine))
    }

    @Test
    fun unsplitVersionsHaveNothingToList() {
        assertNull(differences("""{"id":"edeka","amount":-8500}""", """{"id":"edeka","amount":-9000}"""))
    }

    @Test
    fun missingVersionsHaveNothingToList() {
        assertNull(differences(null, null))
    }
}
