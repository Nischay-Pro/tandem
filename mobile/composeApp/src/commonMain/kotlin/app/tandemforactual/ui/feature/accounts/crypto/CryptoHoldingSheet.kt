@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts.crypto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.api.client.CryptoCoin
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.session.planning.CryptoMarket
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.amountOptions
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.accounts.HoldingProblem
import app.tandemforactual.ui.feature.accounts.parseUnits
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.crypto_sheet_account
import app.tandemforactual.ui.generated.resources.crypto_sheet_choose_coin
import app.tandemforactual.ui.generated.resources.crypto_sheet_coin
import app.tandemforactual.ui.generated.resources.crypto_sheet_coin_problem
import app.tandemforactual.ui.generated.resources.crypto_sheet_new
import app.tandemforactual.ui.generated.resources.crypto_sheet_no_account
import app.tandemforactual.ui.generated.resources.crypto_sheet_quantity
import app.tandemforactual.ui.generated.resources.crypto_sheet_quantity_problem
import app.tandemforactual.ui.generated.resources.crypto_sheet_value
import app.tandemforactual.ui.generated.resources.crypto_sheet_value_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_change_failed
import app.tandemforactual.ui.generated.resources.holding_sheet_remove
import app.tandemforactual.ui.generated.resources.holding_sheet_remove_confirm
import app.tandemforactual.ui.generated.resources.holding_sheet_remove_dismiss
import app.tandemforactual.ui.generated.resources.holding_sheet_remove_message
import app.tandemforactual.ui.generated.resources.holding_sheet_remove_title
import app.tandemforactual.ui.generated.resources.holding_sheet_save
import com.composables.icons.lucide.Bitcoin
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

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

private val CryptoDraftSaver =
    listSaver<CryptoDraft, String>(
        save = { listOf(it.coinId, it.symbol, it.name, it.quantity, it.value, it.accountId) },
        restore = { CryptoDraft(it[0], it[1], it[2], it[3], it[4], it[5]) },
    )

/** The holding the form describes, keeping [existing]'s id and, while the coin stays the same, its last price. */
internal fun cryptoHoldingFrom(
    existing: CryptoHolding?,
    draft: CryptoDraft,
    settings: BudgetDisplaySettings?,
): Result<CryptoHolding> {
    val coin = draft.coin
    val quantity = parseUnits(draft.quantity)
    val value = draft.value.takeIf { it.isNotBlank() }?.let { parseAmountMinorUnits(it, settings) ?: -1L }
    val problem =
        when {
            coin == null -> Res.string.crypto_sheet_coin_problem
            quantity == null -> Res.string.crypto_sheet_quantity_problem
            value != null && value < 0 -> Res.string.crypto_sheet_value_problem
            else -> null
        }
    if (problem != null || coin == null || quantity == null) {
        return Result.failure(HoldingProblem(problem ?: Res.string.crypto_sheet_coin_problem))
    }
    val sameCoin = existing != null && existing.coinId == coin.id && coin.id.isNotBlank()
    return Result.success(
        CryptoHolding(
            id = existing?.id ?: Uuid.random().toString(),
            coinId = coin.id,
            symbol = coin.symbol.trim(),
            name = coin.name.trim(),
            quantity = quantity,
            accountId = draft.accountId.takeIf { it.isNotBlank() },
            manualValueMinor = value,
            priceUsd = existing?.priceUsd?.takeIf { sameCoin },
            pricedAtEpochMillis = existing?.pricedAtEpochMillis?.takeIf { sameCoin },
        ),
    )
}

/** Adds or edits one crypto holding; saving null removes [holding]. */
@Composable
internal fun CryptoHoldingSheet(
    visible: Boolean,
    holding: CryptoHolding?,
    state: AppState,
    market: CryptoMarket,
    accounts: List<LiveAccountSummary>,
    onDismiss: () -> Unit,
    onSave: suspend (CryptoHolding?) -> Boolean,
) {
    val settings = state.budgetDisplaySettings
    var draft by rememberSaveable(holding?.id, visible, stateSaver = CryptoDraftSaver) {
        mutableStateOf(
            CryptoDraft(
                holding?.coinId.orEmpty(),
                holding?.symbol.orEmpty(),
                holding?.name.orEmpty(),
                holding?.quantity.orEmpty(),
                holding?.manualValueMinor?.let { formatAmount(it, settings) }.orEmpty(),
                holding?.accountId.orEmpty(),
            ),
        )
    }
    var error by remember(holding?.id, visible) { mutableStateOf<StringResource?>(null) }
    var picking by remember(visible) { mutableStateOf(false) }
    var linking by remember(visible) { mutableStateOf(false) }
    val submit = rememberSubmitOnce()
    val save: (CryptoHolding?) -> Unit = { saved ->
        submit.attempt { if (!onSave(saved)) error = Res.string.holding_sheet_change_failed }
    }
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(
            header = { TandemModalHeader(holding?.name ?: stringResource(Res.string.crypto_sheet_new), onClose = onDismiss) },
            actions = {
                CryptoSheetActions(removable = holding != null, submit.running, onRemove = { save(null) }) {
                    val result = cryptoHoldingFrom(holding, draft, state.budgetDisplaySettings)
                    error = (result.exceptionOrNull() as? HoldingProblem)?.text
                    result.getOrNull()?.let(save)
                }
            },
        ) {
            val coin = draft.coin
            ListRow(
                coin?.name ?: stringResource(Res.string.crypto_sheet_choose_coin),
                coin?.symbol ?: stringResource(Res.string.crypto_sheet_coin),
                leading = RowLeading.Icon(Lucide.Bitcoin),
                onClick = { picking = true },
            )
            CryptoFields(draft, state) { draft = it }
            if (accounts.isNotEmpty() || draft.accountId.isNotBlank()) {
                ListRow(
                    stringResource(Res.string.crypto_sheet_account),
                    accounts.firstOrNull { it.id == draft.accountId }?.name ?: stringResource(Res.string.crypto_sheet_no_account),
                    leading = RowLeading.Icon(Lucide.Link),
                    onClick = { linking = true },
                )
            }
            error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
        }
    }
    CoinPicker(picking, state, market, onDismiss = { picking = false }) {
        draft = draft.withCoin(it)
        picking = false
    }
    LinkedAccountDialog(linking, accounts, draft.accountId, onDismiss = { linking = false }) {
        draft = draft.copy(accountId = it)
        linking = false
    }
}

@Composable
private fun CryptoFields(
    draft: CryptoDraft,
    state: AppState,
    onChange: (CryptoDraft) -> Unit,
) {
    TextFieldCard(
        stringResource(Res.string.crypto_sheet_quantity),
        draft.quantity,
        { onChange(draft.copy(quantity = it)) },
        TextFieldOptions(placeholder = "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)),
    )
    TextFieldCard(
        stringResource(Res.string.crypto_sheet_value, state.budgetCurrencyCode),
        draft.value,
        { onChange(draft.copy(value = it)) },
        state.budgetDisplaySettings.amountOptions(),
    )
}

@Composable
private fun CryptoSheetActions(
    removable: Boolean,
    saving: Boolean,
    onRemove: () -> Unit,
    onSave: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        if (removable) {
            ConfirmedDestructiveButton(
                stringResource(Res.string.holding_sheet_remove),
                DestructiveConfirmation(
                    stringResource(Res.string.holding_sheet_remove_title),
                    stringResource(Res.string.holding_sheet_remove_message),
                    stringResource(Res.string.holding_sheet_remove_confirm),
                    stringResource(Res.string.holding_sheet_remove_dismiss),
                ),
                Modifier.weight(1f),
                enabled = !saving,
                onConfirm = onRemove,
            )
        }
        TandemActionButton(
            stringResource(Res.string.holding_sheet_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            loading = saving,
            onClick = onSave,
        )
    }
}
