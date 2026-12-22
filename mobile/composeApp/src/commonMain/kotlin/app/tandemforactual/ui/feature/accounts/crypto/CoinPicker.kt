@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts.crypto

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.CryptoCoin
import app.tandemforactual.data.actual.containsText
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.ui.core.session.planning.CryptoMarket
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.SelectorSearchField
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowDivider
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.crypto_picker_failed
import app.tandemforactual.ui.generated.resources.crypto_picker_offline
import app.tandemforactual.ui.generated.resources.crypto_picker_search
import app.tandemforactual.ui.generated.resources.crypto_picker_search_all
import app.tandemforactual.ui.generated.resources.crypto_picker_search_hint
import app.tandemforactual.ui.generated.resources.crypto_picker_title
import app.tandemforactual.ui.generated.resources.crypto_picker_typed
import app.tandemforactual.ui.generated.resources.crypto_picker_typed_detail
import app.tandemforactual.ui.generated.resources.crypto_sheet_account
import app.tandemforactual.ui.generated.resources.crypto_sheet_no_account
import com.composables.icons.lucide.Bitcoin
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Search
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Coins matching [query] by symbol or name: an exact symbol first, then names starting with it, then by market value. */
internal fun coinChoices(
    coins: List<CryptoCoin>,
    found: List<CryptoCoin>,
    query: String,
): List<CryptoCoin> {
    val text = normalisedText(query.trim())
    if (text.isEmpty()) return coins
    return (coins + found)
        .distinctBy { it.id }
        .filter { it.symbol.containsText(text) || it.name.containsText(text) }
        .sortedWith(
            compareBy(
                { normalisedText(it.symbol) != text },
                { listOf(it.name, it.symbol).none { word -> normalisedText(word).startsWith(text) } },
                { it.rank ?: Int.MAX_VALUE },
            ),
        )
}

/**
 * Picks a coin from CoinLore's most valued coins, kept on the device, drawing only the rows on screen. While crypto
 * prices are on, the list is refreshed when a week old and a search can reach every coin; a name can always be typed.
 */
@Composable
internal fun CoinPicker(
    visible: Boolean,
    state: AppState,
    market: CryptoMarket,
    onDismiss: () -> Unit,
    onPick: (CryptoCoin) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var coins by remember { mutableStateOf<List<CryptoCoin>>(emptyList()) }
    var found by remember { mutableStateOf<List<CryptoCoin>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    val online = state.cryptoPricesEnabled
    val scope = rememberCoroutineScope()
    val pick = { coin: CryptoCoin ->
        query = ""
        found = emptyList()
        onPick(coin)
    }
    LaunchedEffect(visible, online) {
        if (!visible) return@LaunchedEffect
        coins = withContext(Dispatchers.Default) { market.catalog.saved() }
        if (online) failed = !refreshCoins(market) { coins = it }
    }
    val search = {
        searching = true
        scope.launch {
            val result = searchCoins(market, query.trim())
            failed = result == null
            found = result ?: found
            searching = false
        }
        Unit
    }
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        val shown = remember(coins, found, query) { coinChoices(coins, found, query) }
        SheetCard(
            scrollBody = false,
            modifier = Modifier.heightIn(max = 640.dp),
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    stringResource(Res.string.crypto_picker_title),
                    onClose = onDismiss,
                    titleSize = TandemTypography.cardTitle,
                    leadingIcon = Lucide.Bitcoin,
                )
            },
        ) {
            SelectorSearchField(
                stringResource(Res.string.crypto_picker_search),
                stringResource(Res.string.crypto_picker_search_hint),
                query,
                { query = it },
            ) { shown.singleOrNull()?.let(pick) }
            when {
                failed -> BodyText(stringResource(Res.string.crypto_picker_failed))
                !online && coins.isEmpty() -> BodyText(stringResource(Res.string.crypto_picker_offline))
            }
            CoinList(shown, query.trim(), online, Modifier.weight(1f, fill = false), search.takeUnless { searching }, pick)
        }
    }
}

/** The matching coins, after a row to search every coin while [online] and one to use the typed name. */
@Composable
private fun CoinList(
    shown: List<CryptoCoin>,
    typed: String,
    online: Boolean,
    modifier: Modifier,
    onSearch: (() -> Unit)?,
    onPick: (CryptoCoin) -> Unit,
) {
    LazyColumn(modifier) {
        if (online && typed.length >= MIN_SEARCH) {
            item(key = "search", contentType = "action") {
                ListRow(
                    stringResource(Res.string.crypto_picker_search_all, typed),
                    leading = RowLeading.Icon(Lucide.Search),
                    options = ListRowOptions(dense = true, showChevron = false, muted = onSearch == null),
                    onClick = onSearch,
                )
                ListRowDivider()
            }
        }
        if (typed.isNotEmpty()) {
            item(key = "typed", contentType = "action") {
                ListRow(
                    stringResource(Res.string.crypto_picker_typed, typed),
                    stringResource(Res.string.crypto_picker_typed_detail),
                    leading = RowLeading.Icon(Lucide.Pencil),
                    options = ListRowOptions(dense = true, showChevron = false),
                    onClick = { onPick(CryptoCoin("", typed, typed, null)) },
                )
                ListRowDivider()
            }
        }
        items(shown, key = { "coin-${it.id}" }, contentType = { "coin" }) { coin ->
            Column(tandemListItemModifier(tandemReduceMotion)) {
                ListRow(
                    coin.name,
                    coin.symbol,
                    leading = RowLeading.Letter(coin.symbol.take(1)),
                    options = ListRowOptions(dense = true, showChevron = false),
                    onClick = { onPick(coin) },
                )
                ListRowDivider()
            }
        }
    }
}

/** Every coin CoinLore finds for [text], or null when it couldn't be reached. */
private suspend fun searchCoins(
    market: CryptoMarket,
    text: String,
): List<CryptoCoin>? {
    val source = market.open()
    return try {
        source.search(text)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    } finally {
        (source as? AutoCloseable)?.close()
    }
}

/** Fetches the coin list again when it is a week old; false when CoinLore couldn't be reached. */
private suspend fun refreshCoins(
    market: CryptoMarket,
    onCoins: (List<CryptoCoin>) -> Unit,
): Boolean {
    val source = market.open()
    return try {
        onCoins(withContext(Dispatchers.Default) { market.catalog.fresh(source) })
        true
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        false
    } finally {
        (source as? AutoCloseable)?.close()
    }
}

/** Picks the account whose balance follows these coins, or none. */
@Composable
internal fun LinkedAccountDialog(
    visible: Boolean,
    accounts: List<LiveAccountSummary>,
    selectedId: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SheetCard(
            scrollBody = false,
            spacing = TandemSpacing.small,
            header = { TandemModalHeader(stringResource(Res.string.crypto_sheet_account), onClose = onDismiss, leadingIcon = Lucide.Link) },
        ) {
            Column(Modifier.weight(1f, fill = false).heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                ListRow(
                    stringResource(Res.string.crypto_sheet_no_account),
                    leading = RowLeading.None,
                    options = ListRowOptions(dense = true, showChevron = false, selected = selectedId.isBlank()),
                    onClick = { onPick("") },
                )
                accounts.forEach { account ->
                    DividerLine()
                    ListRow(
                        account.name,
                        leading = RowLeading.None,
                        options = ListRowOptions(dense = true, showChevron = false, selected = account.id == selectedId),
                        onClick = { onPick(account.id) },
                    )
                }
            }
        }
    }
}

private const val MIN_SEARCH = 2
