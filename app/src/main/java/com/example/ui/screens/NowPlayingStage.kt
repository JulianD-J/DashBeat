package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.example.data.local.ColeShufflePreset
import com.example.data.local.ShuffleMode
import com.example.data.local.TrackEntity
import com.example.data.local.TrainingSessionProgress
import com.example.data.local.VisualizerStyle
import com.example.media.FilenameMetadataParser
import com.example.media.TrackLyrics
import com.example.playback.PlaybackStateSnapshot
import com.example.playback.VisualizerFrame
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.LyricStageView
import com.example.ui.components.SpinningVinylArtwork
import com.example.ui.components.TrackArtworkThumb
import com.example.ui.components.formatAudioBadge
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatTrackDurationLabel
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapeToken
import com.example.ui.theme.LocalCockpitTokens
import com.example.ui.theme.animateExpressiveColor
import com.example.ui.theme.expressiveBouncyTap
import com.example.ui.theme.expressiveNeighborMomentum
import com.example.ui.theme.rememberExpressiveMorphShape
import com.example.ui.theme.rememberExpressivePressScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NowPlayingStage(
    playback: PlaybackStateSnapshot,
    artworkBitmap: Bitmap?,
    activeProfileName: String,
    isFavorite: Boolean,
    isDisliked: Boolean = false,
    visualizerFrame: VisualizerFrame,
    visualizerStyle: VisualizerStyle,
    visualizerEnabled: Boolean,
    sleepTimerMinutes: Int?,
    showCollapseButton: Boolean,
    onCollapse: () -> Unit,
    onSwitchProfileClick: () -> Unit,
    onCycleVisualizerStyle: () -> Unit,
    onRequestVisualizerPermission: () -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onSelectColeShufflePreset: (ColeShufflePreset) -> Unit = {},
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onToggleDislike: (TrackEntity) -> Unit = {},
    onAddToPlaylist: (TrackEntity) -> Unit,
    onOpenQueue: () -> Unit,
    trackLyrics: TrackLyrics? = null,
    isLyricsMode: Boolean = false,
    onToggleLyricsMode: () -> Unit = {},
    isLiked: Boolean = false,
    onToggleLike: (TrackEntity) -> Unit = {},
    onOpenTasteSheet: (TrackEntity) -> Unit = {},
    onOpenHiResInspector: () -> Unit = {},
    onOpenStandbyPoster: () -> Unit = {},
    lyricOffsetMs: Long = 0L,
    onAdjustLyricOffset: (Long) -> Unit = {},
    onResetLyricOffset: () -> Unit = {},
    trainingProgress: TrainingSessionProgress? = null,
    onExitTrainingMode: () -> Unit = {},
    onTrainingDecision: (Boolean?) -> Unit = {},
    eqPresetLabel: String? = null,
    onCycleEqPreset: (() -> Unit)? = null,
    onPlayQueueIndex: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCockpitTokens.current
    val drivingMode = tokens.drivingModeActive
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val track = playback.currentTrack

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    var lyricsExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(isLyricsMode) {
        if (!isLyricsMode) lyricsExpanded = false
    }

    val duration = playback.durationMs.coerceAtLeast(1L)
    val currentPos = if (isScrubbing) (scrubValue * duration).toLong() else playback.positionMs
    val sliderProgress = if (isScrubbing) scrubValue else (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    val heartScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.28f else 1f,
        animationSpec = ExpressiveMotion.SpatialFast,
        label = "heartPop"
    )
    val heartContainerShape = rememberExpressiveMorphShape(
        from = ExpressiveShapeToken.CIRCLE,
        to = ExpressiveShapeToken.HEART,
        morphedToTarget = isFavorite,
        label = "heartShapeMorph"
    )
    val heartContainerColor by animateExpressiveColor(
        targetColor = if (isFavorite) Color(0xFFF472B6).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
        label = "heartContainerColor"
    )

    val playInteraction = remember { MutableInteractionSource() }
    val playPressScale by rememberExpressivePressScale(playInteraction, pressedScale = 0.85f)
    val playActiveScale by animateFloatAsState(
        targetValue = if (playback.isPlaying) 1.08f else 1f,
        animationSpec = ExpressiveMotion.SpatialPlayful,
        label = "playScale"
    )
    val playMorphShape = rememberExpressiveMorphShape(
        from = ExpressiveShapeToken.CIRCLE,
        to = ExpressiveShapeToken.COOKIE_7,
        morphedToTarget = playback.isPlaying,
        label = "playPolygonMorph"
    )
    val playContainerColor by animateExpressiveColor(
        targetColor = if (playback.isPlaying) tokens.primaryAccent else tokens.secondaryAccent,
        label = "playColorMorph"
    )
    val prevInteraction = remember { MutableInteractionSource() }
    val prevPressScale by rememberExpressivePressScale(prevInteraction, pressedScale = 0.84f)
    val nextInteraction = remember { MutableInteractionSource() }
    val nextPressScale by rememberExpressivePressScale(nextInteraction, pressedScale = 0.84f)

    // Neighbor-reactive physics state for quick pills row
    var activePillIndex by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(activePillIndex) {
        if (activePillIndex != null) {
            delay(360L)
            activePillIndex = null
        }
    }

    CockpitGlassCard(
        modifier = modifier.fillMaxSize(),
        shape = RoundedCornerShape(28.dp),
        elevated = true,
        accentBorderColor = tokens.primaryAccent.copy(alpha = 0.35f)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val compactHeight = maxHeight < 520.dp
            val isPhoneWidth = maxWidth < 500.dp
            val artSize = when {
                drivingMode && maxHeight < 500.dp -> 108.dp
                drivingMode -> 150.dp
                maxHeight < 440.dp -> 124.dp
                maxWidth < 360.dp -> 152.dp
                else -> 182.dp
            }
            val lyricStageHeight = when {
                lyricsExpanded && isPhoneWidth -> (maxHeight - 210.dp).coerceIn(360.dp, 620.dp)
                lyricsExpanded -> (maxHeight - 190.dp).coerceIn(360.dp, 620.dp)
                isPhoneWidth -> (maxHeight - 315.dp).coerceIn(300.dp, 470.dp)
                else -> (maxHeight * 0.50f).coerceIn(280.dp, 460.dp)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isPhoneWidth) 14.dp else 20.dp,
                        vertical = if (maxHeight < 640.dp) 10.dp else 14.dp
                    )
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header strip with permanent Switch Driver button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (showCollapseButton) {
                            IconButton(
                                onClick = onCollapse,
                                modifier = Modifier
                                    .size(if (drivingMode) 60.dp else 54.dp)
                                    .testTag("collapse_now_playing_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Minimize player",
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(if (drivingMode) 34.dp else 30.dp)
                                )
                            }
                        }
                        AnimatedEqualizerBars(
                            isPlaying = playback.isPlaying,
                            barColor = tokens.primaryAccent,
                            modifier = Modifier.size(width = 20.dp, height = 18.dp)
                        )
                        Text(
                            text = if (playback.shuffleMode == ShuffleMode.COLE_SHUFFLE) {
                                "${playback.activePlaylistName ?: "NOW PLAYING"} • ${playback.coleShufflePreset.label}"
                            } else {
                                playback.activePlaylistName ?: "NOW PLAYING"
                            },
                            style = if (drivingMode) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                            color = tokens.secondaryAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = tokens.primaryAccent.copy(alpha = if (drivingMode) 0.22f else 0.16f),
                            border = BorderStroke(if (drivingMode) 2.dp else 1.dp, tokens.primaryAccent.copy(alpha = if (drivingMode) 0.90f else 0.55f)),
                            modifier = Modifier
                                .height(if (drivingMode) 56.dp else 48.dp)
                                .clickable(onClick = onSwitchProfileClick)
                                .testTag("player_switch_profile_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = if (drivingMode) 16.dp else 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwitchAccount,
                                    contentDescription = "Switch driver profile",
                                    tint = tokens.primaryAccent,
                                    modifier = Modifier.size(if (drivingMode) 24.dp else 20.dp)
                                )
                                Text(
                                    text = activeProfileName,
                                    style = if (drivingMode) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }

                        if (track != null) {
                            IconButton(
                                onClick = { onAddToPlaylist(track) },
                                modifier = Modifier
                                    .size(if (drivingMode) 56.dp else 48.dp)
                                    .testTag("now_playing_add_playlist_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = "Add to playlist",
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(if (drivingMode) 30.dp else 24.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenQueue,
                            modifier = Modifier
                                .size(if (drivingMode) 56.dp else 48.dp)
                                .testTag("now_playing_queue_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = "Open queue",
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(if (drivingMode) 30.dp else 24.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (compactHeight) 6.dp else 10.dp))

                // Active Sequential Training Mode Session Strip
                if (playback.isTrainingPlayback) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = tokens.secondaryAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, tokens.secondaryAccent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .testTag("training_mode_active_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "TRAINING MODE • ${(trainingProgress?.reviewedCount ?: 0)}/${trainingProgress?.totalTracks ?: playback.queue.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tokens.secondaryAccent
                                )
                                Text(
                                    text = "Saves progress automatically between drives",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onTrainingDecision(true) },
                                    modifier = Modifier.size(40.dp).testTag("training_like_next")
                                ) {
                                    Icon(Icons.Rounded.ThumbUp, contentDescription = "Like & Next", tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onTrainingDecision(null) },
                                    modifier = Modifier.size(40.dp).testTag("training_skip_next")
                                ) {
                                    Icon(Icons.Rounded.SkipNext, contentDescription = "Skip & Next", tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onTrainingDecision(false) },
                                    modifier = Modifier.size(40.dp).testTag("training_dislike_next")
                                ) {
                                    Icon(Icons.Rounded.ThumbDown, contentDescription = "Dislike & Next", tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = 0.12f),
                                    modifier = Modifier
                                        .clickable(onClick = onExitTrainingMode)
                                        .testTag("training_pause_save_button")
                                ) {
                                    Text(
                                        text = "Save",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Hero Stage: Spinning Vinyl + Real-Time Visualizer OR Spacious Kinetic Lyrics
                val showLyricsStage = isLyricsMode && trackLyrics != null
                AnimatedContent(
                    targetState = Triple(track?.uri ?: "empty", showLyricsStage, trackLyrics?.lines?.size ?: 0),
                    transitionSpec = {
                        (scaleIn(initialScale = 0.88f, animationSpec = ExpressiveMotion.SpatialPlayful) + fadeIn())
                            .togetherWith(scaleOut(targetScale = 0.92f) + fadeOut())
                    },
                    label = "artworkOrLyricsTransition"
                ) { (_, showingLyrics, _) ->
                    if (showingLyrics && trackLyrics != null) {
                        LyricStageView(
                            lyrics = trackLyrics,
                            positionMs = currentPos,
                            durationMs = playback.durationMs,
                            isPlaying = playback.isPlaying,
                            visualizerFrame = visualizerFrame,
                            onSeekTo = onSeekTo,
                            lyricOffsetMs = lyricOffsetMs,
                            onAdjustOffset = onAdjustLyricOffset,
                            onResetOffset = onResetLyricOffset,
                            isExpanded = lyricsExpanded,
                            onToggleExpand = { lyricsExpanded = !lyricsExpanded },
                            modifier = Modifier.height(lyricStageHeight)
                        )
                    } else {
                        val artTapInteraction = remember { MutableInteractionSource() }
                        val artDragX = remember(track?.uri) { Animatable(0f) }
                        SpinningVinylArtwork(
                            bitmap = artworkBitmap,
                            trackTitle = track?.title ?: "DashBeat Cockpit",
                            trackArtist = track?.artist ?: "USB & Offline Audio",
                            isPlaying = playback.isPlaying,
                            artSize = artSize,
                            visualizerFrame = visualizerFrame,
                            visualizerStyle = visualizerStyle,
                            visualizerEnabled = visualizerEnabled,
                            modifier = Modifier
                                .graphicsLayer {
                                    translationX = artDragX.value
                                    rotationZ = (artDragX.value / 34f).coerceIn(-8f, 8f)
                                }
                                .draggable(
                                    orientation = Orientation.Horizontal,
                                    enabled = track != null,
                                    state = rememberDraggableState { delta ->
                                        scope.launch {
                                            artDragX.snapTo((artDragX.value + delta).coerceIn(-220f, 220f))
                                        }
                                    },
                                    onDragStopped = { velocity ->
                                        scope.launch {
                                            val triggered = abs(artDragX.value) > 95f || abs(velocity) > 850f
                                            if (triggered) {
                                                val swipeLeft = artDragX.value < 0f || (abs(artDragX.value) <= 12f && velocity < 0f)
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                if (swipeLeft) onSkipNext() else onSkipPrevious()
                                            }
                                            artDragX.animateTo(0f, ExpressiveMotion.SpatialPlayful)
                                        }
                                    }
                                )
                                .expressiveBouncyTap(artTapInteraction, pressedScale = 0.94f)
                                .clickable(
                                    interactionSource = artTapInteraction,
                                    indication = null,
                                    enabled = track != null
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onTogglePlayPause()
                                }
                        )
                    }
                }

                // Quick Visualizer / Speed / Sleep / Lyrics / Poster Pills (single scrollable row on phones)
                AnimatedVisibility(
                    visible = !(showLyricsStage && lyricsExpanded),
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp)
                ) {
                    val pillHeight = if (drivingMode) 48.dp else 36.dp
                    val pillBorderWidth = if (drivingMode) 1.6.dp else 1.dp
                    val pillTextStyle = if (drivingMode) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall

                    Surface(
                        shape = RoundedCornerShape(if (visualizerFrame.isHardwareActive) 12.dp else 24.dp),
                        color = if (visualizerFrame.isHardwareActive) {
                            tokens.primaryAccent.copy(alpha = 0.24f)
                        } else {
                            Color.White.copy(alpha = if (drivingMode) 0.14f else 0.08f)
                        },
                        border = BorderStroke(
                            pillBorderWidth,
                            if (visualizerFrame.hasPermission) tokens.primaryAccent.copy(alpha = if (drivingMode) 0.85f else 0.55f) else tokens.glassBorder
                        ),
                        modifier = Modifier
                            .height(pillHeight)
                            .expressiveNeighborMomentum(
                                index = 0,
                                activeIndex = activePillIndex,
                                intensity = if (activePillIndex != null) 1f else 0f,
                                maxShiftPx = 10f,
                                verticalAxis = false
                            )
                            .clickable {
                                activePillIndex = 0
                                if (!visualizerFrame.hasPermission) {
                                    onRequestVisualizerPermission()
                                } else {
                                    onCycleVisualizerStyle()
                                }
                            }
                            .testTag("visualizer_pill_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (drivingMode) 14.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(if (drivingMode) 20.dp else 16.dp)
                            )
                            Text(
                                text = when {
                                    !visualizerFrame.hasPermission -> "Enable Live FFT"
                                    !visualizerEnabled -> "Visualizer Off"
                                    else -> visualizerStyle.label
                                },
                                style = pillTextStyle,
                                color = tokens.textPrimary
                            )
                        }
                    }

                    if (onCycleEqPreset != null) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (eqPresetLabel != null && eqPresetLabel != "Flat") {
                                tokens.primaryAccent.copy(alpha = 0.18f)
                            } else {
                                Color.White.copy(alpha = if (drivingMode) 0.14f else 0.08f)
                            },
                            border = BorderStroke(
                                pillBorderWidth,
                                if (eqPresetLabel != null && eqPresetLabel != "Flat") {
                                    tokens.primaryAccent.copy(alpha = 0.65f)
                                } else tokens.glassBorder
                            ),
                            modifier = Modifier
                                .height(pillHeight)
                                .expressiveNeighborMomentum(
                                    index = 5,
                                    activeIndex = activePillIndex,
                                    intensity = if (activePillIndex != null) 1f else 0f,
                                    maxShiftPx = 10f,
                                    verticalAxis = false
                                )
                                .clickable {
                                    activePillIndex = 5
                                    onCycleEqPreset()
                                }
                                .testTag("quick_eq_pill_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = if (drivingMode) 14.dp else 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Equalizer,
                                    contentDescription = "Cycle EQ Preset",
                                    tint = tokens.primaryAccent,
                                    modifier = Modifier.size(if (drivingMode) 20.dp else 15.dp)
                                )
                                Text(
                                    text = eqPresetLabel ?: "EQ",
                                    style = pillTextStyle,
                                    color = tokens.textPrimary
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(if (playback.playbackSpeed != 1.0f) 12.dp else 24.dp),
                        color = if (playback.playbackSpeed != 1.0f) {
                            tokens.secondaryAccent.copy(alpha = 0.22f)
                        } else {
                            Color.White.copy(alpha = if (drivingMode) 0.14f else 0.08f)
                        },
                        border = BorderStroke(pillBorderWidth, tokens.glassBorder),
                        modifier = Modifier
                            .height(pillHeight)
                            .expressiveNeighborMomentum(
                                index = 1,
                                activeIndex = activePillIndex,
                                intensity = if (activePillIndex != null) 1f else 0f,
                                maxShiftPx = 10f,
                                verticalAxis = false
                            )
                            .clickable {
                                activePillIndex = 1
                                onCyclePlaybackSpeed()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (drivingMode) 14.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = tokens.secondaryAccent,
                                modifier = Modifier.size(if (drivingMode) 20.dp else 15.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%.2gx", playback.playbackSpeed),
                                style = pillTextStyle,
                                color = tokens.textPrimary
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(if (sleepTimerMinutes != null) 12.dp else 24.dp),
                        color = if (sleepTimerMinutes != null) {
                            tokens.secondaryAccent.copy(alpha = 0.22f)
                        } else {
                            Color.White.copy(alpha = if (drivingMode) 0.14f else 0.08f)
                        },
                        border = BorderStroke(
                            pillBorderWidth,
                            if (sleepTimerMinutes != null) tokens.secondaryAccent else tokens.glassBorder
                        ),
                        modifier = Modifier
                            .height(pillHeight)
                            .expressiveNeighborMomentum(
                                index = 2,
                                activeIndex = activePillIndex,
                                intensity = if (activePillIndex != null) 1f else 0f,
                                maxShiftPx = 10f,
                                verticalAxis = false
                            )
                            .clickable {
                                activePillIndex = 2
                                onCycleSleepTimer()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (drivingMode) 14.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = if (sleepTimerMinutes != null) tokens.secondaryAccent else tokens.textSecondary,
                                modifier = Modifier.size(if (drivingMode) 20.dp else 15.dp)
                            )
                            Text(
                                text = sleepTimerMinutes?.let { "${it}m Sleep" } ?: "Timer",
                                style = pillTextStyle,
                                color = tokens.textPrimary
                            )
                        }
                    }

                    if (trackLyrics != null) {
                        val lyricPillActive = isLyricsMode
                        val lyricPillShape = rememberExpressiveMorphShape(
                            from = ExpressiveShapeToken.PILL,
                            to = ExpressiveShapeToken.SQUARE,
                            morphedToTarget = lyricPillActive,
                            label = "lyricPillMorph"
                        )
                        Surface(
                            shape = lyricPillShape,
                            color = if (lyricPillActive) {
                                tokens.primaryAccent
                            } else {
                                Color.White.copy(alpha = if (drivingMode) 0.16f else 0.10f)
                            },
                            border = BorderStroke(
                                pillBorderWidth,
                                if (lyricPillActive) Color.White.copy(alpha = 0.85f) else tokens.primaryAccent.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier
                                .height(pillHeight)
                                .expressiveNeighborMomentum(
                                    index = 3,
                                    activeIndex = activePillIndex,
                                    intensity = if (activePillIndex != null) 1f else 0f,
                                    maxShiftPx = 10f,
                                    verticalAxis = false
                                )
                                .clickable {
                                    activePillIndex = 3
                                    onToggleLyricsMode()
                                }
                                .testTag("lyric_mode_toggle_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = if (drivingMode) 14.dp else 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lyrics,
                                    contentDescription = if (lyricPillActive) "Hide Lyrics" else "Show Lyrics",
                                    tint = if (lyricPillActive) Color.Black else tokens.primaryAccent,
                                    modifier = Modifier.size(if (drivingMode) 20.dp else 15.dp)
                                )
                                Text(
                                    text = if (lyricPillActive) "Artwork" else "Lyrics",
                                    style = pillTextStyle,
                                    fontWeight = if (lyricPillActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (lyricPillActive) Color.Black else tokens.textPrimary
                                )
                            }
                        }
                    }

                    // [4.5] Standby Desk & Dash Poster Toggle Pill
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color.White.copy(alpha = if (drivingMode) 0.14f else 0.08f),
                        border = BorderStroke(pillBorderWidth, tokens.glassBorder),
                        modifier = Modifier
                            .height(pillHeight)
                            .expressiveNeighborMomentum(
                                index = 4,
                                activeIndex = activePillIndex,
                                intensity = if (activePillIndex != null) 1f else 0f,
                                maxShiftPx = 10f,
                                verticalAxis = false
                            )
                            .clickable {
                                activePillIndex = 4
                                onOpenStandbyPoster()
                            }
                            .testTag("standby_poster_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (drivingMode) 14.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = "Open Standby Poster Mode",
                                tint = tokens.secondaryAccent,
                                modifier = Modifier.size(if (drivingMode) 20.dp else 15.dp)
                            )
                            Text(
                                text = "Poster",
                                style = pillTextStyle,
                                color = tokens.textPrimary
                            )
                        }
                    }
                }
                }

                Spacer(modifier = Modifier.height(if (compactHeight || (showLyricsStage && lyricsExpanded)) 4.dp else 8.dp))

                // Metadata + Taste Controls:
                // - On compact phones (not Driving Mode): full-width Title/Artist + balanced Taste Bar below so titles never squish
                // - On Car / Wide / Driving Mode: single-row ultra-fast cockpit access
                if (isPhoneWidth && !drivingMode) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedContent(
                            targetState = track?.uri ?: "none",
                            transitionSpec = {
                                (scaleIn(initialScale = 0.92f, animationSpec = ExpressiveMotion.SpatialPlayful) + fadeIn())
                                    .togetherWith(scaleOut(targetScale = 0.95f) + fadeOut())
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = "nowPlayingMetaTransitionPhone"
                        ) { _ ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = track?.title ?: "Ready for the Road",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (track != null) {
                                        FilenameMetadataParser.formatTrackSubtitle(track)
                                    } else {
                                        "Select a track, folder, or USB drive"
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (track != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = tokens.primaryAccent.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .clickable(onClick = onOpenHiResInspector)
                                                .testTag("hires_audio_pill")
                                        ) {
                                            Text(
                                                text = "${formatAudioBadge(track)} • ${track.sourceLabel} ⓘ",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.primaryAccent,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                maxLines = 1
                                            )
                                        }
                                        if (playback.shuffleMode == ShuffleMode.COLE_SHUFFLE && !playback.coleShuffleReason.isNullOrBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = tokens.secondaryAccent.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, tokens.secondaryAccent.copy(alpha = 0.45f)),
                                                modifier = Modifier.testTag("coleshuffle_reason_pill")
                                            ) {
                                                Text(
                                                    text = playback.coleShuffleReason,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.secondaryAccent,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (track != null) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = Color.White.copy(alpha = 0.05f),
                                border = BorderStroke(1.dp, tokens.glassBorder.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleDislike(track)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("now_playing_dislike_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Rounded.ThumbDownOffAlt,
                                            contentDescription = "Dislike & skip",
                                            tint = if (isDisliked) Color(0xFFF87171) else tokens.textSecondary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleLike(track)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("now_playing_like_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isLiked) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbUpOffAlt,
                                            contentDescription = if (isLiked) "Unlike song" else "Like song for ColeShuffle",
                                            tint = if (isLiked) Color(0xFF34D399) else tokens.textSecondary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    FilledIconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onToggleFavorite(track)
                                        },
                                        shape = heartContainerShape,
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = heartContainerColor,
                                            contentColor = if (isFavorite) Color(0xFFF472B6) else tokens.textPrimary
                                        ),
                                        modifier = Modifier
                                            .size(50.dp)
                                            .scale(heartScale)
                                            .testTag("now_playing_favorite_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = if (isFavorite) "Remove favourite" else "Add favourite",
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onOpenTasteSheet(track) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("now_playing_taste_sheet_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreHoriz,
                                            contentDescription = "Subscribe artist, queue & block options",
                                            tint = tokens.textPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AnimatedContent(
                            targetState = track?.uri ?: "none",
                            transitionSpec = {
                                (scaleIn(initialScale = 0.92f, animationSpec = ExpressiveMotion.SpatialPlayful) + fadeIn())
                                    .togetherWith(scaleOut(targetScale = 0.95f) + fadeOut())
                            },
                            modifier = Modifier.weight(1f),
                            label = "nowPlayingMetaTransition"
                        ) { _ ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = track?.title ?: "Ready for the Road",
                                    style = if (drivingMode) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                    maxLines = if (drivingMode) 2 else 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (track != null) {
                                        FilenameMetadataParser.formatTrackSubtitle(track)
                                    } else {
                                        "Select a track, folder, or USB drive"
                                    },
                                    style = if (drivingMode) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (track != null) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = tokens.primaryAccent.copy(alpha = if (drivingMode) 0.22f else 0.16f),
                                            border = BorderStroke(if (drivingMode) 1.5.dp else 1.dp, tokens.primaryAccent.copy(alpha = if (drivingMode) 0.80f else 0.45f)),
                                            modifier = Modifier
                                                .clickable(onClick = onOpenHiResInspector)
                                                .testTag("hires_audio_pill")
                                        ) {
                                            Text(
                                                text = "${formatAudioBadge(track)} • ${track.sourceLabel} ⓘ",
                                                style = if (drivingMode) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                                                color = tokens.primaryAccent,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (playback.shuffleMode == ShuffleMode.COLE_SHUFFLE && !playback.coleShuffleReason.isNullOrBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = tokens.secondaryAccent.copy(alpha = 0.18f),
                                                border = BorderStroke(1.dp, tokens.secondaryAccent.copy(alpha = 0.50f)),
                                                modifier = Modifier.testTag("coleshuffle_reason_pill")
                                            ) {
                                                Text(
                                                    text = playback.coleShuffleReason,
                                                    style = if (drivingMode) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                                                    color = tokens.secondaryAccent,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (track != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleDislike(track)
                                    },
                                    modifier = Modifier
                                        .size(if (drivingMode) 52.dp else 48.dp)
                                        .testTag("now_playing_dislike_button")
                                ) {
                                    Icon(
                                        imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Rounded.ThumbDownOffAlt,
                                        contentDescription = "Dislike & skip",
                                        tint = if (isDisliked) Color(0xFFF87171) else tokens.textSecondary,
                                        modifier = Modifier.size(if (drivingMode) 26.dp else 21.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleLike(track)
                                    },
                                    modifier = Modifier
                                        .size(if (drivingMode) 52.dp else 48.dp)
                                        .testTag("now_playing_like_button")
                                ) {
                                    Icon(
                                        imageVector = if (isLiked) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbUpOffAlt,
                                        contentDescription = if (isLiked) "Unlike song" else "Like song for ColeShuffle",
                                        tint = if (isLiked) Color(0xFF34D399) else tokens.textSecondary,
                                        modifier = Modifier.size(if (drivingMode) 26.dp else 21.dp)
                                    )
                                }
                                FilledIconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleFavorite(track)
                                    },
                                    shape = heartContainerShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = if (drivingMode && !isFavorite) Color(0xFF1A2234) else heartContainerColor,
                                        contentColor = if (isFavorite) Color(0xFFF472B6) else tokens.textPrimary
                                    ),
                                    modifier = Modifier
                                        .size(if (drivingMode) 68.dp else 56.dp)
                                        .scale(heartScale)
                                        .then(
                                            if (drivingMode) Modifier.border(
                                                width = 2.dp,
                                                color = if (isFavorite) Color(0xFFF472B6) else tokens.glassBorder,
                                                shape = heartContainerShape
                                            ) else Modifier
                                        )
                                        .testTag("now_playing_favorite_button")
                                ) {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = if (isFavorite) "Remove favourite" else "Add favourite",
                                        modifier = Modifier.size(if (drivingMode) 32.dp else 26.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onOpenTasteSheet(track) },
                                    modifier = Modifier
                                        .size(if (drivingMode) 52.dp else 48.dp)
                                        .testTag("now_playing_taste_sheet_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = "Subscribe artist, radio & block options",
                                        tint = tokens.textPrimary,
                                        modifier = Modifier.size(if (drivingMode) 26.dp else 22.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (compactHeight) 6.dp else 10.dp))

                // Automotive Seek Bar + Timecodes
                Column(modifier = Modifier.fillMaxWidth()) {
                    Slider(
                        value = sliderProgress,
                        onValueChange = {
                            isScrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            onSeekTo((scrubValue * duration).toLong())
                            isScrubbing = false
                        },
                        enabled = track != null,
                        colors = SliderDefaults.colors(
                            thumbColor = if (drivingMode) Color.White else tokens.primaryAccent,
                            activeTrackColor = tokens.primaryAccent,
                            inactiveTrackColor = Color.White.copy(alpha = if (drivingMode) 0.34f else 0.16f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_seek_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationMs(currentPos),
                            style = if (drivingMode) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                            fontWeight = if (drivingMode) FontWeight.Bold else FontWeight.Medium,
                            color = if (drivingMode) tokens.textPrimary else tokens.textSecondary
                        )
                        Text(
                            text = formatTrackDurationLabel(playback.durationMs),
                            style = if (drivingMode) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                            fontWeight = if (drivingMode) FontWeight.Bold else FontWeight.Medium,
                            color = if (drivingMode) tokens.textPrimary else tokens.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (compactHeight) 6.dp else 10.dp))

                // Giant 64dp+ Car-Safe Transport Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val shuffleMode = playback.shuffleMode
                    val shuffleMorphShape = rememberExpressiveMorphShape(
                        from = ExpressiveShapeToken.CIRCLE,
                        to = ExpressiveShapeToken.SOFT_BURST,
                        morphedToTarget = shuffleMode == ShuffleMode.COLE_SHUFFLE,
                        label = "shuffleMorphShape"
                    )
                    val shuffleBgColor by animateExpressiveColor(
                        targetColor = when (shuffleMode) {
                            ShuffleMode.COLE_SHUFFLE -> tokens.secondaryAccent.copy(alpha = 0.24f)
                            ShuffleMode.STANDARD -> tokens.primaryAccent.copy(alpha = 0.16f)
                            ShuffleMode.OFF -> Color.Transparent
                        },
                        label = "shuffleBgColor"
                    )
                    val shuffleTint by animateExpressiveColor(
                        targetColor = when (shuffleMode) {
                            ShuffleMode.COLE_SHUFFLE -> tokens.secondaryAccent
                            ShuffleMode.STANDARD -> tokens.primaryAccent
                            ShuffleMode.OFF -> tokens.textSecondary
                        },
                        label = "shuffleTint"
                    )
                    val shuffleScale by animateFloatAsState(
                        targetValue = when (shuffleMode) {
                            ShuffleMode.COLE_SHUFFLE -> 1.12f
                            ShuffleMode.STANDARD -> 1.04f
                            ShuffleMode.OFF -> 1.0f
                        },
                        animationSpec = ExpressiveMotion.SpatialPlayful,
                        label = "shuffleScale"
                    )

                    val shuffleInteraction = remember { MutableInteractionSource() }
                    val sideBtnSize = if (drivingMode) 68.dp else 58.dp
                    val skipBtnSize = if (drivingMode) 82.dp else 64.dp
                    val playBtnSize = if (drivingMode) 100.dp else 78.dp

                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleShuffle()
                        },
                        interactionSource = shuffleInteraction,
                        shape = shuffleMorphShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (drivingMode && shuffleMode == ShuffleMode.OFF) {
                                Color(0xFF151C2B)
                            } else {
                                shuffleBgColor
                            },
                            contentColor = if (drivingMode && shuffleMode == ShuffleMode.OFF) {
                                tokens.textPrimary
                            } else {
                                shuffleTint
                            }
                        ),
                        modifier = Modifier
                            .size(sideBtnSize)
                            .scale(shuffleScale)
                            .expressiveBouncyTap(shuffleInteraction, pressedScale = 0.84f)
                            .then(
                                if (drivingMode) Modifier.border(
                                    width = 2.dp,
                                    color = when (shuffleMode) {
                                        ShuffleMode.COLE_SHUFFLE -> tokens.secondaryAccent
                                        ShuffleMode.STANDARD -> tokens.primaryAccent
                                        ShuffleMode.OFF -> tokens.glassBorder
                                    },
                                    shape = shuffleMorphShape
                                ) else Modifier
                            )
                            .testTag("shuffle_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = shuffleMode.label,
                                modifier = Modifier.size(if (drivingMode) 32.dp else 26.dp)
                            )
                            if (shuffleMode == ShuffleMode.COLE_SHUFFLE) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "ColeShuffle active",
                                    tint = tokens.primaryAccent,
                                    modifier = Modifier
                                        .size(13.dp)
                                        .align(Alignment.TopEnd)
                                        .offset(x = 5.dp, y = (-4).dp)
                                )
                            } else if (shuffleMode == ShuffleMode.STANDARD) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .align(Alignment.BottomCenter)
                                        .offset(y = 5.dp)
                                        .background(tokens.primaryAccent, CircleShape)
                                )
                            }
                        }
                    }

                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipPrevious()
                        },
                        interactionSource = prevInteraction,
                        modifier = Modifier
                            .size(skipBtnSize)
                            .scale(prevPressScale)
                            .then(
                                if (drivingMode) Modifier.border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                else Modifier
                            )
                            .testTag("previous_track_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color.White.copy(alpha = if (drivingMode) 0.16f else 0.10f),
                            contentColor = tokens.textPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Canción anterior",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(if (drivingMode) 44.dp else 34.dp)
                        )
                    }

                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTogglePlayPause()
                        },
                        interactionSource = playInteraction,
                        modifier = Modifier
                            .size(playBtnSize)
                            .scale(playActiveScale * playPressScale)
                            .then(
                                if (drivingMode) Modifier.border(2.5.dp, Color.White, playMorphShape)
                                else Modifier
                            )
                            .testTag("play_pause_button"),
                        shape = playMorphShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = playContainerColor,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playback.isPlaying) "Pausa" else "Reproducir",
                            tint = Color.Black,
                            modifier = Modifier.size(if (drivingMode) 52.dp else 40.dp)
                        )
                    }

                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipNext()
                        },
                        interactionSource = nextInteraction,
                        modifier = Modifier
                            .size(skipBtnSize)
                            .scale(nextPressScale)
                            .then(
                                if (drivingMode) Modifier.border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                else Modifier
                            )
                            .testTag("next_track_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color.White.copy(alpha = if (drivingMode) 0.16f else 0.10f),
                            contentColor = tokens.textPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Siguiente canción",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(if (drivingMode) 44.dp else 34.dp)
                        )
                    }

                    val repeatInteraction = remember { MutableInteractionSource() }
                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCycleRepeat()
                        },
                        interactionSource = repeatInteraction,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = when {
                                playback.repeatMode != Player.REPEAT_MODE_OFF -> tokens.secondaryAccent.copy(alpha = 0.22f)
                                drivingMode -> Color(0xFF151C2B)
                                else -> Color.Transparent
                            },
                            contentColor = when {
                                playback.repeatMode != Player.REPEAT_MODE_OFF -> tokens.secondaryAccent
                                drivingMode -> tokens.textPrimary
                                else -> tokens.textSecondary
                            }
                        ),
                        modifier = Modifier
                            .size(sideBtnSize)
                            .expressiveBouncyTap(repeatInteraction, pressedScale = 0.84f)
                            .then(
                                if (drivingMode) Modifier.border(
                                    width = 2.dp,
                                    color = if (playback.repeatMode != Player.REPEAT_MODE_OFF) tokens.secondaryAccent else tokens.glassBorder,
                                    shape = CircleShape
                                ) else Modifier
                            )
                            .testTag("repeat_button")
                    ) {
                        Icon(
                            imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            },
                            contentDescription = "Repetir",
                            tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) tokens.secondaryAccent else tokens.textPrimary,
                            modifier = Modifier.size(if (drivingMode) 32.dp else 26.dp)
                        )
                    }
                }

                // Minimal clutter-free ColeShuffle mode icon strip tucked cleanly below transport bar
                AnimatedVisibility(
                    visible = playback.shuffleMode == ShuffleMode.COLE_SHUFFLE,
                    enter = expandVertically(
                        animationSpec = spring(dampingRatio = 0.42f, stiffness = 360f)
                    ) + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = if (drivingMode) 0.12f else 0.06f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = tokens.secondaryAccent.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .testTag("cole_shuffle_preset_strip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ColeShufflePreset.entries.forEach { preset ->
                                val selected = playback.coleShufflePreset == preset
                                val presetIcon = when (preset) {
                                    ColeShufflePreset.AUTO_DRIVE -> Icons.Rounded.DirectionsCar
                                    ColeShufflePreset.VIBE_LOCK -> Icons.Rounded.GraphicEq
                                    ColeShufflePreset.FORGOTTEN_GEMS -> Icons.Rounded.Explore
                                    ColeShufflePreset.CROWD_PLEASER -> Icons.Rounded.Groups
                                }
                                val iconBg by animateExpressiveColor(
                                    targetColor = if (selected) tokens.secondaryAccent else Color.Transparent,
                                    label = "coleIconBg_${preset.name}"
                                )
                                val iconScale by animateFloatAsState(
                                    targetValue = if (selected) 1.12f else 0.94f,
                                    animationSpec = ExpressiveMotion.SpatialFast,
                                    label = "coleIconScale_${preset.name}"
                                )
                                val iconShape = rememberExpressiveMorphShape(
                                    from = ExpressiveShapeToken.CIRCLE,
                                    to = ExpressiveShapeToken.SQUARE,
                                    morphedToTarget = selected,
                                    label = "coleIconMorph_${preset.name}"
                                )
                                IconButton(
                                    onClick = { onSelectColeShufflePreset(preset) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .scale(iconScale)
                                        .testTag("cole_preset_${preset.name.lowercase()}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .background(iconBg, iconShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = presetIcon,
                                            contentDescription = preset.label,
                                            tint = if (selected) Color(0xFF080C14) else tokens.textSecondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // Car & Wide Cockpit "Up Next" 2-Track Preview Strip
                val upcomingPairs = remember(playback.queue, playback.currentIndex) {
                    val start = (playback.currentIndex + 1).coerceAtLeast(0)
                    if (start < playback.queue.size) {
                        playback.queue.subList(start, minOf(start + 2, playback.queue.size))
                            .mapIndexed { offset, nextTrack -> (start + offset) to nextTrack }
                    } else emptyList()
                }
                if ((!isPhoneWidth || drivingMode) && !(showLyricsStage && lyricsExpanded) && upcomingPairs.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White.copy(alpha = if (drivingMode) 0.10f else 0.05f),
                        border = BorderStroke(1.dp, tokens.glassBorder.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .testTag("car_up_next_preview")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "UP NEXT",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tokens.secondaryAccent
                                )
                                Text(
                                    text = "View Queue",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryAccent,
                                    modifier = Modifier
                                        .clickable(onClick = onOpenQueue)
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            upcomingPairs.forEach { (idx, upTrack) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (onPlayQueueIndex != null) onPlayQueueIndex(idx) else onOpenQueue()
                                        }
                                        .padding(horizontal = 4.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textSecondary
                                    )
                                    Text(
                                        text = "${upTrack.title} — ${upTrack.artist.ifBlank { upTrack.folderName }}",
                                        style = if (drivingMode) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.labelMedium,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CompactMiniPlayerBar(
    playback: PlaybackStateSnapshot,
    loadBitmap: (TrackEntity, (Bitmap?) -> Unit) -> Unit,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCockpitTokens.current
    val drivingMode = tokens.drivingModeActive
    val track = playback.currentTrack ?: return
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dragX = remember(track.uri) { Animatable(0f) }
    val duration = playback.durationMs.coerceAtLeast(1L)
    val progress = (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    CockpitGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .height(if (drivingMode) 96.dp else 78.dp)
            .graphicsLayer {
                translationX = dragX.value
            }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    scope.launch {
                        dragX.snapTo((dragX.value + delta).coerceIn(-180f, 180f))
                    }
                },
                onDragStopped = { velocity ->
                    scope.launch {
                        val triggered = abs(dragX.value) > 78f || abs(velocity) > 750f
                        if (triggered) {
                            val swipeLeft = dragX.value < 0f || (abs(dragX.value) <= 12f && velocity < 0f)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (swipeLeft) {
                                onSkipNext()
                            } else {
                                onSkipPrevious?.invoke() ?: onSkipNext()
                            }
                        }
                        dragX.animateTo(0f, ExpressiveMotion.SpatialPlayful)
                    }
                }
            )
            .testTag("compact_mini_player"),
        shape = RoundedCornerShape(22.dp),
        elevated = true,
        accentBorderColor = if (drivingMode) tokens.primaryAccent else tokens.primaryAccent.copy(alpha = 0.50f),
        onClick = onExpand
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 12.dp, end = 12.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TrackArtworkThumb(
                    track = track,
                    loadBitmap = loadBitmap,
                    size = if (drivingMode) 64.dp else 52.dp,
                    isCurrent = playback.isPlaying
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = track.title,
                            style = if (drivingMode) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                            fontWeight = if (drivingMode) FontWeight.Bold else FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (playback.shuffleMode == ShuffleMode.COLE_SHUFFLE) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "ColeShuffle active",
                                tint = tokens.secondaryAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = FilenameMetadataParser.formatTrackSubtitle(track),
                        style = if (drivingMode) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val miniPlayShape = rememberExpressiveMorphShape(
                    from = ExpressiveShapeToken.CIRCLE,
                    to = ExpressiveShapeToken.COOKIE_7,
                    morphedToTarget = playback.isPlaying,
                    label = "miniPlayMorph"
                )
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    shape = miniPlayShape,
                    modifier = Modifier
                        .size(if (drivingMode) 68.dp else 54.dp)
                        .then(
                            if (drivingMode) Modifier.border(2.dp, Color.White, miniPlayShape)
                            else Modifier
                        )
                        .testTag("mini_play_pause_button"),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = Color.Black
                    )
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(if (drivingMode) 36.dp else 24.dp)
                    )
                }
                FilledIconButton(
                    onClick = onSkipNext,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (drivingMode) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                        contentColor = tokens.textPrimary
                    ),
                    modifier = Modifier
                        .size(if (drivingMode) 62.dp else 50.dp)
                        .then(
                            if (drivingMode) Modifier.border(1.8.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            else Modifier
                        )
                        .testTag("mini_next_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        modifier = Modifier.size(if (drivingMode) 32.dp else 24.dp)
                    )
                }
            }
            // Live slim playback progress bar along bottom edge of mini player
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.BottomStart)
                    .background(Color.White.copy(alpha = 0.10f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(tokens.primaryAccent)
                )
            }
        }
    }
}
