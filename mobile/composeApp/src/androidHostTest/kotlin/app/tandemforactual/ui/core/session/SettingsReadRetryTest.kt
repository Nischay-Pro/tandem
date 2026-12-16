package app.tandemforactual.ui.core.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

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
    fun aCancelledSettingsReadStopsWaiting() =
        runTest {
            assertFailsWith<CancellationException> { readSettingsPatiently<String> { throw CancellationException("closed") } }
        }
}
