package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.example.CockpitSystemEvent
import com.example.DashBeatApplication
import com.example.bluetooth.RealBluetoothEngine
import com.example.data.local.ArtistPreferenceScope
import com.example.data.local.BlockTargetType
import com.example.data.local.BluetoothAction
import com.example.data.local.BluetoothDeviceCandidate
import com.example.data.local.BluetoothMatchMode
import com.example.data.local.BluetoothProfileMatch
import com.example.data.local.BluetoothScanState
import com.example.data.local.BluetoothTriggerEvent
import com.example.data.local.BluetoothTriggerLogEntry
import com.example.data.local.BluetoothTriggerRuleEntity
import com.example.data.local.CleanupScanResult
import com.example.data.local.CockpitContextSnapshot
import com.example.data.local.CockpitSettings
import com.example.data.local.ColeShufflePreset
import com.example.data.local.ConditionOperator
import com.example.data.local.DashBeatWrappedStats
import com.example.data.local.DiscoveredFolder
import com.example.data.local.DriverProfileEntity
import com.example.data.local.FolderOwnershipMatcher
import com.example.data.local.GlassBlurMode
import com.example.data.local.PlaceholderTagGuard
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistWithTracks
import com.example.data.local.ProfileArtistPreferenceEntity
import com.example.data.local.ProfileBlockRuleEntity
import com.example.data.local.ProfileFolderOwnershipEntity
import com.example.data.local.ProfileTrackRatingEntity
import com.example.data.local.ProfileWithPlaylists
import com.example.data.local.SeatPosition
import com.example.data.local.ShuffleMode
import com.example.data.local.SmartAutoPlaylist
import com.example.data.local.TrackEntity
import com.example.data.local.TrainingSessionProgress
import com.example.data.local.VisualizerStyle
import com.example.data.local.toProgress
import com.example.media.AdaptivePaletteColors
import com.example.media.DeviceCapabilities
import com.example.media.EmbeddedLyricsExtractor
import com.example.media.HeadUnitDiagnostics
import com.example.media.LibraryCleanupScanner
import com.example.media.ScanProgress
import com.example.media.TrackLyrics
import com.example.media.UsbMountState
import com.example.playback.AeroDashBridge
import com.example.playback.AeroDashSyncSnapshot
import com.example.playback.AudioFxStatus
import com.example.playback.PlaybackStateSnapshot
import com.example.playback.SpeedTelemetrySnapshot
import com.example.playback.VisualizerFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

enum class CockpitTab(val label: String) {
    PLAYER("Reproductor"),
    LIBRARY("Biblioteca"),
    PLAYLISTS("Listas"),
    FAVORITES("Favoritos"),
    PROFILES("Perfiles"),
    SETTINGS("Ajustes")
}

enum class LibraryFilter(val label: String) {
    TRACKS("Canciones"),
    ALBUMS("Álbumes"),
    ARTISTS("Artistas"),
    FOLDERS("Carpetas")
}

data class PendingFolderImport(
    val treeUri: Uri,
    val suggestedName: String,
    val isUsbLikely: Boolean
)

data class CockpitUiState(
    val currentTab: CockpitTab = CockpitTab.PLAYER,
    val libraryFilter: LibraryFilter = LibraryFilter.TRACKS,
    val searchQuery: String = "",
    val showWhosListening: Boolean = false,
    val showSetupWizard: Boolean = false,
    val isFreshSessionLaunch: Boolean = false,
    val showExpandedPlayerOnCompact: Boolean = false,
    val showQueueSheet: Boolean = false,
    val showBluetoothTrainingSheet: Boolean = false,
    val scanProgress: ScanProgress = ScanProgress(),
    val usbMountState: UsbMountState = UsbMountState.Idle,
    val activeUsbRoots: List<String> = emptyList(),
    val pendingFolderImport: PendingFolderImport? = null,
    val pendingImportTargetProfileId: Long? = null,
    val usbBannerLabel: String? = null,
    val statusBannerMessage: String? = null,
    val currentArtworkBitmap: Bitmap? = null,
    val currentTrackLyrics: TrackLyrics? = null,
    val isLyricsModeEnabled: Boolean = false,
    val adaptivePalette: AdaptivePaletteColors = AdaptivePaletteColors.fromSeed(Color(0xFFFF6B4A)),
    val diagnostics: HeadUnitDiagnostics = DeviceCapabilities.collectDiagnostics(),
    val hasAudioPermission: Boolean = false,
    val hasRecordAudioPermission: Boolean = false,
    val hasBluetoothConnectPermission: Boolean = false,
    val hasBluetoothScanPermission: Boolean = false,
    val elapsedSinceLastActiveMs: Long = 0L,
    val showStandbyPoster: Boolean = false,
    val showHiResInspector: Boolean = false,
    val showWrappedDialog: Boolean = false,
    val wrappedStats: DashBeatWrappedStats? = null,
    val showCleanerDialog: Boolean = false,
    val isScanningCleanup: Boolean = false,
    val cleanupScanResult: CleanupScanResult? = null,
    val showTasteManagerDialog: Boolean = false,
    val actionSheetTrack: TrackEntity? = null,
    val settingsUnlocked: Boolean = false,
    val showPinLockDialog: Boolean = false,
    val showCrashLogDialog: Boolean = false
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DashBeatViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DashBeatApplication
    private val container = app.container
    private val repository = container.repository
    private val profileStateStore = container.profileStateStore
    private val usbResolver = container.usbStorageResolver
    private val bluetoothDetector = container.bluetoothDetector
    private val scanner = container.libraryScanner
    private val artCache = container.albumArtCache
    val audioFxEngine = container.audioFxEngine
    val playbackController = container.playbackController

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val _uiState = MutableStateFlow(
        CockpitUiState(
            hasAudioPermission = DeviceCapabilities.hasAudioReadPermission(application),
            hasRecordAudioPermission = DeviceCapabilities.hasRecordAudioPermission(application),
            hasBluetoothConnectPermission = DeviceCapabilities.hasBluetoothConnectPermission(application),
            hasBluetoothScanPermission = DeviceCapabilities.hasBluetoothScanPermission(application)
        )
    )
    val uiState: StateFlow<CockpitUiState> = _uiState.asStateFlow()

    val settings: StateFlow<CockpitSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, CockpitSettings())

    val profilesWithPlaylists: StateFlow<List<ProfileWithPlaylists>> =
        repository.profilesWithPlaylists.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bluetoothRules: StateFlow<List<BluetoothTriggerRuleEntity>> =
        repository.bluetoothRulesFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bluetoothScanState: StateFlow<BluetoothScanState> = bluetoothDetector.scanState
    val bluetoothDevices: StateFlow<List<BluetoothDeviceCandidate>> = bluetoothDetector.discoveredDevices
    val bluetoothTriggerLog: StateFlow<List<BluetoothTriggerLogEntry>> = bluetoothDetector.triggerLog

    val visualizerFrame: StateFlow<VisualizerFrame> = audioFxEngine.visualizerFrame
    val fxStatus: StateFlow<AudioFxStatus> = audioFxEngine.fxStatus
    val sleepTimerMinutesRemaining: StateFlow<Int?> = playbackController.sleepTimerMinutesRemaining
    val aeroDashSyncStatus: StateFlow<AeroDashSyncSnapshot> = container.aeroDashBridge.syncStatus
    val speedTelemetry: StateFlow<SpeedTelemetrySnapshot> = container.carSpeedMonitor.snapshot
    val diagnosticLogs: StateFlow<List<com.example.diagnostics.DiagnosticLogEntry>> =
        container.crashAndAeroLogStore.entries
    private val profileTrackRatings: StateFlow<List<ProfileTrackRatingEntity>> = settings
        .flatMapLatest { prefs -> repository.observeProfileTrackRatings(prefs.activeProfileId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val likedTrackIds: StateFlow<Set<Long>> = profileTrackRatings
        .map { list -> list.filter { it.rating > 0 }.map { it.trackId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val dislikedTrackIds: StateFlow<Set<Long>> =
        combine(profileTrackRatings, repository.allTelemetryFlow) { profileRatings, telemetry ->
            val profileDisliked = profileRatings.filter { it.rating < 0 }.map { it.trackId }.toSet()
            val legacyDisliked = telemetry.filter { it.userRating == -1 }.map { it.trackId }.toSet()
            profileDisliked + legacyDisliked
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val artistPreferences: StateFlow<List<ProfileArtistPreferenceEntity>> = settings
        .flatMapLatest { prefs -> repository.observeProfileArtistPreferences(prefs.activeProfileId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val blocklistRules: StateFlow<List<ProfileBlockRuleEntity>> = settings
        .flatMapLatest { prefs -> repository.observeProfileBlocklist(prefs.activeProfileId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeTrainingSession: StateFlow<TrainingSessionProgress?> = settings
        .flatMapLatest { prefs -> repository.observeTrainingSession(prefs.activeProfileId) }
        .map { it?.toProgress() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val acousticTaggedCount: StateFlow<Int> = repository.acousticTaggedCountFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val allTracks: StateFlow<List<TrackEntity>> =
        repository.allTracks.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val playlistsWithTracks: StateFlow<List<PlaylistWithTracks>> =
        repository.playlistsWithTracks.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val folderOwnerships: StateFlow<List<ProfileFolderOwnershipEntity>> =
        repository.allFolderOwnerships.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeProfile: StateFlow<ProfileWithPlaylists?> =
        combine(profilesWithPlaylists, settings) { profiles, prefs ->
            profiles.find { it.profile.id == prefs.activeProfileId } ?: profiles.firstOrNull()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val discoveredFolders: StateFlow<List<DiscoveredFolder>> =
        combine(
            allTracks,
            playlistsWithTracks,
            profilesWithPlaylists,
            folderOwnerships
        ) { tracks, playlists, profiles, ownerships ->
            FolderOwnershipMatcher.extractDiscoverableFolders(
                allTracks = tracks,
                playlists = playlists,
                profiles = profiles,
                ownerships = ownerships
            )
        }.flowOn(kotlinx.coroutines.Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val rawScopedTracks: StateFlow<List<TrackEntity>> =
        combine(
            combine(allTracks, activeProfile, profilesWithPlaylists) { tracks, active, profiles ->
                Triple(tracks, active, profiles)
            },
            combine(folderOwnerships, playlistsWithTracks, settings) { ownerships, playlists, prefs ->
                Triple(ownerships, playlists, prefs)
            }
        ) { (tracks, active, profiles), (ownerships, playlists, prefs) ->
            val plTrackMap = playlists.associate { pwt ->
                pwt.playlist.id to pwt.tracks.map { it.id }.toSet()
            }
            FolderOwnershipMatcher.scopeTracksForProfile(
                allTracks = tracks,
                activeProfile = active,
                allProfiles = profiles,
                ownerships = ownerships,
                playlistTrackIdsByPlaylistId = plTrackMap,
                strictIsolation = prefs.strictFolderOwnership
            )
        }.flowOn(kotlinx.coroutines.Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val scopedTracks: StateFlow<List<TrackEntity>> =
        combine(rawScopedTracks, blocklistRules) { scoped, rules ->
            repository.filterUnblockedTracks(scoped, rules)
        }.flowOn(kotlinx.coroutines.Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val smartAutoPlaylists: StateFlow<List<SmartAutoPlaylist>> =
        combine(scopedTracks, repository.allTelemetryFlow) { scoped, telemetry ->
            repository.buildSmartAutoPlaylists(
                scopedUnblockedTracks = scoped,
                telemetryList = telemetry
            )
        }.flowOn(kotlinx.coroutines.Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favoriteTrackIds: StateFlow<Set<Long>> = settings
        .flatMapLatest { prefs -> repository.observeFavoriteTrackIds(prefs.activeProfileId) }
        .combine(MutableStateFlow(Unit)) { list, _ -> list.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val favoriteTracks: StateFlow<List<TrackEntity>> = settings
        .flatMapLatest { prefs -> repository.observeFavoriteTracks(prefs.activeProfileId) }
        .combine(blocklistRules) { favs, rules ->
            repository.filterUnblockedTracks(favs, rules)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val playbackState: StateFlow<PlaybackStateSnapshot> = playbackController.state

    val currentLyricOffsetMs: StateFlow<Long> = playbackState
        .map { snap -> snap.currentTrack?.let { PlaceholderTagGuard.lyricOffsetKey(it) } }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            if (key.isNullOrBlank()) flowOf(0L)
            else repository.observeTrackLyricOffset(key).map { it?.offsetMs ?: 0L }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    private class LyricsCacheEntry(val lyrics: TrackLyrics?)

    private val lyricsCache = object : LinkedHashMap<String, LyricsCacheEntry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricsCacheEntry>?): Boolean {
            return size > 32
        }
    }
    private var lastExtractedTrackUri: String? = null
    private var usbWaitJob: Job? = null
    private var initializedStartup = false

    init {
        playbackController.connect()
        viewModelScope.launch {
            repository.ensureDefaultProfiles()
            val prefs = repository.settingsFlow.first()
            playbackController.applySavedModes(
                shuffle = prefs.shuffleEnabled,
                repeatMode = prefs.repeatMode,
                speed = prefs.playbackSpeed,
                shuffleMode = prefs.shuffleMode,
                coleShufflePreset = prefs.coleShufflePreset
            )
            playbackController.updateAudioEnginePreferences(
                crossfadeSec = prefs.crossfadeSeconds,
                replayGain = prefs.replayGainEnabled
            )
            audioFxEngine.setVisualizerEnabled(prefs.visualizerEnabled)
            audioFxEngine.applyEqPreset(prefs.eqPresetIndex)
            audioFxEngine.applyBassBoost(prefs.bassBoostStrength)
            refreshPermissionState()
            bluetoothDetector.refreshPairedDevices()

            if (prefs.bluetoothAutoTriggerEnabled) {
                val btMatch = bluetoothDetector.detectConnectedDriverProfile()
                if (btMatch != null) {
                    executeBluetoothMatch(btMatch)
                }
            }

            if (!initializedStartup) {
                initializedStartup = true
                runBootSessionFlow()
            }
        }

        // Push active profile changes to AeroDash Launcher Bridge immediately
        viewModelScope.launch {
            activeProfile.collect { profile ->
                val name = profile?.profile?.name.orEmpty()
                val seatLabel = profile?.let { SeatPosition.fromKey(it.profile.seatPosition).shortLabel }.orEmpty()
                container.aeroDashBridge.setActiveProfileInfo(name, seatLabel)
                playbackController.broadcastAeroDashStateNow()
            }
        }

        // System cockpit events (Audio focus regained, AeroDash commands, Steering-wheel 3x Next)
        viewModelScope.launch {
            container.systemEventFlow.collect { ev ->
                val trigger = when (ev) {
                    CockpitSystemEvent.AUDIO_FOCUS_GAINED -> BluetoothTriggerEvent.ON_AUDIO_FOCUS_GAIN
                    CockpitSystemEvent.AERODASH_COMMAND_RECEIVED -> BluetoothTriggerEvent.ON_AERODASH_COMMAND
                    CockpitSystemEvent.TRIPLE_SKIP_GESTURE -> BluetoothTriggerEvent.ON_TRACK_SKIP_TRIPLE
                }
                triggerAutomationEvent(trigger)
            }
        }

        // Real-time Bluetooth connection & BLE band trigger stream
        viewModelScope.launch {
            bluetoothDetector.observeIncomingDeviceConnections().collect { match ->
                if (settings.value.bluetoothAutoTriggerEnabled) {
                    executeBluetoothMatch(match)
                }
            }
        }

        // Keep Crossfade + ReplayGain audio preferences synchronized with PlaybackController
        viewModelScope.launch {
            settings.map { it.crossfadeSeconds to it.replayGainEnabled }
                .distinctUntilChanged()
                .collect { (fadeSec, replayGain) ->
                    playbackController.updateAudioEnginePreferences(fadeSec, replayGain)
                }
        }

        // Surface Skip-Streak Auto-Pivot banners cleanly
        viewModelScope.launch {
            playbackState.map { it.pivotNotice }
                .distinctUntilChanged()
                .collect { notice ->
                    if (!notice.isNullOrBlank()) {
                        showBanner(notice)
                        playbackController.clearPivotNotice()
                    }
                }
        }

        // Extract adaptive album art + Palette + Embedded/Sidecar .LRC Lyrics lazily whenever track changes
        viewModelScope.launch {
            combine(playbackState, activeProfile) { playback, profile ->
                playback.currentTrack to profile
            }.collect { (track, profile) ->
                val profileSeed = profile?.profile?.accentColorArgb?.let { Color(it) } ?: Color(0xFFFF6B4A)
                if (track == null) {
                    lastExtractedTrackUri = null
                    _uiState.update {
                        it.copy(
                            currentArtworkBitmap = null,
                            currentTrackLyrics = null,
                            isLyricsModeEnabled = false,
                            adaptivePalette = AdaptivePaletteColors.fromSeed(profileSeed)
                        )
                    }
                } else {
                    val usbRoots = _uiState.value.activeUsbRoots
                    val resolvedUri = usbResolver.resolvePlayableUri(track, usbRoots).toString()
                    val cached = artCache.loadArtworkAndPalette(
                        trackUri = resolvedUri,
                        albumArtUri = track.albumArtUri,
                        fallbackAccent = profileSeed
                    )
                    val cacheKey = "$resolvedUri|${track.relativePath}"
                    val trackChanged = lastExtractedTrackUri != track.uri
                    val resolvedLyrics = if (trackChanged) {
                        lastExtractedTrackUri = track.uri
                        val cachedEntry = synchronized(lyricsCache) { lyricsCache[cacheKey] }
                        if (cachedEntry != null) {
                            cachedEntry.lyrics
                        } else {
                            val parentTrees = (folderOwnerships.value.mapNotNull { it.treeUri } +
                                playlistsWithTracks.value.mapNotNull { it.playlist.sourceTreeUri })
                                .distinct()
                            val extracted = withContext(Dispatchers.IO) {
                                EmbeddedLyricsExtractor.extractWithSidecar(
                                    context = app,
                                    uri = Uri.parse(resolvedUri),
                                    relativePath = track.relativePath,
                                    parentTreeUris = parentTrees
                                )
                            }
                            synchronized(lyricsCache) {
                                lyricsCache[cacheKey] = LyricsCacheEntry(extracted)
                            }
                            extracted
                        }
                    } else {
                        _uiState.value.currentTrackLyrics
                    }

                    _uiState.update { state ->
                        val nextLyricsMode = if (resolvedLyrics == null) false else state.isLyricsModeEnabled
                        state.copy(
                            currentArtworkBitmap = cached.bitmap,
                            currentTrackLyrics = resolvedLyrics,
                            isLyricsModeEnabled = nextLyricsMode,
                            adaptivePalette = cached.palette ?: AdaptivePaletteColors.fromSeed(profileSeed)
                        )
                    }
                }
            }
        }
    }

    private suspend fun runBootSessionFlow() {
        val prefs = repository.settingsFlow.first()
        val elapsedMs = profileStateStore.getElapsedSinceLastActiveMs()
        val isFresh = profileStateStore.isFreshSession()
        val activeId = profileStateStore.getActiveProfileId(prefs.activeProfileId)
        repository.setActiveProfile(activeId)

        val profiles = repository.profilesWithPlaylists.first()
        val targetProfile = profiles.find { it.profile.id == activeId } ?: profiles.firstOrNull()

        val showWizard = !prefs.setupWizardCompleted
        val showPrompt = !showWizard && isFresh && prefs.askWhoIsListeningOnStartup
        _uiState.update {
            it.copy(
                showSetupWizard = showWizard,
                showWhosListening = showPrompt,
                isFreshSessionLaunch = isFresh,
                elapsedSinceLastActiveMs = elapsedMs
            )
        }

        val cachedTracks = repository.getAllTracksSnapshot()
        val expectsUsb = cachedTracks.any { it.isUsbRelative }

        startUsbMountResolution(
            expectsUsb = expectsUsb,
            onReady = { mountedRoots ->
                viewModelScope.launch {
                    if (mountedRoots.isNotEmpty()) {
                        val existingUsbCount = repository.getAllTracksSnapshot().count { it.isUsbRelative }
                        if (existingUsbCount == 0) {
                            scanner.scanMountedUsbRoot(mountedRoots.first()) { progress ->
                                _uiState.update { it.copy(scanProgress = progress) }
                            }
                        }
                    } else if (
                        prefs.allowFullDeviceLibraryScan &&
                        DeviceCapabilities.hasAudioReadPermission(app) &&
                        repository.getAllTracksSnapshot().isEmpty()
                    ) {
                        scanner.scanDeviceMediaStore { progress ->
                            _uiState.update { it.copy(scanProgress = progress) }
                        }
                    }

                    if (targetProfile != null) {
                        resumeProfilePlayback(
                            profileWithPlaylists = targetProfile,
                            forcePlay = true
                        )
                    }
                }
            }
        )
    }

    fun startUsbMountResolution(
        expectsUsb: Boolean = true,
        onReady: (List<String>) -> Unit = {}
    ) {
        usbWaitJob?.cancel()
        usbWaitJob = viewModelScope.launch {
            var resolved = false
            usbResolver.awaitUsbReady(expectsUsbDrive = expectsUsb).collect { mountState ->
                _uiState.update { it.copy(usbMountState = mountState) }
                when (mountState) {
                    is UsbMountState.Mounted -> {
                        _uiState.update { it.copy(activeUsbRoots = mountState.rootPaths) }
                        playbackController.updateActiveUsbRoots(mountState.rootPaths)
                        if (!resolved) {
                            resolved = true
                            triggerAutomationEvent(BluetoothTriggerEvent.ON_USB_MOUNTED)
                            onReady(mountState.rootPaths)
                        }
                    }
                    is UsbMountState.LocalFallback -> {
                        if (!resolved) {
                            resolved = true
                            onReady(emptyList())
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun scanMountedUsbNow() {
        viewModelScope.launch {
            val roots = usbResolver.discoverMountedUsbRoots()
            if (roots.isEmpty()) {
                startUsbMountResolution(expectsUsb = true) { mounted ->
                    if (mounted.isNotEmpty()) {
                        viewModelScope.launch {
                            val count = scanner.scanMountedUsbRoot(mounted.first()) { p ->
                                _uiState.update { it.copy(scanProgress = p) }
                            }
                            showBanner("Scanned $count tracks from USB (${mounted.first()})")
                        }
                    } else {
                        showBanner("No USB mount found — use USB / Folder picker to grant access")
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        activeUsbRoots = roots,
                        usbMountState = UsbMountState.Mounted(roots, roots.first())
                    )
                }
                playbackController.updateActiveUsbRoots(roots)
                val count = scanner.scanMountedUsbRoot(roots.first()) { p ->
                    _uiState.update { it.copy(scanProgress = p) }
                }
                showBanner("Scanned $count tracks from USB (${roots.first()})")
            }
        }
    }

    fun refreshPermissionState() {
        _uiState.update {
            it.copy(
                hasAudioPermission = DeviceCapabilities.hasAudioReadPermission(app),
                hasRecordAudioPermission = DeviceCapabilities.hasRecordAudioPermission(app),
                hasBluetoothConnectPermission = DeviceCapabilities.hasBluetoothConnectPermission(app),
                hasBluetoothScanPermission = DeviceCapabilities.hasBluetoothScanPermission(app),
                diagnostics = DeviceCapabilities.collectDiagnostics(),
                elapsedSinceLastActiveMs = profileStateStore.getElapsedSinceLastActiveMs()
            )
        }
        audioFxEngine.onRecordAudioPermissionChanged()
        bluetoothDetector.refreshPairedDevices()
    }

    fun refreshDiagnostics() {
        refreshPermissionState()
    }

    fun selectTab(tab: CockpitTab) {
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        _uiState.update { it.copy(libraryFilter = filter) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setExpandedPlayerOnCompact(expanded: Boolean) {
        _uiState.update { it.copy(showExpandedPlayerOnCompact = expanded) }
    }

    fun setShowQueueSheet(show: Boolean) {
        _uiState.update { it.copy(showQueueSheet = show) }
    }

    fun setShowBluetoothTrainingSheet(show: Boolean) {
        if (show) {
            bluetoothDetector.refreshPairedDevices()
        } else {
            bluetoothDetector.stopTrainingScan()
        }
        _uiState.update { it.copy(showBluetoothTrainingSheet = show) }
    }

    fun openWhosListening() {
        _uiState.update { it.copy(showWhosListening = true) }
    }

    fun dismissWhosListening() {
        _uiState.update { it.copy(showWhosListening = false) }
    }

    fun openSetupWizard() {
        _uiState.update { it.copy(showSetupWizard = true, showWhosListening = false) }
    }

    fun dismissSetupWizard(markCompleted: Boolean = true) {
        _uiState.update { it.copy(showSetupWizard = false) }
        if (markCompleted) {
            viewModelScope.launch { repository.setSetupWizardCompleted(true) }
        }
    }

    fun completeSetupWizard() {
        _uiState.update { it.copy(showSetupWizard = false) }
        viewModelScope.launch {
            repository.setSetupWizardCompleted(true)
            showBanner("DashBeat cockpit ready — folders & profile mixes isolated")
        }
    }

    fun setPendingImportTargetProfile(profileId: Long?) {
        _uiState.update { it.copy(pendingImportTargetProfileId = profileId) }
    }

    fun onIgnitionWake() {
        viewModelScope.launch {
            val prefs = repository.settingsFlow.first()
            val isFresh = profileStateStore.isFreshSession()
            if (prefs.setupWizardCompleted && isFresh && prefs.askWhoIsListeningOnStartup) {
                _uiState.update { it.copy(showWhosListening = true) }
            }
            if (prefs.bluetoothAutoTriggerEnabled) {
                bluetoothDetector.detectConnectedDriverProfile()?.let { executeBluetoothMatch(it) }
                triggerAutomationEvent(BluetoothTriggerEvent.ON_IGNITION_WAKE)
            }
            startUsbMountResolution(expectsUsb = repository.getAllTracksSnapshot().any { it.isUsbRelative })
        }
    }

    fun onUsbAttached(label: String) {
        _uiState.update { it.copy(usbBannerLabel = label) }
        startUsbMountResolution(expectsUsb = true)
    }

    fun dismissUsbBanner() {
        _uiState.update { it.copy(usbBannerLabel = null) }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    // --- Bluetooth Training & Consequence Engine ---

    fun startBluetoothTrainingScan() {
        bluetoothDetector.startTrainingScan(15_000L)
    }

    fun stopBluetoothTrainingScan() {
        bluetoothDetector.stopTrainingScan()
    }

    fun refreshBluetoothDevices() {
        bluetoothDetector.refreshPairedDevices()
    }

    fun pushAeroDashStateNow() {
        playbackController.broadcastAeroDashStateNow()
        val profName = activeProfile.value?.profile?.name ?: "None"
        showBanner("Pushed live state to AeroDash (Profile: $profName)")
    }

    fun simulateAeroDashCommand(command: String) {
        container.aeroDashBridge.recordCommandReceived(command)
        when (command) {
            AeroDashBridge.CMD_PLAY_PAUSE -> playbackController.togglePlayPause()
            AeroDashBridge.CMD_PLAY -> playbackController.play()
            AeroDashBridge.CMD_PAUSE -> playbackController.pause()
            AeroDashBridge.CMD_NEXT -> playbackController.skipNext()
            AeroDashBridge.CMD_PREVIOUS -> playbackController.skipPrevious()
            AeroDashBridge.CMD_TOGGLE_SHUFFLE -> playbackController.toggleShuffle()
            AeroDashBridge.CMD_CYCLE_REPEAT -> playbackController.cycleRepeatMode()
            AeroDashBridge.CMD_REQUEST_STATE -> playbackController.broadcastAeroDashStateNow()
        }
        viewModelScope.launch {
            triggerAutomationEvent(BluetoothTriggerEvent.ON_AERODASH_COMMAND)
        }
        showBanner("Executed AeroDash command: $command")
    }

    private suspend fun triggerAutomationEvent(event: BluetoothTriggerEvent) {
        if (!settings.value.bluetoothAutoTriggerEnabled) return
        val cal = Calendar.getInstance()
        val snapshot = CockpitContextSnapshot(
            incomingEvent = event,
            incomingDevice = null,
            isUsbMounted = _uiState.value.activeUsbRoots.isNotEmpty(),
            isNightDimmerOn = settings.value.nightDimmerEnabled,
            hourOfDay = cal.get(Calendar.HOUR_OF_DAY)
        )
        val matches = bluetoothDetector.evaluateContextTrigger(snapshot)
        matches.forEach { executeBluetoothMatch(it) }
    }

    fun saveBluetoothRule(
        existingId: Long?,
        profileId: Long,
        ruleName: String,
        device: BluetoothDeviceCandidate?,
        manualName: String,
        manualMac: String,
        manualSigId: String,
        matchMode: BluetoothMatchMode,
        triggerEvent: BluetoothTriggerEvent,
        logicOperator: ConditionOperator,
        secondaryEvent: BluetoothTriggerEvent,
        secondaryDeviceName: String,
        secondaryMacAddress: String,
        secondarySignatureId: String,
        minRssiDbm: Int,
        priority: Int,
        actions: List<BluetoothAction>,
        targetVolumePercent: Int,
        ttsGreetingTemplate: String
    ) {
        viewModelScope.launch {
            val cleanName = (device?.name ?: manualName).trim()
                .ifEmpty { if (triggerEvent.requiresDevice) "Trained Device" else triggerEvent.shortTag }
            val cleanMac = (device?.macAddress ?: manualMac).trim()
            val cleanSig = (device?.deviceSignatureId ?: manualSigId).trim()
            val kind = device?.deviceKind?.name ?: "OTHER"
            val finalActions = actions.ifEmpty { listOf(BluetoothAction.SWITCH_PROFILE) }
            val rule = BluetoothTriggerRuleEntity(
                id = existingId ?: 0L,
                profileId = profileId,
                ruleName = ruleName.trim().ifEmpty {
                    if (logicOperator == ConditionOperator.SINGLE) "$cleanName Trigger"
                    else "$cleanName ${logicOperator.badge} ${secondaryEvent.shortTag}"
                },
                deviceName = cleanName,
                macAddress = cleanMac,
                deviceSignatureId = cleanSig,
                deviceKind = kind,
                matchMode = matchMode.name,
                triggerEvent = triggerEvent.name,
                logicOperator = logicOperator.name,
                secondaryEvent = secondaryEvent.name,
                secondaryDeviceName = secondaryDeviceName.trim(),
                secondaryMacAddress = secondaryMacAddress.trim(),
                secondarySignatureId = secondarySignatureId.trim(),
                minRssiDbm = minRssiDbm,
                priority = priority,
                actionsCsv = finalActions.joinToString(",") { it.name },
                targetVolumePercent = targetVolumePercent.coerceIn(0, 100),
                ttsGreetingTemplate = ttsGreetingTemplate.trim()
                    .ifEmpty { "Welcome aboard {profile}. Playing your drive mix." },
                isEnabled = true
            )
            repository.saveBluetoothRule(rule)
            showBanner("Saved rule \"${rule.ruleName}\" [${logicOperator.badge}] (${finalActions.size} actions)")
        }
    }

    fun toggleBluetoothRuleEnabled(rule: BluetoothTriggerRuleEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.updateBluetoothRule(rule.copy(isEnabled = enabled))
        }
    }

    fun deleteBluetoothRule(ruleId: Long) {
        viewModelScope.launch {
            repository.deleteBluetoothRule(ruleId)
            showBanner("Removed automation rule")
        }
    }

    fun testFireBluetoothRule(
        rule: BluetoothTriggerRuleEntity,
        simulatedCondA: Boolean = true,
        simulatedCondB: Boolean = false
    ) {
        viewModelScope.launch {
            val op = runCatching { ConditionOperator.valueOf(rule.logicOperator) }
                .getOrDefault(ConditionOperator.SINGLE)
            val effectiveB = if (op == ConditionOperator.SINGLE) false else simulatedCondB
            val passed = RealBluetoothEngine.evaluateRuleConditions(simulatedCondA, op, effectiveB)
            if (!passed) {
                showBanner("${op.label}: A=$simulatedCondA, B=$effectiveB -> FALSE (gate blocked execution)")
                return@launch
            }
            val actions = rule.actionsCsv.split(',')
                .mapNotNull { runCatching { BluetoothAction.valueOf(it.trim()) }.getOrNull() }
                .ifEmpty { listOf(BluetoothAction.SWITCH_PROFILE) }
            executeBluetoothMatch(
                BluetoothProfileMatch(
                    ruleId = rule.id,
                    ruleName = rule.ruleName,
                    profileId = rule.profileId,
                    connectedDeviceName = rule.deviceName,
                    macAddress = rule.macAddress,
                    matchedBy = "Manual Test (${op.badge}: A=$simulatedCondA, B=$effectiveB)",
                    logicSummary = "${op.badge} [A=$simulatedCondA, B=$effectiveB]",
                    actions = actions,
                    targetVolumePercent = rule.targetVolumePercent,
                    ttsGreetingTemplate = rule.ttsGreetingTemplate
                )
            )
        }
    }

    private suspend fun executeBluetoothMatch(match: BluetoothProfileMatch) {
        val targetProfile = repository.profilesWithPlaylists.first()
            .find { it.profile.id == match.profileId }

        if (match.ruleId > 0L) {
            repository.markBluetoothRuleTriggered(match.ruleId)
        }

        val actions = match.actions
        val profileName = targetProfile?.profile?.name ?: "Driver"
        val seat = SeatPosition.fromKey(targetProfile?.profile?.seatPosition)

        // 1. Switch profile first if requested (so subsequent playlist/fav actions target it!)
        if (BluetoothAction.SWITCH_PROFILE in actions && targetProfile != null) {
            val outgoingId = profileStateStore.getActiveProfileId()
            if (outgoingId != targetProfile.profile.id) {
                playbackController.saveStateForProfileNow(outgoingId)
            }
            repository.setActiveProfile(targetProfile.profile.id)
        }

        // 2. UI, Visualizer & Display consequences
        if (BluetoothAction.DISMISS_STARTUP_OVERLAY in actions) {
            _uiState.update { it.copy(showWhosListening = false) }
        }
        if (BluetoothAction.FOCUS_NOW_PLAYING in actions) {
            _uiState.update {
                it.copy(
                    currentTab = CockpitTab.PLAYER,
                    showExpandedPlayerOnCompact = true
                )
            }
        }
        if (BluetoothAction.ENABLE_NIGHT_DIMMER in actions) {
            repository.setNightDimmer(true)
        } else if (BluetoothAction.DISABLE_NIGHT_DIMMER in actions) {
            repository.setNightDimmer(false)
        }

        when {
            BluetoothAction.SET_VISUALIZER_ORBITAL in actions -> setVisualizerStyle(VisualizerStyle.ORBITAL_GLOW)
            BluetoothAction.SET_VISUALIZER_WAVE in actions -> setVisualizerStyle(VisualizerStyle.OSCILLOSCOPE_WAVE)
            BluetoothAction.SET_VISUALIZER_SPECTRUM in actions -> setVisualizerStyle(VisualizerStyle.DUAL_SPECTRUM)
        }

        // 3. EQ, Speed, Sleep Timer & Volume control consequences
        when {
            BluetoothAction.APPLY_EQ_BASS_BOOST in actions -> {
                setEqPreset(1)
                setBassBoost(800)
            }
            BluetoothAction.APPLY_EQ_ROAD_TRIP in actions -> {
                setEqPreset(2)
                setBassBoost(550)
            }
            BluetoothAction.APPLY_EQ_VOCAL_CLARITY in actions -> {
                setEqPreset(3)
                setBassBoost(150)
            }
            BluetoothAction.APPLY_EQ_NIGHT_LOUNGE in actions -> {
                setEqPreset(4)
                setBassBoost(250)
            }
        }

        when {
            BluetoothAction.SET_SPEED_CHILL in actions -> setPlaybackSpeed(0.85f)
            BluetoothAction.SET_SPEED_PODCAST in actions -> setPlaybackSpeed(1.25f)
            BluetoothAction.SET_SPEED_NORMAL in actions -> setPlaybackSpeed(1.0f)
        }

        when {
            BluetoothAction.START_SLEEP_TIMER_30 in actions -> playbackController.startSleepTimer(30)
            BluetoothAction.START_SLEEP_TIMER_60 in actions -> playbackController.startSleepTimer(60)
        }

        if (BluetoothAction.SET_MEDIA_VOLUME in actions) {
            runCatching {
                val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val targetVol = ((match.targetVolumePercent.coerceIn(0, 100) / 100f) * maxVol)
                    .toInt().coerceIn(0, maxVol)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
            }
        }

        // 4. Playback mode & track selection consequences
        if (BluetoothAction.ENABLE_COLE_SHUFFLE in actions) {
            playbackController.setShuffleMode(ShuffleMode.COLE_SHUFFLE)
        } else if (BluetoothAction.ENABLE_SHUFFLE in actions) {
            playbackController.setShuffleMode(ShuffleMode.STANDARD)
        } else if (BluetoothAction.DISABLE_SHUFFLE in actions) {
            playbackController.setShuffleMode(ShuffleMode.OFF)
        }
        if (BluetoothAction.SET_REPEAT_ONE in actions) {
            playbackController.setRepeatMode(Player.REPEAT_MODE_ONE)
        }
        if (BluetoothAction.RESCAN_USB_LIBRARY in actions) {
            scanMountedUsbNow()
        }

        val hasPlaySourceAction = BluetoothAction.SHUFFLE_FAVORITES in actions ||
            BluetoothAction.PLAY_TOP_FAVORITE in actions ||
            BluetoothAction.PLAY_BOUND_PLAYLIST in actions ||
            BluetoothAction.SHUFFLE_USB_FOLDER in actions

        when {
            BluetoothAction.PAUSE_PLAYBACK in actions -> {
                playbackController.pausePlayback()
            }
            BluetoothAction.PLAY_TOP_FAVORITE in actions && targetProfile != null -> {
                val favs = repository.observeFavoriteTracks(targetProfile.profile.id).first()
                if (favs.isNotEmpty()) {
                    playbackController.playQueue(favs, 0, "$profileName's Top Favourites", autoPlay = true)
                } else {
                    resumeProfilePlayback(targetProfile, forcePlay = true)
                }
            }
            BluetoothAction.SHUFFLE_FAVORITES in actions && targetProfile != null -> {
                val favs = repository.observeFavoriteTracks(targetProfile.profile.id).first()
                if (favs.isNotEmpty()) {
                    playbackController.playQueue(favs.shuffled(), 0, "$profileName's Favourites", autoPlay = true)
                } else {
                    resumeProfilePlayback(targetProfile, forcePlay = true)
                }
            }
            BluetoothAction.PLAY_BOUND_PLAYLIST in actions && targetProfile != null -> {
                val plId = targetProfile.profile.defaultPlaylistId
                    ?: targetProfile.boundPlaylists.firstOrNull()?.id
                val pwt = plId?.let { repository.getPlaylistWithTracks(it) }
                if (pwt != null && pwt.tracks.isNotEmpty()) {
                    playbackController.playQueue(pwt.tracks, 0, pwt.playlist.name, autoPlay = true)
                } else {
                    resumeProfilePlayback(targetProfile, forcePlay = true)
                }
            }
            BluetoothAction.SHUFFLE_USB_FOLDER in actions && targetProfile != null -> {
                val scopedPool = repository.getScopedTracksForProfile(targetProfile.profile.id)
                val hint = targetProfile.profile.boundFolderHint.ifBlank { profileName }
                val folderTracks = scopedPool.filter { FolderOwnershipMatcher.trackMatchesHint(it, hint) }
                val pool = folderTracks.ifEmpty { scopedPool }
                if (pool.isNotEmpty()) {
                    playbackController.playQueue(pool.shuffled(), 0, "$profileName's USB Folder", autoPlay = true)
                }
            }
            BluetoothAction.SWITCH_PROFILE in actions && targetProfile != null -> {
                val autoPlay = BluetoothAction.AUTO_PLAY_RESUME in actions
                resumeProfilePlayback(targetProfile, forcePlay = autoPlay)
            }
            BluetoothAction.AUTO_PLAY_RESUME in actions -> {
                playbackController.playIfPaused()
            }
        }

        if (BluetoothAction.SKIP_NEXT_TRACK in actions && !hasPlaySourceAction) {
            playbackController.skipNext()
        }

        // 5. Voice TTS greeting & AeroDash push
        if (BluetoothAction.ANNOUNCE_TTS_GREETING in actions) {
            val playlistLabel = targetProfile?.boundPlaylists?.firstOrNull()?.name ?: "car mix"
            val spoken = match.ttsGreetingTemplate
                .replace("{profile}", profileName)
                .replace("{seat}", seat.shortLabel)
                .replace("{playlist}", playlistLabel)
                .replace("{device}", match.connectedDeviceName)
            speakTtsGreeting(spoken)
        }
        if (BluetoothAction.PUSH_AERODASH_STATE in actions) {
            container.aeroDashBridge.setActiveProfileInfo(profileName, seat.shortLabel)
            playbackController.broadcastAeroDashStateNow()
        }

        // 6. Telemetry alert & execution log
        val actionsLabel = actions.joinToString(" • ") { it.label }
        bluetoothDetector.recordTriggerExecution(
            BluetoothTriggerLogEntry(
                ruleName = match.ruleName.ifBlank { profileName },
                deviceName = match.connectedDeviceName,
                matchedBy = match.matchedBy,
                actionsSummary = actionsLabel
            )
        )
        if (BluetoothAction.SHOW_TELEMETRY_BANNER in actions) {
            showBanner("Trigger [${match.logicSummary}]: $profileName (${seat.shortLabel})")
        }
    }

    private fun speakTtsGreeting(message: String) {
        if (tts == null) {
            tts = TextToSpeech(app) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    runCatching {
                        tts?.language = Locale.getDefault()
                        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "dashbeat_bt_greet")
                    }
                }
            }
        } else if (ttsReady) {
            runCatching {
                tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "dashbeat_bt_greet")
            }
        }
    }

    // --- Profile Management ---

    fun selectProfileAtStartup(profileWithPlaylists: ProfileWithPlaylists) {
        viewModelScope.launch {
            val outgoingId = profileStateStore.getActiveProfileId()
            val incoming = profileWithPlaylists.profile
            if (outgoingId != incoming.id) {
                playbackController.saveStateForProfileNow(outgoingId)
            }

            repository.setActiveProfile(incoming.id)
            _uiState.update {
                it.copy(
                    showWhosListening = false,
                    adaptivePalette = if (playbackState.value.currentTrack == null) {
                        AdaptivePaletteColors.fromSeed(Color(incoming.accentColorArgb))
                    } else {
                        it.adaptivePalette
                    }
                )
            }

            val autoPlay = incoming.autoPlayOnSelect && settings.value.autoPlayOnProfileSelect
            resumeProfilePlayback(profileWithPlaylists, forcePlay = autoPlay)
            showBanner("Switched to ${incoming.name}")
        }
    }

    private suspend fun resumeProfilePlayback(
        profileWithPlaylists: ProfileWithPlaylists,
        forcePlay: Boolean
    ) {
        val profile = profileWithPlaylists.profile
        val prefs = repository.settingsFlow.first()
        val scopedPool = repository.getScopedTracksForProfile(profile.id)
        val allowedIds = scopedPool.map { it.id }.toSet()
        val savedState = profileStateStore.getProfileState(profile.id)

        if (savedState.queueIds.isNotEmpty()) {
            val rawQueue = repository.getTracksByIdsOrdered(savedState.queueIds)
            val queueTracks = if (prefs.strictFolderOwnership) {
                rawQueue.filter { it.id in allowedIds }
            } else {
                rawQueue
            }
            if (queueTracks.isNotEmpty()) {
                val targetIndex = savedState.lastRelativePath?.let { rel ->
                    queueTracks.indexOfFirst {
                        it.relativePath == rel || it.uri == rel
                    }
                }?.takeIf { it >= 0 } ?: 0

                playbackController.playQueue(
                    tracks = queueTracks,
                    startIndex = targetIndex,
                    playlistName = savedState.playlistName ?: "${profile.name}'s Mix",
                    startPositionMs = savedState.lastPositionMs,
                    autoPlay = forcePlay || savedState.wasPlaying
                )
                return
            }
        }

        val boundPlaylistId = profile.defaultPlaylistId
            ?: profileWithPlaylists.boundPlaylists.firstOrNull()?.id

        if (boundPlaylistId != null) {
            val pwt = repository.getPlaylistWithTracks(boundPlaylistId)
            val plTracks = if (pwt != null && prefs.strictFolderOwnership) {
                pwt.tracks.filter { it.id in allowedIds }
            } else {
                pwt?.tracks.orEmpty()
            }
            if (pwt != null && plTracks.isNotEmpty()) {
                playbackController.playQueue(
                    tracks = plTracks,
                    startIndex = 0,
                    playlistName = pwt.playlist.name,
                    autoPlay = forcePlay
                )
                return
            }
        }

        if (scopedPool.isNotEmpty()) {
            val hint = profile.boundFolderHint.ifBlank { profile.name }
            val folderTracks = scopedPool.filter { FolderOwnershipMatcher.trackMatchesHint(it, hint) }
            val targetTracks = folderTracks.ifEmpty { scopedPool }
            val queueName = if (folderTracks.isNotEmpty()) "${profile.name}'s Folder" else "${profile.name}'s Mix"
            if (forcePlay) {
                playbackController.playQueue(targetTracks, 0, queueName, autoPlay = true)
            }
        } else if (prefs.strictFolderOwnership) {
            // Do not keep another profile's exclusive folder playing when switching into a profile with 0 tracks
            val currentTrack = playbackState.value.currentTrack
            if (currentTrack != null && currentTrack.id !in allowedIds) {
                playbackController.clearQueue()
            }
        }
    }

    fun scanDeviceLibrary() {
        viewModelScope.launch {
            refreshPermissionState()
            if (!settings.value.allowFullDeviceLibraryScan) {
                showBanner("Full library scan is OFF by default — enable opt-in in Cockpit Settings or pick folders")
                return@launch
            }
            val count = scanner.scanDeviceMediaStore { progress ->
                _uiState.update { it.copy(scanProgress = progress) }
            }
            showBanner(
                if (count > 0) "Indexed $count local audio tracks"
                else "No audio files found in MediaStore — try Import Folder / USB"
            )
        }
    }

    fun prepareFolderImport(treeUri: Uri) {
        val rawPath = treeUri.lastPathSegment ?: "Drive"
        val suggested = rawPath.substringAfterLast(':').substringAfterLast('/').ifBlank { "Car USB Mix" }
        val isUsb = rawPath.contains("usb", ignoreCase = true) ||
            !rawPath.startsWith("primary:", ignoreCase = true)
        _uiState.update {
            it.copy(
                pendingFolderImport = PendingFolderImport(
                    treeUri = treeUri,
                    suggestedName = suggested,
                    isUsbLikely = isUsb
                )
            )
        }
    }

    fun cancelFolderImport() {
        _uiState.update { it.copy(pendingFolderImport = null, pendingImportTargetProfileId = null) }
    }

    fun confirmFolderImport(
        treeUri: Uri,
        playlistName: String,
        isUsbDrive: Boolean,
        targetProfileIds: Set<Long>
    ) {
        val inWizard = _uiState.value.showSetupWizard
        _uiState.update {
            it.copy(
                pendingFolderImport = null,
                pendingImportTargetProfileId = null,
                usbBannerLabel = null
            )
        }
        viewModelScope.launch {
            val result = scanner.importFolderOrUsb(
                treeUri = treeUri,
                customPlaylistName = playlistName,
                isUsbDrive = isUsbDrive,
                bindToProfileIds = targetProfileIds
            ) { progress ->
                _uiState.update { it.copy(scanProgress = progress) }
            }
            val ownerNames = profilesWithPlaylists.value
                .filter { it.profile.id in targetProfileIds }
                .map { it.profile.name }
            val extraM3u = if (result.m3uPlaylistsCreated > 0) {
                " (+${result.m3uPlaylistsCreated} M3U)"
            } else ""
            val ownerSuffix = if (ownerNames.isNotEmpty()) {
                " -> Only ${ownerNames.joinToString(", ")}"
            } else {
                " (Shared)"
            }
            showBanner("Imported \"${result.playlistName}\": ${result.trackCount} tracks$extraM3u$ownerSuffix")
            if (!inWizard) {
                _uiState.update {
                    it.copy(
                        currentTab = CockpitTab.LIBRARY,
                        libraryFilter = LibraryFilter.FOLDERS
                    )
                }
            }
        }
    }

    fun assignFolderToProfile(folder: DiscoveredFolder, profileId: Long) {
        viewModelScope.launch {
            repository.assignFolderToProfile(
                profileId = profileId,
                folderKey = folder.folderKey,
                displayName = folder.displayName,
                relativePathPrefix = folder.relativePathPrefix,
                treeUri = folder.treeUri,
                exclusive = true
            )
            val ownerName = profilesWithPlaylists.value.find { it.profile.id == profileId }?.profile?.name ?: "Profile"
            showBanner("Bound \"${folder.displayName}\" exclusively to $ownerName")
        }
    }

    fun toggleFolderProfileOwner(folder: DiscoveredFolder, profileId: Long) {
        viewModelScope.launch {
            repository.toggleFolderOwner(
                folderKey = folder.folderKey,
                displayName = folder.displayName,
                relativePathPrefix = folder.relativePathPrefix,
                treeUri = folder.treeUri,
                profileId = profileId
            )
            val updatedOwners = if (profileId in folder.ownerProfileIds) {
                folder.ownerProfileIds - profileId
            } else {
                folder.ownerProfileIds + profileId
            }
            val ownerNames = profilesWithPlaylists.value
                .filter { it.profile.id in updatedOwners }
                .map { it.profile.name }
            if (ownerNames.isEmpty()) {
                showBanner("\"${folder.displayName}\" is now shared across all cabin profiles")
            } else {
                showBanner("\"${folder.displayName}\" locked strictly to: ${ownerNames.joinToString(", ")}")
            }
        }
    }

    fun unassignFolder(folder: DiscoveredFolder) {
        viewModelScope.launch {
            repository.unassignFolder(folder.folderKey)
            showBanner("\"${folder.displayName}\" is now shared across cabin profiles")
        }
    }

    fun setStrictFolderOwnership(enabled: Boolean) {
        viewModelScope.launch {
            repository.setStrictFolderOwnership(enabled)
            showBanner(
                if (enabled) "Strict Folder Isolation ON — profiles never mix"
                else "Strict Folder Isolation OFF — full cabin library visible"
            )
        }
    }

    fun setAllowFullDeviceLibraryScan(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAllowFullDeviceLibraryScan(enabled)
            showBanner(
                if (enabled) "Opted IN to Full Media Library Scan"
                else "Full Media Library Scan disabled — bound folders only"
            )
        }
    }

    fun toggleLyricsMode() {
        val current = _uiState.value
        if (current.currentTrackLyrics == null) {
            _uiState.update { it.copy(isLyricsModeEnabled = false) }
            return
        }
        _uiState.update { it.copy(isLyricsModeEnabled = !it.isLyricsModeEnabled) }
    }

    fun resyncFolderPlaylist(playlist: PlaylistEntity) {
        val treeUriStr = playlist.sourceTreeUri ?: return
        val uri = Uri.parse(treeUriStr)
        viewModelScope.launch {
            val result = scanner.importFolderOrUsb(
                treeUri = uri,
                customPlaylistName = playlist.name,
                isUsbDrive = playlist.sourceType == PlaylistEntity.SOURCE_USB_IMPORT,
                bindToProfileId = null
            ) { progress ->
                _uiState.update { it.copy(scanProgress = progress) }
            }
            showBanner("Re-synced \"${result.playlistName}\" (${result.trackCount} tracks)")
        }
    }

    fun createSampleSynthTracks() {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id
            val result = scanner.createSampleSynthPack(bindToProfileId = profileId)
            showBanner("Created ${result.trackCount} offline synth WAV tracks!")
            val pwt = repository.getPlaylistWithTracks(result.playlistId)
            if (pwt != null && pwt.tracks.isNotEmpty()) {
                playbackController.playQueue(pwt.tracks, 0, pwt.playlist.name, autoPlay = true)
            }
        }
    }

    fun playTracks(tracks: List<TrackEntity>, startIndex: Int, sourceName: String) {
        playbackController.playQueue(tracks, startIndex, sourceName, autoPlay = true)
    }

    fun playWithColeShuffle(tracks: List<TrackEntity>, sourceName: String) {
        if (tracks.isEmpty()) {
            showBanner("No tracks available to ColeShuffle")
            return
        }
        playbackController.startColeShuffleMix(tracks, sourceName)
        showBanner("ColeShuffle (${playbackState.value.coleShufflePreset.label}) • $sourceName")
    }

    fun enqueueTrackNext(track: TrackEntity) {
        playbackController.enqueueNext(track)
        showBanner("Playing next: \"${track.title}\"")
    }

    fun enqueueTrackLast(track: TrackEntity) {
        playbackController.enqueueLast(track)
        showBanner("Added \"${track.title}\" to queue")
    }

    fun removeTrackFromQueue(index: Int) {
        if (playbackController.removeFromQueue(index)) {
            showBanner("Removed track from queue")
        }
    }

    fun skipToQueueIndex(index: Int) {
        playbackController.skipToQueueIndex(index)
    }

    fun reshuffleUpcomingQueue() {
        playbackController.reshuffleUpcomingNow()
        showBanner("ColeShuffle refreshed upcoming tracks")
    }

    fun playPlaylist(playlistWithTracks: PlaylistWithTracks, shuffleFirst: Boolean = false) {
        if (playlistWithTracks.tracks.isEmpty()) {
            showBanner("Playlist \"${playlistWithTracks.playlist.name}\" is empty")
            return
        }
        val list = if (shuffleFirst) playlistWithTracks.tracks.shuffled() else playlistWithTracks.tracks
        playbackController.playQueue(list, 0, playlistWithTracks.playlist.name, autoPlay = true)
    }

    fun toggleFavorite(track: TrackEntity) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id
            if (profileId == null) {
                showBanner("Create or select a profile first to save Favourites")
                return@launch
            }
            val added = repository.toggleFavorite(profileId, track.id)
            showBanner(if (added) "Added \"${track.title}\" to Favourites" else "Removed from Favourites")
        }
    }

    fun createPlaylist(name: String, description: String, bindToActiveProfile: Boolean) {
        viewModelScope.launch {
            val profileId = if (bindToActiveProfile) activeProfile.value?.profile?.id else null
            repository.createPlaylist(
                name = name,
                description = description,
                bindToProfileId = profileId
            )
            showBanner("Created playlist \"$name\"")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, playlistName: String, track: TrackEntity) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track.id)
            showBanner("Added \"${track.title}\" to $playlistName")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun deletePlaylist(playlist: PlaylistEntity) {
        viewModelScope.launch {
            repository.deletePlaylist(playlist.id)
            showBanner("Deleted playlist \"${playlist.name}\"")
        }
    }

    fun togglePlaylistBinding(profileId: Long, playlistId: Long, bind: Boolean) {
        viewModelScope.launch {
            repository.togglePlaylistProfileBinding(profileId, playlistId, bind)
        }
    }

    fun setProfileDefaultPlaylist(profileId: Long, playlistId: Long?) {
        viewModelScope.launch {
            repository.setProfileDefaultPlaylist(profileId, playlistId)
        }
    }

    fun saveProfile(
        existingId: Long?,
        name: String,
        tagline: String,
        iconKey: String,
        accentColorArgb: Long,
        boundFolderHint: String,
        defaultPlaylistId: Long?,
        boundPlaylistIds: List<Long>,
        autoPlayOnSelect: Boolean,
        seatPosition: SeatPosition = SeatPosition.UNASSIGNED
    ) {
        viewModelScope.launch {
            val savedId = repository.createOrUpdateProfile(
                existingId = existingId,
                name = name,
                tagline = tagline,
                iconKey = iconKey,
                accentColorArgb = accentColorArgb,
                boundFolderHint = boundFolderHint,
                defaultPlaylistId = defaultPlaylistId,
                boundPlaylistIds = boundPlaylistIds,
                autoPlayOnSelect = autoPlayOnSelect,
                seatPosition = seatPosition
            )
            if (existingId == null || profilesWithPlaylists.value.isEmpty()) {
                repository.setActiveProfile(savedId)
            }
            showBanner("Saved profile \"$name\"")
        }
    }

    fun deleteProfile(profile: DriverProfileEntity) {
        viewModelScope.launch {
            repository.deleteProfile(profile)
            val remaining = profilesWithPlaylists.value.filter { it.profile.id != profile.id }
            if (settings.value.activeProfileId == profile.id) {
                repository.setActiveProfile(remaining.firstOrNull()?.profile?.id ?: 0L)
            }
            showBanner("Removed profile \"${profile.name}\"")
        }
    }

    fun deleteAllDefaultProfiles() {
        viewModelScope.launch {
            repository.deleteAllDefaultProfiles()
            showBanner("Deleted default seat profiles")
        }
    }

    fun restoreFourSeatProfiles() {
        viewModelScope.launch {
            repository.restoreCabinSeatProfiles()
            showBanner("Restored Mom & Dad (Front Row), JulianD & Ivan")
        }
    }

    // --- Cockpit & AudioFX Settings ---

    fun setAskStartup(enabled: Boolean) {
        viewModelScope.launch { repository.setAskStartup(enabled) }
    }

    fun setAutoPlayProfile(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoPlayProfile(enabled) }
    }

    fun setNightDimmer(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNightDimmer(enabled)
            if (enabled) {
                triggerAutomationEvent(BluetoothTriggerEvent.ON_HEADLIGHTS_ON)
            }
        }
    }

    fun setDrivingModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDrivingModeEnabled(enabled)
            showBanner(
                if (enabled) "Driving Mode ON — High-contrast large controls"
                else "Driving Mode OFF — Standard cockpit UI"
            )
        }
    }

    fun toggleDrivingMode() {
        setDrivingModeEnabled(!settings.value.drivingModeEnabled)
    }

    fun setGlassBlurMode(mode: GlassBlurMode) {
        viewModelScope.launch { repository.setGlassBlurMode(mode) }
    }

    fun setVisualizerEnabled(enabled: Boolean) {
        audioFxEngine.setVisualizerEnabled(enabled)
        viewModelScope.launch { repository.setVisualizerEnabled(enabled) }
    }

    fun setVisualizerStyle(style: VisualizerStyle) {
        viewModelScope.launch { repository.setVisualizerStyle(style) }
    }

    fun setEqPreset(index: Int) {
        audioFxEngine.applyEqPreset(index)
        viewModelScope.launch { repository.setEqPresetIndex(index) }
    }

    fun cycleEqPreset() {
        val names = fxStatus.value.eqPresetNames.ifEmpty { com.example.playback.AudioFxStatus.DEFAULT_EQ_PRESETS }
        val nextIndex = (settings.value.eqPresetIndex + 1) % names.size
        setEqPreset(nextIndex)
        showBanner("EQ Preset: ${names[nextIndex]}")
    }

    fun setBassBoost(strength: Int) {
        audioFxEngine.applyBassBoost(strength)
        viewModelScope.launch { repository.setBassBoostStrength(strength) }
    }

    fun setPlaybackSpeed(speed: Float) {
        playbackController.setPlaybackSpeed(speed)
        viewModelScope.launch { repository.setPlaybackSpeed(speed) }
    }

    fun setBluetoothAutoTriggerEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setBluetoothAutoTriggerEnabled(enabled) }
    }

    fun startSleepTimer(minutes: Int?) {
        playbackController.startSleepTimer(minutes)
        showBanner(if (minutes == null) "Sleep timer cleared" else "Sleep timer set for $minutes min")
    }

    fun cycleShuffleMode() {
        playbackController.cycleShuffleMode()
    }

    fun setShuffleMode(mode: ShuffleMode) {
        playbackController.setShuffleMode(mode)
    }

    fun selectColeShufflePreset(preset: ColeShufflePreset) {
        playbackController.setColeShufflePreset(preset)
    }

    fun toggleLikeTrack(track: TrackEntity) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id
            if (profileId == null) {
                showBanner("Select or create a profile first")
                return@launch
            }
            val result = repository.toggleTrackLike(profileId, track.id)
            if (result.ratingValue == 1) {
                repository.setTrackUserRating(track.id, 1)
                showBanner("Liked \"${track.title}\" — boosted in ColeShuffle")
            } else {
                repository.setTrackUserRating(track.id, 0)
                showBanner("Cleared Like for \"${track.title}\"")
            }
            playbackController.refreshSmartShuffleQueueIfActive()
        }
    }

    fun toggleDislikeTrack(track: TrackEntity) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id ?: 0L
            val isCurrentlyDisliked = track.id in dislikedTrackIds.value
            if (isCurrentlyDisliked) {
                repository.setTrackUserRating(track.id, 0)
                if (profileId > 0L) repository.setProfileTrackRating(profileId, track.id, 0)
                showBanner("Restored \"${track.title}\" to Smart Shuffle pool")
            } else {
                if (playbackState.value.currentTrack?.id == track.id) {
                    playbackController.dislikeCurrentTrackAndSkip()
                } else {
                    repository.setTrackUserRating(track.id, -1)
                    if (profileId > 0L) repository.setProfileTrackRating(profileId, track.id, -1)
                }
                showBanner("Hidden \"${track.title}\" from ColeShuffle")
            }
        }
    }

    fun subscribeOrDislikeArtist(artistName: String, sentiment: Int) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id ?: return@launch
            val saved = repository.setArtistOrFolderPreference(
                profileId = profileId,
                scope = ArtistPreferenceScope.ARTIST,
                rawName = artistName,
                sentiment = sentiment
            )
            if (!saved) {
                showBanner("Placeholder tag \"$artistName\" skipped — try Folder Boost/Cool-down instead")
                return@launch
            }
            val msg = when {
                sentiment > 0 -> "Subscribed to $artistName (+boost in ColeShuffle)"
                sentiment < 0 -> "Muted $artistName in ColeShuffle"
                else -> "Cleared artist preference for $artistName"
            }
            showBanner(msg)
            playbackController.refreshSmartShuffleQueueIfActive()
        }
    }

    fun boostOrCoolFolder(folderName: String, sentiment: Int) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id ?: return@launch
            val saved = repository.setArtistOrFolderPreference(
                profileId = profileId,
                scope = ArtistPreferenceScope.FOLDER,
                rawName = folderName,
                sentiment = sentiment
            )
            if (!saved) return@launch
            val msg = when {
                sentiment > 0 -> "Boosted folder \"$folderName\" in ColeShuffle"
                sentiment < 0 -> "Cooled down folder \"$folderName\" in ColeShuffle"
                else -> "Cleared preference for \"$folderName\""
            }
            showBanner(msg)
            playbackController.refreshSmartShuffleQueueIfActive()
        }
    }

    fun clearArtistOrFolderPref(scopeType: String, normalizedKey: String) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id ?: return@launch
            repository.clearArtistOrFolderPreference(profileId, scopeType, normalizedKey)
            playbackController.refreshSmartShuffleQueueIfActive()
        }
    }

    fun banTargetFromTrack(track: TrackEntity, targetType: BlockTargetType) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id ?: return@launch
            val added = repository.addBlockRuleForTrack(profileId, track, targetType)
            if (!added) {
                showBanner("Cannot block ${targetType.label} — metadata tag is empty or generic")
                return@launch
            }
            val label = when (targetType) {
                BlockTargetType.TRACK -> track.title
                BlockTargetType.ALBUM -> track.album
                BlockTargetType.ARTIST -> track.artist
            }
            showBanner("Blocked ${targetType.label}: \"$label\" (file kept on disk)")
            val current = playbackState.value.currentTrack
            if (current != null) {
                val rules = repository.getProfileBlocklistSnapshot(profileId)
                if (repository.isTrackBlockedByRules(current, rules)) {
                    playbackController.skipNext()
                }
            }
            playbackController.refreshSmartShuffleQueueIfActive()
        }
    }

    fun unbanRule(ruleId: Long) {
        viewModelScope.launch {
            repository.removeBlockRuleById(ruleId)
            showBanner("Removed block rule")
            playbackController.refreshSmartShuffleQueueIfActive()
        }
    }

    fun startMoreLikeThisRadio(track: TrackEntity) {
        playbackController.startMoreLikeThisRadio(track)
        showBanner("More Like This Radio • ${track.title}")
    }

    fun startOrResumeTrainingMode(preview30s: Boolean = false, forceRestart: Boolean = false) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id ?: return@launch
            val eligible = withContext(Dispatchers.IO) {
                repository.getUnblockedScopedTracksForProfile(profileId)
            }
            if (eligible.isEmpty()) {
                showBanner("No unblocked tracks in this profile's folders to train")
                return@launch
            }
            val progress = repository.startOrResumeTrainingSession(
                profileId = profileId,
                eligibleTracks = eligible,
                previewSeconds = if (preview30s) 30 else 0,
                forceRestart = forceRestart
            )
            val byId = eligible.associateBy { it.id }
            val orderedQueue = progress.orderedTrackIds.mapNotNull { byId[it] }
            if (orderedQueue.isEmpty()) {
                showBanner("All tracks already finished in Training Mode!")
                return@launch
            }
            val startIdx = progress.currentIndex.coerceIn(0, orderedQueue.lastIndex)
            _uiState.update { it.copy(showTasteManagerDialog = false, currentTab = CockpitTab.PLAYER) }
            playbackController.playQueue(
                tracks = orderedQueue,
                startIndex = startIdx,
                playlistName = "Training Mode (${progress.reviewedCount}/${orderedQueue.size})",
                autoPlay = true,
                isTrainingSession = true,
                trainingPreviewSec = if (preview30s) 30 else 0
            )
            showBanner(
                if (progress.hasResumableProgress && !forceRestart) {
                    "Resumed Training Mode at track ${startIdx + 1}/${orderedQueue.size}"
                } else {
                    "Started Training Mode (${orderedQueue.size} tracks in order)"
                }
            )
        }
    }

    fun exitTrainingMode() {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id ?: return@launch
            repository.setTrainingSessionActive(profileId, false)
            playbackController.setTrainingPlaybackMode(false, 0)
            showBanner("Training Mode paused — progress saved for next drive")
        }
    }

    fun trainingRateAndAdvance(like: Boolean?) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id ?: return@launch
            val current = playbackState.value.currentTrack ?: return@launch
            val action = when (like) {
                true -> {
                    repository.setProfileTrackRating(profileId, current.id, 1)
                    repository.setTrackUserRating(current.id, 1)
                    "LIKE"
                }
                false -> {
                    repository.setProfileTrackRating(profileId, current.id, -1)
                    repository.setTrackUserRating(current.id, -1)
                    "DISLIKE"
                }
                null -> "SKIP"
            }
            val updated = repository.recordTrainingReview(profileId, current.id, action)
            if (updated?.isCompleted == true) {
                playbackController.setTrainingPlaybackMode(false, 0)
                showBanner("Training Mode complete! Reviewed all ${updated.totalTracks} tracks")
            } else {
                playbackController.skipNext()
            }
        }
    }

    fun adjustCurrentLyricOffset(deltaMs: Long) {
        val current = playbackState.value.currentTrack ?: return
        val key = PlaceholderTagGuard.lyricOffsetKey(current)
        viewModelScope.launch {
            val next = (currentLyricOffsetMs.value + deltaMs).coerceIn(-15_000L, 15_000L)
            repository.setTrackLyricOffsetMs(key, next)
        }
    }

    fun resetCurrentLyricOffset() {
        val current = playbackState.value.currentTrack ?: return
        val key = PlaceholderTagGuard.lyricOffsetKey(current)
        viewModelScope.launch {
            repository.setTrackLyricOffsetMs(key, 0L)
            showBanner("Reset lyric sync offset to 0.0s")
        }
    }

    fun exportBrainJsonToUri(uri: Uri) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id ?: return@launch
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = repository.exportColeShuffleBrainJson(profileId)
                    app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                        writer.write(json)
                    } ?: error("Cannot open output stream")
                }
            }
            showBanner(
                result.fold(
                    onSuccess = { "Exported ColeShuffle Brain JSON backup" },
                    onFailure = { "Export failed: ${it.message}" }
                )
            )
        }
    }

    fun importBrainJsonFromUri(uri: Uri) {
        viewModelScope.launch {
            val profileId = activeProfile.value?.profile?.id ?: return@launch
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Cannot read JSON file")
                    repository.importColeShuffleBrainJson(profileId, raw)
                }
            }
            showBanner(
                result.fold(
                    onSuccess = { count -> "Imported $count ColeShuffle Brain items into profile" },
                    onFailure = { "Import failed: ${it.message}" }
                )
            )
            playbackController.refreshSmartShuffleQueueIfActive()
        }
    }

    fun openWrappedStats() {
        viewModelScope.launch {
            val profile = activeProfile.value?.profile
            val stats = repository.buildWrappedStats(
                profileId = profile?.id ?: 0L,
                profileName = profile?.name ?: "Driver",
                scopedTracks = scopedTracks.value
            )
            _uiState.update { it.copy(showWrappedDialog = true, wrappedStats = stats) }
        }
    }

    fun dismissWrappedStats() {
        _uiState.update { it.copy(showWrappedDialog = false) }
    }

    fun runReadOnlyCleanupScan() {
        viewModelScope.launch {
            _uiState.update { it.copy(showCleanerDialog = true, isScanningCleanup = true) }
            val result = LibraryCleanupScanner.scanTracksReadOnly(app, rawScopedTracks.value)
            _uiState.update { it.copy(isScanningCleanup = false, cleanupScanResult = result) }
        }
    }

    fun dismissCleanerDialog() {
        _uiState.update { it.copy(showCleanerDialog = false) }
    }

    fun confirmCleanupRemoval(selectedTrackIds: List<Long>, deleteDiskFiles: Boolean) {
        if (selectedTrackIds.isEmpty()) {
            _uiState.update { it.copy(showCleanerDialog = false) }
            return
        }
        viewModelScope.launch {
            val targets = rawScopedTracks.value.filter { it.id in selectedTrackIds }
            val diskRemoved = if (deleteDiskFiles) {
                LibraryCleanupScanner.deleteConfirmedFilesFromDisk(app, targets)
            } else 0
            repository.removeTracksAfterConfirmation(selectedTrackIds)
            _uiState.update { it.copy(showCleanerDialog = false, cleanupScanResult = null) }
            showBanner(
                if (deleteDiskFiles) {
                    "Removed ${selectedTrackIds.size} track(s) from library & deleted $diskRemoved file(s)"
                } else {
                    "Removed ${selectedTrackIds.size} entry(s) from library (files kept on storage)"
                }
            )
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 6)
        viewModelScope.launch {
            repository.setCrossfadeSeconds(clamped)
            playbackController.updateAudioEnginePreferences(clamped, settings.value.replayGainEnabled)
            showBanner(if (clamped == 0) "Gapless playback active (Crossfade OFF)" else "Smooth Crossfade set to ${clamped}s")
        }
    }

    fun setReplayGainEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setReplayGainEnabled(enabled)
            playbackController.updateAudioEnginePreferences(settings.value.crossfadeSeconds, enabled)
            showBanner(if (enabled) "ReplayGain Loudness Normalization ON" else "ReplayGain Loudness Normalization OFF")
        }
    }

    fun setAmbientEdgeGlowEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setAmbientEdgeGlowEnabled(enabled) }
    }

    fun setShowStandbyPoster(show: Boolean) {
        _uiState.update { it.copy(showStandbyPoster = show) }
    }

    fun setShowHiResInspector(show: Boolean) {
        _uiState.update { it.copy(showHiResInspector = show) }
    }

    fun setShowTasteManagerDialog(show: Boolean) {
        _uiState.update { it.copy(showTasteManagerDialog = show) }
    }

    fun openTrackActionSheet(track: TrackEntity?) {
        _uiState.update { it.copy(actionSheetTrack = track) }
    }

    fun enrichAcousticTagsNow() {
        viewModelScope.launch {
            val updated = scanner.enrichMissingAcousticMetadata { progress ->
                _uiState.update { it.copy(scanProgress = progress) }
            }
            showBanner(
                if (updated > 0) "Extracted ID3 BPM/Genre/Year/ReplayGain on $updated tracks"
                else "All local tracks already have acoustic tags checked"
            )
        }
    }

    fun resetSmartShuffleCooldowns() {
        viewModelScope.launch {
            repository.resetAllRecencyCooldowns()
            showBanner("Reset 4-day ColeShuffle recency cooldowns")
        }
    }

    fun loadTrackBitmapForRow(track: TrackEntity, onLoaded: (Bitmap?) -> Unit) {
        viewModelScope.launch {
            val seed = _uiState.value.adaptivePalette.primaryAccent
            val resolvedUri = usbResolver.resolvePlayableUri(track, _uiState.value.activeUsbRoots).toString()
            val cached = artCache.loadArtworkAndPalette(resolvedUri, track.albumArtUri, seed)
            onLoaded(cached.bitmap)
        }
    }

    fun setAppLanguageCode(code: String) {
        viewModelScope.launch { repository.setAppLanguageCode(code) }
    }

    fun setCarFastModeEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setCarFastModeEnabled(enabled) }
    }

    fun requestUnlockSettings() {
        _uiState.update { it.copy(showPinLockDialog = true) }
    }

    fun dismissPinLockDialog() {
        _uiState.update { it.copy(showPinLockDialog = false) }
    }

    fun onSettingsPinUnlocked() {
        _uiState.update { it.copy(settingsUnlocked = true, showPinLockDialog = false) }
        val isEs = settings.value.appLanguageCode != "en"
        showBanner(if (isEs) "Ajustes desbloqueados" else "Settings unlocked")
    }

    fun lockSettingsNow() {
        _uiState.update { it.copy(settingsUnlocked = false, showPinLockDialog = false) }
        val isEs = settings.value.appLanguageCode != "en"
        showBanner(if (isEs) "Ajustes bloqueados con PIN" else "Settings locked with PIN")
    }

    fun openCrashLogDialog() {
        _uiState.update { it.copy(showCrashLogDialog = true) }
    }

    fun dismissCrashLogDialog() {
        _uiState.update { it.copy(showCrashLogDialog = false) }
    }

    fun clearDiagnosticLogs() {
        container.crashAndAeroLogStore.clearAll()
        val isEs = settings.value.appLanguageCode != "en"
        showBanner(if (isEs) "Registro limpiado" else "Diagnostic logs cleared")
    }

    fun buildDiagnosticReportText(): String {
        return container.crashAndAeroLogStore.buildFormattedReport(
            trackCount = allTracks.value.size,
            carFastModeActive = settings.value.carFastModeEnabled
        )
    }

    private fun showBanner(message: String) {
        _uiState.update { it.copy(statusBannerMessage = message) }
    }

    override fun onCleared() {
        bluetoothDetector.stopTrainingScan()
        runCatching { tts?.stop(); tts?.shutdown() }
        playbackController.disconnect()
        super.onCleared()
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    return DashBeatViewModel(application) as T
                }
            }
    }
}
