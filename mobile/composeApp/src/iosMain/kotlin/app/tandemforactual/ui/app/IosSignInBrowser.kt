package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.platform.activeWindow
import app.tandemforactual.ui.core.platform.activeWindowScene
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.Foundation.NSURL
import platform.UIKit.UIWindow
import platform.darwin.NSObject

private var activeSession: ASWebAuthenticationSession? = null

private class SignInAnchor :
    NSObject(),
    ASWebAuthenticationPresentationContextProvidingProtocol {
    override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): UIWindow =
        activeWindow() ?: activeWindowScene()?.let { UIWindow(windowScene = it) } ?: UIWindow()
}

private val signInAnchor = SignInAnchor()

/**
 * Opens an OpenID provider's page in an ASWebAuthenticationSession, which closes when the page goes on to Tandem's link.
 * The sign-in itself comes back through [app.tandemforactual.ui.core.session.OpenIdReturns].
 */
internal fun openSignInPageOnIos(
    url: String,
    onCancelled: () -> Unit,
) {
    val page = NSURL.URLWithString(url) ?: return onCancelled()
    val session =
        ASWebAuthenticationSession(page, "app.tandemforactual") { callback, _ ->
            activeSession = null
            if (callback == null) onCancelled()
        }
    session.presentationContextProvider = signInAnchor
    activeSession = session
    if (!session.start()) {
        activeSession = null
        onCancelled()
    }
}
