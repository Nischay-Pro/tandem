@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.banking

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.regions.global.bank.BankProvider
import app.tandemforactual.data.regions.global.bank.BankProviderAccount
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.accountTypeIcon
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_best_match
import app.tandemforactual.ui.generated.resources.bank_link_account_intro
import app.tandemforactual.ui.generated.resources.bank_link_account_title
import app.tandemforactual.ui.generated.resources.bank_new_off_budget
import app.tandemforactual.ui.generated.resources.bank_new_off_budget_detail
import app.tandemforactual.ui.generated.resources.bank_new_on_budget
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.bank_on_budget
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import org.jetbrains.compose.resources.stringResource

/** Picks the unlinked budget account a bank account should sync into. */
@Composable
internal fun LinkBankAccountDialog(
    target: Pair<BankProvider, BankProviderAccount>?,
    liveAccounts: List<LiveAccountSummary>,
    linked: List<LinkedAccount>,
    onDismiss: () -> Unit,
    onPick: (LiveAccountSummary) -> Unit,
    onCreate: (offBudget: Boolean) -> Unit,
) {
    val palette = tandemPalette
    TandemChoiceDialog(visible = target != null, onDismissRequest = onDismiss) {
        SheetCard(
            scrollBody = false,
            maxWidth = 480.dp,
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    stringResource(Res.string.bank_link_account_title, maskedName(target?.second?.name.orEmpty())),
                    onClose = onDismiss,
                )
            },
        ) {
            Text(
                stringResource(Res.string.bank_link_account_intro),
                color = palette.muted,
                fontSize = TandemTypography.compactBody,
            )
            val candidates =
                remember(target, liveAccounts, linked) {
                    val open = liveAccounts.filter { account -> !account.closed && linked.none { it.id == account.id } }
                    target?.let { rankLinkCandidates(it.second, open) }.orEmpty()
                }
            Column(Modifier.weight(1f, fill = false).heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                candidates.forEach { candidate ->
                    val account = candidate.account
                    val bestMatch = stringResource(Res.string.bank_best_match)
                    ListRow(
                        account.name,
                        listOfNotNull(
                            bestMatch.takeIf { isBestMatch(candidates, candidate) },
                            stringResource(if (account.offBudget) Res.string.bank_off_budget else Res.string.bank_on_budget),
                        ).joinToString(" · "),
                        leading = RowLeading.Account(account.name, fallback = accountTypeIcon(account.name, account.kind)),
                        options = ListRowOptions(readable = true),
                        onClick = { onPick(account) },
                    )
                }
            }
            DividerLine()
            NewLinkedAccountRows(target?.second?.name.orEmpty(), onCreate)
        }
    }
}

/** Creates the budget account for a bank or card account that doesn't have one yet; the first sync sets its balance. */
@Composable
private fun NewLinkedAccountRows(
    name: String,
    onCreate: (offBudget: Boolean) -> Unit,
) {
    ListRow(
        stringResource(Res.string.bank_new_on_budget),
        name.ifBlank { null }?.let { maskedName(it) },
        leading = RowLeading.Icon(Lucide.Plus),
        onClick = { onCreate(false) },
    )
    ListRow(
        stringResource(Res.string.bank_new_off_budget),
        stringResource(Res.string.bank_new_off_budget_detail),
        leading = RowLeading.Icon(Lucide.Plus),
        onClick = { onCreate(true) },
    )
}
