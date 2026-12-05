package app.tandemforactual.android

import android.app.Activity
import android.os.Build
import android.view.WindowManager

/** Keeps balances out of Recents without blocking ordinary screenshots on Android 13 and later. */
internal fun Activity.applyAppSwitcherPrivacy(hidden: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        setRecentsScreenshotEnabled(!shouldDisableRecentsScreenshotApi(Build.VERSION.SDK_INT, hidden))
    }
    if (usesSecureWindowFlag(Build.VERSION.SDK_INT, hidden)) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/** What Tandem itself hides from Recents, for screens that open outside it such as widget and Tasker setup. */
internal fun hidesInAppSwitcher(preferences: Map<String, String>): Boolean =
    listOf("biometricLockEnabled", "privacyModeEnabled", "selectedBudgetEncrypted").any { preferences[it] == "true" }

internal fun usesSecureWindowFlag(
    sdkInt: Int,
    hidden: Boolean,
): Boolean = hidden && sdkInt < Build.VERSION_CODES.TIRAMISU

internal fun shouldDisableRecentsScreenshotApi(
    sdkInt: Int,
    hidden: Boolean,
): Boolean = hidden && sdkInt >= Build.VERSION_CODES.TIRAMISU
