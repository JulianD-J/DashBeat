package com.example.data.local

import java.util.Locale

data class DiscoveredFolder(
    val folderKey: String,
    val displayName: String,
    val relativePathPrefix: String,
    val treeUri: String?,
    val trackCount: Int,
    val sourceLabel: String,
    val tracks: List<TrackEntity>,
    val ownerProfileIds: Set<Long> = emptySet(),
    val ownerProfileNames: List<String> = emptyList(),
    val ownerProfileId: Long? = ownerProfileIds.firstOrNull(),
    val ownerProfileName: String? = ownerProfileNames.takeIf { it.isNotEmpty() }?.joinToString(", "),
    val ownerAccentColorArgb: Long? = null
)

/**
 * Pure Kotlin matching & strict isolation engine for per-profile folder ownership.
 * Ensures that when JulianD owns a folder and Mom & Dad own another folder,
 * neither profile mixes tracks, queues, playlists, or ColeShuffle pools.
 */
object FolderOwnershipMatcher {

    private val multiSpaceRegex = Regex("""\s+""")

    fun normalizeFolderKey(raw: String): String {
        return raw.replace('\\', '/')
            .trim('/')
            .trim()
            .replace(multiSpaceRegex, " ")
            .lowercase(Locale.ROOT)
    }

    /**
     * Derives the canonical folder key & prefix for a track.
     * Prefer top-level relative folder (e.g. "JulianD" for "JulianD/Rock/song.mp3",
     * or folderName when relativePath is a single file or device subfolder).
     */
    fun primaryFolderInfo(track: TrackEntity): Pair<String, String> {
        val cleanedRel = track.relativePath.replace('\\', '/').trim('/')
        if (cleanedRel.contains('/')) {
            val segments = cleanedRel.split('/').filter { it.isNotBlank() }
            val topSeg = segments.dropLast(1).firstOrNull()
            if (!topSeg.isNullOrBlank()) {
                return normalizeFolderKey(topSeg) to topSeg
            }
        }
        val folder = track.folderName.trim().ifBlank { "Music" }
        return normalizeFolderKey(folder) to folder
    }

    /**
     * Returns all folder keys & path prefixes that represent a track's location
     * (most specific subfolder first, then top folder, then sourceLabel).
     */
    fun trackPathKeys(track: TrackEntity): List<String> {
        val keys = LinkedHashSet<String>()
        val cleanedRel = track.relativePath.replace('\\', '/').trim('/')
        if (cleanedRel.contains('/')) {
            val dirParts = cleanedRel.split('/').dropLast(1).filter { it.isNotBlank() }
            // Full directory prefix down to top directory
            for (len in dirParts.size downTo 1) {
                keys += normalizeFolderKey(dirParts.take(len).joinToString("/"))
            }
            // Individual parent directory names (e.g. "JulianD", "Cumbias")
            dirParts.forEach { part -> keys += normalizeFolderKey(part) }
        }
        val fn = track.folderName.trim()
        if (fn.isNotBlank()) {
            keys += normalizeFolderKey(fn)
        }
        val src = track.sourceLabel.trim()
        if (src.startsWith("USB: ", ignoreCase = true) || src.startsWith("Folder: ", ignoreCase = true)) {
            keys += normalizeFolderKey(src.substringAfter(':'))
        }
        return keys.filter { it.isNotBlank() }
    }

    fun trackMatchesOwnership(track: TrackEntity, ownership: ProfileFolderOwnershipEntity): Boolean {
        val ownKey = normalizeFolderKey(ownership.folderKey)
        val ownPrefix = normalizeFolderKey(ownership.relativePathPrefix)
        val ownDisplay = normalizeFolderKey(ownership.displayName)
        val cleanedRel = normalizeFolderKey(track.relativePath)

        if (ownPrefix.isNotBlank()) {
            if (cleanedRel == ownPrefix || cleanedRel.startsWith("$ownPrefix/")) {
                return true
            }
        }

        val candidates = trackPathKeys(track)
        if (ownKey.isNotBlank() && ownKey in candidates) return true
        if (ownDisplay.isNotBlank() && ownDisplay in candidates) return true

        return false
    }

    fun trackMatchesHint(track: TrackEntity, hint: String): Boolean {
        if (hint.isBlank()) return false
        val normHint = normalizeFolderKey(hint)
        val candidates = trackPathKeys(track)
        if (normHint in candidates) return true
        val cleanedRel = normalizeFolderKey(track.relativePath)
        if (cleanedRel.startsWith("$normHint/")) return true

        // Legacy family naming aliases
        if (normHint == "mom & dad") {
            return "mom" in candidates ||
                "dad" in candidates ||
                cleanedRel.startsWith("mom/") ||
                cleanedRel.startsWith("dad/")
        }
        if (normHint == "juliand") {
            return "julian" in candidates || cleanedRel.startsWith("julian/")
        }
        return false
    }

    /**
     * Resolves all explicit owner profile IDs for a track when one or more profiles share exclusive access
     * to a matching folder. Longest relativePathPrefix/folderKey wins when nested folders exist.
     */
    fun resolveExplicitOwnerProfileIds(
        track: TrackEntity,
        ownerships: List<ProfileFolderOwnershipEntity>
    ): Set<Long> {
        if (ownerships.isEmpty()) return emptySet()
        val matched = ownerships.filter { trackMatchesOwnership(track, it) }
        if (matched.isEmpty()) return emptySet()
        val maxSpecificity = matched.maxOf { own ->
            maxOf(own.relativePathPrefix.length, own.folderKey.length)
        }
        return matched
            .filter { own -> maxOf(own.relativePathPrefix.length, own.folderKey.length) == maxSpecificity }
            .mapTo(LinkedHashSet()) { it.profileId }
    }

    /**
     * Backwards-compatible single-owner lookup returning the primary explicit owner profile ID if any.
     */
    fun resolveExplicitOwnerProfileId(
        track: TrackEntity,
        ownerships: List<ProfileFolderOwnershipEntity>
    ): Long? = resolveExplicitOwnerProfileIds(track, ownerships).firstOrNull()

    /**
     * Strictly scopes tracks for [activeProfile].
     * Guarantees zero mix-ups:
     * 1. Any track inside a folder explicitly bound to specific user(s) is visible ONLY to those users.
     * 2. Any track inside a folder bound to [activeProfile] (or in its bound playlists) IS included.
     * 3. If [activeProfile] has at least one owned folder/playlist or matching hint tracks,
     *    only [activeProfile]'s own tracks are shown (unassigned folders stay out of JulianD's mix!).
     * 4. If [activeProfile] has NO owned tracks yet, shows only tracks not claimed by other profiles.
     */
    fun scopeTracksForProfile(
        allTracks: List<TrackEntity>,
        activeProfile: ProfileWithPlaylists?,
        allProfiles: List<ProfileWithPlaylists>,
        ownerships: List<ProfileFolderOwnershipEntity>,
        playlistTrackIdsByPlaylistId: Map<Long, Set<Long>>,
        strictIsolation: Boolean
    ): List<TrackEntity> {
        if (!strictIsolation || activeProfile == null) return allTracks
        val activeId = activeProfile.profile.id

        val activePlaylistTrackIds = activeProfile.boundPlaylists
            .flatMap { pl -> playlistTrackIdsByPlaylistId[pl.id].orEmpty() }
            .toSet()

        val otherProfiles = allProfiles.filter { it.profile.id != activeId }
        val otherPlaylistTrackIds = otherProfiles
            .flatMap { prof ->
                prof.boundPlaylists.flatMap { pl -> playlistTrackIdsByPlaylistId[pl.id].orEmpty() }
            }
            .toSet()

        val activeOwnedExplicit = ArrayList<TrackEntity>()
        val activeOwnedByHintOrPlaylist = ArrayList<TrackEntity>()
        val unclaimedTracks = ArrayList<TrackEntity>()

        val activeHasExplicitFolders = ownerships.any { it.profileId == activeId }

        for (track in allTracks) {
            val explicitOwnerIds = resolveExplicitOwnerProfileIds(track, ownerships)
            if (explicitOwnerIds.isNotEmpty()) {
                if (activeId in explicitOwnerIds) {
                    activeOwnedExplicit.add(track)
                }
                // Strictly hidden from any user NOT in explicitOwnerIds
                continue
            }

            if (track.id in activePlaylistTrackIds) {
                activeOwnedByHintOrPlaylist.add(track)
                continue
            }

            if (trackMatchesHint(track, activeProfile.profile.boundFolderHint)) {
                activeOwnedByHintOrPlaylist.add(track)
                continue
            }

            val claimedByOtherHint = otherProfiles.any { other ->
                val hint = other.profile.boundFolderHint
                hint.isNotBlank() && trackMatchesHint(track, hint)
            }
            val claimedByOtherPlaylist = track.id in otherPlaylistTrackIds
            if (!claimedByOtherHint && !claimedByOtherPlaylist) {
                unclaimedTracks.add(track)
            }
        }

        val ownedCombined = (activeOwnedExplicit + activeOwnedByHintOrPlaylist).distinctBy { it.id }
        if (activeHasExplicitFolders || ownedCombined.isNotEmpty()) {
            return ownedCombined
        }

        // Active profile hasn't claimed any folder yet -> return only tracks unclaimed by other profiles
        return unclaimedTracks
    }

    /**
     * Groups tracks into assignable folder cards with current owner metadata attached.
     */
    fun extractDiscoverableFolders(
        allTracks: List<TrackEntity>,
        playlists: List<PlaylistWithTracks>,
        profiles: List<ProfileWithPlaylists>,
        ownerships: List<ProfileFolderOwnershipEntity>
    ): List<DiscoveredFolder> {
        val profileMap = profiles.associateBy { it.profile.id }
        val grouped = LinkedHashMap<String, MutableList<TrackEntity>>()
        val displayByKey = LinkedHashMap<String, String>()
        val prefixByKey = LinkedHashMap<String, String>()

        for (track in allTracks) {
            val (key, display) = primaryFolderInfo(track)
            if (key.isBlank()) continue
            grouped.getOrPut(key) { mutableListOf() }.add(track)
            displayByKey.putIfAbsent(key, display)
            val cleanedRel = track.relativePath.replace('\\', '/').trim('/')
            val prefix = if (cleanedRel.contains('/')) {
                cleanedRel.substringBefore('/')
            } else {
                track.folderName.trim().ifBlank { display }
            }
            prefixByKey.putIfAbsent(key, prefix)
        }

        val playlistByFolderKey = playlists.associateBy { pwt ->
            normalizeFolderKey(pwt.playlist.name.removeSuffix(" USB").trim())
        }

        return grouped.entries
            .map { (key, folderTracks) ->
                val displayName = displayByKey[key] ?: key
                val prefix = prefixByKey[key] ?: displayName
                val matchedOwnerships = ownerships.filter {
                    normalizeFolderKey(it.folderKey) == key ||
                        normalizeFolderKey(it.relativePathPrefix) == normalizeFolderKey(prefix) ||
                        normalizeFolderKey(it.displayName) == key
                }
                val ownerProfiles = matchedOwnerships.mapNotNull { profileMap[it.profileId] }.distinctBy { it.profile.id }
                val ownerIds = ownerProfiles.mapTo(LinkedHashSet()) { it.profile.id }
                val ownerNames = ownerProfiles.map { it.profile.name }
                val primaryOwner = ownerProfiles.firstOrNull()
                val matchedPl = playlistByFolderKey[key]
                DiscoveredFolder(
                    folderKey = key,
                    displayName = displayName,
                    relativePathPrefix = prefix,
                    treeUri = matchedOwnerships.firstNotNullOfOrNull { it.treeUri } ?: matchedPl?.playlist?.sourceTreeUri,
                    trackCount = folderTracks.size,
                    sourceLabel = folderTracks.firstOrNull()?.sourceLabel ?: "Local",
                    tracks = folderTracks,
                    ownerProfileIds = ownerIds,
                    ownerProfileNames = ownerNames,
                    ownerProfileId = primaryOwner?.profile?.id,
                    ownerProfileName = ownerNames.takeIf { it.isNotEmpty() }?.joinToString(", "),
                    ownerAccentColorArgb = primaryOwner?.profile?.accentColorArgb
                )
            }
            .sortedBy { it.displayName.lowercase(Locale.ROOT) }
    }
}
