@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.banking

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.BankCredentialSource
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.bank.BankLinkMethod
import app.tandemforactual.data.regions.global.bank.BankProvider
import app.tandemforactual.data.regions.global.bank.BankProviderAccount
import app.tandemforactual.data.regions.global.bank.BankProviders
import app.tandemforactual.data.regions.us.bank.simplefin.SimpleFin
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.regionNames
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.design.theme.tandemRevealEnter
import app.tandemforactual.ui.design.theme.tandemRevealExit
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_change
import app.tandemforactual.ui.generated.resources.bank_check_again
import app.tandemforactual.ui.generated.resources.bank_hide
import app.tandemforactual.ui.generated.resources.bank_link
import app.tandemforactual.ui.generated.resources.bank_link_a_bank
import app.tandemforactual.ui.generated.resources.bank_linked_to
import app.tandemforactual.ui.generated.resources.bank_loading
import app.tandemforactual.ui.generated.resources.bank_no_accounts_found
import app.tandemforactual.ui.generated.resources.bank_other_countries
import app.tandemforactual.ui.generated.resources.bank_provider_browser_detail
import app.tandemforactual.ui.generated.resources.bank_provider_budget_accounts
import app.tandemforactual.ui.generated.resources.bank_provider_budget_credentials_broken
import app.tandemforactual.ui.generated.resources.bank_provider_not_set_up_budget
import app.tandemforactual.ui.generated.resources.bank_provider_not_set_up_server
import app.tandemforactual.ui.generated.resources.bank_provider_server_accounts
import app.tandemforactual.ui.generated.resources.bank_refresh_accounts
import app.tandemforactual.ui.generated.resources.bank_set_up
import app.tandemforactual.ui.generated.resources.bank_setup_token
import app.tandemforactual.ui.generated.resources.bank_show
import app.tandemforactual.ui.generated.resources.bank_show_accounts
import app.tandemforactual.ui.generated.resources.bank_sign_in_again_short
import app.tandemforactual.ui.generated.resources.bank_token_budget
import app.tandemforactual.ui.generated.resources.bank_token_replace
import app.tandemforactual.ui.generated.resources.bank_token_server
import app.tandemforactual.ui.generated.resources.bank_use_this
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Unlink
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Bank providers for the budget's country first, grouped by the regions they serve; providers elsewhere wait under
 * "Other countries" unless an account is already linked through them.
 */
@Composable
internal fun BankProviderSections(
    providerStates: Map<String, BankProviderState>,
    linked: List<LinkedAccount>,
    liveAccounts: List<LiveAccountSummary>,
    homeRegions: Set<Region>,
    relinking: Boolean,
    onLoad: (BankProvider) -> Unit,
    onLink: (BankProvider, BankProviderAccount) -> Unit,
    onSetUpSimpleFin: (BankCredentialSource?) -> Unit = {},
) {
    val (nearby, elsewhere) = splitBankProviders(BankProviders.all, homeRegions, linked.map { it.source }.toSet())
    var showOthers by remember { mutableStateOf(false) }
    val card: @Composable (BankProvider) -> Unit = { provider ->
        ProviderCard(
            provider,
            providerStates[provider.source] ?: BankProviderState.Idle,
            linked,
            liveAccounts,
            { onLoad(provider) },
            relinking = relinking,
            onSetUp = onSetUpSimpleFin.takeIf { provider == SimpleFin },
        ) { providerAccount -> onLink(provider, providerAccount) }
    }
    val regionNames = regionNames()
    ProviderGroups(nearby, regionNames, card)
    if (elsewhere.isEmpty()) return
    SurfaceCard {
        ListRow(
            stringResource(Res.string.bank_other_countries),
            elsewhere.flatMap { it.regions }.distinct().joinToString(", ") { regionNames.getValue(it) },
            stringResource(if (showOthers) Res.string.bank_hide else Res.string.bank_show),
            leading = RowLeading.Icon(Lucide.Globe),
            options = ListRowOptions(showChevron = false),
            onClick = { showOthers = !showOthers },
        )
    }
    AnimatedVisibility(showOthers, enter = tandemRevealEnter(tandemReduceMotion), exit = tandemRevealExit(tandemReduceMotion)) {
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.large)) { ProviderGroups(elsewhere, regionNames, card) }
    }
}

/** Providers under a heading for the regions they serve. */
@Composable
private fun ProviderGroups(
    providers: List<BankProvider>,
    regionNames: Map<Region, String>,
    card: @Composable (BankProvider) -> Unit,
) {
    providers.groupBy { bankRegionList(it.regions.map { region -> regionNames.getValue(region) }) }.forEach { (regionLabel, group) ->
        Text(regionLabel.resolve().uppercase(), color = tandemPalette.muted, fontSize = TandemTypography.caption)
        group.forEach { card(it) }
    }
}

@Composable
private fun ProviderCard(
    provider: BankProvider,
    providerState: BankProviderState,
    linked: List<LinkedAccount>,
    liveAccounts: List<LiveAccountSummary>,
    onLoad: () -> Unit,
    relinking: Boolean = false,
    onSetUp: ((BankCredentialSource?) -> Unit)? = null,
    onLink: (BankProviderAccount) -> Unit,
) {
    val browser = provider.linkMethod == BankLinkMethod.BROWSER
    val settingUp = onSetUp != null && providerState is BankProviderState.NotSetUp
    SectionCard(
        provider.displayName,
        providerDetail(provider, providerState, setsUpHere = onSetUp != null).resolve(),
        providerActionLabel(browser, relinking, settingUp, providerState)?.let { stringResource(it) },
        onClick = providerCardClick(browser, providerState, onSetUp, onLoad),
        actionContent =
            if (!browser && providerState is BankProviderState.Ready) {
                {
                    TandemIconButton(
                        Lucide.RefreshCw,
                        stringResource(Res.string.bank_refresh_accounts, provider.displayName),
                        onClick = onLoad,
                    )
                }
            } else {
                null
            },
    ) {
        if (onSetUp != null) CredentialRow(providerState, onSetUp)
        if (providerState is BankProviderState.Ready) {
            ProviderAccountRows(provider.source, providerState.accounts, linked, liveAccounts, relinking, onLink)
        }
    }
}

private fun providerCardClick(
    browser: Boolean,
    providerState: BankProviderState,
    onSetUp: ((BankCredentialSource?) -> Unit)?,
    onLoad: () -> Unit,
): (() -> Unit)? =
    when {
        onSetUp != null && providerState is BankProviderState.NotSetUp -> {
            { onSetUp(providerState.source) }
        }

        !browser && (providerState is BankProviderState.Ready || providerState is BankProviderState.Loading) -> {
            null
        }

        else -> {
            onLoad
        }
    }

private fun providerActionLabel(
    browser: Boolean,
    relinking: Boolean,
    settingUp: Boolean,
    providerState: BankProviderState,
): StringResource? =
    when {
        browser -> if (relinking) Res.string.bank_sign_in_again_short else Res.string.bank_link_a_bank
        settingUp -> Res.string.bank_set_up
        providerState is BankProviderState.Ready -> null
        providerState is BankProviderState.Loading -> Res.string.bank_loading
        providerState is BankProviderState.Idle -> Res.string.bank_show_accounts
        else -> Res.string.bank_check_again
    }

/** What the card says under the provider's name, including whose credentials its accounts come from. */
internal fun providerDetail(
    provider: BankProvider,
    providerState: BankProviderState,
    setsUpHere: Boolean,
): UiText =
    when {
        provider.linkMethod == BankLinkMethod.BROWSER -> {
            uiText(Res.string.bank_provider_browser_detail)
        }

        providerState is BankProviderState.NotSetUp && providerState.source == BankCredentialSource.BUDGET -> {
            uiText(Res.string.bank_provider_budget_credentials_broken, provider.displayName)
        }

        providerState is BankProviderState.NotSetUp && setsUpHere -> {
            uiText(Res.string.bank_provider_not_set_up_budget)
        }

        providerState is BankProviderState.NotSetUp -> {
            uiText(Res.string.bank_provider_not_set_up_server)
        }

        providerState is BankProviderState.Failed -> {
            providerState.message
        }

        providerState is BankProviderState.Ready && providerState.source == BankCredentialSource.BUDGET -> {
            uiText(Res.string.bank_provider_budget_accounts)
        }

        else -> {
            uiText(Res.string.bank_provider_server_accounts)
        }
    }

internal fun linkedAccountForProviderAccount(
    providerSource: String,
    providerAccountId: String,
    linkedAccounts: List<LinkedAccount>,
): LinkedAccount? = linkedAccounts.firstOrNull { it.source == providerSource && it.providerAccountId == providerAccountId }

/** Whose SimpleFIN token the budget uses, with a way to change it. */
@Composable
private fun CredentialRow(
    providerState: BankProviderState,
    onSetUp: (BankCredentialSource?) -> Unit,
) {
    val source =
        when (providerState) {
            is BankProviderState.Ready -> providerState.source
            is BankProviderState.NotSetUp -> providerState.source ?: return
            is BankProviderState.Failed -> null
            else -> return
        }
    ListRow(
        stringResource(Res.string.bank_setup_token),
        stringResource(
            when (source) {
                BankCredentialSource.BUDGET -> Res.string.bank_token_budget
                BankCredentialSource.SERVER -> Res.string.bank_token_server
                null -> Res.string.bank_token_replace
            },
        ),
        stringResource(Res.string.bank_change),
        leading = RowLeading.Icon(Lucide.KeyRound),
        onClick = { onSetUp(source) },
    )
    if (providerState is BankProviderState.Ready) DividerLine()
}

@Composable
private fun ProviderAccountRows(
    providerSource: String,
    accounts: List<BankProviderAccount>,
    linked: List<LinkedAccount>,
    liveAccounts: List<LiveAccountSummary>,
    relinking: Boolean,
    onLink: (BankProviderAccount) -> Unit,
) {
    if (accounts.isEmpty()) {
        ListRow(stringResource(Res.string.bank_no_accounts_found), options = ListRowOptions(showChevron = false), leading = RowLeading.None)
    }
    accounts.forEachIndexed { index, account ->
        if (index > 0) DividerLine()
        val linkedTo =
            linkedAccountForProviderAccount(providerSource, account.id, linked)?.let { link ->
                liveAccounts.firstOrNull { it.id == link.id }?.name ?: link.name
            }
        ListRow(
            account.name,
            listOfNotNull(account.institution, account.balance).joinToString(" · ").ifBlank { null },
            linkedTo?.let { stringResource(Res.string.bank_linked_to, it) }
                ?: stringResource(if (relinking) Res.string.bank_use_this else Res.string.bank_link),
            leading = RowLeading.Icon(if (linkedTo != null) Lucide.Link else Lucide.Unlink),
            options = ListRowOptions(showChevron = linkedTo == null),
            onClick = if (linkedTo == null) ({ onLink(account) }) else null,
        )
    }
}
