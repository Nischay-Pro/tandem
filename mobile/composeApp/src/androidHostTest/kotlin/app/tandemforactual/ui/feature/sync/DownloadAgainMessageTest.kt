package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DownloadAgainMessageTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun promisesToResendEditsOnlyWhenItCan() {
        var messages = emptyList<String>()
        composeTestRule.setContent {
            messages =
                listOf(
                    downloadAgainMessage(0, blocked = false),
                    downloadAgainMessage(1, blocked = false),
                    downloadAgainMessage(3, blocked = false),
                    downloadAgainMessage(3, blocked = true),
                )
        }
        composeTestRule.waitForIdle()

        val lead = "Tandem sets this device’s copy aside and downloads a fresh one from Actual."
        assertEquals(
            listOf(
                "$lead Everything here is already in Actual.",
                "$lead The 1 change Actual doesn’t have yet will be sent again after the download.",
                "$lead The 3 changes Actual doesn’t have yet will be sent again after the download.",
                lead,
            ),
            messages,
        )
    }
}
