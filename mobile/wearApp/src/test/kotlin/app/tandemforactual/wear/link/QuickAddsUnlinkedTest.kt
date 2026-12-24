package app.tandemforactual.wear.link

import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import app.tandemforactual.wear.STORE_FILE
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.QuickAddDelivery
import app.tandemforactual.wear.data.WatchStore
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class QuickAddsUnlinkedTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor {}.build())
        WatchStore.load(context).restoreFrom(context.getSharedPreferences(STORE_FILE, Context.MODE_PRIVATE))
        WatchStore.unlinked()
        WatchLink.environment =
            LinkEnvironment(
                keys = { WatchLinkStore(context.getSharedPreferences("no-link", Context.MODE_PRIVATE), PlainWrapper()) },
                transport = { _, _ -> throw IOException("no phone") },
            )
    }

    @Test
    fun anEntryConfirmedAfterTheUnlinkIsNotQueuedForTheNextLink() =
        runTest {
            val delivery = QuickAdds.add(context, 1_250, "old-budget-category", "Cafe", null)

            assertEquals(QuickAddDelivery.UNLINKED, delivery)
            assertTrue(
                WatchStore
                    .load(context)
                    .queue.value.items
                    .isEmpty(),
            )
            WatchStore.load(context).linked(1_000L)
            assertTrue(
                WatchStore
                    .load(context)
                    .queue.value.items
                    .isEmpty(),
            )
            assertEquals(LinkStatus.LINKED, WatchStore.load(context).linkStatus.value)
        }

    @Test
    fun anEntryAddedWhileLinkedIsQueued() =
        runTest {
            WatchStore.load(context).linked(1_000L)

            val delivery = QuickAdds.add(context, 1_250, null, null, "tag-1")

            assertEquals(QuickAddDelivery.SAVED, delivery)
            assertEquals(
                1,
                WatchStore
                    .load(context)
                    .queue.value.items.size,
            )
            WorkManager.getInstance(context).cancelAllWork()
        }
}
