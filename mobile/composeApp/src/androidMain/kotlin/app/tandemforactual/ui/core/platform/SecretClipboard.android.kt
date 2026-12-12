package app.tandemforactual.ui.core.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private const val IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"

@Composable
internal actual fun rememberSecretCopier(): (secret: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { secret ->
            val clip = ClipData.newPlainText(null, secret)
            clip.description.extras = PersistableBundle().apply { putBoolean(IS_SENSITIVE, true) }
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        }
    }
}
