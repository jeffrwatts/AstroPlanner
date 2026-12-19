package com.jeffrwatts.astroplanner.android.alignment

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Material's "Explore" compass symbol (Apache 2.0), which the core icon set does not include. */
val CompassIcon: ImageVector = ImageVector.Builder("Compass", 24.dp, 24.dp, 24f, 24f)
    .addPath(
        pathData = addPathNodes(
            "M12,10.9c-0.61,0 -1.1,0.49 -1.1,1.1s0.49,1.1 1.1,1.1c0.61,0 1.1,-0.49 1.1,-1.1s-0.49,-1.1 -1.1,-1.1z" +
                "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2z" +
                "M14.19,14.19L6,18l3.81,-8.19L18,6l-3.81,8.19z",
        ),
        fill = SolidColor(Color.Black),
    )
    .build()
