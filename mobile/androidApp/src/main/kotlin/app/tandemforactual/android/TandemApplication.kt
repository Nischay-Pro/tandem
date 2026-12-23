package app.tandemforactual.android

import android.app.Application
import app.tandemforactual.api.client.PostQuantumTransport

/** Finishes an erase that was cut short, then starts the system's HttpEngine, so background sync uses it too. */
class TandemApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (AndroidDeviceErasure(this).finishInterrupted()) clearShownBudget(this)
        startPlatformHttpEngine(this, PostQuantumTransport::use)
    }
}
