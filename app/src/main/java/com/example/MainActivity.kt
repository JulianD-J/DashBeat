package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ColeShufflePreset
import com.example.data.local.ProfileWithPlaylists
import com.example.data.local.ShuffleMode
import com.example.data.local.TrackEntity
import com.example.data.local.VisualizerStyle
import com.example.media.DeviceCapabilities
import com.example.media.UsbMountState
import com.example.playback.CarSystemEventReceiver
import com.example.playback.SpeedTelemetrySnapshot
import com.example.ui.CockpitTab
import com.example.ui.DashBeatViewModel
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.AmbientAdaptiveBackdrop
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.DashBeatWrappedDialog
import com.example.ui.components.DuplicateAndCorruptCleanerDialog
import com.example.ui.components.FolderImportDialog
import com.example.ui.components.HiResInspectorDialog
import com.example.ui.components.ProfileEditorDialog
import com.example.ui.components.QueueOverlayDialog
import com.example.ui.components.SetupWizardOverlay
import com.example.ui.components.StandbyPosterOverlay
import com.example.ui.components.TasteAndTrainingManagerDialog
import com.example.ui.components.TrackTasteAndBanDialog
import com.example.ui.components.WhosListeningOverlay
import com.example.ui.components.profileIconForKey
import com.example.ui.screens.BluetoothTrainingStudioDialog
import com.example.ui.screens.CockpitSettingsScreen
import com.example.ui.screens.CompactMiniPlayerBar
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingStage
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.ProfilesScreen
import com.example.ui.theme.DashBeatTheme
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapeToken
import com.example.ui.theme.LocalCockpitTokens
import com.example.ui.theme.animateExpressiveColor
import com.example.ui.theme.expressiveBouncyTap
import com.example.ui.theme.expressiveNeighborMomentum
import com.example.ui.theme.expressiveSpringScale
import com.example.ui.theme.rememberExpressiveMorphShape
import com.example.diagnostics.StartupPerformanceTracker
import com.example.ui.components.CrashAndAeroLogViewerDialog
import com.example.ui.components.SettingsPinLockDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.localizedCompactLabel
import com.example.ui.i18n.localizedLabel
import com.example.ui.i18n.tr
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val viewModel: DashBeatViewModel by viewModels {
        DashBeatViewModel.factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        StartupPerformanceTracker.markActivityOnCreate()
        setTheme(R.style.Theme_DashBeat)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            DashBeatRoot(viewModel = viewModel)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (viewModel.playbackController.handleHardwareMediaKey(keyCode)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
fun DashBeatRoot(viewModel: DashBeatViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profiles by viewModel.profilesWithPlaylists.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val discoveredFolders by viewModel.discoveredFolders.collectAsStateWithLifecycle()
    val playlists by viewModel.playlistsWithTracks.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteTrackIds.collectAsStateWithLifecycle()
    val likedIds by viewModel.likedTrackIds.collectAsStateWithLifecycle()
    val dislikedIds by viewModel.dislikedTrackIds.collectAsStateWithLifecycle()
    val artistPreferences by viewModel.artistPreferences.collectAsStateWithLifecycle()
    val blocklistRules by viewModel.blocklistRules.collectAsStateWithLifecycle()
    val activeTrainingSession by viewModel.activeTrainingSession.collectAsStateWithLifecycle()
    val currentLyricOffsetMs by viewModel.currentLyricOffsetMs.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val visualizerFrame by viewModel.visualizerFrame.collectAsStateWithLifecycle()
    val fxStatus by viewModel.fxStatus.collectAsStateWithLifecycle()
    val speedTelemetry by viewModel.speedTelemetry.collectAsStateWithLifecycle()
    val sleepTimerMinutes by viewModel.sleepTimerMinutesRemaining.collectAsStateWithLifecycle()
    val bluetoothRules by viewModel.bluetoothRules.collectAsStateWithLifecycle()
    val bluetoothScanState by viewModel.bluetoothScanState.collectAsStateWithLifecycle()
    val bluetoothDevices by viewModel.bluetoothDevices.collectAsStateWithLifecycle()
    val bluetoothTriggerLog by viewModel.bluetoothTriggerLog.collectAsStateWithLifecycle()

    val currentEqLabel = fxStatus.eqPresetNames.getOrElse(settings.eqPresetIndex) { "Flat" }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<ProfileWithPlaylists?>(null) }
    var showCreateProfileDialog by remember { mutableStateOf(false) }
    var trackToAddToPlaylist by remember { mutableStateOf<TrackEntity?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissionState()
        if (granted && viewModel.settings.value.allowFullDeviceLibraryScan) {
            viewModel.scanDeviceLibrary()
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissionState()
        if (granted) {
            viewModel.setVisualizerEnabled(true)
        }
    }

    val bluetoothPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionState()
        viewModel.refreshBluetoothDevices()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val folderTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.prepareFolderImport(treeUri)
        }
    }

    val exportBrainLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBrainJsonToUri(uri)
        }
    }

    val importBrainLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBrainJsonFromUri(uri)
        }
    }

    // Gate POST_NOTIFICATIONS strictly with Build.VERSION.SDK_INT >= TIRAMISU (API 33)
    LaunchedEffect(playback.isPlaying) {
        if (playback.isPlaying && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(uiState.statusBannerMessage) {
        val msg = uiState.statusBannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusBanner()
    }

    LaunchedEffect(playback.playbackError) {
        val err = playback.playbackError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
        viewModel.playbackController.clearError()
    }

    LaunchedEffect(playback.pivotNotice) {
        val notice = playback.pivotNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        viewModel.playbackController.clearPivotNotice()
    }

    DisposableEffect(context) {
        val receiver = CarSystemEventReceiver(
            onIgnitionWake = { viewModel.onIgnitionWake() },
            onUsbAttached = { label -> viewModel.onUsbAttached(label) },
            onHeadlightChanged = { headlightsOn -> viewModel.setNightDimmer(headlightsOn) }
        )
        CarSystemEventReceiver.registerSafely(context, receiver)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    BackHandler(enabled = uiState.showBluetoothTrainingSheet) {
        viewModel.setShowBluetoothTrainingSheet(false)
    }
    BackHandler(enabled = uiState.showExpandedPlayerOnCompact) {
        viewModel.setExpandedPlayerOnCompact(false)
    }
    BackHandler(enabled = uiState.showWhosListening) {
        viewModel.dismissWhosListening()
    }
    BackHandler(enabled = uiState.showSetupWizard) {
        viewModel.dismissSetupWizard(markCompleted = true)
    }
    BackHandler(enabled = uiState.showStandbyPoster) {
        viewModel.setShowStandbyPoster(false)
    }

    val triggerScanWithPermission: () -> Unit = {
        if (DeviceCapabilities.hasAudioReadPermission(context)) {
            viewModel.scanDeviceLibrary()
        } else {
            audioPermissionLauncher.launch(DeviceCapabilities.audioReadPermission())
        }
    }

    val requestRecordAudioPermission: () -> Unit = {
        if (DeviceCapabilities.hasRecordAudioPermission(context)) {
            viewModel.refreshPermissionState()
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val requestBluetoothPermissions: () -> Unit = {
        bluetoothPermissionsLauncher.launch(DeviceCapabilities.requiredBluetoothPermissions())
    }

    val cycleVisualizerStyle: () -> Unit = {
        val all = VisualizerStyle.entries
        val next = all[(all.indexOf(settings.visualizerStyle) + 1) % all.size]
        viewModel.setVisualizerStyle(next)
    }

    val cyclePlaybackSpeed: () -> Unit = {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f)
        val currentIdx = speeds.indexOfFirst { kotlin.math.abs(it - playback.playbackSpeed) < 0.05f }
        val next = speeds[(currentIdx + 1) % speeds.size]
        viewModel.setPlaybackSpeed(next)
    }

    val cycleSleepTimer: () -> Unit = {
        val options = listOf<Int?>(null, 15, 30, 45, 60)
        val currentIdx = options.indexOf(sleepTimerMinutes)
        val next = options[(currentIdx + 1) % options.size]
        viewModel.startSleepTimer(next)
    }

    val launchFolderPickerForProfile: (Long?) -> Unit = { targetProfileId ->
        viewModel.setPendingImportTargetProfile(targetProfileId)
        folderTreeLauncher.launch(null)
    }

    val triggerFolderOrUsbImport: () -> Unit = {
        launchFolderPickerForProfile(null)
    }

    val appLanguage = AppLanguage.fromCode(settings.appLanguageCode)
    val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
    val contextForDiag = LocalContext.current

    LaunchedEffect(Unit) {
        val dashApp = contextForDiag.applicationContext as? DashBeatApplication
        StartupPerformanceTracker.markFirstFrameRendered(dashApp?.container?.crashAndAeroLogStore)
    }

    CompositionLocalProvider(LocalAppLanguage provides appLanguage) {
    DashBeatTheme(
        adaptiveColors = uiState.adaptivePalette,
        nightDimmerEnabled = settings.nightDimmerEnabled,
        drivingModeEnabled = settings.drivingModeEnabled
    ) {
        val tokens = LocalCockpitTokens.current

        val triggerExportBrainJson: () -> Unit = {
            val safeName = (activeProfile?.profile?.name ?: "driver")
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "driver" }
            exportBrainLauncher.launch("dashbeat_${safeName}_coleshuffle_brain.json")
        }
        val triggerImportBrainJson: () -> Unit = {
            importBrainLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }

        val edgeGlowAlpha by animateFloatAsState(
            targetValue = if (settings.ambientEdgeGlowEnabled &&
                !settings.carFastModeEnabled &&
                !settings.nightDimmerEnabled &&
                !settings.drivingModeEnabled &&
                playback.isPlaying
            ) {
                (0.18f + visualizerFrame.bassEnergy * 0.48f).coerceIn(0.18f, 0.72f)
            } else 0f,
            animationSpec = ExpressiveMotion.SpatialGentle,
            label = "ambientEdgeGlowAlpha"
        )

        AmbientAdaptiveBackdrop(
            blurMode = settings.glassBlurMode,
            isPlaying = playback.isPlaying,
            bassEnergy = if (settings.visualizerEnabled) visualizerFrame.bassEnergy else 0f,
            carFastMode = settings.carFastModeEnabled
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (edgeGlowAlpha > 0.02f) {
                            Modifier.border(
                                width = 2.5.dp,
                                color = tokens.primaryAccent.copy(alpha = edgeGlowAlpha),
                                shape = RoundedCornerShape(16.dp)
                            )
                        } else Modifier
                    )
            ) {
                val isWideCockpit = maxWidth >= 700.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!isWideCockpit &&
                            !uiState.showExpandedPlayerOnCompact &&
                            !uiState.showWhosListening &&
                            !uiState.showSetupWizard
                        ) {
                            CompactCockpitBottomBar(
                                currentTab = uiState.currentTab,
                                onSelectTab = viewModel::selectTab
                            )
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .safeDrawingPadding()
                    ) {
                        CockpitTopBar(
                            activeProfile = activeProfile,
                            nightDimmer = settings.nightDimmerEnabled,
                            drivingMode = settings.drivingModeEnabled,
                            usbMountState = uiState.usbMountState,
                            usbBannerLabel = uiState.usbBannerLabel,
                            speedTelemetry = speedTelemetry,
                            shuffleMode = playback.shuffleMode,
                            coleShufflePreset = playback.coleShufflePreset,
                            onProfileClick = { viewModel.openWhosListening() },
                            onToggleDrivingMode = viewModel::toggleDrivingMode,
                            onToggleNightDimmer = { viewModel.setNightDimmer(!settings.nightDimmerEnabled) },
                            onImportUsbClick = triggerFolderOrUsbImport,
                            onDismissUsbBanner = viewModel::dismissUsbBanner
                        )

                        if (isWideCockpit) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                WideCockpitRail(
                                    currentTab = uiState.currentTab,
                                    onSelectTab = viewModel::selectTab
                                )

                                NowPlayingStage(
                                    playback = playback,
                                    artworkBitmap = uiState.currentArtworkBitmap,
                                    trackLyrics = uiState.currentTrackLyrics,
                                    isLyricsMode = uiState.isLyricsModeEnabled,
                                    activeProfileName = activeProfile?.profile?.name ?: "Driver",
                                    isFavorite = playback.currentTrack?.id in favoriteIds,
                                    isLiked = playback.currentTrack?.id in likedIds,
                                    isDisliked = playback.currentTrack?.id in dislikedIds,
                                    visualizerFrame = visualizerFrame,
                                    visualizerStyle = settings.visualizerStyle,
                                    visualizerEnabled = settings.visualizerEnabled && uiState.hasRecordAudioPermission,
                                    sleepTimerMinutes = sleepTimerMinutes,
                                    showCollapseButton = false,
                                    onCollapse = {},
                                    onToggleLyricsMode = viewModel::toggleLyricsMode,
                                    onSwitchProfileClick = { viewModel.openWhosListening() },
                                    onCycleVisualizerStyle = cycleVisualizerStyle,
                                    onRequestVisualizerPermission = requestRecordAudioPermission,
                                    onCyclePlaybackSpeed = cyclePlaybackSpeed,
                                    onCycleSleepTimer = cycleSleepTimer,
                                    onTogglePlayPause = viewModel.playbackController::togglePlayPause,
                                    onSkipNext = viewModel.playbackController::skipNext,
                                    onSkipPrevious = viewModel.playbackController::skipPrevious,
                                    onSeekTo = viewModel.playbackController::seekTo,
                                    onToggleShuffle = viewModel::cycleShuffleMode,
                                    onSelectColeShufflePreset = viewModel::selectColeShufflePreset,
                                    onCycleRepeat = viewModel.playbackController::cycleRepeatMode,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onToggleLike = viewModel::toggleLikeTrack,
                                    onToggleDislike = viewModel::toggleDislikeTrack,
                                    onOpenTasteSheet = { viewModel.openTrackActionSheet(it) },
                                    onOpenHiResInspector = { viewModel.setShowHiResInspector(true) },
                                    onOpenStandbyPoster = { viewModel.setShowStandbyPoster(true) },
                                    lyricOffsetMs = currentLyricOffsetMs,
                                    onAdjustLyricOffset = viewModel::adjustCurrentLyricOffset,
                                    onResetLyricOffset = viewModel::resetCurrentLyricOffset,
                                    trainingProgress = activeTrainingSession,
                                    onExitTrainingMode = viewModel::exitTrainingMode,
                                    onTrainingDecision = viewModel::trainingRateAndAdvance,
                                    eqPresetLabel = currentEqLabel,
                                    onCycleEqPreset = viewModel::cycleEqPreset,
                                    onPlayQueueIndex = viewModel::skipToQueueIndex,
                                    onAddToPlaylist = { trackToAddToPlaylist = it },
                                    onOpenQueue = { viewModel.setShowQueueSheet(true) },
                                    modifier = Modifier
                                        .weight(0.45f)
                                        .fillMaxHeight()
                                )

                                val rightTab = if (uiState.currentTab == CockpitTab.PLAYER) {
                                    CockpitTab.LIBRARY
                                } else {
                                    uiState.currentTab
                                }
                                CockpitGlassCard(
                                    modifier = Modifier
                                        .weight(0.55f)
                                        .fillMaxHeight(),
                                    shape = RoundedCornerShape(30.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(18.dp)
                                    ) {
                                        WorkspaceTabContent(
                                            tab = rightTab,
                                            viewModel = viewModel,
                                            onScanDevice = triggerScanWithPermission,
                                            onImportFolderOrUsb = triggerFolderOrUsbImport,
                                            onPickFolderForProfile = launchFolderPickerForProfile,
                                            onCreatePlaylist = { showCreatePlaylistDialog = true },
                                            onAddToPlaylist = { trackToAddToPlaylist = it },
                                            onEditProfile = { editingProfile = it },
                                            onCreateProfile = { showCreateProfileDialog = true },
                                            onRequestRecordAudio = requestRecordAudioPermission,
                                            onRequestBluetooth = requestBluetoothPermissions,
                                            onExportBrainJson = triggerExportBrainJson,
                                            onImportBrainJson = triggerImportBrainJson
                                        )
                                    }
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                if (uiState.currentTab == CockpitTab.PLAYER) {
                                    NowPlayingStage(
                                        playback = playback,
                                        artworkBitmap = uiState.currentArtworkBitmap,
                                        trackLyrics = uiState.currentTrackLyrics,
                                        isLyricsMode = uiState.isLyricsModeEnabled,
                                        activeProfileName = activeProfile?.profile?.name ?: "Driver",
                                        isFavorite = playback.currentTrack?.id in favoriteIds,
                                        isLiked = playback.currentTrack?.id in likedIds,
                                        isDisliked = playback.currentTrack?.id in dislikedIds,
                                        visualizerFrame = visualizerFrame,
                                        visualizerStyle = settings.visualizerStyle,
                                        visualizerEnabled = settings.visualizerEnabled && uiState.hasRecordAudioPermission,
                                        sleepTimerMinutes = sleepTimerMinutes,
                                        showCollapseButton = false,
                                        onCollapse = {},
                                        onToggleLyricsMode = viewModel::toggleLyricsMode,
                                        onSwitchProfileClick = { viewModel.openWhosListening() },
                                        onCycleVisualizerStyle = cycleVisualizerStyle,
                                        onRequestVisualizerPermission = requestRecordAudioPermission,
                                        onCyclePlaybackSpeed = cyclePlaybackSpeed,
                                        onCycleSleepTimer = cycleSleepTimer,
                                        onTogglePlayPause = viewModel.playbackController::togglePlayPause,
                                        onSkipNext = viewModel.playbackController::skipNext,
                                        onSkipPrevious = viewModel.playbackController::skipPrevious,
                                        onSeekTo = viewModel.playbackController::seekTo,
                                        onToggleShuffle = viewModel::cycleShuffleMode,
                                        onSelectColeShufflePreset = viewModel::selectColeShufflePreset,
                                        onCycleRepeat = viewModel.playbackController::cycleRepeatMode,
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onToggleLike = viewModel::toggleLikeTrack,
                                        onToggleDislike = viewModel::toggleDislikeTrack,
                                        onOpenTasteSheet = { viewModel.openTrackActionSheet(it) },
                                        onOpenHiResInspector = { viewModel.setShowHiResInspector(true) },
                                        onOpenStandbyPoster = { viewModel.setShowStandbyPoster(true) },
                                        lyricOffsetMs = currentLyricOffsetMs,
                                        onAdjustLyricOffset = viewModel::adjustCurrentLyricOffset,
                                        onResetLyricOffset = viewModel::resetCurrentLyricOffset,
                                        trainingProgress = activeTrainingSession,
                                        onExitTrainingMode = viewModel::exitTrainingMode,
                                        onTrainingDecision = viewModel::trainingRateAndAdvance,
                                        eqPresetLabel = currentEqLabel,
                                        onCycleEqPreset = viewModel::cycleEqPreset,
                                        onPlayQueueIndex = viewModel::skipToQueueIndex,
                                        onAddToPlaylist = { trackToAddToPlaylist = it },
                                        onOpenQueue = { viewModel.setShowQueueSheet(true) }
                                    )
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            WorkspaceTabContent(
                                                tab = uiState.currentTab,
                                                viewModel = viewModel,
                                                onScanDevice = triggerScanWithPermission,
                                                onImportFolderOrUsb = triggerFolderOrUsbImport,
                                                onPickFolderForProfile = launchFolderPickerForProfile,
                                                onCreatePlaylist = { showCreatePlaylistDialog = true },
                                                onAddToPlaylist = { trackToAddToPlaylist = it },
                                                onEditProfile = { editingProfile = it },
                                                onCreateProfile = { showCreateProfileDialog = true },
                                                onRequestRecordAudio = requestRecordAudioPermission,
                                                onRequestBluetooth = requestBluetoothPermissions,
                                                onExportBrainJson = triggerExportBrainJson,
                                                onImportBrainJson = triggerImportBrainJson
                                            )
                                        }
                                        if (playback.currentTrack != null) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            CompactMiniPlayerBar(
                                                playback = playback,
                                                loadBitmap = viewModel::loadTrackBitmapForRow,
                                                onExpand = { viewModel.setExpandedPlayerOnCompact(true) },
                                                onTogglePlayPause = viewModel.playbackController::togglePlayPause,
                                                onSkipNext = viewModel.playbackController::skipNext,
                                                onSkipPrevious = viewModel.playbackController::skipPrevious
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !isWideCockpit && uiState.showExpandedPlayerOnCompact,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(tokens.deepBackdrop.copy(alpha = 0.96f))
                            .safeDrawingPadding()
                            .padding(10.dp)
                    ) {
                        NowPlayingStage(
                            playback = playback,
                            artworkBitmap = uiState.currentArtworkBitmap,
                            trackLyrics = uiState.currentTrackLyrics,
                            isLyricsMode = uiState.isLyricsModeEnabled,
                            activeProfileName = activeProfile?.profile?.name ?: "Driver",
                            isFavorite = playback.currentTrack?.id in favoriteIds,
                            isLiked = playback.currentTrack?.id in likedIds,
                            isDisliked = playback.currentTrack?.id in dislikedIds,
                            visualizerFrame = visualizerFrame,
                            visualizerStyle = settings.visualizerStyle,
                            visualizerEnabled = settings.visualizerEnabled && uiState.hasRecordAudioPermission,
                            sleepTimerMinutes = sleepTimerMinutes,
                            showCollapseButton = true,
                            onCollapse = { viewModel.setExpandedPlayerOnCompact(false) },
                            onToggleLyricsMode = viewModel::toggleLyricsMode,
                            onSwitchProfileClick = { viewModel.openWhosListening() },
                            onCycleVisualizerStyle = cycleVisualizerStyle,
                            onRequestVisualizerPermission = requestRecordAudioPermission,
                            onCyclePlaybackSpeed = cyclePlaybackSpeed,
                            onCycleSleepTimer = cycleSleepTimer,
                            onTogglePlayPause = viewModel.playbackController::togglePlayPause,
                            onSkipNext = viewModel.playbackController::skipNext,
                            onSkipPrevious = viewModel.playbackController::skipPrevious,
                            onSeekTo = viewModel.playbackController::seekTo,
                            onToggleShuffle = viewModel::cycleShuffleMode,
                            onSelectColeShufflePreset = viewModel::selectColeShufflePreset,
                            onCycleRepeat = viewModel.playbackController::cycleRepeatMode,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onToggleLike = viewModel::toggleLikeTrack,
                            onToggleDislike = viewModel::toggleDislikeTrack,
                            onOpenTasteSheet = { viewModel.openTrackActionSheet(it) },
                            onOpenHiResInspector = { viewModel.setShowHiResInspector(true) },
                            onOpenStandbyPoster = { viewModel.setShowStandbyPoster(true) },
                            lyricOffsetMs = currentLyricOffsetMs,
                            onAdjustLyricOffset = viewModel::adjustCurrentLyricOffset,
                            onResetLyricOffset = viewModel::resetCurrentLyricOffset,
                            trainingProgress = activeTrainingSession,
                            onExitTrainingMode = viewModel::exitTrainingMode,
                            onTrainingDecision = viewModel::trainingRateAndAdvance,
                            eqPresetLabel = currentEqLabel,
                            onCycleEqPreset = viewModel::cycleEqPreset,
                            onPlayQueueIndex = viewModel::skipToQueueIndex,
                            onAddToPlaylist = { trackToAddToPlaylist = it },
                            onOpenQueue = { viewModel.setShowQueueSheet(true) }
                        )
                    }
                }

                // Non-blocking 6-second auto-dismiss "Who's Listening?" overlay
                AnimatedVisibility(
                    visible = uiState.showWhosListening,
                    enter = scaleIn(initialScale = 0.94f, animationSpec = ExpressiveMotion.SpatialSuperBouncy) + fadeIn(),
                    exit = scaleOut(targetScale = 0.96f) + fadeOut()
                ) {
                    WhosListeningOverlay(
                        profiles = profiles,
                        activeProfileId = settings.activeProfileId,
                        autoDismissSeconds = 6,
                        onSelectProfile = viewModel::selectProfileAtStartup,
                        onCreateNewProfile = { showCreateProfileDialog = true },
                        onRestoreFourSeats = viewModel::restoreFourSeatProfiles,
                        onDismissKeepPlaying = viewModel::dismissWhosListening
                    )
                }

                // Multi-step Cabin & Folder Setup Wizard
                AnimatedVisibility(
                    visible = uiState.showSetupWizard,
                    enter = scaleIn(initialScale = 0.92f, animationSpec = ExpressiveMotion.SpatialSuperBouncy) + fadeIn(),
                    exit = scaleOut(targetScale = 0.96f) + fadeOut()
                ) {
                    SetupWizardOverlay(
                        profiles = profiles,
                        activeProfileId = settings.activeProfileId,
                        discoveredFolders = discoveredFolders,
                        settings = settings,
                        scanProgress = uiState.scanProgress,
                        totalTracksCount = allTracks.size,
                        onSelectProfile = viewModel::selectProfileAtStartup,
                        onCreateNewProfile = { showCreateProfileDialog = true },
                        onRestoreThreeSeats = viewModel::restoreFourSeatProfiles,
                        onScanUsbNow = viewModel::scanMountedUsbNow,
                        onScanDeviceAudio = triggerScanWithPermission,
                        onPickFolderForProfile = launchFolderPickerForProfile,
                        onCreateSampleSynths = viewModel::createSampleSynthTracks,
                        onAssignFolderToProfile = viewModel::assignFolderToProfile,
                        onToggleFolderOwner = viewModel::toggleFolderProfileOwner,
                        onUnassignFolder = viewModel::unassignFolder,
                        onToggleStrictIsolation = viewModel::setStrictFolderOwnership,
                        onSelectShuffleMode = viewModel::setShuffleMode,
                        onSelectColeShufflePreset = viewModel::selectColeShufflePreset,
                        onSetAskStartup = viewModel::setAskStartup,
                        onSetAutoPlayProfile = viewModel::setAutoPlayProfile,
                        onCompleteWizard = viewModel::completeSetupWizard,
                        onSkipWizard = { viewModel.dismissSetupWizard(markCompleted = true) }
                    )
                }

                // [4.5] Standby Desk & Dash Poster Full-Screen Mode
                AnimatedVisibility(
                    visible = uiState.showStandbyPoster,
                    enter = fadeIn() + scaleIn(initialScale = 0.96f),
                    exit = fadeOut() + scaleOut(targetScale = 0.96f)
                ) {
                    StandbyPosterOverlay(
                        playback = playback,
                        artworkBitmap = uiState.currentArtworkBitmap,
                        currentLyrics = uiState.currentTrackLyrics,
                        lyricOffsetMs = currentLyricOffsetMs,
                        visualizerFrame = visualizerFrame,
                        onTogglePlayPause = viewModel.playbackController::togglePlayPause,
                        onSkipNext = viewModel.playbackController::skipNext,
                        onDismiss = { viewModel.setShowStandbyPoster(false) }
                    )
                }
            }
        }

        uiState.pendingFolderImport?.let { pending ->
            FolderImportDialog(
                pending = pending,
                activeProfileName = activeProfile?.profile?.name,
                profiles = profiles,
                preselectedOwnerProfileId = uiState.pendingImportTargetProfileId,
                onConfirm = { name, isUsb, ownerProfileIds ->
                    viewModel.confirmFolderImport(pending.treeUri, name, isUsb, ownerProfileIds)
                },
                onDismiss = viewModel::cancelFolderImport
            )
        }

        if (showCreatePlaylistDialog) {
            CreatePlaylistDialog(
                activeProfileName = activeProfile?.profile?.name,
                onCreate = { name, desc, bind ->
                    viewModel.createPlaylist(name, desc, bind)
                    showCreatePlaylistDialog = false
                },
                onDismiss = { showCreatePlaylistDialog = false }
            )
        }

        if (showCreateProfileDialog || editingProfile != null) {
            ProfileEditorDialog(
                editingProfile = editingProfile,
                allPlaylists = playlists,
                discoveredFolders = discoveredFolders,
                onAssignFolderToThisProfile = viewModel::assignFolderToProfile,
                onToggleFolderForProfile = viewModel::toggleFolderProfileOwner,
                onUnassignFolder = { viewModel.unassignFolder(it) },
                onPickNewFolderForProfile = { pid -> launchFolderPickerForProfile(pid) },
                onSave = { existingId, name, tagline, iconKey, colorArgb, folderHint, defaultPlId, boundIds, autoPlay, seatPos ->
                    viewModel.saveProfile(
                        existingId = existingId,
                        name = name,
                        tagline = tagline,
                        iconKey = iconKey,
                        accentColorArgb = colorArgb,
                        boundFolderHint = folderHint,
                        defaultPlaylistId = defaultPlId,
                        boundPlaylistIds = boundIds,
                        autoPlayOnSelect = autoPlay,
                        seatPosition = seatPos
                    )
                    showCreateProfileDialog = false
                    editingProfile = null
                },
                onOpenBluetoothTraining = {
                    viewModel.setShowBluetoothTrainingSheet(true)
                },
                onDismiss = {
                    showCreateProfileDialog = false
                    editingProfile = null
                }
            )
        }

        if (uiState.showBluetoothTrainingSheet) {
            BluetoothTrainingStudioDialog(
                scanState = bluetoothScanState,
                devices = bluetoothDevices,
                rules = bluetoothRules,
                triggerLog = bluetoothTriggerLog,
                profiles = profiles,
                onRequestPermissions = requestBluetoothPermissions,
                onRefreshPaired = viewModel::refreshBluetoothDevices,
                onStartScan = viewModel::startBluetoothTrainingScan,
                onStopScan = viewModel::stopBluetoothTrainingScan,
                onSaveRule = viewModel::saveBluetoothRule,
                onToggleRuleEnabled = viewModel::toggleBluetoothRuleEnabled,
                onDeleteRule = viewModel::deleteBluetoothRule,
                onTestFireRule = viewModel::testFireBluetoothRule,
                onDismiss = { viewModel.setShowBluetoothTrainingSheet(false) }
            )
        }

        trackToAddToPlaylist?.let { track ->
            AddToPlaylistDialog(
                track = track,
                playlists = playlists,
                onSelectPlaylist = { pwt ->
                    viewModel.addTrackToPlaylist(pwt.playlist.id, pwt.playlist.name, track)
                    trackToAddToPlaylist = null
                },
                onCreateNewPlaylist = {
                    trackToAddToPlaylist = null
                    showCreatePlaylistDialog = true
                },
                onDismiss = { trackToAddToPlaylist = null }
            )
        }

        if (uiState.showQueueSheet) {
            QueueOverlayDialog(
                queue = playback.queue,
                currentIndex = playback.currentIndex,
                playlistName = playback.activePlaylistName,
                onSelectIndex = { idx ->
                    viewModel.skipToQueueIndex(idx)
                },
                onDismiss = { viewModel.setShowQueueSheet(false) },
                likedIds = likedIds,
                favoriteIds = favoriteIds,
                isColeShuffleActive = playback.shuffleMode == ShuffleMode.COLE_SHUFFLE,
                onReshuffleUpcoming = viewModel::reshuffleUpcomingQueue,
                onRemoveIndex = viewModel::removeTrackFromQueue
            )
        }

        // [2.5] Hi-Res Audio Inspector Modal
        if (uiState.showHiResInspector && playback.currentTrack != null) {
            HiResInspectorDialog(
                track = playback.currentTrack!!,
                replayGainEnabled = settings.replayGainEnabled,
                crossfadeSeconds = settings.crossfadeSeconds,
                fxStatus = fxStatus,
                onDismiss = { viewModel.setShowHiResInspector(false) }
            )
        }

        // Track Taste, Subscribe Artist, More Like This Radio & Non-Destructive Ban Sheet
        uiState.actionSheetTrack?.let { targetTrack ->
            TrackTasteAndBanDialog(
                track = targetTrack,
                isLiked = targetTrack.id in likedIds,
                isFavorite = targetTrack.id in favoriteIds,
                isDisliked = targetTrack.id in dislikedIds,
                artistPrefs = artistPreferences,
                onToggleLike = { viewModel.toggleLikeTrack(targetTrack) },
                onToggleFavorite = { viewModel.toggleFavorite(targetTrack) },
                onToggleDislike = { viewModel.toggleDislikeTrack(targetTrack) },
                onMoreLikeThis = { viewModel.startMoreLikeThisRadio(targetTrack) },
                onSubscribeArtist = { artist, sentiment -> viewModel.subscribeOrDislikeArtist(artist, sentiment) },
                onBoostFolder = { folder, sentiment -> viewModel.boostOrCoolFolder(folder, sentiment) },
                onBanTarget = { type -> viewModel.banTargetFromTrack(targetTrack, type) },
                onAddToPlaylist = { trackToAddToPlaylist = targetTrack },
                onDismiss = { viewModel.openTrackActionSheet(null) },
                onPlayNext = { viewModel.enqueueTrackNext(targetTrack) },
                onAddToQueue = { viewModel.enqueueTrackLast(targetTrack) }
            )
        }

        // Resumable Training Mode, Portable JSON Export/Import & Unban Manager
        if (uiState.showTasteManagerDialog) {
            TasteAndTrainingManagerDialog(
                profileName = activeProfile?.profile?.name ?: "Driver",
                trainingProgress = activeTrainingSession,
                artistPreferences = artistPreferences,
                blocklistRules = blocklistRules,
                onStartOrResumeTraining = { preview30s, forceRestart ->
                    viewModel.startOrResumeTrainingMode(preview30s = preview30s, forceRestart = forceRestart)
                },
                onExportJson = {
                    val safeName = (activeProfile?.profile?.name ?: "driver")
                        .lowercase()
                        .replace(Regex("[^a-z0-9]+"), "_")
                        .trim('_')
                        .ifBlank { "driver" }
                    exportBrainLauncher.launch("dashbeat_${safeName}_coleshuffle_brain.json")
                },
                onImportJson = {
                    importBrainLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onClearArtistPref = viewModel::clearArtistOrFolderPref,
                onUnbanRule = viewModel::unbanRule,
                onDismiss = { viewModel.setShowTasteManagerDialog(false) }
            )
        }

        if (uiState.showPinLockDialog) {
            SettingsPinLockDialog(
                onUnlocked = viewModel::onSettingsPinUnlocked,
                onDismiss = viewModel::dismissPinLockDialog
            )
        }

        if (uiState.showCrashLogDialog) {
            val shareReportChooserTitle = tr("Compartir reporte", "Share report")
            val reportClipLabel = tr("Reporte DashBeat", "DashBeat Report")
            val liveMetrics = remember(diagnosticLogs, settings.carFastModeEnabled) {
                StartupPerformanceTracker.snapshot(contextForDiag, settings.carFastModeEnabled)
            }
            CrashAndAeroLogViewerDialog(
                logs = diagnosticLogs,
                metrics = liveMetrics,
                trackCount = allTracks.size,
                onCopyReport = {
                    val report = viewModel.buildDiagnosticReportText()
                    val cm = contextForDiag.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText(reportClipLabel, report))
                    viewModel.dismissCrashLogDialog()
                },
                onShareReport = {
                    val report = viewModel.buildDiagnosticReportText()
                    val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_SUBJECT, "DashBeat Diagnostic Report")
                        putExtra(android.content.Intent.EXTRA_TEXT, report)
                    }
                    runCatching {
                        contextForDiag.startActivity(
                            android.content.Intent.createChooser(sendIntent, shareReportChooserTitle)
                        )
                    }
                },
                onClearLogs = viewModel::clearDiagnosticLogs,
                onDismiss = viewModel::dismissCrashLogDialog
            )
        }

        // [6.1] DashBeat Wrapped Modal
        if (uiState.showWrappedDialog && uiState.wrappedStats != null) {
            DashBeatWrappedDialog(
                stats = uiState.wrappedStats!!,
                onDismiss = viewModel::dismissWrappedStats
            )
        }

        // [6.2] Duplicate & Corrupted Track Cleaner (Requires explicit confirmation)
        if (uiState.showCleanerDialog) {
            DuplicateAndCorruptCleanerDialog(
                isScanning = uiState.isScanningCleanup,
                scanResult = uiState.cleanupScanResult,
                onConfirmRemoval = viewModel::confirmCleanupRemoval,
                onDismiss = viewModel::dismissCleanerDialog
            )
        }
    }
    }
}

@Composable
private fun WorkspaceTabContent(
    tab: CockpitTab,
    viewModel: DashBeatViewModel,
    onScanDevice: () -> Unit,
    onImportFolderOrUsb: () -> Unit,
    onPickFolderForProfile: (Long?) -> Unit,
    onCreatePlaylist: () -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onEditProfile: (ProfileWithPlaylists) -> Unit,
    onCreateProfile: () -> Unit,
    onRequestRecordAudio: () -> Unit,
    onRequestBluetooth: () -> Unit,
    onExportBrainJson: () -> Unit,
    onImportBrainJson: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val scopedTracks by viewModel.scopedTracks.collectAsStateWithLifecycle()
    val discoveredFolders by viewModel.discoveredFolders.collectAsStateWithLifecycle()
    val playlists by viewModel.playlistsWithTracks.collectAsStateWithLifecycle()
    val smartAutoPlaylists by viewModel.smartAutoPlaylists.collectAsStateWithLifecycle()
    val profiles by viewModel.profilesWithPlaylists.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteTrackIds.collectAsStateWithLifecycle()
    val likedIds by viewModel.likedTrackIds.collectAsStateWithLifecycle()
    val blocklistRules by viewModel.blocklistRules.collectAsStateWithLifecycle()
    val activeTrainingSession by viewModel.activeTrainingSession.collectAsStateWithLifecycle()
    val favoriteTracks by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val fxStatus by viewModel.fxStatus.collectAsStateWithLifecycle()
    val visualizerFrame by viewModel.visualizerFrame.collectAsStateWithLifecycle()
    val bluetoothRules by viewModel.bluetoothRules.collectAsStateWithLifecycle()
    val bluetoothTriggerLog by viewModel.bluetoothTriggerLog.collectAsStateWithLifecycle()
    val aeroDashSyncStatus by viewModel.aeroDashSyncStatus.collectAsStateWithLifecycle()
    val speedTelemetry by viewModel.speedTelemetry.collectAsStateWithLifecycle()
    val dislikedTrackIds by viewModel.dislikedTrackIds.collectAsStateWithLifecycle()
    val acousticTaggedCount by viewModel.acousticTaggedCount.collectAsStateWithLifecycle()
    val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
    val diagContext = LocalContext.current

    AnimatedContent(
        targetState = tab,
        transitionSpec = {
            (scaleIn(initialScale = 0.88f, animationSpec = ExpressiveMotion.SpatialSuperBouncy) + fadeIn())
                .togetherWith(scaleOut(targetScale = 0.94f) + fadeOut())
        },
        label = "workspaceTab"
    ) { current ->
        when (current) {
            CockpitTab.LIBRARY, CockpitTab.PLAYER -> {
                LibraryScreen(
                    tracks = scopedTracks,
                    currentTrackUri = playback.currentTrack?.uri,
                    favoriteIds = favoriteIds,
                    filter = uiState.libraryFilter,
                    searchQuery = uiState.searchQuery,
                    scanProgress = uiState.scanProgress,
                    hasAudioPermission = uiState.hasAudioPermission,
                    onFilterChange = viewModel::setLibraryFilter,
                    onSearchChange = viewModel::updateSearchQuery,
                    onScanDevice = onScanDevice,
                    onImportFolderOrUsb = onImportFolderOrUsb,
                    onGenerateSampleSynths = viewModel::createSampleSynthTracks,
                    onPlayTrackList = viewModel::playTracks,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onAddToPlaylist = onAddToPlaylist,
                    loadBitmap = viewModel::loadTrackBitmapForRow,
                    activeProfile = activeProfile,
                    allProfiles = profiles,
                    discoveredFolders = discoveredFolders,
                    strictFolderOwnership = settings.strictFolderOwnership,
                    allowFullDeviceLibraryScan = settings.allowFullDeviceLibraryScan,
                    totalUnscopedTrackCount = allTracks.size,
                    onAssignFolderToProfile = viewModel::assignFolderToProfile,
                    onToggleFolderOwner = viewModel::toggleFolderProfileOwner,
                    onUnassignFolder = viewModel::unassignFolder,
                    onOpenSetupWizard = viewModel::openSetupWizard,
                    onToggleStrictIsolation = viewModel::setStrictFolderOwnership,
                    likedIds = likedIds,
                    onTrackOptions = { viewModel.openTrackActionSheet(it) },
                    onColeShuffleMix = viewModel::playWithColeShuffle
                )
            }

            CockpitTab.PLAYLISTS -> {
                PlaylistsScreen(
                    playlists = playlists,
                    profiles = profiles,
                    activeProfile = activeProfile,
                    currentTrackUri = playback.currentTrack?.uri,
                    favoriteIds = favoriteIds,
                    onPlayPlaylist = viewModel::playPlaylist,
                    onPlayTrackInPlaylist = viewModel::playTracks,
                    onCreatePlaylistClick = onCreatePlaylist,
                    onImportFolderOrUsbClick = onImportFolderOrUsb,
                    onResyncFolderPlaylist = viewModel::resyncFolderPlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onToggleBindToActiveProfile = { pid, bind ->
                        val profId = activeProfile?.profile?.id ?: return@PlaylistsScreen
                        viewModel.togglePlaylistBinding(profId, pid, bind)
                    },
                    onSetAsStartupDefault = { pid ->
                        val profId = activeProfile?.profile?.id ?: return@PlaylistsScreen
                        viewModel.setProfileDefaultPlaylist(profId, pid)
                    },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onAddToPlaylist = onAddToPlaylist,
                    loadBitmap = viewModel::loadTrackBitmapForRow,
                    strictFolderOwnership = settings.strictFolderOwnership,
                    smartAutoPlaylists = smartAutoPlaylists,
                    onPlaySmartAutoPlaylist = { autoPl, shuffled ->
                        val q = if (shuffled) autoPl.tracks.shuffled() else autoPl.tracks
                        viewModel.playTracks(q, 0, autoPl.kind.title)
                    },
                    onTrackOptions = { viewModel.openTrackActionSheet(it) }
                )
            }

            CockpitTab.FAVORITES -> {
                FavoritesScreen(
                    favoriteTracks = favoriteTracks,
                    activeProfileName = activeProfile?.profile?.name ?: "Driver",
                    currentTrackUri = playback.currentTrack?.uri,
                    onPlayTracks = viewModel::playTracks,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onAddToPlaylist = onAddToPlaylist,
                    loadBitmap = viewModel::loadTrackBitmapForRow,
                    likedIds = likedIds,
                    onTrackOptions = { viewModel.openTrackActionSheet(it) },
                    onColeShuffleMix = viewModel::playWithColeShuffle
                )
            }

            CockpitTab.PROFILES -> {
                ProfilesScreen(
                    profiles = profiles,
                    bluetoothRules = bluetoothRules,
                    activeProfileId = settings.activeProfileId,
                    onSelectProfile = viewModel::selectProfileAtStartup,
                    onEditProfile = onEditProfile,
                    onCreateProfile = onCreateProfile,
                    onDeleteProfile = viewModel::deleteProfile,
                    onDeleteDefaultProfiles = viewModel::deleteAllDefaultProfiles,
                    onRestoreFourSeats = viewModel::restoreFourSeatProfiles,
                    onOpenWhosListening = viewModel::openWhosListening,
                    onOpenBluetoothTraining = { viewModel.setShowBluetoothTrainingSheet(true) },
                    discoveredFolders = discoveredFolders,
                    onPickFolderForProfile = { pid -> onPickFolderForProfile(pid) },
                    onOpenSetupWizard = viewModel::openSetupWizard
                )
            }

            CockpitTab.SETTINGS -> {
                CockpitSettingsScreen(
                    settings = settings,
                    diagnostics = uiState.diagnostics,
                    usbMountState = uiState.usbMountState,
                    elapsedSinceLastActiveMs = uiState.elapsedSinceLastActiveMs,
                    hasRecordAudioPermission = uiState.hasRecordAudioPermission,
                    hasBluetoothPermissions = uiState.hasBluetoothConnectPermission && uiState.hasBluetoothScanPermission,
                    fxStatus = fxStatus,
                    visualizerFrame = visualizerFrame,
                    bluetoothRulesCount = bluetoothRules.count { it.isEnabled },
                    aeroDashSyncStatus = aeroDashSyncStatus,
                    speedTelemetry = speedTelemetry,
                    dislikedCount = dislikedTrackIds.size,
                    acousticTaggedCount = acousticTaggedCount,
                    totalTracksCount = allTracks.size,
                    lastHardwareKeyLabel = playback.lastHardwareKeyLabel,
                    lastBluetoothTrigger = bluetoothTriggerLog.firstOrNull(),
                    onSetAskStartup = viewModel::setAskStartup,
                    onSetAutoPlayProfile = viewModel::setAutoPlayProfile,
                    onSetNightDimmer = viewModel::setNightDimmer,
                    onSetDrivingMode = viewModel::setDrivingModeEnabled,
                    onSetGlassBlurMode = viewModel::setGlassBlurMode,
                    onSetVisualizerEnabled = viewModel::setVisualizerEnabled,
                    onSetVisualizerStyle = viewModel::setVisualizerStyle,
                    onSetEqPreset = viewModel::setEqPreset,
                    onSetBassBoost = viewModel::setBassBoost,
                    onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
                    onSetBluetoothAutoTrigger = viewModel::setBluetoothAutoTriggerEnabled,
                    onCycleShuffleMode = viewModel::cycleShuffleMode,
                    onSetColeShufflePreset = viewModel::selectColeShufflePreset,
                    onEnrichAcousticTags = viewModel::enrichAcousticTagsNow,
                    onResetSmartShuffleCooldowns = viewModel::resetSmartShuffleCooldowns,
                    onRequestRecordAudioPermission = onRequestRecordAudio,
                    onRequestBluetoothPermissions = onRequestBluetooth,
                    onOpenBluetoothTraining = { viewModel.setShowBluetoothTrainingSheet(true) },
                    onPushAeroDashState = viewModel::pushAeroDashStateNow,
                    onTestAeroDashCommand = viewModel::simulateAeroDashCommand,
                    onDeleteDefaultProfiles = viewModel::deleteAllDefaultProfiles,
                    onRestoreFourSeats = viewModel::restoreFourSeatProfiles,
                    onScanUsbRoot = viewModel::scanMountedUsbNow,
                    onRefreshDiagnostics = viewModel::refreshDiagnostics,
                    onSetStrictFolderOwnership = viewModel::setStrictFolderOwnership,
                    onSetAllowFullDeviceScan = viewModel::setAllowFullDeviceLibraryScan,
                    onOpenSetupWizard = viewModel::openSetupWizard,
                    trainingProgress = activeTrainingSession,
                    blockedCount = blocklistRules.size,
                    onSetCrossfadeSeconds = viewModel::setCrossfadeSeconds,
                    onSetReplayGainEnabled = viewModel::setReplayGainEnabled,
                    onSetAmbientEdgeGlowEnabled = viewModel::setAmbientEdgeGlowEnabled,
                    onOpenTasteAndTrainingManager = { viewModel.setShowTasteManagerDialog(true) },
                    onOpenWrappedStats = viewModel::openWrappedStats,
                    onOpenDuplicateCleaner = viewModel::runReadOnlyCleanupScan,
                    onExportBrainJson = onExportBrainJson,
                    onImportBrainJson = onImportBrainJson,
                    settingsUnlocked = uiState.settingsUnlocked,
                    diagnosticLogsCount = diagnosticLogs.size,
                    crashCount = diagnosticLogs.count { it.category == com.example.diagnostics.DiagnosticLogCategory.CRASH },
                    startupMetrics = remember(diagnosticLogs.size, settings.carFastModeEnabled) {
                        StartupPerformanceTracker.snapshot(diagContext, settings.carFastModeEnabled)
                    },
                    onSetAppLanguageCode = viewModel::setAppLanguageCode,
                    onSetCarFastModeEnabled = viewModel::setCarFastModeEnabled,
                    onRequestUnlockSettings = viewModel::requestUnlockSettings,
                    onLockSettingsNow = viewModel::lockSettingsNow,
                    onOpenCrashLogViewer = viewModel::openCrashLogDialog
                )
            }
        }
    }
}

@Composable
private fun CockpitTopBar(
    activeProfile: ProfileWithPlaylists?,
    nightDimmer: Boolean,
    drivingMode: Boolean,
    usbMountState: UsbMountState,
    usbBannerLabel: String?,
    speedTelemetry: SpeedTelemetrySnapshot,
    shuffleMode: ShuffleMode,
    coleShufflePreset: ColeShufflePreset,
    onProfileClick: () -> Unit,
    onToggleDrivingMode: () -> Unit,
    onToggleNightDimmer: () -> Unit,
    onImportUsbClick: () -> Unit,
    onDismissUsbBanner: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    val driveInteraction = remember { MutableInteractionSource() }
    val driveBadgeShape = rememberExpressiveMorphShape(
        from = ExpressiveShapeToken.PILL,
        to = ExpressiveShapeToken.SQUARE,
        morphedToTarget = drivingMode,
        label = "topDriveToggleMorph"
    )
    val driveContainerColor by animateExpressiveColor(
        targetColor = if (drivingMode) tokens.primaryAccent else tokens.glassSurfaceElevated,
        label = "topDriveBg"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrowTop = maxWidth < 480.dp
            val isWideTop = maxWidth >= 700.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = "DashBeat",
                        style = if (drivingMode) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary,
                        maxLines = 1
                    )
                    if (!drivingMode && !isNarrowTop) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = tokens.primaryAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = tr("SIN RED • USB", "OFFLINE • USB"),
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.primaryAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (isWideTop) {
                        if (speedTelemetry.speedKmh != null || speedTelemetry.isListening) {
                            val speedLabel = speedTelemetry.speedKmh?.let { "${it.roundToInt()} km/h" } ?: "GPS"
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, tokens.glassBorder),
                                modifier = Modifier.testTag("car_header_speed_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Speed,
                                        contentDescription = "Vehicle GPS Speed",
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = speedLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary
                                    )
                                }
                            }
                        }
                        if (shuffleMode == ShuffleMode.COLE_SHUFFLE) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = tokens.secondaryAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, tokens.secondaryAccent.copy(alpha = 0.55f)),
                                modifier = Modifier.testTag("car_header_coleshuffle_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "ColeShuffle active",
                                        tint = tokens.secondaryAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = coleShufflePreset.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.secondaryAccent
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val topHaptic = LocalHapticFeedback.current
                    Surface(
                        shape = driveBadgeShape,
                        color = driveContainerColor,
                        border = BorderStroke(
                            width = if (drivingMode) 2.2.dp else 1.4.dp,
                            color = if (drivingMode) Color.White else tokens.primaryAccent.copy(alpha = 0.72f)
                        ),
                        modifier = Modifier
                            .height(if (drivingMode) 56.dp else 48.dp)
                            .expressiveSpringScale(active = drivingMode, activeScale = 1.05f)
                            .expressiveBouncyTap(driveInteraction, pressedScale = 0.88f)
                            .clickable(
                                interactionSource = driveInteraction,
                                indication = null,
                                onClick = {
                                    topHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleDrivingMode()
                                }
                            )
                            .testTag("top_driving_mode_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (drivingMode) 16.dp else 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsCar,
                                contentDescription = if (drivingMode) {
                                    tr("Desactivar modo auto", "Disable driving mode")
                                } else {
                                    tr("Activar modo auto", "Enable driving mode")
                                },
                                tint = if (drivingMode) Color.Black else tokens.primaryAccent,
                                modifier = Modifier.size(if (drivingMode) 24.dp else 20.dp)
                            )
                            Text(
                                text = if (drivingMode) {
                                    tr("MODO AUTO", "DRIVE MODE")
                                } else {
                                    tr("AUTO", "DRIVE")
                                },
                                style = if (drivingMode) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (drivingMode) Color.Black else tokens.textPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    if (activeProfile != null) {
                        val accent = Color(activeProfile.profile.accentColorArgb)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = tokens.glassSurfaceElevated,
                            border = BorderStroke(
                                width = if (drivingMode) 2.dp else 1.dp,
                                color = if (drivingMode) accent else accent.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier
                                .height(if (drivingMode) 54.dp else 48.dp)
                                .clickable(onClick = onProfileClick)
                                .testTag("top_profile_switcher")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (drivingMode) 30.dp else 28.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = profileIconForKey(activeProfile.profile.iconKey),
                                        contentDescription = activeProfile.profile.name,
                                        tint = Color(0xFF080C14),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (!isNarrowTop || !drivingMode) {
                                    Text(
                                        text = activeProfile.profile.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onToggleNightDimmer,
                        modifier = Modifier
                            .size(if (drivingMode) 54.dp else 48.dp)
                            .testTag("top_night_dimmer_button")
                    ) {
                        Icon(
                            imageVector = if (nightDimmer) Icons.Rounded.WbSunny else Icons.Rounded.NightlightRound,
                            contentDescription = if (nightDimmer) {
                                tr("Desactivar brillo nocturno", "Disable night dimmer")
                            } else {
                                tr("Activar brillo nocturno", "Enable night dimmer")
                            },
                            tint = if (nightDimmer) tokens.primaryAccent else tokens.textPrimary,
                            modifier = Modifier.size(if (drivingMode) 28.dp else 24.dp)
                        )
                    }
                }
            }
        }

        var swipedBannerIndex by remember { mutableStateOf<Int?>(null) }
        var swipedBannerIntensity by remember { mutableFloatStateOf(0f) }

        // Boot Delay USB Status Banner ("Waiting for USB drive..." up to 12s) — reacts to neighbor swipes
        AnimatedVisibility(
            visible = usbMountState is UsbMountState.WaitingForUsb,
            enter = scaleIn(initialScale = 0.88f, animationSpec = ExpressiveMotion.SpatialPlayful) + fadeIn(),
            exit = scaleOut(targetScale = 0.90f) + fadeOut()
        ) {
            val waiting = usbMountState as? UsbMountState.WaitingForUsb
            CockpitGlassCard(
                shape = RoundedCornerShape(22.dp),
                elevated = true,
                accentBorderColor = tokens.primaryAccent,
                modifier = Modifier.expressiveNeighborMomentum(
                    index = 0,
                    activeIndex = swipedBannerIndex,
                    intensity = swipedBannerIntensity,
                    maxShiftPx = 12f
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("waiting_for_usb_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = tokens.primaryAccent
                    )
                    Text(
                        text = waiting?.statusText ?: tr("Esperando memoria USB...", "Waiting for USB drive..."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = usbBannerLabel != null,
            enter = scaleIn(initialScale = 0.86f, animationSpec = ExpressiveMotion.SpatialPlayful) + fadeIn(),
            exit = scaleOut(targetScale = 0.90f) + fadeOut()
        ) {
            ExpressiveSwipeableNotificationCard(
                index = 2,
                activeDragIndex = swipedBannerIndex,
                activeDragIntensity = swipedBannerIntensity,
                onDragChanged = { idx, ratio ->
                    swipedBannerIndex = idx
                    swipedBannerIntensity = ratio
                },
                onSwipedDismiss = onDismissUsbBanner,
                accentBorderColor = tokens.secondaryAccent
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Usb, contentDescription = null, tint = tokens.secondaryAccent)
                        Text(
                            text = tr(
                                "USB conectado ($usbBannerLabel) — Desliza o importa",
                                "USB connected ($usbBannerLabel) — Swipe or import"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = onDismissUsbBanner) { Text(tr("Ocultar", "Dismiss")) }
                        Button(
                            onClick = onImportUsbClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.secondaryAccent,
                                contentColor = Color(0xFF080C14)
                            )
                        ) {
                            Text(tr("Importar USB", "Import USB"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressiveSwipeableNotificationCard(
    index: Int,
    activeDragIndex: Int?,
    activeDragIntensity: Float,
    onDragChanged: (Int?, Float) -> Unit,
    onSwipedDismiss: () -> Unit,
    accentBorderColor: Color,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val dismissThresholdPx = 220f

    CockpitGlassCard(
        shape = RoundedCornerShape(22.dp),
        elevated = true,
        accentBorderColor = accentBorderColor,
        modifier = Modifier
            .expressiveNeighborMomentum(
                index = index,
                activeIndex = activeDragIndex,
                intensity = activeDragIntensity,
                maxShiftPx = 14f,
                verticalAxis = true
            )
            .graphicsLayer {
                translationX = offsetX.value
                rotationZ = (offsetX.value / 48f).coerceIn(-6f, 6f)
                alpha = (1f - (abs(offsetX.value) / (dismissThresholdPx * 1.8f))).coerceIn(0.35f, 1f)
            }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    scope.launch {
                        offsetX.snapTo(offsetX.value + delta)
                        val ratio = (abs(offsetX.value) / dismissThresholdPx).coerceIn(0f, 1f)
                        onDragChanged(index, ratio)
                    }
                },
                onDragStopped = { velocity ->
                    scope.launch {
                        val shouldDismiss = abs(offsetX.value) > dismissThresholdPx * 0.68f || abs(velocity) > 900f
                        if (shouldDismiss) {
                            val target = if (offsetX.value >= 0f) 900f else -900f
                            offsetX.animateTo(target, ExpressiveMotion.SpatialFast)
                            onDragChanged(null, 0f)
                            onSwipedDismiss()
                        } else {
                            offsetX.animateTo(0f, ExpressiveMotion.SpatialPlayful)
                            onDragChanged(null, 0f)
                        }
                    }
                }
            )
    ) {
        content()
    }
}

@Composable
private fun WideCockpitRail(
    currentTab: CockpitTab,
    onSelectTab: (CockpitTab) -> Unit
) {
    val tokens = LocalCockpitTokens.current
    val drivingMode = tokens.drivingModeActive
    val haptic = LocalHapticFeedback.current
    val items = listOf(
        CockpitTab.LIBRARY to Icons.Rounded.LibraryMusic,
        CockpitTab.PLAYLISTS to Icons.AutoMirrored.Rounded.QueueMusic,
        CockpitTab.FAVORITES to Icons.Rounded.Favorite,
        CockpitTab.PROFILES to Icons.Rounded.Person,
        CockpitTab.SETTINGS to Icons.Rounded.Tune
    )
    val effectiveTab = if (currentTab == CockpitTab.PLAYER) CockpitTab.LIBRARY else currentTab
    val selectedIndex = items.indexOfFirst { it.first == effectiveTab }.takeIf { it >= 0 }

    CockpitGlassCard(
        modifier = Modifier
            .width(if (drivingMode) 104.dp else 88.dp)
            .fillMaxHeight(),
        shape = RoundedCornerShape(30.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val tightVertical = maxHeight < 460.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = if (tightVertical) 8.dp else 14.dp, horizontal = 6.dp),
                verticalArrangement = if (tightVertical) Arrangement.spacedBy(6.dp, Alignment.CenterVertically) else Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val currentLang = LocalAppLanguage.current
                items.forEachIndexed { index, (tab, icon) ->
                    val selected = effectiveTab == tab
                    CockpitRailButton(
                        label = tab.localizedLabel(currentLang),
                        icon = icon,
                        selected = selected,
                        index = index,
                        selectedIndex = selectedIndex,
                        compactHeight = tightVertical,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(tab)
                        },
                        testTag = "rail_tab_${tab.name.lowercase()}"
                    )
                }
            }
        }
    }
}

@Composable
private fun CockpitRailButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    index: Int,
    selectedIndex: Int?,
    compactHeight: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val tokens = LocalCockpitTokens.current
    val drivingMode = tokens.drivingModeActive
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor by animateExpressiveColor(
        targetColor = when {
            selected -> tokens.primaryAccent
            drivingMode -> Color(0xFF151C2B)
            else -> Color.Transparent
        },
        label = "railContainer"
    )
    val buttonShape = rememberExpressiveMorphShape(
        from = ExpressiveShapeToken.SQUARE,
        to = ExpressiveShapeToken.COOKIE_7,
        morphedToTarget = selected,
        label = "railMorph_$testTag"
    )
    Surface(
        shape = buttonShape,
        color = containerColor,
        border = if (drivingMode) {
            BorderStroke(
                width = if (selected) 2.2.dp else 1.5.dp,
                color = if (selected) Color.White else tokens.glassBorder
            )
        } else null,
        modifier = Modifier
            .size(
                width = if (drivingMode) 88.dp else 74.dp,
                height = when {
                    compactHeight && drivingMode -> 64.dp
                    compactHeight -> 56.dp
                    drivingMode -> 76.dp
                    else -> 66.dp
                }
            )
            .expressiveNeighborMomentum(
                index = index,
                activeIndex = selectedIndex,
                intensity = if (selectedIndex != null) 0.90f else 0f,
                maxShiftPx = 9f,
                verticalAxis = true
            )
            .expressiveSpringScale(active = selected, activeScale = 1.08f)
            .expressiveBouncyTap(interactionSource, pressedScale = 0.85f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    selected -> Color.Black
                    drivingMode -> tokens.textPrimary
                    else -> tokens.textPrimary.copy(alpha = 0.88f)
                },
                modifier = Modifier.size(if (drivingMode) 28.dp else 24.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = if (compactHeight) 10.sp else if (drivingMode) 11.sp else 10.sp,
                fontWeight = if (drivingMode || selected) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    selected -> Color.Black
                    drivingMode -> tokens.textPrimary
                    else -> tokens.textSecondary
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun CompactCockpitBottomBar(
    currentTab: CockpitTab,
    onSelectTab: (CockpitTab) -> Unit
) {
    val tokens = LocalCockpitTokens.current
    val drivingMode = tokens.drivingModeActive
    val haptic = LocalHapticFeedback.current
    val currentLang = LocalAppLanguage.current
    val tabs = listOf(
        CockpitTab.PLAYER to Icons.Rounded.Album,
        CockpitTab.LIBRARY to Icons.Rounded.LibraryMusic,
        CockpitTab.PLAYLISTS to Icons.AutoMirrored.Rounded.QueueMusic,
        CockpitTab.FAVORITES to Icons.Rounded.Favorite,
        CockpitTab.PROFILES to Icons.Rounded.Person,
        CockpitTab.SETTINGS to Icons.Rounded.Tune
    )
    val selectedIndex = tabs.indexOfFirst { it.first == currentTab }.takeIf { it >= 0 }
    NavigationBar(
        containerColor = tokens.glassSurfaceElevated,
        contentColor = tokens.textPrimary,
        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        tabs.forEachIndexed { index, (tab, icon) ->
            val selected = currentTab == tab
            val interactionSource = remember { MutableInteractionSource() }
            val fullLabel = tab.localizedLabel(currentLang)
            val compactLabel = tab.localizedCompactLabel(currentLang)
            NavigationBarItem(
                selected = selected,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTab(tab)
                },
                interactionSource = interactionSource,
                icon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = fullLabel,
                        tint = if (selected) Color.Black else tokens.textPrimary.copy(alpha = 0.88f),
                        modifier = Modifier
                            .size(if (drivingMode) 28.dp else 24.dp)
                            .expressiveSpringScale(active = selected, activeScale = 1.18f)
                    )
                },
                label = {
                    Text(
                        text = compactLabel,
                        fontSize = if (drivingMode) 11.sp else 10.sp,
                        fontWeight = if (drivingMode || selected) FontWeight.Bold else FontWeight.Medium,
                        softWrap = false,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.Black,
                    selectedTextColor = tokens.primaryAccent,
                    indicatorColor = tokens.primaryAccent,
                    unselectedIconColor = if (drivingMode) tokens.textPrimary else tokens.textSecondary,
                    unselectedTextColor = if (drivingMode) tokens.textPrimary else tokens.textSecondary
                ),
                modifier = Modifier
                    .expressiveNeighborMomentum(
                        index = index,
                        activeIndex = selectedIndex,
                        intensity = if (selectedIndex != null) 0.7f else 0f,
                        maxShiftPx = 6f,
                        verticalAxis = false
                    )
                    .expressiveBouncyTap(interactionSource, pressedScale = 0.86f)
                    .testTag("bottom_tab_${tab.name.lowercase()}")
            )
        }
    }
}
