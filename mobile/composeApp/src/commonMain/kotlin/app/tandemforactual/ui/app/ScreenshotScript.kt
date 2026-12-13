package app.tandemforactual.ui.app

/** Drives a debug build straight to one screen against a demo server, for automated store and README screenshots. */
data class ScreenshotScript(
    val serverUrl: String,
    val password: String,
    val budgetName: String,
    val screen: String,
    val select: String? = null,
    val accent: String? = null,
) {
    companion object {
        /** Reads `TANDEM_SCREENSHOT_*` values; null unless the server, password and budget are all given. */
        fun from(values: Map<String, String?>): ScreenshotScript? {
            fun value(name: String) = values["TANDEM_SCREENSHOT_$name"]?.trim()?.takeIf(String::isNotEmpty)
            val serverUrl = value("SERVER")
            val password = value("PASSWORD")
            val budgetName = value("BUDGET")
            if (serverUrl == null || password == null || budgetName == null) return null
            return ScreenshotScript(
                serverUrl = serverUrl,
                password = password,
                budgetName = budgetName,
                screen = value("SCREEN") ?: "budget",
                select = value("SELECT"),
                accent = value("ACCENT"),
            )
        }
    }
}
