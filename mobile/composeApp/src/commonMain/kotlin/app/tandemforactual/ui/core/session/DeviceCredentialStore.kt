package app.tandemforactual.ui.core.session

/** Platform-backed storage for this device's bearer credential after Actual sign-in. */
interface DeviceCredentialStore {
    fun read(): String?

    fun write(value: String)

    fun clear()
}

/** The stored value can never be read again, as what sealed it is gone. It stays stored until something replaces it. */
class LostDeviceCredentialException(
    cause: Throwable? = null,
) : IllegalStateException("The stored value can’t be read any more", cause)

/** The stored value, or null when there is none or it is lost and has to be asked for again. */
fun DeviceCredentialStore.readUnlessLost(): String? =
    try {
        read()
    } catch (_: LostDeviceCredentialException) {
        null
    }
