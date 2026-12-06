package app.tandemforactual.android

import java.io.IOException
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundKeyCheckTest {
    @Test
    fun onlyARejectedPasswordForgetsTheSavedKey() {
        assertTrue(confirmsWrongPassword { throw AEADBadTagException() })
        assertFalse(confirmsWrongPassword { throw IOException("disk busy") })
        assertFalse(confirmsWrongPassword { byteArrayOf(1, 2) })
    }
}
