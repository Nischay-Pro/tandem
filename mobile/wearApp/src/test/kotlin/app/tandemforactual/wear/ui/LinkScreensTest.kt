package app.tandemforactual.wear.ui

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.wear.compose.material3.AppScaffold
import app.tandemforactual.watch.link.LinkException
import app.tandemforactual.watch.link.LinkFailure
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.LinkText
import app.tandemforactual.wear.data.QuickAddDelivery
import app.tandemforactual.wear.link.NoPhoneException
import app.tandemforactual.wear.link.PairingProblem
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w227dp-h227dp-round-xhdpi")
class LinkScreensTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val qr = "tandemlink:1.AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA.BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB"

    private fun allowNearby() {
        shadowOf(context).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
    }

    private fun showPairing(
        method: PairingMethod,
        onPair: suspend (PairingMethod, (String) -> Unit) -> Unit,
    ) {
        composeTestRule.setContent {
            TandemWearTheme { AppScaffold { PairingScreen(method, onPair, {}, {}) } }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun theWatchShowsAQrCodeToScan() {
        allowNearby()
        showPairing(PairingMethod.QR_CODE) { _, show ->
            show(qr)
            awaitCancellation()
        }

        composeTestRule.onNodeWithContentDescription("QR code to link this watch").assertIsDisplayed()
        composeTestRule.onNodeWithText("Scan this with Tandem on your phone.").assertExists()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Show a code instead"))
        composeTestRule.onNodeWithText("Show a code instead").assertExists()
    }

    @Test
    fun theCodeIsSplitInTwoGroups() {
        allowNearby()
        showPairing(PairingMethod.TYPED_CODE) { _, show ->
            show("7K2MQ9TD")
            awaitCancellation()
        }

        composeTestRule.onNodeWithText("7K2M Q9TD").assertIsDisplayed()
        composeTestRule.onNodeWithText("Show a QR code instead").assertExists()
    }

    @Test
    fun withoutNearbyDevicesTheWatchAsksFirst() {
        var asked = false
        showPairing(PairingMethod.QR_CODE) { _, _ -> asked = true }

        composeTestRule.onNodeWithText("Allow").assertExists()
        assertEquals(false, asked)
    }

    @Test
    fun aFailedLinkSaysWhyAndOffersToTryAgain() {
        allowNearby()
        showPairing(PairingMethod.QR_CODE) { _, show ->
            show(qr)
            throw LinkException(LinkFailure.AUTHENTICATION, null)
        }

        composeTestRule.onNodeWithText("Couldn’t link").assertExists()
        composeTestRule.onNodeWithText("Try again").assertExists()
    }

    @Test
    fun withBluetoothOffOrNoPairedPhoneTheWatchSaysWhatToDoAndOffersToTryAgain() {
        allowNearby()
        var attempts = 0
        showPairing(PairingMethod.QR_CODE) { _, _ ->
            attempts++
            throw NoPhoneException(if (attempts == 1) PairingProblem.BLUETOOTH_OFF else PairingProblem.NO_PHONE)
        }

        composeTestRule.onNodeWithText("Turn on Bluetooth on this watch, then try again.").assertExists()
        composeTestRule.onNodeWithText("Try again").performClick()
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithText("Pair this watch with your phone in the watch’s Bluetooth settings, then try again.")
            .assertExists()
        assertEquals(2, attempts)
    }

    @Test
    fun aLinkedWatchSaysSo() {
        allowNearby()
        showPairing(PairingMethod.QR_CODE) { _, show -> show(qr) }

        composeTestRule.onNodeWithText("Linked").assertExists()
    }

    @Test
    fun unlinkingAsksToConfirm() {
        var unlinked = false
        composeTestRule.setContent {
            TandemWearTheme {
                AppScaffold {
                    LinkedScreen(null, {
                        unlinked = true
                        true
                    }) {}
                }
            }
        }

        composeTestRule.onNodeWithText("Unlink").performClick()
        composeTestRule.onNodeWithText("Unlink this watch?").assertExists()
        assertEquals(false, unlinked)
        composeTestRule.onNodeWithText("Unlink").performClick()
        composeTestRule.waitForIdle()
        assertEquals(true, unlinked)
    }

    @Test
    fun anUnlinkedGlanceOffersToLink() {
        composeTestRule.setContent {
            TandemWearTheme {
                AppScaffold { GlancePager(null, 0, 0, null, GlanceLink(LinkStatus.UNLINKED), {}, {}, {}, {}, {}) }
            }
        }

        composeTestRule.onNodeWithText("Link phone").assertExists()
        composeTestRule.onNodeWithText("Link this watch to Tandem on your phone to see your budget here.").assertExists()
    }

    @Test
    fun theGlanceSaysWhenThePhoneIsOutOfReach() {
        val line = "Phone out of reach · updated 10:42"
        composeTestRule.setContent {
            TandemWearTheme {
                AppScaffold { GlancePager(null, 0, 0, null, GlanceLink(LinkStatus.LINKED, line), {}, {}, {}, {}, {}) }
            }
        }

        composeTestRule.onNodeWithText(line).assertExists()
    }

    @Test
    fun theGlanceSaysWhatAnUnlinkClearedUntilItIsTappedAway() {
        var dismissed = 0
        composeTestRule.setContent {
            TandemWearTheme {
                AppScaffold {
                    GlancePager(
                        null,
                        0,
                        0,
                        null,
                        GlanceLink(LinkStatus.UNLINKED, null, "2 expenses weren’t added.", { dismissed++ }),
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("2 expenses weren’t added.").performClick()

        assertEquals(1, dismissed)
    }

    @Test
    fun noNoticeShowsWhenAnUnlinkClearedNothing() {
        composeTestRule.setContent {
            TandemWearTheme { AppScaffold { GlancePager(null, 0, 0, null, GlanceLink(LinkStatus.UNLINKED), {}, {}, {}, {}, {}) } }
        }

        composeTestRule.onNodeWithText("expenses", substring = true).assertDoesNotExist()
    }

    @Test
    fun anEntryTurnedDownBecauseTheWatchIsNotLinkedSaysSo() {
        composeTestRule.setContent {
            TandemWearTheme { AppScaffold { SentScreen(QuickAddDelivery.UNLINKED) {} } }
        }

        composeTestRule.onNodeWithText("Not linked").assertExists()
        composeTestRule.onNodeWithText("Nothing was added. Link your phone, then add this again.").assertExists()
    }

    @Test
    fun theOutOfReachLineWaitsAnHour() {
        val res = context.resources
        val hour = 60 * 60_000L

        assertNull(LinkText.outOfReach(res, 0, hour))
        assertNull(LinkText.outOfReach(res, null, 2 * hour))
        assertEquals(true, LinkText.outOfReach(res, 0, hour + 1)?.startsWith("Phone out of reach · updated "))
    }
}
