package app.tandemforactual.ui

import android.os.Looper
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import org.robolectric.Shadows.shadowOf

/** waitUntil that also runs what was posted to the Android main looper, which Compose's own wait never does. */
internal fun ComposeContentTestRule.awaitWithMainLooper(condition: () -> Boolean) =
    waitUntil(5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }
