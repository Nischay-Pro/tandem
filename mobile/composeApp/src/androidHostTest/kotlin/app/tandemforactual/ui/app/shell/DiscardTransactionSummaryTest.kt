package app.tandemforactual.ui.app.shell

import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DiscardTransactionSummaryTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aTransferNamesTheAccountItGoesToAndNotAPayee() {
        var summaries = emptyList<String>()
        composeTestRule.setContent {
            summaries =
                listOf(true, false).flatMap { transfer ->
                    listOf(
                        discardTransactionSummary("10.00", "Brokerage", transfer),
                        discardTransactionSummary(null, "Brokerage", transfer),
                        discardTransactionSummary("10.00", null, transfer),
                        discardTransactionSummary(null, null, transfer),
                    )
                }
        }
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(
                "10.00 to Brokerage",
                "the transfer to Brokerage",
                "10.00",
                "this transfer",
                "10.00 at Brokerage",
                "the transaction at Brokerage",
                "10.00",
                "this transaction",
            ),
            summaries,
        )
    }
}
