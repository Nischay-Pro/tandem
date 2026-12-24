@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CardNetwork
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.ui.accountKindIcon
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.LocalRowLogos
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.ChoicePickerContent
import app.tandemforactual.ui.design.sheets.ChoicePickerSheet
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_kind_bank
import app.tandemforactual.ui.generated.resources.account_kind_cash
import app.tandemforactual.ui.generated.resources.account_kind_credit_card
import app.tandemforactual.ui.generated.resources.account_kind_crypto
import app.tandemforactual.ui.generated.resources.account_kind_hint_choose
import app.tandemforactual.ui.generated.resources.account_kind_hint_suggested
import app.tandemforactual.ui.generated.resources.account_kind_investment
import app.tandemforactual.ui.generated.resources.account_kind_loan
import app.tandemforactual.ui.generated.resources.account_kind_mortgage
import app.tandemforactual.ui.generated.resources.account_kind_other
import app.tandemforactual.ui.generated.resources.account_kind_retirement
import app.tandemforactual.ui.generated.resources.account_kind_savings
import app.tandemforactual.ui.generated.resources.account_kind_type
import app.tandemforactual.ui.generated.resources.card_network_label
import app.tandemforactual.ui.generated.resources.card_network_none
import app.tandemforactual.ui.generated.resources.choice_sheet_filter
import app.tandemforactual.ui.generated.resources.choice_sheet_search
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CreditCard
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** Row with a picker of account kinds; a kind Tandem guessed is marked as a suggestion until the person picks one. */
@Composable
internal fun AccountKindPicker(
    kind: AccountKind,
    suggested: Boolean,
    enabled: Boolean = true,
    onKindChange: (AccountKind) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ListRow(
        stringResource(Res.string.account_kind_type),
        subtitle =
            accountKindPickerHint(
                kind,
                suggested,
                stringResource(Res.string.account_kind_hint_choose),
                stringResource(Res.string.account_kind_hint_suggested),
            ),
        leading = RowLeading.Icon(accountKindIcon(kind)),
        onClick = { expanded = true }.takeIf { enabled },
        trailingContent = { PickerValue(accountKindPickerLabel(kind), opens = enabled) },
    )
    val options = AccountKind.entries.map { SelectorItem(it.name, accountKindPickerLabel(it)) }
    ChoicePickerSheet(
        expanded,
        ChoicePickerContent(
            stringResource(Res.string.account_kind_type),
            stringResource(Res.string.choice_sheet_search),
            stringResource(Res.string.choice_sheet_filter),
            options,
            search = ActualPickerSearch.NAMES,
        ),
        kind.name,
        {
            onKindChange(AccountKind.valueOf(it.id))
            expanded = false
        },
        { expanded = false },
    )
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
            AccountKind.RETIREMENT -> Res.string.account_kind_retirement
            AccountKind.CRYPTO -> Res.string.account_kind_crypto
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
            leading = RowLeading.Merchant(mark, Lucide.CreditCard),
            onClick = { expanded = true }.takeIf { enabled },
            trailingContent = { PickerValue(network?.label ?: noneLabel, opens = enabled) },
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

/** A picker row's current choice, with a chevron when tapping the row opens the list of choices. */
@Composable
internal fun PickerValue(
    value: String,
    opens: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            value,
            color = tandemPalette.muted,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
        )
        if (opens) {
            Icon(
                Lucide.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(TandemIconSize.medium),
                tint = tandemPalette.muted,
            )
        }
    }
}
