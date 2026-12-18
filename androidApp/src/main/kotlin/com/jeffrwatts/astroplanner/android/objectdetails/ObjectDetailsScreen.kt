package com.jeffrwatts.astroplanner.android.objectdetails

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.android.theme.SkyColors
import com.jeffrwatts.astroplanner.android.ui.CLOCK
import com.jeffrwatts.astroplanner.android.ui.DATE
import com.jeffrwatts.astroplanner.android.ui.DAY_TIME
import com.jeffrwatts.astroplanner.android.ui.at
import com.jeffrwatts.astroplanner.android.ui.compassPoint
import com.jeffrwatts.astroplanner.android.ui.moonText
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.core.format.formatDeclination
import com.jeffrwatts.astroplanner.core.format.formatRightAscension
import com.jeffrwatts.astroplanner.objectdetails.ComputeObjectNightUseCase
import com.jeffrwatts.astroplanner.objectdetails.Coordinates
import com.jeffrwatts.astroplanner.objectdetails.ObjectDetailsUiState
import com.jeffrwatts.astroplanner.objectdetails.ObjectDetailsViewModel
import com.jeffrwatts.astroplanner.objectdetails.ObjectNight
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.time.Instant

@Composable
fun ObjectDetailsRoute(
    objectId: String,
    time: Instant,
    onBack: () -> Unit,
    viewModel: ObjectDetailsViewModel = koinViewModel { parametersOf(objectId, time) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ObjectDetailsScreen(uiState, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObjectDetailsScreen(uiState: ObjectDetailsUiState, onBack: () -> Unit) {
    val zone = uiState.timeZoneId?.let(ZoneId::of) ?: ZoneId.systemDefault()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        if (uiState.notFound) {
            Message(stringResource(R.string.details_not_found), Modifier.padding(padding))
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            uiState.imageUrl?.let { url ->
                AsyncImage(
                    model = url,
                    contentDescription = stringResource(R.string.details_photo, uiState.name),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                )
            }
            Details(uiState, zone)
        }
    }
}

@Composable
private fun Details(uiState: ObjectDetailsUiState, zone: ZoneId) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOfNotNull(uiState.catalogId, uiState.description).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        uiState.coordinates?.let { CoordinatesText(it) }

        val night = uiState.night
        if (night == null) {
            if (uiState.needsLocation) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.sky_needs_location), style = MaterialTheme.typography.bodyLarge)
            }
            return@Column
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        NightSummary(uiState, night, zone)
        Spacer(Modifier.height(8.dp))
        NightAltitudeChart(
            night = night,
            zone = zone,
            shownTime = uiState.time,
            description = stringResource(R.string.details_chart_description, uiState.name),
            modifier = Modifier.fillMaxWidth().height(260.dp),
        )
        Legend(uiState.name)
    }
}

@Composable
private fun CoordinatesText(coordinates: Coordinates) {
    Text(
        stringResource(
            R.string.details_coordinates,
            formatRightAscension(coordinates.rightAscensionHours),
            formatDeclination(coordinates.declinationDegrees),
        ),
        style = MaterialTheme.typography.bodyLarge,
    )
    Text(
        stringResource(if (coordinates.isJ2000) R.string.details_j2000 else R.string.details_of_date),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun NightSummary(uiState: ObjectDetailsUiState, night: ObjectNight, zone: ZoneId) {
    val title = night.night?.let { stringResource(R.string.details_night_of, it.darkStart.at(zone).format(DATE)) }
        ?: stringResource(R.string.sky_no_dark)
    Text(title, style = MaterialTheme.typography.titleLarge)
    night.night?.let {
        Text(stringResource(R.string.sky_dark, it.darkStart.at(zone).format(CLOCK), it.darkEnd.at(zone).format(CLOCK)), style = MaterialTheme.typography.bodyLarge)
    }
    Text(moonText(night.moon, zone), style = MaterialTheme.typography.bodyLarge)
    val events = listOfNotNull(
        night.rise?.let { stringResource(R.string.sky_rises, it.at(zone).format(CLOCK)) },
        stringResource(R.string.details_transit, night.transit.at(zone).format(CLOCK), night.transitAltitudeDegrees.roundToInt()),
        night.set?.let { stringResource(R.string.sky_sets, it.at(zone).format(CLOCK)) },
    )
    Text(events.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
    uiState.time?.let { time ->
        val position = night.position
        Text(
            stringResource(
                R.string.details_position_at,
                time.at(zone).format(DAY_TIME),
                position.altitudeDegrees.roundToInt(),
                position.azimuthDegrees.roundToInt(),
                compassPoint(position.azimuthDegrees),
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun Legend(name: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem(SkyColors.ObjectTrack, name)
        LegendItem(SkyColors.MoonTrack, stringResource(R.string.details_moon))
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 20.dp, height = 4.dp).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

@Preview
@Composable
private fun ObjectDetailsPreview() {
    val time = Instant.parse("2025-01-02T08:00:00Z")
    val night = ComputeObjectNightUseCase()(SkyTarget.Fixed(5.5881, -5.3911), GeoLocation(19.8207, -155.4681, 4205.0), time)
    AstroPlannerTheme {
        ObjectDetailsScreen(
            ObjectDetailsUiState(
                name = "Orion Nebula",
                catalogId = "m42",
                description = "Emission Nebula · Orion (Ori)",
                coordinates = Coordinates(5.5881, -5.3911, isJ2000 = true),
                timeZoneId = "Pacific/Honolulu",
                time = time,
                night = night,
            ),
            onBack = {},
        )
    }
}
