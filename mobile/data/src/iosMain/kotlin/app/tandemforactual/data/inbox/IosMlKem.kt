package app.tandemforactual.data.inbox

import kotlin.concurrent.Volatile

/** CryptoKit's ML-KEM-768, which only Swift can reach: the app hands it over at launch on iOS 26 and later. */
object IosMlKem {
    @Volatile
    var kem: MlKem? = null
}

actual fun platformMlKem(): MlKem? = IosMlKem.kem
