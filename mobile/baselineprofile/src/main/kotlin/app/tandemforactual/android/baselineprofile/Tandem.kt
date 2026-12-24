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
import java.io.IOException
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

/** Fails with what the screen showed, and saves its hierarchy, a screenshot and the app's thread stacks with the test output. */
fun UiDevice.fail(message: String): Nothing {
    val name = saveEvidence("failure")
    error("$message Saved $name. Foreground: $currentPackageName. Screen: ${screenText()}")
}

/** Saves the screen's hierarchy, a screenshot and the app's thread stacks as `<prefix>-<time>`, and returns that name. */
internal fun UiDevice.saveEvidence(prefix: String): String {
    val name = "$prefix-${System.currentTimeMillis()}"
    val context = InstrumentationRegistry.getInstrumentation().context
    val given = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
    val dir = given?.let(::File) ?: File(context.getExternalFilesDir(null) ?: context.filesDir, "additional_test_output")
    dir.mkdirs()
    try {
        dumpWindowHierarchy(File(dir, "$name.xml"))
        takeScreenshot(File(dir, "$name.png"))
    } catch (problem: IOException) {
        Log.w(LOG_TAG, "Could not save the screen of $name", problem)
    }
    try {
        saveAppStacks(File(dir, "$name-threads.txt"))
    } catch (problem: IOException) {
        Log.w(LOG_TAG, "Could not save the app's thread stacks for $name", problem)
    }
    return name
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
