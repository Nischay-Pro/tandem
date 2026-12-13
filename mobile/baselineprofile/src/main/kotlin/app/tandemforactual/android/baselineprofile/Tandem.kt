package app.tandemforactual.android.baselineprofile

import android.util.Log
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

internal const val ACTIVITY_CLASS = "app.tandemforactual.android.MainActivity"
internal const val SHORT_WAIT_MS = 2_000L
private const val CONTENT_WAIT_MS = 15_000L
internal const val SIGN_IN_WAIT_MS = 600_000L
internal const val IDLE_WAIT_MS = 1_000L
internal const val POLL_MS = 500L
internal const val LOG_TAG = "TandemJourneys"
private const val STALE_RETRIES = 3
internal const val SWIPE_STEPS = 20
internal const val SIGN_IN_WAIT_SLICES = 10
internal const val SCROLL_TRIES = 4
internal const val BROWSE_SCROLLS = 3

internal fun label(text: String): Pattern = Pattern.compile(Pattern.quote(text), Pattern.CASE_INSENSITIVE)

internal fun tab(label: String): BySelector = By.desc(label)

internal fun UiDevice.find(
    selector: BySelector,
    timeout: Long = CONTENT_WAIT_MS,
): UiObject2? {
    dismissSystemDialog()
    return wait(Until.findObject(selector), timeout) ?: if (dismissSystemDialog()) wait(Until.findObject(selector), timeout) else null
}

/** A slow emulator's System UI can stop responding, and its dialog then hides the app from every search. */
internal fun UiDevice.dismissSystemDialog(): Boolean {
    val wait = findObject(By.pkg("android").text("Wait")) ?: return false
    wait.click()
    waitForIdle(IDLE_WAIT_MS)
    return true
}

internal fun UiDevice.findOrFail(
    selector: BySelector,
    what: String,
    timeout: Long = CONTENT_WAIT_MS,
): UiObject2 = find(selector, timeout) ?: fail("Could not find $what.")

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

internal fun UiDevice.screenText(): String =
    runCatching {
        findObjects(By.pkg(Tandem.packageName))
            .flatMap { listOfNotNull(it.text, it.contentDescription) }
            .filter(String::isNotBlank)
            .distinct()
            .take(SCREEN_TEXT_LIMIT)
            .joinToString(" | ")
    }.getOrDefault("unavailable")

private const val SCREEN_TEXT_LIMIT = 40

internal fun UiDevice.shows(text: String): Boolean = hasObject(By.text(label(text))) || hasObject(By.desc(label(text)))

internal fun UiDevice.clickText(text: String): Boolean {
    val target = find(By.text(text).enabled(true), SHORT_WAIT_MS) ?: return false
    Log.i(LOG_TAG, "Tapping $text")
    target.click()
    waitForIdle(IDLE_WAIT_MS)
    return true
}

/** Compose can replace a node between finding and using it; try again with a fresh lookup. */
internal fun retryStale(action: () -> Unit) {
    repeat(STALE_RETRIES) {
        try {
            action()
            return
        } catch (stale: StaleObjectException) {
            Log.i(LOG_TAG, "Retrying a stale node", stale)
        }
    }
}
