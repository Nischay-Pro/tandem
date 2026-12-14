package app.tandemforactual.android

import android.app.Application
import app.tandemforactual.api.client.PostQuantumTransport

/** Starts the system's HttpEngine as the process starts, so background sync uses it too. */
class TandemApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startPlatformHttpEngine(this, PostQuantumTransport::use)
    }
}
