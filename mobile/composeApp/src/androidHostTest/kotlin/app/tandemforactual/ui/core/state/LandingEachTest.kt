package app.tandemforactual.ui.core.state

import androidx.compose.material.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
                withTimeout(TIMEOUT_MILLIS) {
                    flow {
                        emit(1)
                        computing.awaitAtMostTenSeconds()
                        emit(2)
                        emit(3)
                        arrived.countDown()
                    }.landingEach { value ->
                        if (value == 1) {
                            computing.countDown()
                            arrived.awaitAtMostTenSeconds()
                        }
                        value * 10
                    }.flowOn(Dispatchers.Default)
                        .toList()
                }
            }
        assertEquals(listOf(10, 30), results)
    }

    @Test
    fun newDataLandsAndAChangedChoiceDropsTheOldResultAtOnce() {
        var data by mutableIntStateOf(1)
        var period by mutableStateOf("2025")
        val release = CountDownLatch(1)
        composeTestRule.setContent {
            val shown by produceLanding("loading", data, { "failed" }, period) { value ->
                if (period == "2026") release.awaitAtMostTenSeconds()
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
    fun aFailedComputationIsThatValuesResultAndTheNextValueIsComputed() {
        var data by mutableIntStateOf(1)
        composeTestRule.setContent {
            val shown by produceLanding("loading", data, { "failed" }) { value -> if (value == 1) error("no figures") else "ok $value" }
            Text(shown)
        }
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText("failed").fetchSemanticsNodes().isNotEmpty() }
        data = 2
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText("ok 2").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aFailingCardLeavesTheOthersTheirResultsAndRecoversWithTheNextValue() {
        var data by mutableIntStateOf(1)
        composeTestRule.setContent {
            val results by produceCardResults(data, mapOf("a" to "A", "b" to "B")) { value, id ->
                if (id == "a" && value == 1) error("no figures") else "$id $value"
            }
            Text("a: ${results.values["a"] ?: "loading"}")
            Text("b: ${results.values["b"] ?: "loading"}")
            Text("failed: ${results.failed.joinToString()}")
        }
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText("b: b 1").fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("a: loading").assertExists()
        composeTestRule.onNodeWithText("failed: a").assertExists()
        data = 2
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText("a: a 2").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun dataBecomingNullResetsAtOnceAndTheOldResultNeverReturns() {
        var data by mutableStateOf<Int?>(1)
        composeTestRule.setContent {
            val shown by produceLanding("loading", data, { "failed" }) { value -> "ok $value" }
            val cards by produceCardResults(data, mapOf("a" to "A")) { value, id -> "$id $value" }
            Text(shown)
            Text("card: ${cards.values["a"] ?: "none"}")
        }
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText("card: a 1").fetchSemanticsNodes().isNotEmpty() }
        data = null
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText("card: none").fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("loading").assertExists()
    }

    @Test
    fun resultsFollowTheNewestStateAndAFailureIsOnlyThatValuesResult() {
        val state = mutableStateOf<Int?>(1)
        val seen = mutableListOf<Result<Int>>()
        runBlocking {
            withTimeout(TIMEOUT_MILLIS) {
                state.landingResults { if (it == 1) error("no figures") else it }.take(2).collect {
                    seen += it
                    state.value = 2
                    Snapshot.sendApplyNotifications()
                }
            }
        }
        assertEquals(listOf("no figures", null), seen.map { it.exceptionOrNull()?.message })
        assertEquals(2, seen.last().getOrNull())
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}

private fun CountDownLatch.awaitAtMostTenSeconds() {
    check(await(10, TimeUnit.SECONDS)) { "the gate was never opened" }
}
