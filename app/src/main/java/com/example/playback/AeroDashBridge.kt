package com.example.playback

import android.content.Context
import android.content.Intent
import androidx.media3.common.C
import androidx.media3.common.Player
import com.example.BuildConfig
import com.example.media.AlbumArtCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AeroDashSyncSnapshot(
    val lastBroadcastTimestampMs: Long = 0L,
    val lastCommandReceived: String? = null,
    val lastCommandTimestampMs: Long = 0L,
    val lastTrackTitle: String = "",
    val lastActiveProfile: String = "",
    val lastVolumeLevel: Float = 1.0f,
    val lastSearchSummary: String = "",
    val broadcastCount: Int = 0
)

data class AeroDashCommandPayload(
    val command: String,
    val seekPositionMs: Long = 0L,
    val volumeLevel: Float? = null,
    val deltaSteps: Int = 1,
    val duckLevel: Float = 0.15f,
    val requestId: String = "",
    val searchQuery: String = "",
    val normalizedQuery: String = "",
    val searchType: String = "ANY",
    val language: String = "es"
) {
    fun writeToIntent(intent: Intent): Intent = intent.apply {
        putExtra(AeroDashBridge.EXTRA_COMMAND, command)
        putExtra(AeroDashBridge.EXTRA_SEEK_POSITION_MS, seekPositionMs)
        if (volumeLevel != null) {
            putExtra(AeroDashBridge.EXTRA_VOLUME_LEVEL, volumeLevel)
        }
        putExtra(AeroDashBridge.EXTRA_DELTA_STEPS, deltaSteps)
        putExtra(AeroDashBridge.EXTRA_DUCK_LEVEL, duckLevel)
        putExtra(AeroDashBridge.EXTRA_REQUEST_ID, requestId)
        putExtra(AeroDashBridge.EXTRA_SEARCH_QUERY, searchQuery)
        putExtra(AeroDashBridge.EXTRA_NORMALIZED_QUERY, normalizedQuery)
        putExtra(AeroDashBridge.EXTRA_SEARCH_TYPE, searchType)
        putExtra(AeroDashBridge.EXTRA_LANGUAGE, language)
    }

    companion object {
        fun fromIntent(intent: Intent): AeroDashCommandPayload? {
            val command = intent.getStringExtra(AeroDashBridge.EXTRA_COMMAND)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: return null
            return AeroDashCommandPayload(
                command = command,
                seekPositionMs = intent.getLongExtra(AeroDashBridge.EXTRA_SEEK_POSITION_MS, 0L),
                volumeLevel = extractOptionalFloat(intent, AeroDashBridge.EXTRA_VOLUME_LEVEL),
                deltaSteps = intent.getIntExtra(AeroDashBridge.EXTRA_DELTA_STEPS, 1).coerceAtLeast(1),
                duckLevel = (extractOptionalFloat(intent, AeroDashBridge.EXTRA_DUCK_LEVEL) ?: 0.15f).coerceIn(0f, 1f),
                requestId = intent.getStringExtra(AeroDashBridge.EXTRA_REQUEST_ID).orEmpty(),
                searchQuery = intent.getStringExtra(AeroDashBridge.EXTRA_SEARCH_QUERY).orEmpty(),
                normalizedQuery = intent.getStringExtra(AeroDashBridge.EXTRA_NORMALIZED_QUERY).orEmpty(),
                searchType = intent.getStringExtra(AeroDashBridge.EXTRA_SEARCH_TYPE) ?: "ANY",
                language = intent.getStringExtra(AeroDashBridge.EXTRA_LANGUAGE) ?: "es"
            )
        }

        private fun extractOptionalFloat(intent: Intent, key: String): Float? {
            if (!intent.hasExtra(key)) return null
            @Suppress("DEPRECATION")
            val raw = intent.extras?.get(key)
            return when (raw) {
                is Float -> raw
                is Double -> raw.toFloat()
                is Int -> raw.toFloat()
                is Long -> raw.toFloat()
                is String -> raw.toFloatOrNull()
                else -> intent.getFloatExtra(key, Float.NaN).takeIf { !it.isNaN() }
            }
        }
    }
}

/**
 * Direct explicit Broadcast Bridge between DashBeat and the AeroDash Car Launcher
 * (packageId = "com.aistudio.aerodash.launcher").
 *
 * Compatible with Android 10 (API 29) head units and minSdk 26+.
 */
class AeroDashBridge(
    private val context: Context,
    private val albumArtCache: AlbumArtCache,
    private val volumeProvider: (() -> Float)? = null
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedArtKey: String? = null

    @Volatile
    private var cachedArtBytes: ByteArray? = null

    @Volatile
    private var inFlightArtKey: String? = null

    @Volatile
    var currentActiveProfileName: String = ""
        private set

    @Volatile
    var currentActiveProfileSeat: String = ""
        private set

    @Volatile
    var currentShuffleModeName: String = "OFF"
        private set

    private val _syncStatus = MutableStateFlow(AeroDashSyncSnapshot())
    val syncStatus: StateFlow<AeroDashSyncSnapshot> = _syncStatus.asStateFlow()

    fun setActiveProfileInfo(profileName: String, seatLabel: String) {
        currentActiveProfileName = profileName
        currentActiveProfileSeat = seatLabel
        _syncStatus.value = _syncStatus.value.copy(lastActiveProfile = profileName)
    }

    fun setShuffleModeName(modeName: String) {
        currentShuffleModeName = modeName
    }

    fun recordCommandReceived(command: String) {
        _syncStatus.value = _syncStatus.value.copy(
            lastCommandReceived = command,
            lastCommandTimestampMs = System.currentTimeMillis()
        )
    }

    /**
     * Publishes live Player state to AeroDash (`com.aistudio.aerodash.launcher`).
     * Artwork decoding/JPEG compression is performed asynchronously off the main thread
     * and cached per track so 1-second periodic ticks remain zero-jank.
     */
    fun broadcastPlayerState(player: Player?, forceArtworkRefresh: Boolean = false) {
        if (player == null) return
        val currentItem = player.currentMediaItem
        val meta = currentItem?.mediaMetadata
        val title = meta?.title?.toString().orEmpty()
        val artist = meta?.artist?.toString().orEmpty()
        val album = meta?.albumTitle?.toString().orEmpty()
        val isPlaying = player.isPlaying
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val durationMs = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
            ?: meta?.extras?.getLong("duration_ms", 0L)?.takeIf { it > 0L }
            ?: 0L
        val shuffleModeName = if (currentShuffleModeName == "COLE_SHUFFLE") {
            "COLE_SHUFFLE"
        } else if (player.shuffleModeEnabled) {
            "STANDARD"
        } else {
            "OFF"
        }
        val shuffleEnabled = player.shuffleModeEnabled || shuffleModeName == "COLE_SHUFFLE"
        val aeroRepeatMode = mapMedia3RepeatToAeroDash(player.repeatMode)
        val profileSnapshot = currentActiveProfileName
        val seatSnapshot = currentActiveProfileSeat

        val nextIndex = player.nextMediaItemIndex
        val nextTitle = if (nextIndex != C.INDEX_UNSET && nextIndex in 0 until player.mediaItemCount) {
            player.getMediaItemAt(nextIndex).mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
        } else {
            null
        }

        val audioSessionId = (player as? androidx.media3.exoplayer.ExoPlayer)?.audioSessionId
            ?: meta?.extras?.getInt("audio_session_id", 0)
            ?: 0

        val trackUri = currentItem?.localConfiguration?.uri?.toString()
            ?: currentItem?.mediaId
            ?: ""
        val artUri = meta?.artworkUri?.toString()
        val artKey = "$trackUri|${artUri.orEmpty()}"

        val nonDuckedVol = (volumeProvider?.invoke() ?: player.volume).coerceIn(0f, 1f)

        // Prefer artwork bytes already attached to MediaMetadata if small enough, or cached JPEG
        val artBytes = if (!forceArtworkRefresh && cachedArtKey == artKey) {
            cachedArtBytes
        } else {
            meta?.artworkData?.takeIf { it.isNotEmpty() && it.size <= MAX_ARTWORK_BYTES }
        }

        if (artBytes == null && trackUri.isNotBlank() && (cachedArtKey != artKey || forceArtworkRefresh) && inFlightArtKey != artKey) {
            inFlightArtKey = artKey
            ioScope.launch {
                val compressed = runCatching {
                    albumArtCache.getCompressedArtworkBytesForBinder(
                        trackUri = trackUri,
                        albumArtUri = artUri,
                        maxEdgePx = MAX_ARTWORK_DIM_PX,
                        maxBytes = MAX_ARTWORK_BYTES
                    )
                }.getOrNull()
                cachedArtKey = artKey
                cachedArtBytes = compressed
                inFlightArtKey = null
                if (compressed != null) {
                    sendStateBroadcast(
                        title = title,
                        artist = artist,
                        album = album,
                        isPlaying = isPlaying,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        shuffleEnabled = shuffleEnabled,
                        repeatMode = aeroRepeatMode,
                        nextTitle = nextTitle,
                        audioSessionId = audioSessionId,
                        albumArtBytes = compressed,
                        activeProfile = profileSnapshot,
                        activeProfileSeat = seatSnapshot,
                        volumeLevel = nonDuckedVol
                    )
                }
            }
        } else if (artBytes != null && cachedArtKey != artKey) {
            cachedArtKey = artKey
            cachedArtBytes = artBytes
        }

        sendStateBroadcast(
            title = title,
            artist = artist,
            album = album,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            shuffleEnabled = shuffleEnabled,
            repeatMode = aeroRepeatMode,
            nextTitle = nextTitle,
            audioSessionId = audioSessionId,
            albumArtBytes = artBytes,
            activeProfile = profileSnapshot,
            activeProfileSeat = seatSnapshot,
            volumeLevel = nonDuckedVol
        )
    }

    fun sendStateBroadcast(
        title: String,
        artist: String,
        album: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int,
        nextTitle: String? = null,
        audioSessionId: Int = 0,
        albumArtBytes: ByteArray? = null,
        activeProfile: String = currentActiveProfileName,
        activeProfileSeat: String = currentActiveProfileSeat,
        volumeLevel: Float = volumeProvider?.invoke() ?: 1.0f,
        shuffleModeName: String = if (shuffleEnabled) currentShuffleModeName.takeIf { it != "OFF" } ?: "STANDARD" else "OFF"
    ) {
        val clampedVol = volumeLevel.coerceIn(0f, 1f)
        val intent = buildMusicStateIntent(
            title = title,
            artist = artist,
            album = album,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            nextTitle = nextTitle,
            audioSessionId = audioSessionId,
            albumArtBytes = albumArtBytes,
            activeProfile = activeProfile,
            activeProfileSeat = activeProfileSeat,
            volumeLevel = clampedVol,
            shuffleModeName = shuffleModeName
        )
        val sent = runCatching {
            context.sendBroadcast(intent)
        }.isSuccess
        if (!sent && albumArtBytes != null) {
            val lightIntent = buildMusicStateIntent(
                title = title,
                artist = artist,
                album = album,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                nextTitle = nextTitle,
                audioSessionId = audioSessionId,
                albumArtBytes = null,
                activeProfile = activeProfile,
                activeProfileSeat = activeProfileSeat,
                volumeLevel = clampedVol,
                shuffleModeName = shuffleModeName
            )
            runCatching { context.sendBroadcast(lightIntent) }
        }
        val prev = _syncStatus.value
        _syncStatus.value = prev.copy(
            lastBroadcastTimestampMs = System.currentTimeMillis(),
            lastTrackTitle = title,
            lastActiveProfile = activeProfile.ifBlank { prev.lastActiveProfile },
            lastVolumeLevel = clampedVol,
            broadcastCount = prev.broadcastCount + 1
        )
    }

    fun sendCommandResult(
        requestId: String,
        success: Boolean,
        matchedType: String,
        matchedTitle: String,
        matchedArtist: String,
        queuedCount: Int
    ) {
        val intent = buildCommandResultIntent(
            requestId = requestId,
            success = success,
            matchedType = matchedType,
            matchedTitle = matchedTitle,
            matchedArtist = matchedArtist,
            queuedCount = queuedCount
        )
        runCatching {
            context.sendBroadcast(intent)
        }
        _syncStatus.value = _syncStatus.value.copy(
            lastSearchSummary = if (success) {
                "$matchedType: ${matchedTitle.ifBlank { matchedArtist }} ($queuedCount)"
            } else {
                "NONE (0 matches)"
            }
        )
    }

    companion object {
        const val AERODASH_PACKAGE = "com.aistudio.aerodash.launcher"
        const val ACTION_MUSIC_STATE = "com.aistudio.aerodash.ACTION_MUSIC_STATE"
        const val ACTION_MUSIC_COMMAND = "com.aistudio.aerodash.ACTION_MUSIC_COMMAND"
        const val ACTION_MUSIC_COMMAND_RESULT = "com.aistudio.aerodash.ACTION_MUSIC_COMMAND_RESULT"

        // Incoming command extra keys
        const val EXTRA_COMMAND = "command"
        const val EXTRA_SEEK_POSITION_MS = "seek_position_ms"
        const val EXTRA_VOLUME_LEVEL = "volume_level"
        const val EXTRA_DELTA_STEPS = "delta_steps"
        const val EXTRA_DUCK_LEVEL = "duck_level"
        const val EXTRA_REQUEST_ID = "request_id"
        const val EXTRA_SEARCH_QUERY = "search_query"
        const val EXTRA_NORMALIZED_QUERY = "normalized_query"
        const val EXTRA_SEARCH_TYPE = "search_type"
        const val EXTRA_LANGUAGE = "language"

        // Outgoing command result extra keys
        const val EXTRA_SUCCESS = "success"
        const val EXTRA_MATCHED_TYPE = "matched_type"
        const val EXTRA_MATCHED_TITLE = "matched_title"
        const val EXTRA_MATCHED_ARTIST = "matched_artist"
        const val EXTRA_QUEUED_COUNT = "queued_count"

        // Supported commands
        const val CMD_PLAY_PAUSE = "PLAY_PAUSE"
        const val CMD_PLAY = "PLAY"
        const val CMD_PAUSE = "PAUSE"
        const val CMD_NEXT = "NEXT"
        const val CMD_PREVIOUS = "PREVIOUS"
        const val CMD_SEEK_TO = "SEEK_TO"
        const val CMD_TOGGLE_SHUFFLE = "TOGGLE_SHUFFLE"
        const val CMD_CYCLE_REPEAT = "CYCLE_REPEAT"
        const val CMD_REQUEST_STATE = "REQUEST_STATE"
        const val CMD_SET_VOLUME = "SET_VOLUME"
        const val CMD_VOLUME_UP = "VOLUME_UP"
        const val CMD_VOLUME_DOWN = "VOLUME_DOWN"
        const val CMD_MUTE = "MUTE"
        const val CMD_UNMUTE = "UNMUTE"
        const val CMD_VOICE_DUCK = "VOICE_DUCK"
        const val CMD_VOICE_UNDUCK = "VOICE_UNDUCK"
        const val CMD_SEARCH_AND_PLAY = "SEARCH_AND_PLAY"

        // State extra keys
        const val EXTRA_SOURCE_PACKAGE = "source_package"
        const val EXTRA_TITLE = "title"
        const val EXTRA_ARTIST = "artist"
        const val EXTRA_ALBUM = "album"
        const val EXTRA_IS_PLAYING = "is_playing"
        const val EXTRA_POSITION_MS = "position_ms"
        const val EXTRA_DURATION_MS = "duration_ms"
        const val EXTRA_SHUFFLE_ENABLED = "shuffle_enabled"
        const val EXTRA_SHUFFLE_MODE = "shuffle_mode"
        const val EXTRA_REPEAT_MODE = "repeat_mode"
        const val EXTRA_NEXT_TITLE = "next_title"
        const val EXTRA_AUDIO_SESSION_ID = "audio_session_id"
        const val EXTRA_ALBUM_ART_BYTES = "album_art_bytes"
        const val EXTRA_ACTIVE_PROFILE = "active_profile"
        const val EXTRA_ACTIVE_PROFILE_SEAT = "active_profile_seat"

        // Repeat modes expected by AeroDash: 0 = OFF, 1 = ALL, 2 = ONE
        const val AERO_REPEAT_OFF = 0
        const val AERO_REPEAT_ALL = 1
        const val AERO_REPEAT_ONE = 2

        const val MAX_ARTWORK_DIM_PX = 300
        const val MAX_ARTWORK_BYTES = 150 * 1024

        fun mapMedia3RepeatToAeroDash(media3RepeatMode: Int): Int {
            return when (media3RepeatMode) {
                Player.REPEAT_MODE_ALL -> AERO_REPEAT_ALL
                Player.REPEAT_MODE_ONE -> AERO_REPEAT_ONE
                else -> AERO_REPEAT_OFF
            }
        }

        fun buildMusicStateIntent(
            title: String,
            artist: String,
            album: String,
            isPlaying: Boolean,
            positionMs: Long,
            durationMs: Long,
            shuffleEnabled: Boolean,
            repeatMode: Int,
            nextTitle: String? = null,
            audioSessionId: Int = 0,
            albumArtBytes: ByteArray? = null,
            activeProfile: String? = null,
            activeProfileSeat: String? = null,
            volumeLevel: Float = 1.0f,
            sourcePackage: String = BuildConfig.APPLICATION_ID,
            shuffleModeName: String = if (shuffleEnabled) "STANDARD" else "OFF"
        ): Intent {
            return Intent(ACTION_MUSIC_STATE).apply {
                setPackage(AERODASH_PACKAGE)
                putExtra(EXTRA_SOURCE_PACKAGE, sourcePackage)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_ARTIST, artist)
                putExtra(EXTRA_ALBUM, album)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_POSITION_MS, positionMs.coerceAtLeast(0L))
                putExtra(EXTRA_DURATION_MS, durationMs.coerceAtLeast(0L))
                putExtra(EXTRA_SHUFFLE_ENABLED, shuffleEnabled)
                putExtra(EXTRA_SHUFFLE_MODE, shuffleModeName)
                putExtra(EXTRA_REPEAT_MODE, repeatMode)
                putExtra(EXTRA_VOLUME_LEVEL, volumeLevel.coerceIn(0f, 1f))
                if (!nextTitle.isNullOrBlank()) {
                    putExtra(EXTRA_NEXT_TITLE, nextTitle)
                }
                if (audioSessionId > 0) {
                    putExtra(EXTRA_AUDIO_SESSION_ID, audioSessionId)
                }
                if (albumArtBytes != null && albumArtBytes.size <= MAX_ARTWORK_BYTES) {
                    putExtra(EXTRA_ALBUM_ART_BYTES, albumArtBytes)
                }
                if (!activeProfile.isNullOrBlank()) {
                    putExtra(EXTRA_ACTIVE_PROFILE, activeProfile)
                }
                if (!activeProfileSeat.isNullOrBlank()) {
                    putExtra(EXTRA_ACTIVE_PROFILE_SEAT, activeProfileSeat)
                }
            }
        }

        fun buildCommandResultIntent(
            requestId: String,
            success: Boolean,
            matchedType: String,
            matchedTitle: String,
            matchedArtist: String,
            queuedCount: Int
        ): Intent {
            return Intent(ACTION_MUSIC_COMMAND_RESULT).apply {
                setPackage(AERODASH_PACKAGE)
                putExtra(EXTRA_REQUEST_ID, requestId)
                putExtra(EXTRA_SUCCESS, success)
                putExtra(EXTRA_MATCHED_TYPE, matchedType)
                putExtra(EXTRA_MATCHED_TITLE, matchedTitle)
                putExtra(EXTRA_MATCHED_ARTIST, matchedArtist)
                putExtra(EXTRA_QUEUED_COUNT, queuedCount)
            }
        }
    }
}
