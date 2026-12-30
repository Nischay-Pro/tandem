@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.platformAppVersionName
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.BackProgress
import app.tandemforactual.ui.design.theme.TandemBackHandler
import app.tandemforactual.ui.design.theme.TandemBrandMark
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.backProgress
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.design.theme.keyboardCrampsPage
import app.tandemforactual.ui.design.theme.keyboardInsetPx
import app.tandemforactual.ui.design.theme.rememberBackProgress
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_about
import app.tandemforactual.ui.generated.resources.menu_advanced
import app.tandemforactual.ui.generated.resources.menu_advanced_detail
import app.tandemforactual.ui.generated.resources.menu_budget_fallback
import app.tandemforactual.ui.generated.resources.menu_budget_settings
import app.tandemforactual.ui.generated.resources.menu_close
import app.tandemforactual.ui.generated.resources.menu_switch_budget
import app.tandemforactual.ui.generated.resources.menu_synced
import app.tandemforactual.ui.generated.resources.menu_version
import app.tandemforactual.ui.generated.resources.route_merchant_icon_licenses
import app.tandemforactual.ui.generated.resources.route_settings
import app.tandemforactual.ui.generated.resources.route_sync_center
import app.tandemforactual.ui.generated.resources.sync_center_server_update_badge
import app.tandemforactual.ui.generated.resources.sync_saved_on_this_device
import app.tandemforactual.ui.generated.resources.sync_status_offline_title
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CloudAlert
import com.composables.icons.lucide.CloudCheck
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.CloudUpload
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PanelsTopLeft
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.stringResource

private const val MENU_ENTER_OFFSET_DIVISOR = 6
private const val MENU_EXIT_OFFSET_DIVISOR = 8

/**
 * Full-screen menu behind the header's menu button: the budget and its sync state at the top, then everything else
 * Tandem can do, so tools that don't earn a tab are one tap away.
 */
@Composable
internal fun AppMenu(
    visible: Boolean,
    state: AppState,
    syncStatus: MainCloudStatus,
    syncCaption: String?,
    syncUpdateAvailable: Boolean,
    items: List<AppMenuItem>,
    onClose: () -> Unit,
    onBudgetSettings: () -> Unit,
    onSwitchBudget: () -> Unit,
    onSyncCenter: () -> Unit,
    onAbout: () -> Unit,
    onLicenses: () -> Unit,
) {
    val reduceMotion = tandemReduceMotion
    val back = rememberBackProgress(visible)
    var query by rememberSaveable { mutableStateOf("") }
    MenuBackHandling(visible, query, back, { query = "" }, onClose)
    AnimatedVisibility(
        visible = visible,
        enter =
            fadeIn(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS)) +
                slideInHorizontally(tandemMotionSpec(reduceMotion, TandemMotion.ROUTE_MILLIS)) { -it / MENU_ENTER_OFFSET_DIVISOR },
        exit =
            fadeOut(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS)) +
                slideOutHorizontally(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS)) { -it / MENU_EXIT_OFFSET_DIVISOR },
    ) {
        val palette = tandemPalette
        Box(
            Modifier
                .fillMaxSize()
                .backProgress(back)
                .background(palette.background)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                if (!(query.isNotBlank() && keyboardCrampsPage())) AppMenuTopBar(onClose, onBudgetSettings, onSwitchBudget)
                MenuBody(
                    state,
                    syncStatus,
                    syncCaption,
                    syncUpdateAvailable,
                    items,
                    query,
                    { query = it },
                    onBudgetSettings,
                    onSyncCenter,
                    onAbout,
                    onLicenses,
                )
            }
        }
    }
}

/** Back closes the keyboard first, then clears the search, then the menu. */
@Composable
private fun MenuBackHandling(
    visible: Boolean,
    query: String,
    back: BackProgress,
    onClearQuery: () -> Unit,
    onClose: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val keyboardUp = keyboardInsetPx() > 0
    val closing = !keyboardUp && query.isBlank()
    TandemBackHandler(
        enabled = visible,
        onBack = {
            when {
                keyboardUp -> {
                    keyboard?.hide()
                    focus.clearFocus()
                }

                query.isNotBlank() -> {
                    onClearQuery()
                }

                else -> {
                    onClose()
                }
            }
        },
        onBackProgress = { progress, direction -> if (closing) back.update(progress, direction) },
    )
}

@Composable
private fun ColumnScope.MenuBody(
    state: AppState,
    syncStatus: MainCloudStatus,
    syncCaption: String?,
    syncUpdateAvailable: Boolean,
    items: List<AppMenuItem>,
    query: String,
    onQueryChange: (String) -> Unit,
    onBudgetSettings: () -> Unit,
    onSyncCenter: () -> Unit,
    onAbout: () -> Unit,
    onLicenses: () -> Unit,
) {
    val searching = query.isNotBlank()
    val hideIdentity = searching && currentWindowSizeInfo().compactHeight
    val budget = state.selectedBudget.ifBlank { stringResource(Res.string.menu_budget_fallback) }
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        if (!hideIdentity) {
            SurfaceCard {
                BudgetIdentity(budget, onBudgetSettings)
                DividerLine()
                SyncRow(syncStatus, syncCaption, syncUpdateAvailable, onSyncCenter)
            }
        }
        MenuFeatures(state, items, query, onQueryChange)
        if (!searching) MenuFooter(onAbout, onLicenses)
    }
}

/** The menu's top bar: close on the left, Settings and switch budget on the right, always in view. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppMenuTopBar(
    onClose: () -> Unit,
    onSettings: () -> Unit,
    onSwitchBudget: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TandemIconButton(Lucide.X, stringResource(Res.string.menu_close), containerColor = tandemPalette.surface, onClick = onClose)
        FlowRow(
            Modifier.weight(1f).padding(start = TandemSpacing.small),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            MenuTopBarButton(Lucide.Settings, stringResource(Res.string.route_settings), onSettings)
            MenuTopBarButton(Lucide.ArrowLeftRight, stringResource(Res.string.menu_switch_budget), onSwitchBudget)
        }
    }
}

@Composable
private fun MenuTopBarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    Row(
        Modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(CircleShape)
            .background(palette.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(TandemIconSize.small), tint = palette.text)
        Text(
            label,
            Modifier.padding(start = TandemSpacing.extraSmall),
            color = palette.text,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** The Advanced mode toggle row, following a pending mode switch. */
@Composable
internal fun AdvancedModeRow(state: AppState) {
    val advanced = (state.modeSwitchTarget ?: state.interfaceMode) == InterfaceMode.ADVANCED
    SurfaceCard {
        ToggleRow(
            stringResource(Res.string.menu_advanced),
            stringResource(Res.string.menu_advanced_detail),
            advanced,
            leadingIcon = Lucide.PanelsTopLeft,
        ) {
            state.switchInterfaceMode(if (it) InterfaceMode.ADVANCED else InterfaceMode.MINIMAL)
        }
    }
}

/** The budget's initial and name, opening its settings. */
@Composable
private fun BudgetIdentity(
    name: String,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.menu_budget_settings), onClick = onClick)
            .padding(TandemSpacing.large),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
    ) {
        Box(
            Modifier.size(TandemLayout.listRowLeadingSize).clip(CircleShape).background(palette.accentSurface),
            contentAlignment = Alignment.Center,
        ) {
            Text(name.trim().take(1).uppercase(), color = palette.accent, style = TandemTextStyles.cardTitle)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(
                name,
                color = palette.text,
                fontFamily = tandemAlloFamily(),
                style = TandemTextStyles.sectionTitle,
            )
            Text(stringResource(Res.string.menu_budget_settings), color = palette.muted, style = TandemTextStyles.compactBody)
        }
        Icon(Lucide.ChevronRight, null, Modifier.size(TandemIconSize.medium), tint = palette.muted)
    }
}

/** Sync state with the Actual server, opening the Sync Center. */
@Composable
private fun SyncRow(
    status: MainCloudStatus,
    caption: String?,
    updateAvailable: Boolean,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val icon =
        when (status) {
            MainCloudStatus.OFF, MainCloudStatus.SAVED_HERE, MainCloudStatus.OFFLINE -> Lucide.CloudOff
            MainCloudStatus.ERROR -> Lucide.CloudAlert
            MainCloudStatus.SYNCING -> Lucide.CloudSync
            MainCloudStatus.WAITING -> Lucide.CloudUpload
            MainCloudStatus.SYNCED -> Lucide.CloudCheck
        }
    val tint = palette.cloudTint(status)
    val fallbackCaption =
        stringResource(
            when (status) {
                MainCloudStatus.OFF, MainCloudStatus.SAVED_HERE -> Res.string.sync_saved_on_this_device
                MainCloudStatus.OFFLINE -> Res.string.sync_status_offline_title
                else -> Res.string.menu_synced
            },
        )
    ListRow(
        caption ?: fallbackCaption,
        leading = RowLeading.Icon(icon, tint),
        options = ListRowOptions(dense = true, animateChanges = true),
        onClick = onClick,
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                if (updateAvailable) Badge(stringResource(Res.string.sync_center_server_update_badge), palette.warning)
                Text(stringResource(Res.string.route_sync_center), color = palette.muted, style = TandemTextStyles.compactBody)
                Icon(Lucide.ChevronRight, null, Modifier.size(TandemIconSize.medium), tint = palette.muted)
            }
        },
    )
}

@Composable
private fun ColumnScope.MenuFooter(
    onAbout: () -> Unit,
    onLicenses: () -> Unit,
) {
    val palette = tandemPalette
    Column(
        Modifier.fillMaxWidth().padding(top = TandemSpacing.extraLarge, bottom = TandemSpacing.extraLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        TandemBrandMark(Modifier.size(40.dp))
        listOf(Res.string.menu_about to onAbout, Res.string.route_merchant_icon_licenses to onLicenses).forEach { (label, onClick) ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(TandemShapes.control))
                    .clickable(role = Role.Button, onClick = onClick)
                    .heightIn(min = MIN_TOUCH_TARGET)
                    .padding(horizontal = TandemSpacing.medium),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(label),
                    color = palette.muted,
                    fontSize = TandemTypography.compactBody,
                    textDecoration = TextDecoration.Underline,
                )
            }
        }
        Text(stringResource(Res.string.menu_version, platformAppVersionName()), color = palette.muted, fontSize = TandemTypography.caption)
    }
}
