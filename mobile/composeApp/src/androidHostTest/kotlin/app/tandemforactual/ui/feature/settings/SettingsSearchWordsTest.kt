package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsSearchWordsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val everything =
        SettingsSearchScope(watch = true, budget = true, recoveryKey = true, receipts = true, resetPersonalization = true)

    @Test
    fun searchFindsSettingsByTheWordsInTheirTitleSectionAndSubtitle() {
        val resolved =
            runBlocking {
                settingsIndex(everything).map { entry ->
                    ResolvedSettingsEntry(
                        entry,
                        getString(entry.title),
                        getString(entry.section),
                        entry.terms.map { getString(it) }.joinToString(" "),
                    )
                }
            }
        val titles = { query: String -> matchSettings(resolved, query).map { it.title } }
        assertEquals("Month starts on", titles("month").first())
        assertTrue(titles("start").containsAll(listOf("Start on a weekday", "Month starts on", "Open on")))
        assertTrue(titles("reports").containsAll(listOf("Month starts on", "Start on a weekday")))
        assertEquals(listOf("Start on a weekday"), titles("friday before"))
        assertEquals("High contrast", titles("high contrast").first())
        listOf("read", "read-only mode", "lock").forEach { assertTrue("Lock editing" in titles(it), it) }
        assertEquals("Appearance", matchSettings(resolved, "high contrast").first().section)
    }
}
