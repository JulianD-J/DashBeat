package com.example.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.CockpitSystemEvent
import com.example.DashBeatApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.ProfilePlaybackState
import com.example.data.local.ProfilePlaybackStateStore
import com.example.data.local.SeatPosition
import com.example.data.local.TrackEntity
import com.example.media.LocalLibrarySearchEngine
import com.example.media.SearchMatchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MediaPlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var pausedByTransientFocusLoss = false
    private var hasAudioFocus = false
    private var fallbackVolumeController: PlayerVolumeController? = null

    private var aeroDashTickerJob: Job? = null
    private var aeroDashReceiverRegistered = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val dynamicAeroDashReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AeroDashBridge.ACTION_MUSIC_COMMAND) return
            val payload = AeroDashCommandPayload.fromIntent(intent) ?: return
            handleAeroDashCommand(payload)
        }
    }

    private fun resolveVolumeController(): PlayerVolumeController {
        val app = application as? DashBeatApplication
        return app?.container?.volumeController ?: (fallbackVolumeController
            ?: PlayerVolumeController(ProfilePlaybackStateStore(this)).also {
                fallbackVolumeController = it
            })
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val player = exoPlayer ?: return@OnAudioFocusChangeListener
        val app = application as? DashBeatApplication
        val volCtrl = resolveVolumeController()
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                player.volume = volCtrl.setFocusDucked(false)
                if (pausedByTransientFocusLoss) {
                    pausedByTransientFocusLoss = false
                    player.play()
                    app?.container?.systemEventFlow?.tryEmit(CockpitSystemEvent.AUDIO_FOCUS_GAINED)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                player.volume = volCtrl.setFocusDucked(true, 0.25f)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (player.isPlaying) {
                    pausedByTransientFocusLoss = true
                    player.pause()
                    persistEmergencyState(wasPlaying = true)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                pausedByTransientFocusLoss = false
                if (player.isPlaying) {
                    player.pause()
                }
                persistEmergencyState(wasPlaying = false)
            }
        }
    }

    private val sessionCallback = object : MediaSession.Callback {
        @OptIn(UnstableApi::class)
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent
        ): Boolean {
            if (Intent.ACTION_MEDIA_BUTTON != intent.action) {
                return super.onMediaButtonEvent(session, controllerInfo, intent)
            }
            val keyEvent = extractKeyEvent(intent) ?: return super.onMediaButtonEvent(session, controllerInfo, intent)
            if (keyEvent.action != KeyEvent.ACTION_DOWN) {
                return isHandledMediaKey(keyEvent.keyCode)
            }
            val player = session.player
            return when (keyEvent.keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    if (player.hasNextMediaItem()) {
                        player.seekToNextMediaItem()
                    } else if (player.mediaItemCount > 0) {
                        player.seekTo(0, 0L)
                    }
                    requestFocusAndPlay(player)
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    if (player.currentPosition > 4000L) {
                        player.seekTo(0L)
                    } else if (player.hasPreviousMediaItem()) {
                        player.seekToPreviousMediaItem()
                    } else if (player.mediaItemCount > 0) {
                        player.seekTo(player.mediaItemCount - 1, 0L)
                    }
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    requestFocusAndPlay(player)
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    pausedByTransientFocusLoss = false
                    player.pause()
                    persistEmergencyState(wasPlaying = false)
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (player.isPlaying) {
                        pausedByTransientFocusLoss = false
                        player.pause()
                        persistEmergencyState(wasPlaying = false)
                    } else {
                        requestFocusAndPlay(player)
                    }
                    true
                }
                else -> super.onMediaButtonEvent(session, controllerInfo, intent)
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        ensurePlaybackNotificationChannel()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NOTIFICATION_CHANNEL_ID)
            .setChannelName(R.string.app_name)
            .build()
        setMediaNotificationProvider(notificationProvider)

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val platformAttrs = PlatformAudioAttributes.Builder()
            .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(platformAttrs)
            .setAcceptsDelayedFocusGain(true)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()

        val media3AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(media3AudioAttributes, false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply {
                volume = resolveVolumeController().currentPlaybackVolume()
            }

        val app = application as? DashBeatApplication
        val fxEngine = app?.container?.audioFxEngine
        val bridge = app?.container?.aeroDashBridge

        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET && player.audioSessionId > 0) {
            fxEngine?.attachToSession(player.audioSessionId)
        }

        // Warm up active profile label on AeroDashBridge if service started independently
        if (bridge != null && bridge.currentActiveProfileName.isBlank()) {
            serviceScope.launch(Dispatchers.IO) {
                app.container.repository.ensureDefaultProfiles()
                val profileId = app.container.profileStateStore.getActiveProfileId()
                val profiles = app.container.repository.getAllProfilesSnapshot()
                val prof = profiles.find { it.id == profileId } ?: profiles.firstOrNull()
                if (prof != null) {
                    bridge.setActiveProfileInfo(
                        profileName = prof.name,
                        seatLabel = SeatPosition.fromKey(prof.seatPosition).shortLabel
                    )
                }
            }
        }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                    fxEngine?.attachToSession(audioSessionId)
                }
                bridge?.broadcastPlayerState(player)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) {
                    requestAudioFocus()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                fxEngine?.setPlaying(isPlaying)
                if (isPlaying && player.audioSessionId > 0) {
                    fxEngine?.attachToSession(player.audioSessionId)
                }
                if (!isPlaying && !pausedByTransientFocusLoss) {
                    persistEmergencyState(wasPlaying = false)
                }
                if (isPlaying) {
                    startAeroDashTicker(player)
                } else {
                    stopAeroDashTicker()
                }
                bridge?.broadcastPlayerState(player)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                persistEmergencyState(wasPlaying = player.playWhenReady)
                bridge?.broadcastPlayerState(player, forceArtworkRefresh = true)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                bridge?.broadcastPlayerState(player)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                bridge?.broadcastPlayerState(player)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                bridge?.broadcastPlayerState(player)
            }
        })

        exoPlayer = player

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(sessionCallback)
            .build()

        registerDynamicAeroDashReceiver()
        bridge?.broadcastPlayerState(player)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_AERODASH_WAKE_COMMAND) {
            val promoted = promoteToForegroundImmediately()
            val payload = AeroDashCommandPayload.fromIntent(intent)
            val app = application as? DashBeatApplication
            app?.container?.crashAndAeroLogStore?.recordAeroDashEvent(
                title = "Wake command: ${payload?.command ?: "null"}",
                details = "startForeground=${if (promoted) "OK" else "FAIL"} • startId=$startId",
                isError = !promoted
            )
            if (payload != null) {
                handleAeroDashCommand(payload)
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun promoteToForegroundImmediately(): Boolean {
        return runCatching {
            ensurePlaybackNotificationChannel()
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(getString(R.string.app_name))
                .setContentText("Preparando reproducción...")
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            startForeground(IMMEDIATE_NOTIFICATION_ID, notification)
        }.onFailure { err ->
            val app = application as? DashBeatApplication
            app?.container?.crashAndAeroLogStore?.recordAeroDashEvent(
                title = "startForeground failed",
                details = "${err.javaClass.simpleName}: ${err.message}",
                isError = true
            )
        }.isSuccess
    }

    fun handleAeroDashCommand(command: String, seekPositionMs: Long = 0L) {
        handleAeroDashCommand(
            AeroDashCommandPayload(command = command, seekPositionMs = seekPositionMs)
        )
    }

    fun handleAeroDashCommand(payload: AeroDashCommandPayload) {
        mainHandler.post {
            runCatching {
                val app = application as? DashBeatApplication
                val bridge = app?.container?.aeroDashBridge
                bridge?.recordCommandReceived(payload.command)
                app?.container?.crashAndAeroLogStore?.recordAeroDashEvent(
                    title = "Handled command: ${payload.command}",
                    details = "mediaItems=${exoPlayer?.mediaItemCount ?: 0} • isPlaying=${exoPlayer?.isPlaying == true}"
                )
                app?.container?.systemEventFlow?.tryEmit(CockpitSystemEvent.AERODASH_COMMAND_RECEIVED)

                val player = exoPlayer ?: return@post
                val requiresLoadedQueue = payload.command in QUEUE_DEPENDENT_COMMANDS
                if (player.mediaItemCount == 0 && requiresLoadedQueue) {
                    serviceScope.launch {
                        runCatching {
                            val hydrated = hydrateSavedQueueIntoPlayer(player)
                            if (hydrated) {
                                executePlayerCommand(player, payload, bridge)
                            }
                        }.onFailure { err ->
                            app?.container?.crashAndAeroLogStore?.recordAeroDashEvent(
                                title = "Hydrate queue failed",
                                details = "${err.javaClass.simpleName}: ${err.message}",
                                isError = true
                            )
                        }
                    }
                } else {
                    executePlayerCommand(player, payload, bridge)
                }
            }
        }
    }

    private fun executePlayerCommand(
        player: ExoPlayer,
        payload: AeroDashCommandPayload,
        bridge: AeroDashBridge?
    ) {
        val app = application as? DashBeatApplication
        val volCtrl = resolveVolumeController()
        when (payload.command) {
            AeroDashBridge.CMD_PLAY_PAUSE -> {
                if (player.isPlaying) {
                    pausedByTransientFocusLoss = false
                    player.pause()
                    persistEmergencyState(wasPlaying = false)
                } else {
                    requestFocusAndPlay(player)
                }
            }
            AeroDashBridge.CMD_PLAY -> {
                requestFocusAndPlay(player)
            }
            AeroDashBridge.CMD_PAUSE -> {
                pausedByTransientFocusLoss = false
                player.pause()
                persistEmergencyState(wasPlaying = false)
            }
            AeroDashBridge.CMD_NEXT -> {
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                } else if (player.mediaItemCount > 0) {
                    player.seekTo(0, 0L)
                }
                requestFocusAndPlay(player)
            }
            AeroDashBridge.CMD_PREVIOUS -> {
                if (player.currentPosition > 4000L) {
                    player.seekTo(0L)
                } else if (player.hasPreviousMediaItem()) {
                    player.seekToPreviousMediaItem()
                } else if (player.mediaItemCount > 0) {
                    player.seekTo(player.mediaItemCount - 1, 0L)
                }
            }
            AeroDashBridge.CMD_SEEK_TO -> {
                val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                val target = if (dur != null) payload.seekPositionMs.coerceIn(0L, dur) else payload.seekPositionMs.coerceAtLeast(0L)
                player.seekTo(target)
            }
            AeroDashBridge.CMD_TOGGLE_SHUFFLE -> {
                val playbackCtrl = app?.container?.playbackController
                if (playbackCtrl != null && playbackCtrl.state.value.isConnected) {
                    playbackCtrl.cycleShuffleMode()
                } else {
                    serviceScope.launch {
                        val repo = app?.container?.repository
                        val prefs = repo?.settingsFlow?.first()
                        val nextMode = (prefs?.shuffleMode ?: com.example.data.local.ShuffleMode.OFF).next()
                        player.shuffleModeEnabled = (nextMode == com.example.data.local.ShuffleMode.STANDARD)
                        bridge?.setShuffleModeName(nextMode.name)
                        repo?.setShuffleModeAndRepeat(nextMode, player.repeatMode)
                        bridge?.broadcastPlayerState(player)
                    }
                }
                return
            }
            AeroDashBridge.CMD_CYCLE_REPEAT -> {
                val nextRepeat = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                player.repeatMode = nextRepeat
                serviceScope.launch {
                    val repo = app?.container?.repository
                    val mode = repo?.settingsFlow?.first()?.shuffleMode
                        ?: if (player.shuffleModeEnabled) com.example.data.local.ShuffleMode.STANDARD else com.example.data.local.ShuffleMode.OFF
                    repo?.setShuffleModeAndRepeat(mode, nextRepeat)
                }
            }
            AeroDashBridge.CMD_SET_VOLUME -> {
                val requested = payload.volumeLevel ?: volCtrl.nonDuckedVolume
                player.volume = volCtrl.setVolume(requested)
                bridge?.broadcastPlayerState(player)
                return
            }
            AeroDashBridge.CMD_VOLUME_UP -> {
                player.volume = volCtrl.volumeUp(payload.deltaSteps)
                bridge?.broadcastPlayerState(player)
                return
            }
            AeroDashBridge.CMD_VOLUME_DOWN -> {
                player.volume = volCtrl.volumeDown(payload.deltaSteps)
                bridge?.broadcastPlayerState(player)
                return
            }
            AeroDashBridge.CMD_MUTE -> {
                player.volume = volCtrl.mute()
                bridge?.broadcastPlayerState(player)
                return
            }
            AeroDashBridge.CMD_UNMUTE -> {
                player.volume = volCtrl.unmute()
                bridge?.broadcastPlayerState(player)
                return
            }
            AeroDashBridge.CMD_VOICE_DUCK -> {
                player.volume = volCtrl.voiceDuck(payload.duckLevel)
                return
            }
            AeroDashBridge.CMD_VOICE_UNDUCK -> {
                volCtrl.voiceUnduckSmooth(serviceScope, player.volume) { steppedVol ->
                    if (exoPlayer === player) {
                        player.volume = steppedVol
                    }
                }
                return
            }
            AeroDashBridge.CMD_SEARCH_AND_PLAY -> {
                executeSearchAndPlay(player, payload, bridge)
                return
            }
            AeroDashBridge.CMD_REQUEST_STATE -> {
                bridge?.broadcastPlayerState(player, forceArtworkRefresh = true)
                return
            }
        }
        bridge?.broadcastPlayerState(player)
    }

    private fun executeSearchAndPlay(
        player: ExoPlayer,
        payload: AeroDashCommandPayload,
        bridge: AeroDashBridge?
    ) {
        val app = application as? DashBeatApplication
        if (app == null) {
            bridge?.sendCommandResult(
                requestId = payload.requestId,
                success = false,
                matchedType = SearchMatchResult.TYPE_NONE,
                matchedTitle = "",
                matchedArtist = "",
                queuedCount = 0
            )
            return
        }
        val container = app.container
        serviceScope.launch {
            val activeProfileId = container.profileStateStore.getActiveProfileId()
            val scopedTracks = withContext(Dispatchers.IO) {
                container.repository.getUnblockedScopedTracksForProfile(activeProfileId)
            }
            val match = withContext(Dispatchers.Default) {
                LocalLibrarySearchEngine.search(
                    tracks = scopedTracks,
                    rawQuery = payload.searchQuery,
                    normalizedQueryExtra = payload.normalizedQuery,
                    searchTypeRaw = payload.searchType,
                    language = payload.language
                )
            }

            if (!match.success || match.queue.isEmpty()) {
                // Zero matches: do NOT disrupt current queue or playback state
                bridge?.sendCommandResult(
                    requestId = payload.requestId,
                    success = false,
                    matchedType = SearchMatchResult.TYPE_NONE,
                    matchedTitle = "",
                    matchedArtist = "",
                    queuedCount = 0
                )
                return@launch
            }

            val cappedQueue = match.queue.take(MAX_SERVICE_QUEUE_WINDOW)
            val mediaItems = withContext(Dispatchers.IO) {
                buildMediaItemsForTracks(container, cappedQueue, startIndex = 0)
            }
            val queueLabel = when (match.matchedType) {
                SearchMatchResult.TYPE_ARTIST -> match.matchedArtist.ifBlank { match.matchedTitle }
                SearchMatchResult.TYPE_FOLDER, SearchMatchResult.TYPE_ALBUM -> match.matchedTitle
                else -> "Voz: ${match.matchedTitle}"
            }

            runCatching {
                player.setMediaItems(mediaItems, 0, 0L)
                player.prepare()
                requestFocusAndPlay(player)
            }

            container.playbackController.syncExternalQueue(
                tracks = cappedQueue,
                startIndex = 0,
                playlistName = queueLabel
            )

            val firstTrack = cappedQueue.first()
            val profileId = container.profileStateStore.getActiveProfileId()
            container.profileStateStore.saveProfileState(
                profileId = profileId,
                state = ProfilePlaybackState(
                    lastRelativePath = firstTrack.relativePath.ifBlank { firstTrack.uri },
                    lastPositionMs = 0L,
                    queueIds = cappedQueue.map { it.id },
                    wasPlaying = true,
                    playlistName = queueLabel
                ),
                commitSync = false
            )

            bridge?.sendCommandResult(
                requestId = payload.requestId,
                success = true,
                matchedType = match.matchedType,
                matchedTitle = match.matchedTitle,
                matchedArtist = match.matchedArtist,
                queuedCount = match.queuedCount
            )
            bridge?.broadcastPlayerState(player, forceArtworkRefresh = true)
        }
    }

    private suspend fun hydrateSavedQueueIntoPlayer(player: ExoPlayer): Boolean {
        val app = application as? DashBeatApplication ?: return false
        val container = app.container
        return runCatching {
            container.repository.ensureDefaultProfiles()
            val prefs = container.repository.settingsFlow.first()
            val profileId = container.profileStateStore.getActiveProfileId(prefs.activeProfileId)
            val profiles = container.repository.getAllProfilesSnapshot()
            val activeProf = profiles.find { it.id == profileId } ?: profiles.firstOrNull()
            if (activeProf != null) {
                container.aeroDashBridge.setActiveProfileInfo(
                    profileName = activeProf.name,
                    seatLabel = SeatPosition.fromKey(activeProf.seatPosition).shortLabel
                )
            }
            val savedState = container.profileStateStore.getProfileState(profileId)
            var tracks = container.repository.getTracksByIdsOrdered(
                savedState.queueIds.take(MAX_SERVICE_QUEUE_WINDOW)
            )
            if (tracks.isEmpty()) {
                tracks = container.repository.getFirstTracksChunk(limit = MAX_SERVICE_QUEUE_WINDOW)
            }
            if (tracks.isEmpty()) return@runCatching false

            val startIndex = savedState.lastRelativePath?.let { rel ->
                tracks.indexOfFirst { it.relativePath == rel || it.uri == rel }
            }?.takeIf { it >= 0 } ?: 0

            val mediaItems = withContext(Dispatchers.IO) {
                buildMediaItemsForTracks(container, tracks, startIndex)
            }

            container.aeroDashBridge.setShuffleModeName(prefs.shuffleMode.name)
            player.shuffleModeEnabled = (prefs.shuffleMode == com.example.data.local.ShuffleMode.STANDARD)
            player.repeatMode = prefs.repeatMode
            player.setMediaItems(mediaItems, startIndex, savedState.lastPositionMs.coerceAtLeast(0L))
            player.prepare()
            true
        }.getOrDefault(false)
    }

    private fun buildMediaItemsForTracks(
        container: com.example.AppContainer,
        tracks: List<TrackEntity>,
        startIndex: Int
    ): List<MediaItem> {
        val roots = container.usbStorageResolver.discoverMountedUsbRoots()
        val window = if (tracks.size <= MAX_SERVICE_QUEUE_WINDOW) {
            tracks
        } else {
            val from = (startIndex - 20).coerceAtLeast(0)
            val to = (from + MAX_SERVICE_QUEUE_WINDOW).coerceAtMost(tracks.size)
            tracks.subList(from, to)
        }
        return window.map { track ->
            val resolvedUri = container.usbStorageResolver.resolvePlayableUri(track, roots)
            val extras = android.os.Bundle().apply {
                putLong("track_id", track.id)
                putString("track_uri", track.uri)
                putString("relative_path", track.relativePath.ifBlank { track.uri })
                putLong("duration_ms", track.durationMs)
            }
            val metaBuilder = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(track.albumArtUri?.toUri())
                .setExtras(extras)
            // Keep initial binder payload ultra-lightweight; AeroDashBridge pushes compressed artwork asynchronously.
            MediaItem.Builder()
                .setMediaId(resolvedUri.toString())
                .setUri(resolvedUri)
                .setMediaMetadata(metaBuilder.build())
                .build()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        stopAeroDashTicker()
        unregisterDynamicAeroDashReceiver()
        activeInstance = null
        persistEmergencyState(wasPlaying = exoPlayer?.isPlaying == true)
        (application as? DashBeatApplication)?.container?.audioFxEngine?.releaseAllEffects()
        abandonAudioFocus()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        exoPlayer = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startAeroDashTicker(player: ExoPlayer) {
        if (aeroDashTickerJob?.isActive == true) return
        val bridge = (application as? DashBeatApplication)?.container?.aeroDashBridge ?: return
        aeroDashTickerJob = serviceScope.launch {
            while (isActive && player.isPlaying) {
                delay(1_000L)
                if (player.isPlaying) {
                    bridge.broadcastPlayerState(player)
                }
            }
        }
    }

    private fun stopAeroDashTicker() {
        aeroDashTickerJob?.cancel()
        aeroDashTickerJob = null
    }

    private fun registerDynamicAeroDashReceiver() {
        if (aeroDashReceiverRegistered) return
        val filter = IntentFilter(AeroDashBridge.ACTION_MUSIC_COMMAND)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(dynamicAeroDashReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(dynamicAeroDashReceiver, filter)
            }
            aeroDashReceiverRegistered = true
            isDynamicAeroDashReceiverActive = true
        }
    }

    private fun unregisterDynamicAeroDashReceiver() {
        isDynamicAeroDashReceiverActive = false
        if (aeroDashReceiverRegistered) {
            runCatching { unregisterReceiver(dynamicAeroDashReceiver) }
            aeroDashReceiverRegistered = false
        }
    }

    private fun ensurePlaybackNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = nm.getNotificationChannel(NOTIFICATION_CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Reproducción DashBeat",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controles multimedia y estado de reproducción en la pantalla del auto"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) return true
        val am = audioManager ?: return true
        val req = focusRequest ?: return true
        val result = runCatching { am.requestAudioFocus(req) }
            .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun requestFocusAndPlay(player: Player) {
        if (requestAudioFocus()) {
            runCatching {
                player.volume = resolveVolumeController().currentPlaybackVolume()
                player.play()
            }
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        val req = focusRequest ?: return
        runCatching { am.abandonAudioFocusRequest(req) }
        hasAudioFocus = false
    }

    private fun persistEmergencyState(wasPlaying: Boolean) {
        runCatching {
            val app = application as? DashBeatApplication ?: return
            val player = exoPlayer ?: return
            val item = player.currentMediaItem ?: return
            val store = app.container.profileStateStore
            val profileId = store.getActiveProfileId()
            val relPath = item.mediaMetadata.extras?.getString("relative_path")
                ?: item.mediaId
            val existing = store.getProfileState(profileId)
            store.saveProfileState(
                profileId = profileId,
                state = ProfilePlaybackState(
                    lastRelativePath = relPath,
                    lastPositionMs = player.currentPosition.coerceAtLeast(0L),
                    queueIds = existing.queueIds.take(ProfilePlaybackStateStore.MAX_PERSISTED_QUEUE_IDS),
                    wasPlaying = wasPlaying,
                    playlistName = existing.playlistName
                ),
                commitSync = false
            )
        }
    }

    private fun extractKeyEvent(intent: Intent): KeyEvent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
    }

    private fun isHandledMediaKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_MEDIA_NEXT ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PLAY ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
    }

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "dashbeat_playback_channel"
        const val IMMEDIATE_NOTIFICATION_ID = 1001
        const val MAX_SERVICE_QUEUE_WINDOW = 120
        const val ACTION_AERODASH_WAKE_COMMAND = "com.example.playback.ACTION_AERODASH_WAKE_COMMAND"

        private val QUEUE_DEPENDENT_COMMANDS = setOf(
            AeroDashBridge.CMD_PLAY_PAUSE,
            AeroDashBridge.CMD_PLAY,
            AeroDashBridge.CMD_NEXT,
            AeroDashBridge.CMD_PREVIOUS,
            AeroDashBridge.CMD_SEEK_TO,
            AeroDashBridge.CMD_TOGGLE_SHUFFLE,
            AeroDashBridge.CMD_CYCLE_REPEAT
        )

        @Volatile
        var activeInstance: MediaPlaybackService? = null
            private set

        @Volatile
        var isDynamicAeroDashReceiverActive: Boolean = false
            private set
    }
}
