package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.platform.IosCredentialUnavailableBeforeFirstUnlockException

internal actual typealias PlatformSecurityException = IosCredentialUnavailableBeforeFirstUnlockException

internal actual open class PlatformProviderException : RuntimeException()

internal actual open class PlatformAccessException : RuntimeException()
