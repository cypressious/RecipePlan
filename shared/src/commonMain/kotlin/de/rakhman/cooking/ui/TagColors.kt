package de.rakhman.cooking.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

class TagColors(val container: Color, val content: Color)

/** The hue only depends on the name of [tag], so a tag has the same color on every device. */
@Composable
fun tagColors(tag: String): TagColors {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val hue = tag.hashCode().mod(360).toFloat()
    return if (isDark) {
        TagColors(container = Color.hsl(hue, 0.35f, 0.25f), content = Color.hsl(hue, 0.5f, 0.88f))
    } else {
        TagColors(container = Color.hsl(hue, 0.6f, 0.88f), content = Color.hsl(hue, 0.7f, 0.18f))
    }
}
