package com.example.data.local

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class TrackLikeState(val ratingValue: Int, val label: String) {
    DISLIKED(-1, "Disliked"),
    NEUTRAL(0, "Neutral"),
    LIKED(1, "Liked");

    companion object {
        fun fromRating(rating: Int): TrackLikeState = when {
            rating > 0 -> LIKED
            rating < 0 -> DISLIKED
            else -> NEUTRAL
        }
    }
}

enum class ArtistPreferenceScope(val key: String) {
    ARTIST("ARTIST"),
    FOLDER("FOLDER")
}

enum class BlockTargetType(val key: String, val label: String) {
    TRACK("TRACK", "Song"),
    ALBUM("ALBUM", "Album"),
    ARTIST("ARTIST", "Artist");

    companion object {
        fun fromKey(raw: String?): BlockTargetType {
            return entries.find { it.key.equals(raw, ignoreCase = true) } ?: TRACK
        }
    }
}

enum class SmartAutoPlaylistKind(val title: String, val subtitle: String) {
    RECENTLY_ADDED("Recently Added", "Freshly scanned USB & local tracks"),
    FORGOTTEN_GEMS("Forgotten Gems", "Unplayed or deep cuts waiting in your folders"),
    MOST_PLAYED("Most Played", "Your all-time high-rotation cabin anthems"),
    LATE_NIGHT_CHILL("Late-Night Chill", "Slower tempo & night-drive favorites")
}

data class SmartAutoPlaylist(
    val kind: SmartAutoPlaylistKind,
    val tracks: List<TrackEntity>
)

data class TrainingSessionProgress(
    val profileId: Long = 0L,
    val orderedTrackIds: List<Long> = emptyList(),
    val currentIndex: Int = 0,
    val reviewedTrackIds: Set<Long> = emptySet(),
    val likedCount: Int = 0,
    val dislikedCount: Int = 0,
    val skippedCount: Int = 0,
    val previewSeconds: Int = 0,
    val isActive: Boolean = false,
    val isCompleted: Boolean = false,
    val updatedAt: Long = 0L
) {
    val totalTracks: Int get() = orderedTrackIds.size
    val reviewedCount: Int get() = reviewedTrackIds.size
    val hasResumableProgress: Boolean
        get() = totalTracks > 0 && !isCompleted && (currentIndex > 0 || reviewedCount > 0)
    val completionFraction: Float
        get() = if (totalTracks == 0) 0f else (reviewedCount.toFloat() / totalTracks.toFloat()).coerceIn(0f, 1f)
}

data class FolderPlayCount(
    val folderName: String,
    val playCount: Int
)

data class TrackPlaySummary(
    val track: TrackEntity,
    val playCount: Int
)

data class DashBeatWrappedStats(
    val profileName: String,
    val totalScopedTracks: Int,
    val totalPlays: Int,
    val totalSkips: Int,
    val completionRatePercent: Int,
    val morningPlays: Int,
    val afternoonPlays: Int,
    val nightPlays: Int,
    val highSpeedPlays: Int,
    val likedTracksCount: Int,
    val dislikedTracksCount: Int,
    val subscribedArtistsCount: Int,
    val blockedRulesCount: Int,
    val trainingReviewedCount: Int,
    val trainingTotalCount: Int,
    val topFolders: List<FolderPlayCount>,
    val topTracks: List<TrackPlaySummary>
)

data class CorruptedTrackIssue(
    val track: TrackEntity,
    val reason: String,
    val fileSizeBytes: Long
)

data class DuplicateTrackGroup(
    val normalizedSignature: String,
    val keepTrack: TrackEntity,
    val duplicateTracks: List<TrackEntity>
)

data class CleanupScanResult(
    val scannedTrackCount: Int = 0,
    val corruptedTracks: List<CorruptedTrackIssue> = emptyList(),
    val duplicateGroups: List<DuplicateTrackGroup> = emptyList(),
    val scannedAtMs: Long = System.currentTimeMillis()
) {
    val totalIssueCount: Int
        get() = corruptedTracks.size + duplicateGroups.sumOf { it.duplicateTracks.size }
}

/**
 * Guards against meaningless placeholder tags on old/untagged MP3 files
 * so Subscribe/Dislike/Ban Artist or Album never accidentally targets "Unknown Artist".
 */
object PlaceholderTagGuard {
    private val ignoredValues = setOf(
        "",
        "unknown",
        "unknown artist",
        "unknown album",
        "various artists",
        "various",
        "<unknown>",
        "va",
        "track",
        "audio",
        "untitled",
        "none",
        "n/a"
    )

    fun normalize(raw: String?): String {
        return raw.orEmpty()
            .trim()
            .lowercase(Locale.US)
            .replace(Regex("\\s+"), " ")
    }

    fun isMeaningfulArtist(raw: String?): Boolean {
        val norm = normalize(raw)
        return norm.length >= 2 && norm !in ignoredValues
    }

    fun isMeaningfulAlbum(raw: String?): Boolean {
        val norm = normalize(raw)
        return norm.length >= 2 && norm !in ignoredValues
    }

    fun trackBlockKey(track: TrackEntity): String {
        return track.relativePath.takeIf { it.isNotBlank() }?.let { normalize(it) }
            ?: track.uri.trim().lowercase(Locale.US)
    }

    fun trackMatchKey(track: TrackEntity): String {
        return track.relativePath.takeIf { it.isNotBlank() }?.let { normalize(it) }
            ?: "${normalize(track.title)}|${track.durationMs / 1000L}"
    }

    fun lyricOffsetKey(track: TrackEntity): String {
        return track.relativePath.takeIf { it.isNotBlank() } ?: track.uri
    }
}

/**
 * Offline JSON serializer/deserializer for portable ColeShuffle Brain backups
 * (ratings, artist/folder preferences, blocklist, and resumable training progress).
 */
data class ExportedTrackRatingRecord(
    val matchKey: String,
    val relativePath: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val rating: Int,
    val playCount: Int,
    val skipCount: Int
)

data class ExportedArtistPrefRecord(
    val scopeType: String,
    val normalizedKey: String,
    val displayName: String,
    val sentiment: Int
)

data class ExportedBlockRuleRecord(
    val targetType: String,
    val normalizedKey: String,
    val displayLabel: String
)

data class ExportedTrainingCursor(
    val currentIndex: Int,
    val previewSeconds: Int,
    val likedCount: Int,
    val dislikedCount: Int,
    val skippedCount: Int,
    val isCompleted: Boolean,
    val reviewedKeys: List<String>
)

data class ColeShuffleBrainBackup(
    val schemaVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val profileName: String = "Driver",
    val trackRatings: List<ExportedTrackRatingRecord> = emptyList(),
    val artistPreferences: List<ExportedArtistPrefRecord> = emptyList(),
    val blockRules: List<ExportedBlockRuleRecord> = emptyList(),
    val trainingCursor: ExportedTrainingCursor? = null
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("schemaVersion", schemaVersion)
        root.put("exportedAt", exportedAt)
        root.put("profileName", profileName)

        val ratingsArr = JSONArray()
        trackRatings.forEach { rec ->
            ratingsArr.put(
                JSONObject().apply {
                    put("matchKey", rec.matchKey)
                    put("relativePath", rec.relativePath)
                    put("title", rec.title)
                    put("artist", rec.artist)
                    put("durationMs", rec.durationMs)
                    put("rating", rec.rating)
                    put("playCount", rec.playCount)
                    put("skipCount", rec.skipCount)
                }
            )
        }
        root.put("trackRatings", ratingsArr)

        val prefsArr = JSONArray()
        artistPreferences.forEach { pref ->
            prefsArr.put(
                JSONObject().apply {
                    put("scopeType", pref.scopeType)
                    put("normalizedKey", pref.normalizedKey)
                    put("displayName", pref.displayName)
                    put("sentiment", pref.sentiment)
                }
            )
        }
        root.put("artistPreferences", prefsArr)

        val blockArr = JSONArray()
        blockRules.forEach { rule ->
            blockArr.put(
                JSONObject().apply {
                    put("targetType", rule.targetType)
                    put("normalizedKey", rule.normalizedKey)
                    put("displayLabel", rule.displayLabel)
                }
            )
        }
        root.put("blockRules", blockArr)

        trainingCursor?.let { tc ->
            val revArr = JSONArray()
            tc.reviewedKeys.forEach { revArr.put(it) }
            root.put(
                "trainingCursor",
                JSONObject().apply {
                    put("currentIndex", tc.currentIndex)
                    put("previewSeconds", tc.previewSeconds)
                    put("likedCount", tc.likedCount)
                    put("dislikedCount", tc.dislikedCount)
                    put("skippedCount", tc.skippedCount)
                    put("isCompleted", tc.isCompleted)
                    put("reviewedKeys", revArr)
                }
            )
        }
        return root.toString(2)
    }

    companion object {
        fun fromJsonString(raw: String): ColeShuffleBrainBackup {
            val root = JSONObject(raw)
            val ratings = buildList {
                val arr = root.optJSONArray("trackRatings") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ExportedTrackRatingRecord(
                            matchKey = o.optString("matchKey", ""),
                            relativePath = o.optString("relativePath", ""),
                            title = o.optString("title", ""),
                            artist = o.optString("artist", ""),
                            durationMs = o.optLong("durationMs", 0L),
                            rating = o.optInt("rating", 0),
                            playCount = o.optInt("playCount", 0),
                            skipCount = o.optInt("skipCount", 0)
                        )
                    )
                }
            }
            val prefs = buildList {
                val arr = root.optJSONArray("artistPreferences") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ExportedArtistPrefRecord(
                            scopeType = o.optString("scopeType", "ARTIST"),
                            normalizedKey = o.optString("normalizedKey", ""),
                            displayName = o.optString("displayName", ""),
                            sentiment = o.optInt("sentiment", 0)
                        )
                    )
                }
            }
            val blocks = buildList {
                val arr = root.optJSONArray("blockRules") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ExportedBlockRuleRecord(
                            targetType = o.optString("targetType", "TRACK"),
                            normalizedKey = o.optString("normalizedKey", ""),
                            displayLabel = o.optString("displayLabel", "")
                        )
                    )
                }
            }
            val tcObj = root.optJSONObject("trainingCursor")
            val cursor = tcObj?.let { o ->
                val revArr = o.optJSONArray("reviewedKeys") ?: JSONArray()
                val reviewed = buildList {
                    for (i in 0 until revArr.length()) {
                        val k = revArr.optString(i, "")
                        if (k.isNotBlank()) add(k)
                    }
                }
                ExportedTrainingCursor(
                    currentIndex = o.optInt("currentIndex", 0),
                    previewSeconds = o.optInt("previewSeconds", 0),
                    likedCount = o.optInt("likedCount", 0),
                    dislikedCount = o.optInt("dislikedCount", 0),
                    skippedCount = o.optInt("skippedCount", 0),
                    isCompleted = o.optBoolean("isCompleted", false),
                    reviewedKeys = reviewed
                )
            }
            return ColeShuffleBrainBackup(
                schemaVersion = root.optInt("schemaVersion", 1),
                exportedAt = root.optLong("exportedAt", System.currentTimeMillis()),
                profileName = root.optString("profileName", "Driver"),
                trackRatings = ratings,
                artistPreferences = prefs,
                blockRules = blocks,
                trainingCursor = cursor
            )
        }
    }
}
