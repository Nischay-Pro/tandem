package app.tandemforactual.ui.core.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ScheduleSeedTest {
    @Test
    fun splitTransactionsCannotSeedSingleCategorySchedules() {
        val state =
            AppState().apply {
                selectedTransactionRecordId = "transaction"
                selectedTransactionAccountId = "checking"
                selectedTransactionPayeeId = "gym"
                selectedTransactionPayeeName = "Gym"
                selectedTransactionAmountMinor = -4_550
                selectedTransactionDate = "2026-11-20"
            }

        assertNotNull(state.selectedTransactionScheduleSeed())
        assertNull(state.selectedTransactionScheduleSeed(isSplit = true))
        assertEquals("transaction", state.selectedTransactionScheduleSeed()?.transactionId)
    }
}
