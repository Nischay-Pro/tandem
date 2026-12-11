package app.tandemforactual.ui

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.database.TandemDatabase
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/** Order outside the compose rule: databases close after the composition, their scopes and queries are done. */
internal class TestDatabases : ExternalResource() {
    private val queries = TrackedDispatcher()
    private val databases = mutableListOf<TandemDatabase>()
    private val scopes = mutableListOf<CoroutineScope>()

    fun open(): TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(queries)
            .build()
            .also { databases += it }

    fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }

    override fun after() {
        runBlocking { scopes.forEach { it.coroutineContext.job.cancelAndJoin() } }
        queries.awaitIdle()
        databases.forEach { it.close() }
    }

    private class TrackedDispatcher : CoroutineDispatcher() {
        private val running = AtomicInteger()

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            running.incrementAndGet()
            Dispatchers.IO.dispatch(context) {
                try {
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
    }
}
