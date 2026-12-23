@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.automation.WalletCards
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.tap_to_pay
import app.tandemforactual.ui.generated.resources.tap_to_pay_account
import app.tandemforactual.ui.generated.resources.tap_to_pay_account_missing
import app.tandemforactual.ui.generated.resources.tap_to_pay_card_name
import app.tandemforactual.ui.generated.resources.tap_to_pay_detail
import app.tandemforactual.ui.generated.resources.tap_to_pay_link
import app.tandemforactual.ui.generated.resources.tap_to_pay_save
import app.tandemforactual.ui.generated.resources.tap_to_pay_setup
import app.tandemforactual.ui.generated.resources.tap_to_pay_step_action
import app.tandemforactual.ui.generated.resources.tap_to_pay_step_failure
import app.tandemforactual.ui.generated.resources.tap_to_pay_step_link
import app.tandemforactual.ui.generated.resources.tap_to_pay_step_open
import app.tandemforactual.ui.generated.resources.tap_to_pay_step_review
import app.tandemforactual.ui.generated.resources.tap_to_pay_step_wallet
import app.tandemforactual.ui.generated.resources.tap_to_pay_steps
import app.tandemforactual.ui.generated.resources.tap_to_pay_unlink
import app.tandemforactual.ui.generated.resources.tap_to_pay_unlink_message
import app.tandemforactual.ui.generated.resources.tap_to_pay_unlink_title
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CreditCard
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.stringResource

/** A card being linked: its name as Wallet shows it, and the one it replaces when it was already linked. */
private data class CardLink(
    val original: String?,
    val card: String,
    val accountId: String,
)

/** Wallet cards linked to accounts for the tap-to-pay automation, with how to set the automation up. */
@Composable
internal fun TapToPaySection(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val accounts = defaultAccountChoices(mobileSession.accountRecords)
    val all = WalletCards.decode(state.walletCardAccounts)
    val linked = all[state.selectedBudgetId].orEmpty()
    var editing by remember(state.selectedBudgetId) { mutableStateOf<CardLink?>(null) }
    var setupOpen by rememberSaveable { mutableStateOf(false) }
    val missing = stringResource(Res.string.tap_to_pay_account_missing)
    SectionCard(stringResource(Res.string.tap_to_pay), detail = stringResource(Res.string.tap_to_pay_detail)) {
        ListRow(stringResource(Res.string.tap_to_pay_setup), leading = RowLeading.Icon(Lucide.Info), onClick = { setupOpen = true })
        linked.toList().sortedBy { it.first.lowercase() }.forEach { (card, accountId) ->
            DividerLine()
            ListRow(
                card,
                trailing = accounts.firstOrNull { it.first == accountId }?.second ?: missing,
                leading = RowLeading.Icon(Lucide.CreditCard),
                onClick = { editing = CardLink(card, card, accountId) },
            )
        }
        SectionCardBody {
            TandemActionButton(
                stringResource(Res.string.tap_to_pay_link),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.Plus,
                enabled = accounts.isNotEmpty(),
            ) {
                editing = CardLink(null, "", accounts.first().first)
            }
        }
    }
    editing?.let { link ->
        CardLinkSheet(link, accounts, onClose = { editing = null }) { saved ->
            var next = link.original?.let { WalletCards.withCard(all, state.selectedBudgetId, it, null) } ?: all
            if (saved != null) next = WalletCards.withCard(next, state.selectedBudgetId, saved.card, saved.accountId)
            state.walletCardAccounts = WalletCards.encode(next)
            editing = null
        }
    }
    SettingsInfoSheet(setupOpen, stringResource(Res.string.tap_to_pay_setup), tapToPaySetup()) { setupOpen = false }
}

internal fun tapToPaySetup(): List<InfoGroup> =
    listOf(
        InfoGroup(
            Res.string.tap_to_pay_steps,
            listOf(
                Res.string.tap_to_pay_step_open,
                Res.string.tap_to_pay_step_wallet,
                Res.string.tap_to_pay_step_action,
                Res.string.tap_to_pay_step_link,
                Res.string.tap_to_pay_step_review,
                Res.string.tap_to_pay_step_failure,
            ),
            numbered = true,
        ),
    )

/** Edits one link; [onDone] gets the saved link, or null to unlink it. */
@Composable
private fun CardLinkSheet(
    initial: CardLink,
    accounts: List<Pair<String, String>>,
    onClose: () -> Unit,
    onDone: (CardLink?) -> Unit,
) {
    var card by remember(initial) { mutableStateOf(initial.card) }
    var accountId by remember(initial) { mutableStateOf(initial.accountId) }
    TandemTaskSheet(visible = true, onDismissRequest = onClose, onDismissed = {}) {
        SheetCard(
            maxWidth = 560.dp,
            header = { TandemModalHeader(title = stringResource(Res.string.tap_to_pay_link), onClose = onClose) },
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
                    if (initial.original != null) {
                        ConfirmedDestructiveButton(
                            stringResource(Res.string.tap_to_pay_unlink),
                            DestructiveConfirmation(
                                stringResource(Res.string.tap_to_pay_unlink_title),
                                stringResource(Res.string.tap_to_pay_unlink_message, initial.original),
                                stringResource(Res.string.tap_to_pay_unlink),
                                stringResource(Res.string.accounts_cancel),
                            ),
                            Modifier.weight(1f),
                            icon = Lucide.Trash2,
                        ) { onDone(null) }
                    }
                    TandemActionButton(
                        stringResource(Res.string.tap_to_pay_save),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.weight(1f),
                        icon = Lucide.Check,
                        enabled = card.isNotBlank() && accounts.any { it.first == accountId },
                    ) { onDone(CardLink(initial.original, card.trim(), accountId)) }
                }
            },
        ) {
            TextFieldCard(stringResource(Res.string.tap_to_pay_card_name), card, { card = it })
            ChoiceSettingRow(stringResource(Res.string.tap_to_pay_account), ConceptIcons.account, accounts, accountId) { accountId = it }
        }
    }
}
