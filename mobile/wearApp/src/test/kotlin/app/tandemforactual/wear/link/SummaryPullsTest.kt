package app.tandemforactual.wear.link

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import app.tandemforactual.wear.STORE_FILE
import app.tandemforactual.wear.data.WatchStore
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SummaryPullsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val minute = 60_000L

    @Before
    fun clean() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        WatchStore.load(context).restoreFrom(context.getSharedPreferences(STORE_FILE, Context.MODE_PRIVATE))
        WatchStore.unlinked()
    }

    private fun work(name: String): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get()

    @Test
    fun aPullIsPlannedEveryHalfHour() {
        SummaryPulls.schedule(context)
        SummaryPulls.schedule(context)

        val planned = work("tandem-summary-pull-periodic").single()
        assertEquals(TimeUnit.MINUTES.toMillis(30), planned.periodicityInfo?.repeatIntervalMillis)
        assertEquals(WorkInfo.State.ENQUEUED, planned.state)
    }

    @Test
    fun aTileAsksForAPullOnlyWhenTheSummaryIsStale() {
        val now = 100 * minute
        WatchStore.linked(now - 5 * minute)
        assertFalse(SummaryPulls.pullIfStale(context, now))

        assertTrue(SummaryPulls.pullIfStale(context, now + 11 * minute))
        assertEquals(1, work("tandem-summary-pull").size)
    }

    @Test
    fun anUnlinkedWatchNeverPulls() {
        assertFalse(SummaryPulls.pullIfStale(context, 100 * minute))
        assertTrue(work("tandem-summary-pull").isEmpty())
    }

    @Test
    fun unlinkingStopsThePlannedPulls() {
        SummaryPulls.schedule(context)

        SummaryPulls.cancel(context)

        assertTrue(work("tandem-summary-pull-periodic").all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun staleMeansOverAQuarterHourSinceThePhoneAnswered() {
        assertTrue(SummaryPulls.isStale(null, 0))
        assertFalse(SummaryPulls.isStale(0, 15 * minute))
        assertTrue(SummaryPulls.isStale(0, 15 * minute + 1))
    }
}
