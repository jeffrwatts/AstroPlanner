package com.jeffrwatts.astroplanner.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.theme.SkyColors
import com.jeffrwatts.astroplanner.astro.SkyPosition
import com.jeffrwatts.astroplanner.core.format.compassPoint
import com.jeffrwatts.astroplanner.core.format.differsFromPhoneZone
import com.jeffrwatts.astroplanner.core.format.wholeAzimuth
import com.jeffrwatts.astroplanner.site.SiteChoiceUiState
import com.jeffrwatts.astroplanner.skytonight.NightView
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinTimeZone
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.roundToInt
import kotlin.time.Instant

/** The events the date, time and Moon header sends up; the same on Sky, Photometry and Plan. */
data class NightHeaderActions(
    val onShiftNights: (Int) -> Unit = {},
    val onScrubNight: (Float) -> Unit = {},
    val onShowTonight: () -> Unit = {},
    val onReturnToNow: () -> Unit = {},
)

/**
 * Where and when, kept compact and the same on every planning tab: the observing site, which opens
 * [SiteSheet]; ◀ date ▶ with a Tonight / Live / Now chip; the Moon for the night; and the
 * dusk-to-dawn slider with the time shown. Site and time are app-wide, so a change on one tab
 * shows on all.
 */
@Composable
fun NightHeader(
    view: NightView,
    zone: ZoneId,
    actions: NightHeaderActions,
    onPickDate: () -> Unit,
    site: SiteChoiceUiState? = null,
    siteActions: SiteChoiceActions = SiteChoiceActions(),
) {
    val time = view.time
    val night = view.night
    val progress = view.nightProgress
    var choosingSite by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, bottom = 8.dp)) {
        if (site != null) {
            SiteLine(site.siteName ?: stringResource(R.string.sky_current_location)) { choosingSite = true }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { actions.onShiftNights(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.sky_previous_night))
            }
            Text(
                view.eveningDate(zone.toKotlinTimeZone()).toJavaLocalDate().format(DATE),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(onClickLabel = stringResource(R.string.sky_pick_date), onClick = onPickDate)
                    .wrapContentHeight(),
            )
            IconButton(onClick = { actions.onShiftNights(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.sky_next_night))
            }
            when {
                !view.isLive -> ModeChip(stringResource(R.string.sky_now), selected = false, onClick = actions.onReturnToNow)
                progress != null -> ModeChip(stringResource(R.string.sky_live), selected = true, onClick = {})
                night != null -> ModeChip(stringResource(R.string.sky_tonight), selected = false, onClick = actions.onShowTonight)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
            MoonPhaseIcon(view.moon.phase, Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(moonText(view.moon, zone), style = MaterialTheme.typography.bodyLarge)
        }
        when {
            night == null ->
                Text(stringResource(R.string.sky_no_dark), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
            // At night and while planning: dusk, the slider, dawn, then the time shown. By day,
            // live, there is no slider; Tonight brings it up.
            progress != null || !view.isLive -> {
                val timeText = shownTime(time, zone)
                // At large font settings the labels would leave no room for the slider, so the
                // time moves to its own line above it.
                val largeText = LocalDensity.current.fontScale >= 1.5f
                if (largeText) {
                    Text(timeText, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp, top = 4.dp))
                }
                Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(night.darkStart.at(zone).format(CLOCK), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = progress ?: 0f,
                        onValueChange = actions.onScrubNight,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp).semantics { contentDescription = timeText },
                    )
                    Text(night.darkEnd.at(zone).format(CLOCK), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!largeText) {
                        // A fixed width, that of the widest time ("12:00 AM"), so the slider
                        // does not shift as the time changes.
                        val style = MaterialTheme.typography.titleMedium
                        val widest = timeText.replace(Regex("^\\d{1,2}:\\d{2}"), "12:00")
                        val width = with(LocalDensity.current) { rememberTextMeasurer().measure(widest, style).size.width.toDp() }
                        Text(
                            timeText,
                            style = style,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 12.dp).width(width + 2.dp),
                        )
                    }
                }
            }
        }
    }
    if (site != null && choosingSite) {
        SiteSheet(
            uiState = site,
            onDismiss = { choosingSite = false },
            onSelectSite = { choosingSite = false; siteActions.onSelectSite(it) },
            onSelectDeviceLocation = { choosingSite = false; siteActions.onSelectDeviceLocation() },
            onOpenSites = { choosingSite = false; siteActions.onManageSites() },
        )
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightDatePicker(initial: java.time.LocalDate, onConfirm: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // The picker works in UTC midnights; only the calendar date is used.
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis ?: return@TextButton onDismiss()
                val date = java.time.Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                onConfirm(LocalDate(date.year, date.monthValue, date.dayOfMonth))
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) { DatePicker(state = state) }
}

/**
 * The time shown, in the site's zone: "8:18 PM", with the zone when it differs from the phone's
 * (planning for Mauna Kea from Seattle). No weekday past midnight: AM already says it, and a
 * label that changes width would move the slider.
 */
private fun shownTime(time: Instant, zone: ZoneId): String {
    val local = time.at(zone)
    val otherZone = differsFromPhoneZone(time, zone.toKotlinTimeZone(), ZoneId.systemDefault().toKotlinTimeZone())
    return if (otherZone) "${local.format(CLOCK)} ${local.format(ZONE)}" else local.format(CLOCK)
}

/** "Alt 34° ▲", the marker green when rising and orange when setting. */
@Composable
fun AltitudeText(position: SkyPosition) {
    val direction = stringResource(if (position.isRising) R.string.sky_rising else R.string.sky_setting)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "${position.altitudeDegrees.roundToInt()}°, $direction"
        },
    ) {
        Text(
            stringResource(R.string.sky_altitude, position.altitudeDegrees.roundToInt().toString()),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            if (position.isRising) " ▲" else " ▼",
            style = MaterialTheme.typography.titleMedium,
            color = if (position.isRising) SkyColors.Rising else SkyColors.Setting,
        )
    }
}

@Composable
fun AzimuthText(position: SkyPosition) {
    Text(
        stringResource(R.string.sky_azimuth, wholeAzimuth(position.azimuthDegrees).toString(), compassPoint(position.azimuthDegrees)),
        style = MaterialTheme.typography.bodyMedium,
    )
}
