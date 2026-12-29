package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.TrackLyrics
import com.example.playback.VisualizerFrame
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalCockpitTokens
import kotlin.math.abs

/**
 * Kinetic, Material Expressive embedded lyrics stage designed for car head units:
 * - Bass-reactive ambient radial aura behind active vocals
 * - Soft vertical top/bottom edge fade mask
 * - Synced LRC/SYLT auto-centering + tap-to-seek
 * - Smooth proportional auto-scroll for unsynced embedded ID3/Vorbis/MP4 lyrics
 */
@Composable
fun LyricStageView(
    lyrics: TrackLyrics,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    visualizerFrame: VisualizerFrame,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    lyricOffsetMs: Long = 0L,
    onAdjustOffset: (Long) -> Unit = {},
    onResetOffset: () -> Unit = {},
    isExpanded: Boolean = false,
    onToggleExpand: (() -> Unit)? = null
) {
    val tokens = LocalCockpitTokens.current
    val drivingMode = tokens.drivingModeActive
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val effectivePosMs = (positionMs + lyricOffsetMs).coerceAtLeast(0L)

    val activeLineIndex = remember(lyrics, effectivePosMs, durationMs) {
        if (lyrics.lines.isEmpty()) {
            0
        } else if (lyrics.isSynced) {
            val idx = lyrics.lines.indexOfLast { line ->
                val ts = line.timestampMs
                ts != null && ts <= effectivePosMs + 180L
            }
            idx.coerceAtLeast(0)
        } else if (durationMs > 0L) {
            val progress = (effectivePosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 0.999f)
            (progress * lyrics.lines.size).toInt().coerceIn(0, lyrics.lines.lastIndex)
        } else {
            0
        }
    }

    LaunchedEffect(activeLineIndex, lyrics.lines.size) {
        if (lyrics.lines.isNotEmpty() && activeLineIndex in lyrics.lines.indices) {
            val viewportHeight = listState.layoutInfo.viewportSize.height
            val centerOffset = if (viewportHeight > 0) -(viewportHeight / 3) else -90
            runCatching {
                listState.animateScrollToItem(
                    index = activeLineIndex,
                    scrollOffset = centerOffset
                )
            }
        }
    }

    val bassBoost by animateFloatAsState(
        targetValue = if (isPlaying) (0.20f + visualizerFrame.bassEnergy * 0.55f).coerceIn(0.20f, 0.78f) else 0.14f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 320f),
        label = "lyricBassAura"
    )

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = if (drivingMode) Color(0xFF060911) else tokens.glassSurfaceElevated.copy(alpha = 0.76f),
        border = BorderStroke(
            width = if (drivingMode) 2.dp else 1.2.dp,
            color = if (drivingMode) tokens.primaryAccent else tokens.primaryAccent.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lyric_stage_view")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Bass-reactive aurora halo in the background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                tokens.primaryAccent.copy(alpha = bassBoost * 0.34f),
                                tokens.secondaryAccent.copy(alpha = bassBoost * 0.18f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Column(modifier = Modifier.fillMaxSize()) {
                // Sleek header badge + format + optional Focus Expand toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (lyrics.isSynced) "SYNCED LYRICS" else "LYRICS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryAccent
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = tokens.secondaryAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = lyrics.sourceFormat,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondaryAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (onToggleExpand != null) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleExpand()
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("lyric_expand_button")
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                                contentDescription = if (isExpanded) "Compact lyrics" else "Expand lyrics",
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // [2.1] Compact Timing Chooser inside Lyric Mode (-0.5s, Reset 0.0s, +0.5s)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                        .testTag("lyric_timing_chooser"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (lyrics.isSynced) "Tap line to seek • Sync" else "Timing Sync",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, tokens.glassBorder),
                            modifier = Modifier
                                .height(28.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAdjustOffset(-500L)
                                }
                                .testTag("lyric_offset_minus")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 9.dp)
                            ) {
                                Text(
                                    text = "-0.5s",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary
                                )
                            }
                        }
                        val formattedOffset = java.lang.String.format(
                            java.util.Locale.US,
                            "%+.1fs",
                            lyricOffsetMs / 1000.0
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (lyricOffsetMs != 0L) tokens.primaryAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.07f),
                            border = BorderStroke(
                                1.dp,
                                if (lyricOffsetMs != 0L) tokens.primaryAccent else tokens.glassBorder
                            ),
                            modifier = Modifier
                                .height(28.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onResetOffset()
                                }
                                .testTag("lyric_offset_reset")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 9.dp)
                            ) {
                                Text(
                                    text = if (lyricOffsetMs == 0L) "0.0s" else formattedOffset,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lyricOffsetMs != 0L) tokens.primaryAccent else tokens.textSecondary
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, tokens.glassBorder),
                            modifier = Modifier
                                .height(28.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAdjustOffset(500L)
                                }
                                .testTag("lyric_offset_plus")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 9.dp)
                            ) {
                                Text(
                                    text = "+0.5s",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary
                                )
                            }
                        }
                    }
                }

                // Scrolling lyric lines with gentle edge fade and spacious phone line-height
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(if (drivingMode) 14.dp else 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.07f to Color.Black,
                                    0.91f to Color.Black,
                                    1.0f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                ) {
                    itemsIndexed(lyrics.lines) { index, line ->
                        val isActive = index == activeLineIndex
                        val distance = abs(index - activeLineIndex)
                        val lineAlpha by animateFloatAsState(
                            targetValue = when {
                                isActive -> 1f
                                distance == 1 -> if (drivingMode) 0.78f else 0.68f
                                distance == 2 -> 0.48f
                                else -> 0.32f
                            },
                            animationSpec = ExpressiveMotion.SpatialGentle,
                            label = "lyricAlpha_$index"
                        )
                        val lineScale by animateFloatAsState(
                            targetValue = if (isActive) 1.02f else 0.98f,
                            animationSpec = ExpressiveMotion.SpatialPlayful,
                            label = "lyricScale_$index"
                        )
                        val barWidth by animateDpAsState(
                            targetValue = if (isActive) 4.dp else 0.dp,
                            animationSpec = ExpressiveMotion.ShapeDpSpring,
                            label = "lyricBar_$index"
                        )
                        val cardColor by animateColorAsState(
                            targetValue = if (isActive) {
                                tokens.primaryAccent.copy(alpha = if (drivingMode) 0.22f else 0.14f)
                            } else {
                                Color.Transparent
                            },
                            animationSpec = ExpressiveMotion.EffectsColorSpring,
                            label = "lyricCardBg_$index"
                        )

                        val canSeek = lyrics.isSynced && line.timestampMs != null

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .scale(lineScale)
                                .alpha(lineAlpha)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardColor)
                                .then(
                                    if (canSeek) {
                                        Modifier.clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            line.timestampMs?.let { ts ->
                                                onSeekTo((ts - lyricOffsetMs).coerceAtLeast(0L))
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = if (isActive) 10.dp else 5.dp)
                        ) {
                            if (barWidth > 0.5.dp) {
                                Box(
                                    modifier = Modifier
                                        .width(barWidth)
                                        .height(if (drivingMode) 28.dp else 22.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(tokens.primaryAccent, tokens.secondaryAccent)
                                            )
                                        )
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Text(
                                text = line.text,
                                style = if (isActive) {
                                    MaterialTheme.typography.titleLarge.copy(
                                        fontSize = if (drivingMode) 21.sp else 18.sp,
                                        lineHeight = if (drivingMode) 27.sp else 24.sp,
                                        brush = if (!drivingMode) {
                                            Brush.horizontalGradient(
                                                listOf(Color.White, tokens.primaryAccent, tokens.secondaryAccent)
                                            )
                                        } else {
                                            null
                                        }
                                    )
                                } else {
                                    MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = if (drivingMode) 17.sp else 14.5.sp,
                                        lineHeight = if (drivingMode) 22.sp else 20.sp
                                    )
                                },
                                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isActive) Color.White else tokens.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
