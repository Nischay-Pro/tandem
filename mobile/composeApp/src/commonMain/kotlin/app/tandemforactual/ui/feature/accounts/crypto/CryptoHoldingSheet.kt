@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts.crypto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.api.client.CryptoCoin
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.ui.core.UNITS_FRACTION_DIGITS
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.session.planning.CryptoMarket
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.forBudget
import app.tandemforactual.ui.core.state.readSaved
import app.tandemforactual.ui.core.ui.ChangedElsewhereNotice
import app.tandemforactual.ui.core.ui.DropWhenSourceChanged
import app.tandemforactual.ui.core.ui.SheetRestore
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
import app.tandemforactual.ui.design.sheets.rememberFormDiscardGuard
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.budgetMoneySpec
import app.tandemforactual.ui.design.templates.decimalSpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.accounts.HoldingProblem
import app.tandemforactual.ui.feature.accounts.plainUnits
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

internal val CryptoDraftSaver =
    Saver<CryptoDraft, Any>(
        save = { listOf(it.coinId, it.symbol, it.name, it.quantity, it.value, it.accountId) },
        restore = { saved -> readSaved(saved) { CryptoDraft(string(), string(), string(), string(), string(), string()) } },
    )

private fun cryptoDraft(holding: CryptoHolding?) =
    CryptoDraft(
        holding?.coinId.orEmpty(),
        holding?.symbol.orEmpty(),
        holding?.name.orEmpty(),
        holding?.quantity.orEmpty(),
        holding?.manualValueMinor?.hundredthsText().orEmpty(),
        holding?.accountId.orEmpty(),
    )

/** The holding the form describes, keeping [existing]'s id and, while the coin stays the same, its last price. */
internal fun cryptoHoldingFrom(
    existing: CryptoHolding?,
    draft: CryptoDraft,
): Result<CryptoHolding> {
    val coin = draft.coin
    val quantity = plainUnits(draft.quantity)
    val value = draft.value.takeIf { it.isNotBlank() }?.let { it.toHundredths() ?: -1L }
    val problem = cryptoDraftProblem(coin, quantity, value)
    if (problem != null || coin == null || quantity == null) {
        return Result.failure(HoldingProblem(problem ?: Res.string.crypto_sheet_coin_problem))
    }
    return Result.success(cryptoHolding(existing, draft, coin, quantity, value))
}

private fun cryptoDraftProblem(
    coin: CryptoCoin?,
    quantity: String?,
    value: Long?,
): StringResource? =
    when {
        coin == null -> Res.string.crypto_sheet_coin_problem
        quantity == null -> Res.string.crypto_sheet_quantity_problem
        value != null && value < 0 -> Res.string.crypto_sheet_value_problem
        else -> null
    }

private fun cryptoHolding(
    existing: CryptoHolding?,
    draft: CryptoDraft,
    coin: CryptoCoin,
    quantity: String,
    value: Long?,
): CryptoHolding {
    val sameCoin = existing != null && existing.coinId == coin.id && coin.id.isNotBlank()
    return CryptoHolding(
        id = existing?.id ?: Uuid.random().toString(),
        coinId = coin.id,
        symbol = coin.symbol.trim(),
        name = coin.name.trim(),
        quantity = quantity,
        accountId = draft.accountId.takeIf { it.isNotBlank() },
        manualValueMinor = value,
        priceUsd = existing?.priceUsd?.takeIf { sameCoin },
        pricedAtEpochMillis = existing?.pricedAtEpochMillis?.takeIf { sameCoin },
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
    restore: SheetRestore,
    onDismiss: () -> Unit,
    onSave: suspend (CryptoHolding?) -> Boolean,
) {
    val fresh = cryptoDraft(holding)
    val draftSaver = CryptoDraftSaver.forBudget(restore.budgetId)
    var draft by rememberSaveable(restore.count, stateSaver = draftSaver) { mutableStateOf(fresh) }
    val started = rememberSaveable(restore.count) { "$draft" }
    DropWhenSourceChanged(visible, restore, started, "$fresh")
    var error by remember(holding?.id, visible) { mutableStateOf<StringResource?>(null) }
    var picking by remember(visible) { mutableStateOf(false) }
    var linking by remember(visible) { mutableStateOf(false) }
    val submit = rememberSubmitOnce()
    val save: (CryptoHolding?) -> Unit = { saved ->
        submit.attempt { if (!onSave(saved)) error = Res.string.holding_sheet_change_failed }
    }
    val close = rememberFormDiscardGuard(restore.count, listOf(draft), saved = true, onDismiss)
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
            SheetCard(
                header = { TandemModalHeader(holding?.name ?: stringResource(Res.string.crypto_sheet_new), onClose = close) },
                actions = {
                    NumberKeypadSlot()
                    CryptoSheetActions(holding != null, submit.running, restore.recordsRead, onRemove = { save(null) }) {
                        if (!keypad.commit()) return@CryptoSheetActions
                        val result = cryptoHoldingFrom(holding, draft)
                        error = (result.exceptionOrNull() as? HoldingProblem)?.text
                        result.getOrNull()?.let(save)
                    }
                },
            ) {
                ChangedElsewhereNotice(restore)
                val coin = draft.coin
                ListRow(
                    coin?.name ?: stringResource(Res.string.crypto_sheet_choose_coin),
                    coin?.symbol ?: stringResource(Res.string.crypto_sheet_coin),
                    leading = RowLeading.Icon(Lucide.Bitcoin),
                    onClick = { picking = true },
                )
                CryptoFields(draft, state) { draft = it }
                LinkedAccountRow(draft.accountId, accounts) { linking = true }
                error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
            }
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
private fun LinkedAccountRow(
    accountId: String,
    accounts: List<LiveAccountSummary>,
    onClick: () -> Unit,
) {
    if (accounts.isEmpty() && accountId.isBlank()) return
    ListRow(
        stringResource(Res.string.crypto_sheet_account),
        accounts.firstOrNull { it.id == accountId }?.name ?: stringResource(Res.string.crypto_sheet_no_account),
        leading = RowLeading.Icon(Lucide.Link),
        onClick = onClick,
    )
}

@Composable
private fun CryptoFields(
    draft: CryptoDraft,
    state: AppState,
    onChange: (CryptoDraft) -> Unit,
) {
    FormNumberField(
        "crypto.quantity",
        stringResource(Res.string.crypto_sheet_quantity),
        decimalSpec(UNITS_FRACTION_DIGITS),
        draft.quantity.ifEmpty { null },
        { onChange(draft.copy(quantity = it.orEmpty())) },
    )
    FormNumberField(
        "crypto.value",
        stringResource(Res.string.crypto_sheet_value, state.budgetCurrencyCode),
        budgetMoneySpec(state.budgetDisplaySettings),
        draft.value.ifEmpty { null },
        { onChange(draft.copy(value = it.orEmpty())) },
    )
}

@Composable
private fun CryptoSheetActions(
    removable: Boolean,
    saving: Boolean,
    loaded: Boolean,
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
            enabled = loaded,
            loading = saving,
            onClick = onSave,
        )
    }
}
