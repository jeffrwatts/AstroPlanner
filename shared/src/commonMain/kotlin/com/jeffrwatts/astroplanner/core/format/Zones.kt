package com.jeffrwatts.astroplanner.core.format

import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/**
 * True when the site's [zone] and the phone's [phoneZone] are on different clocks at [time], so a
 * time shown in the site's zone needs the zone's name beside it (planning for Mauna Kea from
 * Seattle). Compares offsets, not ids: "America/Los_Angeles" and "US/Pacific" read the same.
 */
fun differsFromPhoneZone(time: Instant, zone: TimeZone, phoneZone: TimeZone): Boolean =
    zone.offsetAt(time) != phoneZone.offsetAt(time)
