package de.rakhman.cooking.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.Dp

/**
 * The paddings of the screens inside the app's Scaffold. [scaffoldPadding] fits the current screen, but during a
 * transition two screens are shown, and maybe only one of them has a bottom bar. So this remembers the bottom padding
 * with and without the bar, and each screen gets the one that fits it. Otherwise, the content of the screen fading out
 * would jump.
 */
class ScreenPaddings(
    private val scaffoldPadding: PaddingValues,
    private val isBottomBarShown: () -> Boolean,
) {
    private var withBottomBar: Dp? = null
    private var withoutBottomBar: Dp? = null

    fun forScreen(hasBottomBar: Boolean): PaddingValues = object : PaddingValues by scaffoldPadding {
        // Called during layout, when the Scaffold has already measured its bars.
        override fun calculateBottomPadding(): Dp {
            val current = scaffoldPadding.calculateBottomPadding()
            if (isBottomBarShown()) withBottomBar = current else withoutBottomBar = current
            return (if (hasBottomBar) withBottomBar else withoutBottomBar) ?: current
        }
    }
}
