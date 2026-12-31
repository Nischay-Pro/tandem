package app.tandemforactual.android.watch

import app.tandemforactual.android.WATCH_UNLINK_NOTICE_MS
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.LostDeviceCredentialException
import app.tandemforactual.watch.link.LinkCredentials
import java.security.KeyStoreException
import java.security.ProviderException
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stands in for the Keystore-sealed store: one value, and a record of every call. */
class MemorySecrets : DeviceCredentialStore {
    var value: String? = null
    var failure: Exception? = null
    var writeFailure: Exception? = null
    var writes = 0
    var clears = 0
    var onClear: () -> Unit = {}
    var onWrite: () -> Unit = {}

    override fun read(): String? {
        failure?.let { throw it }
        return value
    }

    override fun write(value: String) {
        (failure ?: writeFailure)?.let { throw it }
        writes++
        this.value = value
        onWrite()
    }

    override fun clear() {
        clears++
        value = null
        onClear()
    }
}

class WatchLinkStoreTest {
    private val secrets = MemorySecrets()
    private var now = 1_000L
    private val key = ByteArray(32) { it.toByte() }

    private fun store() = WatchLinkStore(secrets, { now }, { "Watch $it" }, Dispatchers.Unconfined)

    @Test
    fun lostLinksReadAsNoneAndANewLinkReplacesThem() {
        secrets.failure = LostDeviceCredentialException()

        assertNull(runBlocking { store().key("link-1") })
        secrets.failure = null
        runBlocking { store().store(LinkCredentials("link-1", key)) }

        assertArrayEquals(key, runBlocking { store().key("link-1") })
    }

    @Test
    fun keysLiveOnlyInsideTheSealedValue() {
        runBlocking { store().store(LinkCredentials("link-1", key)) }

        val sealed = checkNotNull(secrets.value)
        assertTrue(Base64.getEncoder().encodeToString(key) in sealed)
        assertArrayEquals(key, runBlocking { store().key("link-1") })
    }

    @Test
    fun aNewLinkIsListedWithItsNameAndTime() {
        runBlocking { store().store(LinkCredentials("link-1", key)) }

        val watch = runBlocking { store().watches() }.single()
        assertEquals("link-1", watch.linkId)
        assertEquals("Watch 1", watch.name)
        assertEquals(1_000L, watch.createdAtEpochMs)
        assertNull(watch.lastConnectedAtEpochMs)
    }

    @Test
    fun eachNewWatchTakesTheLowestFreeNumber() {
        val store = store()
        runBlocking {
            listOf("link-1", "link-2", "link-3").forEach { store.store(LinkCredentials(it, key)) }
            store.remove("link-2")
            store.store(LinkCredentials("link-4", key))
            store.store(LinkCredentials("link-1", key))
        }

        val names = runBlocking { store.watches() }.associate { it.linkId to it.name }
        assertEquals(mapOf("link-3" to "Watch 3", "link-4" to "Watch 2", "link-1" to "Watch 1"), names)
    }

    @Test
    fun aKeyLookupWritesNothing() {
        val store = store()
        runBlocking { store.store(LinkCredentials("link-1", key)) }

        runBlocking { store.key("link-1") }

        assertEquals(1, secrets.writes)
        assertNull(runBlocking { store.watches() }.single().lastConnectedAtEpochMs)
    }

    @Test
    fun aConnectionIsRecorded() {
        val store = store()
        runBlocking { store.store(LinkCredentials("link-1", key)) }
        now = 5_000L

        runBlocking {
            store.connected("link-1")
            store.connected("link-2")
        }

        assertEquals(5_000L, runBlocking { store.watches() }.single().lastConnectedAtEpochMs)
        assertEquals(2, secrets.writes)
    }

    @Test
    fun anUnknownLinkHasNoKeyAndWritesNothing() {
        val store = store()
        runBlocking { store.store(LinkCredentials("link-1", key)) }

        assertNull(runBlocking { store.key("link-2") })
        assertEquals(1, secrets.writes)
    }

    @Test
    fun linkingTheSameIdAgainReplacesIt() {
        val store = store()
        val newKey = ByteArray(32) { 7 }
        runBlocking {
            store.store(LinkCredentials("link-1", key))
            store.store(LinkCredentials("link-1", newKey))
        }

        assertEquals(1, runBlocking { store.watches() }.size)
        assertArrayEquals(newKey, runBlocking { store.key("link-1") })
    }

    @Test
    fun removingTheLastWatchDeletesTheSealedValue() {
        val store = store()
        runBlocking {
            store.store(LinkCredentials("link-1", key))
            store.store(LinkCredentials("link-2", key))
        }

        assertTrue(runBlocking { store.remove("link-1") })
        assertEquals(listOf("link-2"), runBlocking { store.watches() }.map { it.linkId })
        assertTrue(runBlocking { store.remove("link-2") })
        assertFalse(runBlocking { store.remove("link-2") })
        assertNull(secrets.value)
        assertEquals(1, secrets.clears)
    }

    @Test
    fun anUnlinkedWatchKeepsItsKeyUntilTheNoticeRunsOut() {
        val store = store()
        runBlocking {
            store.store(LinkCredentials("link-1", key))
            store.store(LinkCredentials("link-2", key))
        }

        assertTrue(runBlocking { store.unlink("link-1") })
        assertFalse(runBlocking { store.unlink("link-1") })
        assertFalse(runBlocking { store.unlink("link-3") })

        assertEquals(listOf(1_000L, null), runBlocking { store.watches() }.map { it.unlinkedAtEpochMs })
        assertTrue(runBlocking { store.unlinking("link-1") })
        assertFalse(runBlocking { store.unlinking("link-2") })
        assertArrayEquals(key, runBlocking { store.key("link-1") })

        now = 5_000L
        runBlocking { store.connected("link-1") }
        assertTrue(runBlocking { store.unlinking("link-1") })

        now = 1_000L + WATCH_UNLINK_NOTICE_MS
        val writes = secrets.writes
        assertNull(runBlocking { store.key("link-1") })
        assertEquals(writes + 1, secrets.writes)
        assertFalse(checkNotNull(secrets.value).contains("link-1"))
        assertEquals(listOf("link-2"), runBlocking { store.watches() }.map { it.linkId })
        assertEquals(writes + 1, secrets.writes)
    }

    @Test
    fun aNewWatchMayTakeTheNameOfOneBeingUnlinked() {
        val store = store()
        runBlocking {
            store.store(LinkCredentials("link-1", key))
            store.unlink("link-1")
            store.store(LinkCredentials("link-2", key))
        }

        assertEquals("Watch 1", runBlocking { store.watches() }.single { it.unlinkedAtEpochMs == null }.name)
    }

    @Test
    fun keyStoreFailuresSurfaceAsIllegalState() {
        listOf(KeyStoreException("locked"), ProviderException("gone"), IllegalArgumentException("bad iv")).forEach { failure ->
            secrets.failure = failure

            val error = assertThrows(IllegalStateException::class.java) { runBlocking { store().key("link-1") } }

            assertSame(failure, error.cause)
        }
    }

    @Test
    fun aDamagedValueSurfacesAsIllegalState() {
        listOf(
            "not json",
            "[{}]",
            """[{"id":"a","key":"*","name":"W","created":"1"}]""",
            """[{"id":"a","key":"AAAA","name":"W","created":"1","connected":"\"8"}]""",
        ).forEach { damaged ->
            secrets.value = damaged

            assertThrows(IllegalStateException::class.java) { runBlocking { store().watches() } }
        }
    }

    @Test
    fun aFailedSaveDoesNotLink() {
        secrets.failure = IllegalStateException("Could not save device credential")

        assertThrows(IllegalStateException::class.java) { runBlocking { store().store(LinkCredentials("link-1", key)) } }
        secrets.failure = null
        assertTrue(runBlocking { store().watches() }.isEmpty())
    }
}
