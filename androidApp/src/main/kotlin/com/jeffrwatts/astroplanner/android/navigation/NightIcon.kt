package com.jeffrwatts.astroplanner.android.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Material's "Bedtime" crescent moon symbol (Apache 2.0), for the Tonight tab; the core icon set does not include it. */
val NightIcon: ImageVector = ImageVector.Builder("Night", 24.dp, 24.dp, 24f, 24f)
    .addPath(
        pathData = addPathNodes("M12.34,2.02C6.59,1.82 2,6.42 2,12c0,5.52 4.48,10 10,10c3.71,0 6.93,-2.02 8.66,-5.02C13.15,16.73 8.57,8.55 12.34,2.02z"),
        fill = SolidColor(Color.Black),
    )
    .build()
