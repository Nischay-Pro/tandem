package app.tandemforactual.wear.link

import android.content.Context
import android.content.SharedPreferences
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.wear.STORE_FILE
import app.tandemforactual.wear.data.WatchStore
import app.tandemforactual.wear.data.markSent
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The preferences, noting which thread finished each write before returning and which writes were only handed on. */
private class RecordingPreferences(
    private val real: SharedPreferences,
) : SharedPreferences by real {
    val committedOn = mutableListOf<String>()
    var handedOn = 0

    override fun edit(): SharedPreferences.Editor {
        val editor = real.edit()
        return object : SharedPreferences.Editor by editor {
            override fun commit(): Boolean = editor.commit().also { committedOn += Thread.currentThread().name }

            override fun apply() {
                handedOn++
                editor.apply()
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
class LinkStateOnDiskTest {
    private val context = RuntimeEnvironment.getApplication()
    private val recording = RecordingPreferences(context.getSharedPreferences(STORE_FILE, Context.MODE_PRIVATE))

    @Before
    fun clean() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor {}.build())
        WatchStore.load(context).restoreFrom(recording)
        WatchStore.linked(1_000L)
        recording.committedOn.clear()
        recording.handedOn = 0
    }

    private fun entry(id: String) = WatchQuickAdd(id, -500, null, null, 0)

    @Test
    fun anAttemptIsOnDiskBeforeTheEntryLeaves() {
        WatchStore.updateQueue { it.enqueue(entry("a")) }
        recording.handedOn = 0

        assertTrue(WatchStore.markSent("a", 5_000L))

        assertEquals(1, recording.committedOn.size)
        assertEquals(0, recording.handedOn)
    }

    @Test
    fun anUnlinkIsOnDiskInOneWriteBeforeItReturns() {
        WatchStore.updateQueue { it.enqueue(entry("a")) }
        recording.committedOn.clear()
        recording.handedOn = 0

        WatchStore.unlinked()

        assertEquals(1, recording.committedOn.size)
        assertEquals(0, recording.handedOn)
    }

    @Test
    fun theLinkWritesItsStateInTheWorkContextNotOnTheCallersThread() =
        runTest {
            val work =
                object : CoroutineDispatcher() {
                    override fun dispatch(
                        context: CoroutineContext,
                        block: Runnable,
                    ) = (StandardTestDispatcher(testScheduler)).dispatch(context) {
                        val thread = Thread.currentThread()
                        val name = thread.name
                        thread.name = "link-work"
                        try {
                            block.run()
                        } finally {
                            thread.name = name
                        }
                    }
                }
            val phone = TestPhone(this).apply { WatchLink.environment = environment(context, work) { 1_000L } }

            phone.pairWatch(context)

            assertEquals(listOf("link-work"), recording.committedOn)
        }
}
