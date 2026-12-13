package app.tandemforactual.android.baselineprofile

import android.util.Log
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

private var signInFailure: String? = null

/** Starts Tandem from nothing and signs in to the seeded demo budget when this install has none open yet. */
fun UiDevice.signInIfNeeded() {
    signInFailure?.let { error(it) }
    listOf("android.permission.POST_NOTIFICATIONS", "android.permission.ACCESS_LOCAL_NETWORK").forEach {
        executeShellCommand("pm grant ${Tandem.packageName} $it")
    }
    executeShellCommand("am force-stop ${Tandem.packageName}")
    executeShellCommand("am start -W -n ${Tandem.packageName}/$ACTIVITY_CLASS")
    val deadline = System.currentTimeMillis() + SIGN_IN_WAIT_MS
    while (System.currentTimeMillis() < deadline) {
        waitForIdle(IDLE_WAIT_MS)
        dismissSystemDialog()
        if (!signInStep()) {
            Log.i(LOG_TAG, "Sign-in waiting on: ${screenText()}")
            Thread.sleep(POLL_MS)
        }
        if (hasObject(tab(Tandem.BUDGET))) {
            executeShellCommand("am force-stop ${Tandem.packageName}")
            return
        }
    }
    val message = "Signing in to ${Tandem.serverUrl} did not reach the budget."
    signInFailure = message
    fail(message)
}

private val textField: BySelector = By.clazz("android.widget.EditText")

private fun UiDevice.signInStep(): Boolean {
    val hasField = hasObject(textField)
    return when {
        hasObject(tab(Tandem.BUDGET)) -> true
        shows("Connect to Actual") -> clickText("Connect to Actual")
        hasField && shows("Server URL") -> fillAndPress("Server URL", Tandem.serverUrl, "Continue")
        hasField && shows("Actual password") -> fillAndPress("Actual password", Tandem.password, "Sign in")
        else -> budgetStep()
    }
}

private fun UiDevice.budgetStep(): Boolean =
    when {
        shows("Available budgets") -> clickText(Tandem.budgetName) && clickText("Continue")
        shows("Just connect to Actual") -> clickText("Just connect to Actual") && clickText("Continue")
        shows("Open budget") -> clickText("Open budget")
        shows("Try again") -> clickText("Try again")
        shows("Open saved copy") -> clickText("Open saved copy")
        else -> clickText("Continue")
    }

/** The field is looked up afresh, and a screen that is already leaving ends this pass instead of failing it. */
private fun UiDevice.fillAndPress(
    screen: String,
    value: String,
    button: String,
): Boolean {
    var filled = false
    retryStale {
        filled = false
        findObject(textField)?.let {
            it.text = value
            filled = true
        }
    }
    if (!filled) return false
    waitForIdle(IDLE_WAIT_MS)
    val pressed = clickText(button)
    if (pressed) wait(Until.gone(By.text(label(screen))), SHORT_WAIT_MS)
    return pressed
}

/** Waits until the signed-in shell shows its navigation. */
fun UiDevice.waitForShell() {
    find(tab(Tandem.BUDGET), SIGN_IN_WAIT_MS / SIGN_IN_WAIT_SLICES)
        ?: fail("The signed-in app did not open on its shell, so the Budget tab never appeared.")
    waitForIdle(IDLE_WAIT_MS)
}

fun UiDevice.selectTab(label: String) {
    findOrFail(tab(label), "the $label tab").click()
    waitForIdle(IDLE_WAIT_MS)
}

/** Opens a destination from the navigation bar, or from the menu when the interface keeps it off the bar. */
fun UiDevice.openDestination(label: String) {
    dismissSystemDialog()
    if (hasObject(tab(label))) {
        selectTab(label)
        return
    }
    selectTab(Tandem.HOME)
    findOrFail(By.desc("Menu"), "the menu button").click()
    findScrolling(By.text(label), "$label in the menu").click()
    waitForIdle(IDLE_WAIT_MS)
}

/** The last match, so a full-screen overlay wins over the page under it. */
internal fun UiDevice.findScrolling(
    selector: BySelector,
    what: String,
): UiObject2 {
    repeat(SCROLL_TRIES) {
        if (wait(Until.hasObject(selector), SHORT_WAIT_MS)) return findObjects(selector).last()
        scrollContent(down = true)
    }
    return findOrFail(selector, what)
}

/** Swipes the middle of the screen, clear of the header and the navigation bar. */
fun UiDevice.scrollContent(down: Boolean) {
    val x = displayWidth / 2
    val low = displayHeight * 3 / 4
    val high = displayHeight / 4
    if (down) swipe(x, low, x, high, SWIPE_STEPS) else swipe(x, high, x, low, SWIPE_STEPS)
    waitForIdle(IDLE_WAIT_MS)
}

/** Leaves whatever is open until the navigation bar is back. */
fun UiDevice.backToShell() {
    repeat(SCROLL_TRIES) {
        dismissSystemDialog()
        if (wait(Until.hasObject(tab(Tandem.BUDGET)), SHORT_WAIT_MS)) return
        pressBack()
        waitForIdle(IDLE_WAIT_MS)
    }
    waitForShell()
}
