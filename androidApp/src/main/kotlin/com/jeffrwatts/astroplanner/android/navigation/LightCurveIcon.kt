package com.jeffrwatts.astroplanner.android.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Material's "Show chart" symbol (Apache 2.0), a rising and falling line, for the Photometry tab; the core icon set does not include it. */
val LightCurveIcon: ImageVector = ImageVector.Builder("LightCurve", 24.dp, 24.dp, 24f, 24f)
    .addPath(
        pathData = addPathNodes("M3.5,18.49l6,-6.01 4,4L22,6.92l-1.41,-1.41 -7.09,7.97 -4,-4L2,16.99z"),
        fill = SolidColor(Color.Black),
    )
    .build()
