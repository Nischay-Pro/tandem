package app.tandemforactual.ui.core.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional

class IosNotificationPermissionStateTest {
    @Test
    fun authorizedProvisionalAndEphemeralAllowNotifications() {
        val enabled = IosNotificationPermissionState(enabled = true, denied = false)
        assertEquals(enabled, iosNotificationPermissionState(UNAuthorizationStatusAuthorized))
        assertEquals(enabled, iosNotificationPermissionState(UNAuthorizationStatusProvisional))
        assertEquals(enabled, iosNotificationPermissionState(UNAuthorizationStatusEphemeral))
    }

    @Test
    fun undeterminedAndDeniedPermissionsStayOffAndOnlyDeniedOpensSettings() {
        assertEquals(
            IosNotificationPermissionState(enabled = false, denied = false),
            iosNotificationPermissionState(UNAuthorizationStatusNotDetermined),
        )
        assertEquals(
            IosNotificationPermissionState(enabled = false, denied = true),
            iosNotificationPermissionState(UNAuthorizationStatusDenied),
        )
    }
}
