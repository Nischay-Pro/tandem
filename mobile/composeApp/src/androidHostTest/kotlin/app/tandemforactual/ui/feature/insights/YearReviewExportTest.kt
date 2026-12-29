package app.tandemforactual.ui.feature.insights

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class YearReviewExportTest {
    @Test
    fun aSecondTapWaitsForTheFirstExport() =
        runTest {
            val export = YearReviewExport()
            val written = CompletableDeferred<Unit>()
            var runs = 0

            repeat(2) {
                export.start(this) {
                    runs++
                    written.await()
                }
            }
            advanceUntilIdle()
            assertTrue(export.running)
            written.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, runs)
            assertFalse(export.running)
            assertFalse(export.failed)
        }

    @Test
    fun aFailedExportSaysSoAndCanBeTriedAgain() =
        runTest {
            val export = YearReviewExport()

            export.start(this) { throw IOException("No space left on device") }
            advanceUntilIdle()
            assertTrue(export.failed)
            assertFalse(export.running)
            export.start(this) {}
            advanceUntilIdle()

            assertFalse(export.failed)
        }
}
