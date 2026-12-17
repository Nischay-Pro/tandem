package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.app.RouteListDetailPanes
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.ui.rememberDevicePermissions
import app.tandemforactual.ui.feature.settings.AppearanceScreen
import app.tandemforactual.ui.feature.settings.AutomationScreen
import app.tandemforactual.ui.feature.settings.ConnectedServicesScreen
import app.tandemforactual.ui.feature.settings.LocalServerAddressScreen
import app.tandemforactual.ui.feature.settings.NotificationsScreen
import app.tandemforactual.ui.feature.settings.PermissionsScreen
import app.tandemforactual.ui.feature.settings.PlanningRecoveryKeyScreen
import app.tandemforactual.ui.feature.settings.ReceiptPhotosScreen
import app.tandemforactual.ui.feature.settings.SecurityScreen
import app.tandemforactual.ui.feature.settings.ServerDeviceScreen
import app.tandemforactual.ui.feature.settings.SettingsScreen
import app.tandemforactual.ui.feature.settings.WatchScreen
import app.tandemforactual.ui.feature.settings.WhatCountsScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.panes_choose_setting
import app.tandemforactual.ui.generated.resources.panes_setting_details
import org.jetbrains.compose.resources.stringResource

/** Settings pages that open beside the settings list when both fit. */
private val settingsPaneRoutes =
    setOf(
        AppRoute.APPEARANCE,
        AppRoute.BUDGET_PREFERENCES,
        AppRoute.SYNC_PREFERENCES,
        AppRoute.WHAT_COUNTS,
        AppRoute.SERVER_DEVICE,
        AppRoute.NOTIFICATIONS,
        AppRoute.APP_PERMISSIONS,
        AppRoute.SECURITY_PRIVACY,
        AppRoute.PLANNING_RECOVERY_KEY,
        AppRoute.LOCAL_DATA,
        AppRoute.RECEIPT_PHOTOS,
        AppRoute.AUTOMATION,
        AppRoute.CONNECTED_SERVICES,
        AppRoute.WATCH,
        AppRoute.EXPORT,
        AppRoute.ABOUT,
    )

/** Screens for the settings routes. */
internal val settingsScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.LOCAL_SERVER_ADDRESS to
            @Composable { ctx ->
                with(ctx) {
                    LocalServerAddressScreen(state, mobileSession, navigation)
                }
            },
        AppRoute.SETTINGS to
            @Composable { ctx ->
                RouteListDetailPanes(
                    ctx,
                    paneRoutes = settingsPaneRoutes,
                    emptyTitle = stringResource(Res.string.panes_choose_setting),
                    emptyMessage = stringResource(Res.string.panes_setting_details),
                    list = { navigation -> SettingsScreen(ctx.state, navigation, ctx.mobileSession) },
                )
            },
        AppRoute.APPEARANCE to
            @Composable { ctx ->
                with(ctx) {
                    AppearanceScreen(state)
                }
            },
        AppRoute.SERVER_DEVICE to
            @Composable { ctx ->
                with(ctx) {
                    ServerDeviceScreen(state, deviceName, mobileSession, navigation, onForgetDevice, onForgetDeviceLocally)
                }
            },
        AppRoute.AUTOMATION to
            @Composable { ctx ->
                AutomationScreen(ctx.state, ctx.mobileSession)
            },
        AppRoute.CONNECTED_SERVICES to
            @Composable { ctx ->
                ConnectedServicesScreen(ctx.state)
            },
        AppRoute.WATCH to
            @Composable { ctx ->
                WatchScreen(ctx.state, ctx.mobileSession)
            },
        AppRoute.RECEIPT_PHOTOS to
            @Composable { ctx ->
                ReceiptPhotosScreen(ctx.state, ctx.mobileSession)
            },
        AppRoute.WHAT_COUNTS to
            @Composable { ctx ->
                WhatCountsScreen(ctx.state, ctx.mobileSession)
            },
        AppRoute.SECURITY_PRIVACY to
            @Composable { ctx ->
                with(ctx) {
                    SecurityScreen(state, mobileSession)
                }
            },
        AppRoute.PLANNING_RECOVERY_KEY to
            @Composable { ctx ->
                PlanningRecoveryKeyScreen(ctx.state, ctx.mobileSession)
            },
        AppRoute.NOTIFICATIONS to
            @Composable { ctx ->
                with(ctx) {
                    NotificationsScreen(
                        state,
                        onRequestNotificationPermission,
                        onOpenNotificationSettings,
                        notificationPermissionEnabled,
                        onToggleNotificationPermission,
                    )
                }
            },
        AppRoute.APP_PERMISSIONS to
            @Composable { ctx ->
                with(ctx) {
                    PermissionsScreen(rememberDevicePermissions(state, notificationPermissionEnabled, onToggleNotificationPermission))
                }
            },
    )
