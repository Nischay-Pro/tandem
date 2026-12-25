package app.tandemforactual.ui.core.format

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.feature.tags.openActivityForTag
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_category_deleted_notice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NamedUiTextTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val notice = uiText(Res.string.budget_category_deleted_notice, named("Groceries"))

    private fun resolved(maskNames: Boolean): String {
        var text = ""
        composeTestRule.setContent {
            CompositionLocalProvider(LocalMaskNames provides maskNames) { text = notice.resolve() }
        }
        composeTestRule.waitForIdle()
        return text
    }

    @Test
    fun aNameInANoticeShowsWhileNamesAreShown() {
        assertTrue("Groceries" in resolved(maskNames = false))
    }

    @Test
    fun aNameInANoticeIsMaskedWhileNamesAreHidden() {
        val text = resolved(maskNames = true)

        assertFalse("Groceries" in text)
        assertTrue(MASKED_NAME in text)
    }

    @Test
    fun loadingShowsANameOnlyWhenTheCallerSaysNamesMayShow() =
        runBlocking {
            assertFalse("Groceries" in notice.load(maskNames = true))
            assertTrue("Groceries" in notice.load(maskNames = false))
            assertEquals(MASKED_NAME, named("Groceries").load(maskNames = true))
        }

    @Test
    fun aTagChipIsMaskedWhileHiddenButTheFilterKeepsTheRealTag() {
        val state = AppState()
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        openActivityForTag(state, navigation, "maria-rent")
        val filter = state.activitySearchFilters.single()
        var label = ""
        composeTestRule.setContent {
            CompositionLocalProvider(LocalMaskNames provides true) { label = filter.label.resolve() }
        }
        composeTestRule.waitForIdle()

        assertEquals(ActivitySearchField.TAG, filter.field)
        assertEquals("maria-rent", filter.value)
        assertFalse("maria-rent" in label)
        assertTrue(MASKED_NAME in label)
    }
}
