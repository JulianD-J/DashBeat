package com.example.data.local

import androidx.room.Embedded

/**
 * Spotify-inspired 3-state shuffle cycle:
 * Off -> Shuffle (Standard) -> ColeShuffle (Smart On-Device Scoring) -> Off
 */
enum class ShuffleMode(
    val label: String,
    val shortBadge: String
) {
    OFF("Shuffle Off", "Off"),
    STANDARD("Shuffle", "Shuffle"),
    COLE_SHUFFLE("ColeShuffle", "ColeShuffle");

    fun next(): ShuffleMode = when (this) {
        OFF -> STANDARD
        STANDARD -> COLE_SHUFFLE
        COLE_SHUFFLE -> OFF
    }

    val isEnabled: Boolean
        get() = this != OFF

    companion object {
        fun fromKey(raw: String?, legacyShuffleEnabled: Boolean = false): ShuffleMode {
            val matched = entries.find { it.name.equals(raw, ignoreCase = true) }
            if (matched != null) return matched
            return if (legacyShuffleEnabled) STANDARD else OFF
        }
    }
}

/**
 * Four one-tap automotive ColeShuffle presets from the Smart Shuffle architecture.
 */
enum class ColeShufflePreset(
    val label: String,
    val shortLabel: String,
    val subtitle: String
) {
    AUTO_DRIVE(
        label = "Auto Drive",
        shortLabel = "Auto",
        subtitle = "Balanced acoustic flow, skip decay, time-of-day & GPS speed"
    ),
    VIBE_LOCK(
        label = "Vibe Lock",
        shortLabel = "Vibe",
        subtitle = "Locks queue to current genre & ±10 BPM groove"
    ),
    FORGOTTEN_GEMS(
        label = "Forgotten Gems",
        shortLabel = "Gems",
        subtitle = "Boosts unplayed tracks & 180+ day deep cuts"
    ),
    CROWD_PLEASER(
        label = "Crowd Pleaser",
        shortLabel = "Crowd",
        subtitle = "Top completed cabin hits (2+ plays, 0 skips)"
    );

    companion object {
        fun fromKey(raw: String?): ColeShufflePreset {
            return entries.find { it.name.equals(raw, ignoreCase = true) } ?: AUTO_DRIVE
        }
    }
}

enum class TimeBucket {
    MORNING,   // 05:00 - 11:59
    AFTERNOON, // 12:00 - 18:59
    NIGHT;     // 19:00 - 04:59

    companion object {
        fun fromHour(hourOfDay: Int): TimeBucket = when (hourOfDay) {
            in 5..11 -> MORNING
            in 12..18 -> AFTERNOON
            else -> NIGHT
        }
    }
}

data class TrackCandidateRow(
    @Embedded val track: TrackEntity,
    @Embedded(prefix = "tt_") val telemetry: TrackTelemetryEntity?
)
