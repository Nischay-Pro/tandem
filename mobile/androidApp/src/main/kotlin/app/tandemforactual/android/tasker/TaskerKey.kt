package app.tandemforactual.android.tasker

import android.content.Context
import app.tandemforactual.android.R
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import java.security.MessageDigest
import java.security.SecureRandom

internal const val TASKER_KEY_FIELD = "tandem_key"

/**
 * A secret that Tandem's own setup screen puts into each action, event and state it hands to Tasker. They only run
 * when they carry it, so another app can't fire Tandem's actions or read its events by naming them in an intent.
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

    fun matches(
        context: Context,
        given: String?,
    ): Boolean = given != null && MessageDigest.isEqual(given.toByteArray(), get(context).toByteArray())

    fun check(
        context: Context,
        given: String?,
    ) {
        if (!matches(context, given)) {
            throw AutomationException(AutomationErrorCode.NOT_SET_UP_IN_TANDEM, context.getString(R.string.tasker_key_refused))
        }
    }
}
