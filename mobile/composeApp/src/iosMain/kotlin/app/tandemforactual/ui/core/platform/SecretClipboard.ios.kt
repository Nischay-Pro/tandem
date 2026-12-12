package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSDate
import platform.Foundation.NSNumber
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIPasteboard
import platform.UIKit.UIPasteboardOptionExpirationDate
import platform.UIKit.UIPasteboardOptionLocalOnly

private const val PLAIN_TEXT = "public.utf8-plain-text"
private const val SECRET_SECONDS = 120.0

@Composable
internal actual fun rememberSecretCopier(): (secret: String) -> Unit =
    remember {
        { secret ->
            UIPasteboard.generalPasteboard.setItems(
                listOf(mapOf(PLAIN_TEXT to secret)),
                mapOf<Any?, Any>(
                    UIPasteboardOptionLocalOnly to NSNumber(bool = true),
                    UIPasteboardOptionExpirationDate to NSDate.dateWithTimeIntervalSinceNow(SECRET_SECONDS),
                ),
            )
        }
    }
