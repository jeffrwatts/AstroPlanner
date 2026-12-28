package com.jeffrwatts.astroplanner.campaigns.model

import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import kotlinx.datetime.LocalDate

/** An AAVSO Observing Campaign that asks for photometry, as the campaign list shows it. */
data class CampaignSummary(
    /** AAVSO's campaign number. */
    val id: Int,
    val title: String,
    val startDate: LocalDate,
    /** Null for an open-ended campaign. */
    val endDate: LocalDate?,
    /** As AAVSO writes it: "Photometry", "Photometry, Spectroscopy". */
    val requestedDataTypes: String,
    val targetCount: Int,
)

/** A campaign with its abstract and targets, as its own page shows it. */
data class Campaign(
    val id: Int,
    val title: String,
    /** Plain text; can be long. */
    val abstract: String,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val requestedDataTypes: String,
    /** The AAVSO forum thread: cadence, filters and updates are there. */
    val forumUrl: String?,
    val targets: List<CampaignTarget>,
)

/**
 * A campaign's target: [target] is the star the user can add, absent when the name couldn't be
 * resolved. A campaign star outside the index has no ephemeris.
 */
data class CampaignTarget(
    /** As the campaign writes it, which may differ from the star's VSX name. */
    val name: String,
    val target: PhotometryTarget?,
)
