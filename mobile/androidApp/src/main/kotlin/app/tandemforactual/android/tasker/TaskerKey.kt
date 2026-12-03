package app.tandemforactual.android.tasker

import android.content.Context
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import java.security.MessageDigest
import java.security.SecureRandom

internal const val TASKER_KEY_FIELD = "tandem_key"

/**
 * A secret that Tandem's own setup screen puts into each action it hands to Tasker. An action only runs when it
 * carries it, so another app can't fire Tandem's actions by naming them in an intent of its own.
 */
internal object TaskerKey {
    private const val FILE = "tandem_tasker"
    private const val KEY = "key"
    private const val BYTES = 32

    @Synchronized
    fun get(context: Context): String {
        val preferences = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        preferences.getString(KEY, null)?.let { return it }
        val created =
            ByteArray(BYTES)
                .also(SecureRandom()::nextBytes)
                .joinToString("") { "%02x".format(it) }
        preferences.edit().putString(KEY, created).apply()
        return created
    }

    fun check(
        context: Context,
        given: String?,
    ) {
        val expected = get(context).toByteArray()
        if (given == null || !MessageDigest.isEqual(given.toByteArray(), expected)) {
            throw AutomationException(
                AutomationErrorCode.NOT_SET_UP_IN_TANDEM,
                "Open this action in Tasker and save it again so Tandem knows it’s yours.",
            )
        }
    }
}
