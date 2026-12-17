package app.tandemforactual.ui.core.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsReadRetryTest {
    @Test
    fun aFailedSettingsReadIsTriedAgainAfterAWaitInsteadOfGuessing() =
        runTest {
            var reads = 0
            val owner =
                readSettingsPatiently {
                    reads += 1
                    if (reads < 3) error("Database is locked")
                    "budget-owner"
                }

            assertEquals("budget-owner", owner)
            assertEquals(3, reads)
            assertEquals(250L + 500L, testScheduler.currentTime)
        }

    @Test
    fun settingsThatStayUnreadableStopTheWaitWithTheError() =
        runTest {
            var reads = 0
            val failure =
                assertFailsWith<IllegalStateException> {
                    readSettingsPatiently<String> {
                        reads += 1
                        error("Database is locked")
                    }
                }

            assertEquals("Database is locked", failure.message)
            assertEquals(5, reads)
            assertEquals(250L + 500L + 1_000L + 2_000L, testScheduler.currentTime)
        }

    @Test
    fun settingsThatStayUnreadableGiveTheFallback() =
        runTest {
            assertFalse(readSettingsOr(false) { error("Database is locked") })
            assertEquals(true, readSettingsOr(false) { true })
        }

    @Test
    fun aCancelledSettingsReadStopsWaiting() =
        runTest {
            assertFailsWith<CancellationException> { readSettingsPatiently<String> { throw CancellationException("closed") } }
            assertFailsWith<CancellationException> { readSettingsOr(false) { throw CancellationException("closed") } }
        }
}
