package app.tandemforactual.android

import android.app.Application
import app.tandemforactual.api.client.PostQuantumTransport
import app.tandemforactual.wearable.startPlayCronet

/** Starts loading Cronet from Google Play services as the process starts, so background sync uses it too. */
class TandemApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startPlayCronet(this, PostQuantumTransport::use)
    }
}
