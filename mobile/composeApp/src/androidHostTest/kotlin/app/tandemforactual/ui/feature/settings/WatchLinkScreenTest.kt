package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.ui.core.WATCH_LIST_REFRESH_MILLIS
import app.tandemforactual.ui.core.platform.BluetoothState
import app.tandemforactual.ui.core.platform.CameraAccess
import app.tandemforactual.ui.core.platform.CameraAccessStatus
import app.tandemforactual.ui.core.platform.LocalAppOnScreen
import app.tandemforactual.ui.core.platform.NearbyDevicesAccess
import app.tandemforactual.ui.core.platform.NearbyDevicesStatus
import app.tandemforactual.ui.core.platform.WatchListing
import app.tandemforactual.ui.core.platform.WatchProofKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WatchLinkScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val linking = FakeWatchLinking()
    private val actions = mutableListOf<String>()
    private val watchActions =
        WatchLinkActions(
            scanned = { actions += "scanned $it" },
            typed = {
                actions += "typed $it"
                true
            },
            useMode = { actions += "mode $it" },
            startAgain = { actions += "start again" },
            done = { actions += "done" },
        )

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent { TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() } }
    }

    private fun showSteps(
        state: LinkFlowState,
        camera: CameraAccessStatus = CameraAccessStatus.ASK,
    ) = show { WatchLinkStepsContent(state, CameraAccess(camera) { actions += "camera" }, watchActions) }

    @Test
    fun waitingForAQrCodeAsksForTheCameraAndOffersTheCode() {
        showSteps(LinkFlowState())

        composeTestRule.onNodeWithText("open Tandem and tap Link phone", substring = true).assertExists()
        composeTestRule.onNodeWithText("Allow camera").performClick()
        composeTestRule.onNodeWithText("Enter code instead").performClick()

        assertEquals(listOf("camera", "mode CODE"), actions)
    }

    @Test
    fun theCodeIsTypedInTwoGroupsAndHandedOver() {
        showSteps(LinkFlowState(mode = WatchProofKind.CODE))

        composeTestRule.onNodeWithText("Code on your watch").assertExists()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("abcd-efgh")
        composeTestRule.onNodeWithText("Link").performClick()
        composeTestRule.onNodeWithText("Scan QR code instead").performClick()

        assertEquals(listOf("typed ABCD EFGH", "mode QR_CODE"), actions)
    }

    @Test
    fun checkingAndEachNoticeAreShown() {
        showSteps(LinkFlowState(stage = LinkStage.CHECKING, notice = LinkNotice.WRONG_CODE, slow = true))

        composeTestRule.onNodeWithText("Checking with your watch…").assertExists()
        composeTestRule.onNodeWithText("That didn’t match your watch", substring = true).assertExists()
        composeTestRule.onNodeWithText("No watch yet", substring = true).assertExists()
    }

    @Test
    fun aTurnedDownCameraPointsToSettings() {
        showSteps(LinkFlowState(), CameraAccessStatus.DENIED)

        composeTestRule.onNodeWithText("Camera access is off for Tandem", substring = true).assertExists()
        composeTestRule.onNodeWithText("Open settings").performClick()

        assertEquals(listOf("camera"), actions)
    }

    @Test
    fun aLinkedWatchEndsWithDone() {
        showSteps(LinkFlowState(stage = LinkStage.LINKED))

        composeTestRule.onNodeWithText("Watch linked", substring = true).assertExists()
        composeTestRule.onNodeWithText("Done").performClick()

        assertEquals(listOf("done"), actions)
    }

    @Test
    fun tooManyTriesOffersStartingAgain() {
        showSteps(LinkFlowState(stage = LinkStage.TOO_MANY_ATTEMPTS))

        composeTestRule.onNodeWithText("Too many tries", substring = true).assertExists()
        composeTestRule.onNodeWithText("Start again").performClick()

        assertEquals(listOf("start again"), actions)
    }

    @Test
    fun nearbyDevicesIsAskedForOnlyAfterSayingWhy() {
        show { WatchLinkBody(linking, NearbyDevicesAccess(NearbyDevicesStatus.ASK) { actions += "nearby" }, {}, {}) }

        composeTestRule.onNodeWithText("Tandem talks to your watch over Bluetooth", substring = true).assertExists()
        composeTestRule.onNodeWithText("Allow Nearby devices").performClick()
        assertEquals(listOf("nearby"), actions)
        assertEquals(0, linking.windows.size)
    }

    @Test
    fun aTurnedDownPermissionOpensSettings() {
        show { WatchLinkBody(linking, NearbyDevicesAccess(NearbyDevicesStatus.DENIED) { actions += "settings" }, {}, {}) }

        composeTestRule.onNodeWithText("Nearby devices is off for Tandem", substring = true).assertExists()
        composeTestRule.onNodeWithText("Open settings").performClick()
        assertEquals(listOf("settings"), actions)
    }

    @Test
    fun bluetoothOffOffersTurningItOnAndLinkingStartsOnceItIs() {
        linking.bluetooth.value = BluetoothState.OFF
        show { WatchLinkBody(linking, NearbyDevicesAccess(NearbyDevicesStatus.ALLOWED) {}, {}, {}) }

        composeTestRule.onNodeWithText("Turn on Bluetooth").performClick()
        assertEquals(1, linking.turnedOn)
        assertEquals(0, linking.windows.size)

        linking.bluetooth.value = BluetoothState.ON
        composeTestRule.onNodeWithText("open Tandem and tap Link phone", substring = true).assertExists()
        assertEquals(1, linking.windows.size)
    }

    @Test
    fun theSheetIsToldWhileAWatchIsBeingChecked() {
        val checking = mutableListOf<Boolean>()
        show { WatchLinkBody(linking, NearbyDevicesAccess(NearbyDevicesStatus.ALLOWED) {}, {}, {}) { checking += it } }
        composeTestRule.waitForIdle()
        CoroutineScope(Dispatchers.Unconfined).launch { linking.ask(WatchProofKind.CODE) }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("abcdefgh")
        composeTestRule.onNodeWithText("Link").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(false, true), checking)
    }

    @Test
    fun closingWhileAWatchIsCheckedAsksInItsOwnWords() {
        show { StopLinkingDialog({ actions += "keep" }) { actions += "stop" } }

        composeTestRule.onNodeWithText("Stop linking?").assertExists()
        composeTestRule.onNodeWithText("Your watch isn’t linked yet.").assertExists()
        composeTestRule.onNodeWithText("Keep linking").performClick()
        composeTestRule.onNodeWithText("Stop").performClick()

        assertEquals(listOf("keep", "stop"), actions)
    }

    @Test
    fun aDeviceWithoutBluetoothSaysSo() {
        linking.bluetooth.value = BluetoothState.MISSING
        show { WatchLinkBody(linking, NearbyDevicesAccess(NearbyDevicesStatus.ALLOWED) {}, {}, {}) }

        composeTestRule.onNodeWithText("This device has no Bluetooth", substring = true).assertExists()
    }

    @Test
    fun noLinkedWatchSaysHowToLinkOne() {
        show { LinkedWatchesSection(linking, NOW) }

        composeTestRule.onNodeWithText("No watch is linked yet", substring = true).assertExists()
        composeTestRule.onNodeWithText("Link a watch").assertExists()
    }

    @Test
    fun eachLinkedWatchShowsWhenItLinkedAndLastConnected() {
        linking.listed = listOf(WatchListing("link-1", "Watch", NOW, null), WatchListing("link-2", "Watch", NOW, NOW))
        show { LinkedWatchesSection(linking, NOW) }

        composeTestRule.onNodeWithText("Not connected yet", substring = true).assertExists()
        composeTestRule.onNodeWithText("Last connected", substring = true).assertExists()
    }

    @Test
    fun theListIsReadAgainOnlyWhileTheAppIsOnScreen() {
        linking.listed = listOf(WatchListing("link-1", "Watch", NOW, null))
        var onScreen by mutableStateOf(false)
        composeTestRule.mainClock.autoAdvance = false
        show { CompositionLocalProvider(LocalAppOnScreen provides onScreen) { LinkedWatchesSection(linking, NOW) } }
        composeTestRule.mainClock.advanceTimeBy(WATCH_LIST_REFRESH_MILLIS * 2)
        composeTestRule.onNodeWithText("Not connected yet", substring = true).assertExists()
        val loaded = linking.reads

        linking.listed = listOf(WatchListing("link-1", "Watch", NOW, NOW))
        composeTestRule.mainClock.advanceTimeBy(WATCH_LIST_REFRESH_MILLIS * 2)
        assertEquals(loaded, linking.reads)
        composeTestRule.onNodeWithText("Not connected yet", substring = true).assertExists()

        composeTestRule.runOnUiThread {
            onScreen = true
            Snapshot.sendApplyNotifications()
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(WATCH_LIST_REFRESH_MILLIS * 2)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertTrue(linking.reads > loaded, "reads after on screen: ${linking.reads - loaded}")
        composeTestRule.onNodeWithText("Last connected", substring = true).assertExists()
    }

    @Test
    fun unlinkingAsksFirstAndThenForgetsTheWatch() {
        linking.listed = listOf(WatchListing("link-1", "Kitchen", NOW, null))
        show { LinkedWatchesSection(linking, NOW) }

        composeTestRule.onNodeWithContentDescription("Unlink Kitchen").performClick()
        composeTestRule.onNodeWithText("Unlink Kitchen?").assertExists()
        assertEquals(emptyList(), linking.unlinked)
        composeTestRule.onNodeWithText("Unlink").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("link-1"), linking.unlinked)
        composeTestRule.onNodeWithText("Unlinking", substring = true).assertExists()
    }

    @Test
    fun aWatchStillToHearItWasUnlinkedCanBeForgottenNow() {
        linking.listed = listOf(WatchListing("link-1", "Kitchen", NOW, null, unlinking = true))
        show { LinkedWatchesSection(linking, NOW) }

        composeTestRule.onNodeWithText("tells the watch the next time it connects", substring = true).assertExists()
        composeTestRule.onNodeWithContentDescription("Forget Kitchen now").performClick()
        composeTestRule.onNodeWithText("Forget Kitchen now?").assertExists()
        composeTestRule.onNodeWithText("Forget").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("link-1"), linking.forgotten)
        composeTestRule.onNodeWithText("No watch is linked yet", substring = true).assertExists()
    }

    @Test
    fun aListThatCantBeReadOffersTryingAgain() {
        linking.listed = null
        show { LinkedWatchesSection(linking, NOW) }

        composeTestRule.onNodeWithText("couldn’t read your linked watches", substring = true).assertExists()
        linking.listed = emptyList()
        composeTestRule.onNodeWithText("Try again").performClick()
        composeTestRule.onNodeWithText("No watch is linked yet", substring = true).assertExists()
    }
}

private const val NOW = 1_765_000_000_000L
