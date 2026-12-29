package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.CockpitSystemEvent
import com.example.data.local.ArtistPreferenceScope
import com.example.data.local.ColeShufflePreset
import com.example.data.local.DashBeatRepository
import com.example.data.local.PlaceholderTagGuard
import com.example.data.local.ProfilePlaybackState
import com.example.data.local.ProfilePlaybackStateStore
import com.example.data.local.ShuffleMode
import com.example.data.local.TrackEntity
import com.example.media.AlbumArtCache
import com.example.media.UsbStorageResolver
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlaybackStateSnapshot(
    val isConnected: Boolean = false,
    val isPlaying: Boolean = false,
    val currentTrack: TrackEntity? = null,
    val queue: List<TrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val coleShufflePreset: ColeShufflePreset = ColeShufflePreset.AUTO_DRIVE,
    val coleShuffleReason: String? = null,
    val currentSpeedKmh: Float? = null,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val activePlaylistName: String? = null,
    val lastHardwareKeyLabel: String? = null,
    val playbackError: String? = null,
    val pivotNotice: String? = null,
    val isTrainingPlayback: Boolean = false
)

class PlaybackController(
    private val context: Context,
    private val repository: DashBeatRepository,
    private val profileStateStore: ProfilePlaybackStateStore,
    private val usbStorageResolver: UsbStorageResolver,
    private val audioFxEngine: AudioFxEngine,
    private val albumArtCache: AlbumArtCache,
    private val aeroDashBridge: AeroDashBridge,
    private val carSpeedMonitor: CarSpeedMonitor,
    private val systemEventFlow: MutableSharedFlow<CockpitSystemEvent>,
    private val volumeController: PlayerVolumeController? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null
    private var heartbeatJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var speedCollectorJob: Job? = null
    private var replenishJob: Job? = null
    private var activeUsbRoots: List<String> = emptyList()
    private val recentNextKeyTimestamps = ArrayDeque<Long>()

    // ColeShuffle telemetry, skip-streak pivot & crossfade state
    private val sessionPlayedTrackIds = LinkedHashSet<Long>()
    private val recentArtistsRing = ArrayDeque<String>()
    private val sessionPenalizedPockets = LinkedHashSet<String>()
    private var consecutiveEarlySkips: Int = 0
    private var activeTrackedId: Long = 0L
    private var activeTrackedTrack: TrackEntity? = null
    private var activeTrackedDurationMs: Long = 0L
    private var maxObservedPositionMs: Long = 0L
    private var activeTrackCompletedRecorded: Boolean = false
    private var lastTrackTransitionAtMs: Long = 0L
    private var crossfadeOutActiveOnOutgoing: Boolean = false
    private var coleShuffleScopeIds: Set<Long>? = null
    private var coleShuffleHasCuratedActiveQueue: Boolean = false

    @Volatile
    var crossfadeSeconds: Int = 0
        private set

    @Volatile
    var replayGainEnabled: Boolean = true
        private set

    @Volatile
    private var trainingPreviewLimitSec: Int = 0

    @Volatile
    private var trainingAutoAdvanceFiredForTrackId: Long = -1L

    private val _state = MutableStateFlow(PlaybackStateSnapshot())
    val state: StateFlow<PlaybackStateSnapshot> = _state.asStateFlow()

    private val _sleepTimerMinutesRemaining = MutableStateFlow<Int?>(null)
    val sleepTimerMinutesRemaining: StateFlow<Int?> = _sleepTimerMinutesRemaining.asStateFlow()

    private val trackLookupByUri = java.util.concurrent.ConcurrentHashMap<String, TrackEntity>()
    private var consecutiveErrorSkips: Int = 0

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            audioFxEngine.setPlaying(isPlaying)
            carSpeedMonitor.setPlaybackActive(isPlaying)
            if (isPlaying) {
                consecutiveErrorSkips = 0
                startPositionTicker()
                startFiveSecondHeartbeat()
            } else {
                stopPositionTicker()
                stopFiveSecondHeartbeat()
                persistCurrentProfileState(commitSync = true, wasPlayingOverride = false)
            }
            broadcastAeroDashStateNow()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            finalizeOutgoingTrackTelemetry(reason = reason)
            syncCurrentMediaItem(mediaItem)
            beginIncomingTrackTelemetry(_state.value.currentTrack)
            persistCurrentProfileState(commitSync = true)
            maybeReplenishColeShuffleQueue()
            broadcastAeroDashStateNow()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = controller ?: return
            val playerDur = ctrl.duration.takeIf { it > 0L && it != androidx.media3.common.C.TIME_UNSET }
            val current = _state.value.currentTrack
            val dur = playerDur ?: current?.durationMs ?: 0L
            if (playerDur != null && current != null && current.durationMs <= 0L) {
                val updated = current.copy(durationMs = playerDur)
                _state.update {
                    it.copy(
                        currentTrack = updated,
                        durationMs = playerDur,
                        positionMs = ctrl.currentPosition.coerceAtLeast(0L)
                    )
                }
                scope.launch { repository.updateTrackDurationIfUnknown(current.id, playerDur) }
            }
            if (playbackState == Player.STATE_ENDED && !activeTrackCompletedRecorded && activeTrackedId > 0L) {
                maxObservedPositionMs = maxOf(maxObservedPositionMs, dur)
                finalizeOutgoingTrackTelemetry(reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            }
            _state.update {
                it.copy(
                    durationMs = dur,
                    positionMs = ctrl.currentPosition.coerceAtLeast(0L)
                )
            }
            broadcastAeroDashStateNow()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            // Only overwrite if we are not inside COLE_SHUFFLE (where ExoPlayer shuffle stays false)
            if (_state.value.shuffleMode != ShuffleMode.COLE_SHUFFLE) {
                val resolvedMode = if (shuffleModeEnabled) ShuffleMode.STANDARD else ShuffleMode.OFF
                aeroDashBridge.setShuffleModeName(resolvedMode.name)
                _state.update {
                    it.copy(
                        shuffleEnabled = resolvedMode.isEnabled,
                        shuffleMode = resolvedMode
                    )
                }
            }
            broadcastAeroDashStateNow()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
            broadcastAeroDashStateNow()
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val ctrl = controller
            val failedTitle = _state.value.currentTrack?.title ?: "esta pista"
            if (ctrl != null && ctrl.hasNextMediaItem() && consecutiveErrorSkips < 3) {
                consecutiveErrorSkips++
                _state.update {
                    it.copy(
                        playbackError = "Saltando \"$failedTitle\" (archivo no disponible)"
                    )
                }
                runCatching {
                    ctrl.seekToNextMediaItem()
                    ctrl.prepare()
                    ctrl.play()
                }
            } else {
                consecutiveErrorSkips = 0
                _state.update {
                    it.copy(
                        isPlaying = false,
                        playbackError = "No se pudo reproducir \"$failedTitle\" (${error.errorCodeName})"
                    )
                }
            }
            broadcastAeroDashStateNow()
        }
    }

    fun updateActiveUsbRoots(roots: List<String>) {
        activeUsbRoots = roots
    }

    fun connect() {
        if (speedCollectorJob == null) {
            speedCollectorJob = scope.launch {
                carSpeedMonitor.snapshot.collect { speedSnap ->
                    _state.update { it.copy(currentSpeedKmh = speedSnap.speedKmh) }
                }
            }
        }
        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            context,
            ComponentName(context, MediaPlaybackService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val ctrl = future.get()
                controller = ctrl
                ctrl.addListener(playerListener)
                val currentMode = _state.value.shuffleMode
                val effectiveShuffleMode = if (currentMode == ShuffleMode.COLE_SHUFFLE) {
                    ShuffleMode.COLE_SHUFFLE
                } else if (ctrl.shuffleModeEnabled) {
                    ShuffleMode.STANDARD
                } else {
                    currentMode
                }
                aeroDashBridge.setShuffleModeName(effectiveShuffleMode.name)
                _state.update {
                    it.copy(
                        isConnected = true,
                        isPlaying = ctrl.isPlaying,
                        shuffleEnabled = effectiveShuffleMode.isEnabled,
                        shuffleMode = effectiveShuffleMode,
                        repeatMode = ctrl.repeatMode,
                        playbackSpeed = ctrl.playbackParameters.speed,
                        positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                        durationMs = ctrl.duration.takeIf { d -> d > 0L } ?: it.durationMs
                    )
                }
                syncCurrentMediaItem(ctrl.currentMediaItem)
                beginIncomingTrackTelemetry(_state.value.currentTrack)
                if (effectiveShuffleMode == ShuffleMode.COLE_SHUFFLE &&
                    !coleShuffleHasCuratedActiveQueue &&
                    ctrl.mediaItemCount > 1 &&
                    !_state.value.isTrainingPlayback
                ) {
                    refreshColeShuffleQueue(replaceUpcomingTail = true)
                }
                if (ctrl.isPlaying) {
                    carSpeedMonitor.setPlaybackActive(true)
                    startPositionTicker()
                    startFiveSecondHeartbeat()
                }
                broadcastAeroDashStateNow()
            }
        }, MoreExecutors.directExecutor())
    }

    fun disconnect() {
        stopPositionTicker()
        stopFiveSecondHeartbeat()
        carSpeedMonitor.stopListening()
        speedCollectorJob?.cancel()
        speedCollectorJob = null
        replenishJob?.cancel()
        sleepTimerJob?.cancel()
        persistCurrentProfileState(commitSync = true)
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }

    fun updateAudioEnginePreferences(crossfadeSec: Int, replayGain: Boolean) {
        crossfadeSeconds = crossfadeSec.coerceIn(0, 6)
        replayGainEnabled = replayGain
        if (crossfadeSeconds == 0) {
            volumeController?.setCrossfadeMultiplier(1.0f)
        }
        applyEffectiveGainToController(_state.value.currentTrack)
    }

    fun clearPivotNotice() {
        _state.update { it.copy(pivotNotice = null) }
    }

    fun setTrainingPlaybackMode(active: Boolean, previewSeconds: Int = 0) {
        trainingPreviewLimitSec = if (active) previewSeconds.coerceAtLeast(0) else 0
        trainingAutoAdvanceFiredForTrackId = -1L
        _state.update { it.copy(isTrainingPlayback = active) }
    }

    private fun applyEffectiveGainToController(track: TrackEntity?) {
        val volCtrl = volumeController ?: return
        val effective = volCtrl.setReplayGainState(replayGainEnabled, track?.replayGainDb)
        runCatching { controller?.volume = effective }
    }

    fun playQueue(
        tracks: List<TrackEntity>,
        startIndex: Int = 0,
        playlistName: String? = null,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
        isTrainingSession: Boolean = false,
        trainingPreviewSec: Int = 0,
        applyColeShuffleIfEnabled: Boolean = true
    ) {
        if (tracks.isEmpty()) return
        trainingPreviewLimitSec = if (isTrainingSession) trainingPreviewSec.coerceAtLeast(0) else 0
        trainingAutoAdvanceFiredForTrackId = -1L
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)

        if (isTrainingSession) {
            coleShuffleScopeIds = null
            coleShuffleHasCuratedActiveQueue = false
        } else if (applyColeShuffleIfEnabled) {
            val isBroadLibrary = playlistName == null ||
                playlistName == "Local Library" ||
                playlistName == "Shuffled Library" ||
                playlistName.startsWith("ColeShuffle") ||
                playlistName.startsWith("More Like:") ||
                playlistName.endsWith("'s Mix") ||
                playlistName.endsWith("'s Folder")
            coleShuffleScopeIds = if (!isBroadLibrary && tracks.size >= 5) {
                tracks.map { it.id }.toSet()
            } else {
                null
            }
            coleShuffleHasCuratedActiveQueue = false
            sessionPlayedTrackIds.clear()
        }

        trackLookupByUri.clear()
        val usbRoots = activeUsbRoots.ifEmpty { usbStorageResolver.discoverMountedUsbRoots() }
        val (windowTracks, localStartIndex) = slicePlaybackWindow(tracks, safeIndex, MAX_ACTIVE_MEDIA_WINDOW)
        val mediaItems = buildMediaItems(
            tracks = windowTracks,
            artworkIndex = -1,
            usbRoots = usbRoots,
            verifyDiskIndex = localStartIndex
        )

        _state.update {
            it.copy(
                queue = windowTracks,
                currentIndex = localStartIndex,
                currentTrack = windowTracks[localStartIndex],
                activePlaylistName = playlistName,
                durationMs = windowTracks[localStartIndex].durationMs,
                positionMs = startPositionMs,
                playbackError = null,
                isTrainingPlayback = isTrainingSession
            )
        }
        beginIncomingTrackTelemetry(windowTracks[localStartIndex])
        persistCurrentProfileState(commitSync = false, wasPlayingOverride = autoPlay)

        val shouldAutoColeShuffle = applyColeShuffleIfEnabled &&
            !isTrainingSession &&
            _state.value.shuffleMode == ShuffleMode.COLE_SHUFFLE &&
            tracks.size > 1

        val ctrl = controller
        if (ctrl == null) {
            connect()
            scope.launch {
                delay(250)
                applyQueueToController(mediaItems, localStartIndex, startPositionMs, autoPlay)
                if (shouldAutoColeShuffle) {
                    refreshColeShuffleQueue(replaceUpcomingTail = true)
                }
            }
        } else {
            applyQueueToController(mediaItems, localStartIndex, startPositionMs, autoPlay)
            if (shouldAutoColeShuffle) {
                refreshColeShuffleQueue(replaceUpcomingTail = true)
            }
        }
    }

    private fun slicePlaybackWindow(
        tracks: List<TrackEntity>,
        targetIndex: Int,
        maxWindow: Int
    ): Pair<List<TrackEntity>, Int> {
        if (tracks.size <= maxWindow) return tracks to targetIndex
        val before = (maxWindow / 4).coerceAtLeast(15)
        val from = (targetIndex - before).coerceAtLeast(0)
        val to = (from + maxWindow).coerceAtMost(tracks.size)
        val adjustedFrom = (to - maxWindow).coerceAtLeast(0)
        return tracks.subList(adjustedFrom, to).toList() to (targetIndex - adjustedFrom)
    }

    private fun buildMediaItems(
        tracks: List<TrackEntity>,
        artworkIndex: Int,
        usbRoots: List<String>,
        verifyDiskIndex: Int = artworkIndex
    ): List<MediaItem> {
        return tracks.mapIndexed { idx, track ->
            val shouldVerify = idx == verifyDiskIndex || tracks.size <= 30
            val resolvedUri = usbStorageResolver.resolvePlayableUri(
                track = track,
                activeUsbRoots = usbRoots,
                verifyDiskAccess = shouldVerify
            )
            val resolvedKey = resolvedUri.toString()
            trackLookupByUri[resolvedKey] = track
            trackLookupByUri[track.uri] = track

            val extras = Bundle().apply {
                putLong("track_id", track.id)
                putString("track_uri", track.uri)
                putString("relative_path", track.relativePath.ifBlank { track.uri })
                putLong("duration_ms", track.durationMs)
            }
            val metadataBuilder = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(track.albumArtUri?.let { Uri.parse(it) })
                .setExtras(extras)

            // Artwork compression runs asynchronously via AeroDashBridge to keep play start <1s
            if (idx == artworkIndex && artworkIndex >= 0) {
                runCatching {
                    albumArtCache.getCompressedArtworkBytesForBinder(
                        trackUri = resolvedKey,
                        albumArtUri = track.albumArtUri,
                        maxBytes = 96 * 1024
                    )
                }.getOrNull()?.let { jpeg ->
                    metadataBuilder.setArtworkData(jpeg, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }

            MediaItem.Builder()
                .setMediaId(resolvedKey)
                .setUri(resolvedUri)
                .setMediaMetadata(metadataBuilder.build())
                .build()
        }
    }

    /**
     * Updates UI queue metadata when MediaPlaybackService replaces ExoPlayer's queue externally
     * (e.g., via AeroDash SEARCH_AND_PLAY voice commands) without re-preparing the player.
     */
    fun syncExternalQueue(
        tracks: List<TrackEntity>,
        startIndex: Int = 0,
        playlistName: String? = null
    ) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val usbRoots = activeUsbRoots.ifEmpty { usbStorageResolver.discoverMountedUsbRoots() }
        trackLookupByUri.clear()
        tracks.forEach { track ->
            val resolvedUri = usbStorageResolver.resolvePlayableUri(track, usbRoots).toString()
            trackLookupByUri[resolvedUri] = track
            trackLookupByUri[track.uri] = track
        }
        _state.update {
            it.copy(
                queue = tracks,
                currentIndex = safeIndex,
                currentTrack = tracks[safeIndex],
                activePlaylistName = playlistName,
                durationMs = tracks[safeIndex].durationMs,
                positionMs = 0L,
                playbackError = null
            )
        }
        beginIncomingTrackTelemetry(tracks[safeIndex])
    }

    private fun applyQueueToController(
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
        autoPlay: Boolean
    ) {
        val ctrl = controller ?: return
        ctrl.shuffleModeEnabled = _state.value.shuffleMode == ShuffleMode.STANDARD
        ctrl.setMediaItems(mediaItems, startIndex, startPositionMs)
        ctrl.prepare()
        ctrl.playWhenReady = autoPlay
        broadcastAeroDashStateNow()
    }

    fun togglePlayPause() {
        val ctrl = controller ?: return
        if (ctrl.isPlaying) {
            ctrl.pause()
        } else {
            play()
        }
    }

    fun play() {
        val ctrl = controller ?: return
        if (ctrl.mediaItemCount == 0 && _state.value.queue.isNotEmpty()) {
            playQueue(
                tracks = _state.value.queue,
                startIndex = _state.value.currentIndex.coerceAtLeast(0),
                playlistName = _state.value.activePlaylistName,
                startPositionMs = _state.value.positionMs,
                autoPlay = true
            )
        } else {
            ctrl.play()
        }
    }

    fun pause() {
        controller?.pause()
    }

    fun playIfPaused() {
        val ctrl = controller ?: return
        if (!ctrl.isPlaying) {
            play()
        }
    }

    fun pausePlayback() {
        pause()
    }

    fun clearQueue() {
        trackLookupByUri.clear()
        runCatching {
            controller?.stop()
            controller?.clearMediaItems()
        }
        _state.update {
            it.copy(
                queue = emptyList(),
                currentIndex = 0,
                currentTrack = null,
                activePlaylistName = null,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L
            )
        }
        broadcastAeroDashStateNow()
    }

    fun skipNext() {
        val ctrl = controller ?: return
        if (ctrl.hasNextMediaItem()) {
            ctrl.seekToNextMediaItem()
        } else if (ctrl.mediaItemCount > 0) {
            ctrl.seekTo(0, 0L)
        }
        if (!ctrl.isPlaying) ctrl.play()
        recordNextGestureTimestamp()
    }

    fun skipPrevious() {
        val ctrl = controller ?: return
        if (ctrl.currentPosition > 4000L) {
            ctrl.seekTo(0L)
        } else if (ctrl.hasPreviousMediaItem()) {
            ctrl.seekToPreviousMediaItem()
        } else if (ctrl.mediaItemCount > 0) {
            ctrl.seekTo(ctrl.mediaItemCount - 1, 0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val ctrl = controller ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        ctrl.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        persistCurrentProfileState(commitSync = false)
        broadcastAeroDashStateNow()
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        controller?.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun startSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _sleepTimerMinutesRemaining.value = null
            return
        }
        _sleepTimerMinutesRemaining.value = minutes
        sleepTimerJob = scope.launch {
            var remaining = minutes
            while (remaining > 0 && isActive) {
                delay(60_000L)
                remaining--
                _sleepTimerMinutesRemaining.value = remaining
            }
            if (isActive) {
                pausePlayback()
                _sleepTimerMinutesRemaining.value = null
            }
        }
    }

    fun handleHardwareMediaKey(keyCode: Int): Boolean {
        val handledLabel = when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                skipNext()
                "KEYCODE_MEDIA_NEXT ($keyCode)"
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                skipPrevious()
                "KEYCODE_MEDIA_PREVIOUS ($keyCode)"
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                if (!_state.value.isPlaying) play()
                "KEYCODE_MEDIA_PLAY ($keyCode)"
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (_state.value.isPlaying) pause()
                "KEYCODE_MEDIA_PAUSE ($keyCode)"
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                togglePlayPause()
                "KEYCODE_MEDIA_PLAY_PAUSE ($keyCode)"
            }
            else -> null
        }
        if (handledLabel != null) {
            _state.update { it.copy(lastHardwareKeyLabel = handledLabel) }
            return true
        }
        return false
    }

    /**
     * Spotify-style 3-way shuffle cycle:
     * OFF -> STANDARD (Shuffle) -> COLE_SHUFFLE (Smart On-Device) -> OFF
     */
    fun cycleShuffleMode(): ShuffleMode {
        val nextMode = _state.value.shuffleMode.next()
        setShuffleMode(nextMode)
        return nextMode
    }

    fun toggleShuffle() {
        cycleShuffleMode()
    }

    fun setShuffleEnabled(enabled: Boolean) {
        val target = if (enabled) {
            if (_state.value.shuffleMode == ShuffleMode.COLE_SHUFFLE) ShuffleMode.COLE_SHUFFLE
            else ShuffleMode.STANDARD
        } else {
            ShuffleMode.OFF
        }
        setShuffleMode(target)
    }

    fun setShuffleMode(mode: ShuffleMode) {
        val ctrl = controller
        if (ctrl != null) {
            ctrl.shuffleModeEnabled = (mode == ShuffleMode.STANDARD)
        }
        aeroDashBridge.setShuffleModeName(mode.name)
        val repeatMode = ctrl?.repeatMode ?: _state.value.repeatMode
        _state.update {
            it.copy(
                shuffleEnabled = mode.isEnabled,
                shuffleMode = mode,
                coleShuffleReason = if (mode == ShuffleMode.COLE_SHUFFLE) {
                    it.coleShuffleReason ?: "${it.coleShufflePreset.label} active"
                } else {
                    null
                }
            )
        }
        scope.launch { repository.setShuffleModeAndRepeat(mode, repeatMode) }

        if (mode == ShuffleMode.COLE_SHUFFLE) {
            coleShuffleHasCuratedActiveQueue = false
            refreshColeShuffleQueue(replaceUpcomingTail = true)
        } else {
            coleShuffleHasCuratedActiveQueue = false
        }
        broadcastAeroDashStateNow()
    }

    fun setColeShufflePreset(preset: ColeShufflePreset) {
        _state.update { it.copy(coleShufflePreset = preset) }
        scope.launch { repository.setColeShufflePreset(preset) }
        if (_state.value.shuffleMode != ShuffleMode.COLE_SHUFFLE) {
            setShuffleMode(ShuffleMode.COLE_SHUFFLE)
        } else {
            refreshColeShuffleQueue(replaceUpcomingTail = true)
        }
    }

    fun dislikeCurrentTrackAndSkip() {
        val current = _state.value.currentTrack ?: return
        scope.launch {
            val activeProfileId = profileStateStore.getActiveProfileId()
            repository.setTrackUserRating(current.id, -1)
            repository.setProfileTrackRating(activeProfileId, current.id, -1)
            if (_state.value.isTrainingPlayback) {
                repository.recordTrainingReview(activeProfileId, current.id, action = "DISLIKE")
            }
        }
        val ctrl = controller
        val currentIdx = ctrl?.currentMediaItemIndex ?: _state.value.currentIndex
        if (ctrl != null && ctrl.mediaItemCount > 1 && currentIdx in 0 until ctrl.mediaItemCount) {
            val nextIdx = if (currentIdx + 1 < ctrl.mediaItemCount) currentIdx + 1 else 0
            ctrl.seekTo(nextIdx, 0L)
            if (!ctrl.isPlaying) ctrl.play()
        } else if (_state.value.shuffleMode == ShuffleMode.COLE_SHUFFLE) {
            refreshColeShuffleQueue(replaceUpcomingTail = true)
        } else {
            skipNext()
        }
    }

    fun startMoreLikeThisRadio(seedTrack: TrackEntity) {
        scope.launch {
            val activeProfileId = profileStateStore.getActiveProfileId()
            val ctx = buildSmartShuffleContext(
                profileId = activeProfileId,
                preset = ColeShufflePreset.VIBE_LOCK,
                seedTrack = seedTrack
            )
            val scopedUnblocked = withContext(Dispatchers.IO) {
                repository.getUnblockedScopedTracksForProfile(activeProfileId)
            }
            val allowedIds = scopedUnblocked.map { it.id }.toSet()
            val batch = SmartShuffleEngine.generateNextBatch(
                repository = repository,
                context = ctx,
                excludedTrackIds = setOf(seedTrack.id),
                allowedTrackIds = allowedIds
            )
            val finalQueue = listOf(seedTrack) + batch.selectedTracks.filter { it.id != seedTrack.id }
            _state.update {
                it.copy(
                    shuffleMode = ShuffleMode.COLE_SHUFFLE,
                    shuffleEnabled = true,
                    coleShufflePreset = ColeShufflePreset.VIBE_LOCK,
                    coleShuffleReason = "More Like This • ${seedTrack.title}"
                )
            }
            controller?.shuffleModeEnabled = false
            aeroDashBridge.setShuffleModeName(ShuffleMode.COLE_SHUFFLE.name)
            repository.setShuffleModeAndRepeat(ShuffleMode.COLE_SHUFFLE, _state.value.repeatMode)
            playQueue(
                tracks = finalQueue,
                startIndex = 0,
                playlistName = "More Like: ${seedTrack.title}",
                autoPlay = true,
                applyColeShuffleIfEnabled = false
            )
            coleShuffleHasCuratedActiveQueue = true
        }
    }

    fun startColeShuffleMix(tracks: List<TrackEntity>, sourceName: String) {
        scope.launch {
            val activeProfileId = profileStateStore.getActiveProfileId()
            val preset = _state.value.coleShufflePreset
            if (_state.value.shuffleMode != ShuffleMode.COLE_SHUFFLE) {
                controller?.shuffleModeEnabled = false
                aeroDashBridge.setShuffleModeName(ShuffleMode.COLE_SHUFFLE.name)
                repository.setShuffleModeAndRepeat(ShuffleMode.COLE_SHUFFLE, _state.value.repeatMode)
            }
            val scopedPool = if (tracks.isNotEmpty()) tracks.map { it.id }.toSet() else {
                withContext(Dispatchers.IO) {
                    repository.getUnblockedScopedTracksForProfile(activeProfileId).map { it.id }.toSet()
                }
            }
            val isBroad = sourceName == "Local Library" || sourceName == "Shuffled Library"
            coleShuffleScopeIds = if (!isBroad && scopedPool.size >= 5) scopedPool else null
            sessionPlayedTrackIds.clear()

            val ctx = buildSmartShuffleContext(
                profileId = activeProfileId,
                preset = preset,
                seedTrack = null
            )
            val batch = SmartShuffleEngine.generateNextBatch(
                repository = repository,
                context = ctx,
                excludedTrackIds = emptySet(),
                allowedTrackIds = scopedPool
            )
            val queue = batch.selectedTracks.ifEmpty { tracks.shuffled() }
            if (queue.isEmpty()) return@launch
            _state.update {
                it.copy(
                    shuffleMode = ShuffleMode.COLE_SHUFFLE,
                    shuffleEnabled = true,
                    coleShuffleReason = batch.reasonSummary
                )
            }
            playQueue(
                tracks = queue,
                startIndex = 0,
                playlistName = "ColeShuffle • $sourceName",
                autoPlay = true,
                applyColeShuffleIfEnabled = false
            )
            coleShuffleHasCuratedActiveQueue = true
        }
    }

    fun enqueueNext(track: TrackEntity) {
        val snap = _state.value
        val ctrl = controller
        if (snap.queue.isEmpty() || ctrl == null || ctrl.mediaItemCount == 0) {
            playQueue(listOf(track), 0, track.title, autoPlay = true, applyColeShuffleIfEnabled = false)
            return
        }
        val usbRoots = activeUsbRoots.ifEmpty { usbStorageResolver.discoverMountedUsbRoots() }
        val newItem = buildMediaItems(listOf(track), artworkIndex = -1, usbRoots = usbRoots).first()
        val curIdx = ctrl.currentMediaItemIndex.coerceIn(0, ctrl.mediaItemCount - 1)
        val insertIdx = (curIdx + 1).coerceAtMost(ctrl.mediaItemCount)
        ctrl.addMediaItem(insertIdx, newItem)
        val mutable = snap.queue.toMutableList()
        val stateInsertIdx = insertIdx.coerceIn(0, mutable.size)
        mutable.add(stateInsertIdx, track)
        _state.update { it.copy(queue = mutable) }
        persistCurrentProfileState(commitSync = false)
        broadcastAeroDashStateNow()
    }

    fun enqueueLast(track: TrackEntity) {
        val snap = _state.value
        val ctrl = controller
        if (snap.queue.isEmpty() || ctrl == null || ctrl.mediaItemCount == 0) {
            playQueue(listOf(track), 0, track.title, autoPlay = true, applyColeShuffleIfEnabled = false)
            return
        }
        val usbRoots = activeUsbRoots.ifEmpty { usbStorageResolver.discoverMountedUsbRoots() }
        val newItem = buildMediaItems(listOf(track), artworkIndex = -1, usbRoots = usbRoots).first()
        ctrl.addMediaItem(newItem)
        _state.update { it.copy(queue = snap.queue + track) }
        persistCurrentProfileState(commitSync = false)
        broadcastAeroDashStateNow()
    }

    fun removeFromQueue(index: Int): Boolean {
        val snap = _state.value
        val ctrl = controller ?: return false
        if (index !in snap.queue.indices || index == snap.currentIndex) return false
        if (index in 0 until ctrl.mediaItemCount) {
            ctrl.removeMediaItem(index)
        }
        val updated = snap.queue.toMutableList().also { it.removeAt(index) }
        val newCurrentIdx = ctrl.currentMediaItemIndex.coerceIn(0, (updated.size - 1).coerceAtLeast(0))
        _state.update { it.copy(queue = updated, currentIndex = newCurrentIdx) }
        persistCurrentProfileState(commitSync = false)
        broadcastAeroDashStateNow()
        return true
    }

    fun skipToQueueIndex(index: Int) {
        val snap = _state.value
        if (index !in snap.queue.indices) return
        val ctrl = controller
        if (ctrl != null && index in 0 until ctrl.mediaItemCount) {
            ctrl.seekToDefaultPosition(index)
            ctrl.play()
        } else {
            playQueue(
                tracks = snap.queue,
                startIndex = index,
                playlistName = snap.activePlaylistName,
                autoPlay = true,
                applyColeShuffleIfEnabled = false
            )
        }
    }

    fun reshuffleUpcomingNow() {
        if (_state.value.shuffleMode != ShuffleMode.COLE_SHUFFLE) {
            setShuffleMode(ShuffleMode.COLE_SHUFFLE)
        } else {
            refreshColeShuffleQueue(replaceUpcomingTail = true)
        }
    }

    fun refreshSmartShuffleQueueIfActive() {
        if (_state.value.shuffleMode == ShuffleMode.COLE_SHUFFLE) {
            refreshColeShuffleQueue(replaceUpcomingTail = true)
        }
    }

    private suspend fun buildSmartShuffleContext(
        profileId: Long,
        preset: ColeShufflePreset,
        seedTrack: TrackEntity?
    ): SmartShuffleContext {
        return withContext(Dispatchers.IO) {
            val favoriteIds = repository.observeFavoriteTrackIds(profileId).first().toSet()
            val ratings = repository.getProfileTrackRatingsSnapshot(profileId)
            val likedIds = ratings.filter { it.rating > 0 }.map { it.trackId }.toSet()
            val dislikedIds = ratings.filter { it.rating < 0 }.map { it.trackId }.toSet()
            val artistPrefs = repository.getProfileArtistPreferencesSnapshot(profileId)
            val subscribedArtists = artistPrefs
                .filter { it.scopeType == ArtistPreferenceScope.ARTIST.key && it.sentiment > 0 }
                .map { it.normalizedKey }
                .toSet()
            val dislikedArtists = artistPrefs
                .filter { it.scopeType == ArtistPreferenceScope.ARTIST.key && it.sentiment < 0 }
                .map { it.normalizedKey }
                .toSet()
            val boostedFolders = artistPrefs
                .filter { it.scopeType == ArtistPreferenceScope.FOLDER.key && it.sentiment > 0 }
                .map { it.normalizedKey }
                .toSet()
            val cooledFolders = artistPrefs
                .filter { it.scopeType == ArtistPreferenceScope.FOLDER.key && it.sentiment < 0 }
                .map { it.normalizedKey }
                .toSet()

            SmartShuffleContext(
                preset = preset,
                currentTrack = seedTrack,
                gpsSpeedKmh = carSpeedMonitor.latestSpeedKmh,
                recentArtistsRing = recentArtistsRing.toList(),
                favoriteTrackIds = favoriteIds,
                likedTrackIds = likedIds,
                dislikedTrackIds = dislikedIds,
                subscribedArtists = subscribedArtists,
                dislikedArtists = dislikedArtists,
                boostedFolders = boostedFolders,
                cooledFolders = cooledFolders,
                sessionPenalizedPockets = sessionPenalizedPockets.toSet(),
                profileId = profileId
            )
        }
    }

    private fun refreshColeShuffleQueue(replaceUpcomingTail: Boolean) {
        replenishJob?.cancel()
        replenishJob = scope.launch {
            val snap = _state.value
            if (snap.shuffleMode != ShuffleMode.COLE_SHUFFLE) return@launch

            val activeProfileId = profileStateStore.getActiveProfileId()
            val scopedTrackIds = withContext(Dispatchers.IO) {
                repository.getUnblockedScopedTracksForProfile(activeProfileId).map { it.id }.toSet()
            }
            if (scopedTrackIds.isEmpty()) return@launch
            val preferredAllowedIds = coleShuffleScopeIds
                ?.intersect(scopedTrackIds)
                ?.takeIf { it.isNotEmpty() }
                ?: scopedTrackIds

            val currentTrack = snap.currentTrack
            val excluded = LinkedHashSet<Long>(sessionPlayedTrackIds)
            currentTrack?.id?.let { excluded.add(it) }
            if (!replaceUpcomingTail) {
                val upcoming = snap.queue.drop((snap.currentIndex + 1).coerceAtLeast(0))
                upcoming.forEach { excluded.add(it.id) }
            }

            val smartContext = buildSmartShuffleContext(
                profileId = activeProfileId,
                preset = snap.coleShufflePreset,
                seedTrack = currentTrack
            )
            var batch = SmartShuffleEngine.generateNextBatch(
                repository = repository,
                context = smartContext,
                excludedTrackIds = excluded,
                allowedTrackIds = preferredAllowedIds
            )
            if (batch.selectedTracks.isEmpty() && preferredAllowedIds != scopedTrackIds) {
                // Fallback gracefully to full active-profile library once album/playlist finishes
                batch = SmartShuffleEngine.generateNextBatch(
                    repository = repository,
                    context = smartContext,
                    excludedTrackIds = excluded,
                    allowedTrackIds = scopedTrackIds
                )
            }
            if (batch.selectedTracks.isEmpty()) return@launch

            val usbRoots = activeUsbRoots.ifEmpty { usbStorageResolver.discoverMountedUsbRoots() }
            val newMediaItems = buildMediaItems(batch.selectedTracks, artworkIndex = -1, usbRoots = usbRoots)

            val ctrl = controller
            if (ctrl == null || ctrl.mediaItemCount == 0 || currentTrack == null) {
                playQueue(
                    tracks = batch.selectedTracks,
                    startIndex = 0,
                    playlistName = "ColeShuffle • ${snap.coleShufflePreset.label}",
                    autoPlay = true,
                    applyColeShuffleIfEnabled = false
                )
                coleShuffleHasCuratedActiveQueue = true
                _state.update { it.copy(coleShuffleReason = batch.reasonSummary) }
                return@launch
            }

            val curIdx = ctrl.currentMediaItemIndex.coerceIn(0, ctrl.mediaItemCount - 1)
            val prefixQueue = snap.queue.take((curIdx + 1).coerceAtMost(snap.queue.size))
            val updatedQueue = if (replaceUpcomingTail) {
                if (curIdx + 1 < ctrl.mediaItemCount) {
                    ctrl.removeMediaItems(curIdx + 1, ctrl.mediaItemCount)
                }
                ctrl.addMediaItems(newMediaItems)
                prefixQueue + batch.selectedTracks
            } else {
                ctrl.addMediaItems(newMediaItems)
                snap.queue + batch.selectedTracks
            }

            coleShuffleHasCuratedActiveQueue = true
            _state.update {
                it.copy(
                    queue = updatedQueue,
                    coleShuffleReason = batch.reasonSummary
                )
            }
            persistCurrentProfileState(commitSync = false)
            broadcastAeroDashStateNow()
        }
    }

    private fun maybeReplenishColeShuffleQueue() {
        val snap = _state.value
        if (snap.shuffleMode != ShuffleMode.COLE_SHUFFLE) return
        val ctrl = controller ?: return
        val curIdx = ctrl.currentMediaItemIndex.coerceAtLeast(0)
        val remaining = ctrl.mediaItemCount - 1 - curIdx
        if (remaining < 4 && replenishJob?.isActive != true) {
            refreshColeShuffleQueue(replaceUpcomingTail = false)
        }
    }

    fun cycleRepeatMode() {
        val ctrl = controller ?: return
        val next = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        setRepeatMode(next)
    }

    fun setRepeatMode(repeatMode: Int) {
        val ctrl = controller
        if (ctrl != null) {
            ctrl.repeatMode = repeatMode
        }
        _state.update { it.copy(repeatMode = repeatMode) }
        val mode = _state.value.shuffleMode
        scope.launch { repository.setShuffleModeAndRepeat(mode, repeatMode) }
        broadcastAeroDashStateNow()
    }

    fun applySavedModes(
        shuffle: Boolean,
        repeatMode: Int,
        speed: Float = 1.0f,
        shuffleMode: ShuffleMode = if (shuffle) ShuffleMode.STANDARD else ShuffleMode.OFF,
        coleShufflePreset: ColeShufflePreset = ColeShufflePreset.AUTO_DRIVE
    ) {
        controller?.let { ctrl ->
            ctrl.shuffleModeEnabled = (shuffleMode == ShuffleMode.STANDARD)
            ctrl.repeatMode = repeatMode
            ctrl.playbackParameters = PlaybackParameters(speed.coerceIn(0.5f, 2.0f))
        }
        aeroDashBridge.setShuffleModeName(shuffleMode.name)
        _state.update {
            it.copy(
                shuffleEnabled = shuffleMode.isEnabled,
                shuffleMode = shuffleMode,
                coleShufflePreset = coleShufflePreset,
                coleShuffleReason = if (shuffleMode == ShuffleMode.COLE_SHUFFLE) {
                    it.coleShuffleReason ?: "${coleShufflePreset.label} active"
                } else {
                    null
                },
                repeatMode = repeatMode,
                playbackSpeed = speed.coerceIn(0.5f, 2.0f)
            )
        }
        val shouldCurateRestoredQueue = shuffleMode == ShuffleMode.COLE_SHUFFLE &&
            !_state.value.isTrainingPlayback &&
            (controller?.mediaItemCount ?: 0) > 1 &&
            !coleShuffleHasCuratedActiveQueue
        if (shouldCurateRestoredQueue) {
            refreshColeShuffleQueue(replaceUpcomingTail = true)
        }
        broadcastAeroDashStateNow()
    }

    fun broadcastAeroDashStateNow() {
        val ctrl = controller
        if (ctrl != null) {
            aeroDashBridge.broadcastPlayerState(ctrl)
        } else {
            val snap = _state.value
            val track = snap.currentTrack
            val nextTrack = snap.queue.getOrNull(snap.currentIndex + 1)
            aeroDashBridge.sendStateBroadcast(
                title = track?.title.orEmpty(),
                artist = track?.artist.orEmpty(),
                album = track?.album.orEmpty(),
                isPlaying = snap.isPlaying,
                positionMs = snap.positionMs,
                durationMs = snap.durationMs,
                shuffleEnabled = snap.shuffleMode.isEnabled,
                repeatMode = AeroDashBridge.mapMedia3RepeatToAeroDash(snap.repeatMode),
                nextTitle = nextTrack?.title,
                audioSessionId = 0,
                albumArtBytes = null,
                shuffleModeName = snap.shuffleMode.name
            )
        }
    }

    fun clearError() {
        _state.update { it.copy(playbackError = null) }
    }

    fun saveStateForProfileNow(profileId: Long) {
        val snap = _state.value
        val track = snap.currentTrack ?: return
        val relOrUri = track.relativePath.ifBlank { track.uri }
        val pos = controller?.currentPosition?.coerceAtLeast(0L) ?: snap.positionMs
        val (cappedQueue, _) = slicePlaybackWindow(
            snap.queue,
            snap.currentIndex.coerceIn(0, (snap.queue.size - 1).coerceAtLeast(0)),
            ProfilePlaybackStateStore.MAX_PERSISTED_QUEUE_IDS
        )
        profileStateStore.saveProfileState(
            profileId = profileId,
            state = ProfilePlaybackState(
                lastRelativePath = relOrUri,
                lastPositionMs = pos,
                queueIds = cappedQueue.map { it.id },
                wasPlaying = snap.isPlaying,
                playlistName = snap.activePlaylistName
            ),
            commitSync = false
        )
    }

    private fun beginIncomingTrackTelemetry(track: TrackEntity?) {
        activeTrackedId = track?.id ?: 0L
        activeTrackedTrack = track
        activeTrackedDurationMs = track?.durationMs ?: 0L
        maxObservedPositionMs = 0L
        activeTrackCompletedRecorded = false
        trainingAutoAdvanceFiredForTrackId = -1L
        lastTrackTransitionAtMs = System.currentTimeMillis()
        if (crossfadeOutActiveOnOutgoing && crossfadeSeconds > 0) {
            volumeController?.setCrossfadeMultiplier(0.22f)
        } else {
            volumeController?.setCrossfadeMultiplier(1.0f)
        }
        crossfadeOutActiveOnOutgoing = false
        applyEffectiveGainToController(track)

        if (track != null && track.id > 0L) {
            sessionPlayedTrackIds.add(track.id)
            if (sessionPlayedTrackIds.size > 400) {
                val first = sessionPlayedTrackIds.firstOrNull()
                if (first != null) sessionPlayedTrackIds.remove(first)
            }
            val artist = track.artist.trim()
            if (artist.isNotEmpty()) {
                recentArtistsRing.addLast(artist)
                while (recentArtistsRing.size > 5) {
                    recentArtistsRing.removeFirst()
                }
            }
            scope.launch {
                repository.recordTrackStarted(track.id)
            }
        }
    }

    private fun finalizeOutgoingTrackTelemetry(reason: Int) {
        val outgoingId = activeTrackedId
        val outgoingTrack = activeTrackedTrack
        if (outgoingId <= 0L || activeTrackCompletedRecorded) return
        val duration = activeTrackedDurationMs
        val maxPos = maxObservedPositionMs
        val speedSnapshot = carSpeedMonitor.latestSpeedKmh

        val completed = duration >= 10_000L && maxPos >= (duration * 0.80).toLong()
        val skippedEarly = !completed &&
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK &&
            maxPos in 1L until 15_000L

        if (completed) {
            activeTrackCompletedRecorded = true
            consecutiveEarlySkips = 0
            scope.launch {
                repository.recordTrackCompleted(
                    trackId = outgoingId,
                    speedKmh = speedSnapshot
                )
                if (_state.value.isTrainingPlayback) {
                    val activeProfileId = profileStateStore.getActiveProfileId()
                    repository.recordTrainingReview(activeProfileId, outgoingId, action = "COMPLETE")
                }
            }
        } else if (skippedEarly) {
            activeTrackCompletedRecorded = true
            consecutiveEarlySkips++
            val hitSkipStreakPivot = consecutiveEarlySkips >= 3 &&
                _state.value.shuffleMode == ShuffleMode.COLE_SHUFFLE
            val pivotPocket = if (hitSkipStreakPivot && outgoingTrack != null) {
                consecutiveEarlySkips = 0
                SmartShuffleEngine.pocketKeyForTrack(outgoingTrack).also { key ->
                    if (key.isNotBlank()) sessionPenalizedPockets.add(key)
                }
            } else ""

            scope.launch {
                repository.recordTrackSkippedEarly(trackId = outgoingId)
                if (_state.value.isTrainingPlayback) {
                    val activeProfileId = profileStateStore.getActiveProfileId()
                    repository.recordTrainingReview(activeProfileId, outgoingId, action = "SKIP")
                }
            }

            if (hitSkipStreakPivot) {
                val pivotLabel = pivotPocket.substringAfter(':', "this vibe")
                _state.update {
                    it.copy(
                        pivotNotice = "Auto-Pivot: 3 skips detected — shifting away from $pivotLabel",
                        coleShuffleReason = "Auto-Pivot • Shifted from $pivotLabel"
                    )
                }
                refreshColeShuffleQueue(replaceUpcomingTail = true)
            }
        }
    }

    private fun recordNextGestureTimestamp() {
        val now = System.currentTimeMillis()
        recentNextKeyTimestamps.addLast(now)
        while (recentNextKeyTimestamps.size > 3) {
            recentNextKeyTimestamps.removeFirst()
        }
        if (recentNextKeyTimestamps.size == 3 &&
            now - recentNextKeyTimestamps.first() <= 2_500L
        ) {
            recentNextKeyTimestamps.clear()
            systemEventFlow.tryEmit(CockpitSystemEvent.TRIPLE_SKIP_GESTURE)
        }
    }

    private fun syncCurrentMediaItem(mediaItem: MediaItem?) {
        val ctrl = controller
        val uri = mediaItem?.mediaId ?: return
        val extras = mediaItem.mediaMetadata.extras
        val trackIdExtra = extras?.getLong("track_id", 0L) ?: 0L
        val rawUriExtra = extras?.getString("track_uri")
        val matched = trackLookupByUri[uri]
            ?: rawUriExtra?.let { trackLookupByUri[it] }
            ?: _state.value.queue.find { it.uri == uri || (trackIdExtra > 0L && it.id == trackIdExtra) }
        val index = ctrl?.currentMediaItemIndex ?: _state.value.queue.indexOfFirst {
            it.uri == uri || (trackIdExtra > 0L && it.id == trackIdExtra)
        }
        val playerDur = ctrl?.duration?.takeIf { d -> d > 0L && d != androidx.media3.common.C.TIME_UNSET }
        val duration = playerDur
            ?: matched?.durationMs
            ?: extras?.getLong("duration_ms", 0L)
            ?: 0L
        val resolvedMatched = if (matched != null && playerDur != null && matched.durationMs <= 0L) {
            scope.launch { repository.updateTrackDurationIfUnknown(matched.id, playerDur) }
            matched.copy(durationMs = playerDur)
        } else {
            matched
        }
        _state.update {
            it.copy(
                currentTrack = resolvedMatched ?: it.currentTrack,
                currentIndex = index,
                durationMs = duration,
                positionMs = ctrl?.currentPosition?.coerceAtLeast(0L) ?: 0L
            )
        }
    }

    private fun startPositionTicker() {
        if (positionTickerJob?.isActive == true) return
        positionTickerJob = scope.launch {
            while (isActive) {
                val ctrl = controller
                if (ctrl != null) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    if (dur > 0L) activeTrackedDurationMs = dur
                    if (pos > maxObservedPositionMs) maxObservedPositionMs = pos
                    _state.update { it.copy(positionMs = pos, durationMs = dur) }

                    // Smooth Crossfade gain envelope when crossfadeSeconds > 0 (gapless when 0)
                    val fadeSec = crossfadeSeconds
                    val volCtrl = volumeController
                    if (volCtrl != null) {
                        val fadeMs = fadeSec * 1000L
                        if (fadeSec > 0 && dur > fadeMs * 2L && ctrl.isPlaying) {
                            val remainingMs = dur - pos
                            val mult = when {
                                remainingMs in 1L..fadeMs -> {
                                    crossfadeOutActiveOnOutgoing = true
                                    (remainingMs.toFloat() / fadeMs.toFloat()).coerceIn(0.08f, 1.0f)
                                }
                                pos < 1200L -> {
                                    val elapsedSinceTransition = System.currentTimeMillis() - lastTrackTransitionAtMs
                                    if (elapsedSinceTransition in 0L..1200L) {
                                        (0.22f + 0.78f * (elapsedSinceTransition / 1200f)).coerceIn(0.22f, 1.0f)
                                    } else 1.0f
                                }
                                else -> 1.0f
                            }
                            ctrl.volume = volCtrl.setCrossfadeMultiplier(mult)
                        } else {
                            ctrl.volume = volCtrl.setCrossfadeMultiplier(1.0f)
                        }
                    }

                    // Training Mode optional 30-second sample preview auto-advance
                    val previewLimitSec = trainingPreviewLimitSec
                    val curTrack = _state.value.currentTrack
                    if (_state.value.isTrainingPlayback &&
                        previewLimitSec > 0 &&
                        curTrack != null &&
                        ctrl.isPlaying &&
                        pos >= previewLimitSec * 1000L &&
                        trainingAutoAdvanceFiredForTrackId != curTrack.id
                    ) {
                        trainingAutoAdvanceFiredForTrackId = curTrack.id
                        val activeProfileId = profileStateStore.getActiveProfileId()
                        scope.launch {
                            repository.recordTrainingReview(activeProfileId, curTrack.id, action = "COMPLETE")
                        }
                        if (ctrl.hasNextMediaItem()) {
                            ctrl.seekToNextMediaItem()
                        } else {
                            ctrl.pause()
                        }
                    }
                }
                delay(200L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    /**
     * Car-ignition resilience: 5-second periodic heartbeat saving active profile queue,
     * relative track path, timestamp, and last_active_timestamp.
     */
    private fun startFiveSecondHeartbeat() {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(5_000L)
                persistCurrentProfileState(commitSync = false, wasPlayingOverride = true)
            }
        }
    }

    private fun stopFiveSecondHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private fun persistCurrentProfileState(
        commitSync: Boolean,
        wasPlayingOverride: Boolean? = null
    ) {
        val snap = _state.value
        val track = snap.currentTrack ?: return
        val activeProfileId = profileStateStore.getActiveProfileId()
        val pos = controller?.currentPosition?.coerceAtLeast(0L) ?: snap.positionMs
        val relOrUri = track.relativePath.ifBlank { track.uri }
        val wasPlaying = wasPlayingOverride ?: snap.isPlaying
        val (cappedQueue, _) = if (snap.queue.isEmpty()) {
            emptyList<TrackEntity>() to 0
        } else {
            slicePlaybackWindow(
                snap.queue,
                snap.currentIndex.coerceIn(0, snap.queue.lastIndex),
                ProfilePlaybackStateStore.MAX_PERSISTED_QUEUE_IDS
            )
        }

        profileStateStore.saveProfileState(
            profileId = activeProfileId,
            state = ProfilePlaybackState(
                lastRelativePath = relOrUri,
                lastPositionMs = pos,
                queueIds = cappedQueue.map { it.id },
                wasPlaying = wasPlaying,
                playlistName = snap.activePlaylistName
            ),
            commitSync = commitSync
        )

        scope.launch {
            repository.saveLastPlaybackState(track.uri, pos)
        }
    }

    companion object {
        const val MAX_ACTIVE_MEDIA_WINDOW = 120
    }
}
