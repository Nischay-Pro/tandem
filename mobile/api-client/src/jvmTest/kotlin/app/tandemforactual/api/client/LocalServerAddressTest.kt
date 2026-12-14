package app.tandemforactual.api.client

import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.serverIdentity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class LocalServerAddressTest {
    private val url = "https://budget.example"
    private val main = "budget.example"
    private val lanHost = "192.168.1.10"
    private val lan = "https://$lanHost:5006"

    private suspend fun signedIn(
        server: FakeActualServer = FakeActualServer(),
        allowInsecurePrivateNetwork: Boolean = false,
    ): TandemApiClient =
        TandemApiClient(allowInsecurePrivateNetwork, server.http, TempBudgetFiles(), today = { "2026-11-21" }).also {
            it.signInWithPassword(url, "test", "Phone")
            server.requestedHosts.clear()
        }

    @Test
    fun withoutALocalAddressEveryRequestGoesToTheServerAddress() =
        runBlocking {
            val server = FakeActualServer()
            val client = signedIn(server)
            client.setLocalServerUrl(null)
            assertFalse(client.refreshLocalServer())
            client.setLocalServerUrl("  ")
            assertFalse(client.refreshLocalServer())
            client.listBudgets()
            assertFalse(client.isUsingLocalServer)
            assertEquals(url, client.activeServerUrl)
            assertEquals(listOf(main), server.requestedHosts)
        }

    @Test
    fun aLocalAddressThatAcceptsTheSessionCarriesEveryRequest() =
        runBlocking {
            val server = FakeActualServer()
            val client = signedIn(server)
            client.setLocalServerUrl("$lan/")
            assertFalse(client.isUsingLocalServer)
            assertTrue(client.refreshLocalServer())
            assertTrue(client.isUsingLocalServer)
            assertEquals(lan, client.activeServerUrl)
            assertEquals(url, client.currentServerUrl)
            assertTrue(""""serverUrl":"$url"""" in checkNotNull(client.exportStoredSession()))
            server.requestedHosts.clear()
            client.listBudgets()
            client.budget("group")
            assertEquals(setOf(lanHost), server.requestedHosts.toSet())
            client.setLocalServerUrl(lan)
            assertTrue(client.isUsingLocalServer)
            client.close()
        }

    @Test
    fun anotherServerAtTheLocalAddressIsNotUsed() =
        runBlocking {
            val server = FakeActualServer().apply { strangerHosts += lanHost }
            val client = signedIn(server)
            client.setLocalServerUrl(lan)
            assertFalse(client.refreshLocalServer())
            server.requestedHosts.clear()
            client.listBudgets()
            assertEquals(listOf(main), server.requestedHosts)
        }

    @Test
    fun aLocalAddressThatAnswersLikeTheServerIsConfirmedWithTheToken() =
        runBlocking {
            val server = FakeActualServer()
            val client = signedIn(server, allowInsecurePrivateNetwork = true)
            server.tokenHosts.clear()
            client.setLocalServerUrl("http://$lanHost:5006")
            assertTrue(client.refreshLocalServer())
            assertEquals(listOf(lanHost), server.tokenHosts)
        }

    @Test
    fun aLocalAddressThatAnswersDifferentlyNeverReceivesTheToken() =
        runBlocking {
            val server = FakeActualServer().apply { otherDeviceHosts += lanHost }
            val client = signedIn(server, allowInsecurePrivateNetwork = true)
            client.setLocalServerUrl("http://$lanHost:5006")
            assertFalse(client.refreshLocalServer())
            server.otherDeviceHosts.clear()
            server.otherVersionHosts += lanHost
            assertFalse(client.refreshLocalServer())
            assertTrue(lanHost in server.requestedHosts)
            assertFalse(lanHost in server.tokenHosts)
            assertEquals(url, client.activeServerUrl)
        }

    @Test
    fun withoutAnAnswerFromTheServerAddressTheLocalAddressNeverReceivesTheToken() =
        runBlocking {
            val server = FakeActualServer()
            val client = signedIn(server, allowInsecurePrivateNetwork = true)
            server.unreachableHosts += main
            server.tokenHosts.clear()
            client.setLocalServerUrl("http://$lanHost:5006")
            assertFalse(client.refreshLocalServer())
            assertTrue(lanHost in server.requestedHosts)
            assertEquals(emptyList(), server.tokenHosts)
        }

    @Test
    fun theServerAddressesSavedAnswersConfirmTheLocalAddressWhenItCantBeReached() =
        runBlocking {
            val server = FakeActualServer()
            val client = signedIn(server, allowInsecurePrivateNetwork = true)
            client.setLocalServerUrl("http://$lanHost:5006")
            assertTrue(client.refreshLocalServer())
            val stored = checkNotNull(client.exportStoredSession())
            assertTrue("serverAnswers" in stored)
            val restored = TandemApiClient(true, server.http, TempBudgetFiles(), today = { "2026-11-21" })
            restored.restoreStoredSession(stored)
            restored.setLocalServerUrl("http://$lanHost:5006")
            server.unreachableHosts += main
            server.tokenHosts.clear()
            assertTrue(restored.refreshLocalServer())
            assertEquals(listOf(lanHost), server.tokenHosts)
            server.unreachableHosts.clear()
            server.actualVersion = "26.12.0"
            assertTrue(restored.refreshLocalServer())
            server.unreachableHosts += main
            assertTrue(restored.refreshLocalServer())
            server.unreachableHosts.clear()
            server.stalledHosts += main
            assertTrue(restored.refreshLocalServer(timeoutMillis = 200L))
            server.stalledHosts.clear()
            restored.signInWithToken("https://other.example", "session")
            assertFalse("serverAnswers" in checkNotNull(restored.exportStoredSession()))
        }

    @Test
    fun thePreCheckSendsTheLocalAddressNoCustomHeaders() =
        runBlocking {
            val server = FakeActualServer().apply { otherDeviceHosts += lanHost }
            val client = signedIn(server, allowInsecurePrivateNetwork = true)
            client.customHeaders = mapOf("CF-Access-Client-Id" to "proxy-id")
            client.setLocalServerUrl("http://$lanHost:5006")
            assertFalse(client.refreshLocalServer())
            assertTrue(server.proxyHeaderRequests.none { it.startsWith(lanHost) })
            assertTrue("$main/account/needs-bootstrap" in server.proxyHeaderRequests)
            server.otherDeviceHosts.clear()
            server.proxyHeaderRequests.clear()
            assertTrue(client.refreshLocalServer())
            assertEquals(listOf("$lanHost/account/validate"), server.proxyHeaderRequests.filter { it.startsWith(lanHost) })
        }

    @Test
    fun anUnreachableOrSilentLocalAddressIsNotUsed() =
        runBlocking {
            val server = FakeActualServer().apply { unreachableHosts += lanHost }
            val client = signedIn(server)
            client.setLocalServerUrl(lan)
            assertFalse(client.refreshLocalServer())
            server.unreachableHosts.clear()
            server.stalledHosts += lanHost
            assertFalse(client.refreshLocalServer(timeoutMillis = 50))
            assertEquals(url, client.activeServerUrl)
        }

    @Test
    fun theLocalAddressIsOnlyCheckedWhileSignedInAndWhenItDiffersFromTheServerAddress() =
        runBlocking {
            val server = FakeActualServer()
            val signedOut = TandemApiClient(http = server.http)
            signedOut.setLocalServerUrl(lan)
            assertFalse(signedOut.refreshLocalServer())
            assertEquals(emptyList(), server.requestedHosts)
            val client = signedIn(server)
            client.setLocalServerUrl("$url/")
            assertFalse(client.refreshLocalServer())
            assertEquals(emptyList(), server.requestedHosts)
        }

    @Test
    fun theLocalAddressFollowsTheServerAddressRules() =
        runBlocking {
            val strict = signedIn()
            for (address in listOf("http://$lanHost:5006", "$lanHost:5006", "https://user:pass@$lanHost", "https://")) {
                assertEquals("invalid-server-url", assertFailsWith<TandemApiException> { strict.setLocalServerUrl(address) }.errorCode)
            }
            val home = signedIn(allowInsecurePrivateNetwork = true)
            home.setLocalServerUrl("http://$lanHost:5006")
            assertTrue(home.refreshLocalServer())
            assertEquals(
                "invalid-server-url",
                assertFailsWith<TandemApiException> { home.setLocalServerUrl("http://budget.example.org") }.errorCode,
            )
            assertTrue(home.isUsingLocalServer)
        }

    @Test
    fun aLostLocalAddressHandsBackToTheServerAddress() =
        runBlocking {
            val server = FakeActualServer()
            val client = signedIn(server)
            client.setLocalServerUrl(lan)
            assertTrue(client.refreshLocalServer())
            server.files = "not json"
            assertFailsWith<TandemApiException> { client.listBudgets() }
            assertTrue(client.isUsingLocalServer)
            server.unreachableHosts += main
            assertFailsWith<TandemApiException> { client.readActualLoginMethods(url) }
            assertTrue(client.isUsingLocalServer)
            server.unreachableHosts.clear()
            server.unreachableHosts += lanHost
            assertEquals("address_unreachable", assertFailsWith<TandemApiException> { client.listBudgets() }.errorCode)
            assertFalse(client.isUsingLocalServer)
            assertEquals(url, client.activeServerUrl)
            server.requestedHosts.clear()
            assertFailsWith<TandemApiException> { client.listBudgets() }
            assertEquals(listOf(main), server.requestedHosts)
        }

    @Test
    fun changingOrRemovingTheLocalAddressStopsUsingIt() =
        runBlocking {
            val client = signedIn()
            client.setLocalServerUrl(lan)
            assertTrue(client.refreshLocalServer())
            client.setLocalServerUrl("https://192.168.1.11")
            assertFalse(client.isUsingLocalServer)
            assertTrue(client.refreshLocalServer())
            client.setLocalServerUrl(null)
            assertFalse(client.isUsingLocalServer)
            assertEquals(url, client.activeServerUrl)
        }

    @Test
    fun signingInToAnotherServerOrOutStopsUsingTheLocalAddress() =
        runBlocking {
            val server = FakeActualServer()
            val client = signedIn(server)
            client.setLocalServerUrl(lan)
            assertTrue(client.refreshLocalServer())
            val stored = checkNotNull(client.exportStoredSession())
            client.signInWithToken("https://other.example", "session")
            assertFalse(client.isUsingLocalServer)
            assertNull(client.localServerAddress)
            assertFalse(client.refreshLocalServer())
            client.forgetSession()
            assertFalse(client.isUsingLocalServer)
            client.restoreStoredSession(stored)
            assertEquals(url, client.activeServerUrl)
            assertTrue(client.refreshLocalServer())
            server.requestedHosts.clear()
            client.listBudgets()
            assertEquals(listOf(lanHost), server.requestedHosts)
        }

    @Test
    fun aCheckOvertakenByANewAddressChangesNothing() =
        runBlocking {
            val gate = CompletableDeferred<Unit>()
            val server = FakeActualServer().apply { validateGate = gate }
            val client = signedIn(server)
            client.setLocalServerUrl(lan)
            val check = async { client.refreshLocalServer() }
            while (lanHost !in server.requestedHosts) delay(1)
            client.setLocalServerUrl("https://192.168.1.11")
            gate.complete(Unit)
            assertFalse(check.await())
            assertEquals(url, client.activeServerUrl)
        }

    @Test
    fun cancellingTheCheckCancelsIt() =
        runBlocking {
            val server = FakeActualServer().apply { stalledHosts += lanHost }
            val client = signedIn(server)
            client.setLocalServerUrl(lan)
            val check = launch { client.refreshLocalServer(timeoutMillis = Long.MAX_VALUE) }
            while (lanHost !in server.requestedHosts) delay(1)
            check.cancel()
            check.join()
            assertTrue(check.isCancelled)
            assertFalse(client.isUsingLocalServer)
        }

    @Test
    fun theLocalAddressBelongsToItsServerAndTravelsWithItsSignIn() =
        runBlocking {
            val server = FakeActualServer()
            val client = signedIn(server)
            client.setLocalServerUrl(lan)
            val stored = checkNotNull(client.exportStoredSession())
            val identity = serverIdentity(url, "actual:$main")
            assertEquals(identity, storedSessionServer(stored))
            assertTrue(storedSessionIsActive(stored, emptyMap()))
            assertTrue(storedSessionIsActive(stored, mapOf(AppPreferencesStore.ACTIVE_SERVER_KEY to identity)))
            assertFalse(storedSessionIsActive(stored, mapOf(AppPreferencesStore.ACTIVE_SERVER_KEY to "other")))
            assertNull(storedSessionServer("{"))
            assertNull(storedSessionServer("nope"))
            assertNull(storedSessionServer("[]"))
            assertNull(storedSessionServer("""{"serverUrl":"$url"}"""))

            val restored = TandemApiClient(false, server.http, TempBudgetFiles(), today = { "2026-11-21" })
            restored.restoreStoredSession(stored)
            assertEquals(lan, restored.localServerAddress)
            restored.forgetSession()
            restored.forgetSession()
            restored.signInWithPassword(url, "test", "Phone")
            assertEquals(lan, restored.localServerAddress)
            restored.forgetSession()
            restored.signInWithToken("https://other.example", "session")
            assertNull(restored.localServerAddress)
            assertFalse("localServerUrl" in checkNotNull(restored.exportStoredSession()))
        }
}
