package app.tandemforactual.ui.core.security

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.device_auth_locked_out
import app.tandemforactual.ui.generated.resources.device_auth_not_recognized
import app.tandemforactual.ui.generated.resources.device_auth_unavailable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeviceAuthResultTest {
    @Test
    fun onlyRealFailuresAreExplained() {
        assertNull(DeviceAuthResult.SUCCESS.failureMessage())
        assertNull(DeviceAuthResult.CANCELLED.failureMessage())
        assertEquals(Res.string.device_auth_not_recognized, DeviceAuthResult.NOT_RECOGNIZED.failureMessage())
        assertEquals(Res.string.device_auth_locked_out, DeviceAuthResult.LOCKED_OUT.failureMessage())
        assertEquals(Res.string.device_auth_unavailable, DeviceAuthResult.UNAVAILABLE.failureMessage())
    }

    @Test
    fun localAuthenticationErrorsMapToWhatThePersonCanDo() {
        assertEquals(DeviceAuthResult.SUCCESS, localAuthenticationResult(true, null))
        assertEquals(DeviceAuthResult.NOT_RECOGNIZED, localAuthenticationResult(false, -1L))
        listOf(-2L, -3L, -4L, -9L).forEach { assertEquals(DeviceAuthResult.CANCELLED, localAuthenticationResult(false, it)) }
        assertEquals(DeviceAuthResult.LOCKED_OUT, localAuthenticationResult(false, -8L))
        listOf(-5L, -6L, -7L).forEach { assertEquals(DeviceAuthResult.UNAVAILABLE, localAuthenticationResult(false, it)) }
        assertEquals(DeviceAuthResult.NOT_RECOGNIZED, localAuthenticationResult(false, null))
    }
}
