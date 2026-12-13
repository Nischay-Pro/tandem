package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.BACKUP_NOW
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WebDavBackupUploadTest {
    private class MemoryPending : PendingWebDavBackup {
        var queued: Pair<QueuedWebDavBackup, ByteArray>? = null

        override fun write(
            upload: QueuedWebDavBackup,
            content: ByteArray,
        ) {
            queued = upload to content
        }

        override fun read(): QueuedWebDavBackup? = queued?.first

        override fun readWithContent(): Pair<QueuedWebDavBackup, ByteArray>? = queued

        override fun clear() {
            queued = null
        }

        override fun clearIfStill(upload: QueuedWebDavBackup) {
            if (read() == upload) clear()
        }
    }

    private class FakeDav(
        private val rejectSignIn: Boolean = false,
    ) {
        val files = linkedMapOf<String, ByteArray>()
        var connections = 0

        fun connect(
            url: String,
            user: String,
            password: String,
        ): WebDavClient {
            connections++
            return WebDavClient(HttpClient(MockEngine { request -> reply(request) }), url, user, password)
        }

        private fun MockRequestHandleScope.reply(request: HttpRequestData) =
            when {
                rejectSignIn -> {
                    respond("", HttpStatusCode.Unauthorized)
                }

                request.method.value == "PROPFIND" -> {
                    val items = files.keys.joinToString("") { "<d:response><d:href>/dav/$it</d:href></d:response>" }
                    respond(
                        "<d:multistatus><d:response><d:href>/dav/</d:href></d:response>$items</d:multistatus>",
                        HttpStatusCode.MultiStatus,
                    )
                }

                request.method.value == "PUT" -> {
                    files[request.url.encodedPath.substringAfterLast('/')] = (request.body as OutgoingContent.ByteArrayContent).bytes()
                    respond("", HttpStatusCode.Created)
                }

                request.method.value == "MOVE" -> {
                    val moved = files.remove(request.url.encodedPath.substringAfterLast('/'))
                    if (moved != null) files[request.headers["Destination"].orEmpty().substringAfterLast('/')] = moved
                    respond("", HttpStatusCode.Created)
                }

                else -> {
                    files.remove(request.url.encodedPath.substringAfterLast('/'))
                    respond("", HttpStatusCode.NoContent)
                }
            }
    }

    @Test
    fun wifiOnlyUploadsWaitForUnmeteredNetworksAndNoUploadRunsOffline() {
        assertTrue(SyncNetwork.WIFI.allowsUpload(NetworkKind.UNMETERED))
        assertFalse(SyncNetwork.WIFI.allowsUpload(NetworkKind.METERED))
        assertTrue(SyncNetwork.ANY.allowsUpload(NetworkKind.METERED))
        assertTrue(SyncNetwork.ANY.allowsUpload(NetworkKind.UNMETERED))
        assertFalse(SyncNetwork.ANY.allowsUpload(null))
        assertFalse(SyncNetwork.WIFI.allowsUpload(null))
    }

    @Test
    fun aQueuedBackupIsUploadedOldCopiesTrimmedAndTheResultRecorded() =
        withStore { store ->
            setUp(store)
            val dav = FakeDav()
            val older = (1..8).map { AutomaticBackups.fileName("Home", "b1", "2026-11-0$it-0900", sealed = false) }
            older.forEach { dav.files[it] = byteArrayOf(0) }
            dav.files["notes.txt"] = byteArrayOf(0)
            val pending = MemoryPending()
            val name = AutomaticBackups.fileName("Home", "b1", "2026-12-01-0900", sealed = false)
            pending.write(QueuedWebDavBackup(name, "b1", "Home"), byteArrayOf(4, 2))

            assertTrue(uploadQueuedWebDavBackup(store, pending, { "secret" }, { BACKUP_NOW }, connect = dav::connect))

            assertNull(pending.read())
            assertContentEquals(byteArrayOf(4, 2), dav.files[name])
            assertEquals(setOf(name, "notes.txt") + older.drop(2), dav.files.keys)
            val preferences = store.read()
            val result = AutomaticBackupResult.decode(preferences[AutomaticBackupResult.KEY])
            assertEquals(setOf(BackupDestination.FOLDER, BackupDestination.WEBDAV), result?.savedTo)
            assertEquals(emptySet(), result?.waiting)
            assertEquals(BACKUP_NOW.toString(), preferences[AutomaticBackupSettings.LAST_RUN])
        }

    @Test
    fun nothingQueuedOrWebDavTurnedOffNeedsNoUpload() =
        withStore { store ->
            val dav = FakeDav()
            val pending = MemoryPending()
            assertTrue(uploadQueuedWebDavBackup(store, pending, { "secret" }, { BACKUP_NOW }, connect = dav::connect))
            pending.write(QueuedWebDavBackup("a.zip", "b1", "Home"), byteArrayOf(1))

            assertTrue(uploadQueuedWebDavBackup(store, pending, { "secret" }, { BACKUP_NOW }, connect = dav::connect))

            assertNull(pending.read())
            assertEquals(0, dav.connections)
        }

    @Test
    fun anUnsuitableNetworkKeepsTheBackupQueued() =
        withStore { store ->
            setUp(store)
            val dav = FakeDav()
            val pending = MemoryPending()
            pending.write(QueuedWebDavBackup("a.zip", "b1", "Home"), byteArrayOf(1))

            assertFalse(uploadQueuedWebDavBackup(store, pending, { "secret" }, { BACKUP_NOW }, { false }, dav::connect))

            assertEquals("a.zip", pending.read()?.name)
            assertEquals(0, dav.connections)
            assertEquals(WAITING, AutomaticBackupResult.decode(store.read()[AutomaticBackupResult.KEY]))
        }

    @Test
    fun aMissingPasswordOrRejectedSignInIsRecordedAndRetried() =
        withStore { store ->
            setUp(store)
            val pending = MemoryPending()
            pending.write(QueuedWebDavBackup("a.zip", "b1", "Home"), byteArrayOf(1))

            assertFalse(uploadQueuedWebDavBackup(store, pending, { error("locked") }, { BACKUP_NOW }, connect = FakeDav()::connect))
            assertEquals(BackupProblem.WEBDAV_PASSWORD, AutomaticBackupResult.decode(store.read()[AutomaticBackupResult.KEY])?.problem)

            assertFalse(
                uploadQueuedWebDavBackup(store, pending, { "wrong" }, { BACKUP_NOW }, connect = FakeDav(rejectSignIn = true)::connect),
            )
            val result = AutomaticBackupResult.decode(store.read()[AutomaticBackupResult.KEY])
            assertEquals(BackupProblem.WEBDAV, result?.problem)
            assertEquals(emptySet(), result?.waiting)
            assertEquals("a.zip", pending.read()?.name)
        }

    private suspend fun setUp(store: AppPreferencesStore) {
        AutomaticBackupSettings(enabled = true, folder = "folder", webDavUrl = "https://dav.example/dav", webDavUser = "sam")
            .toPreferences()
            .forEach { (name, value) -> store.putValue(name, value) }
        store.putValue(AutomaticBackupResult.KEY, WAITING.encode())
    }

    private fun withStore(block: suspend (AppPreferencesStore) -> Unit) =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                block(AppPreferencesStore(database))
            } finally {
                database.close()
            }
        }

    private companion object {
        val WAITING =
            AutomaticBackupResult(
                AutomaticBackupResult.Outcome.SAVED,
                savedTo = setOf(BackupDestination.FOLDER),
                waiting = setOf(BackupDestination.WEBDAV),
            )
    }
}
