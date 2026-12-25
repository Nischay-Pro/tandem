@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalComposeUiApi::class)

package app.tandemforactual.ui.core.platform

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputSession

private class WithoutExtractedUi(
    private val request: PlatformTextInputMethodRequest,
) : PlatformTextInputMethodRequest {
    override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
        val connection = request.createInputConnection(outAttributes)
        outAttributes.imeOptions = outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        return connection
    }
}

private val withoutExtractedUi =
    object : PlatformTextInputInterceptor {
        override suspend fun interceptStartInputMethod(
            request: PlatformTextInputMethodRequest,
            nextHandler: PlatformTextInputSession,
        ): Nothing = nextHandler.startInputMethod(WithoutExtractedUi(request))
    }

@Composable
internal actual fun WithoutExtractedKeyboard(content: @Composable () -> Unit) {
    InterceptPlatformTextInput(withoutExtractedUi, content)
}
