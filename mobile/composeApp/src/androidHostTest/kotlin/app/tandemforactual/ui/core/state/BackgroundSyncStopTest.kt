package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.session.BackgroundBudgetKey
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class BackgroundSyncStopTest {
    private class MemoryStore(
        var value: String? = null,
    ) : DeviceCredentialStore {
        override fun read() = value

        override fun write(value: String) {
            this.value = value
        }

        override fun clear() {
            value = null
        }
    }

    @Test
    fun aForcedStopIsKeptUntilBackgroundSyncIsTurnedOnAgain() {
        val state = AppState().apply { backgroundSyncEnabled = true }
        state.stopBackgroundSync()
        assertFalse(state.backgroundSyncEnabled)
        assertTrue(state.backgroundSyncStopped)

        val restored = AppState().apply { restorePersistentSettings(state.persistentSettings()) }
        assertFalse(restored.backgroundSyncEnabled)
        assertTrue(restored.backgroundSyncStopped)

        restored.backgroundSyncEnabled = true
        assertFalse(restored.backgroundSyncStopped)
        assertEquals("false", restored.persistentSettings()["backgroundSyncStopped"])
    }

    @Test
    fun onlyAProvenNewPasswordStopsBackgroundSync() =
        runBlocking {
            val store = MemoryStore(BackgroundBudgetKey.encode("b1", "secret"))
            val state = AppState().apply { backgroundSyncEnabled = true }

            state.forgetChangedBackgroundPassword(store, "b1", "secret")
            assertTrue(state.backgroundSyncEnabled)
            assertEquals(BackgroundBudgetKey.encode("b1", "secret"), store.value)

            state.forgetChangedBackgroundPassword(store, "b1", "changed")
            assertFalse(state.backgroundSyncEnabled)
            assertTrue(state.backgroundSyncStopped)
            assertNull(store.value)
        }
}
