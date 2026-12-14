package app.tandemforactual.watch.link

import java.util.UUID

/**
 * The RFCOMM service id the phone listens on and the watch connects to: a name-based UUID of a fixed prefix and the
 * phone app's [applicationId]. The watch app shares the phone's id in every build, so a debug, nightly and release
 * build on the same devices each reach only their own match.
 */
fun linkServiceUuid(applicationId: String): UUID = UUID.nameUUIDFromBytes((SERVICE_UUID_PREFIX + applicationId).encodeToByteArray())
