package app.tandemforactual.ui.core.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val HOME_ADDRESS = "https://home.example.test"
private const val NEW_HOME_ADDRESS = "https://new-home.example.test"

@RunWith(RobolectricTestRunner::class)
class LocalServerAddressPersistenceTest {
    @Test
    fun aChangedLocalAddressIsTheOneUsedAfterARestart() =
        runBlocking {
            val rig = SavedServerRig(newDatabase())
            rig.session.configureLocalServer(HOME_ADDRESS)
            rig.session.configureLocalServer(NEW_HOME_ADDRESS)

            assertEquals(NEW_HOME_ADDRESS, rig.session.localServerAddress)
            assertEquals(NEW_HOME_ADDRESS, addressAfterRestart(rig))
        }

    @Test
    fun aRemovedLocalAddressStaysRemovedAfterARestart() =
        runBlocking {
            val rig = SavedServerRig(newDatabase())
            rig.session.configureLocalServer(HOME_ADDRESS)
            rig.session.configureLocalServer(null)

            assertEquals("", rig.session.localServerAddress)
            assertNull(addressAfterRestart(rig))
        }

    @Test
    fun signingOutAndBackInToTheSameServerKeepsItsLocalAddress() =
        runBlocking {
            val rig = SavedServerRig(newDatabase())
            rig.session.configureLocalServer(HOME_ADDRESS)
            rig.session.forgetDeviceLocally()

            assertTrue(rig.session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))

            assertEquals(HOME_ADDRESS, rig.session.apiClient.localServerAddress)
            assertEquals(HOME_ADDRESS, addressAfterRestart(rig))
        }

    private suspend fun addressAfterRestart(rig: SavedServerRig): String? {
        val restarted = SavedServerRig(rig.database, rig.savedStore, rig.credentials).session
        restarted.restoreStoredSession()
        return restarted.apiClient.localServerAddress
    }
}
