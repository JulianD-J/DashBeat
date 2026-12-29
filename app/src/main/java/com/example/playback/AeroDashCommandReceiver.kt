package com.example.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.DashBeatApplication
import com.example.data.local.SeatPosition
import com.example.media.LocalLibrarySearchEngine
import com.example.media.SearchMatchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Manifest-declared BroadcastReceiver listening for `com.aistudio.aerodash.ACTION_MUSIC_COMMAND`.
 * Hardened for Android 10 head units that stay in memory for days: guarantees `pendingResult.finish()`
 * inside a 7-second budget and avoids loading 10k-track lists inside `goAsync()`.
 */
class AeroDashCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        if (intent?.action != AeroDashBridge.ACTION_MUSIC_COMMAND) return

        // If MediaPlaybackService's dynamic receiver is registered, it handles this broadcast once
        if (MediaPlaybackService.isDynamicAeroDashReceiverActive) return

        val payload = AeroDashCommandPayload.fromIntent(intent) ?: return

        // If service is alive without dynamic flag, handle directly
        val activeService = MediaPlaybackService.activeInstance
        if (activeService != null) {
            runCatching { activeService.handleAeroDashCommand(payload) }
            return
        }

        val app = ctx.applicationContext as? DashBeatApplication
        app?.container?.aeroDashBridge?.recordCommandReceived(payload.command)
        app?.container?.crashAndAeroLogStore?.recordAeroDashEvent(
            title = "Broadcast command: ${payload.command}",
            details = "dynamicReceiver=false • serviceAlive=${activeService != null} • query=${payload.searchQuery.take(40)}"
        )

        if (app != null) {
            when (payload.command) {
                AeroDashBridge.CMD_SET_VOLUME -> {
                    payload.volumeLevel?.let { app.container.volumeController.setVolume(it) }
                    replyWithSavedState(app)
                    return
                }
                AeroDashBridge.CMD_VOLUME_UP -> {
                    app.container.volumeController.volumeUp(payload.deltaSteps)
                    replyWithSavedState(app)
                    return
                }
                AeroDashBridge.CMD_VOLUME_DOWN -> {
                    app.container.volumeController.volumeDown(payload.deltaSteps)
                    replyWithSavedState(app)
                    return
                }
                AeroDashBridge.CMD_MUTE -> {
                    app.container.volumeController.mute()
                    replyWithSavedState(app)
                    return
                }
                AeroDashBridge.CMD_UNMUTE -> {
                    app.container.volumeController.unmute()
                    replyWithSavedState(app)
                    return
                }
                AeroDashBridge.CMD_VOICE_DUCK -> {
                    app.container.volumeController.voiceDuck(payload.duckLevel)
                    return
                }
                AeroDashBridge.CMD_VOICE_UNDUCK -> {
                    app.container.volumeController.voiceUnduckSmooth(
                        scope = CoroutineScope(Dispatchers.Main.immediate),
                        currentPlayerVolume = app.container.volumeController.currentPlaybackVolume()
                    ) {}
                    return
                }
                AeroDashBridge.CMD_REQUEST_STATE -> {
                    replyWithSavedState(app)
                    return
                }
                AeroDashBridge.CMD_SEARCH_AND_PLAY -> {
                    val pendingResult: BroadcastReceiver.PendingResult? = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            withTimeoutOrNull(ASYNC_TIMEOUT_MS) {
                                val tracks = app.container.repository.getAllTracksSnapshot()
                                val match = LocalLibrarySearchEngine.search(
                                    tracks = tracks,
                                    rawQuery = payload.searchQuery,
                                    normalizedQueryExtra = payload.normalizedQuery,
                                    searchTypeRaw = payload.searchType,
                                    language = payload.language
                                )
                                if (!match.success || match.queue.isEmpty()) {
                                    app.container.aeroDashBridge.sendCommandResult(
                                        requestId = payload.requestId,
                                        success = false,
                                        matchedType = SearchMatchResult.TYPE_NONE,
                                        matchedTitle = "",
                                        matchedArtist = "",
                                        queuedCount = 0
                                    )
                                } else {
                                    val serviceIntent = payload.writeToIntent(
                                        Intent(ctx, MediaPlaybackService::class.java).apply {
                                            action = MediaPlaybackService.ACTION_AERODASH_WAKE_COMMAND
                                        }
                                    )
                                    val started = runCatching {
                                        ContextCompat.startForegroundService(ctx, serviceIntent)
                                    }.isSuccess
                                    if (!started) {
                                        app.container.aeroDashBridge.sendCommandResult(
                                            requestId = payload.requestId,
                                            success = false,
                                            matchedType = SearchMatchResult.TYPE_NONE,
                                            matchedTitle = "",
                                            matchedArtist = "",
                                            queuedCount = 0
                                        )
                                    }
                                }
                            }
                        } catch (_: Throwable) {
                            runCatching {
                                app.container.aeroDashBridge.sendCommandResult(
                                    requestId = payload.requestId,
                                    success = false,
                                    matchedType = SearchMatchResult.TYPE_NONE,
                                    matchedTitle = "",
                                    matchedArtist = "",
                                    queuedCount = 0
                                )
                            }
                        } finally {
                            runCatching { pendingResult?.finish() }
                        }
                    }
                    return
                }
            }
        }

        // Wake MediaPlaybackService cleanly to execute playback command from background/cold launch
        val serviceIntent = payload.writeToIntent(
            Intent(ctx, MediaPlaybackService::class.java).apply {
                action = MediaPlaybackService.ACTION_AERODASH_WAKE_COMMAND
            }
        )
        runCatching {
            ContextCompat.startForegroundService(ctx, serviceIntent)
        }
    }

    private fun replyWithSavedState(app: DashBeatApplication) {
        val pendingResult: BroadcastReceiver.PendingResult? = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(ASYNC_TIMEOUT_MS) {
                    val container = app.container
                    val prefs = container.repository.settingsFlow.first()
                    val profileId = container.profileStateStore.getActiveProfileId(prefs.activeProfileId)
                    val profiles = container.repository.getAllProfilesSnapshot()
                    val activeProf = profiles.find { it.id == profileId } ?: profiles.firstOrNull()
                    val activeName = activeProf?.name.orEmpty()
                    val activeSeat = SeatPosition.fromKey(activeProf?.seatPosition).shortLabel
                    if (activeName.isNotBlank()) {
                        container.aeroDashBridge.setActiveProfileInfo(activeName, activeSeat)
                    }
                    val savedProfileState = container.profileStateStore.getProfileState(profileId)
                    val cappedIds = savedProfileState.queueIds.take(150)
                    val tracks = container.repository.getTracksByIdsOrdered(cappedIds)
                    val currentIndex = savedProfileState.lastRelativePath?.let { rel ->
                        tracks.indexOfFirst { it.relativePath == rel || it.uri == rel }
                    }?.takeIf { it >= 0 } ?: 0
                    val track = tracks.getOrNull(currentIndex)
                        ?: container.repository.getFirstTracksChunk(limit = 1).firstOrNull()
                    val nextTrack = tracks.getOrNull(currentIndex + 1)

                    val artBytes = track?.let {
                        runCatching {
                            val roots = container.usbStorageResolver.discoverMountedUsbRoots()
                            val resolved = container.usbStorageResolver.resolvePlayableUri(it, roots).toString()
                            container.albumArtCache.getCompressedArtworkBytesForBinder(
                                trackUri = resolved,
                                albumArtUri = it.albumArtUri,
                                maxBytes = 96 * 1024
                            )
                        }.getOrNull()
                    }

                    container.aeroDashBridge.sendStateBroadcast(
                        title = track?.title.orEmpty(),
                        artist = track?.artist.orEmpty(),
                        album = track?.album.orEmpty(),
                        isPlaying = false,
                        positionMs = savedProfileState.lastPositionMs,
                        durationMs = track?.durationMs ?: 0L,
                        shuffleEnabled = prefs.shuffleEnabled,
                        repeatMode = AeroDashBridge.mapMedia3RepeatToAeroDash(prefs.repeatMode),
                        nextTitle = nextTrack?.title,
                        audioSessionId = 0,
                        albumArtBytes = artBytes,
                        activeProfile = activeName,
                        activeProfileSeat = activeSeat,
                        volumeLevel = container.volumeController.nonDuckedVolume
                    )
                }
            } catch (_: Throwable) {
                // Never crash broadcast receiver on cold head-unit wake
            } finally {
                runCatching { pendingResult?.finish() }
            }
        }
    }

    companion object {
        private const val ASYNC_TIMEOUT_MS = 7_000L
    }
}
