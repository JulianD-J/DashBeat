package com.example.data.local

import android.content.Context
import android.content.SharedPreferences

data class ProfilePlaybackState(
    val lastRelativePath: String? = null,
    val lastPositionMs: Long = 0L,
    val queueIds: List<Long> = emptyList(),
    val wasPlaying: Boolean = false,
    val playlistName: String? = null
)

/**
 * Crash-proof SharedPreferences store for per-profile playback state and the 45-minute
 * "Fresh Session" ignition timer.
 *
 * Uses synchronous commit() on critical abrupt-power-loss boundaries (pause, track change,
 * audio focus loss) and fast apply() during 5-second playback heartbeats.
 */
class ProfilePlaybackStateStore(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun saveProfileState(
        profileId: Long,
        state: ProfilePlaybackState,
        commitSync: Boolean = false
    ) {
        val cappedQueueIds = if (state.queueIds.size > MAX_PERSISTED_QUEUE_IDS) {
            state.queueIds.take(MAX_PERSISTED_QUEUE_IDS)
        } else {
            state.queueIds
        }
        val editor = prefs.edit()
            .putString(key(profileId, KEY_LAST_RELATIVE_PATH), state.lastRelativePath)
            .putLong(key(profileId, KEY_LAST_POSITION_MS), state.lastPositionMs.coerceAtLeast(0L))
            .putString(key(profileId, KEY_QUEUE_IDS), cappedQueueIds.joinToString(","))
            .putBoolean(key(profileId, KEY_WAS_PLAYING), state.wasPlaying)
            .putString(key(profileId, KEY_PLAYLIST_NAME), state.playlistName)
            .putLong(KEY_LAST_ACTIVE_TIMESTAMP, System.currentTimeMillis())
        if (commitSync) {
            editor.commit()
        } else {
            editor.apply()
        }
    }

    fun getProfileState(profileId: Long): ProfilePlaybackState {
        val rawQueue = prefs.getString(key(profileId, KEY_QUEUE_IDS), "").orEmpty()
        val parsedIds = if (rawQueue.isBlank()) {
            emptyList()
        } else {
            rawQueue
                .split(',')
                .asSequence()
                .mapNotNull { it.trim().toLongOrNull() }
                .take(MAX_PERSISTED_QUEUE_IDS)
                .toList()
        }
        return ProfilePlaybackState(
            lastRelativePath = prefs.getString(key(profileId, KEY_LAST_RELATIVE_PATH), null),
            lastPositionMs = prefs.getLong(key(profileId, KEY_LAST_POSITION_MS), 0L),
            queueIds = parsedIds,
            wasPlaying = prefs.getBoolean(key(profileId, KEY_WAS_PLAYING), false),
            playlistName = prefs.getString(key(profileId, KEY_PLAYLIST_NAME), null)
        )
    }

    fun setActiveProfileId(profileId: Long, commitSync: Boolean = true) {
        val editor = prefs.edit().putLong(KEY_ACTIVE_PROFILE_ID, profileId)
        if (commitSync) editor.commit() else editor.apply()
    }

    fun getActiveProfileId(defaultId: Long = 1L): Long {
        return prefs.getLong(KEY_ACTIVE_PROFILE_ID, defaultId)
    }

    fun hasSeatMigrationCompleted(): Boolean {
        return prefs.getBoolean(KEY_SEAT_MIGRATION_V3_DONE, false)
    }

    fun markSeatMigrationCompleted(commitSync: Boolean = true) {
        val editor = prefs.edit().putBoolean(KEY_SEAT_MIGRATION_V3_DONE, true)
        if (commitSync) editor.commit() else editor.apply()
    }

    fun hasUnitedSeatMigrationV4Completed(): Boolean {
        return prefs.getBoolean(KEY_UNITED_SEAT_MIGRATION_V4_DONE, false)
    }

    fun markUnitedSeatMigrationV4Completed(commitSync: Boolean = true) {
        val editor = prefs.edit()
            .putBoolean(KEY_SEAT_MIGRATION_V3_DONE, true)
            .putBoolean(KEY_UNITED_SEAT_MIGRATION_V4_DONE, true)
        if (commitSync) editor.commit() else editor.apply()
    }

    fun updateLastActiveTimestamp(timestampMs: Long = System.currentTimeMillis(), commitSync: Boolean = false) {
        val editor = prefs.edit().putLong(KEY_LAST_ACTIVE_TIMESTAMP, timestampMs)
        if (commitSync) editor.commit() else editor.apply()
    }

    fun getLastActiveTimestamp(): Long {
        return prefs.getLong(KEY_LAST_ACTIVE_TIMESTAMP, 0L)
    }

    fun getElapsedSinceLastActiveMs(nowMs: Long = System.currentTimeMillis()): Long {
        val last = getLastActiveTimestamp()
        if (last <= 0L) return Long.MAX_VALUE
        return (nowMs - last).coerceAtLeast(0L)
    }

    /**
     * Under 45 minutes = resumed errand stop (skip prompt and resume).
     * Over 45 minutes (or first run) = fresh session (auto-play + show 6s Who's Listening).
     */
    fun isFreshSession(nowMs: Long = System.currentTimeMillis()): Boolean {
        val last = getLastActiveTimestamp()
        if (last <= 0L) return true
        return (nowMs - last) >= FRESH_SESSION_THRESHOLD_MS
    }

    fun savePlayerVolume(volume: Float, preMuteVolume: Float, isMuted: Boolean, commitSync: Boolean = false) {
        val editor = prefs.edit()
            .putFloat(KEY_PLAYER_VOLUME, volume.coerceIn(0f, 1f))
            .putFloat(KEY_PRE_MUTE_VOLUME, preMuteVolume.coerceIn(0f, 1f))
            .putBoolean(KEY_PLAYER_MUTED, isMuted)
        if (commitSync) editor.commit() else editor.apply()
    }

    fun getPlayerVolume(defaultVolume: Float = 1.0f): Float {
        return prefs.getFloat(KEY_PLAYER_VOLUME, defaultVolume).coerceIn(0f, 1f)
    }

    fun getPreMuteVolume(defaultVolume: Float = 0.7f): Float {
        return prefs.getFloat(KEY_PRE_MUTE_VOLUME, defaultVolume).coerceIn(0f, 1f)
    }

    fun isPlayerMuted(): Boolean {
        return prefs.getBoolean(KEY_PLAYER_MUTED, false)
    }

    private fun key(profileId: Long, suffix: String) = "p_${profileId}_$suffix"

    companion object {
        const val PREFS_NAME = "dashbeat_profile_playback_state"
        const val MAX_PERSISTED_QUEUE_IDS = 150
        const val FRESH_SESSION_THRESHOLD_MS = 45L * 60L * 1000L

        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        private const val KEY_LAST_ACTIVE_TIMESTAMP = "last_active_timestamp"
        private const val KEY_LAST_RELATIVE_PATH = "last_relative_path"
        private const val KEY_LAST_POSITION_MS = "last_position_ms"
        private const val KEY_QUEUE_IDS = "queue_ids"
        private const val KEY_WAS_PLAYING = "was_playing"
        private const val KEY_PLAYLIST_NAME = "playlist_name"
        private const val KEY_SEAT_MIGRATION_V3_DONE = "seat_migration_v3_done"
        private const val KEY_UNITED_SEAT_MIGRATION_V4_DONE = "united_seat_migration_v4_done"
        private const val KEY_PLAYER_VOLUME = "player_volume"
        private const val KEY_PRE_MUTE_VOLUME = "pre_mute_volume"
        private const val KEY_PLAYER_MUTED = "player_muted"
    }
}
