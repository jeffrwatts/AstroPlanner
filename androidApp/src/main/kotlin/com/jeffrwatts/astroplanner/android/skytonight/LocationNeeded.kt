package com.jeffrwatts.astroplanner.android.skytonight

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.ui.EmptyState
import com.jeffrwatts.astroplanner.android.ui.EmptyStateButton
import com.jeffrwatts.astroplanner.android.ui.EmptyStateOutlinedButton
import com.jeffrwatts.astroplanner.tools.LocationStatus

/**
 * The Objects tab before the app knows where the user is: what the tab does, and the two ways to
 * tell it. [blocked]: Android won't show the permission prompt again, so the first button opens
 * the app's page in Settings instead.
 */
@Composable
fun LocationNeeded(status: LocationStatus, blocked: Boolean, onUseMyLocation: () -> Unit, onChoosePlace: () -> Unit) {
    EmptyState(
        title = stringResource(R.string.sky_where_title),
        body = stringResource(R.string.sky_where_body),
        icon = Icons.Filled.LocationOn,
    ) {
        if (status == LocationStatus.Locating) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            Hint(stringResource(R.string.location_locating))
        }
        EmptyStateButton(
            stringResource(if (blocked) R.string.sky_turn_on_location else R.string.sky_use_my_location),
            onUseMyLocation,
            Modifier.padding(top = 8.dp),
        )
        EmptyStateOutlinedButton(stringResource(R.string.sky_choose_place), onChoosePlace)
        Hint(
            stringResource(
                when {
                    blocked -> R.string.sky_location_off
                    status == LocationStatus.Unavailable -> R.string.sky_location_not_found
                    else -> R.string.sky_precise_hint
                },
            ),
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

/** What "Use my location" does, and whether the system prompt is still available. */
class LocationRequest(val blocked: Boolean, val onUseMyLocation: () -> Unit)

/**
 * The location permission flow behind "Use my location": with access, [onGranted] reads a
 * position; without it, the system prompt; once Android stops showing the prompt (the user
 * declined it), the app's page in Settings, and on returning with access turned on, [onGranted].
 */
@Composable
fun rememberLocationRequest(onGranted: () -> Unit, onDenied: () -> Unit): LocationRequest {
    val context = LocalContext.current
    var blocked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        // Android shows Precise and Approximate choices; either one lets the app read a position.
        if (grants.values.any { it }) {
            onGranted()
        } else {
            onDenied()
            val activity = context.findActivity()
            blocked = activity != null && LOCATION_PERMISSIONS.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        }
    }
    LifecycleResumeEffect(blocked) {
        if (blocked && context.hasLocationPermission()) {
            blocked = false
            onGranted()
        }
        onPauseOrDispose {}
    }
    return LocationRequest(blocked) {
        when {
            context.hasLocationPermission() -> onGranted()
            blocked -> context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
            else -> launcher.launch(LOCATION_PERMISSIONS)
        }
    }
}

private val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

private fun Context.hasLocationPermission() =
    LOCATION_PERMISSIONS.any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
