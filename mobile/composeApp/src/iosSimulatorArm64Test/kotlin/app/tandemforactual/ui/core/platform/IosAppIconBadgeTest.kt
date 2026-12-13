package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.APP_ICON_BADGE_PREFERENCE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class IosAppIconBadgeTest {
    @Test
    fun theBadgeStaysClearWhileOffLockedOrEncrypted() =
        runBlocking {
            val preferences = AppPreferencesStore(iosTandemDatabase)
            val open = mapOf("selectedBudgetId" to "badge-budget", APP_ICON_BADGE_PREFERENCE to "true")
            listOf(
                open - APP_ICON_BADGE_PREFERENCE,
                open + ("biometricLockEnabled" to "true"),
                open + ("selectedBudgetEncrypted" to "true"),
                open - "selectedBudgetId",
                open,
            ).forEach { saved ->
                preferences.save(saved)
                assertEquals(0, appIconBadgeCount(iosTandemDatabase), "for $saved")
            }
            preferences.save(emptyMap())
        }
}
