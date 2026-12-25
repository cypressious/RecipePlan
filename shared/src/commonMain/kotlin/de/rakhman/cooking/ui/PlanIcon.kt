package de.rakhman.cooking.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/** The filled Material Symbol "skillet". Stands for the plan everywhere in the app. */
val PlanIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Plan",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 960f,
        viewportHeight = 960f,
    )
        // The y coordinates of Material Symbols range from -960 to 0.
        .group(translationY = 960f) { addPath(addPathNodes(SKILLET_PATH), fill = SolidColor(Color.Black)) }
        .build()
}

private const val SKILLET_PATH =
    "M200-160 q-51 0-85.5-34.5 T80-280 v-200 h580 q0-32 16-58.5 t45-36.5 l189-64 19 57-189 63 q-11 " +
            "4-15.5 15.5 T720-480 v200 q0 50-34.5 85 T600-160 H200 Z " +
            "m-22-400 q5-38-3-65.5 T140-692 q-26-38-34-70.5 t-3-77.5 h57 q-5 37 3.5 64.5 T200-709 q26 37 " +
            "33.5 70.5 T235-560 h-57 Z " +
            "m170 0 q5-38-3-65.5 T310-692 q-26-38-34-70.5 t-3-77.5 h57 q-5 37 3 64.5 t36 66.5 q26 37 34 70.5 " +
            "t2 78.5 h-57 Z " +
            "m170 0 q5-38-3-65.5 T480-692 q-26-38-34-70.5 t-3-77.5 h57 q-5 37 3 64.5 t36 66.5 q26 37 34 70.5 " +
            "t2 78.5 h-57 Z "
