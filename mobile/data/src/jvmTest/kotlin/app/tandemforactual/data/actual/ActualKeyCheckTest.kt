package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The expected keys and test messages come from Node's crypto, called with the arguments Actual gives it. */
class ActualKeyCheckTest {
    private fun message(
        settings: String = "",
        value: String = LEGACY_VALUE,
        iv: String = IV,
        tag: String = LEGACY_TAG,
        algorithm: String = """"algorithm":"aes-256-gcm",""",
    ) = """{"value":"$value","meta":{"keyId":"key-1",$algorithm"iv":"$iv","authTag":"$tag"}$settings}"""

    private fun kdf(
        iterations: String,
        algorithm: String = """"pbkdf2-sha512"""",
    ) = ""","kdf":{"algorithm":$algorithm,"iterations":$iterations}"""

    private fun parse(
        message: String,
        salt: String = SALT,
    ) = ActualKeyCheck.parse(message, salt)

    private fun unlocked(message: String) = assertNotNull(parse(message)).unlock("key-1", PASSWORD)

    @Test
    fun aKeyWithoutSettingsIsDerivedAsBefore() {
        for (settings in listOf("", ""","kdf":null""", kdf("10000"))) {
            assertEquals(LEGACY_KEY, unlocked(message(settings))?.base64, settings)
        }
        assertEquals(LEGACY_KEY, unlocked(message(algorithm = ""))?.base64)
        assertNull(assertNotNull(parse(message())).unlock("key-1", "wrong"))
    }

    @Test
    fun aKeyIsDerivedWithItsSavedSettings() {
        val strong = message(kdf("220000"), STRONG_VALUE, tag = STRONG_TAG)
        val key = assertNotNull(unlocked(strong))
        assertEquals("key-1", key.keyId)
        assertEquals(STRONG_KEY, key.base64)
        assertNull(assertNotNull(parse(strong)).unlock("key-1", "wrong"))
        assertNull(unlocked(message(value = STRONG_VALUE, tag = STRONG_TAG)), "without its settings the same password gives another key")
    }

    @Test
    fun settingsOutsideActualsLimitsAreRefused() {
        assertNotNull(parse(message(kdf("10000"))))
        assertNotNull(parse(message(kdf("10000000"))))
        for (iterations in listOf("9999", "10000001", "0", "-220000", "99999999999", "100000.5", """"220000"""", "true", "null", "{}")) {
            assertNull(parse(message(kdf(iterations))), iterations)
        }
        for (algorithm in listOf(""""argon2id"""", """"PBKDF2-SHA512"""", "null", "1")) {
            assertNull(parse(message(kdf("220000", algorithm))), algorithm)
        }
        val shapes =
            listOf(""""pbkdf2-sha512"""", "220000", "[]", "{}", """{"iterations":220000}""", """{"algorithm":"pbkdf2-sha512"}""")
        for (settings in shapes) {
            assertNull(parse(message(""","kdf":$settings""")), settings)
        }
    }

    @Test
    fun aBrokenTestMessageIsRefused() {
        for (broken in listOf("", "not json", "[]", "null", "{}", """{"meta":{}}""", """{"value":"","meta":"x"}""")) {
            assertNull(parse(broken), broken)
        }
        assertNull(parse(message(value = "not base64!")))
        assertNull(parse(message().replace(""""value":"$LEGACY_VALUE",""", "")))
        assertNull(parse(message().replace(""""$LEGACY_VALUE"""", "{}")))
        assertNull(parse(message(iv = "AAECAwQFBgc=")))
        assertNull(parse(message(tag = "enrpLX31X8Xr")))
        assertNull(parse(message(algorithm = """"algorithm":"aes-128-gcm",""")))
        assertNull(parse(message(), salt = ""))
    }

    private companion object {
        const val PASSWORD = "budget-secret"
        const val SALT = "c2FsdC1mb3ItdGFuZGVt"
        const val IV = "AAECAwQFBgcICQoL"
        const val LEGACY_KEY = "BYzuaAtJ+gCvEI2r8MSP5oDKG0MCicdzp3u7noaAnoo="
        const val LEGACY_VALUE = "kqk5F9rPn/XdOTg4p9mtIq2eDg=="
        const val LEGACY_TAG = "enrpLX31X8XrJ/bPJQxKkA=="
        const val STRONG_KEY = "voS+FhqpNyXvDEhb7zVYtYUHdSkJe/XWqC4oi6WYGXA="
        const val STRONG_VALUE = "5Tp38Eu9GljZynPaMw47mCgSQg=="
        const val STRONG_TAG = "zMnsFUFIIVrVq4zl5bBlBQ=="
    }
}
