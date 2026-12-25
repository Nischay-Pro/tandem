package app.tandemforactual.ui.core.state

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LandingEachTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aComputationThatIsRunningWhenNewValuesArriveStillLandsAndOnlyTheNewestWaits() {
        val computing = CountDownLatch(1)
        val arrived = CountDownLatch(1)
        val results =
            runBlocking {
                flow {
                    emit(1)
                    computing.await()
                    emit(2)
                    emit(3)
                    arrived.countDown()
                }.landingEach { value ->
                    if (value == 1) {
                        computing.countDown()
                        arrived.await()
                    }
                    value * 10
                }.flowOn(Dispatchers.Default)
                    .toList()
            }
        assertEquals(listOf(10, 30), results)
    }

    @Test
    fun newDataLandsAndAChangedChoiceDropsTheOldResultAtOnce() {
        var data by mutableIntStateOf(1)
        var period by mutableStateOf("2025")
        val release = CountDownLatch(1)
        composeTestRule.setContent {
            val shown by produceLanding("loading", data, period) { value ->
                if (period == "2026") release.await()
                "$period total $value"
            }
            Text(shown)
        }
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText("2025 total 1").fetchSemanticsNodes().isNotEmpty() }
        data = 2
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText("2025 total 2").fetchSemanticsNodes().isNotEmpty() }
        period = "2026"
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText("loading").fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("loading").assertExists()
        release.countDown()
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText("2026 total 2").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun resultsFollowTheNewestStateAndAFailureIsAResultNotAThrow() {
        val state = mutableStateOf<Int?>(null)
        val results =
            runBlocking {
                state.value = 4
                state.landingResults { if (it == 4) throw IllegalStateException("no figures") else it }.first()
            }
        assertEquals("no figures", results.exceptionOrNull()?.message)
        assertEquals(5, runBlocking { mutableStateOf<Int?>(5).landingResults { it }.first() }.getOrNull())
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}
