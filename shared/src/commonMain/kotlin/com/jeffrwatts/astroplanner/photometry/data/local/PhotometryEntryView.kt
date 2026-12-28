package com.jeffrwatts.astroplanner.photometry.data.local

import androidx.room.DatabaseView

/**
 * Everything the Photometry tab can show (ADR 0038): the index's entries, and the campaign stars that
 * aren't in it ([com.jeffrwatts.astroplanner.campaigns.data.local.CampaignStarEntity]), as variables
 * without an ephemeris. The tab's queries read this rather than `photometry_index`, so a star added
 * from a campaign is listed, searched and opened like any other. Same columns as [PhotometryIndexEntity].
 */
@DatabaseView(
    viewName = "photometry_entries",
    value = """SELECT targetId, kind, displayName, searchKey, raHours, decDegrees, frameArcmin, vsxOid, variableType,
                      magnitudeBright, magnitudeFaint, magnitudeBand, periodDays, periodUncertaintyDays, epochHjd, epochKind
               FROM photometry_index
               UNION ALL
               SELECT targetId, 'variable', displayName, searchKey, raHours, decDegrees, 30, vsxOid, variableType,
                      magnitudeBright, magnitudeFaint, magnitudeBand, NULL, NULL, NULL, NULL
               FROM campaign_stars WHERE targetId NOT IN (SELECT targetId FROM photometry_index)""",
)
internal data class PhotometryEntryView(
    val targetId: String,
    val kind: String,
    val displayName: String,
    val searchKey: String,
    val raHours: Double,
    val decDegrees: Double,
    val frameArcmin: Int,
    val vsxOid: Long?,
    val variableType: String?,
    val magnitudeBright: Double?,
    val magnitudeFaint: Double?,
    val magnitudeBand: String?,
    val periodDays: Double?,
    val periodUncertaintyDays: Double?,
    val epochHjd: Double?,
    val epochKind: String?,
)
