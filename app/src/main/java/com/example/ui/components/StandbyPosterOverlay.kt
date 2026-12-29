package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.FilenameMetadataParser
import com.example.media.TrackLyrics
import com.example.playback.PlaybackStateSnapshot
import com.example.playback.VisualizerFrame
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalCockpitTokens
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * [4.5] Standby "Desk & Dash Poster" Mode:
 * Full-screen OLED dark-glass clock, breathing album artwork, track title/artist,
 * active synced lyric line, and oversized glanceable transport controls.
 */
@Composable
fun StandbyPosterOverlay(
    playback: PlaybackStateSnapshot,
    artworkBitmap: Bitmap?,
    currentLyrics: TrackLyrics?,
    lyricOffsetMs: Long,
    visualizerFrame: VisualizerFrame,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)

    val tokens = LocalCockpitTokens.current
    val track = playback.currentTrack
    var clockText by remember { mutableStateOf(formatNowClock()) }

    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatNowClock()
            delay(15_000L)
        }
    }

    val breatheTransition = rememberInfiniteTransition(label = "standbyPosterBreathe")
    val idleBreathe by breatheTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idleScale"
    )
    val bassScale by animateFloatAsState(
        targetValue = if (playback.isPlaying) {
            (idleBreathe + visualizerFrame.bassEnergy * 0.06f).coerceIn(0.96f, 1.10f)
        } else {
            idleBreathe
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 280f),
        label = "posterBassScale"
    )

    val effectivePosMs = (playback.positionMs + lyricOffsetMs).coerceAtLeast(0L)
    val activeLyricLine = remember(currentLyrics, effectivePosMs, playback.durationMs) {
        val lyrics = currentLyrics ?: return@remember null
        if (lyrics.lines.isEmpty()) return@remember null
        if (lyrics.isSynced) {
            val idx = lyrics.lines.indexOfLast { line ->
                val ts = line.timestampMs
                ts != null && ts <= effectivePosMs + 180L
            }.coerceAtLeast(0)
            lyrics.lines.getOrNull(idx)?.text
        } else if (playback.durationMs > 0L) {
            val progress = (effectivePosMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 0.999f)
            val idx = (progress * lyrics.lines.size).toInt().coerceIn(0, lyrics.lines.lastIndex)
            lyrics.lines.getOrNull(idx)?.text
        } else {
            lyrics.lines.firstOrNull()?.text
        }
    }

    val backdropInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF030509))
            .clickable(
                interactionSource = backdropInteraction,
                indication = null,
                onClick = onDismiss
            )
            .testTag("standby_poster_overlay")
    ) {
        // Soft breathing bass radial aura
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            tokens.primaryAccent.copy(
                                alpha = if (playback.isPlaying) (0.20f + visualizerFrame.bassEnergy * 0.22f).coerceIn(0.18f, 0.44f)
                                else 0.12f
                            ),
                            tokens.secondaryAccent.copy(alpha = 0.10f),
                            Color.Transparent
                        )
                    )
                )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            val isLandscapeOrWide = maxWidth > maxHeight
            val artEdge = if (isLandscapeOrWide) {
                (maxHeight * 0.46f).coerceIn(130.dp, 240.dp)
            } else {
                (maxWidth * 0.56f).coerceIn(160.dp, 260.dp)
            }

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = clockText,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = if (isLandscapeOrWide) 36.sp else 44.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.5.sp
                        ),
                        color = Color.White
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .size(52.dp)
                            .clickable(onClick = onDismiss)
                            .testTag("standby_poster_close_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Exit Poster Mode",
                                tint = Color.White
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(32.dp),
                        color = tokens.primaryAccent.copy(alpha = 0.18f),
                        border = BorderStroke(
                            width = 2.dp,
                            color = tokens.primaryAccent.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .size(artEdge)
                            .scale(bassScale)
                    ) {
                        if (artworkBitmap != null) {
                            Image(
                                bitmap = artworkBitmap.asImageBitmap(),
                                contentDescription = track?.title ?: "Standby Artwork",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(32.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                tokens.primaryAccent.copy(alpha = 0.28f),
                                                tokens.secondaryAccent.copy(alpha = 0.22f)
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Album,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(artEdge * 0.45f)
                                )
                            }
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = track?.title ?: "Standby Cockpit",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (track != null) FilenameMetadataParser.formatTrackSubtitle(track) else "Tap to return",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.secondaryAccent,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!activeLyricLine.isNullOrBlank()) {
                        AnimatedContent(
                            targetState = activeLyricLine,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "posterLyricLine"
                        ) { line ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledIconButton(
                            onClick = onTogglePlayPause,
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = tokens.primaryAccent,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .size(68.dp)
                                .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                                .testTag("standby_poster_play_pause")
                        ) {
                            Icon(
                                imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        FilledIconButton(
                            onClick = onSkipNext,
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color.White.copy(alpha = 0.14f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .size(62.dp)
                                .testTag("standby_poster_next")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next Track",
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Text(
                        text = "Tap backdrop or Back to return",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        }
    }
}

private fun formatNowClock(): String {
    return runCatching {
        LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrDefault("--:--")
}
