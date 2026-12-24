@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.format.displayName
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.regionNames
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.inputs.ToggleFilterPills
import app.tandemforactual.ui.design.rows.FlagTile
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_advanced
import app.tandemforactual.ui.generated.resources.retirement_setup_browse_countries
import app.tandemforactual.ui.generated.resources.retirement_setup_connect_bank_sync
import app.tandemforactual.ui.generated.resources.retirement_setup_connect_it
import app.tandemforactual.ui.generated.resources.retirement_setup_countries_detail
import app.tandemforactual.ui.generated.resources.retirement_setup_countries_title
import app.tandemforactual.ui.generated.resources.retirement_setup_country_detail
import app.tandemforactual.ui.generated.resources.retirement_setup_country_title
import app.tandemforactual.ui.generated.resources.retirement_setup_find_country
import app.tandemforactual.ui.generated.resources.retirement_setup_find_country_placeholder
import app.tandemforactual.ui.generated.resources.retirement_setup_hide_countries
import app.tandemforactual.ui.generated.resources.retirement_setup_no_country
import app.tandemforactual.ui.generated.resources.retirement_setup_not_in_actual
import app.tandemforactual.ui.generated.resources.retirement_setup_suggested
import app.tandemforactual.ui.generated.resources.retirement_setup_tracked_as
import app.tandemforactual.ui.generated.resources.retirement_setup_tracked_detail
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings2
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Picks every country the person has retirement accounts in: chosen ones, a few suggestions, and search for the rest. */
@Composable
internal fun CountriesStep(
    regions: MutableList<Region>,
    lived: List<Region>,
    currencyCode: String,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var browsing by rememberSaveable { mutableStateOf(false) }
    val available = RetirementPlans.regions
    val toggle: (Region) -> Unit = { region -> if (region in regions) regions.remove(region) else regions.add(region) }
    Heading(stringResource(Res.string.retirement_setup_countries_title))
    BodyText(stringResource(Res.string.retirement_setup_countries_detail))
    regions.forEach { CountryCard(it, true, toggle) }
    TextFieldCard(
        stringResource(Res.string.retirement_setup_find_country),
        query,
        { query = it },
        TextFieldOptions(placeholder = stringResource(Res.string.retirement_setup_find_country_placeholder), leadingIcon = Lucide.Search),
    )
    val names = regionNames()
    if (query.isNotBlank()) {
        val found = searchRegions(available, query, names::getValue)
        if (found.isEmpty()) {
            BodyText(
                stringResource(Res.string.retirement_setup_no_country, query.trim()),
            )
        }
        found.forEach { CountryCard(it, it in regions, toggle) }
        return
    }
    val suggested = suggestedRegions(available, lived, currencyCode, regions)
    if (suggested.isNotEmpty()) SetupLabel(stringResource(Res.string.retirement_setup_suggested))
    suggested.forEach { CountryCard(it, false, toggle) }
    val rest = available.filter { it !in regions && it !in suggested }
    if (rest.isEmpty()) return
    TandemActionButton(
        when {
            browsing -> stringResource(Res.string.retirement_setup_hide_countries)
            else -> pluralStringResource(Res.plurals.retirement_setup_browse_countries, rest.size, rest.size)
        },
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
    ) {
        browsing = !browsing
    }
    if (browsing) rest.forEach { CountryCard(it, false, toggle) }
}

@Composable
private fun CountryCard(
    region: Region,
    picked: Boolean,
    toggle: (Region) -> Unit,
) {
    CheckCard(
        region.displayName(),
        RetirementPlans.forRegion(region).filterNot { it.advanced }.joinToString(", ") { it.displayName },
        picked,
        leading = { FlagTile(region.flagCode, Lucide.Globe) },
    ) {
        toggle(region)
    }
}

@Composable
private fun SetupLabel(text: String) {
    Text(
        text,
        Modifier.semantics { heading() },
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = TandemTypography.eyebrowLetterSpacing,
    )
}

/** Picks the retirement accounts held in one country. */
@Composable
internal fun CountryStep(
    region: Region,
    accounts: List<LiveAccountSummary>,
    chosen: MutableMap<String, List<String>>,
    navigation: AppNavigation,
) {
    Flagged(region, TandemTypography.pageTitle) { Heading(stringResource(Res.string.retirement_setup_country_title, region.displayName())) }
    BodyText(stringResource(Res.string.retirement_setup_country_detail))
    val (advanced, common) = RetirementPlans.forRegion(region).partition { it.advanced }
    common.forEach { PlanChoice(it, accounts, chosen, navigation) }
    if (advanced.isEmpty()) return
    var showAdvanced by remember(region) { mutableStateOf(advanced.any { chosen.containsKey(it.id) }) }
    AdvancedToggle(advanced.joinToString(", ") { it.displayName }, showAdvanced) { showAdvanced = !showAdvanced }
    if (showAdvanced) advanced.forEach { PlanChoice(it, accounts, chosen, navigation) }
}

@Composable
private fun PlanChoice(
    plan: RetirementPlan,
    accounts: List<LiveAccountSummary>,
    chosen: MutableMap<String, List<String>>,
    navigation: AppNavigation,
) {
    val picked = chosen.containsKey(plan.id)
    CheckCard(plan.displayName, stringResource(plan.descriptionResource), picked) {
        if (picked) {
            chosen.remove(plan.id)
        } else {
            chosen[plan.id] = listOfNotNull(accounts.firstOrNull { plan.matchesAccount(it.name) }?.id)
        }
    }
    if (picked) TrackedAccountPicker(plan.id, accounts, chosen, navigation)
}

/** Shows or hides the less common plans behind a settings gear. */
@Composable
private fun AdvancedToggle(
    names: String,
    open: Boolean,
    onToggle: () -> Unit,
) {
    val palette = tandemPalette
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TandemLayout.listRowMinHeight)
            .clip(RoundedCornerShape(TandemShapes.large))
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Icon(Lucide.Settings2, null, Modifier.size(TandemIconSize.medium), tint = palette.muted)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.retirement_advanced),
                color = palette.text,
                fontSize = TandemTypography.action,
                fontWeight = FontWeight.Medium,
            )
            Text(names, color = palette.muted, fontSize = TandemTypography.compactBody)
        }
        Icon(if (open) Lucide.ChevronUp else Lucide.ChevronDown, null, Modifier.size(TandemIconSize.medium), tint = palette.muted)
    }
}

/** Chooses the Actual accounts that track a retirement account, such as two TFSAs at different banks, or offers to connect one. */
@Composable
private fun TrackedAccountPicker(
    planId: String,
    accounts: List<LiveAccountSummary>,
    chosen: MutableMap<String, List<String>>,
    navigation: AppNavigation,
) {
    val palette = tandemPalette
    Column(
        Modifier.padding(start = TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(stringResource(Res.string.retirement_setup_tracked_as), color = palette.muted, fontSize = TandemTypography.label)
        if (accounts.size > 1) {
            Text(stringResource(Res.string.retirement_setup_tracked_detail), color = palette.muted, fontSize = TandemTypography.label)
        }
        val linked = chosen[planId].orEmpty()
        ToggleFilterPills(
            listOf<Pair<String?, String>>(null to stringResource(Res.string.retirement_setup_not_in_actual)) +
                accounts.map { it.id to it.name },
            linked.ifEmpty { listOf(null) }.toSet(),
        ) { id ->
            chosen[planId] =
                when {
                    id == null -> emptyList()
                    id in linked -> linked - id
                    else -> linked + id
                }
        }
        if (linked.isEmpty()) {
            Text(
                stringResource(Res.string.retirement_setup_connect_bank_sync),
                color = palette.muted,
                fontSize = TandemTypography.label,
            )
            TandemActionButton(
                stringResource(Res.string.retirement_setup_connect_it),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
            ) { navigation.open(AppRoute.BANK_CONNECTIONS) }
        }
    }
}

@Composable
internal fun CheckCard(
    title: String,
    detail: String,
    checked: Boolean,
    leading: (@Composable () -> Unit)? = null,
    onToggle: () -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.large)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TandemLayout.listRowMinHeight)
            .clip(shape)
            .background(if (checked) palette.accentSurface else palette.surface)
            .border(1.dp, if (checked) palette.accent else palette.outline, shape)
            .toggleable(value = checked, role = Role.Checkbox) { onToggle() }
            .padding(TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.text, fontSize = TandemTypography.action, fontWeight = FontWeight.SemiBold)
            Text(detail, color = palette.muted, fontSize = TandemTypography.compactBody)
        }
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (checked) palette.accent else palette.raised)
                .border(1.dp, if (checked) palette.accent else palette.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Lucide.Check, null, Modifier.size(TandemIconSize.small), tint = palette.accentContent)
        }
    }
}
