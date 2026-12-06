package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.data.store.WatchSettings
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class WatchStatusCountTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun statuses(): List<String> {
        var texts = emptyList<String>()
        composeTestRule.setContent {
            texts =
                listOf(listOf("a"), listOf("a", "b", "c")).map { pinned ->
                    watchStatus(AppState().apply { watchSettings = WatchSettings(pinnedCategoryIds = pinned) })
                }
        }
        composeTestRule.waitForIdle()
        return texts
    }

    @Test
    fun pinnedCountsReadNaturallyInEnglish() {
        assertEquals(listOf("Quick add on · 1 pinned", "Quick add on · 3 pinned"), statuses())
    }

    @Test
    @Config(qualifiers = "fr")
    fun pinnedCountsAgreeWithTheNumberInFrench() {
        assertEquals(listOf("Ajout rapide activé · 1 épinglée", "Ajout rapide activé · 3 épinglées"), statuses())
    }
}
