package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DashBeatDao {

    // --- Driver Profiles ---
    @Transaction
    @Query("SELECT * FROM driver_profiles ORDER BY createdAt ASC")
    fun observeProfilesWithPlaylists(): Flow<List<ProfileWithPlaylists>>

    @Query("SELECT COUNT(*) FROM driver_profiles")
    suspend fun getProfileCount(): Int

    @Query("SELECT * FROM driver_profiles WHERE id = :profileId LIMIT 1")
    suspend fun getProfileById(profileId: Long): DriverProfileEntity?

    @Query("SELECT * FROM driver_profiles ORDER BY createdAt ASC")
    suspend fun getAllProfilesSnapshot(): List<DriverProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: DriverProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: DriverProfileEntity)

    @Delete
    suspend fun deleteProfile(profile: DriverProfileEntity)

    @Query("DELETE FROM driver_profiles WHERE isDefaultProfile = 1")
    suspend fun deleteAllDefaultProfiles()

    // --- Bluetooth Trigger Rules ---
    @Query("SELECT * FROM bluetooth_rules ORDER BY priority DESC, createdAt ASC")
    fun observeBluetoothRules(): Flow<List<BluetoothTriggerRuleEntity>>

    @Query("SELECT * FROM bluetooth_rules ORDER BY priority DESC, createdAt ASC")
    suspend fun getBluetoothRulesSnapshot(): List<BluetoothTriggerRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBluetoothRule(rule: BluetoothTriggerRuleEntity): Long

    @Update
    suspend fun updateBluetoothRule(rule: BluetoothTriggerRuleEntity)

    @Query("DELETE FROM bluetooth_rules WHERE id = :ruleId")
    suspend fun deleteBluetoothRuleById(ruleId: Long)

    @Query("DELETE FROM bluetooth_rules WHERE profileId = :profileId")
    suspend fun deleteBluetoothRulesForProfile(profileId: Long)

    @Query("UPDATE bluetooth_rules SET lastTriggeredAt = :timestamp WHERE id = :ruleId")
    suspend fun markBluetoothRuleTriggered(ruleId: Long, timestamp: Long)

    // --- Tracks ---
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAllTracksSnapshot(): List<TrackEntity>

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC LIMIT :limit")
    suspend fun getFirstTracksChunk(limit: Int): List<TrackEntity>

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun getTracksCount(): Int

    @Query("SELECT * FROM tracks WHERE uri = :uri LIMIT 1")
    suspend fun getTrackByUri(uri: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE relativePath = :relativePath LIMIT 1")
    suspend fun getTrackByRelativePath(relativePath: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun getTracksByIds(ids: List<Long>): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTracksIgnore(tracks: List<TrackEntity>): List<Long>

    @Update
    suspend fun updateTracks(tracks: List<TrackEntity>)

    @Transaction
    suspend fun upsertTracksBatched(tracks: List<TrackEntity>): List<TrackEntity> {
        if (tracks.isEmpty()) return emptyList()
        val result = ArrayList<TrackEntity>(tracks.size)
        for (chunk in tracks.chunked(100)) {
            val insertedIds = insertTracksIgnore(chunk)
            val toUpdate = mutableListOf<TrackEntity>()
            chunk.forEachIndexed { index, track ->
                val rowId = insertedIds[index]
                if (rowId != -1L) {
                    result.add(track.copy(id = rowId))
                } else {
                    val existing = getTrackByUri(track.uri)
                        ?: track.relativePath.takeIf { it.isNotBlank() }?.let { getTrackByRelativePath(it) }
                    if (existing != null) {
                        val updated = track.copy(
                            id = existing.id,
                            genre = track.genre ?: existing.genre,
                            releaseYear = track.releaseYear ?: existing.releaseYear,
                            bpm = track.bpm ?: existing.bpm,
                            replayGainDb = track.replayGainDb ?: existing.replayGainDb,
                            dateAdded = existing.dateAdded
                        )
                        toUpdate.add(updated)
                        result.add(updated)
                    }
                }
            }
            if (toUpdate.isNotEmpty()) {
                updateTracks(toUpdate)
            }
        }
        return result
    }

    @Query("DELETE FROM tracks WHERE sourceLabel = :sourceLabel")
    suspend fun deleteTracksBySource(sourceLabel: String)

    @Query("UPDATE tracks SET durationMs = :durationMs WHERE id = :trackId AND durationMs <= 0")
    suspend fun updateTrackDurationIfZero(trackId: Long, durationMs: Long)

    // --- Playlists ---
    @Transaction
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylistsWithTracks(): Flow<List<PlaylistWithTracks>>

    @Transaction
    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistWithTracks(playlistId: Long): PlaylistWithTracks?

    @Query("SELECT * FROM playlists WHERE sourceTreeUri = :treeUri LIMIT 1")
    suspend fun getPlaylistByTreeUri(treeUri: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE name = :name LIMIT 1")
    suspend fun getPlaylistByName(name: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTrackRefs(refs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxSortOrder(playlistId: Long): Int

    @Transaction
    suspend fun replacePlaylistTracks(playlistId: Long, trackIds: List<Long>) {
        clearPlaylistTracks(playlistId)
        val refs = trackIds.mapIndexed { idx, tid ->
            PlaylistTrackCrossRef(playlistId = playlistId, trackId = tid, sortOrder = idx)
        }
        for (chunk in refs.chunked(100)) {
            insertPlaylistTrackRefs(chunk)
        }
    }

    @Transaction
    suspend fun appendTracksToPlaylist(playlistId: Long, trackIds: List<Long>) {
        var nextOrder = getMaxSortOrder(playlistId) + 1
        val refs = trackIds.map { tid ->
            PlaylistTrackCrossRef(playlistId = playlistId, trackId = tid, sortOrder = nextOrder++)
        }
        insertPlaylistTrackRefs(refs)
    }

    // --- Profile <-> Playlist Bindings ---
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun bindPlaylistToProfile(ref: ProfilePlaylistCrossRef)

    @Query("DELETE FROM profile_playlists WHERE profileId = :profileId AND playlistId = :playlistId")
    suspend fun unbindPlaylistFromProfile(profileId: Long, playlistId: Long)

    @Query("DELETE FROM profile_playlists WHERE profileId = :profileId")
    suspend fun clearProfilePlaylistBindings(profileId: Long)

    @Transaction
    suspend fun setProfileBoundPlaylists(profileId: Long, playlistIds: List<Long>) {
        clearProfilePlaylistBindings(profileId)
        playlistIds.forEach { pid ->
            bindPlaylistToProfile(ProfilePlaylistCrossRef(profileId = profileId, playlistId = pid))
        }
    }

    @Query("UPDATE bluetooth_rules SET profileId = :toProfileId WHERE profileId = :fromProfileId")
    suspend fun reassignBluetoothRules(fromProfileId: Long, toProfileId: Long)

    @Query("SELECT playlistId FROM profile_playlists WHERE profileId = :profileId")
    suspend fun getBoundPlaylistIdsSnapshot(profileId: Long): List<Long>

    @Query("DELETE FROM profile_playlists WHERE playlistId = :playlistId")
    suspend fun clearPlaylistBindingsForAllProfiles(playlistId: Long)

    // --- Profile <-> Folder Ownership ---
    @Query("SELECT * FROM profile_folder_ownership ORDER BY createdAt ASC")
    fun observeAllFolderOwnerships(): Flow<List<ProfileFolderOwnershipEntity>>

    @Query("SELECT * FROM profile_folder_ownership ORDER BY createdAt ASC")
    suspend fun getFolderOwnershipsSnapshot(): List<ProfileFolderOwnershipEntity>

    @Query("SELECT * FROM profile_folder_ownership WHERE folderKey = :folderKey ORDER BY createdAt ASC")
    suspend fun getFolderOwnershipsByKey(folderKey: String): List<ProfileFolderOwnershipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolderOwnership(ownership: ProfileFolderOwnershipEntity): Long

    @Query("DELETE FROM profile_folder_ownership WHERE profileId = :profileId AND folderKey = :folderKey")
    suspend fun deleteFolderOwnership(profileId: Long, folderKey: String)

    @Query("DELETE FROM profile_folder_ownership WHERE folderKey = :folderKey")
    suspend fun deleteFolderOwnershipByKey(folderKey: String)

    @Query("DELETE FROM profile_folder_ownership WHERE profileId = :profileId")
    suspend fun deleteFolderOwnershipsForProfile(profileId: Long)

    @Transaction
    suspend fun observeAndGetPlaylistsSnapshot(): List<PlaylistWithTracks> = getPlaylistsWithTracksSnapshot()

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    suspend fun getPlaylistsWithTracksSnapshot(): List<PlaylistWithTracks>

    // --- Profile Favorites ---
    @Query("SELECT trackId FROM profile_favorites WHERE profileId = :profileId ORDER BY addedAt DESC")
    fun observeFavoriteTrackIds(profileId: Long): Flow<List<Long>>

    @Query("SELECT trackId FROM profile_favorites WHERE profileId = :profileId")
    suspend fun getFavoriteTrackIdsSnapshot(profileId: Long): List<Long>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN profile_favorites pf ON t.id = pf.trackId
        WHERE pf.profileId = :profileId
        ORDER BY pf.addedAt DESC
        """
    )
    fun observeFavoriteTracks(profileId: Long): Flow<List<TrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(ref: ProfileFavoriteCrossRef)

    @Query("DELETE FROM profile_favorites WHERE profileId = :profileId AND trackId = :trackId")
    suspend fun removeFavorite(profileId: Long, trackId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM profile_favorites WHERE profileId = :profileId AND trackId = :trackId)")
    suspend fun isFavorite(profileId: Long, trackId: Long): Boolean

    // --- Smart Shuffle & Track Telemetry ---
    @Query("SELECT * FROM track_telemetry WHERE trackId = :trackId LIMIT 1")
    suspend fun getTelemetryForTrack(trackId: Long): TrackTelemetryEntity?

    @Query("SELECT * FROM track_telemetry")
    fun observeAllTelemetry(): Flow<List<TrackTelemetryEntity>>

    @Query("SELECT COUNT(*) FROM track_telemetry WHERE userRating = -1")
    fun observeDislikedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tracks WHERE bpm IS NOT NULL OR genre IS NOT NULL OR releaseYear IS NOT NULL")
    fun observeAcousticTaggedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTelemetry(telemetry: TrackTelemetryEntity)

    @Query("SELECT COUNT(*) FROM tracks LEFT JOIN track_telemetry tt ON tracks.id = tt.trackId WHERE COALESCE(tt.userRating, 0) != -1")
    suspend fun countEligibleTracks(): Int

    @Query(
        """
        SELECT tracks.*,
               tt.trackId AS tt_trackId,
               tt.playCount AS tt_playCount,
               tt.skipCount AS tt_skipCount,
               tt.lastPlayedAt AS tt_lastPlayedAt,
               tt.lastCompletedAt AS tt_lastCompletedAt,
               tt.morningPlays AS tt_morningPlays,
               tt.afternoonPlays AS tt_afternoonPlays,
               tt.nightPlays AS tt_nightPlays,
               tt.highSpeedPlays AS tt_highSpeedPlays,
               tt.userRating AS tt_userRating
        FROM tracks
        LEFT JOIN track_telemetry tt ON tracks.id = tt.trackId
        WHERE COALESCE(tt.userRating, 0) != -1
          AND tracks.id NOT IN (:excludedIds)
          AND (:applyCooldown = 0 OR COALESCE(tt.lastPlayedAt, 0) = 0 OR tt.lastPlayedAt <= :cooldownCutoffMs)
        ORDER BY RANDOM()
        LIMIT :limit
        """
    )
    suspend fun getSmartShuffleCandidates(
        excludedIds: List<Long>,
        applyCooldown: Int,
        cooldownCutoffMs: Long,
        limit: Int = 60
    ): List<TrackCandidateRow>

    @Query(
        """
        SELECT tracks.*,
               tt.trackId AS tt_trackId,
               tt.playCount AS tt_playCount,
               tt.skipCount AS tt_skipCount,
               tt.lastPlayedAt AS tt_lastPlayedAt,
               tt.lastCompletedAt AS tt_lastCompletedAt,
               tt.morningPlays AS tt_morningPlays,
               tt.afternoonPlays AS tt_afternoonPlays,
               tt.nightPlays AS tt_nightPlays,
               tt.highSpeedPlays AS tt_highSpeedPlays,
               tt.userRating AS tt_userRating
        FROM tracks
        LEFT JOIN track_telemetry tt ON tracks.id = tt.trackId
        WHERE COALESCE(tt.userRating, 0) != -1
          AND tracks.id NOT IN (:excludedIds)
          AND (:applyCooldown = 0 OR COALESCE(tt.lastPlayedAt, 0) = 0 OR tt.lastPlayedAt <= :cooldownCutoffMs)
          AND (:genre IS NULL OR LOWER(COALESCE(tracks.genre, '')) = LOWER(:genre))
          AND (:minBpm IS NULL OR tracks.bpm IS NULL OR tracks.bpm BETWEEN :minBpm AND :maxBpm)
        ORDER BY RANDOM()
        LIMIT :limit
        """
    )
    suspend fun getVibeLockCandidates(
        excludedIds: List<Long>,
        applyCooldown: Int,
        cooldownCutoffMs: Long,
        genre: String?,
        minBpm: Int?,
        maxBpm: Int?,
        limit: Int = 60
    ): List<TrackCandidateRow>

    @Query(
        """
        SELECT tracks.*,
               tt.trackId AS tt_trackId,
               tt.playCount AS tt_playCount,
               tt.skipCount AS tt_skipCount,
               tt.lastPlayedAt AS tt_lastPlayedAt,
               tt.lastCompletedAt AS tt_lastCompletedAt,
               tt.morningPlays AS tt_morningPlays,
               tt.afternoonPlays AS tt_afternoonPlays,
               tt.nightPlays AS tt_nightPlays,
               tt.highSpeedPlays AS tt_highSpeedPlays,
               tt.userRating AS tt_userRating
        FROM tracks
        LEFT JOIN track_telemetry tt ON tracks.id = tt.trackId
        WHERE COALESCE(tt.userRating, 0) != -1
          AND tracks.id NOT IN (:excludedIds)
          AND (COALESCE(tt.playCount, 0) = 0 OR COALESCE(tt.lastPlayedAt, 0) <= :deepCutCutoffMs)
        ORDER BY RANDOM()
        LIMIT :limit
        """
    )
    suspend fun getForgottenGemsCandidates(
        excludedIds: List<Long>,
        deepCutCutoffMs: Long,
        limit: Int = 60
    ): List<TrackCandidateRow>

    @Query(
        """
        SELECT tracks.*,
               tt.trackId AS tt_trackId,
               tt.playCount AS tt_playCount,
               tt.skipCount AS tt_skipCount,
               tt.lastPlayedAt AS tt_lastPlayedAt,
               tt.lastCompletedAt AS tt_lastCompletedAt,
               tt.morningPlays AS tt_morningPlays,
               tt.afternoonPlays AS tt_afternoonPlays,
               tt.nightPlays AS tt_nightPlays,
               tt.highSpeedPlays AS tt_highSpeedPlays,
               tt.userRating AS tt_userRating
        FROM tracks
        INNER JOIN track_telemetry tt ON tracks.id = tt.trackId
        WHERE tt.userRating != -1
          AND tracks.id NOT IN (:excludedIds)
          AND tt.playCount >= 2
          AND tt.skipCount = 0
        ORDER BY tt.playCount DESC, RANDOM()
        LIMIT :limit
        """
    )
    suspend fun getCrowdPleaserCandidates(
        excludedIds: List<Long>,
        limit: Int = 60
    ): List<TrackCandidateRow>

    @Query("SELECT * FROM tracks WHERE genre IS NULL OR releaseYear IS NULL OR bpm IS NULL")
    suspend fun getTracksMissingAcousticMetadata(): List<TrackEntity>

    @Query("UPDATE track_telemetry SET lastPlayedAt = 0")
    suspend fun resetAllRecencyCooldowns()

    @Query(
        """
        SELECT tracks.*,
               tt.trackId AS tt_trackId,
               tt.playCount AS tt_playCount,
               tt.skipCount AS tt_skipCount,
               tt.lastPlayedAt AS tt_lastPlayedAt,
               tt.lastCompletedAt AS tt_lastCompletedAt,
               tt.morningPlays AS tt_morningPlays,
               tt.afternoonPlays AS tt_afternoonPlays,
               tt.nightPlays AS tt_nightPlays,
               tt.highSpeedPlays AS tt_highSpeedPlays,
               tt.userRating AS tt_userRating
        FROM tracks
        LEFT JOIN track_telemetry tt ON tracks.id = tt.trackId
        WHERE COALESCE(tt.userRating, 0) != -1
          AND tracks.id IN (:allowedIds)
          AND tracks.id NOT IN (:excludedIds)
        ORDER BY RANDOM()
        LIMIT :limit
        """
    )
    suspend fun getScopedSmartShuffleCandidates(
        allowedIds: List<Long>,
        excludedIds: List<Long>,
        limit: Int = 60
    ): List<TrackCandidateRow>

    @Query(
        """
        SELECT tracks.*,
               tt.trackId AS tt_trackId,
               tt.playCount AS tt_playCount,
               tt.skipCount AS tt_skipCount,
               tt.lastPlayedAt AS tt_lastPlayedAt,
               tt.lastCompletedAt AS tt_lastCompletedAt,
               tt.morningPlays AS tt_morningPlays,
               tt.afternoonPlays AS tt_afternoonPlays,
               tt.nightPlays AS tt_nightPlays,
               tt.highSpeedPlays AS tt_highSpeedPlays,
               tt.userRating AS tt_userRating
        FROM tracks
        LEFT JOIN track_telemetry tt ON tracks.id = tt.trackId
        WHERE COALESCE(tt.userRating, 0) != -1
          AND tracks.id IN (:allowedIds)
          AND tracks.id NOT IN (:excludedIds)
          AND (:applyCooldown = 0 OR COALESCE(tt.lastPlayedAt, 0) = 0 OR tt.lastPlayedAt <= :cooldownCutoffMs)
        ORDER BY RANDOM()
        LIMIT :limit
        """
    )
    suspend fun getScopedSmartShuffleCandidatesWithCooldown(
        allowedIds: List<Long>,
        excludedIds: List<Long>,
        applyCooldown: Int,
        cooldownCutoffMs: Long,
        limit: Int = 60
    ): List<TrackCandidateRow>

    @Query(
        """
        SELECT tracks.*,
               tt.trackId AS tt_trackId,
               tt.playCount AS tt_playCount,
               tt.skipCount AS tt_skipCount,
               tt.lastPlayedAt AS tt_lastPlayedAt,
               tt.lastCompletedAt AS tt_lastCompletedAt,
               tt.morningPlays AS tt_morningPlays,
               tt.afternoonPlays AS tt_afternoonPlays,
               tt.nightPlays AS tt_nightPlays,
               tt.highSpeedPlays AS tt_highSpeedPlays,
               tt.userRating AS tt_userRating
        FROM tracks
        LEFT JOIN track_telemetry tt ON tracks.id = tt.trackId
        WHERE COALESCE(tt.userRating, 0) != -1
          AND tracks.id NOT IN (:excludedIds)
          AND (
              tracks.id IN (SELECT trackId FROM profile_track_ratings WHERE profileId = :profileId AND rating > 0)
              OR tracks.id IN (SELECT trackId FROM profile_favorites WHERE profileId = :profileId)
              OR COALESCE(tt.userRating, 0) = 1
          )
        ORDER BY RANDOM()
        LIMIT :limit
        """
    )
    suspend fun getPriorityRatedCandidatesForProfile(
        profileId: Long,
        excludedIds: List<Long>,
        limit: Int = 30
    ): List<TrackCandidateRow>

    @Query("DELETE FROM tracks WHERE id IN (:trackIds)")
    suspend fun deleteTracksByIds(trackIds: List<Long>)

    @Query("DELETE FROM playlist_tracks WHERE trackId IN (:trackIds)")
    suspend fun deletePlaylistRefsForTracks(trackIds: List<Long>)

    @Query("DELETE FROM profile_favorites WHERE trackId IN (:trackIds)")
    suspend fun deleteFavoriteRefsForTracks(trackIds: List<Long>)

    @Query("SELECT * FROM track_telemetry")
    suspend fun getAllTelemetrySnapshot(): List<TrackTelemetryEntity>

    // --- Per-Profile Track Ratings (Like / Neutral / Dislike) ---
    @Query("SELECT * FROM profile_track_ratings WHERE profileId = :profileId")
    fun observeProfileTrackRatings(profileId: Long): Flow<List<ProfileTrackRatingEntity>>

    @Query("SELECT * FROM profile_track_ratings WHERE profileId = :profileId")
    suspend fun getProfileTrackRatingsSnapshot(profileId: Long): List<ProfileTrackRatingEntity>

    @Query("SELECT * FROM profile_track_ratings WHERE profileId = :profileId AND trackId = :trackId LIMIT 1")
    suspend fun getProfileTrackRating(profileId: Long, trackId: Long): ProfileTrackRatingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfileTrackRating(rating: ProfileTrackRatingEntity)

    @Query("DELETE FROM profile_track_ratings WHERE profileId = :profileId AND trackId = :trackId")
    suspend fun deleteProfileTrackRating(profileId: Long, trackId: Long)

    // --- Per-Profile Artist / Folder Preferences ---
    @Query("SELECT * FROM profile_artist_prefs WHERE profileId = :profileId ORDER BY updatedAt DESC")
    fun observeProfileArtistPreferences(profileId: Long): Flow<List<ProfileArtistPreferenceEntity>>

    @Query("SELECT * FROM profile_artist_prefs WHERE profileId = :profileId ORDER BY updatedAt DESC")
    suspend fun getProfileArtistPreferencesSnapshot(profileId: Long): List<ProfileArtistPreferenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfileArtistPreference(pref: ProfileArtistPreferenceEntity)

    @Query("DELETE FROM profile_artist_prefs WHERE profileId = :profileId AND scopeType = :scopeType AND normalizedKey = :normalizedKey")
    suspend fun deleteProfileArtistPreference(profileId: Long, scopeType: String, normalizedKey: String)

    // --- Per-Profile Non-Destructive Blocklist ---
    @Query("SELECT * FROM profile_blocklist WHERE profileId = :profileId ORDER BY createdAt DESC")
    fun observeProfileBlocklist(profileId: Long): Flow<List<ProfileBlockRuleEntity>>

    @Query("SELECT * FROM profile_blocklist WHERE profileId = :profileId ORDER BY createdAt DESC")
    suspend fun getProfileBlocklistSnapshot(profileId: Long): List<ProfileBlockRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfileBlockRule(rule: ProfileBlockRuleEntity): Long

    @Query("DELETE FROM profile_blocklist WHERE id = :ruleId")
    suspend fun deleteProfileBlockRuleById(ruleId: Long)

    @Query("DELETE FROM profile_blocklist WHERE profileId = :profileId AND targetType = :targetType AND normalizedKey = :normalizedKey")
    suspend fun deleteProfileBlockRule(profileId: Long, targetType: String, normalizedKey: String)

    // --- Resumable Training Mode Sessions ---
    @Query("SELECT * FROM training_sessions WHERE profileId = :profileId LIMIT 1")
    fun observeTrainingSession(profileId: Long): Flow<TrainingSessionEntity?>

    @Query("SELECT * FROM training_sessions WHERE profileId = :profileId LIMIT 1")
    suspend fun getTrainingSession(profileId: Long): TrainingSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrainingSession(session: TrainingSessionEntity)

    @Query("DELETE FROM training_sessions WHERE profileId = :profileId")
    suspend fun deleteTrainingSession(profileId: Long)

    // --- Track Lyric Sync Offsets ---
    @Query("SELECT * FROM track_lyric_offsets WHERE trackKey = :trackKey LIMIT 1")
    fun observeTrackLyricOffset(trackKey: String): Flow<TrackLyricOffsetEntity?>

    @Query("SELECT * FROM track_lyric_offsets WHERE trackKey = :trackKey LIMIT 1")
    suspend fun getTrackLyricOffset(trackKey: String): TrackLyricOffsetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackLyricOffset(entity: TrackLyricOffsetEntity)
}
