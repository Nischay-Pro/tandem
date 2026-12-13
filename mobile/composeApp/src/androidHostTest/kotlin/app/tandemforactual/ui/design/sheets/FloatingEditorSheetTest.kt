package app.tandemforactual.ui.design.sheets

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import app.tandemforactual.ui.PAGE_TAG
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class FloatingEditorSheetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun phoneEditorFillsTheWindow() {
        renderEditor()
        composeTestRule.onNodeWithTag(EDITOR_TAG).assertWidthIsEqualTo(411.dp)
    }

    @Test
    @Config(qualifiers = "w840dp-h1200dp")
    fun unfoldedEditorFloatsAsACentredDialog() {
        renderEditor()
        composeTestRule
            .onNodeWithTag(EDITOR_TAG)
            .assertWidthIsEqualTo(TandemLayout.editorDialogWidth)
            .assertHeightIsEqualTo(TandemLayout.editorDialogMaxHeight)
    }

    @Test
    @Config(qualifiers = "w1200dp-h800dp")
    fun landscapeTabletEditorKeepsTheDialogWidthAndFitsTheHeight() {
        renderEditor()
        composeTestRule.onNodeWithTag(EDITOR_TAG).assertWidthIsEqualTo(TandemLayout.editorDialogWidth)
        assertTrue(composeTestRule.onNodeWithTag(EDITOR_TAG).getBoundsInRoot().height < TandemLayout.editorDialogMaxHeight)
    }

    @Test
    fun dialogsMoveBelowATabletopFoldOnlyWhenTheyFit() {
        assertEquals(700, belowFoldOffset(boxHeight = 1_000, contentHeight = 200, spaceBelowFold = 400))
        assertEquals(600, belowFoldOffset(boxHeight = 1_000, contentHeight = 400, spaceBelowFold = 400))
        assertNull(belowFoldOffset(boxHeight = 1_000, contentHeight = 401, spaceBelowFold = 400))
        assertNull(belowFoldOffset(boxHeight = 1_000, contentHeight = 200, spaceBelowFold = 0))
        assertNull(belowFoldOffset(boxHeight = 300, contentHeight = 200, spaceBelowFold = 400))
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun inWindowEditorFillsThePhoneWindowWithoutADialogWindow() {
        renderEditor(inWindow = true)
        composeTestRule.onNodeWithTag(EDITOR_TAG).assertWidthIsEqualTo(411.dp)
        assertEquals(1, composeTestRule.onAllNodes(isRoot()).fetchSemanticsNodes().size)
        composeTestRule.onNode(isDialog()).assertExists()
    }

    @Test
    @Config(qualifiers = "w840dp-h1200dp")
    fun unfoldedInWindowEditorFloatsAsACentredDialog() {
        renderEditor(inWindow = true)
        composeTestRule
            .onNodeWithTag(EDITOR_TAG)
            .assertWidthIsEqualTo(TandemLayout.editorDialogWidth)
            .assertHeightIsEqualTo(TandemLayout.editorDialogMaxHeight)
    }

    @Test
    fun inWindowEditorTakesBackAndTouchesUntilItHasGone() {
        val visible = mutableStateOf(true)
        var dismissRequests = 0
        var dismissed = 0
        var pageClicks = 0
        lateinit var back: OnBackPressedDispatcher
        composeTestRule.setContent {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.fillMaxSize().testTag(PAGE_TAG).clickable { pageClicks++ })
                TandemTaskSheet(
                    visible = visible.value,
                    onDismissRequest = { dismissRequests++ },
                    onDismissed = { dismissed++ },
                    fullScreen = true,
                    inWindow = true,
                ) {
                    Box(Modifier.size(48.dp).testTag(EDITOR_TAG))
                }
            }
        }
        composeTestRule.onNodeWithTag(PAGE_TAG).performClick()
        composeTestRule.runOnIdle { back.onBackPressed() }
        composeTestRule.waitForIdle()
        assertEquals(0, pageClicks)
        assertEquals(1, dismissRequests)
        composeTestRule.runOnIdle { visible.value = false }
        composeTestRule.waitForIdle()
        assertEquals(1, dismissed)
        composeTestRule.onNodeWithTag(EDITOR_TAG).assertDoesNotExist()
        composeTestRule.onNodeWithTag(PAGE_TAG).performClick()
        composeTestRule.runOnIdle { assertEquals(1, pageClicks) }
    }

    @Test
    fun aPageCoveredByAnInWindowSheetIsHiddenFromScreenReaders() {
        val covered = mutableStateOf(true)
        composeTestRule.setContent {
            Box(Modifier.coveredBySheet(covered.value)) { Text("Budget") }
        }
        composeTestRule.onNodeWithText("Budget").assertDoesNotExist()
        composeTestRule.runOnIdle { covered.value = false }
        composeTestRule.onNodeWithText("Budget").assertExists()
    }

    private fun renderEditor(inWindow: Boolean = false) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemTaskSheet(visible = true, onDismissRequest = {}, onDismissed = {}, fullScreen = true, inWindow = inWindow) {
                    Box(Modifier.fillMaxSize().testTag(EDITOR_TAG))
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private companion object {
        const val EDITOR_TAG = "editor"
    }
}
