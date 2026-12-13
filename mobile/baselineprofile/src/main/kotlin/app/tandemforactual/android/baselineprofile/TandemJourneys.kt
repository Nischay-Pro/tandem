package app.tandemforactual.android.baselineprofile

import android.view.KeyEvent
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice

fun UiDevice.scrollBudget() {
    selectTab(Tandem.BUDGET)
    repeat(BROWSE_SCROLLS) { scrollContent(down = true) }
    repeat(BROWSE_SCROLLS) { scrollContent(down = false) }
}

fun UiDevice.scrollActivityAndSearch() {
    selectTab(Tandem.ACTIVITY)
    findOrFail(By.text("Search transactions"), "Activity search")
    repeat(BROWSE_SCROLLS) { scrollContent(down = true) }
    repeat(BROWSE_SCROLLS) { scrollContent(down = false) }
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
