package com.jeffrwatts.astroplanner.android.tools

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Material's "Grid view" symbol (Apache 2.0), for the Tools tab; the core icon set does not include it. */
val ToolsIcon: ImageVector = ImageVector.Builder("Tools", 24.dp, 24.dp, 24f, 24f)
    .addPath(
        pathData = addPathNodes("M3,3h8v8H3zM13,3h8v8h-8zM3,13h8v8H3zM13,13h8v8h-8z"),
        fill = SolidColor(Color.Black),
    )
    .build()

/** A refractor on a tripod, for the Equipment tile. */
val TelescopeIcon: ImageVector = ImageVector.Builder("Telescope", 24.dp, 24.dp, 24f, 24f)
    .addPath(
        // The tube, tilted up to the right.
        pathData = addPathNodes("M2.6,11.4L17.6,4.6L19.4,8.6L4.4,15.4z"),
        fill = SolidColor(Color.Black),
    )
    .addPath(
        // Two legs from the mount.
        pathData = addPathNodes("M11,12.5L7,21M11,12.5L15,21"),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
    )
    .build()
