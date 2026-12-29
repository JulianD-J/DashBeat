package com.example.playback

import android.os.SystemClock
import com.example.data.local.ColeShufflePreset
import com.example.data.local.DashBeatRepository
import com.example.data.local.FolderOwnershipMatcher
import com.example.data.local.PlaceholderTagGuard
import com.example.data.local.TimeBucket
import com.example.data.local.TrackCandidateRow
import com.example.data.local.TrackEntity
import com.example.data.local.TrackTelemetryEntity
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

data class SmartShuffleContext(
    val preset: ColeShufflePreset = ColeShufflePreset.AUTO_DRIVE,
    val currentTrack: TrackEntity? = null,
    val nowMs: Long = System.currentTimeMillis(),
    val hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    val gpsSpeedKmh: Float? = null,
    val elapsedSinceBootMs: Long = SystemClock.elapsedRealtime(),
    val recentArtistsRing: List<String> = emptyList(),
    val favoriteTrackIds: Set<Long> = emptySet(),
    val likedTrackIds: Set<Long> = emptySet(),
    val dislikedTrackIds: Set<Long> = emptySet(),
    val blockedTrackIds: Set<Long> = emptySet(),
    val subscribedArtists: Set<String> = emptySet(),
    val dislikedArtists: Set<String> = emptySet(),
    val boostedFolders: Set<String> = emptySet(),
    val cooledFolders: Set<String> = emptySet(),
    val sessionPenalizedPockets: Set<String> = emptySet(),
    val profileId: Long? = null
)

data class SmartShuffleBatchResult(
    val selectedTracks: List<TrackEntity>,
    val reasonSummary: String
)

/**
 * Pure Kotlin + SQLite-backed ColeShuffle Scoring Engine.
 * Evaluates a SQL-filtered pool of up to 60 candidate tracks against:
 *   W(T) = W_base + W_affinity + W_taste + W_acoustic + W_context - P_skip - P_artist - P_pivot
 * and performs weighted roulette-wheel selection with a 4-track artist spread ring buffer.
 */
object SmartShuffleEngine {

    const val CANDIDATE_POOL_LIMIT = 60
    const val BATCH_SELECTION_SIZE = 15
    const val ARTIST_SPREAD_WINDOW = 4
    const val BASE_WEIGHT = 50.0
    const val COLD_BOOT_WINDOW_MS = 10L * 60L * 1000L // 10 minutes
    const val HUNDRED_EIGHTY_DAYS_MS = 180L * 24L * 60L * 60L * 1000L

    fun pocketKeyForTrack(track: TrackEntity): String {
        val genreKey = PlaceholderTagGuard.normalize(track.genre)
        if (genreKey.isNotBlank()) return "genre:$genreKey"
        val folderKey = FolderOwnershipMatcher.primaryFolderInfo(track).first
        return if (folderKey.isNotBlank()) "folder:$folderKey" else ""
    }

    suspend fun generateNextBatch(
        repository: DashBeatRepository,
        context: SmartShuffleContext,
        excludedTrackIds: Set<Long>,
        allowedTrackIds: Set<Long>? = null,
        batchSize: Int = BATCH_SELECTION_SIZE,
        random: Random = Random.Default
    ): SmartShuffleBatchResult {
        val candidates = repository.querySmartShuffleCandidatePool(
            preset = context.preset,
            currentTrack = context.currentTrack,
            excludedTrackIds = excludedTrackIds + context.dislikedTrackIds + context.blockedTrackIds,
            allowedTrackIds = allowedTrackIds,
            profileId = context.profileId,
            nowMs = context.nowMs,
            limit = CANDIDATE_POOL_LIMIT
        )
        if (candidates.isEmpty()) {
            return SmartShuffleBatchResult(emptyList(), context.preset.label)
        }
        return selectWeightedBatch(
            candidates = candidates,
            context = context,
            batchSize = batchSize,
            random = random
        )
    }

    /**
     * Pure deterministic-friendly scoring & roulette-wheel batch selector over candidate rows.
     * Each picked track updates the rolling 4-artist ring buffer before selecting the next track
     * so adjacent songs in the generated 15-track queue stay diverse.
     */
    fun selectWeightedBatch(
        candidates: List<TrackCandidateRow>,
        context: SmartShuffleContext,
        batchSize: Int = BATCH_SELECTION_SIZE,
        random: Random = Random.Default
    ): SmartShuffleBatchResult {
        val eligible = candidates.filter {
            val tel = it.telemetry
            (tel?.userRating ?: 0) != -1 &&
                it.track.id !in context.dislikedTrackIds &&
                it.track.id !in context.blockedTrackIds
        }
        if (eligible.isEmpty()) {
            return SmartShuffleBatchResult(emptyList(), context.preset.label)
        }

        val remaining = eligible.toMutableList()
        val picked = ArrayList<TrackEntity>(min(batchSize, remaining.size))
        val rollingArtists = ArrayDeque<String>()
        context.recentArtistsRing
            .map { normalizeArtist(it) }
            .filter { it.isNotBlank() }
            .takeLast(ARTIST_SPREAD_WINDOW)
            .forEach { rollingArtists.addLast(it) }
        context.currentTrack?.artist?.let { curArtist ->
            val norm = normalizeArtist(curArtist)
            if (norm.isNotBlank() && rollingArtists.lastOrNull() != norm) {
                rollingArtists.addLast(norm)
                while (rollingArtists.size > ARTIST_SPREAD_WINDOW) rollingArtists.removeFirst()
            }
        }

        var referenceTrack = context.currentTrack

        repeat(min(batchSize, remaining.size)) {
            val stepContext = context.copy(
                currentTrack = referenceTrack,
                recentArtistsRing = rollingArtists.toList()
            )
            val weights = remaining.map { candidate ->
                val raw = scoreCandidate(candidate, stepContext).coerceAtLeast(1.0)
                if (raw > BASE_WEIGHT) {
                    (raw / BASE_WEIGHT).pow(1.65) * BASE_WEIGHT
                } else {
                    raw
                }
            }
            val chosenIdx = pickRouletteIndex(weights, random)
            val chosen = remaining.removeAt(chosenIdx)
            picked.add(chosen.track)

            val artistNorm = normalizeArtist(chosen.track.artist)
            if (artistNorm.isNotBlank()) {
                rollingArtists.addLast(artistNorm)
                while (rollingArtists.size > ARTIST_SPREAD_WINDOW) {
                    rollingArtists.removeFirst()
                }
            }
            referenceTrack = chosen.track
        }

        val reason = buildReasonSummary(context, picked)
        return SmartShuffleBatchResult(selectedTracks = picked, reasonSummary = reason)
    }

    /**
     * Evaluates:
     * W(T) = W_base + W_affinity + W_taste + W_acoustic + W_context - P_skip - P_artist - P_pivot
     */
    fun scoreCandidate(
        row: TrackCandidateRow,
        context: SmartShuffleContext
    ): Double {
        val track = row.track
        val tel = row.telemetry ?: TrackTelemetryEntity(trackId = track.id)

        // Hard safety: disliked or blocked tracks always score 0
        if (tel.userRating == -1 || track.id in context.dislikedTrackIds || track.id in context.blockedTrackIds) {
            return 0.0
        }

        val isFavorited = tel.userRating == 1 || track.id in context.favoriteTrackIds
        val isLiked = track.id in context.likedTrackIds
        val current = context.currentTrack
        val currentBucket = TimeBucket.fromHour(context.hourOfDay)

        // 1. Affinity Score (or Forgotten Gems / Crowd Pleaser override)
        val affinityScore = when (context.preset) {
            ColeShufflePreset.FORGOTTEN_GEMS -> {
                val isDeepCut = tel.playCount == 0 ||
                    (tel.lastPlayedAt in 1L..(context.nowMs - HUNDRED_EIGHTY_DAYS_MS))
                val deepBonus = if (isDeepCut) 35.0 else -12.0
                val favAdjust = if (isFavorited && tel.playCount == 0) 20.0 else if (isFavorited) 8.0 else 0.0
                val likeAdjust = if (isLiked && tel.playCount == 0) 28.0 else if (isLiked) 10.0 else 0.0
                deepBonus + favAdjust + likeAdjust
            }
            ColeShufflePreset.CROWD_PLEASER -> {
                val crowdBonus = if (tel.playCount >= 2 && tel.skipCount == 0) {
                    20.0 + min(tel.playCount * 3.0, 25.0)
                } else {
                    0.0
                }
                val favBonus = if (isFavorited) 36.0 else 0.0
                val likeBonus = if (isLiked) 46.0 else 0.0
                crowdBonus + favBonus + likeBonus
            }
            ColeShufflePreset.AUTO_DRIVE, ColeShufflePreset.VIBE_LOCK -> {
                val playBonus = min(tel.playCount * 3.0, 25.0)
                val favBonus = if (isFavorited) 36.0 else 0.0
                val likeBonus = if (isLiked) 46.0 else 0.0
                val discoveryBonus = if (tel.playCount == 0) 10.0 else 0.0
                playBonus + favBonus + likeBonus + discoveryBonus
            }
        }

        // 1b. Artist Subscribe/Dislike & Folder Boost/Cool-down Signals
        var tasteDelta = 0.0
        val artistNormFull = PlaceholderTagGuard.normalize(track.artist)
        val artistNormBase = normalizeArtist(track.artist)
        if (artistNormFull in context.subscribedArtists || artistNormBase in context.subscribedArtists) {
            tasteDelta += 30.0
        }
        if (artistNormFull in context.dislikedArtists || artistNormBase in context.dislikedArtists) {
            tasteDelta -= 45.0
        }
        val candFolderKey = FolderOwnershipMatcher.primaryFolderInfo(track).first
        if (candFolderKey.isNotBlank()) {
            if (candFolderKey in context.boostedFolders) tasteDelta += 20.0
            if (candFolderKey in context.cooledFolders) tasteDelta -= 30.0
        }

        // 2. Acoustic & Metadata Bridge
        var acousticScore = 0.0
        if (current != null) {
            val sameGenre = !track.genre.isNullOrBlank() &&
                !current.genre.isNullOrBlank() &&
                track.genre.equals(current.genre, ignoreCase = true)
            if (sameGenre) {
                acousticScore += if (context.preset == ColeShufflePreset.VIBE_LOCK) 25.0 else 15.0
            }

            val candBpm = track.bpm
            val curBpm = current.bpm
            if (candBpm != null && curBpm != null) {
                val diff = abs(candBpm - curBpm)
                val tolerance = if (context.preset == ColeShufflePreset.VIBE_LOCK) 10 else 15
                if (diff <= tolerance) {
                    acousticScore += if (context.preset == ColeShufflePreset.VIBE_LOCK) 22.0 else 12.0
                }
            }

            val candYear = track.releaseYear
            val curYear = current.releaseYear
            if (candYear != null && curYear != null && abs(candYear - curYear) <= 5) {
                acousticScore += 8.0
            }

            // Folder-crate affinity fallback: keeps untagged old MP3/WAV tracks cohesive without treating generic default "Local" as a crate
            val genericFolderPlaceholders = setOf("", "local", "music", "device", "unknown", "audio")
            val curFolder = FolderOwnershipMatcher.primaryFolderInfo(current).first
            val isExplicitRealCrate = candFolderKey !in genericFolderPlaceholders && curFolder !in genericFolderPlaceholders
            val sameCrate = isExplicitRealCrate && (
                candFolderKey == curFolder ||
                    (track.folderName.isNotBlank() && track.folderName.equals(current.folderName, ignoreCase = true))
                )
            if (sameCrate) {
                acousticScore += if (context.preset == ColeShufflePreset.VIBE_LOCK) 18.0 else 12.0
            }
        }

        // 3. Car Context Bonus
        var contextScore = 0.0
        val dominantBucket = dominantTimeBucket(tel)
        if (dominantBucket == currentBucket) {
            contextScore += 10.0
        }

        val speed = context.gpsSpeedKmh
        val trackBpm = track.bpm
        if (speed != null) {
            if (speed > 70f && trackBpm != null && trackBpm >= 115) {
                contextScore += 12.0
            } else if (speed in 0.1f..29.9f && trackBpm != null && trackBpm <= 105) {
                contextScore += 8.0
            }
        }

        val isColdBootWindow = context.elapsedSinceBootMs in 0L until COLD_BOOT_WINDOW_MS
        if (isColdBootWindow && tel.playCount >= 3 && tel.skipCount == 0) {
            contextScore += 15.0
        }

        // 4. Penalties (Skips, Artist Spread Ring, Skip-Streak Auto-Pivot Pocket)
        val skipPenalty = min(tel.skipCount * 6.0, 35.0)
        val normArtist = normalizeArtist(track.artist)
        val recentSet = context.recentArtistsRing
            .takeLast(ARTIST_SPREAD_WINDOW)
            .map { normalizeArtist(it) }
            .toSet()
        val artistPenalty = if (normArtist.isNotBlank() && normArtist in recentSet) 100.0 else 0.0
        val pocketKey = pocketKeyForTrack(track)
        val pivotPenalty = if (pocketKey.isNotBlank() && pocketKey in context.sessionPenalizedPockets) 35.0 else 0.0

        return BASE_WEIGHT + affinityScore + tasteDelta + acousticScore + contextScore - skipPenalty - artistPenalty - pivotPenalty
    }

    private fun dominantTimeBucket(tel: TrackTelemetryEntity): TimeBucket? {
        val m = tel.morningPlays
        val a = tel.afternoonPlays
        val n = tel.nightPlays
        val max = maxOf(m, a, n)
        if (max <= 0) return null
        return when (max) {
            m -> TimeBucket.MORNING
            a -> TimeBucket.AFTERNOON
            else -> TimeBucket.NIGHT
        }
    }

    private fun pickRouletteIndex(weights: List<Double>, random: Random): Int {
        if (weights.size <= 1) return 0
        val total = weights.sum()
        if (total <= 0.0) return random.nextInt(weights.size)
        var cursor = random.nextDouble() * total
        for (i in weights.indices) {
            cursor -= weights[i]
            if (cursor <= 0.0) return i
        }
        return weights.lastIndex
    }

    private fun normalizeArtist(raw: String): String {
        val lower = raw.trim().lowercase()
        if (lower == "unknown artist" || lower == "<unknown>") return ""
        return lower
            .substringBefore(" feat")
            .substringBefore(" ft.")
            .substringBefore(" &")
            .substringBefore(",")
            .trim()
    }

    private fun buildReasonSummary(context: SmartShuffleContext, pickedTracks: List<TrackEntity>): String {
        val firstPick = pickedTracks.firstOrNull()
        val parts = mutableListOf(context.preset.label)
        val speed = context.gpsSpeedKmh
        when {
            speed != null && speed > 70f -> parts.add("Highway ${speed.toInt()} km/h")
            speed != null && speed in 0.1f..29.9f -> parts.add("City Cruise")
            else -> parts.add(
                when (TimeBucket.fromHour(context.hourOfDay)) {
                    TimeBucket.MORNING -> "Morning Drive"
                    TimeBucket.AFTERNOON -> "Day Drive"
                    TimeBucket.NIGHT -> "Night Drive"
                }
            )
        }
        val boostedLikes = pickedTracks.count { it.id in context.likedTrackIds || it.id in context.favoriteTrackIds }
        val hint = when {
            boostedLikes > 0 -> "$boostedLikes Liked/Fav"
            firstPick?.bpm != null -> "${firstPick.bpm} BPM"
            !firstPick?.genre.isNullOrBlank() -> firstPick?.genre
            !firstPick?.folderName.isNullOrBlank() -> "Crate: ${firstPick?.folderName}"
            else -> null
        }
        hint?.let { parts.add(it) }
        return parts.joinToString(" • ")
    }
}
