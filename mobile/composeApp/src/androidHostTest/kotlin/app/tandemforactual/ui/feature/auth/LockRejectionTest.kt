package app.tandemforactual.ui.feature.auth

import app.tandemforactual.ui.core.security.DeviceAuthResult
import kotlin.test.Test
import kotlin.test.assertEquals

class LockRejectionTest {
    @Test
    fun onlyARealRejectionShakesTheLock() {
        val shakes = DeviceAuthResult.entries.filter { it.rejectsUnlock() }

        assertEquals(listOf(DeviceAuthResult.NOT_RECOGNIZED, DeviceAuthResult.LOCKED_OUT), shakes)
    }
}
