package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.ServerVersions
import app.tandemforactual.ui.core.session.mergeServerVersions
import app.tandemforactual.ui.core.state.AppState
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
    fun theNoticeNeedsAnOpenWritableBudget() {
        assertTrue(showsExtensionSyncNotice(offered = true, budgetOpen = true, readOnly = false))
        assertFalse(showsExtensionSyncNotice(offered = true, budgetOpen = true, readOnly = true))
        assertFalse(showsExtensionSyncNotice(offered = true, budgetOpen = false, readOnly = false))
        assertFalse(showsExtensionSyncNotice(offered = false, budgetOpen = true, readOnly = false))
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
        state.extensionSyncAnswered = setOf("https://a.example", "https://b.example")
        val restored = AppState()
        restored.restorePersistentSettings(state.persistentSettings())
        assertEquals(setOf("https://a.example", "https://b.example"), restored.extensionSyncAnswered)
        val fresh = AppState()
        fresh.restorePersistentSettings(AppState().persistentSettings())
        assertEquals(emptySet(), fresh.extensionSyncAnswered)
    }

    @Test
    fun aGatewayThatStopsAnsweringIsForgotten() {
        val known = ServerVersions("26.1.0", "2026.12.4", "2026-12-01")
        assertEquals(ServerVersions("26.1.0", null, null), mergeServerVersions(known, ServerVersions("26.1.0", null)))
        assertEquals(known, mergeServerVersions(known, ServerVersions(null, null)))
        assertEquals(ServerVersions("26.1.0", "2026.12.5", null), mergeServerVersions(known, ServerVersions(null, "2026.12.5")))
        assertEquals(ServerVersions(null, null), mergeServerVersions(null, ServerVersions(null, null)))
    }

    private companion object {
        const val SERVER = "https://budget.example"
    }
}
