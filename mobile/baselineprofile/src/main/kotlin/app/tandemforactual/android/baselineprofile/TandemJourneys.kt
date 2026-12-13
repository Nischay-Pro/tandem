package app.tandemforactual.android.baselineprofile

import android.util.Log
import android.view.KeyEvent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File
import java.util.regex.Pattern

/** The app under test, its demo server and the UI journeys the profile generator and the benchmarks share. */
object Tandem {
    private val arguments = InstrumentationRegistry.getArguments()

    val packageName: String =
        arguments.getString("androidx.benchmark.targetPackageName") ?: error("The baseline profile plugin passes the app's package name.")
    val serverUrl: String = arguments.getString("tandemServer") ?: "http://10.0.2.2:5006"
    val password: String = arguments.getString("tandemPassword") ?: "demo-password"
    val budgetName: String = arguments.getString("tandemBudget") ?: "Demo household"

    const val HOME = "Home"
    const val ACTIVITY = "Activity"
    const val BUDGET = "Budget"
    const val SETTINGS = "Settings"
    const val ACCOUNTS = "Accounts"
    const val REPORTS = "Reports"
    const val ACCOUNT = "Everyday checking"
    const val REPORT = "Spending by category"
    const val TRENDS = "Spending trends"
    const val PAYEE = "Corner Market"
    const val CATEGORY = "Groceries"

    fun device(): UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
}

private const val ACTIVITY_CLASS = "app.tandemforactual.android.MainActivity"
private const val SHORT_WAIT_MS = 2_000L
private const val CONTENT_WAIT_MS = 15_000L
private const val SIGN_IN_WAIT_MS = 600_000L
private const val IDLE_WAIT_MS = 1_000L
private const val POLL_MS = 500L
private const val LOG_TAG = "TandemJourneys"
private const val STALE_RETRIES = 3
private const val SWIPE_STEPS = 20

private fun label(text: String): Pattern = Pattern.compile(Pattern.quote(text), Pattern.CASE_INSENSITIVE)

private fun tab(label: String): BySelector = By.desc(label)

private fun UiDevice.find(
    selector: BySelector,
    timeout: Long = CONTENT_WAIT_MS,
): UiObject2? {
    dismissSystemDialog()
    return wait(Until.findObject(selector), timeout) ?: if (dismissSystemDialog()) wait(Until.findObject(selector), timeout) else null
}

/** A slow emulator's System UI can stop responding, and its dialog then hides the app from every search. */
private fun UiDevice.dismissSystemDialog(): Boolean {
    val wait = findObject(By.pkg("android").text("Wait")) ?: return false
    wait.click()
    waitForIdle(IDLE_WAIT_MS)
    return true
}

private fun UiDevice.findOrFail(
    selector: BySelector,
    what: String,
    timeout: Long = CONTENT_WAIT_MS,
): UiObject2 = find(selector, timeout) ?: fail("Could not find $what.")

private var signInFailure: String? = null

/** Fails with what the screen showed, and saves its hierarchy and a screenshot with the test output. */
fun UiDevice.fail(message: String): Nothing {
    val name = "failure-${System.currentTimeMillis()}"
    val context = InstrumentationRegistry.getInstrumentation().context
    val given = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
    val dir = given?.let(::File) ?: File(context.getExternalFilesDir(null) ?: context.filesDir, "additional_test_output")
    runCatching {
        dir.mkdirs()
        dumpWindowHierarchy(File(dir, "$name.xml"))
        takeScreenshot(File(dir, "$name.png"))
    }
    error("$message Saved $name. Foreground: $currentPackageName. Screen: ${screenText()}")
}

private fun UiDevice.screenText(): String =
    runCatching {
        findObjects(By.pkg(Tandem.packageName))
            .flatMap { listOfNotNull(it.text, it.contentDescription) }
            .filter(String::isNotBlank)
            .distinct()
            .take(SCREEN_TEXT_LIMIT)
            .joinToString(" | ")
    }.getOrDefault("unavailable")

private const val SCREEN_TEXT_LIMIT = 40

private fun UiDevice.shows(text: String): Boolean = hasObject(By.text(label(text))) || hasObject(By.desc(label(text)))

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

private fun UiDevice.signInStep(): Boolean {
    val field = findObject(By.clazz("android.widget.EditText"))
    return when {
        hasObject(tab(Tandem.BUDGET)) -> true
        shows("Connect to Actual") -> clickText("Connect to Actual")
        field != null && shows("Server URL") -> fillAndPress(field, Tandem.serverUrl, "Continue")
        field != null && shows("Actual password") -> fillAndPress(field, Tandem.password, "Sign in")
        shows("Available budgets") -> clickText(Tandem.budgetName) && clickText("Continue")
        shows("Just connect to Actual") -> clickText("Just connect to Actual") && clickText("Continue")
        shows("Open budget") -> clickText("Open budget")
        shows("Try again") -> clickText("Try again")
        shows("Open saved copy") -> clickText("Open saved copy")
        else -> clickText("Continue")
    }
}

private fun UiDevice.fillAndPress(
    field: UiObject2,
    value: String,
    button: String,
): Boolean {
    field.text = value
    waitForIdle(IDLE_WAIT_MS)
    return clickText(button)
}

private fun UiDevice.clickText(text: String): Boolean {
    val target = find(By.text(text).enabled(true), SHORT_WAIT_MS) ?: return false
    Log.i(LOG_TAG, "Tapping $text")
    target.click()
    waitForIdle(IDLE_WAIT_MS)
    return true
}

/** Waits until the signed-in shell shows its navigation. */
fun UiDevice.waitForShell() {
    find(tab(Tandem.BUDGET), SIGN_IN_WAIT_MS / 10)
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
private fun UiDevice.findScrolling(
    selector: BySelector,
    what: String,
): UiObject2 {
    repeat(4) {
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
    repeat(4) {
        dismissSystemDialog()
        if (wait(Until.hasObject(tab(Tandem.BUDGET)), SHORT_WAIT_MS)) return
        pressBack()
        waitForIdle(IDLE_WAIT_MS)
    }
    waitForShell()
}

fun UiDevice.scrollBudget() {
    selectTab(Tandem.BUDGET)
    repeat(3) { scrollContent(down = true) }
    repeat(3) { scrollContent(down = false) }
}

fun UiDevice.scrollActivityAndSearch() {
    selectTab(Tandem.ACTIVITY)
    findOrFail(By.text("Search transactions"), "Activity search")
    repeat(3) { scrollContent(down = true) }
    repeat(3) { scrollContent(down = false) }
    findOrFail(By.text("Search transactions"), "Activity search").click()
    findOrFail(By.clazz("android.widget.EditText"), "the search field").text = "Market"
    waitForIdle(IDLE_WAIT_MS)
    find(By.text(label("Results")), SHORT_WAIT_MS)
    backToShell()
}

/** Opens a new transaction, types an amount, picks a payee and a category, then cancels without saving. */
fun UiDevice.addTransactionAndCancel() {
    selectTab(Tandem.ACTIVITY)
    openNewTransaction()
    listOf(KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_5).forEach { pressKeyCode(it) }
    waitForIdle(IDLE_WAIT_MS)
    pick("Choose payee", "Corner", Tandem.PAYEE)
    pick("Choose category", "Groc", Tandem.CATEGORY)
    if (!clickText("Cancel")) pressBack()
    clickText("Discard")
    backToShell()
}

fun UiDevice.openNewTransaction() {
    findOrFail(By.desc("Add transaction"), "the Add transaction button").click()
    findOrFail(By.descStartsWith("Choose payee"), "the transaction form")
}

private fun UiDevice.pick(
    picker: String,
    query: String,
    choice: String,
) {
    findOrFail(By.descStartsWith(picker), picker).click()
    retryStale { find(By.clazz("android.widget.EditText"))?.text = query }
    waitForIdle(IDLE_WAIT_MS)
    retryStale { find(By.text(choice))?.click() }
    waitForIdle(IDLE_WAIT_MS)
    repeat(2) {
        if (find(By.descStartsWith(picker), SHORT_WAIT_MS) != null) return
        pressBack()
        waitForIdle(IDLE_WAIT_MS)
    }
}

fun UiDevice.openAccountRegister() {
    if (hasObject(tab(Tandem.ACCOUNTS))) selectTab(Tandem.ACCOUNTS) else selectTab(Tandem.HOME)
    findScrolling(By.text(Tandem.ACCOUNT), "the ${Tandem.ACCOUNT} account").click()
    waitForIdle(IDLE_WAIT_MS)
    repeat(2) { scrollContent(down = true) }
    backToShell()
}

fun UiDevice.openReportDetail() {
    if (hasObject(tab(Tandem.REPORTS))) {
        selectTab(Tandem.REPORTS)
        findScrolling(By.text(Tandem.REPORT), "the ${Tandem.REPORT} report").click()
        waitForIdle(IDLE_WAIT_MS)
    } else {
        openDestination(Tandem.TRENDS)
    }
    scrollContent(down = true)
    backToShell()
}

fun UiDevice.browseSettings() {
    openDestination(Tandem.SETTINGS)
    repeat(2) { scrollContent(down = true) }
    backToShell()
}

/** Compose can replace a node between finding and using it; try again with a fresh lookup. */
private fun retryStale(action: () -> Unit) {
    repeat(STALE_RETRIES) {
        try {
            action()
            return
        } catch (stale: StaleObjectException) {
            Log.i(LOG_TAG, "Retrying a stale node", stale)
        }
    }
}
