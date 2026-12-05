@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Box
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CardNetwork
import app.tandemforactual.ui.core.ui.accountKindIcon
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.LocalRowLogos
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_kind_bank
import app.tandemforactual.ui.generated.resources.account_kind_cash
import app.tandemforactual.ui.generated.resources.account_kind_credit_card
import app.tandemforactual.ui.generated.resources.account_kind_hint_choose
import app.tandemforactual.ui.generated.resources.account_kind_hint_suggested
import app.tandemforactual.ui.generated.resources.account_kind_investment
import app.tandemforactual.ui.generated.resources.account_kind_loan
import app.tandemforactual.ui.generated.resources.account_kind_mortgage
import app.tandemforactual.ui.generated.resources.account_kind_other
import app.tandemforactual.ui.generated.resources.account_kind_savings
import app.tandemforactual.ui.generated.resources.account_kind_type
import app.tandemforactual.ui.generated.resources.card_network_label
import app.tandemforactual.ui.generated.resources.card_network_none
import com.composables.icons.lucide.CreditCard
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** Row with a menu of account kinds; a kind Tandem guessed is marked as a suggestion until the person picks one. */
@Composable
internal fun AccountKindPicker(
    kind: AccountKind,
    suggested: Boolean,
    enabled: Boolean = true,
    onKindChange: (AccountKind) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        ListRow(
            stringResource(Res.string.account_kind_type),
            subtitle =
                accountKindPickerHint(
                    kind,
                    suggested,
                    stringResource(Res.string.account_kind_hint_choose),
                    stringResource(Res.string.account_kind_hint_suggested),
                ),
            trailing = accountKindPickerLabel(kind),
            leading = RowLeading.Icon(accountKindIcon(kind)),
            onClick = { expanded = true }.takeIf { enabled },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AccountKind.entries.forEach { option ->
                DropdownMenuItem(onClick = {
                    onKindChange(option)
                    expanded = false
                }) {
                    Text(accountKindPickerLabel(option), color = tandemPalette.text, fontSize = TandemTypography.compactBody)
                }
            }
        }
    }
}

internal fun accountKindPickerHint(
    kind: AccountKind,
    suggested: Boolean,
    chooseWhatThisAccountIs: String,
    suggestedFromName: String,
): String? =
    when {
        !suggested -> null
        kind == AccountKind.OTHER -> chooseWhatThisAccountIs
        else -> suggestedFromName
    }

@Composable
private fun accountKindPickerLabel(kind: AccountKind): String =
    stringResource(
        when (kind) {
            AccountKind.BANK -> Res.string.account_kind_bank
            AccountKind.SAVINGS -> Res.string.account_kind_savings
            AccountKind.CREDIT_CARD -> Res.string.account_kind_credit_card
            AccountKind.CASH -> Res.string.account_kind_cash
            AccountKind.INVESTMENT -> Res.string.account_kind_investment
            AccountKind.LOAN -> Res.string.account_kind_loan
            AccountKind.MORTGAGE -> Res.string.account_kind_mortgage
            AccountKind.OTHER -> Res.string.account_kind_other
        },
    )

/** A credit card's network, picked by the person; Tandem never reads it from card numbers. */
@Composable
internal fun CardNetworkPicker(
    network: CardNetwork?,
    enabled: Boolean = true,
    onNetworkChange: (CardNetwork?) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val mark = network?.let { LocalRowLogos.current?.bySlug?.invoke(it.iconSlug) }
    val noneLabel = stringResource(Res.string.card_network_none)
    Box {
        ListRow(
            stringResource(Res.string.card_network_label),
            trailing = network?.label ?: noneLabel,
            leading = RowLeading.Merchant(mark, Lucide.CreditCard),
            onClick = { expanded = true }.takeIf { enabled },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (listOf<CardNetwork?>(null) + CardNetwork.entries).forEach { option ->
                DropdownMenuItem(onClick = {
                    onNetworkChange(option)
                    expanded = false
                }) {
                    Text(option?.label ?: noneLabel, color = tandemPalette.text, fontSize = TandemTypography.compactBody)
                }
            }
        }
    }
}
