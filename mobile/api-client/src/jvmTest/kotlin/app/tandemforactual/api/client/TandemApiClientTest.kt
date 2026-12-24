package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualEditException
import app.tandemforactual.data.actual.ActualSyncException
import app.tandemforactual.data.actual.UnsupportedRuleException
import app.tandemforactual.data.actual.createRule
import app.tandemforactual.data.regions.eu.bank.enablebanking.EnableBanking
import app.tandemforactual.data.regions.eu.bank.gocardless.GoCardless
import app.tandemforactual.data.regions.global.bank.BankInstitution
import app.tandemforactual.data.regions.global.bank.BrowserLink
import app.tandemforactual.data.regions.global.bank.BrowserLinkStatus
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class TandemApiClientTest {
    @Test
    fun todayIsTheDevicesLocalDateNotUtc() {
        val original = java.util.TimeZone.getDefault()
        try {
            for (zone in listOf("Pacific/Kiritimati", "Pacific/Pago_Pago")) {
                java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(zone))
                assertEquals(
                    java.time.LocalDate
                        .now(java.time.ZoneId.of(zone))
                        .toString(),
                    TandemApiClient().today(),
                )
            }
        } finally {
            java.util.TimeZone.setDefault(original)
        }
    }

    private val url = "https://budget.example"

    private fun client(
        server: FakeActualServer = FakeActualServer(),
        files: TempBudgetFiles? = TempBudgetFiles(),
    ) = TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" })

    @Test
    fun signsInAndKeepsTheSession(): Unit =
        runBlocking {
            val client = client()
            assertFalse(client.isAuthenticated)
            assertNull(client.readServerCapabilities())
            assertNull(client.exportStoredSession())
            assertFailsWith<TandemApiException> { client.listBudgets() }.also { assertEquals("sign_in_required", it.errorCode) }
            val methods = client.readActualLoginMethods(url)
            assertTrue(methods.bootstrapped)
            assertEquals("password", methods.loginMethod)
            assertEquals(
                "invalid_credentials",
                assertFailsWith<TandemApiException> { client.signInWithPassword(url, "wrong", "Phone") }.errorCode,
            )
            val device = client.signInWithPassword("$url/", "test", "Phone")
            assertEquals(listOf("group", "locked", "local").filter { it != "local" }, device.budgetIds.filter { it != "local" })
            assertEquals("actual:budget.example", device.principalId)
            assertEquals(url, client.currentServerUrl)
            assertEquals(url, client.activeServerUrl)
            assertFalse(client.isUsingLocalServer)
            assertTrue(client.readServerCapabilities()!!.supports("hold-total"))
            assertEquals(
                listOf(BudgetCatalogItem("group", "Direct", false), BudgetCatalogItem("locked", "Locked", true)),
                client.listBudgets(),
            )
            val stored = checkNotNull(client.exportStoredSession())
            client.forgetSession()
            assertFalse(client.isAuthenticated)
            restoresTheSession(device, stored)
        }

    private suspend fun restoresTheSession(
        device: AuthenticatedDevice,
        stored: String,
    ) {
        val openIdServer = FakeActualServer()
        val restored = client(openIdServer, files = null)
        assertEquals(device, restored.restoreStoredSession(stored))
        assertTrue(restored.isAuthenticated)
        assertEquals(emptyMap(), restored.customHeaders)
        restored.customHeaders = mapOf("CF-Access-Client-Id" to "proxy-id")
        val withHeaders = checkNotNull(restored.exportStoredSession())
        restored.customHeaders = emptyMap()
        restored.restoreStoredSession(withHeaders)
        assertEquals(mapOf("CF-Access-Client-Id" to "proxy-id"), restored.customHeaders)
        val odd = withHeaders.replace("\"proxy-id\"", "{}").replace("\"headers\":{", """"headers":{"X-Null":null,""")
        restored.restoreStoredSession(odd)
        assertEquals(mapOf("X-Null" to "", "CF-Access-Client-Id" to ""), restored.customHeaders)
        assertFailsWith<TandemApiProtocolException> { restored.restoreStoredSession("nope") }
        assertFailsWith<TandemApiProtocolException> { restored.restoreStoredSession("{}") }
        assertFailsWith<TandemApiProtocolException> {
            restored.restoreStoredSession("""{"deviceId":"d","principalId":"p","serverUrl":"$url","token":"t"}""")
        }
        assertEquals("not_supported", assertFailsWith<TandemApiException> { restored.budget("group") }.errorCode)
        restored.setLocalServerUrl("https://lan")
        assertTrue(restored.refreshLocalServer())
        restored.useExternalServerAfterLocalFailure()
        assertFalse(restored.isUsingLocalServer)
        assertEquals(1, restored.withExclusiveSession { 1 })
        assertEquals("https://idp.example/authorize", restored.startActualOpenIdSignIn(url, "d", "c", "http://localhost:49152/state"))
        assertEquals("http://localhost:49152/state", openIdServer.openIdReturnUrl)
        assertEquals("actual:${java.net.URI(url).host}", restored.signInWithToken(url, "session").principalId)
        assertEquals(
            "invalid_credentials",
            assertFailsWith<TandemApiException> {
                restored.signInWithToken(url, "expired")
            }.errorCode,
        )
        restored.revokeCurrentDevice()
        assertFalse(restored.isAuthenticated)
        assertEquals(
            "invalid-server-url",
            assertFailsWith<TandemApiException> {
                restored.readActualLoginMethods("http://budget.example")
            }.errorCode,
        )
    }

    @Test
    fun anEditStillCountsWhenItsUploadFailsAndGoesUpWithTheNextSync(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = client(server, TempBudgetFiles())
            client.signInWithPassword(url, "test", "Phone")
            val budget = client.budget("group")
            budget.sync()
            server.failUploads = true

            val wallet = client.createBudgetAccount("group", "Wallet", false, null, null)

            server.failUploads = false
            budget.sync()
            val other = client(server, TempBudgetFiles())
            other.signInWithPassword(url, "test", "Phone")
            val otherBudget = other.budget("group").also { it.sync() }
            val accounts =
                otherBudget.snapshot("2026-11-21").records.filter {
                    it.type == "account" &&
                        it.body["name"] == JsonPrimitive("Wallet")
                }
            assertEquals(listOf(wallet), accounts.map { it.id })
        }

    @Test
    fun aRuleBankSyncCantRunOnlyStopsTheAccountItMatches(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = client(server, TempBudgetFiles())
            client.signInWithPassword(url, "test", "Phone")
            val budget = client.budget("group")
            budget.sync()
            val checking =
                budget
                    .snapshot("2026-11-21")
                    .records
                    .first { it.type == "account" && it.body["name"] == JsonPrimitive("Checking") }
                    .id
            val savings = client.createBudgetAccount("group", "Savings", false, null, null)
            client.edit("group") {
                it.linkBankAccount(checking, "simpleFin", "SF-1", "org", "Credit Union")
                it.linkBankAccount(savings, "simpleFin", "SF-2", "org", "Credit Union")
                it.createRule(
                    Json
                        .parseToJsonElement(
                            """{"conditionsOp":"and","conditions":[{"field":"account","op":"is","value":"$checking"}],""" +
                                """"actions":[{"op":"set","field":"notes","value":"","options":{"template":"{{payee_name}}"}}]}""",
                        ).jsonObject,
                )
            }
            server.bankDownload =
                """{"status":"ok","data":{"transactions":{"all":[{"transactionId":"sf-1","booked":true,""" +
                """"date":"2026-11-19","payeeName":"Gym","transactionAmount":{"amount":"-45.50"}}]},"startingBalance":100000}}"""

            assertFails { client.runBudgetBankSync("group", null) }

            assertEquals(
                setOf("sf-1"),
                client.previewBudgetAccountStatementImport("group", savings, listOf("sf-1"), null).existingImportedIds,
            )
            assertEquals(
                emptySet(),
                client.previewBudgetAccountStatementImport("group", checking, listOf("sf-1"), null).existingImportedIds,
            )
        }

    @Test
    fun anUnreadableBankDownloadOnlyFailsItsOwnAccount(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = client(server, TempBudgetFiles())
            client.signInWithPassword(url, "test", "Phone")
            val budget = client.budget("group")
            budget.sync()
            val checking =
                budget
                    .snapshot("2026-11-21")
                    .records
                    .first { it.type == "account" && it.body["name"] == JsonPrimitive("Checking") }
                    .id
            val savings = client.createBudgetAccount("group", "Savings", false, null, null)
            client.edit("group") {
                it.linkBankAccount(checking, "simpleFin", "SF-1", "org", "Credit Union")
                it.linkBankAccount(savings, "goCardless", "GC-1", "gc-bank", "Big Bank")
            }
            server.bankDownload =
                """{"status":"ok","data":{"transactions":[{"transactionId":"sf-1","booked":true,"payeeName":"Gym","amount":"-45.50"}]}}"""
            server.bankRoutes["/gocardless/transactions"] =
                """{"status":"ok","data":{"transactions":{"all":[{"transactionId":"gc-1","booked":true,""" +
                """"date":"2026-11-19","payeeName":"Shop","transactionAmount":{"amount":"-12.00"}}]},"startingBalance":5000}}"""

            assertEquals("bank_sync_failed", assertFailsWith<TandemApiException> { client.runBudgetBankSync("group", null) }.errorCode)

            assertEquals(
                setOf("gc-1"),
                client.previewBudgetAccountStatementImport("group", savings, listOf("gc-1"), null).existingImportedIds,
            )
            val linked = client.budgetLinkedAccounts("group", null).associateBy { it.id }
            assertEquals("unreadable_transaction", linked.getValue(checking).failure)
            assertEquals(null, linked.getValue(savings).failure)

            server.bankRoutes["/gocardless/transactions"] =
                """{"status":"ok","data":{"transactions":[{"transactionId":"gc-2","booked":true,"date":"2026-11-20","amount":"-1.00"}]}}"""
            assertEquals("bank_sync_failed", assertFailsWith<TandemApiException> { client.runBudgetBankSync("group", null) }.errorCode)
            assertTrue(client.budgetLinkedAccounts("group", null).all { it.failure == "unreadable_transaction" })

            server.bankDownload =
                """{"status":"ok","data":{"transactions":[{"transactionId":"sf-1","booked":true,"date":"2026-11-19","payeeName":"Gym","amount":"-45.50"}]}}"""
            server.bankRoutes["/gocardless/transactions"] = """{"status":"ok","data":{"transactions":[]}}"""
            client.runBudgetBankSync("group", null)
            assertTrue(client.budgetLinkedAccounts("group", null).all { it.failure == null })
        }

    @Test
    fun downloadsAgainWhenTheFirstDownloadNeverFinished(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            files.install("group", ByteArray(0)).close()
            val client = client(server, files)
            client.signInWithPassword(url, "test", "Phone")
            val budget = client.budget("group")
            assertTrue(budget.snapshot("2026-11-21").records.isNotEmpty())
            budget.closeNow()
            files.open("group")!!.let { db ->
                assertEquals("file", ActualDirectBudget.storedFileId(db))
                db.close()
            }
        }

    @Test
    fun linksBanksThroughTheBrowser(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = client(server, TempBudgetFiles())
            client.signInWithPassword(url, "test", "Phone")
            server.bankRoutes["/gocardless/get-banks"] = """{"status":"ok","data":[{"id":"BANK_X","name":"Bank X"}]}"""
            val bank = client.bankInstitutions(GoCardless, "GB").single()
            assertEquals(BankInstitution("BANK_X", "Bank X", "GB"), bank)
            server.bankRoutes["/gocardless/create-web-token"] = """{"status":"ok","data":{"link":"https://bank/x","requisitionId":"req"}}"""
            assertEquals(BrowserLink("https://bank/x", "req"), client.startBankLink(GoCardless, bank))
            assertEquals("https://budget.example", server.lastOrigin)
            server.bankRoutes["/gocardless/get-accounts"] = """{"status":"ok","requisitionStatus":"CR"}"""
            assertEquals(BrowserLinkStatus.Pending, client.bankLinkStatus(GoCardless, "req"))

            server.bankRoutes["/gocardless/get-banks"] = """{"status":"ok","data":{"error_code":"GOCARDLESS_NOT_CONFIGURED"}}"""
            assertEquals(
                "bank_sync_failed",
                assertFailsWith<TandemApiException> { client.bankInstitutions(GoCardless, "GB") }.errorCode,
            )
            server.bankRoutes["/enablebanking/aspsps"] = """{"status":"ok","data":{"error":"bad"}}"""
            assertFailsWith<TandemApiException> { client.bankInstitutions(EnableBanking, "FI") }
            server.bankRoutes["/enablebanking/aspsps"] = """{"status":"ok","data":{"aspsps":[{"name":"Nordea","country":"FI"}]}}"""
            assertEquals("Nordea", client.bankInstitutions(EnableBanking, "FI").single().id)
            server.bankRoutes["/enablebanking/aspsps"] = """{"status":"ok"}"""
            assertTrue(client.bankInstitutions(EnableBanking, "FI").isEmpty())
            server.bankRoutes["/enablebanking/start-auth"] = """{"status":"ok","data":{"error_code":"INVALID_INPUT"}}"""
            assertFailsWith<TandemApiException> { client.startBankLink(EnableBanking, bank) }
            server.bankRoutes["/enablebanking/start-auth"] = """{"status":"ok","data":{"error":"nope"}}"""
            assertFailsWith<TandemApiException> { client.startBankLink(EnableBanking, bank) }
            server.bankRoutes["/enablebanking/start-auth"] = """{"status":"ok"}"""
            assertFailsWith<TandemApiException> { client.startBankLink(EnableBanking, bank) }
        }

    @Test
    fun reportsActualFailuresWithTandemCodes(): Unit =
        runBlocking {
            val client = client()

            suspend fun code(error: Exception) = assertFailsWith<TandemApiException> { client.call { throw error } }
            assertEquals("schedule_changed", code(ActualEditException("x", "schedule_changed")).errorCode)
            assertEquals("x", code(ActualEditException("x")).message)
            assertEquals("rule_unsupported", code(UnsupportedRuleException("x")).errorCode)
            assertEquals("out_of_sync", code(ActualSyncException("out-of-sync")).errorCode)
            assertEquals("invalid_sync_reply", code(ActualSyncException("invalid-sync-reply")).errorCode)
            assertEquals("invalid_sync_reply", code(ActualServerException("invalid-sync-reply")).errorCode)
            assertEquals("address_unreachable", code(kotlinx.io.IOException("x")).errorCode)
            assertEquals("unexpected_error", code(IllegalStateException("x")).errorCode)
            assertEquals(
                "invalid_request",
                code(
                    app.tandemforactual.data.actual
                        .InvalidTransactionRequestException("x"),
                ).errorCode,
            )
            assertEquals("sign_in_required", code(TandemApiException("sign_in_required")).errorCode)
            for ((reason, expected) in listOf(
                "invalid-password" to "invalid_credentials",
                "unauthorized" to "sign_in_expired",
                "token-expired" to "sign_in_expired",
                "file-not-found" to "budget_unavailable",
                "encrypted-budget" to "encrypted_budget",
                "file-has-reset" to "file_has_reset",
                "file-has-new-key" to "file_has_new_key",
                "network-failure" to "address_unreachable",
                "server-unavailable" to "server_unavailable",
                "rate-limited" to "rate_limited",
                "something-else" to "something_else",
            )) {
                assertEquals(expected, code(ActualServerException(reason)).errorCode)
            }
            assertEquals(
                "server_timeout",
                code(ActualServerException("network-failure", cause = HttpRequestTimeoutException("https://a", 1_000L))).errorCode,
            )
            assertFailsWith<CancellationException> { client.call { throw CancellationException("stop") } }
            assertTrue(TandemApiException("unknown").message!!.isNotBlank())
            assertEquals(JsonObject(emptyMap()), JsonObject(emptyMap()))
        }
}
