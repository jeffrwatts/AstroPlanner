package com.jeffrwatts.astroplanner.campaigns.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryIndexEntity
import kotlinx.coroutines.flow.Flow

/**
 * AAVSO's current photometry campaigns (ADR 0038; backend `specs/photometry-campaigns-v1.md`). A
 * cache, replaced whole when a new file is downloaded.
 */
@Entity(tableName = "campaigns")
internal data class CampaignEntity(
    /** AAVSO's campaign number. */
    @PrimaryKey val campaignId: Int,
    val title: String,
    val abstract: String,
    /** ISO dates. */
    val startDate: String,
    val endDate: String?,
    val requestedDataTypes: String,
    val forumUrl: String?,
    /** The file's order: newest first. */
    val position: Int,
)

/** A campaign's target, in the campaign's order. Replaced with its campaign. */
@Entity(
    tableName = "campaign_targets",
    primaryKeys = ["campaignId", "position"],
    foreignKeys = [ForeignKey(CampaignEntity::class, ["campaignId"], ["campaignId"], onDelete = ForeignKey.CASCADE)],
)
internal data class CampaignTargetEntity(
    val campaignId: Int,
    val position: Int,
    /** As the campaign writes it. */
    val name: String,
    /** `vsx<oid>`; null when the backend couldn't resolve the name. */
    val targetId: String?,
)

/**
 * A resolved campaign star that isn't in the photometry index, so the tab can list it (through
 * `photometry_entries`). Rows of stars the user added are kept when campaigns are replaced, so an
 * ended campaign never takes a star off the tab.
 */
@Entity(tableName = "campaign_stars")
internal data class CampaignStarEntity(
    @PrimaryKey val targetId: String,
    /** VSX's name. */
    val displayName: String,
    /** [displayName] normalised for matching (see `variableSearchKey`). */
    val searchKey: String,
    val raHours: Double,
    val decDegrees: Double,
    val vsxOid: Long?,
    val variableType: String?,
    val magnitudeBright: Double?,
    val magnitudeFaint: Double?,
    val magnitudeBand: String?,
)

/** When the campaigns file was downloaded, and AAVSO asked; one row. */
@Entity(tableName = "campaigns_info")
internal data class CampaignsInfoEntity(
    @PrimaryKey val id: Int = 0,
    /** When the backend asked AAVSO (ISO instant). */
    val fetchedAt: String,
    val downloadedAtEpochMillis: Long,
)

/** A campaign with how many targets it lists. */
internal data class CampaignWithCount(
    @androidx.room.Embedded val campaign: CampaignEntity,
    val targetCount: Int,
)

@Dao
internal interface CampaignDao {
    @Query(
        """SELECT c.*, (SELECT COUNT(*) FROM campaign_targets t WHERE t.campaignId = c.campaignId) AS targetCount
           FROM campaigns c ORDER BY c.position""",
    )
    fun observeCampaigns(): Flow<List<CampaignWithCount>>

    @Query("SELECT * FROM campaigns WHERE campaignId = :campaignId")
    fun observeCampaign(campaignId: Int): Flow<CampaignEntity?>

    @Query("SELECT * FROM campaign_targets WHERE campaignId = :campaignId ORDER BY position")
    fun observeTargets(campaignId: Int): Flow<List<CampaignTargetEntity>>

    /** Every resolved target with its campaign, to say which campaigns ask for a star. */
    @Query("SELECT * FROM campaign_targets ORDER BY campaignId, position")
    fun observeAllTargets(): Flow<List<CampaignTargetEntity>>

    @Query("SELECT * FROM campaign_targets WHERE targetId IS NOT NULL ORDER BY campaignId")
    fun observeResolvedTargets(): Flow<List<CampaignTargetEntity>>

    /** The tab's entries for [ids]: index stars and campaign stars alike. */
    @Query("SELECT * FROM photometry_entries WHERE targetId IN (:ids)")
    suspend fun entries(ids: List<String>): List<PhotometryIndexEntity>

    @Query("SELECT * FROM campaigns_info WHERE id = 0")
    suspend fun info(): CampaignsInfoEntity?

    @Query("SELECT COUNT(*) FROM campaigns")
    suspend fun campaignCount(): Int

    @Query("DELETE FROM campaigns")
    suspend fun deleteCampaigns()

    /** Campaign stars no one added; added ones stay, so the tab keeps them. */
    @Query("DELETE FROM campaign_stars WHERE targetId NOT IN (SELECT targetId FROM added_targets)")
    suspend fun deleteUnaddedStars()

    @Insert
    suspend fun insertCampaigns(campaigns: List<CampaignEntity>)

    @Insert
    suspend fun insertTargets(targets: List<CampaignTargetEntity>)

    /** A star already kept for the tab gets the file's newer details. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStars(stars: List<CampaignStarEntity>)

    @Upsert
    suspend fun upsertInfo(info: CampaignsInfoEntity)

    /** Swaps the campaigns atomically, so a screen never sees a partial list. Added stars are kept. */
    @Transaction
    suspend fun replaceCampaigns(
        campaigns: List<CampaignEntity>,
        targets: List<CampaignTargetEntity>,
        stars: List<CampaignStarEntity>,
        info: CampaignsInfoEntity,
    ) {
        deleteCampaigns()
        deleteUnaddedStars()
        insertStars(stars)
        insertCampaigns(campaigns)
        insertTargets(targets)
        upsertInfo(info)
    }
}
