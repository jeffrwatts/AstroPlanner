package com.jeffrwatts.astroplanner.android.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.astro.MoonPhase
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.skytonight.SkyObject
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind

private const val MOON_SCALE = 0.85f

/**
 * A list thumbnail: the object's photo when there is one, otherwise a drawn picture for its type
 * (also shown while the photo loads or if it fails), and the current phase for the Moon.
 * Decorative: the row's text names the object.
 */
@Composable
fun ObjectThumbnail(item: SkyObject, thumbnailUrl: String?, moonPhase: MoonPhase?, modifier: Modifier = Modifier) {
    val shaped = modifier.clip(RoundedCornerShape(8.dp))
    if (item.kind == SkyObjectKind.MOON && moonPhase != null) {
        // A filled disc looks bigger than a clipped square photo of the same size, so draw it
        // smaller inside the same slot; row height and alignment stay unchanged.
        Box(modifier, contentAlignment = Alignment.Center) {
            MoonPhaseIcon(moonPhase, Modifier.fillMaxSize(MOON_SCALE))
        }
        return
    }
    val fallback = painterResource(defaultPicture(item.kind, item.deepSkyType))
    if (thumbnailUrl != null) {
        AsyncImage(
            model = thumbnailUrl,
            contentDescription = null,
            placeholder = fallback,
            error = fallback,
            contentScale = ContentScale.Crop,
            modifier = shaped,
        )
    } else {
        Image(fallback, contentDescription = null, contentScale = ContentScale.Crop, modifier = shaped)
    }
}

/** The drawn picture for an object without a photo, by kind and, for deep-sky objects, type. */
@DrawableRes
fun defaultPicture(kind: SkyObjectKind, deepSkyType: ObjectType?): Int = when (kind) {
    SkyObjectKind.PLANET, SkyObjectKind.MOON -> R.drawable.ic_default_planet
    SkyObjectKind.DEEP_SKY -> when (deepSkyType) {
        ObjectType.GALAXY -> R.drawable.ic_default_galaxy
        ObjectType.NEBULA -> R.drawable.ic_default_nebula
        ObjectType.CLUSTER -> R.drawable.ic_default_cluster
        ObjectType.STAR, ObjectType.OTHER, null -> R.drawable.ic_default_star
        ObjectType.VARIABLE_STAR -> R.drawable.ic_default_variable_star
        ObjectType.STANDARD_FIELD -> R.drawable.ic_default_star_field
    }
}
