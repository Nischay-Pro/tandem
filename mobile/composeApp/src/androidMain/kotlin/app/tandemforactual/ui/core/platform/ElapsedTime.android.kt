package app.tandemforactual.ui.core.platform

import android.os.SystemClock

internal actual fun elapsedMillisSinceBoot(): Long = SystemClock.elapsedRealtime()
