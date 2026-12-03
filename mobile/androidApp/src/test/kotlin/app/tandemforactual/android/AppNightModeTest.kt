package app.tandemforactual.android

import android.app.UiModeManager
import org.junit.Assert.assertEquals
import org.junit.Test

class AppNightModeTest {
    @Test
    fun theSplashAndWindowFollowTheInAppTheme() {
        assertEquals(UiModeManager.MODE_NIGHT_YES, appNightMode(isDark = true, followsSystem = false))
        assertEquals(UiModeManager.MODE_NIGHT_NO, appNightMode(isDark = false, followsSystem = false))
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, appNightMode(isDark = true, followsSystem = true))
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, appNightMode(isDark = false, followsSystem = true))
    }
}
