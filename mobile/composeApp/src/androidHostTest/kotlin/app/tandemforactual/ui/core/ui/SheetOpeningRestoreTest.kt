package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SheetOpeningRestoreTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var opening: SheetOpening? = null
    private var recordsRead by mutableStateOf(false)
    private var known by mutableStateOf(false)
    private var fresh by mutableStateOf("Index fund, 12 units")
    private var changed = 0

    private fun show(restoration: StateRestorationTester) {
        restoration.setContent {
            val current = rememberSheetOpening("household-budget")
            val started = rememberSaveable { "Index fund, 12 units" }
            opening = current
            CloseWhenRecordGone(current, recordsRead, known)
            val restore = SheetRestore("household-budget", current.count, recordsRead, false, true, {}) { changed++ }
            DropWhenSourceChanged(current.editing && recordsRead, restore, started, fresh)
        }
    }

    private fun endProcess(restoration: StateRestorationTester) {
        composeTestRule.runOnIdle {
            opening?.open("index-fund")
            opening?.open("index-fund")
        }
        recordsRead = false
        known = false
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()
    }

    @Test
    fun anOpenSheetAndItsRecordComeBackAndStayOpenWhileRecordsAreUnread() {
        val restoration = StateRestorationTester(composeTestRule)
        show(restoration)
        endProcess(restoration)

        composeTestRule.runOnIdle {
            assertTrue(opening?.editing == true)
            assertEquals("index-fund", opening?.selectedId)
            assertEquals(2, opening?.count)
        }
    }

    @Test
    fun anOpenSheetStaysOpenWhenItsRecordArrivesAfterTheFirstFrame() {
        val restoration = StateRestorationTester(composeTestRule)
        show(restoration)
        endProcess(restoration)

        recordsRead = true
        known = true
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { assertTrue(opening?.editing == true) }
    }

    @Test
    fun anOpenSheetClosesQuietlyWhenItsRecordIsGoneOnceRecordsAreRead() {
        val restoration = StateRestorationTester(composeTestRule)
        show(restoration)
        endProcess(restoration)

        recordsRead = true
        known = false
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { assertFalse(opening?.editing == true) }
    }

    @Test
    fun aRecordChangedElsewhereIsReportedOnceOnlyAfterRecordsAreRead() {
        val restoration = StateRestorationTester(composeTestRule)
        show(restoration)
        endProcess(restoration)
        fresh = "Index fund, 15 units"
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(0, changed) }

        recordsRead = true
        known = true
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { assertEquals(1, changed) }
    }
}
