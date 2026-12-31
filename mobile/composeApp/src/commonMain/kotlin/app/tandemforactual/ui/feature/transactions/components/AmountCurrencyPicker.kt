@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.CurrencyChoices
import app.tandemforactual.data.planning.CurrencyInfo
import app.tandemforactual.data.planning.currencyChoices
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.platformCountryName
import app.tandemforactual.ui.core.format.platformCurrencyName
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.SelectorSearchField
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowDivider
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.ListSectionHeader
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SearchSheetCard
import app.tandemforactual.ui.design.sheets.SearchSheetFrame
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.resetCalculator
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_fx_account_currency
import app.tandemforactual.ui.generated.resources.transactions_fx_all_currencies
import app.tandemforactual.ui.generated.resources.transactions_fx_choose_currency
import app.tandemforactual.ui.generated.resources.transactions_fx_currency_choice
import app.tandemforactual.ui.generated.resources.transactions_fx_currency_row
import app.tandemforactual.ui.generated.resources.transactions_fx_recent
import app.tandemforactual.ui.generated.resources.transactions_fx_search
import app.tandemforactual.ui.generated.resources.transactions_fx_search_hint
import app.tandemforactual.ui.generated.resources.transactions_no_matches
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** A currency's names on this device: the currency's own and those of the countries that use it. */
private class CurrencyNames(
    val currency: String?,
    val countries: List<String>,
)

/**
 * Picks the amount's currency: a search by code, name or country over the account's currency, recently used ones, then
 * every other currency by code, drawing only the rows on screen.
 */
@Composable
internal fun AmountCurrencyPicker(
    state: AppState,
    form: ForeignAmountForm,
) {
    val entry = form.entry
    var query by remember { mutableStateOf("") }
    val dismiss = {
        query = ""
        entry.pickerOpen = false
    }
    TandemChoiceDialog(visible = entry.pickerOpen, onDismissRequest = dismiss) {
        val account = form.account.code.takeIf { form.account.named }
        val current = form.shownCurrency
        val names = remember { mutableMapOf<String, CurrencyNames>() }
        val namesOf = { info: CurrencyInfo -> names.getOrPut(info.code) { deviceNames(info) } }
        val recent = form.recentCurrencies
        val choices =
            remember(account, recent, query) {
                val all =
                    currencyChoices(account.orEmpty(), recent, query) { info ->
                        namesOf(info).let { listOfNotNull(it.currency) + it.countries }
                    }
                if (account == null) all.copy(account = null) else all
            }
        val pick = { info: CurrencyInfo ->
            query = ""
            form.onCurrencyUsed(info.code)
            entry.choose(info.code, state, form.account)
            form.amountEntry.resetCalculator()
        }
        SearchSheetCard(
            stringResource(Res.string.transactions_fx_choose_currency),
            dismiss,
            field = {
                SelectorSearchField(
                    stringResource(Res.string.transactions_fx_search),
                    stringResource(Res.string.transactions_fx_search_hint),
                    query,
                    { query = it },
                ) {
                    choices.all().singleOrNull()?.let(pick)
                }
            },
            frame = SearchSheetFrame(Modifier.heightIn(max = 640.dp)),
        ) { typing ->
            CurrencyChoiceList(choices, namesOf, current, typing, pick)
        }
    }
}

@Composable
private fun ColumnScope.CurrencyChoiceList(
    choices: CurrencyChoices,
    namesOf: (CurrencyInfo) -> CurrencyNames,
    current: String?,
    typing: Boolean,
    pick: (CurrencyInfo) -> Unit,
) {
    if (choices.all().isEmpty()) {
        EmptyState(stringResource(Res.string.transactions_no_matches), modifier = Modifier.padding(TandemSpacing.large))
    } else {
        val headers =
            listOf(
                stringResource(Res.string.transactions_fx_account_currency),
                stringResource(Res.string.transactions_fx_recent),
                stringResource(Res.string.transactions_fx_all_currencies),
            )
        LazyColumn(Modifier.weight(1f, fill = false)) {
            val sections = listOf(listOfNotNull(choices.account), choices.recent, choices.others)
            // While typing in a low window nothing stands between the search field and the first currency.
            val bare = if (typing) sections.indexOfFirst { it.isNotEmpty() } else -1
            sections.forEachIndexed { index, section ->
                currencySection(index, headers[index].takeUnless { index == bare }, section) { info ->
                    CurrencyChoiceRow(info, namesOf(info), selected = info.code == current) { pick(info) }
                }
            }
        }
    }
}

private fun CurrencyChoices.all(): List<CurrencyInfo> = listOfNotNull(account) + recent + others

private fun deviceNames(info: CurrencyInfo): CurrencyNames =
    CurrencyNames(platformCurrencyName(info.code), info.countryCodes.map { platformCountryName(it) ?: it })

private fun LazyListScope.currencySection(
    index: Int,
    title: String?,
    currencies: List<CurrencyInfo>,
    row: @Composable (CurrencyInfo) -> Unit,
) {
    if (currencies.isEmpty()) return
    if (title != null) {
        item(key = "currency-header-$index", contentType = "currency-header") {
            Column(tandemListItemModifier(tandemReduceMotion)) { ListSectionHeader(title) }
        }
    }
    items(currencies, key = { "currency-$index-${it.code}" }, contentType = { "currency" }) { info ->
        Column(tandemListItemModifier(tandemReduceMotion)) {
            row(info)
            ListRowDivider()
        }
    }
}

@Composable
private fun CurrencyChoiceRow(
    info: CurrencyInfo,
    names: CurrencyNames,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val title = stringResource(Res.string.transactions_fx_currency_row, info.code, names.currency ?: info.name)
    val countries = names.countries.joinToString(", ")
    val description = if (countries.isEmpty()) title else stringResource(Res.string.transactions_fx_currency_choice, title, countries)
    ListRow(
        title,
        subtitle = info.symbol.ifEmpty { null },
        leading = RowLeading.Flag(info.flagCode, Lucide.Coins),
        options = ListRowOptions(dense = true, showChevron = false, selected = selected),
        modifier = Modifier.semantics { contentDescription = description },
        onClick = onClick,
    )
}
