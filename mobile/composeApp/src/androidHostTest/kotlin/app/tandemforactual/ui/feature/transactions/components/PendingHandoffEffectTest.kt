package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PendingHandoffEffectTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aSharedPhotoIsStillReadAfterItsSourceIsCleared() {
        var pending by mutableStateOf<String?>(null)
        val read = mutableListOf<String>()
        composeTestRule.setContent {
            PendingHandoffEffect(pending, onTaken = { pending = null }) { read += it }
        }

        composeTestRule.runOnIdle { pending = "receipt.jpg" }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(1_000)

        composeTestRule.runOnIdle {
            assertNull(pending)
            assertEquals(listOf("receipt.jpg"), read)
        }
    }
}
