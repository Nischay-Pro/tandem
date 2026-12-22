package app.tandemforactual.android

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsClient
import androidx.core.net.toUri
import app.tandemforactual.api.client.OPEN_ID_RETURN
import app.tandemforactual.api.client.createOpenIdCallbackState
import app.tandemforactual.ui.app.AuthReturnEvents
import app.tandemforactual.ui.app.SignInPageException
import app.tandemforactual.ui.app.SignInPageFailure

/**
 * Opens an OpenID provider's page in an Auth Tab, which hands the sign-in callback back to this activity alone instead
 * of to any app that claims Tandem's link scheme. A browser without Auth Tab gets the page as a normal link, and only
 * when no other app could open the answer.
 */
internal class AndroidSignInBrowser(
    private val activity: ComponentActivity,
) {
    private var onCancelled: (() -> Unit)? = null
    private val launcher =
        AuthTabIntent.registerActivityResultLauncher(activity) { result ->
            val cancelled = onCancelled
            onCancelled = null
            val returned = result.resultUri.takeIf { result.resultCode == AuthTabIntent.RESULT_OK }
            if (returned != null) AuthReturnEvents.publish(returned.toString()) else cancelled?.invoke()
        }

    fun open(
        url: String,
        onCancelled: () -> Unit,
    ) {
        val page = url.toUri()
        val browser = CustomTabsClient.getPackageName(activity, null)
        when {
            browser != null && CustomTabsClient.isAuthTabSupported(activity, browser) -> {
                this.onCancelled = onCancelled
                val tab = AuthTabIntent.Builder().build()
                tab.intent.setPackage(browser)
                tab.launch(launcher, page, SIGN_IN_SCHEME)
            }

            activity.anotherAppOpensSignInLinks() -> {
                throw SignInPageException(SignInPageFailure.LINK_CLAIMED)
            }

            else -> {
                openInBrowser(page)
            }
        }
    }

    private fun openInBrowser(page: Uri) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, page))
        } catch (error: ActivityNotFoundException) {
            throw SignInPageException(SignInPageFailure.NO_BROWSER, error)
        }
    }

    private companion object {
        const val SIGN_IN_SCHEME = "app.tandemforactual"
    }
}

/** Whether an app besides Tandem could be handed a sign-in's answer, one whose link handling is switched off included. */
internal fun Context.anotherAppOpensSignInLinks(): Boolean {
    val answer = Intent(Intent.ACTION_VIEW, "$OPEN_ID_RETURN/${createOpenIdCallbackState()}/openid-cb?token=none".toUri())
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return answer.resolveActivity(packageManager)?.packageName != packageName
    }
    val flags = PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DISABLED_COMPONENTS.toLong())
    return packageManager.queryIntentActivities(answer, flags).any { it.activityInfo.packageName != packageName }
}
