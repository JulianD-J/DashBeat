package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class SeatPosition(
    val shortLabel: String,
    val roleLabel: String,
    val cabinSlot: String,
    val defaultPriority: Int
) {
    FRONT_CABIN("Front Duo", "Pilot & Copilot", "Front Row", 100),
    PILOT("Pilot", "Driver Seat", "Front Left", 100),
    COPILOT("Copilot", "Passenger Seat", "Front Right", 85),
    REAR_LEFT("Back Left", "Rear Passenger", "Rear Left", 65),
    REAR_RIGHT("Back Right", "Rear Passenger", "Rear Right", 60),
    UNASSIGNED("Cabin Guest", "Custom Seat", "Flexible", 40);

    companion object {
        fun fromKey(raw: String?): SeatPosition {
            return entries.find { it.name.equals(raw, ignoreCase = true) } ?: UNASSIGNED
        }
    }
}

@Entity(tableName = "driver_profiles")
data class DriverProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val tagline: String,
    val iconKey: String,
    val accentColorArgb: Long,
    val boundFolderHint: String = "",
    val defaultPlaylistId: Long? = null,
    val autoPlayOnSelect: Boolean = true,
    val seatPosition: String = SeatPosition.UNASSIGNED.name,
    val isDefaultProfile: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bluetooth_rules",
    indices = [Index("profileId")]
)
data class BluetoothTriggerRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val ruleName: String,
    val deviceName: String,
    val macAddress: String = "",
    val deviceSignatureId: String = "",
    val deviceKind: String = "SMART_BAND",
    val matchMode: String = "EXACT_MAC",
    val triggerEvent: String = "ON_CONNECT",
    val logicOperator: String = "SINGLE",
    val secondaryEvent: String = "ON_NIGHT_TIME",
    val secondaryDeviceName: String = "",
    val secondaryMacAddress: String = "",
    val secondarySignatureId: String = "",
    val minRssiDbm: Int = -78,
    val priority: Int = 80,
    val actionsCsv: String = "SWITCH_PROFILE,AUTO_PLAY_RESUME,SHOW_TELEMETRY_BANNER",
    val targetVolumePercent: Int = 70,
    val ttsGreetingTemplate: String = "Welcome aboard {profile}. Playing your drive mix.",
    val isEnabled: Boolean = true,
    val lastTriggeredAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["uri"], unique = true),
        Index(value = ["relativePath"])
    ]
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val relativePath: String = "",
    val isUsbRelative: Boolean = false,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String? = null,
    val releaseYear: Int? = null,
    val bpm: Int? = null,
    val durationMs: Long,
    val trackNumber: Int = 0,
    val mimeType: String = "audio/mpeg",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val replayGainDb: Float? = null,
    val folderName: String = "Local",
    val sourceLabel: String = "Device",
    val albumArtUri: String? = null,
    val dateAdded: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "track_telemetry",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["lastPlayedAt"]),
        Index(value = ["userRating"])
    ]
)
data class TrackTelemetryEntity(
    @PrimaryKey val trackId: Long,
    val playCount: Int = 0,
    val skipCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val lastCompletedAt: Long = 0L,
    val morningPlays: Int = 0,
    val afternoonPlays: Int = 0,
    val nightPlays: Int = 0,
    val highSpeedPlays: Int = 0,
    val userRating: Int = 0
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val sourceType: String = SOURCE_CUSTOM,
    val sourceTreeUri: String? = null,
    val coverTrackUri: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val SOURCE_CUSTOM = "CUSTOM"
        const val SOURCE_FOLDER_IMPORT = "FOLDER_IMPORT"
        const val SOURCE_USB_IMPORT = "USB_IMPORT"
        const val SOURCE_M3U_IMPORT = "M3U_IMPORT"
    }
}

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    indices = [Index("trackId")]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "profile_playlists",
    primaryKeys = ["profileId", "playlistId"],
    indices = [Index("playlistId")]
)
data class ProfilePlaylistCrossRef(
    val profileId: Long,
    val playlistId: Long
)

@Entity(
    tableName = "profile_favorites",
    primaryKeys = ["profileId", "trackId"],
    indices = [Index("trackId")]
)
data class ProfileFavoriteCrossRef(
    val profileId: Long,
    val trackId: Long,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "profile_folder_ownership",
    foreignKeys = [
        ForeignKey(
            entity = DriverProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["profileId"]),
        Index(value = ["folderKey"]),
        Index(value = ["profileId", "folderKey"], unique = true)
    ]
)
data class ProfileFolderOwnershipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val folderKey: String,
    val displayName: String,
    val relativePathPrefix: String = "",
    val treeUri: String? = null,
    val isExclusive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

data class PlaylistWithTracks(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = PlaylistTrackCrossRef::class,
            parentColumn = "playlistId",
            entityColumn = "trackId"
        )
    )
    val tracks: List<TrackEntity>
)

data class ProfileWithPlaylists(
    @Embedded val profile: DriverProfileEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = ProfilePlaylistCrossRef::class,
            parentColumn = "profileId",
            entityColumn = "playlistId"
        )
    )
    val boundPlaylists: List<PlaylistEntity>
)

@Entity(
    tableName = "profile_track_ratings",
    primaryKeys = ["profileId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = DriverProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["trackId"]),
        Index(value = ["rating"])
    ]
)
data class ProfileTrackRatingEntity(
    val profileId: Long,
    val trackId: Long,
    val rating: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "profile_artist_prefs",
    primaryKeys = ["profileId", "scopeType", "normalizedKey"],
    foreignKeys = [
        ForeignKey(
            entity = DriverProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["profileId"])]
)
data class ProfileArtistPreferenceEntity(
    val profileId: Long,
    val scopeType: String,
    val normalizedKey: String,
    val displayName: String,
    val sentiment: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "profile_blocklist",
    foreignKeys = [
        ForeignKey(
            entity = DriverProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["profileId"]),
        Index(value = ["profileId", "targetType", "normalizedKey"], unique = true)
    ]
)
data class ProfileBlockRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val targetType: String,
    val normalizedKey: String,
    val displayLabel: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "training_sessions",
    foreignKeys = [
        ForeignKey(
            entity = DriverProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class TrainingSessionEntity(
    @PrimaryKey val profileId: Long,
    val orderedTrackIdsCsv: String = "",
    val currentIndex: Int = 0,
    val reviewedTrackIdsCsv: String = "",
    val likedCount: Int = 0,
    val dislikedCount: Int = 0,
    val skippedCount: Int = 0,
    val previewSeconds: Int = 0,
    val isActive: Boolean = false,
    val isCompleted: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "track_lyric_offsets")
data class TrackLyricOffsetEntity(
    @PrimaryKey val trackKey: String,
    val offsetMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)
