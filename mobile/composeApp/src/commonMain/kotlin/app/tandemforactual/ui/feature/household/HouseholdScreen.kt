@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.household
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.api.client.BudgetPerson
import app.tandemforactual.api.client.budgetPeople
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.LocalShareText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.loadActualLoginMethods
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.state.rememberBudgetFlag
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.IntroCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.household_another_device
import app.tandemforactual.ui.generated.resources.household_devices
import app.tandemforactual.ui.generated.resources.household_devices_detail
import app.tandemforactual.ui.generated.resources.household_intro
import app.tandemforactual.ui.generated.resources.household_invite
import app.tandemforactual.ui.generated.resources.household_invite_default_budget
import app.tandemforactual.ui.generated.resources.household_invite_default_server
import app.tandemforactual.ui.generated.resources.household_private_count
import app.tandemforactual.ui.generated.resources.household_private_detail
import app.tandemforactual.ui.generated.resources.household_share_invite
import app.tandemforactual.ui.generated.resources.household_share_openid
import app.tandemforactual.ui.generated.resources.household_share_password
import app.tandemforactual.ui.generated.resources.household_share_title
import app.tandemforactual.ui.generated.resources.household_shared_count
import app.tandemforactual.ui.generated.resources.household_shared_everywhere
import app.tandemforactual.ui.generated.resources.household_shared_local
import app.tandemforactual.ui.generated.resources.household_shared_private
import app.tandemforactual.ui.generated.resources.household_shared_private_detail
import app.tandemforactual.ui.generated.resources.household_step_access
import app.tandemforactual.ui.generated.resources.household_step_access_detail
import app.tandemforactual.ui.generated.resources.household_step_add
import app.tandemforactual.ui.generated.resources.household_step_add_detail
import app.tandemforactual.ui.generated.resources.household_step_openid
import app.tandemforactual.ui.generated.resources.household_step_openid_detail
import app.tandemforactual.ui.generated.resources.household_step_password
import app.tandemforactual.ui.generated.resources.household_step_password_detail
import app.tandemforactual.ui.generated.resources.household_step_planning
import app.tandemforactual.ui.generated.resources.household_step_sign_in
import app.tandemforactual.ui.generated.resources.household_step_sign_in_detail
import app.tandemforactual.ui.generated.resources.household_this_budget
import app.tandemforactual.ui.generated.resources.household_this_device_named
import app.tandemforactual.ui.generated.resources.household_this_device_unnamed
import app.tandemforactual.ui.generated.resources.household_your_server_address
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Users
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Sharing a budget with the people you live with. Actual decides who can open a budget; Tandem explains the steps,
 * names the devices that make changes, splits spending by whose account paid, and keeps chosen planning details private
 * to one device.
 */
@Composable
internal fun HouseholdScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    deviceName: String,
    onSetUp: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val share = LocalShareText.current
    val palette = tandemPalette
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    LaunchedEffect(
        state.serverUrl,
    ) { if (state.serverUrl.isNotBlank()) runCatching { mobileSession.loadActualLoginMethods(state.serverUrl) } }
    val thisNode by produceState<String?>(null, state.selectedBudgetId) {
        value = mobileSession.insights.loadChangeHistory(state.selectedBudgetId, password)?.deviceNode
    }
    val people by produceState(emptyList<BudgetPerson>(), state.selectedBudgetId) {
        value = runCatching { mobileSession.apiClient.budgetPeople(state.selectedBudgetId) }.getOrDefault(emptyList())
    }
    var renaming by rememberBudgetFlag(state.selectedBudgetId, "rename-device")
    val openId =
        mobileSession.actualLoginMethods
            ?.availableLoginMethods
            ?.any { it.method == "openid" && it.active }
    PageColumn(verticalSpacing = TandemSpacing.large) {
        IntroCard(
            stringResource(Res.string.household_intro),
        )
        PeopleWithAccessSection(people)
        HouseholdSpendingSection(state, mobileSession, onSetUp)
        ShareBudgetSection(state, householdShareSteps(state, mobileSession, openId), openId, share)
        DevicesSection(mobileSession.planning.deviceNames, thisNode, deviceName) { renaming = true }
        SharedAndPrivateSection(mobileSession)
    }
    RenameDeviceDialog(
        visible = renaming,
        budgetId = state.selectedBudgetId,
        initialName = thisNode?.let { mobileSession.planning.deviceNames[it] } ?: deviceName,
        onDismiss = { renaming = false },
    ) { draft ->
        val node = thisNode
        renaming = false
        if (node !=
            null
        ) {
            scope.launch {
                mobileSession.finishing(
                    state.selectedBudgetId,
                    failed = { false },
                ) { budget -> mobileSession.planning.nameDevice(budget, node, draft) }
            }
        }
    }
}

/** The steps to share this budget with someone, depending on how the server signs people in. */
private fun householdShareSteps(
    state: AppState,
    mobileSession: TandemMobileSession,
    openId: Boolean?,
): List<Pair<UiText, UiText?>> =
    buildList {
        if (openId != true) {
            add(uiText(Res.string.household_step_openid) to uiText(Res.string.household_step_openid_detail))
        }
        add(uiText(Res.string.household_step_add) to uiText(Res.string.household_step_add_detail))
        val budget = state.selectedBudget.ifBlank { null }?.asUiText() ?: uiText(Res.string.household_this_budget)
        add(uiText(Res.string.household_step_access) to uiText(Res.string.household_step_access_detail, budget))
        val server = state.serverUrl.ifBlank { null }?.asUiText() ?: uiText(Res.string.household_your_server_address)
        add(uiText(Res.string.household_step_sign_in) to uiText(Res.string.household_step_sign_in_detail, server))
        if (state.selectedBudgetEncrypted) {
            add(uiText(Res.string.household_step_password) to uiText(Res.string.household_step_password_detail))
        }
        if (mobileSession.planning.syncStatus != PlanningSyncStatus.OFF) {
            add(uiText(Res.string.household_step_planning) to null)
        }
    }

/** How to share the budget, step by step, with a button to send an invite. */
@Composable
private fun ShareBudgetSection(
    state: AppState,
    steps: List<Pair<UiText, UiText?>>,
    openId: Boolean?,
    share: ((String) -> Unit)?,
) {
    SectionCard(
        stringResource(Res.string.household_share_title),
        when (openId) {
            true -> Res.string.household_share_openid
            false -> Res.string.household_share_password
            null -> null
        }?.let { stringResource(it) },
    ) {
        steps.forEachIndexed { index, (title, detail) ->
            if (index > 0) DividerLine()
            ListRow(
                title.resolve(),
                detail?.resolve(),
                leading = RowLeading.Letter("${index + 1}"),
                options = ListRowOptions(showChevron = false),
            )
        }
        if (share != null) {
            val invite = householdInvite(state.selectedBudget, state.serverUrl).resolve()
            TandemActionButton(
                stringResource(Res.string.household_share_invite),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth().padding(TandemSpacing.medium),
                icon = Lucide.Share2,
            ) { share(invite) }
        }
    }
}

/** This device and the other devices that have changed the budget. */
@Composable
private fun DevicesSection(
    names: Map<String, String>,
    thisNode: String?,
    deviceName: String,
    onRename: () -> Unit,
) {
    SectionCard(stringResource(Res.string.household_devices), stringResource(Res.string.household_devices_detail)) {
        val node = thisNode
        val named = node != null && node in names
        ListRow(
            node?.let { names[it] } ?: deviceName,
            stringResource(if (named) Res.string.household_this_device_named else Res.string.household_this_device_unnamed),
            leading = RowLeading.Icon(Lucide.Smartphone),
            onClick = onRename.takeIf { node != null },
        )
        val another = stringResource(Res.string.household_another_device)
        names.filterKeys { it != node }.entries.sortedBy { it.value.lowercase() }.forEach { (_, name) ->
            DividerLine()
            ListRow(name, another, leading = RowLeading.Icon(Lucide.Users), options = ListRowOptions(showChevron = false))
        }
    }
}

/** How many goals and debts are shared with the household and how many stay private. */
@Composable
private fun SharedAndPrivateSection(mobileSession: TandemMobileSession) {
    val goals = mobileSession.planning.savingsGoals
    val debts = mobileSession.planning.debtTerms
    val privateCount = goals.count { !it.shared } + debts.count { !it.shared }
    val sharedCount = goals.size + debts.size - privateCount
    SectionCard(stringResource(Res.string.household_shared_private), stringResource(Res.string.household_shared_private_detail)) {
        ListRow(
            pluralStringResource(Res.plurals.household_shared_count, sharedCount, sharedCount),
            stringResource(
                if (mobileSession.planning.syncStatus == PlanningSyncStatus.OFF) {
                    Res.string.household_shared_local
                } else {
                    Res.string.household_shared_everywhere
                },
            ),
            leading = RowLeading.Icon(Lucide.Users),
            options = ListRowOptions(showChevron = false),
        )
        DividerLine()
        ListRow(
            pluralStringResource(Res.plurals.household_private_count, privateCount, privateCount),
            stringResource(Res.string.household_private_detail),
            leading = RowLeading.Icon(Lucide.Lock),
            options = ListRowOptions(showChevron = false),
        )
    }
}

/** An invite with only what's safe to send: the budget's name and the server address, never a password or key. */
internal fun householdInvite(
    budgetName: String,
    serverUrl: String,
): UiText =
    uiText(
        Res.string.household_invite,
        budgetName.ifBlank { null }?.asUiText() ?: uiText(Res.string.household_invite_default_budget),
        serverUrl.ifBlank { null }?.asUiText() ?: uiText(Res.string.household_invite_default_server),
    )
