package com.jeffrwatts.astroplanner.campaigns.data

import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignEntity
import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignStarEntity
import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignTargetEntity
import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignWithCount
import com.jeffrwatts.astroplanner.campaigns.data.network.NetworkCampaign
import com.jeffrwatts.astroplanner.campaigns.data.network.NetworkCampaignTarget
import com.jeffrwatts.astroplanner.campaigns.model.CampaignSummary
import com.jeffrwatts.astroplanner.photometry.model.variableSearchKey
import kotlinx.datetime.LocalDate

internal fun NetworkCampaign.toEntity(position: Int) = CampaignEntity(
    campaignId = id, title = title, abstract = abstract, startDate = startDate, endDate = endDate,
    requestedDataTypes = requestedDataTypes, forumUrl = forumUrl, position = position,
)

internal fun NetworkCampaign.targetEntities() = targets.mapIndexed { i, t -> CampaignTargetEntity(id, i, t.name, t.id?.takeIf { t.isUsable() }) }

/** A target the app can add: an id and a position. */
internal fun NetworkCampaignTarget.isUsable() = id != null && raHours != null && decDegrees != null

/** The star's row for the tab, for a usable target outside the index; index stars come from the index. */
internal fun NetworkCampaignTarget.toStarEntity(): CampaignStarEntity? {
    if (!isUsable() || inIndex == true) return null
    val name = vsxName ?: name
    return CampaignStarEntity(
        targetId = id!!, displayName = name, searchKey = variableSearchKey(name),
        raHours = raHours!!, decDegrees = decDegrees!!, vsxOid = vsxOid, variableType = variableType,
        magnitudeBright = magnitudeBright, magnitudeFaint = magnitudeFaint, magnitudeBand = magnitudeBand,
    )
}

internal fun CampaignWithCount.toDomain() = CampaignSummary(
    id = campaign.campaignId, title = campaign.title,
    startDate = LocalDate.parse(campaign.startDate), endDate = campaign.endDate?.let(LocalDate::parse),
    requestedDataTypes = campaign.requestedDataTypes, targetCount = targetCount,
)
