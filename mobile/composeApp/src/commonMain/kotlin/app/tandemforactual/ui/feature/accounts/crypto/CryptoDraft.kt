package app.tandemforactual.ui.feature.accounts.crypto

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.CryptoCoin

/** What the crypto holding form holds; [coinId] is blank for a coin typed by hand. */
internal data class CryptoDraft(
    val coinId: String,
    val symbol: String,
    val name: String,
    val quantity: String,
    val value: String,
    val accountId: String,
) {
    val coin: CryptoCoin? get() = CryptoCoin(coinId, symbol, name, null).takeIf { name.isNotBlank() }

    fun withCoin(coin: CryptoCoin) = copy(coinId = coin.id, symbol = coin.symbol, name = coin.name)
}
