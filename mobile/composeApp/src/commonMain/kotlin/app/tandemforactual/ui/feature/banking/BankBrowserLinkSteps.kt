@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.banking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.actual.containsText
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.data.regions.global.bank.BankInstitution
import app.tandemforactual.data.regions.global.bank.BankProviderAccount
import app.tandemforactual.data.regions.global.bank.BrowserBankProvider
import app.tandemforactual.data.regions.global.bank.BrowserLink
import app.tandemforactual.data.regions.global.bank.BrowserLinkStatus
import app.tandemforactual.ui.core.ADDRESS_UNREACHABLE_ERROR_CODE
import app.tandemforactual.ui.core.SERVER_TIMEOUT_ERROR_CODE
import app.tandemforactual.ui.core.SERVER_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_EXPIRED_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_REQUIRED_ERROR_CODE
import app.tandemforactual.ui.core.TIMEOUT_LINK_FAILURE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemLogoLoader
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_banks_load_failed
import app.tandemforactual.ui.generated.resources.bank_banks_loading
import app.tandemforactual.ui.generated.resources.bank_banks_none
import app.tandemforactual.ui.generated.resources.bank_banks_none_detail
import app.tandemforactual.ui.generated.resources.bank_choose_another_country
import app.tandemforactual.ui.generated.resources.bank_country_intro
import app.tandemforactual.ui.generated.resources.bank_find
import app.tandemforactual.ui.generated.resources.bank_find_more
import app.tandemforactual.ui.generated.resources.bank_find_none
import app.tandemforactual.ui.generated.resources.bank_find_placeholder
import app.tandemforactual.ui.generated.resources.bank_link
import app.tandemforactual.ui.generated.resources.bank_link_come_back
import app.tandemforactual.ui.generated.resources.bank_link_connected
import app.tandemforactual.ui.generated.resources.bank_link_finish
import app.tandemforactual.ui.generated.resources.bank_link_no_accounts
import app.tandemforactual.ui.generated.resources.bank_link_open_again
import app.tandemforactual.ui.generated.resources.bank_link_opening
import app.tandemforactual.ui.generated.resources.bank_link_sign_in
import app.tandemforactual.ui.generated.resources.bank_link_timeout
import app.tandemforactual.ui.generated.resources.bank_provider_not_configured
import app.tandemforactual.ui.generated.resources.bank_provider_unreachable_retry
import app.tandemforactual.ui.generated.resources.bank_server_unreachable
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Search
import org.jetbrains.compose.resources.stringResource

@Composable
private fun StepColumn(content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(TandemSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        content = content,
    )
}

@Composable
internal fun CountryStep(
    provider: BrowserBankProvider,
    onPick: (String) -> Unit,
) {
    StepColumn {
        item {
            Text(
                stringResource(Res.string.bank_country_intro),
                color = tandemPalette.muted,
                fontSize = TandemTypography.compactBody,
            )
        }
        item {
            SurfaceCard {
                val countries = provider.countries.map { it to countryName(it).resolve() }
                countries.sortedBy { it.second }.forEachIndexed { index, (code, name) ->
                    if (index > 0) DividerLine()
                    ListRow(
                        name,
                        leading = RowLeading.Flag(code, Lucide.MapPin),
                        options = ListRowOptions(dense = true),
                        onClick = { onPick(code) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun BanksStep(
    provider: BrowserBankProvider,
    country: String,
    mobileSession: TandemMobileSession,
    onBack: () -> Unit,
    onPick: (BankInstitution) -> Unit,
) {
    var banks by remember(country) { mutableStateOf<List<BankInstitution>?>(null) }
    var failure by remember(country) { mutableStateOf<UiText?>(null) }
    var query by remember(country) { mutableStateOf("") }
    LaunchedEffect(provider, country) {
        try {
            banks = mobileSession.banking.loadBankInstitutions(provider, country)
        } catch (error: TandemApiException) {
            failure = bankLinkFailureMessage(provider, error.errorCode)
        }
    }
    val list = banks
    when {
        failure != null -> {
            EmptyStateCard(
                stringResource(Res.string.bank_banks_load_failed),
                failure?.resolve(),
                Modifier.fillMaxWidth().padding(TandemSpacing.screen),
                stringResource(Res.string.bank_choose_another_country),
                onBack,
            )
        }

        list == null -> {
            CenteredProgress(stringResource(Res.string.bank_banks_loading, countryName(country).resolve()))
        }

        list.isEmpty() -> {
            EmptyStateCard(
                stringResource(Res.string.bank_banks_none),
                stringResource(Res.string.bank_banks_none_detail, provider.displayName, countryName(country).resolve()),
                Modifier.fillMaxWidth().padding(TandemSpacing.screen),
                stringResource(Res.string.bank_choose_another_country),
                onBack,
            )
        }

        else -> {
            val needle = normalisedText(query.trim())
            val shown = list.filter { it.name.containsText(needle) }
            StepColumn { bankListItems(shown, query, { query = it.take(MAX_BANK_QUERY_LENGTH) }, onPick) }
        }
    }
}

/** Search field, matching banks and the overflow note of the bank step. */
private fun LazyListScope.bankListItems(
    shown: List<BankInstitution>,
    query: String,
    onQueryChange: (String) -> Unit,
    onPick: (BankInstitution) -> Unit,
) {
    item {
        TextFieldCard(
            stringResource(Res.string.bank_find),
            query,
            onQueryChange,
            TextFieldOptions(placeholder = stringResource(Res.string.bank_find_placeholder), leadingIcon = Lucide.Search),
        )
    }
    item {
        SurfaceCard {
            if (shown.isEmpty()) {
                ListRow(
                    stringResource(Res.string.bank_find_none, query.trim()),
                    leading = RowLeading.None,
                    options = ListRowOptions(showChevron = false),
                )
            }
            shown.take(MAX_BANKS_SHOWN).forEachIndexed { index, bank ->
                if (index > 0) DividerLine()
                ListRow(
                    bank.name,
                    leading = RowLeading.Letter(bank.name.take(1)),
                    options = ListRowOptions(dense = true),
                    onClick = { onPick(bank) },
                )
            }
        }
    }
    if (shown.size > MAX_BANKS_SHOWN) {
        item {
            Text(
                stringResource(Res.string.bank_find_more, MAX_BANKS_SHOWN, shown.size),
                color = tandemPalette.muted,
                fontSize = TandemTypography.caption,
            )
        }
    }
}

@Composable
internal fun WaitingStep(
    provider: BrowserBankProvider,
    step: LinkStep.Waiting,
    mobileSession: TandemMobileSession,
    onStarted: (BrowserLink) -> Unit,
    onLinked: (List<BankProviderAccount>) -> Unit,
    onFailed: (UiText) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    BankLinkProgressEffects(provider, step, mobileSession, onStarted, onLinked, onFailed)
    Column(
        Modifier.fillMaxSize().padding(TandemSpacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.large, Alignment.CenterVertically),
    ) {
        TandemLogoLoader(Modifier.size(64.dp))
        Text(
            if (step.link == null) {
                stringResource(Res.string.bank_link_opening, step.institution.name)
            } else {
                stringResource(Res.string.bank_link_finish, step.institution.name)
            },
            color = tandemPalette.text,
            fontSize = TandemTypography.sectionTitle,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(Res.string.bank_link_come_back),
            color = tandemPalette.muted,
            fontSize = TandemTypography.compactBody,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        step.link?.let { link ->
            TandemActionButton(
                stringResource(Res.string.bank_link_open_again),
                TandemActionButtonTone.NEUTRAL,
                Modifier.widthIn(max = 360.dp).fillMaxWidth(),
                icon = Lucide.ExternalLink,
            ) { runCatching { uriHandler.openUri(link.url) } }
        }
    }
}

@Composable
private fun BankLinkProgressEffects(
    provider: BrowserBankProvider,
    step: LinkStep.Waiting,
    mobileSession: TandemMobileSession,
    onStarted: (BrowserLink) -> Unit,
    onLinked: (List<BankProviderAccount>) -> Unit,
    onFailed: (UiText) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(step.institution) {
        if (step.link != null) return@LaunchedEffect
        val link =
            try {
                mobileSession.banking.startBankLink(provider, step.institution)
            } catch (error: TandemApiException) {
                onFailed(bankLinkFailureMessage(provider, error.errorCode))
                return@LaunchedEffect
            }
        onStarted(link)
        runCatching { uriHandler.openUri(link.url) }
    }
    LaunchedEffect(step.link?.handle) {
        val link = step.link ?: return@LaunchedEffect
        when (val status = mobileSession.banking.awaitBankLink(provider, link.handle)) {
            is BrowserLinkStatus.Linked -> {
                onLinked(status.accounts)
            }

            is BrowserLinkStatus.Failed -> {
                onFailed(
                    if (status.reason == TIMEOUT_LINK_FAILURE) {
                        uiText(Res.string.bank_link_timeout)
                    } else {
                        bankLinkFailureMessage(provider, status.reason)
                    },
                )
            }

            BrowserLinkStatus.Pending -> {}
        }
    }
}

@Composable
internal fun AccountsStep(
    step: LinkStep.Accounts,
    onPick: (BankProviderAccount) -> Unit,
) {
    StepColumn {
        item {
            Text(
                if (step.accounts.isEmpty()) {
                    stringResource(Res.string.bank_link_no_accounts, step.institution.name)
                } else {
                    stringResource(Res.string.bank_link_connected, step.institution.name)
                },
                color = tandemPalette.muted,
                fontSize = TandemTypography.compactBody,
            )
        }
        if (step.accounts.isNotEmpty()) {
            item {
                SurfaceCard {
                    step.accounts.forEachIndexed { index, account ->
                        if (index > 0) DividerLine()
                        ListRow(
                            account.name,
                            listOfNotNull(account.institution, account.balance).joinToString(" · ").ifBlank { null },
                            stringResource(Res.string.bank_link),
                            leading = RowLeading.Account(account.institution ?: account.name),
                            options = ListRowOptions(readable = true),
                            onClick = { onPick(account) },
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(TandemSpacing.large)) }
    }
}

@Composable
private fun CenteredProgress(label: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            TandemLogoLoader(Modifier.size(48.dp))
            Text(label, color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
        }
    }
}

private const val MAX_BANKS_SHOWN = 60

private const val MAX_BANK_QUERY_LENGTH = 60

private fun bankLinkFailureMessage(
    provider: BrowserBankProvider,
    code: String,
): UiText =
    when {
        code.contains("not_configured") -> {
            uiText(Res.string.bank_provider_not_configured, provider.displayName)
        }

        code in setOf(SIGN_IN_REQUIRED_ERROR_CODE, SIGN_IN_EXPIRED_ERROR_CODE, "unauthorized") -> {
            uiText(Res.string.bank_link_sign_in)
        }

        code in setOf(ADDRESS_UNREACHABLE_ERROR_CODE, SERVER_TIMEOUT_ERROR_CODE, SERVER_UNAVAILABLE_ERROR_CODE) -> {
            uiText(Res.string.bank_server_unreachable)
        }

        else -> {
            uiText(Res.string.bank_provider_unreachable_retry, provider.displayName)
        }
    }
