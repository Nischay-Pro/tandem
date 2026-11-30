package app.tandemforactual.ui.core.platform

import platform.UserNotifications.UNAuthorizationStatus
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional

internal data class IosNotificationPermissionState(
    val enabled: Boolean,
    val denied: Boolean,
)

internal fun iosNotificationPermissionState(status: UNAuthorizationStatus): IosNotificationPermissionState =
    IosNotificationPermissionState(
        enabled =
            status == UNAuthorizationStatusAuthorized ||
                status == UNAuthorizationStatusProvisional ||
                status == UNAuthorizationStatusEphemeral,
        denied = status == UNAuthorizationStatusDenied,
    )
