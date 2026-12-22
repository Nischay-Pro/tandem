package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_address_unreachable
import app.tandemforactual.ui.generated.resources.session_api_device_offline
import app.tandemforactual.ui.generated.resources.session_api_host_unreachable
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnreachableMessageTest {
    private val fallback = "fallback".asUiText()

    @AfterTest
    fun forgetConnectivity() {
        DeviceConnectivity.report(null)
    }

    @Test
    fun offlineDeviceIsToldSoWhateverTheServer() {
        assertEquals(uiText(Res.string.session_api_device_offline), unreachableMessage("budget.example.com", deviceOffline = true))
        assertEquals(
            uiText(Res.string.session_api_device_offline),
            apiFailureMessage("network-error", null, ApiFailureContext.SYNC, fallback, "budget.example.com", deviceOffline = true),
        )
    }

    @Test
    fun onlineDeviceNamesTheServerThatDidNotAnswer() {
        assertEquals(
            uiText(Res.string.session_api_host_unreachable, "budget.example.com"),
            apiFailureMessage(
                "address_unreachable",
                null,
                ApiFailureContext.SIGN_IN,
                fallback,
                "budget.example.com",
                deviceOffline = false,
            ),
        )
        assertEquals(uiText(Res.string.session_api_address_unreachable), unreachableMessage(null, deviceOffline = false))
        assertEquals(uiText(Res.string.session_api_address_unreachable), unreachableMessage(" ", deviceOffline = false))
    }

    @Test
    fun messagesFollowThePlatformReport() {
        assertFalse(DeviceConnectivity.isOffline)
        DeviceConnectivity.report(false)
        assertTrue(DeviceConnectivity.isOffline)
        assertEquals(
            uiText(Res.string.session_api_device_offline),
            apiFailureMessage("network-error", null, ApiFailureContext.SYNC, fallback),
        )
        DeviceConnectivity.report(true)
        assertFalse(DeviceConnectivity.isOffline)
        assertEquals(true, DeviceConnectivity.online.value)
    }

    @Test
    fun foregroundSyncReportsSavingOnlyAfterTheDownload() {
        val started = SyncPresentationState().begin("budget-1")
        assertEquals(null, started.savingTransactions)
        val saving = started.saving(1_240)
        assertEquals(1_240, saving.savingTransactions)
        assertEquals(null, saving.stopped().savingTransactions)
        assertEquals(null, saving.begin("budget-1").savingTransactions)
        assertEquals(null, saving.succeeded().savingTransactions)
    }
}
