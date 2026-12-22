package app.tandemforactual.android

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsClient
import androidx.core.net.toUri
import app.tandemforactual.ui.app.NoBrowserException

/**
 * Opens an OpenID provider's page in an Auth Tab, which closes itself when the page goes on to Tandem's link, or in the
 * browser when it has no Auth Tab. The sign-in itself comes back through
 * [app.tandemforactual.ui.core.session.OpenIdReturns].
 */
internal class AndroidSignInBrowser(
    private val activity: ComponentActivity,
) {
    private var onCancelled: (() -> Unit)? = null
    private val launcher =
        AuthTabIntent.registerActivityResultLauncher(activity) { result ->
            val cancelled = onCancelled
            onCancelled = null
            if (result.resultCode != AuthTabIntent.RESULT_OK) cancelled?.invoke()
        }

    fun open(
        url: String,
        onCancelled: () -> Unit,
    ) {
        val page = url.toUri()
        val browser = CustomTabsClient.getPackageName(activity, null)
        startSignInWaitService(activity)
        if (browser != null && CustomTabsClient.isAuthTabSupported(activity, browser)) {
            this.onCancelled = onCancelled
            val tab = AuthTabIntent.Builder().build()
            tab.intent.setPackage(browser)
            tab.launch(launcher, page, SIGN_IN_SCHEME)
        } else {
            openInBrowser(page)
        }
    }

    private fun openInBrowser(page: Uri) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, page))
        } catch (error: ActivityNotFoundException) {
            throw NoBrowserException(error)
        }
    }

    private companion object {
        const val SIGN_IN_SCHEME = "app.tandemforactual"
    }
}
