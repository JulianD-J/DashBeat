package com.example.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.GlassBlurMode
import com.example.data.local.TrackEntity
import com.example.data.local.VisualizerStyle
import com.example.media.DeviceCapabilities
import com.example.playback.VisualizerFrame
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapeCatalog
import com.example.ui.theme.ExpressiveShapeToken
import com.example.ui.theme.LocalCockpitTokens
import com.example.ui.theme.rememberExpressivePressScale
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AmbientAdaptiveBackdrop(
    blurMode: GlassBlurMode,
    isPlaying: Boolean,
    bassEnergy: Float = 0f,
    modifier: Modifier = Modifier,
    carFastMode: Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalCockpitTokens.current
    var firstFrameComplete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { firstFrameComplete = true }

    val animateOrbs = firstFrameComplete &&
        !carFastMode &&
        !tokens.drivingModeActive &&
        isPlaying &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    val drift = if (animateOrbs) {
        val pulseTransition = rememberInfiniteTransition(label = "ambientPulse")
        pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "drift"
        ).value
    } else {
        0.5f
    }
    val animatedBass by animateFloatAsState(
        targetValue = if (animateOrbs) bassEnergy.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "backdropBass"
    )

    val useGpuBlur = firstFrameComplete && when (blurMode) {
        GlassBlurMode.CRISP_TINTED -> false
        GlassBlurMode.HARDWARE_BLUR -> DeviceCapabilities.supportsHardwareBlur
        GlassBlurMode.AUTO -> DeviceCapabilities.supportsHardwareBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.deepBackdrop)
    ) {
        if (!tokens.drivingModeActive && firstFrameComplete) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (useGpuBlur) Modifier.blur(64.dp) else Modifier)
                ) {
                    val w = size.width
                    val h = size.height
                    val orb1Center = Offset(w * (0.22f + 0.08f * drift), h * (0.28f - 0.05f * drift))
                    val orb2Center = Offset(w * (0.78f - 0.08f * drift), h * (0.72f + 0.06f * drift))
                    val bassScale = 1f + animatedBass * 0.16f

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                tokens.glowAmbient.copy(
                                    alpha = (tokens.glowAmbient.alpha + animatedBass * 0.20f).coerceAtMost(0.75f)
                                ),
                                Color.Transparent
                            ),
                            center = orb1Center,
                            radius = maxOf(w, h) * 0.56f * bassScale
                        ),
                        center = orb1Center,
                        radius = maxOf(w, h) * 0.56f * bassScale
                    )

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                tokens.secondaryAccent.copy(
                                    alpha = if (tokens.nightDimmerActive) 0.14f else (0.26f + animatedBass * 0.14f)
                                ),
                                Color.Transparent
                            ),
                            center = orb2Center,
                            radius = maxOf(w, h) * 0.52f * bassScale
                        ),
                        center = orb2Center,
                        radius = maxOf(w, h) * 0.52f * bassScale
                    )
                }
            } else {
                // Lightweight static gradient for Android 10 / Mali GPUs (fast frame 1, zero continuous overdraw)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    tokens.glowAmbient.copy(alpha = if (tokens.nightDimmerActive) 0.10f else 0.20f),
                                    tokens.deepBackdrop,
                                    tokens.secondaryAccent.copy(alpha = if (tokens.nightDimmerActive) 0.08f else 0.14f)
                                )
                            )
                        )
                )
            }
        }
        content()
    }
}

@Composable
fun CockpitGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    elevated: Boolean = false,
    accentBorderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalCockpitTokens.current
    val baseFill = if (elevated) tokens.glassSurfaceElevated else tokens.glassSurface
    val borderColor = accentBorderColor ?: tokens.glassBorder
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale by rememberExpressivePressScale(
        interactionSource = interactionSource,
        pressedScale = if (onClick != null) 0.935f else 1f
    )

    val borderBrush = if (tokens.drivingModeActive) {
        val solidBorder = accentBorderColor?.copy(alpha = 0.96f) ?: tokens.glassBorder
        Brush.verticalGradient(colors = listOf(solidBorder, solidBorder))
    } else {
        Brush.verticalGradient(
            colors = listOf(
                if (elevated) borderColor.copy(alpha = 0.92f) else borderColor.copy(alpha = 0.72f),
                borderColor.copy(alpha = 0.28f)
            )
        )
    }

    val borderStrokeWidth = when {
        tokens.drivingModeActive && elevated -> 2.2.dp
        tokens.drivingModeActive -> 1.8.dp
        elevated -> 1.35.dp
        else -> 1.dp
    }

    val cardModifier = modifier
        .scale(pressScale)
        .clip(shape)
        .background(
            brush = Brush.linearGradient(
                colors = listOf(
                    baseFill.copy(alpha = if (tokens.drivingModeActive) 0.98f else (baseFill.alpha + 0.14f).coerceAtMost(0.96f)),
                    if (tokens.drivingModeActive) baseFill.copy(alpha = 0.98f) else baseFill
                )
            )
        )
        .border(BorderStroke(borderStrokeWidth, borderBrush), shape)
        .then(
            if (onClick != null) {
                Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick
                    )
            } else {
                Modifier
            }
        )

    Box(modifier = cardModifier, content = content)
}

/**
 * Lightweight 2D Canvas Audio Visualizer rendered behind the album art (zero heavy 3D libs).
 * Hooks directly into android.media.audiofx.Visualizer FFT + Waveform streams when active,
 * and shows a subtle harmonic glow when paused or waiting for permission.
 */
@Composable
fun RealTimeAudioVisualizerHalo(
    frame: VisualizerFrame,
    style: VisualizerStyle,
    isPlaying: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCockpitTokens.current
    val animBass by animateFloatAsState(
        targetValue = if (enabled && isPlaying) frame.bassEnergy else 0.05f,
        animationSpec = tween(durationMillis = 70),
        label = "vizBass"
    )
    val idleTransition = rememberInfiniteTransition(label = "vizIdlePhase")
    val phase by idleTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing)),
        label = "phase"
    )

    val morphPair = remember {
        Morph(
            ExpressiveShapeCatalog.polygonFor(ExpressiveShapeToken.FLOWER),
            ExpressiveShapeCatalog.polygonFor(ExpressiveShapeToken.SOFT_BURST)
        )
    }
    val expressiveMorphProgress by idleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = if (isPlaying) 2400 else 5000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "expressiveHaloMorph"
    )
    val shapeMatrix = remember { androidx.compose.ui.graphics.Matrix() }

    Canvas(modifier = modifier) {
        if (!enabled) return@Canvas
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val minDim = size.minDimension

        // 0. Material Expressive morphing backdrop flower <-> soft-burst silhouette
        val morphRadius = minDim * (0.43f + animBass * 0.08f)
        shapeMatrix.reset()
        shapeMatrix.translate(cx, cy)
        shapeMatrix.scale(morphRadius, morphRadius)
        shapeMatrix.rotateZ(phase * 180f / PI.toFloat() * 0.35f)
        val expressivePath = morphPair.toPath(expressiveMorphProgress).asComposePath()
        expressivePath.transform(shapeMatrix)
        drawPath(
            path = expressivePath,
            brush = Brush.sweepGradient(
                colors = listOf(
                    tokens.primaryAccent.copy(alpha = 0.22f + animBass * 0.16f),
                    tokens.secondaryAccent.copy(alpha = 0.22f + animBass * 0.14f),
                    Color(0xFFF472B6).copy(alpha = 0.18f + animBass * 0.14f),
                    Color(0xFFFFB84D).copy(alpha = 0.16f),
                    tokens.primaryAccent.copy(alpha = 0.22f + animBass * 0.16f)
                ),
                center = Offset(cx, cy)
            ),
            style = Stroke(width = 2.5.dp.toPx() + animBass * 2.dp.toPx())
        )

        // 1. Bass-reactive radial aura behind the artwork
        val glowRadius = minDim * (0.44f + animBass * 0.24f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    tokens.primaryAccent.copy(alpha = (0.20f + animBass * 0.42f).coerceIn(0.08f, 0.68f)),
                    tokens.secondaryAccent.copy(alpha = (0.10f + frame.midEnergy * 0.24f).coerceIn(0.04f, 0.42f)),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = glowRadius
            ),
            center = Offset(cx, cy),
            radius = glowRadius
        )

        val useRealData = frame.isHardwareActive && isPlaying

        when (style) {
            VisualizerStyle.MINIMAL_PULSE -> {
                val ringRadius = minDim * (0.37f + animBass * 0.09f)
                drawCircle(
                    color = tokens.primaryAccent.copy(alpha = 0.45f + animBass * 0.4f),
                    radius = ringRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.dp.toPx() + animBass * 4.dp.toPx())
                )
            }

            VisualizerStyle.ORBITAL_GLOW -> {
                val bands = frame.fftBands
                val count = bands.size
                val innerR = minDim * 0.35f
                for (i in 0 until count) {
                    val angle = (i.toFloat() / count) * (2f * PI.toFloat()) - (PI.toFloat() / 2f)
                    val amp = if (useRealData) {
                        bands[i].coerceIn(0.06f, 1f)
                    } else if (isPlaying) {
                        (0.18f + 0.14f * sin(phase + i * 0.55f)).coerceIn(0.05f, 0.5f)
                    } else {
                        0.06f
                    }
                    val len = minDim * (0.04f + amp * 0.15f)
                    val start = Offset(cx + cos(angle) * innerR, cy + sin(angle) * innerR)
                    val end = Offset(cx + cos(angle) * (innerR + len), cy + sin(angle) * (innerR + len))
                    val barColor = if (i % 2 == 0) tokens.primaryAccent else tokens.secondaryAccent
                    drawLine(
                        color = barColor.copy(alpha = 0.55f + amp * 0.45f),
                        start = start,
                        end = end,
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            VisualizerStyle.OSCILLOSCOPE_WAVE -> {
                val samples = frame.waveform
                val path = Path()
                val stepX = size.width / (samples.size - 1).coerceAtLeast(1)
                val midY = size.height * 0.84f
                val maxAmp = size.height * 0.14f
                for (i in samples.indices) {
                    val v = if (useRealData) {
                        samples[i]
                    } else if (isPlaying) {
                        0.28f * sin(phase * 2f + i * 0.35f) * cos(phase + i * 0.12f)
                    } else {
                        0f
                    }
                    val x = i * stepX
                    val y = midY + v * maxAmp
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(tokens.secondaryAccent, tokens.primaryAccent, tokens.secondaryAccent)
                    ),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            VisualizerStyle.DUAL_SPECTRUM -> {
                val bands = frame.fftBands
                val count = bands.size
                val barW = (size.width * 0.86f) / count
                val startX = size.width * 0.07f
                val baseY = size.height * 0.90f
                val maxH = size.height * 0.24f
                for (i in 0 until count) {
                    val amp = if (useRealData) {
                        bands[i].coerceIn(0.08f, 1f)
                    } else if (isPlaying) {
                        (0.22f + 0.16f * abs(sin(phase + i * 0.4f))).coerceIn(0.08f, 0.55f)
                    } else {
                        0.08f
                    }
                    val bh = maxH * amp
                    val x = startX + i * barW
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(tokens.primaryAccent, tokens.secondaryAccent.copy(alpha = 0.65f))
                        ),
                        topLeft = Offset(x + 2.dp.toPx(), baseY - bh),
                        size = Size((barW - 4.dp.toPx()).coerceAtLeast(3.dp.toPx()), bh),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
fun SpinningVinylArtwork(
    bitmap: Bitmap?,
    trackTitle: String,
    trackArtist: String,
    isPlaying: Boolean,
    artSize: Dp,
    visualizerFrame: VisualizerFrame = VisualizerFrame(),
    visualizerStyle: VisualizerStyle = VisualizerStyle.ORBITAL_GLOW,
    visualizerEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCockpitTokens.current
    val rotation = remember { Animatable(0f) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (isActive) {
                val target = rotation.value + 360f
                rotation.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 8000, easing = LinearEasing)
                )
            }
        }
    }

    val vinylSize = artSize * 0.90f
    val containerW = artSize + vinylSize * 0.38f
    val expressiveArtScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.03f else 0.98f,
        animationSpec = ExpressiveMotion.SpatialPlayful,
        label = "expressiveVinylScale"
    )

    Box(
        modifier = modifier
            .size(width = containerW + 34.dp, height = artSize + 30.dp)
            .scale(expressiveArtScale),
        contentAlignment = Alignment.Center
    ) {
        // Real-Time Visualizer Bass Glow / Halo directly behind vinyl + cover art
        RealTimeAudioVisualizerHalo(
            frame = visualizerFrame,
            style = visualizerStyle,
            isPlaying = isPlaying,
            enabled = visualizerEnabled,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier.size(width = containerW, height = artSize),
            contentAlignment = Alignment.CenterStart
        ) {
            // Spinning Vinyl Disc peeking out to the right
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(vinylSize)
                    .rotate(rotation.value)
                    .clip(CircleShape)
                    .background(Color(0xFF0B0E14))
                    .border(2.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f
                    listOf(0.84f, 0.72f, 0.60f, 0.48f).forEach { ratio ->
                        drawCircle(
                            color = Color.White.copy(alpha = 0.09f),
                            radius = r * ratio,
                            style = Stroke(width = 1.5f)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(vinylSize * 0.34f)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(tokens.primaryAccent, tokens.secondaryAccent)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF090D16))
                    )
                }
            }

            // Foreground Album Art Card (with procedural sleeve for artless USB tracks!)
            val sleevePalette = remember(trackTitle, trackArtist) {
                proceduralCoverColors("$trackTitle|$trackArtist")
            }
            val glowAlpha = if (isPlaying) {
                (0.28f + visualizerFrame.bassEnergy * 0.36f).coerceIn(0.24f, 0.72f)
            } else 0.16f

            Surface(
                modifier = Modifier
                    .size(artSize)
                    .drawBehind {
                        drawCircle(
                            color = tokens.primaryAccent.copy(alpha = glowAlpha),
                            radius = size.minDimension * 0.58f
                        )
                    },
                shape = RoundedCornerShape(24.dp),
                color = tokens.glassSurfaceElevated,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.24f)),
                shadowElevation = 14.dp
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Album artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Rich procedural vinyl sleeve for songs without embedded album art
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        sleevePalette.first.copy(alpha = 0.75f),
                                        tokens.deepBackdrop,
                                        sleevePalette.second.copy(alpha = 0.65f)
                                    )
                                )
                            )
                            .padding(14.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                color = sleevePalette.first.copy(alpha = 0.22f),
                                radius = size.minDimension * 0.38f,
                                center = Offset(size.width * 0.78f, size.height * 0.24f),
                                style = Stroke(width = 10.dp.toPx())
                            )
                            drawCircle(
                                color = sleevePalette.second.copy(alpha = 0.18f),
                                radius = size.minDimension * 0.24f,
                                center = Offset(size.width * 0.22f, size.height * 0.78f)
                            )
                        }
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Album,
                                    contentDescription = "Vinyl sleeve",
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(22.dp)
                                )
                                if (isPlaying) {
                                    AnimatedEqualizerBars(
                                        isPlaying = true,
                                        barColor = Color.White,
                                        modifier = Modifier.size(width = 18.dp, height = 14.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = trackTitle.ifBlank { "DashBeat Audio" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val cleanArtist = trackArtist.takeUnless {
                                    com.example.media.FilenameMetadataParser.isPlaceholderTag(it)
                                }.orEmpty()
                                if (cleanArtist.isNotBlank()) {
                                    Text(
                                        text = cleanArtist,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.76f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

private fun proceduralCoverColors(seedKey: String): Pair<Color, Color> {
    val swatches = listOf(
        Color(0xFFFF6B4A) to Color(0xFF3B0764),
        Color(0xFF38BDF8) to Color(0xFF0F172A),
        Color(0xFF4CE0B3) to Color(0xFF064E3B),
        Color(0xFFF472B6) to Color(0xFF311042),
        Color(0xFFFFB84D) to Color(0xFF451A03),
        Color(0xFFA78BFA) to Color(0xFF1E1B4B)
    )
    val idx = abs(seedKey.hashCode()) % swatches.size
    return swatches[idx]
}

@Composable
fun TrackArtworkThumb(
    track: TrackEntity,
    loadBitmap: (TrackEntity, (Bitmap?) -> Unit) -> Unit,
    size: Dp = 56.dp,
    isCurrent: Boolean = false
) {
    val tokens = LocalCockpitTokens.current
    var bitmap by remember(track.uri) { mutableStateOf<Bitmap?>(null) }
    val sleeve = remember(track.title, track.artist) {
        proceduralCoverColors("${track.title}|${track.artist}")
    }

    LaunchedEffect(track.uri) {
        loadBitmap(track) { loaded ->
            bitmap = loaded
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        sleeve.first.copy(alpha = 0.45f),
                        sleeve.second.copy(alpha = 0.85f)
                    )
                )
            )
            .border(
                width = if (isCurrent || tokens.drivingModeActive) 2.dp else 1.dp,
                color = if (isCurrent) tokens.primaryAccent else tokens.glassBorder,
                shape = RoundedCornerShape(14.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "${track.album} cover",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(size * 0.48f)
            )
        }

        if (isCurrent) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.40f)),
                contentAlignment = Alignment.Center
            ) {
                AnimatedEqualizerBars(
                    isPlaying = true,
                    barColor = tokens.primaryAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "eqBars")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = if (isPlaying) 1f else 0.35f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "b1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = if (isPlaying) 0.25f else 0.55f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "b2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.40f,
        targetValue = if (isPlaying) 0.95f else 0.30f,
        animationSpec = infiniteRepeatable(tween(380), RepeatMode.Reverse),
        label = "b3"
    )
    val bar4 by transition.animateFloat(
        initialValue = 0.70f,
        targetValue = if (isPlaying) 0.30f else 0.45f,
        animationSpec = infiniteRepeatable(tween(470), RepeatMode.Reverse),
        label = "b4"
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(bar1, bar2, bar3, bar4).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .fillMaxHeight(fraction)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
    }
}

fun profileIconForKey(key: String): ImageVector {
    return when (key) {
        "steering" -> Icons.Rounded.DirectionsCar
        "headphones" -> Icons.Rounded.Headphones
        "bolt" -> Icons.Rounded.Bolt
        "coffee" -> Icons.Rounded.LocalCafe
        "rocket" -> Icons.Rounded.RocketLaunch
        else -> Icons.Rounded.AutoAwesome
    }
}

val profileIconChoices = listOf(
    "steering" to "Driver",
    "headphones" to "Audio",
    "bolt" to "Sport",
    "coffee" to "Cruise",
    "rocket" to "Turbo",
    "spark" to "Vibe"
)

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

fun formatTrackDurationLabel(ms: Long): String {
    return if (ms <= 0L) "--:--" else formatDurationMs(ms)
}

fun formatAudioBadge(track: TrackEntity): String {
    val ext = when {
        track.mimeType.contains("flac", ignoreCase = true) -> "FLAC"
        track.mimeType.contains("wav", ignoreCase = true) -> "WAV"
        track.mimeType.contains("ogg", ignoreCase = true) || track.mimeType.contains("opus", ignoreCase = true) -> "OGG"
        track.mimeType.contains("mp4", ignoreCase = true) || track.mimeType.contains("aac", ignoreCase = true) -> "AAC"
        else -> "MP3"
    }
    val parts = mutableListOf(ext)
    if (track.sampleRateHz > 0) {
        val khz = track.sampleRateHz / 1000.0
        parts.add(String.format(Locale.US, "%.1fkHz", khz))
    }
    if (track.bitrateKbps > 0) {
        parts.add("${track.bitrateKbps} kbps")
    }
    return parts.joinToString(" • ")
}
