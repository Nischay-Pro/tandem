package app.tandemforactual.ui.core.format

import android.content.res.Resources

/** Read from the system's settings, which the app's own language choice leaves alone. */
internal actual fun platformDeviceRegion(): String? =
    Resources
        .getSystem()
        .configuration.locales[0]
        .country
        .takeIf { it.isNotEmpty() }
