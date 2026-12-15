package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoticeDeckTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val notices = mutableStateListOf("Category deleted", "Schedule deleted", "Transaction deleted")
    private val fronts = mutableMapOf<String, Boolean>()

    private fun showDeck(reduceMotion: Boolean) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
                NoticeDeck(notices.toList(), keyOf = { it }, modifier = Modifier.fillMaxWidth().padding(16.dp)) { notice, front ->
                    fronts[notice] = front
                    Box(Modifier.fillMaxWidth().swipeToDismissNotice(enabled = front) { notices.remove(notice) }) {
                        Text(notice, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }

    private fun assertFront(notice: String) {
        Snapshot.sendApplyNotifications()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(notice).assertExists()
        notices.filter { it != notice }.forEach { composeTestRule.onNodeWithText(it).assertDoesNotExist() }
        assertEquals(notices.associateWith { it == notice }, fronts.filterKeys { it in notices })
    }

    @Test
    fun theNewestNoticeIsInFrontAndOnlyItReachesScreenReaders() {
        showDeck(reduceMotion = false)

        assertFront("Transaction deleted")

        notices += "Payee merged"
        assertFront("Payee merged")
    }

    @Test
    fun swipingTheFrontCardEitherWayBringsTheNextOneForward() {
        showDeck(reduceMotion = false)

        composeTestRule.onNodeWithText("Transaction deleted").performTouchInput { swipeLeft() }
        assertFront("Schedule deleted")
        assertEquals(listOf("Category deleted", "Schedule deleted"), notices.toList())

        composeTestRule.onNodeWithText("Schedule deleted").performTouchInput { swipeRight() }
        assertFront("Category deleted")
        assertEquals(listOf("Category deleted"), notices.toList())
    }

    @Test
    fun aRemovedFrontCardLeavesTheNextInFrontWithReducedMotion() {
        showDeck(reduceMotion = true)

        notices.removeAt(notices.lastIndex)
        assertFront("Schedule deleted")

        notices.removeAt(0)
        assertFront("Schedule deleted")
    }
}
