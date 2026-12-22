package app.tandemforactual.ui.feature.accounts.crypto

import app.tandemforactual.api.client.CryptoCoin
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.ui.feature.accounts.HoldingProblem
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.crypto_sheet_coin_problem
import app.tandemforactual.ui.generated.resources.crypto_sheet_quantity_problem
import app.tandemforactual.ui.generated.resources.crypto_sheet_value_problem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CryptoHoldingFormTest {
    private val bitcoin = CryptoCoin("90", "BTC", "Bitcoin", 1)
    private val priced = CryptoHolding("c-1", "90", "BTC", "Bitcoin", "1", "wallet", null, "40000", 5L)

    private fun draft(
        coin: CryptoCoin? = bitcoin,
        quantity: String = "0,25",
        value: String = "",
        accountId: String = "",
    ) = CryptoDraft(coin?.id.orEmpty(), coin?.symbol.orEmpty(), coin?.name.orEmpty(), quantity, value, accountId)

    @Test
    fun theFormGivesAHoldingAndKeepsThePriceWhileTheCoinStays() {
        val added = cryptoHoldingFrom(null, draft(value = "100", accountId = "wallet"), null).getOrThrow()
        assertEquals(CryptoHolding(added.id, "90", "BTC", "Bitcoin", "0.25", "wallet", 10_000, null, null), added)
        val edited = cryptoHoldingFrom(priced, draft(), null).getOrThrow()
        assertEquals(priced.copy(quantity = "0.25", accountId = null), edited)
        val switched = cryptoHoldingFrom(priced, draft(CryptoCoin("80", "ETH", "Ethereum", 2)), null).getOrThrow()
        assertNull(switched.priceUsd)
        assertNull(switched.pricedAtEpochMillis)
        val typed = cryptoHoldingFrom(null, draft().withCoin(CryptoCoin("", "My token", "My token", null)), null).getOrThrow()
        assertEquals("", typed.coinId)
    }

    @Test
    fun theFormSaysWhatToFix() {
        fun problem(draft: CryptoDraft) = (cryptoHoldingFrom(null, draft, null).exceptionOrNull() as HoldingProblem).text
        assertEquals(Res.string.crypto_sheet_coin_problem, problem(draft(coin = null)))
        assertEquals(Res.string.crypto_sheet_quantity_problem, problem(draft(quantity = "0")))
        assertEquals(Res.string.crypto_sheet_value_problem, problem(draft(value = "lots")))
        assertEquals(Res.string.crypto_sheet_value_problem, problem(draft(value = "-5")))
    }

    @Test
    fun aSaveKeepsAPriceFetchedWhileTheSheetWasOpen() {
        val opened = priced.copy(priceUsd = "39000", pricedAtEpochMillis = 1L)
        assertEquals(priced.copy(quantity = "2"), withLatestPrice(opened.copy(quantity = "2"), listOf(priced)))
        val newCoin = opened.copy(coinId = "80")
        assertEquals(newCoin, withLatestPrice(newCoin, listOf(priced)))
    }

    @Test
    fun matchesPutAnExactSymbolFirstThenNamesThatStartWithItThenRank() {
        val coins =
            listOf(
                bitcoin,
                CryptoCoin("2", "WBTC", "Wrapped Bitcoin", 15),
                CryptoCoin("3", "BTCB", "Bitcoin BEP2", 40),
                CryptoCoin("4", "XYZ", "Not it", 3),
            )
        assertEquals(coins, coinChoices(coins, emptyList(), " "))
        assertEquals(listOf("6"), coinChoices(listOf(CryptoCoin("6", "MOC", "Móneda", 9)), emptyList(), "moneda").map { it.id })
        assertEquals(listOf("90", "3", "2"), coinChoices(coins, emptyList(), "btc").map { it.id })
        val found = listOf(CryptoCoin("5", "BTCX", "Bitcoin X", null), bitcoin)
        assertEquals(listOf("90", "3", "5", "2"), coinChoices(coins, found, "btc").map { it.id })
    }
}
