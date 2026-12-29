package com.example.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class DashBeatRepository(
    private val dao: DashBeatDao,
    private val preferences: CockpitPreferences,
    val profileStateStore: ProfilePlaybackStateStore
) {
    val settingsFlow: Flow<CockpitSettings> = preferences.settingsFlow
    val profilesWithPlaylists: Flow<List<ProfileWithPlaylists>> = dao.observeProfilesWithPlaylists()
    val bluetoothRulesFlow: Flow<List<BluetoothTriggerRuleEntity>> = dao.observeBluetoothRules()
    val allTracks: Flow<List<TrackEntity>> = dao.observeAllTracks()
    val playlistsWithTracks: Flow<List<PlaylistWithTracks>> = dao.observePlaylistsWithTracks()
    val allFolderOwnerships: Flow<List<ProfileFolderOwnershipEntity>> = dao.observeAllFolderOwnerships()

    fun observeFavoriteTrackIds(profileId: Long): Flow<List<Long>> =
        dao.observeFavoriteTrackIds(profileId)

    fun observeFavoriteTracks(profileId: Long): Flow<List<TrackEntity>> =
        dao.observeFavoriteTracks(profileId)

    /**
     * Initializes the 3 united car cabin seat profiles on first launch or migrates legacy installs:
     * - Mom & Dad -> Front Duo (Pilot & Copilot • Front Row)
     * - JulianD -> Back Seat Left
     * - Ivan -> Back Seat Right
     * Merges separate Mom + Dad legacy profiles into Mom & Dad, removes Family/Guest, and respects user deletion.
     */
    suspend fun ensureDefaultProfiles() = withContext(Dispatchers.IO) {
        if (!profileStateStore.hasUnitedSeatMigrationV4Completed()) {
            val existing = dao.getAllProfilesSnapshot()
            if (existing.isEmpty()) {
                seedUnitedCabinProfilesInternal()
            } else {
                // Remove legacy generic defaults first
                existing.filter {
                    it.name.equals("Family", ignoreCase = true) ||
                        it.name.equals("Guest", ignoreCase = true)
                }.forEach { dao.deleteProfile(it) }

                val remaining = dao.getAllProfilesSnapshot()
                val momProfile = remaining.find { it.name.equals("Mom", ignoreCase = true) }
                val dadProfile = remaining.find { it.name.equals("Dad", ignoreCase = true) }
                val unitedExisting = remaining.find { it.name.equals("Mom & Dad", ignoreCase = true) }

                val activeBefore = profileStateStore.getActiveProfileId(-1L)

                if (unitedExisting == null && (momProfile != null || dadProfile != null)) {
                    val primary = momProfile ?: dadProfile!!
                    val secondary = if (momProfile != null && dadProfile != null) dadProfile else null

                    val unitedFolderHint = if (primary.boundFolderHint.isBlank() ||
                        primary.boundFolderHint.equals("Mom", ignoreCase = true) ||
                        primary.boundFolderHint.equals("Dad", ignoreCase = true)
                    ) {
                        "Mom & Dad"
                    } else {
                        primary.boundFolderHint
                    }

                    val mergedDefaultPlaylist = primary.defaultPlaylistId ?: secondary?.defaultPlaylistId
                    dao.updateProfile(
                        primary.copy(
                            name = "Mom & Dad",
                            tagline = "Pilot & Copilot • Front Row",
                            iconKey = "steering",
                            accentColorArgb = 0xFFF472B6,
                            boundFolderHint = unitedFolderHint,
                            defaultPlaylistId = mergedDefaultPlaylist,
                            seatPosition = SeatPosition.FRONT_CABIN.name,
                            isDefaultProfile = true
                        )
                    )

                    if (secondary != null) {
                        dao.getBoundPlaylistIdsSnapshot(secondary.id).forEach { pid ->
                            dao.bindPlaylistToProfile(ProfilePlaylistCrossRef(primary.id, pid))
                        }
                        dao.getFavoriteTrackIdsSnapshot(secondary.id).forEach { tid ->
                            dao.addFavorite(ProfileFavoriteCrossRef(primary.id, tid))
                        }
                        dao.reassignBluetoothRules(secondary.id, primary.id)
                        dao.deleteProfile(secondary)
                        if (activeBefore == secondary.id) {
                            setActiveProfile(primary.id)
                        }
                    }
                } else if (unitedExisting != null) {
                    dao.updateProfile(
                        unitedExisting.copy(
                            tagline = "Pilot & Copilot • Front Row",
                            seatPosition = SeatPosition.FRONT_CABIN.name,
                            isDefaultProfile = true
                        )
                    )
                }

                // Normalize Julian/JulianD and Ivan
                dao.getAllProfilesSnapshot().forEach { profile ->
                    when {
                        profile.name.equals("Julian", ignoreCase = true) ||
                            profile.name.equals("JulianD", ignoreCase = true) -> {
                            val updatedHint = if (profile.boundFolderHint.equals("Julian", ignoreCase = true) ||
                                profile.boundFolderHint.isBlank()
                            ) {
                                "JulianD"
                            } else {
                                profile.boundFolderHint
                            }
                            dao.updateProfile(
                                profile.copy(
                                    name = "JulianD",
                                    tagline = "Back Seat • Left",
                                    boundFolderHint = updatedHint,
                                    seatPosition = SeatPosition.REAR_LEFT.name,
                                    isDefaultProfile = true
                                )
                            )
                        }
                        profile.name.equals("Ivan", ignoreCase = true) -> {
                            dao.updateProfile(
                                profile.copy(
                                    tagline = "Back Seat • Right",
                                    seatPosition = SeatPosition.REAR_RIGHT.name,
                                    isDefaultProfile = true
                                )
                            )
                        }
                    }
                }
            }
            profileStateStore.markUnitedSeatMigrationV4Completed(commitSync = true)
        }
    }

    suspend fun restoreCabinSeatProfiles() = withContext(Dispatchers.IO) {
        val existing = dao.getAllProfilesSnapshot()
        val bySeat = existing.associateBy { SeatPosition.fromKey(it.seatPosition) }
        val defaults = defaultUnitedCabinSeeds()
        var firstId = existing.firstOrNull()?.id ?: 1L
        defaults.forEachIndexed { idx, seed ->
            val seat = SeatPosition.fromKey(seed.seatPosition)
            val alreadyExists = bySeat[seat] != null ||
                existing.any { it.name.equals(seed.name, ignoreCase = true) }
            if (!alreadyExists) {
                val id = dao.insertProfile(seed)
                if (idx == 0 && existing.isEmpty()) firstId = id
            }
        }
        profileStateStore.markUnitedSeatMigrationV4Completed(commitSync = true)
        if (existing.isEmpty()) {
            setActiveProfile(firstId)
        }
    }

    suspend fun restoreFourSeatProfiles() = restoreCabinSeatProfiles()

    suspend fun deleteAllDefaultProfiles() = withContext(Dispatchers.IO) {
        dao.deleteAllDefaultProfiles()
        val remaining = dao.getAllProfilesSnapshot()
        val activeId = profileStateStore.getActiveProfileId(-1L)
        if (remaining.none { it.id == activeId }) {
            val nextId = remaining.firstOrNull()?.id ?: 0L
            setActiveProfile(nextId)
        }
    }

    private suspend fun seedUnitedCabinProfilesInternal() {
        val seeds = defaultUnitedCabinSeeds()
        var firstId = 1L
        seeds.forEachIndexed { idx, profile ->
            val insertedId = dao.insertProfile(profile)
            if (idx == 0) firstId = insertedId
        }
        val activeId = profileStateStore.getActiveProfileId(firstId)
        preferences.setActiveProfileId(activeId)
        profileStateStore.setActiveProfileId(activeId, commitSync = true)
    }

    private fun defaultUnitedCabinSeeds(): List<DriverProfileEntity> = listOf(
        DriverProfileEntity(
            name = "Mom & Dad",
            tagline = "Pilot & Copilot • Front Row",
            iconKey = "steering",
            accentColorArgb = 0xFFF472B6,
            boundFolderHint = "Mom & Dad",
            seatPosition = SeatPosition.FRONT_CABIN.name,
            isDefaultProfile = true,
            autoPlayOnSelect = true
        ),
        DriverProfileEntity(
            name = "JulianD",
            tagline = "Back Seat • Left",
            iconKey = "bolt",
            accentColorArgb = 0xFFFF6B4A,
            boundFolderHint = "JulianD",
            seatPosition = SeatPosition.REAR_LEFT.name,
            isDefaultProfile = true,
            autoPlayOnSelect = true
        ),
        DriverProfileEntity(
            name = "Ivan",
            tagline = "Back Seat • Right",
            iconKey = "headphones",
            accentColorArgb = 0xFF4CE0B3,
            boundFolderHint = "Ivan",
            seatPosition = SeatPosition.REAR_RIGHT.name,
            isDefaultProfile = true,
            autoPlayOnSelect = true
        )
    )

    suspend fun getAllProfilesSnapshot(): List<DriverProfileEntity> =
        withContext(Dispatchers.IO) { dao.getAllProfilesSnapshot() }

    suspend fun getBluetoothRulesSnapshot(): List<BluetoothTriggerRuleEntity> =
        withContext(Dispatchers.IO) { dao.getBluetoothRulesSnapshot() }

    suspend fun saveBluetoothRule(rule: BluetoothTriggerRuleEntity): Long =
        withContext(Dispatchers.IO) { dao.insertBluetoothRule(rule) }

    suspend fun updateBluetoothRule(rule: BluetoothTriggerRuleEntity) =
        withContext(Dispatchers.IO) { dao.updateBluetoothRule(rule) }

    suspend fun deleteBluetoothRule(ruleId: Long) =
        withContext(Dispatchers.IO) { dao.deleteBluetoothRuleById(ruleId) }

    suspend fun markBluetoothRuleTriggered(ruleId: Long, timestamp: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) { dao.markBluetoothRuleTriggered(ruleId, timestamp) }

    suspend fun getAllTracksSnapshot(): List<TrackEntity> =
        withContext(Dispatchers.IO) { dao.getAllTracksSnapshot() }

    suspend fun getFirstTracksChunk(limit: Int = 120): List<TrackEntity> =
        withContext(Dispatchers.IO) { dao.getFirstTracksChunk(limit.coerceIn(1, 500)) }

    suspend fun getTracksCount(): Int =
        withContext(Dispatchers.IO) { dao.getTracksCount() }

    suspend fun getTracksByIdsOrdered(ids: List<Long>): List<TrackEntity> =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) return@withContext emptyList()
            val byId = HashMap<Long, TrackEntity>(ids.size)
            for (chunk in ids.distinct().chunked(400)) {
                dao.getTracksByIds(chunk).forEach { track ->
                    byId[track.id] = track
                }
            }
            ids.mapNotNull { byId[it] }
        }

    suspend fun createOrUpdateProfile(
        existingId: Long? = null,
        name: String,
        tagline: String,
        iconKey: String,
        accentColorArgb: Long,
        boundFolderHint: String,
        defaultPlaylistId: Long?,
        boundPlaylistIds: List<Long>,
        autoPlayOnSelect: Boolean,
        seatPosition: SeatPosition = SeatPosition.UNASSIGNED
    ): Long = withContext(Dispatchers.IO) {
        val finalBoundIds = if (defaultPlaylistId != null && defaultPlaylistId !in boundPlaylistIds) {
            boundPlaylistIds + defaultPlaylistId
        } else {
            boundPlaylistIds
        }

        val profileId = if (existingId == null || existingId <= 0L) {
            dao.insertProfile(
                DriverProfileEntity(
                    name = name.trim(),
                    tagline = tagline.trim().ifEmpty { seatPosition.roleLabel },
                    iconKey = iconKey,
                    accentColorArgb = accentColorArgb,
                    boundFolderHint = boundFolderHint.trim(),
                    defaultPlaylistId = defaultPlaylistId,
                    autoPlayOnSelect = autoPlayOnSelect,
                    seatPosition = seatPosition.name,
                    isDefaultProfile = false
                )
            )
        } else {
            val existing = dao.getProfileById(existingId)
            val updated = (existing ?: DriverProfileEntity(
                id = existingId,
                name = name.trim(),
                tagline = tagline.trim(),
                iconKey = iconKey,
                accentColorArgb = accentColorArgb
            )).copy(
                name = name.trim(),
                tagline = tagline.trim().ifEmpty { seatPosition.roleLabel },
                iconKey = iconKey,
                accentColorArgb = accentColorArgb,
                boundFolderHint = boundFolderHint.trim(),
                defaultPlaylistId = defaultPlaylistId,
                autoPlayOnSelect = autoPlayOnSelect,
                seatPosition = seatPosition.name
            )
            dao.updateProfile(updated)
            existingId
        }
        dao.setProfileBoundPlaylists(profileId, finalBoundIds)
        profileId
    }

    suspend fun deleteProfile(profile: DriverProfileEntity) = withContext(Dispatchers.IO) {
        dao.deleteBluetoothRulesForProfile(profile.id)
        dao.deleteProfile(profile)
    }

    suspend fun toggleFavorite(profileId: Long, trackId: Long): Boolean = withContext(Dispatchers.IO) {
        val currentlyFav = dao.isFavorite(profileId, trackId)
        val existingTel = dao.getTelemetryForTrack(trackId)
        if (currentlyFav) {
            dao.removeFavorite(profileId, trackId)
            if (existingTel != null && existingTel.userRating == 1) {
                dao.upsertTelemetry(existingTel.copy(userRating = 0))
            }
            false
        } else {
            dao.addFavorite(ProfileFavoriteCrossRef(profileId = profileId, trackId = trackId))
            val updated = (existingTel ?: TrackTelemetryEntity(trackId = trackId)).copy(userRating = 1)
            dao.upsertTelemetry(updated)
            true
        }
    }

    suspend fun createPlaylist(
        name: String,
        description: String = "",
        sourceType: String = PlaylistEntity.SOURCE_CUSTOM,
        sourceTreeUri: String? = null,
        initialTrackIds: List<Long> = emptyList(),
        coverTrackUri: String? = null,
        bindToProfileId: Long? = null
    ): Long = withContext(Dispatchers.IO) {
        val playlistId = dao.insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                description = description.trim(),
                sourceType = sourceType,
                sourceTreeUri = sourceTreeUri,
                coverTrackUri = coverTrackUri
            )
        )
        if (initialTrackIds.isNotEmpty()) {
            dao.replacePlaylistTracks(playlistId, initialTrackIds)
        }
        if (bindToProfileId != null) {
            dao.bindPlaylistToProfile(ProfilePlaylistCrossRef(bindToProfileId, playlistId))
            val profile = dao.getProfileById(bindToProfileId)
            if (profile != null && profile.defaultPlaylistId == null) {
                dao.updateProfile(profile.copy(defaultPlaylistId = playlistId))
            }
        }
        playlistId
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) = withContext(Dispatchers.IO) {
        dao.appendTracksToPlaylist(playlistId, listOf(trackId))
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) = withContext(Dispatchers.IO) {
        dao.removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        dao.deletePlaylistById(playlistId)
    }

    suspend fun togglePlaylistProfileBinding(profileId: Long, playlistId: Long, bind: Boolean) =
        withContext(Dispatchers.IO) {
            if (bind) {
                dao.bindPlaylistToProfile(ProfilePlaylistCrossRef(profileId, playlistId))
            } else {
                dao.unbindPlaylistFromProfile(profileId, playlistId)
                val profile = dao.getProfileById(profileId)
                if (profile?.defaultPlaylistId == playlistId) {
                    dao.updateProfile(profile.copy(defaultPlaylistId = null))
                }
            }
        }

    suspend fun setProfileDefaultPlaylist(profileId: Long, playlistId: Long?) = withContext(Dispatchers.IO) {
        val profile = dao.getProfileById(profileId) ?: return@withContext
        if (playlistId != null) {
            dao.bindPlaylistToProfile(ProfilePlaylistCrossRef(profileId, playlistId))
        }
        dao.updateProfile(profile.copy(defaultPlaylistId = playlistId))
    }

    suspend fun getPlaylistWithTracks(playlistId: Long): PlaylistWithTracks? =
        withContext(Dispatchers.IO) { dao.getPlaylistWithTracks(playlistId) }

    suspend fun upsertScannedTracks(tracks: List<TrackEntity>): List<TrackEntity> =
        withContext(Dispatchers.IO) { dao.upsertTracksBatched(tracks) }

    suspend fun saveImportedFolderPlaylist(
        name: String,
        description: String,
        sourceType: String,
        sourceTreeUri: String,
        tracks: List<TrackEntity>,
        bindToProfileId: Long? = null,
        bindToProfileIds: Set<Long> = emptySet()
    ): Long = withContext(Dispatchers.IO) {
        val targetOwners = if (bindToProfileIds.isNotEmpty()) {
            bindToProfileIds
        } else {
            listOfNotNull(bindToProfileId).toSet()
        }
        val savedTracks = dao.upsertTracksBatched(tracks)
        val existing = dao.getPlaylistByTreeUri(sourceTreeUri)
            ?: dao.getPlaylistByName(name)
        val coverUri = savedTracks.firstOrNull()?.uri
        val playlistId = if (existing != null) {
            dao.updatePlaylist(
                existing.copy(
                    name = name.ifBlank { existing.name },
                    description = description,
                    sourceType = sourceType,
                    sourceTreeUri = sourceTreeUri,
                    coverTrackUri = coverUri ?: existing.coverTrackUri
                )
            )
            existing.id
        } else {
            dao.insertPlaylist(
                PlaylistEntity(
                    name = name,
                    description = description,
                    sourceType = sourceType,
                    sourceTreeUri = sourceTreeUri,
                    coverTrackUri = coverUri
                )
            )
        }
        dao.replacePlaylistTracks(playlistId, savedTracks.map { it.id })
        if (targetOwners.isNotEmpty()) {
            dao.clearPlaylistBindingsForAllProfiles(playlistId)
            targetOwners.forEach { ownerId ->
                dao.bindPlaylistToProfile(ProfilePlaylistCrossRef(ownerId, playlistId))
                val profile = dao.getProfileById(ownerId)
                if (profile != null && profile.defaultPlaylistId == null) {
                    dao.updateProfile(profile.copy(defaultPlaylistId = playlistId))
                }
            }
        }
        playlistId
    }

    suspend fun assignFolderToProfile(
        profileId: Long,
        folderKey: String,
        displayName: String,
        relativePathPrefix: String,
        treeUri: String? = null,
        exclusive: Boolean = true
    ) {
        if (exclusive) {
            setFolderOwners(
                folderKey = folderKey,
                displayName = displayName,
                relativePathPrefix = relativePathPrefix,
                treeUri = treeUri,
                profileIds = setOf(profileId)
            )
        } else {
            val normKey = FolderOwnershipMatcher.normalizeFolderKey(folderKey.ifBlank { displayName })
            if (normKey.isBlank()) return
            val existingOwners = withContext(Dispatchers.IO) {
                dao.getFolderOwnershipsByKey(normKey).map { it.profileId }.toSet()
            }
            setFolderOwners(
                folderKey = normKey,
                displayName = displayName,
                relativePathPrefix = relativePathPrefix,
                treeUri = treeUri,
                profileIds = existingOwners + profileId
            )
        }
    }

    suspend fun toggleFolderOwner(
        folderKey: String,
        displayName: String,
        relativePathPrefix: String,
        treeUri: String?,
        profileId: Long
    ) = withContext(Dispatchers.IO) {
        val normKey = FolderOwnershipMatcher.normalizeFolderKey(folderKey.ifBlank { displayName })
        if (normKey.isBlank()) return@withContext
        val currentOwners = dao.getFolderOwnershipsByKey(normKey).map { it.profileId }.toSet()
        val updatedOwners = if (profileId in currentOwners) {
            currentOwners - profileId
        } else {
            currentOwners + profileId
        }
        setFolderOwners(
            folderKey = normKey,
            displayName = displayName,
            relativePathPrefix = relativePathPrefix,
            treeUri = treeUri,
            profileIds = updatedOwners
        )
    }

    suspend fun setFolderOwners(
        folderKey: String,
        displayName: String,
        relativePathPrefix: String,
        treeUri: String? = null,
        profileIds: Set<Long>
    ) = withContext(Dispatchers.IO) {
        val normKey = FolderOwnershipMatcher.normalizeFolderKey(folderKey.ifBlank { displayName })
        if (normKey.isBlank()) return@withContext
        val normPrefix = relativePathPrefix.replace('\\', '/').trim('/')
        val cleanDisplay = displayName.trim().ifBlank { normPrefix.ifBlank { normKey } }

        val existingRows = dao.getFolderOwnershipsByKey(normKey)
        val preservedTreeUri = treeUri ?: existingRows.firstNotNullOfOrNull { it.treeUri }

        // Remove users no longer in the allowed owner set
        existingRows.filter { it.profileId !in profileIds }.forEach { row ->
            dao.deleteFolderOwnership(row.profileId, normKey)
        }

        // Upsert every authorized owner for this folder
        profileIds.forEach { ownerId ->
            val existingRow = existingRows.find { it.profileId == ownerId }
            dao.upsertFolderOwnership(
                ProfileFolderOwnershipEntity(
                    id = existingRow?.id ?: 0L,
                    profileId = ownerId,
                    folderKey = normKey,
                    displayName = cleanDisplay,
                    relativePathPrefix = normPrefix,
                    treeUri = preservedTreeUri,
                    isExclusive = true,
                    createdAt = existingRow?.createdAt ?: System.currentTimeMillis()
                )
            )
            val profile = dao.getProfileById(ownerId)
            if (profile != null && profile.boundFolderHint.isBlank()) {
                dao.updateProfile(profile.copy(boundFolderHint = cleanDisplay))
            }
        }

        // Sync matching imported folder playlists so only authorized owners hold bindings
        val allPlaylists = dao.getPlaylistsWithTracksSnapshot()
        allPlaylists.forEach { pwt ->
            val pl = pwt.playlist
            val matchesTree = preservedTreeUri != null && pl.sourceTreeUri == preservedTreeUri
            val plCleanKey = FolderOwnershipMatcher.normalizeFolderKey(pl.name.removeSuffix(" USB"))
            val matchesTracks = pwt.tracks.isNotEmpty() && pwt.tracks.all { tr ->
                FolderOwnershipMatcher.trackMatchesOwnership(
                    tr,
                    ProfileFolderOwnershipEntity(
                        profileId = profileIds.firstOrNull() ?: 0L,
                        folderKey = normKey,
                        displayName = cleanDisplay,
                        relativePathPrefix = normPrefix
                    )
                )
            }
            if (matchesTree || plCleanKey == normKey || matchesTracks) {
                dao.clearPlaylistBindingsForAllProfiles(pl.id)
                profileIds.forEach { ownerId ->
                    dao.bindPlaylistToProfile(ProfilePlaylistCrossRef(ownerId, pl.id))
                    val refreshed = dao.getProfileById(ownerId)
                    if (refreshed != null && refreshed.defaultPlaylistId == null) {
                        dao.updateProfile(refreshed.copy(defaultPlaylistId = pl.id))
                    }
                }
                if (profileIds.isNotEmpty()) {
                    dao.getAllProfilesSnapshot().forEach { prof ->
                        if (prof.id !in profileIds && prof.defaultPlaylistId == pl.id) {
                            dao.updateProfile(prof.copy(defaultPlaylistId = null))
                        }
                    }
                }
            }
        }
    }

    suspend fun unassignFolder(folderKey: String) = withContext(Dispatchers.IO) {
        val normKey = FolderOwnershipMatcher.normalizeFolderKey(folderKey)
        if (normKey.isNotBlank()) {
            dao.deleteFolderOwnershipByKey(normKey)
        }
    }

    suspend fun getFolderOwnershipsSnapshot(): List<ProfileFolderOwnershipEntity> =
        withContext(Dispatchers.IO) { dao.getFolderOwnershipsSnapshot() }

    suspend fun getScopedTracksForProfile(profileId: Long): List<TrackEntity> =
        withContext(Dispatchers.IO) {
            val prefs = preferences.settingsFlow.first()
            val all = dao.getAllTracksSnapshot()
            if (!prefs.strictFolderOwnership) return@withContext all
            val profiles = dao.observeProfilesWithPlaylists().first()
            val active = profiles.find { it.profile.id == profileId }
            val ownerships = dao.getFolderOwnershipsSnapshot()
            val playlists = dao.getPlaylistsWithTracksSnapshot()
            val plTrackMap = playlists.associate { pwt ->
                pwt.playlist.id to pwt.tracks.map { it.id }.toSet()
            }
            FolderOwnershipMatcher.scopeTracksForProfile(
                allTracks = all,
                activeProfile = active,
                allProfiles = profiles,
                ownerships = ownerships,
                playlistTrackIdsByPlaylistId = plTrackMap,
                strictIsolation = prefs.strictFolderOwnership
            )
        }

    suspend fun updateTrackDurationIfUnknown(trackId: Long, durationMs: Long) =
        withContext(Dispatchers.IO) {
            if (trackId > 0L && durationMs > 0L) {
                dao.updateTrackDurationIfZero(trackId, durationMs)
            }
        }

    suspend fun setActiveProfile(profileId: Long) {
        profileStateStore.setActiveProfileId(profileId, commitSync = true)
        preferences.setActiveProfileId(profileId)
    }

    suspend fun setAskStartup(enabled: Boolean) = preferences.setAskWhoIsListeningOnStartup(enabled)
    suspend fun setAutoPlayProfile(enabled: Boolean) = preferences.setAutoPlayOnProfileSelect(enabled)
    suspend fun setNightDimmer(enabled: Boolean) = preferences.setNightDimmerEnabled(enabled)
    suspend fun setGlassBlurMode(mode: GlassBlurMode) = preferences.setGlassBlurMode(mode)
    suspend fun setVisualizerEnabled(enabled: Boolean) = preferences.setVisualizerEnabled(enabled)
    suspend fun setVisualizerStyle(style: VisualizerStyle) = preferences.setVisualizerStyle(style)
    suspend fun setEqPresetIndex(index: Int) = preferences.setEqPresetIndex(index)
    suspend fun setBassBoostStrength(strength: Int) = preferences.setBassBoostStrength(strength)
    suspend fun setPlaybackSpeed(speed: Float) = preferences.setPlaybackSpeed(speed)
    suspend fun setBluetoothAutoTriggerEnabled(enabled: Boolean) = preferences.setBluetoothAutoTriggerEnabled(enabled)
    suspend fun setSetupWizardCompleted(completed: Boolean) = preferences.setSetupWizardCompleted(completed)
    suspend fun setStrictFolderOwnership(enabled: Boolean) = preferences.setStrictFolderOwnership(enabled)
    suspend fun setDrivingModeEnabled(enabled: Boolean) = preferences.setDrivingModeEnabled(enabled)
    suspend fun setAllowFullDeviceLibraryScan(enabled: Boolean) = preferences.setAllowFullDeviceLibraryScan(enabled)
    suspend fun setCrossfadeSeconds(seconds: Int) = preferences.setCrossfadeSeconds(seconds)
    suspend fun setReplayGainEnabled(enabled: Boolean) = preferences.setReplayGainEnabled(enabled)
    suspend fun setAmbientEdgeGlowEnabled(enabled: Boolean) = preferences.setAmbientEdgeGlowEnabled(enabled)
    suspend fun setAppLanguageCode(code: String) = preferences.setAppLanguageCode(code)
    suspend fun setCarFastModeEnabled(enabled: Boolean) = preferences.setCarFastModeEnabled(enabled)
    suspend fun saveLastPlaybackState(trackUri: String?, positionMs: Long, playlistId: Long? = null) =
        preferences.saveLastPlaybackState(trackUri, positionMs, playlistId)
    suspend fun setShuffleAndRepeat(shuffle: Boolean, repeatMode: Int) =
        preferences.setShuffleAndRepeat(shuffle, repeatMode)
    suspend fun setShuffleModeAndRepeat(shuffleMode: ShuffleMode, repeatMode: Int) =
        preferences.setShuffleModeAndRepeat(shuffleMode, repeatMode)
    suspend fun setColeShufflePreset(preset: ColeShufflePreset) =
        preferences.setColeShufflePreset(preset)

    // --- Smart Shuffle Telemetry & SQL Candidate Pool ---

    val allTelemetryFlow: Flow<List<TrackTelemetryEntity>> = dao.observeAllTelemetry()
    val dislikedTrackCountFlow: Flow<Int> = dao.observeDislikedCount()
    val acousticTaggedCountFlow: Flow<Int> = dao.observeAcousticTaggedCount()

    suspend fun getTelemetryForTrack(trackId: Long): TrackTelemetryEntity? =
        withContext(Dispatchers.IO) { dao.getTelemetryForTrack(trackId) }

    suspend fun recordTrackStarted(
        trackId: Long,
        nowMs: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        if (trackId <= 0L) return@withContext
        val existing = dao.getTelemetryForTrack(trackId) ?: TrackTelemetryEntity(trackId = trackId)
        dao.upsertTelemetry(existing.copy(lastPlayedAt = nowMs))
    }

    suspend fun recordTrackCompleted(
        trackId: Long,
        nowMs: Long = System.currentTimeMillis(),
        hourOfDay: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
        speedKmh: Float? = null
    ) = withContext(Dispatchers.IO) {
        if (trackId <= 0L) return@withContext
        val existing = dao.getTelemetryForTrack(trackId) ?: TrackTelemetryEntity(trackId = trackId)
        val bucket = TimeBucket.fromHour(hourOfDay)
        val isHighSpeed = speedKmh != null && speedKmh > 70f
        dao.upsertTelemetry(
            existing.copy(
                playCount = existing.playCount + 1,
                lastPlayedAt = maxOf(existing.lastPlayedAt, nowMs),
                lastCompletedAt = nowMs,
                morningPlays = existing.morningPlays + if (bucket == TimeBucket.MORNING) 1 else 0,
                afternoonPlays = existing.afternoonPlays + if (bucket == TimeBucket.AFTERNOON) 1 else 0,
                nightPlays = existing.nightPlays + if (bucket == TimeBucket.NIGHT) 1 else 0,
                highSpeedPlays = existing.highSpeedPlays + if (isHighSpeed) 1 else 0
            )
        )
    }

    suspend fun recordTrackSkippedEarly(
        trackId: Long,
        nowMs: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        if (trackId <= 0L) return@withContext
        val existing = dao.getTelemetryForTrack(trackId) ?: TrackTelemetryEntity(trackId = trackId)
        dao.upsertTelemetry(
            existing.copy(
                skipCount = existing.skipCount + 1,
                lastPlayedAt = maxOf(existing.lastPlayedAt, nowMs)
            )
        )
    }

    suspend fun setTrackUserRating(
        trackId: Long,
        rating: Int
    ) = withContext(Dispatchers.IO) {
        if (trackId <= 0L) return@withContext
        val clamped = rating.coerceIn(-1, 1)
        val existing = dao.getTelemetryForTrack(trackId) ?: TrackTelemetryEntity(trackId = trackId)
        dao.upsertTelemetry(existing.copy(userRating = clamped))
    }

    suspend fun resetAllRecencyCooldowns() = withContext(Dispatchers.IO) {
        dao.resetAllRecencyCooldowns()
    }

    suspend fun getTracksMissingAcousticMetadata(): List<TrackEntity> =
        withContext(Dispatchers.IO) { dao.getTracksMissingAcousticMetadata() }

    suspend fun querySmartShuffleCandidatePool(
        preset: ColeShufflePreset,
        currentTrack: TrackEntity?,
        excludedTrackIds: Set<Long>,
        allowedTrackIds: Set<Long>? = null,
        profileId: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
        limit: Int = 60
    ): List<TrackCandidateRow> = withContext(Dispatchers.IO) {
        if (allowedTrackIds != null && allowedTrackIds.isEmpty()) {
            return@withContext emptyList()
        }
        val totalEligible = dao.countEligibleTracks()
        if (totalEligible == 0) return@withContext emptyList()

        val profileRatings = profileId?.let { dao.getProfileTrackRatingsSnapshot(it) }.orEmpty()
        val profileDislikedIds = profileRatings.filter { it.rating < 0 }.map { it.trackId }.toSet()
        val profileBlockRules = profileId?.let { dao.getProfileBlocklistSnapshot(it) }.orEmpty()
        val effectiveExcluded = excludedTrackIds + profileDislikedIds
        // Guard against Android 10 SQLite 999 bind-parameter limit
        val safeExcludedList = effectiveExcluded.toList().take(450).ifEmpty { listOf(-1L) }
        val applyCooldown = if (totalEligible >= 150) 1 else 0
        val cooldownCutoffMs = nowMs - FOUR_DAYS_MS
        val deepCutCutoffMs = nowMs - ONE_HUNDRED_EIGHTY_DAYS_MS
        val canUseDirectSqlAllowed = allowedTrackIds != null && allowedTrackIds.size <= 400

        // 1. Always inject Liked / Favorited tracks for this profile BEFORE random sampling
        // so 3 liked tracks in a 2,000-song library never get missed by LIMIT 60.
        val priorityPool = if (profileId != null && profileId > 0L) {
            dao.getPriorityRatedCandidatesForProfile(
                profileId = profileId,
                excludedIds = safeExcludedList,
                limit = 25
            ).filter { row ->
                row.track.id !in effectiveExcluded &&
                    (allowedTrackIds == null || row.track.id in allowedTrackIds)
            }
        } else {
            emptyList()
        }

        var candidates = when (preset) {
            ColeShufflePreset.VIBE_LOCK -> {
                val curGenre = currentTrack?.genre?.trim()?.takeIf { it.isNotEmpty() }
                val curBpm = currentTrack?.bpm
                val minBpm = curBpm?.let { (it - 10).coerceAtLeast(30) }
                val maxBpm = curBpm?.let { (it + 10).coerceAtMost(260) }
                dao.getVibeLockCandidates(
                    excludedIds = safeExcludedList,
                    applyCooldown = applyCooldown,
                    cooldownCutoffMs = cooldownCutoffMs,
                    genre = curGenre,
                    minBpm = minBpm,
                    maxBpm = maxBpm,
                    limit = limit
                )
            }
            ColeShufflePreset.FORGOTTEN_GEMS -> {
                dao.getForgottenGemsCandidates(
                    excludedIds = safeExcludedList,
                    deepCutCutoffMs = deepCutCutoffMs,
                    limit = limit
                )
            }
            ColeShufflePreset.CROWD_PLEASER -> {
                dao.getCrowdPleaserCandidates(
                    excludedIds = safeExcludedList,
                    limit = limit
                )
            }
            ColeShufflePreset.AUTO_DRIVE -> {
                if (canUseDirectSqlAllowed) {
                    dao.getScopedSmartShuffleCandidatesWithCooldown(
                        allowedIds = allowedTrackIds!!.toList(),
                        excludedIds = safeExcludedList,
                        applyCooldown = applyCooldown,
                        cooldownCutoffMs = cooldownCutoffMs,
                        limit = limit
                    )
                } else {
                    dao.getSmartShuffleCandidates(
                        excludedIds = safeExcludedList,
                        applyCooldown = applyCooldown,
                        cooldownCutoffMs = cooldownCutoffMs,
                        limit = limit
                    )
                }
            }
        }

        if (allowedTrackIds != null) {
            candidates = candidates.filter { it.track.id in allowedTrackIds && it.track.id !in effectiveExcluded }
        } else {
            candidates = candidates.filter { it.track.id !in effectiveExcluded }
        }

        // Progressive SQL fallbacks so queue generation never stalls on small/untagged libraries,
        // while strictly honoring allowedTrackIds when folder isolation is active.
        if (candidates.size < 12) {
            val general = if (canUseDirectSqlAllowed) {
                dao.getScopedSmartShuffleCandidatesWithCooldown(
                    allowedIds = allowedTrackIds!!.toList(),
                    excludedIds = safeExcludedList,
                    applyCooldown = applyCooldown,
                    cooldownCutoffMs = cooldownCutoffMs,
                    limit = limit
                )
            } else {
                dao.getSmartShuffleCandidates(
                    excludedIds = safeExcludedList,
                    applyCooldown = applyCooldown,
                    cooldownCutoffMs = cooldownCutoffMs,
                    limit = limit * 2
                )
            }
            candidates = (candidates + general.filter {
                it.track.id !in effectiveExcluded && (allowedTrackIds == null || it.track.id in allowedTrackIds)
            }).distinctBy { it.track.id }
        }
        if (candidates.size < 8) {
            val relaxed = if (canUseDirectSqlAllowed) {
                dao.getScopedSmartShuffleCandidates(
                    allowedIds = allowedTrackIds!!.toList(),
                    excludedIds = safeExcludedList,
                    limit = limit
                )
            } else {
                dao.getSmartShuffleCandidates(
                    excludedIds = safeExcludedList,
                    applyCooldown = 0,
                    cooldownCutoffMs = cooldownCutoffMs,
                    limit = limit * 2
                )
            }
            candidates = (candidates + relaxed.filter {
                it.track.id !in effectiveExcluded && (allowedTrackIds == null || it.track.id in allowedTrackIds)
            }).distinctBy { it.track.id }
        }
        if (candidates.isEmpty() && priorityPool.isEmpty()) {
            val onlyCurrent = currentTrack?.id?.let { listOf(it) } ?: listOf(-1L)
            candidates = if (canUseDirectSqlAllowed) {
                dao.getScopedSmartShuffleCandidates(
                    allowedIds = allowedTrackIds!!.toList(),
                    excludedIds = onlyCurrent,
                    limit = limit
                )
            } else {
                dao.getSmartShuffleCandidates(
                    excludedIds = onlyCurrent,
                    applyCooldown = 0,
                    cooldownCutoffMs = cooldownCutoffMs,
                    limit = limit * 2
                )
            }.filter {
                it.track.id !in profileDislikedIds && (allowedTrackIds == null || it.track.id in allowedTrackIds)
            }
        }

        val merged = (priorityPool + candidates).distinctBy { it.track.id }
        val scoped = if (allowedTrackIds != null) {
            merged.filter { it.track.id in allowedTrackIds }
        } else {
            merged
        }
        if (profileBlockRules.isNotEmpty()) {
            scoped.filterNot { isTrackBlockedByRules(it.track, profileBlockRules) }
        } else {
            scoped
        }
    }

    // --- Smarter ColeShuffle: Per-Profile Likes/Dislikes, Artist/Folder Prefs, Non-Destructive Blocklist ---

    fun observeProfileTrackRatings(profileId: Long): Flow<List<ProfileTrackRatingEntity>> =
        dao.observeProfileTrackRatings(profileId)

    suspend fun getProfileTrackRatingsSnapshot(profileId: Long): List<ProfileTrackRatingEntity> =
        withContext(Dispatchers.IO) { dao.getProfileTrackRatingsSnapshot(profileId) }

    suspend fun setProfileTrackRating(profileId: Long, trackId: Long, rating: Int) =
        withContext(Dispatchers.IO) {
            if (profileId <= 0L || trackId <= 0L) return@withContext
            val clamped = rating.coerceIn(-1, 1)
            if (clamped == 0) {
                dao.deleteProfileTrackRating(profileId, trackId)
            } else {
                dao.upsertProfileTrackRating(
                    ProfileTrackRatingEntity(
                        profileId = profileId,
                        trackId = trackId,
                        rating = clamped
                    )
                )
            }
        }

    suspend fun toggleTrackLike(profileId: Long, trackId: Long): TrackLikeState =
        withContext(Dispatchers.IO) {
            if (profileId <= 0L || trackId <= 0L) return@withContext TrackLikeState.NEUTRAL
            val existing = dao.getProfileTrackRating(profileId, trackId)?.rating ?: 0
            val next = if (existing == 1) 0 else 1
            setProfileTrackRating(profileId, trackId, next)
            TrackLikeState.fromRating(next)
        }

    suspend fun toggleTrackDislike(profileId: Long, trackId: Long): TrackLikeState =
        withContext(Dispatchers.IO) {
            if (profileId <= 0L || trackId <= 0L) return@withContext TrackLikeState.NEUTRAL
            val existing = dao.getProfileTrackRating(profileId, trackId)?.rating ?: 0
            val next = if (existing == -1) 0 else -1
            setProfileTrackRating(profileId, trackId, next)
            TrackLikeState.fromRating(next)
        }

    fun observeProfileArtistPreferences(profileId: Long): Flow<List<ProfileArtistPreferenceEntity>> =
        dao.observeProfileArtistPreferences(profileId)

    suspend fun getProfileArtistPreferencesSnapshot(profileId: Long): List<ProfileArtistPreferenceEntity> =
        withContext(Dispatchers.IO) { dao.getProfileArtistPreferencesSnapshot(profileId) }

    suspend fun setArtistOrFolderPreference(
        profileId: Long,
        scope: ArtistPreferenceScope,
        rawName: String,
        sentiment: Int
    ): Boolean = withContext(Dispatchers.IO) {
        if (profileId <= 0L) return@withContext false
        if (scope == ArtistPreferenceScope.ARTIST && !PlaceholderTagGuard.isMeaningfulArtist(rawName)) {
            return@withContext false
        }
        val normKey = PlaceholderTagGuard.normalize(rawName)
        if (normKey.isBlank()) return@withContext false
        val clamped = sentiment.coerceIn(-1, 1)
        if (clamped == 0) {
            dao.deleteProfileArtistPreference(profileId, scope.key, normKey)
        } else {
            dao.upsertProfileArtistPreference(
                ProfileArtistPreferenceEntity(
                    profileId = profileId,
                    scopeType = scope.key,
                    normalizedKey = normKey,
                    displayName = rawName.trim(),
                    sentiment = clamped
                )
            )
        }
        true
    }

    suspend fun clearArtistOrFolderPreference(
        profileId: Long,
        scopeType: String,
        normalizedKey: String
    ) = withContext(Dispatchers.IO) {
        dao.deleteProfileArtistPreference(profileId, scopeType, normalizedKey)
    }

    fun observeProfileBlocklist(profileId: Long): Flow<List<ProfileBlockRuleEntity>> =
        dao.observeProfileBlocklist(profileId)

    suspend fun getProfileBlocklistSnapshot(profileId: Long): List<ProfileBlockRuleEntity> =
        withContext(Dispatchers.IO) { dao.getProfileBlocklistSnapshot(profileId) }

    suspend fun addBlockRuleForTrack(
        profileId: Long,
        track: TrackEntity,
        targetType: BlockTargetType
    ): Boolean = withContext(Dispatchers.IO) {
        if (profileId <= 0L) return@withContext false
        val (key, label) = when (targetType) {
            BlockTargetType.TRACK -> PlaceholderTagGuard.trackBlockKey(track) to track.title
            BlockTargetType.ALBUM -> {
                if (!PlaceholderTagGuard.isMeaningfulAlbum(track.album)) return@withContext false
                PlaceholderTagGuard.normalize(track.album) to track.album.trim()
            }
            BlockTargetType.ARTIST -> {
                if (!PlaceholderTagGuard.isMeaningfulArtist(track.artist)) return@withContext false
                PlaceholderTagGuard.normalize(track.artist) to track.artist.trim()
            }
        }
        if (key.isBlank()) return@withContext false
        dao.upsertProfileBlockRule(
            ProfileBlockRuleEntity(
                profileId = profileId,
                targetType = targetType.key,
                normalizedKey = key,
                displayLabel = label
            )
        )
        true
    }

    suspend fun removeBlockRuleById(ruleId: Long) = withContext(Dispatchers.IO) {
        dao.deleteProfileBlockRuleById(ruleId)
    }

    fun isTrackBlockedByRules(
        track: TrackEntity,
        rules: List<ProfileBlockRuleEntity>
    ): Boolean {
        if (rules.isEmpty()) return false
        val trackKey = PlaceholderTagGuard.trackBlockKey(track)
        val artistNorm = PlaceholderTagGuard.normalize(track.artist)
        val albumNorm = PlaceholderTagGuard.normalize(track.album)
        return rules.any { rule ->
            when (BlockTargetType.fromKey(rule.targetType)) {
                BlockTargetType.TRACK -> trackKey == rule.normalizedKey
                BlockTargetType.ARTIST -> artistNorm.isNotBlank() && artistNorm == rule.normalizedKey
                BlockTargetType.ALBUM -> albumNorm.isNotBlank() && albumNorm == rule.normalizedKey
            }
        }
    }

    fun filterUnblockedTracks(
        tracks: List<TrackEntity>,
        rules: List<ProfileBlockRuleEntity>
    ): List<TrackEntity> {
        if (rules.isEmpty()) return tracks
        return tracks.filterNot { isTrackBlockedByRules(it, rules) }
    }

    suspend fun getUnblockedScopedTracksForProfile(profileId: Long): List<TrackEntity> =
        withContext(Dispatchers.IO) {
            val scoped = getScopedTracksForProfile(profileId)
            val rules = dao.getProfileBlocklistSnapshot(profileId)
            filterUnblockedTracks(scoped, rules)
        }

    // --- Resumable Sequential Training Mode ---

    fun observeTrainingSession(profileId: Long): Flow<TrainingSessionEntity?> =
        dao.observeTrainingSession(profileId)

    suspend fun getTrainingSession(profileId: Long): TrainingSessionEntity? =
        withContext(Dispatchers.IO) { dao.getTrainingSession(profileId) }

    suspend fun startOrResumeTrainingSession(
        profileId: Long,
        eligibleTracks: List<TrackEntity>,
        previewSeconds: Int = 0,
        forceRestart: Boolean = false
    ): TrainingSessionProgress = withContext(Dispatchers.IO) {
        val existing = if (forceRestart) null else dao.getTrainingSession(profileId)
        val validTrackIds = eligibleTracks.map { it.id }.toSet()

        if (existing != null && !existing.isCompleted) {
            val savedOrder = existing.orderedTrackIdsCsv.split(',')
                .mapNotNull { it.trim().toLongOrNull() }
                .filter { it in validTrackIds }
            if (savedOrder.isNotEmpty()) {
                val missingNewIds = eligibleTracks.map { it.id }.filter { it !in savedOrder }
                val finalOrder = savedOrder + missingNewIds
                val safeIdx = existing.currentIndex.coerceIn(0, (finalOrder.size - 1).coerceAtLeast(0))
                val resumed = existing.copy(
                    orderedTrackIdsCsv = finalOrder.joinToString(","),
                    currentIndex = safeIdx,
                    previewSeconds = previewSeconds,
                    isActive = true,
                    updatedAt = System.currentTimeMillis()
                )
                dao.upsertTrainingSession(resumed)
                return@withContext resumed.toProgress()
            }
        }

        val deterministicOrder = eligibleTracks
            .sortedWith(
                compareBy<TrackEntity>(
                    { it.folderName.lowercase() },
                    { it.album.lowercase() },
                    { it.trackNumber },
                    { it.title.lowercase() }
                )
            )
            .map { it.id }

        val fresh = TrainingSessionEntity(
            profileId = profileId,
            orderedTrackIdsCsv = deterministicOrder.joinToString(","),
            currentIndex = 0,
            reviewedTrackIdsCsv = "",
            likedCount = 0,
            dislikedCount = 0,
            skippedCount = 0,
            previewSeconds = previewSeconds,
            isActive = deterministicOrder.isNotEmpty(),
            isCompleted = deterministicOrder.isEmpty(),
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertTrainingSession(fresh)
        fresh.toProgress()
    }

    suspend fun recordTrainingReview(
        profileId: Long,
        trackId: Long,
        action: String, // "LIKE" | "DISLIKE" | "SKIP" | "COMPLETE"
        nextIndex: Int? = null
    ): TrainingSessionProgress? = withContext(Dispatchers.IO) {
        val existing = dao.getTrainingSession(profileId) ?: return@withContext null
        val ordered = existing.orderedTrackIdsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }
        if (ordered.isEmpty()) return@withContext existing.toProgress()

        val reviewedSet = existing.reviewedTrackIdsCsv.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .toMutableSet()
        val newlyReviewed = reviewedSet.add(trackId)

        val likedDelta = if (action == "LIKE" && newlyReviewed) 1 else 0
        val dislikedDelta = if (action == "DISLIKE" && newlyReviewed) 1 else 0
        val skippedDelta = if (action == "SKIP" && newlyReviewed) 1 else 0

        val computedIdx = nextIndex ?: run {
            val pos = ordered.indexOf(trackId)
            if (pos >= 0) pos + 1 else existing.currentIndex + 1
        }
        val completed = reviewedSet.size >= ordered.size || computedIdx >= ordered.size
        val updated = existing.copy(
            currentIndex = computedIdx.coerceIn(0, ordered.size),
            reviewedTrackIdsCsv = reviewedSet.joinToString(","),
            likedCount = existing.likedCount + likedDelta,
            dislikedCount = existing.dislikedCount + dislikedDelta,
            skippedCount = existing.skippedCount + skippedDelta,
            isActive = if (completed) false else existing.isActive,
            isCompleted = completed,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertTrainingSession(updated)
        updated.toProgress()
    }

    suspend fun setTrainingSessionActive(profileId: Long, isActive: Boolean) =
        withContext(Dispatchers.IO) {
            val existing = dao.getTrainingSession(profileId) ?: return@withContext
            dao.upsertTrainingSession(
                existing.copy(
                    isActive = isActive,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

    suspend fun clearTrainingSession(profileId: Long) = withContext(Dispatchers.IO) {
        dao.deleteTrainingSession(profileId)
    }

    // --- Track Lyric Sync Timing Offsets ---

    fun observeTrackLyricOffset(trackKey: String): Flow<TrackLyricOffsetEntity?> =
        dao.observeTrackLyricOffset(trackKey)

    suspend fun getTrackLyricOffsetMs(trackKey: String): Long =
        withContext(Dispatchers.IO) { dao.getTrackLyricOffset(trackKey)?.offsetMs ?: 0L }

    suspend fun setTrackLyricOffsetMs(trackKey: String, offsetMs: Long): Long =
        withContext(Dispatchers.IO) {
            val clamped = offsetMs.coerceIn(-15_000L, 15_000L)
            dao.upsertTrackLyricOffset(
                TrackLyricOffsetEntity(
                    trackKey = trackKey,
                    offsetMs = clamped
                )
            )
            clamped
        }

    // --- Smart Auto-Playlists & DashBeat Wrapped Stats ---

    fun buildSmartAutoPlaylists(
        scopedUnblockedTracks: List<TrackEntity>,
        telemetryList: List<TrackTelemetryEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<SmartAutoPlaylist> {
        if (scopedUnblockedTracks.isEmpty()) return emptyList()
        val telById = telemetryList.associateBy { it.trackId }

        val recentlyAdded = scopedUnblockedTracks
            .sortedByDescending { it.dateAdded }
            .take(25)

        val cutoff180d = nowMs - ONE_HUNDRED_EIGHTY_DAYS_MS
        val forgottenGems = scopedUnblockedTracks
            .filter { tr ->
                val tel = telById[tr.id]
                tel == null || tel.playCount == 0 || (tel.lastPlayedAt in 1L..cutoff180d)
            }
            .sortedBy { telById[it.id]?.playCount ?: 0 }
            .take(25)

        val mostPlayed = scopedUnblockedTracks
            .filter { (telById[it.id]?.playCount ?: 0) >= 1 }
            .sortedWith(
                compareByDescending<TrackEntity> { telById[it.id]?.playCount ?: 0 }
                    .thenByDescending { telById[it.id]?.lastCompletedAt ?: 0L }
            )
            .take(25)

        val chillKeywords = listOf("chill", "lofi", "lo-fi", "ambient", "jazz", "acoustic", "soul", "r&b", "ballad", "slow")
        val lateNightChill = scopedUnblockedTracks
            .filter { tr ->
                val tel = telById[tr.id]
                val nightFavored = (tel?.nightPlays ?: 0) > 0 &&
                    (tel?.nightPlays ?: 0) >= (tel?.morningPlays ?: 0)
                val slowTempo = tr.bpm != null && tr.bpm in 40..108
                val genreMatch = !tr.genre.isNullOrBlank() &&
                    chillKeywords.any { kw -> tr.genre.contains(kw, ignoreCase = true) }
                nightFavored || slowTempo || genreMatch
            }
            .sortedByDescending { telById[it.id]?.nightPlays ?: 0 }
            .take(25)

        return buildList {
            if (recentlyAdded.isNotEmpty()) {
                add(SmartAutoPlaylist(SmartAutoPlaylistKind.RECENTLY_ADDED, recentlyAdded))
            }
            if (forgottenGems.isNotEmpty()) {
                add(SmartAutoPlaylist(SmartAutoPlaylistKind.FORGOTTEN_GEMS, forgottenGems))
            }
            if (mostPlayed.isNotEmpty()) {
                add(SmartAutoPlaylist(SmartAutoPlaylistKind.MOST_PLAYED, mostPlayed))
            }
            if (lateNightChill.isNotEmpty()) {
                add(SmartAutoPlaylist(SmartAutoPlaylistKind.LATE_NIGHT_CHILL, lateNightChill))
            }
        }
    }

    suspend fun buildWrappedStats(
        profileId: Long,
        profileName: String,
        scopedTracks: List<TrackEntity>
    ): DashBeatWrappedStats = withContext(Dispatchers.IO) {
        val scopedById = scopedTracks.associateBy { it.id }
        val scopedIds = scopedById.keys
        val allTelemetry = dao.getAllTelemetrySnapshot().filter { it.trackId in scopedIds }
        val ratings = dao.getProfileTrackRatingsSnapshot(profileId)
        val artistPrefs = dao.getProfileArtistPreferencesSnapshot(profileId)
        val blockRules = dao.getProfileBlocklistSnapshot(profileId)
        val training = dao.getTrainingSession(profileId)?.toProgress()

        val totalPlays = allTelemetry.sumOf { it.playCount }
        val totalSkips = allTelemetry.sumOf { it.skipCount }
        val totalAttempts = (totalPlays + totalSkips).coerceAtLeast(1)
        val completionRate = ((totalPlays.toFloat() / totalAttempts.toFloat()) * 100f).toInt().coerceIn(0, 100)

        val folderCounts = mutableMapOf<String, Int>()
        allTelemetry.forEach { tel ->
            val track = scopedById[tel.trackId] ?: return@forEach
            val folder = track.folderName.ifBlank { "Local" }
            folderCounts[folder] = (folderCounts[folder] ?: 0) + tel.playCount
        }
        val topFolders = folderCounts.entries
            .filter { it.value > 0 }
            .sortedByDescending { it.value }
            .take(5)
            .map { FolderPlayCount(it.key, it.value) }

        val topTracks = allTelemetry
            .filter { it.playCount > 0 }
            .sortedByDescending { it.playCount }
            .take(5)
            .mapNotNull { tel -> scopedById[tel.trackId]?.let { TrackPlaySummary(it, tel.playCount) } }

        DashBeatWrappedStats(
            profileName = profileName,
            totalScopedTracks = scopedTracks.size,
            totalPlays = totalPlays,
            totalSkips = totalSkips,
            completionRatePercent = completionRate,
            morningPlays = allTelemetry.sumOf { it.morningPlays },
            afternoonPlays = allTelemetry.sumOf { it.afternoonPlays },
            nightPlays = allTelemetry.sumOf { it.nightPlays },
            highSpeedPlays = allTelemetry.sumOf { it.highSpeedPlays },
            likedTracksCount = ratings.count { it.rating > 0 },
            dislikedTracksCount = ratings.count { it.rating < 0 },
            subscribedArtistsCount = artistPrefs.count { it.scopeType == ArtistPreferenceScope.ARTIST.key && it.sentiment > 0 },
            blockedRulesCount = blockRules.size,
            trainingReviewedCount = training?.reviewedCount ?: 0,
            trainingTotalCount = training?.totalTracks ?: scopedTracks.size,
            topFolders = topFolders,
            topTracks = topTracks
        )
    }

    // --- JSON Export / Import for Smarter ColeShuffle Brain ---

    suspend fun exportColeShuffleBrainJson(profileId: Long): String = withContext(Dispatchers.IO) {
        val profile = dao.getProfileById(profileId)
        val allTracks = dao.getAllTracksSnapshot()
        val tracksById = allTracks.associateBy { it.id }
        val telById = dao.getAllTelemetrySnapshot().associateBy { it.trackId }
        val ratings = dao.getProfileTrackRatingsSnapshot(profileId)
        val prefs = dao.getProfileArtistPreferencesSnapshot(profileId)
        val blocks = dao.getProfileBlocklistSnapshot(profileId)
        val training = dao.getTrainingSession(profileId)

        val exportedRatings = ratings.mapNotNull { r ->
            val track = tracksById[r.trackId] ?: return@mapNotNull null
            val tel = telById[r.trackId]
            ExportedTrackRatingRecord(
                matchKey = PlaceholderTagGuard.trackMatchKey(track),
                relativePath = track.relativePath,
                title = track.title,
                artist = track.artist,
                durationMs = track.durationMs,
                rating = r.rating,
                playCount = tel?.playCount ?: 0,
                skipCount = tel?.skipCount ?: 0
            )
        }

        val exportedPrefs = prefs.map {
            ExportedArtistPrefRecord(
                scopeType = it.scopeType,
                normalizedKey = it.normalizedKey,
                displayName = it.displayName,
                sentiment = it.sentiment
            )
        }

        val exportedBlocks = blocks.map {
            ExportedBlockRuleRecord(
                targetType = it.targetType,
                normalizedKey = it.normalizedKey,
                displayLabel = it.displayLabel
            )
        }

        val exportedCursor = training?.let { ts ->
            val reviewedIds = ts.reviewedTrackIdsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }
            val reviewedKeys = reviewedIds.mapNotNull { tid ->
                tracksById[tid]?.let { PlaceholderTagGuard.trackMatchKey(it) }
            }
            ExportedTrainingCursor(
                currentIndex = ts.currentIndex,
                previewSeconds = ts.previewSeconds,
                likedCount = ts.likedCount,
                dislikedCount = ts.dislikedCount,
                skippedCount = ts.skippedCount,
                isCompleted = ts.isCompleted,
                reviewedKeys = reviewedKeys
            )
        }

        ColeShuffleBrainBackup(
            profileName = profile?.name ?: "Driver",
            trackRatings = exportedRatings,
            artistPreferences = exportedPrefs,
            blockRules = exportedBlocks,
            trainingCursor = exportedCursor
        ).toJsonString()
    }

    suspend fun importColeShuffleBrainJson(profileId: Long, rawJson: String): Int =
        withContext(Dispatchers.IO) {
            val backup = ColeShuffleBrainBackup.fromJsonString(rawJson)
            val allTracks = dao.getAllTracksSnapshot()
            val byMatchKey = allTracks.associateBy { PlaceholderTagGuard.trackMatchKey(it) }
            val byRelPath = allTracks.filter { it.relativePath.isNotBlank() }
                .associateBy { PlaceholderTagGuard.normalize(it.relativePath) }
            val byTitleDur = allTracks.associateBy {
                "${PlaceholderTagGuard.normalize(it.title)}|${it.durationMs / 1000L}"
            }

            var appliedCount = 0
            backup.trackRatings.forEach { rec ->
                val matchedTrack = byMatchKey[rec.matchKey]
                    ?: rec.relativePath.takeIf { it.isNotBlank() }?.let { byRelPath[PlaceholderTagGuard.normalize(it)] }
                    ?: byTitleDur["${PlaceholderTagGuard.normalize(rec.title)}|${rec.durationMs / 1000L}"]
                if (matchedTrack != null && rec.rating != 0) {
                    dao.upsertProfileTrackRating(
                        ProfileTrackRatingEntity(
                            profileId = profileId,
                            trackId = matchedTrack.id,
                            rating = rec.rating.coerceIn(-1, 1)
                        )
                    )
                    if (rec.playCount > 0 || rec.skipCount > 0) {
                        val existingTel = dao.getTelemetryForTrack(matchedTrack.id)
                            ?: TrackTelemetryEntity(trackId = matchedTrack.id)
                        dao.upsertTelemetry(
                            existingTel.copy(
                                playCount = maxOf(existingTel.playCount, rec.playCount),
                                skipCount = maxOf(existingTel.skipCount, rec.skipCount)
                            )
                        )
                    }
                    appliedCount++
                }
            }

            backup.artistPreferences.forEach { pref ->
                if (pref.normalizedKey.isNotBlank() && pref.sentiment != 0) {
                    dao.upsertProfileArtistPreference(
                        ProfileArtistPreferenceEntity(
                            profileId = profileId,
                            scopeType = pref.scopeType,
                            normalizedKey = pref.normalizedKey,
                            displayName = pref.displayName,
                            sentiment = pref.sentiment.coerceIn(-1, 1)
                        )
                    )
                    appliedCount++
                }
            }

            backup.blockRules.forEach { rule ->
                if (rule.normalizedKey.isNotBlank()) {
                    dao.upsertProfileBlockRule(
                        ProfileBlockRuleEntity(
                            profileId = profileId,
                            targetType = rule.targetType,
                            normalizedKey = rule.normalizedKey,
                            displayLabel = rule.displayLabel
                        )
                    )
                    appliedCount++
                }
            }

            backup.trainingCursor?.let { tc ->
                val scoped = getUnblockedScopedTracksForProfile(profileId)
                val orderIds = scoped.map { it.id }
                val reviewedIds = tc.reviewedKeys.mapNotNull { key ->
                    byMatchKey[key]?.id ?: byRelPath[key]?.id
                }
                if (orderIds.isNotEmpty()) {
                    dao.upsertTrainingSession(
                        TrainingSessionEntity(
                            profileId = profileId,
                            orderedTrackIdsCsv = orderIds.joinToString(","),
                            currentIndex = tc.currentIndex.coerceIn(0, orderIds.size),
                            reviewedTrackIdsCsv = reviewedIds.joinToString(","),
                            likedCount = tc.likedCount,
                            dislikedCount = tc.dislikedCount,
                            skippedCount = tc.skippedCount,
                            previewSeconds = tc.previewSeconds,
                            isActive = false,
                            isCompleted = tc.isCompleted
                        )
                    )
                    appliedCount++
                }
            }
            appliedCount
        }

    // --- Confirmation-Gated Library Cleanup ---

    suspend fun removeTracksAfterConfirmation(trackIds: List<Long>) = withContext(Dispatchers.IO) {
        if (trackIds.isEmpty()) return@withContext
        for (chunk in trackIds.chunked(100)) {
            dao.deletePlaylistRefsForTracks(chunk)
            dao.deleteFavoriteRefsForTracks(chunk)
            dao.deleteTracksByIds(chunk)
        }
    }

    companion object {
        const val FOUR_DAYS_MS = 4L * 24L * 60L * 60L * 1000L
        const val ONE_HUNDRED_EIGHTY_DAYS_MS = 180L * 24L * 60L * 60L * 1000L
    }
}

fun TrainingSessionEntity.toProgress(): TrainingSessionProgress {
    val ordered = orderedTrackIdsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }
    val reviewed = reviewedTrackIdsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()
    return TrainingSessionProgress(
        profileId = profileId,
        orderedTrackIds = ordered,
        currentIndex = currentIndex,
        reviewedTrackIds = reviewed,
        likedCount = likedCount,
        dislikedCount = dislikedCount,
        skippedCount = skippedCount,
        previewSeconds = previewSeconds,
        isActive = isActive,
        isCompleted = isCompleted,
        updatedAt = updatedAt
    )
}
