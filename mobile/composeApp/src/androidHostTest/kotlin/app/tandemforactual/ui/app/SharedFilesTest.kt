package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.platform.isSharedFromAnotherApp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedFilesTest {
    private val app = "app.tandemforactual.android"

    @Test
    fun anotherAppsContentLinkIsRead() {
        assertTrue(isSharedFromAnotherApp("content", "com.android.providers.downloads.documents", app))
        assertTrue(isSharedFromAnotherApp("content", "app.tandemforactual.androidx", app))
    }

    @Test
    fun filePathsAndTandemsOwnProvidersAreRefused() {
        assertFalse(isSharedFromAnotherApp("file", null, app))
        assertFalse(isSharedFromAnotherApp("file", "", app))
        assertFalse(isSharedFromAnotherApp("content", "$app.receipts", app))
        assertFalse(isSharedFromAnotherApp("content", app, app))
        assertFalse(isSharedFromAnotherApp("content", null, app))
        assertFalse(isSharedFromAnotherApp(null, "com.example", app))
    }
}
