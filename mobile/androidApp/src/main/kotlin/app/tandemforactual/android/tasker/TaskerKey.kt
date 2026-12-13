package app.tandemforactual.android.tasker

import android.content.Context
import androidx.core.content.edit
import app.tandemforactual.android.R
import app.tandemforactual.ui.core.automation.AutomationApp
import app.tandemforactual.ui.core.automation.AutomationApps
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import java.security.MessageDigest
import java.security.SecureRandom

internal const val TASKER_KEY_FIELD = "tandem_key"

/**
 * Secrets that Tandem's own setup screen puts into each action, event and state it hands to an automation app, one per
 * app. They only run when they carry the key of an app that still holds one, so another app can't fire Tandem's
 * actions or read its events by naming them in an intent, and removing an app's key stops everything it saved.
 */
internal object TaskerKey {
    private const val FILE = "tandem_tasker"
    private const val PREFIX = "key:"
    private const val BYTES = 32

    /** Automation apps that host Tasker and Locale plugins; no other app is handed a key. */
    val HOSTS =
        setOf(
            "net.dinglisch.android.taskerm",
            "net.dinglisch.android.tasker",
            "com.arlosoft.macrodroid",
            "com.llamalab.automate",
            "com.twofortyfouram.locale",
        )

    fun allows(packageName: String?): Boolean = packageName in HOSTS

    /** [packageName]'s key, made the first time it asks; null for an app that isn't a known automation app. */
    @Synchronized
    fun forApp(
        context: Context,
        packageName: String?,
    ): String? {
        if (packageName == null || !allows(packageName)) return null
        val preferences = preferences(context)
        val secret =
            preferences.getString(PREFIX + packageName, null)
                ?: ByteArray(BYTES)
                    .also(SecureRandom()::nextBytes)
                    .joinToString("") { "%02x".format(it) }
                    .also { preferences.edit { putString(PREFIX + packageName, it) } }
        return "$packageName:$secret"
    }

    fun holders(context: Context): List<String> =
        preferences(context)
            .all.keys
            .filter { it.startsWith(PREFIX) }
            .map { it.removePrefix(PREFIX) }
            .sorted()

    @Synchronized
    fun revoke(
        context: Context,
        packageName: String,
    ) {
        preferences(context).edit { remove(PREFIX + packageName) }
    }

    fun matches(
        context: Context,
        given: String?,
    ): Boolean {
        val packageName = given?.substringBefore(':', "")?.takeIf(String::isNotEmpty)
        val expected = packageName?.let { preferences(context).getString(PREFIX + it, null) }
        return given != null && expected != null && MessageDigest.isEqual(given.substringAfter(':').toByteArray(), expected.toByteArray())
    }

    fun check(
        context: Context,
        given: String?,
    ) {
        if (!matches(context, given)) {
            throw AutomationException(AutomationErrorCode.NOT_SET_UP_IN_TANDEM, context.getString(R.string.tasker_key_refused))
        }
    }

    private fun preferences(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

/** The automation apps holding a key, for Settings → Automation. */
internal class TaskerApps(
    private val context: Context,
) : AutomationApps {
    override fun list(): List<AutomationApp> = TaskerKey.holders(context).map { AutomationApp(it, context.appLabel(it)) }

    override fun revoke(id: String) = TaskerKey.revoke(context, id)
}

internal fun Context.appLabel(packageName: String): String =
    runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString() }
        .getOrDefault(packageName)
