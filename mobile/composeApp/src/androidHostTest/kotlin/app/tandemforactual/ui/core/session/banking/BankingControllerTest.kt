package app.tandemforactual.ui.core.session.banking

import app.tandemforactual.api.client.TandemApiClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException

class BankingControllerTest {
    private val offlineClient = TandemApiClient(http = HttpClient(MockEngine { throw IOException("offline") }))

    private fun controller(saved: Boolean) = BankingController(offlineClient, { 0L }, { null }) { _, _, _, _ -> saved }

    @Test
    fun aSavedSyncScheduleIsReportedSavedWhenTheReloadAfterItFails() =
        runBlocking {
            assertTrue(controller(saved = true).setSyncInterval("budget-1", 60, null))
        }

    @Test
    fun aSyncScheduleActualRejectedIsReportedAsNotSaved() =
        runBlocking {
            val banking = controller(saved = false)

            assertFalse(banking.setSyncInterval("budget-1", 60, null))
            assertNull(banking.syncIntervalMinutesForBudget("budget-1"))
        }

    @Test
    fun theReviewSettingStaysHiddenUntilActualSavesOrLoadsIt() =
        runBlocking {
            val banking = controller(saved = false)

            assertFalse(banking.setReviewNewTransactions("budget-1", true, null))
            assertNull(banking.reviewsNewTransactionsForBudget("budget-1"))
        }
}
