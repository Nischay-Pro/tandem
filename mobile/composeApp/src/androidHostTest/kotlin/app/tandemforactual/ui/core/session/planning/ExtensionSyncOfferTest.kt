package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.ServerVersions
import app.tandemforactual.ui.core.session.mergeServerVersions
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExtensionSyncOfferTest {
    private fun offers(
        foundOn: String? = SERVER,
        server: String? = SERVER,
        answered: Set<String> = emptySet(),
        backend: PlanningSyncBackend = PlanningSyncBackend.GATEWAY,
    ) = offersExtensionSync(foundOn, server, answered, backend)

    @Test
    fun offeredWhenFoundOnTheSignedInServerAndNotAnswered() {
        assertTrue(offers())
        assertTrue(offers(foundOn = " https://Budget.Example/ "))
    }

    @Test
    fun oneServerHoweverItIsTyped() {
        val key = extensionSyncServerKey("https://budget.example")
        for (typed in listOf("http://budget.example", "https://budget.example:443/", "http://BUDGET.example:80", "budget.example")) {
            assertEquals(key, extensionSyncServerKey(typed), typed)
        }
        assertEquals("budget.example:5006/actual", extensionSyncServerKey("https://budget.example:5006/actual/"))
        assertFalse(offers(answered = setOf(extensionSyncServerKey("http://budget.example:80/"))))
    }

    @Test
    fun notOfferedOnceAnsweredForThatServer() {
        assertFalse(offers(answered = setOf(extensionSyncServerKey("https://budget.example/"))))
        assertTrue(offers(answered = setOf(extensionSyncServerKey("https://other.example"))))
    }

    @Test
    fun notOfferedAfterChoosingAnotherWay() {
        for (backend in listOf(PlanningSyncBackend.OFF, PlanningSyncBackend.WEBDAV, PlanningSyncBackend.FOLDER)) {
            assertFalse(offers(backend = backend), backend.name)
        }
    }

    @Test
    fun notOfferedWhenTheCheckFailedOrFoundAnotherServer() {
        assertFalse(offers(foundOn = null))
        assertFalse(offers(foundOn = "https://other.example"))
        assertFalse(offers(server = null))
    }

    @Test
    fun someoneAlreadySyncingIsNeverAsked() {
        assertTrue(extensionSyncAlreadyWorks(offered = true, status = PlanningSyncStatus.SYNCED))
        assertFalse(extensionSyncAlreadyWorks(offered = false, status = PlanningSyncStatus.SYNCED))
        for (status in PlanningSyncStatus.entries - PlanningSyncStatus.SYNCED) {
            assertFalse(extensionSyncAlreadyWorks(offered = true, status = status), status.name)
        }
    }

    @Test
    fun theNoticeAsksForTheRecoveryKeyOnAnOpenWritableBudget() {
        val needsKey = PlanningSyncStatus.NEEDS_RECOVERY_KEY
        val gateway = PlanningSyncBackend.GATEWAY
        assertTrue(showsRecoveryKeyNotice(needsKey, gateway, budgetOpen = true, encrypted = false, readOnly = false, putOff = false))
        assertFalse(showsRecoveryKeyNotice(needsKey, gateway, budgetOpen = true, encrypted = false, readOnly = true, putOff = false))
        assertFalse(showsRecoveryKeyNotice(needsKey, gateway, budgetOpen = false, encrypted = false, readOnly = false, putOff = false))
        assertFalse(showsRecoveryKeyNotice(needsKey, gateway, budgetOpen = true, encrypted = true, readOnly = false, putOff = false))
        assertFalse(showsRecoveryKeyNotice(needsKey, gateway, budgetOpen = true, encrypted = false, readOnly = false, putOff = true))
        for (status in PlanningSyncStatus.entries - needsKey) {
            assertFalse(showsRecoveryKeyNotice(status, gateway, true, encrypted = false, readOnly = false, putOff = false), status.name)
        }
    }

    @Test
    fun theNoticeIgnoresTheFirstOfferAnswerButNotAnotherWayToSync() {
        val needsKey = PlanningSyncStatus.NEEDS_RECOVERY_KEY
        assertFalse(offers(answered = setOf(extensionSyncServerKey(SERVER))))
        assertTrue(showsRecoveryKeyNotice(needsKey, PlanningSyncBackend.GATEWAY, true, encrypted = false, readOnly = false, putOff = false))
        for (backend in PlanningSyncBackend.entries - PlanningSyncBackend.GATEWAY) {
            assertFalse(showsRecoveryKeyNotice(needsKey, backend, true, encrypted = false, readOnly = false, putOff = false), backend.name)
        }
    }

    @Test
    fun anEncryptedBudgetCountsOnceUnlocked() {
        assertTrue(extensionSyncBudgetOpen("budget-1", encrypted = false, unlocked = false))
        assertTrue(extensionSyncBudgetOpen("budget-1", encrypted = true, unlocked = true))
        assertFalse(extensionSyncBudgetOpen("budget-1", encrypted = true, unlocked = false))
        assertFalse(extensionSyncBudgetOpen("", encrypted = false, unlocked = true))
        assertFalse(extensionSyncBudgetOpen("demo-1", encrypted = false, unlocked = true))
    }

    @Test
    fun answersSurviveARestart() {
        val state = AppState()
        state.extensionSyncAnswered = setOf("a.example", "b.example")
        val restored = AppState()
        restored.restorePersistentSettings(state.persistentSettings())
        assertEquals(setOf("a.example", "b.example"), restored.extensionSyncAnswered)
        val fresh = AppState()
        fresh.restorePersistentSettings(AppState().persistentSettings())
        assertEquals(emptySet(), fresh.extensionSyncAnswered)
    }

    @Test
    fun aFailedCheckKeepsTheGateway() {
        val known = ServerVersions("26.1.0", "2026.12.4", "2026-12-01")
        assertEquals(known, mergeServerVersions(known, ServerVersions("26.1.0", null)))
        assertEquals(known, mergeServerVersions(known, ServerVersions(null, null)))
        assertEquals(ServerVersions("26.1.0", "2026.12.5", null), mergeServerVersions(known, ServerVersions(null, "2026.12.5")))
        assertEquals(ServerVersions(null, null), mergeServerVersions(null, ServerVersions(null, null)))
    }

    @Test
    fun aDefiniteNoForgetsTheGateway() {
        val known = ServerVersions("26.1.0", "2026.12.4", "2026-12-01")
        val absent = ServerVersions("26.1.0", null, gatewayAbsent = true)
        assertEquals(absent, mergeServerVersions(known, absent))
        assertEquals(absent, mergeServerVersions(known, ServerVersions(null, null, gatewayAbsent = true)))
    }

    private companion object {
        const val SERVER = "https://budget.example"
    }
}
