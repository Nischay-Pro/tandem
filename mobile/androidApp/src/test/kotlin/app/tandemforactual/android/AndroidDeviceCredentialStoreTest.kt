package app.tandemforactual.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import androidx.core.content.edit
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.UnrecoverableKeyException
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private val SEALED = "A".repeat(64)

@RunWith(RobolectricTestRunner::class)
class AndroidDeviceCredentialStoreTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val preferences = context.getSharedPreferences("tandem_secure_session", Context.MODE_PRIVATE)

    @Before
    fun installKeystore() {
        FakeKeys.all.clear()
        FakeKeys.failure = null
        Security.addProvider(FakeKeystore())
    }

    @After
    fun removeKeystore() = Security.removeProvider(ANDROID_KEYSTORE)

    @Test
    fun aValueWhoseKeyIsGoneCannotBeReadAndStaysStored() {
        preferences.edit { putString("key_gone", SEALED) }
        val store = AndroidDeviceCredentialStore(context, "key_gone")

        assertThrows(IllegalStateException::class.java) { store.read() }

        assertEquals(SEALED, preferences.getString("key_gone", null))
        assertNull(FakeKeys.all["app.tandemforactual.key_gone.v1"])
    }

    @Test
    fun aValueSealedWithAnotherKeyCannotBeReadUntilItIsReplaced() {
        preferences.edit { putString("other_key", SEALED) }
        FakeKeys.all["app.tandemforactual.other_key.v1"] = SecretKeySpec(ByteArray(32), "AES")
        val store = AndroidDeviceCredentialStore(context, "other_key")

        assertThrows(IllegalStateException::class.java) { store.read() }
        store.write("replacement")

        assertEquals("replacement", store.read())
    }

    @Test
    fun aKeystoreThatCannotAnswerForNowKeepsTheValueAndItsKey() {
        preferences.edit { putString("busy_keystore", SEALED) }
        FakeKeys.failure = UnrecoverableKeyException("busy")
        val store = AndroidDeviceCredentialStore(context, "busy_keystore")

        assertThrows(UnrecoverableKeyException::class.java) { store.read() }

        assertEquals(SEALED, preferences.getString("busy_keystore", null))
    }
}

private object FakeKeys {
    val all = mutableMapOf<String, SecretKey>()
    var failure: UnrecoverableKeyException? = null
}

private class FakeKeystore : Provider(ANDROID_KEYSTORE, 1.0, "Keys held in memory") {
    init {
        put("KeyStore.$ANDROID_KEYSTORE", FakeKeyStoreSpi::class.java.name)
        put("KeyGenerator.AES", FakeKeyGeneratorSpi::class.java.name)
    }
}

class FakeKeyGeneratorSpi : KeyGeneratorSpi() {
    private lateinit var alias: String

    override fun engineInit(random: SecureRandom?) = Unit

    override fun engineInit(
        params: AlgorithmParameterSpec,
        random: SecureRandom?,
    ) {
        alias = (params as KeyGenParameterSpec).keystoreAlias
    }

    override fun engineInit(
        keysize: Int,
        random: SecureRandom?,
    ) = Unit

    override fun engineGenerateKey(): SecretKey =
        SecretKeySpec(ByteArray(32).also { SecureRandom().nextBytes(it) }, "AES").also { FakeKeys.all[alias] = it }
}

class FakeKeyStoreSpi : KeyStoreSpi() {
    override fun engineGetKey(
        alias: String,
        password: CharArray?,
    ): Key? {
        FakeKeys.failure?.let { throw it }
        return FakeKeys.all[alias]
    }

    override fun engineDeleteEntry(alias: String) {
        FakeKeys.all.remove(alias)
    }

    override fun engineContainsAlias(alias: String) = alias in FakeKeys.all

    override fun engineLoad(
        stream: InputStream?,
        password: CharArray?,
    ) = Unit

    override fun engineAliases() = Collections.enumeration(FakeKeys.all.keys)

    override fun engineSize() = FakeKeys.all.size

    override fun engineIsKeyEntry(alias: String) = alias in FakeKeys.all

    override fun engineIsCertificateEntry(alias: String) = false

    override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null

    override fun engineGetCertificate(alias: String): Certificate? = null

    override fun engineGetCertificateAlias(cert: Certificate): String? = null

    override fun engineGetCreationDate(alias: String): Date? = null

    override fun engineSetKeyEntry(
        alias: String,
        key: Key,
        password: CharArray?,
        chain: Array<out Certificate>?,
    ) = Unit

    override fun engineSetKeyEntry(
        alias: String,
        key: ByteArray,
        chain: Array<out Certificate>?,
    ) = Unit

    override fun engineSetCertificateEntry(
        alias: String,
        cert: Certificate,
    ) = Unit

    override fun engineStore(
        stream: OutputStream?,
        password: CharArray?,
    ) = Unit
}
