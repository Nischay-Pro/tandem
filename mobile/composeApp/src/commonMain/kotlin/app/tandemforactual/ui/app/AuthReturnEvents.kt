package app.tandemforactual.ui.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Why the sign-in page wasn't opened: nothing can show it, or another app could take the answer meant for Tandem. */
enum class SignInPageFailure { NO_BROWSER, LINK_CLAIMED }

class SignInPageException(
    val failure: SignInPageFailure,
    cause: Throwable? = null,
) : Exception(failure.name, cause)

/** Receives the short-lived return URI from the platform after browser sign-in. */
object AuthReturnEvents {
    private val mutableUri = MutableStateFlow<String?>(null)

    val uri: StateFlow<String?> = mutableUri

    fun publish(uri: String) {
        mutableUri.value = uri
    }

    fun clear(uri: String) {
        if (mutableUri.value == uri) mutableUri.value = null
    }
}
