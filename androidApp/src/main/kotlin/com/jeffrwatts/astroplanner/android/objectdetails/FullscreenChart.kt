package com.jeffrwatts.astroplanner.android.objectdetails

import com.jeffrwatts.astroplanner.photometry.PhotometryDetails
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.SkyColors
import com.jeffrwatts.astroplanner.objectdetails.ObjectNight
import java.time.ZoneId
import kotlin.time.Instant

/**
 * The night chart filling the screen in landscape, with the meridian and minimum-altitude
 * crossings marked. Back or the close button returns to the details page.
 */
@Composable
fun FullscreenChart(
    name: String,
    night: ObjectNight,
    zone: ZoneId,
    shownTime: Instant?,
    onClose: () -> Unit,
    photometry: PhotometryDetails? = null,
) {
    LandscapeImmersive()
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // Title and legend share the space before the close button; a long name is cut short.
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Row(Modifier.padding(start = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        LegendItem(SkyColors.ObjectTrack, stringResource(R.string.details_object))
                        LegendItem(SkyColors.MoonTrack, stringResource(R.string.details_moon))
                        photometry?.eventKind?.let { PredictedLegendItem(it) }
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(ExitFullscreenIcon, contentDescription = stringResource(R.string.details_chart_close))
                }
            }
            NightAltitudeChart(
                night = night,
                zone = zone,
                shownTime = shownTime,
                description = stringResource(R.string.details_chart_description, name),
                modifier = Modifier.fillMaxWidth().weight(1f),
                showEvents = true,
                eventLabels = EventLabels(
                    meridian = stringResource(R.string.chart_meridian),
                    rising = stringResource(R.string.chart_rises_above),
                    setting = stringResource(R.string.chart_sinks_below),
                    minimum = stringResource(R.string.chart_minimum),
                    predicted = photometry?.eventKind?.let { stringResource(if (it == EventKind.MAXIMUM) R.string.chart_max else R.string.chart_min) },
                ),
                predicted = photometry?.events.orEmpty(),
            )
        }
    }
}

/** Landscape (either way round, following the sensor) with the system bars hidden, while shown. */
@Composable
private fun LandscapeImmersive() {
    val activity = LocalActivity.current ?: return
    val view = LocalView.current
    DisposableEffect(activity) {
        val previous = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val controller = WindowCompat.getInsetsController(activity.window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = previous
        }
    }
}

/** Material's "Fullscreen" symbol (Apache 2.0); the core icon set does not include it. */
val FullscreenIcon: ImageVector = materialSymbol(
    "Fullscreen",
    "M7,14L5,14v5h5v-2L7,17v-3zM5,10h2L7,7h3L10,5L5,5v5zM17,17h-3v2h5v-5h-2v3zM14,5v2h3v3h2L19,5h-5z",
)

/** Material's "Fullscreen exit" symbol (Apache 2.0). */
val ExitFullscreenIcon: ImageVector = materialSymbol(
    "FullscreenExit",
    "M5,16h3v3h2v-5L5,14v2zM8,8L5,8v2h5L10,5L8,5v3zM14,19h2v-3h3v-2h-5v5zM16,8L16,5h-2v5h5L19,8h-3z",
)

/** Material's "Open in new" symbol (Apache 2.0), for links that leave the app. */
val OpenInNewIcon: ImageVector = materialSymbol(
    "OpenInNew",
    "M19,19H5V5h7V3H5c-1.11,0 -2,0.9 -2,2v14c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2v-7h-2v7zM14,3v2h3.59l-9.83,9.83 1.41,1.41L19,6.41V10h2V3h-7z",
)

private fun materialSymbol(name: String, path: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
    .build()
