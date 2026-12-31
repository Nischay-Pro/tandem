package app.tandemforactual.ui

import android.content.Context
import android.os.Looper
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.ui.core.session.TandemMobileSession
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf

/** Order outside the compose rule: databases close after the composition, their scopes and queries are done. */
class TestDatabases : ExternalResource() {
    private val queries = TrackedDispatcher()
    private val databases = mutableListOf<TandemDatabase>()
    private val scopes = mutableListOf<CoroutineScope>()
    private val sessions = mutableListOf<TandemMobileSession>()

    /** [beforeQuery] runs on the query's thread, to make a test's database slow at a chosen moment. */
    fun open(beforeQuery: () -> Unit = {}): TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(TrackedDispatcher(beforeQuery, queries.running))
            .build()
            .also { databases += it }

    /** As [open], in a file and set up as the app sets it up. */
    fun openFile(
        context: Context,
        path: String,
    ): TandemDatabase =
        openTandemDatabase(
            Room.databaseBuilder<TandemDatabase>(context = context, name = path).setQueryCoroutineContext(queries),
            AndroidSQLiteDriver(),
        ).also { databases += it }

    /** [session]'s work, a counting build or a read of a database, is cancelled and awaited before the databases close. */
    internal fun track(session: TandemMobileSession): TandemMobileSession = session.also { sessions += it }

    fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }

    private var watchdog: Thread? = null

    override fun before() {
        val test = Thread.currentThread()
        watchdog =
            Thread({ watch(test) }, "test-watchdog").apply {
                isDaemon = true
                start()
            }
    }

    override fun after() {
        try {
            end(scopes + sessions.map { it.sessionScope })
            queries.awaitIdle()
            databases.forEach { it.close() }
        } finally {
            watchdog?.interrupt()
        }
    }

    /** Cancels each of [ended] and waits, running the main thread this is: cancelled work waiting for it ends only there. */
    private fun end(ended: List<CoroutineScope>) {
        val deadline = System.nanoTime() + SCOPE_END_TIMEOUT_NANOS
        ended.forEach { scope ->
            val job = scope.coroutineContext.job
            job.cancel()
            while (!job.isCompleted) {
                check(System.nanoTime() < deadline) { "Work was still running after the test" }
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(1)
            }
        }
    }

    /** Prints every thread's stack when the test, its teardown included, runs past the limit, then interrupts it, and ends the JVM if that does not free it. */
    private fun watch(test: Thread) {
        try {
            Thread.sleep(TEST_LIMIT_MILLIS)
            System.err.println("A test ran past ${TEST_LIMIT_MILLIS / MILLIS_PER_SECOND} s; all threads:")
            System.err.println(allStacks())
            test.interrupt()
            Thread.sleep(INTERRUPT_GRACE_MILLIS)
            System.err.println("The interrupted test did not end; stopping the JVM:")
            System.err.println(allStacks())
            Runtime.getRuntime().halt(HANG_EXIT_CODE)
        } catch (stopped: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun allStacks(): String =
        buildString {
            Thread.getAllStackTraces().forEach { (thread, stack) ->
                appendLine("thread ${thread.name} ${thread.state}")
                stack.forEach { appendLine("    at $it") }
                appendLine()
            }
        }

    private class TrackedDispatcher(
        private val beforeQuery: () -> Unit = {},
        val running: AtomicInteger = AtomicInteger(),
    ) : CoroutineDispatcher() {
        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            running.incrementAndGet()
            Dispatchers.IO.dispatch(context) {
                try {
                    beforeQuery()
                    block.run()
                } finally {
                    running.decrementAndGet()
                }
            }
        }

        fun awaitIdle() {
            val deadline = System.nanoTime() + IDLE_TIMEOUT_NANOS
            while (running.get() > 0) {
                check(System.nanoTime() < deadline) { "Database queries were still running after the test" }
                Thread.sleep(1)
            }
        }
    }

    private companion object {
        const val IDLE_TIMEOUT_NANOS = 10_000_000_000L
        const val SCOPE_END_TIMEOUT_NANOS = 10_000_000_000L
        const val TEST_LIMIT_MILLIS = 240_000L
        const val INTERRUPT_GRACE_MILLIS = 30_000L
        const val MILLIS_PER_SECOND = 1_000L
        const val HANG_EXIT_CODE = 3
    }
}
