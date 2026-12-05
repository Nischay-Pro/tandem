package app.tandemforactual.ui.core.platform

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeviceAccessTest {
    @Test
    fun aServerOnTheHomeNetworkNeedsLocalNetworkAccess() {
        listOf(
            "http://192.168.1.20:5006",
            "https://10.0.0.4/budget",
            "http://[fd12::1]:5006",
            "http://actual.local",
            "nas.local:5006",
            "http://user@172.16.0.2",
        ).forEach { assertTrue(onHomeNetwork(it), it) }
    }

    @Test
    fun aServerOnTheInternetDoesNot() {
        listOf("https://budget.example.com", "https://8.8.8.8", "", "   ", "https://local.example.com").forEach {
            assertFalse(onHomeNetwork(it), it)
        }
    }
}
