package de.rakhman.cooking

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import de.rakhman.cooking.ui.DarkColorScheme
import de.rakhman.cooking.ui.LightColorScheme
import java.awt.Desktop
import java.net.URI

actual abstract class PlatformContext {
    companion object : PlatformContext()
}

// Pulling isn't possible with a mouse.
actual val isPullToRefreshSupported = false

actual fun openUrl(url: String, c: PlatformContext) {
    try {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(BROWSE)) {
            Desktop.getDesktop().browse(URI(url))
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

@Composable
actual fun getContext(): PlatformContext = PlatformContext

@Composable
actual fun getColorScheme(): ColorScheme {
    return when {
        isSystemInDarkTheme() -> DarkColorScheme
        else -> LightColorScheme
    }
}

actual fun signOut(c: PlatformContext) {}
actual fun shareRecipe(title: String, url: String?, c: PlatformContext) {}
actual fun shareToBring(title: String, url: String, c: PlatformContext) {}
actual suspend fun updateWidget(c: PlatformContext) {}