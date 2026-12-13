package de.rakhman.cooking.ui

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder

/** The outlined Material "casino" icon (a die), which is only in material-icons-extended, not in material-icons-core. */
val CasinoIcon: ImageVector by lazy {
    materialIcon(name = "Outlined.Casino") {
        materialPath {
            // The die's outer edge, wound counterclockwise.
            moveTo(19.0f, 3.0f)
            horizontalLineTo(5.0f)
            curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
            verticalLineToRelative(14.0f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            verticalLineTo(5.0f)
            curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            // The inner edge, wound clockwise so that the non-zero fill rule cuts it out.
            moveTo(19.0f, 19.0f)
            horizontalLineTo(5.0f)
            verticalLineTo(5.0f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(14.0f)
            close()

            pip(7.5f, 7.5f)
            pip(16.5f, 7.5f)
            pip(12.0f, 12.0f)
            pip(7.5f, 16.5f)
            pip(16.5f, 16.5f)
        }
    }
}

/** A filled pip of radius 1.5. */
private fun PathBuilder.pip(centerX: Float, centerY: Float) {
    moveTo(centerX, centerY + 1.5f)
    curveToRelative(-0.83f, 0.0f, -1.5f, -0.67f, -1.5f, -1.5f)
    reflectiveCurveToRelative(0.67f, -1.5f, 1.5f, -1.5f)
    reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
    reflectiveCurveToRelative(-0.67f, 1.5f, -1.5f, 1.5f)
    close()
}
