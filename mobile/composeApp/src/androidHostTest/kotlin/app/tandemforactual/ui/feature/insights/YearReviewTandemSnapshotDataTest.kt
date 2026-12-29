package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.planning.CryptoValue
import app.tandemforactual.data.planning.CryptoValueSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YearReviewTandemSnapshotDataTest {
    @Test
    fun cryptoTotalRequiresEveryHoldingToBeValuedInBudgetCurrency() {
        val values = listOf(cryptoValue("one", 12_000, "CAD"), cryptoValue("two", 8_000, "CAD"))

        assertEquals(20_000, completeCryptoHoldingsTotal(values, "CAD"))
        assertNull(completeCryptoHoldingsTotal(values + cryptoValue("unconverted", 4_000, "USD"), "CAD"))
        assertNull(completeCryptoHoldingsTotal(values + cryptoValue("unpriced", null, null), "CAD"))
    }

    private fun cryptoValue(
        id: String,
        amountMinor: Long?,
        currency: String?,
    ) = CryptoValue(
        holding = CryptoHolding(id, "", "", id, "1", null, null, null, null),
        valueMinor = amountMinor,
        currency = currency,
        source = CryptoValueSource.MANUAL,
    )
}
