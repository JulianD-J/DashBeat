package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackEntity
import com.example.ui.theme.LocalCockpitTokens
import kotlin.math.abs

/**
 * [4.4] 4-Tile Auto-Generated Folder & Playlist Collage:
 * Samples up to 4 distinct tracks, loads cover art asynchronously, and composes a crisp 2x2 mosaic
 * with vibrant deterministic monogram fallback tiles when embedded art is absent.
 */
@Composable
fun FolderCollageArtwork(
    tracks: List<TrackEntity>,
    loadBitmap: (TrackEntity, (Bitmap?) -> Unit) -> Unit,
    titleFallback: String,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    cornerRadius: Dp = 14.dp,
    accentColor: Color? = null
) {
    val tokens = LocalCockpitTokens.current
    val samples = remember(tracks) {
        tracks
            .distinctBy { it.album.ifBlank { it.folderName.ifBlank { it.relativePath.ifBlank { it.uri } } } }
            .take(4)
    }
    val sampleKeys = remember(samples) { samples.map { it.id } }
    val loadedBitmaps = remember(sampleKeys) { mutableStateMapOf<Long, Bitmap?>() }

    LaunchedEffect(sampleKeys) {
        samples.forEach { track ->
            if (!loadedBitmaps.containsKey(track.id)) {
                loadBitmap(track) { bmp ->
                    loadedBitmaps[track.id] = bmp
                }
            }
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    val baseAccent = accentColor ?: tokens.primaryAccent

    Surface(
        shape = shape,
        color = baseAccent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, baseAccent.copy(alpha = 0.40f)),
        modifier = modifier.size(size)
    ) {
        if (samples.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                baseAccent.copy(alpha = 0.28f),
                                tokens.secondaryAccent.copy(alpha = 0.18f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = titleFallback,
                    tint = baseAccent,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
        } else if (samples.size == 1 && loadedBitmaps[samples[0].id] != null) {
            val singleBmp = loadedBitmaps[samples[0].id]!!
            Image(
                bitmap = singleBmp.asImageBitmap(),
                contentDescription = titleFallback,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
            )
        } else {
            val tiles = List(4) { idx -> samples[idx % samples.size] }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape),
                verticalArrangement = Arrangement.spacedBy(1.5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    CollageTile(
                        track = tiles[0],
                        bitmap = loadedBitmaps[tiles[0].id],
                        tileIndex = 0,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    CollageTile(
                        track = tiles[1],
                        bitmap = loadedBitmaps[tiles[1].id],
                        tileIndex = 1,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    CollageTile(
                        track = tiles[2],
                        bitmap = loadedBitmaps[tiles[2].id],
                        tileIndex = 2,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    CollageTile(
                        track = tiles[3],
                        bitmap = loadedBitmaps[tiles[3].id],
                        tileIndex = 3,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun CollageTile(
    track: TrackEntity,
    bitmap: Bitmap?,
    tileIndex: Int,
    modifier: Modifier = Modifier
) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        val palette = listOf(
            Color(0xFF0EA5E9),
            Color(0xFFF97316),
            Color(0xFF10B981),
            Color(0xFFA855F7),
            Color(0xFFF43F5E),
            Color(0xFFEAB308)
        )
        val hash = abs((track.title + track.folderName + tileIndex).hashCode())
        val tileColor = palette[hash % palette.size]
        val initial = track.title.trim().firstOrNull()?.uppercaseChar()
        Box(
            modifier = modifier.background(
                Brush.linearGradient(
                    listOf(tileColor.copy(alpha = 0.45f), tileColor.copy(alpha = 0.22f))
                )
            ),
            contentAlignment = Alignment.Center
        ) {
            if (initial != null && initial.isLetterOrDigit()) {
                Text(
                    text = initial.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White.copy(alpha = 0.92f)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
