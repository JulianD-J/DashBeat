package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ArtistPreferenceScope
import com.example.data.local.BlockTargetType
import com.example.data.local.PlaceholderTagGuard
import com.example.data.local.ProfileArtistPreferenceEntity
import com.example.data.local.TrackEntity
import com.example.playback.AudioFxStatus
import com.example.ui.theme.LocalCockpitTokens
import java.util.Locale

/**
 * [2.5] Clickable Hi-Res Audio Inspector Modal:
 * Displays container/MIME, sample rate, bitrate, ReplayGain loudness tag, crossfade, AudioFX, and path.
 */
@Composable
fun HiResInspectorDialog(
    track: TrackEntity,
    replayGainEnabled: Boolean,
    crossfadeSeconds: Int,
    fxStatus: AudioFxStatus,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    val eqName = fxStatus.eqPresetNames.getOrNull(fxStatus.eqPresetIndex) ?: "Preset #${fxStatus.eqPresetIndex}"
    val rgLabel = track.replayGainDb?.let {
        String.format(Locale.US, "%+.2f dB (%s)", it, if (replayGainEnabled) "Active" else "Bypassed")
    } ?: "No ReplayGain Tag (Nominal 0.0 dB)"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.glassSurfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = tokens.primaryAccent)
                Text("Hi-Res Audio Inspector", color = tokens.textPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("hires_inspector_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                InspectorRow("Codec / MIME", track.mimeType.ifBlank { "audio/*" })
                InspectorRow("Bitrate", if (track.bitrateKbps > 0) "${track.bitrateKbps} kbps" else "Variable / Unreported")
                InspectorRow("Sample Rate", if (track.sampleRateHz > 0) "${track.sampleRateHz} Hz" else "44100 Hz (Default)")
                InspectorRow("Duration", formatTrackDurationLabel(track.durationMs))
                InspectorRow("ReplayGain Loudness", rgLabel)
                InspectorRow("Crossfade / Gapless", if (crossfadeSeconds == 0) "Gapless Seamless (0s)" else "Crossfade ${crossfadeSeconds}s")
                InspectorRow("AudioFX DSP", "$eqName • Bass ${(fxStatus.bassBoostStrength / 10)}%")
                InspectorRow("Acoustic Telemetry", buildString {
                    val bpmVal = track.bpm
                    append(if (bpmVal != null && bpmVal > 0) "$bpmVal BPM" else "BPM Auto")
                    val genreVal = track.genre
                    if (!genreVal.isNullOrBlank()) append(" • $genreVal")
                    val yearVal = track.releaseYear
                    if (yearVal != null && yearVal > 0) append(" • $yearVal")
                })
                InspectorRow("Source & Relative Path", "${track.sourceLabel} • ${track.relativePath.ifBlank { track.uri }}")
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primaryAccent,
                    contentColor = Color.Black
                )
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun InspectorRow(label: String, value: String) {
    val tokens = LocalCockpitTokens.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.05f),
        border = BorderStroke(1.dp, tokens.glassBorder.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = tokens.secondaryAccent)
            Text(text = value, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
        }
    }
}

/**
 * Per-track Taste, Subscribe/Dislike Artist (or Folder fallback), More Like This Radio, and Non-Destructive Ban Sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackTasteAndBanDialog(
    track: TrackEntity,
    isLiked: Boolean,
    isFavorite: Boolean,
    isDisliked: Boolean,
    artistPrefs: List<ProfileArtistPreferenceEntity>,
    onToggleLike: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDislike: () -> Unit,
    onMoreLikeThis: () -> Unit,
    onSubscribeArtist: (String, Int) -> Unit,
    onBoostFolder: (String, Int) -> Unit,
    onBanTarget: (BlockTargetType) -> Unit,
    onAddToPlaylist: () -> Unit,
    onDismiss: () -> Unit,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null
) {
    val tokens = LocalCockpitTokens.current
    val meaningfulArtist = PlaceholderTagGuard.isMeaningfulArtist(track.artist)
    val meaningfulAlbum = PlaceholderTagGuard.isMeaningfulAlbum(track.album)
    val artistKey = PlaceholderTagGuard.normalize(track.artist)
    val folderName = track.folderName.ifBlank { "Root" }
    val folderKey = PlaceholderTagGuard.normalize(folderName)

    val artistSentiment = artistPrefs.find {
        it.scopeType == ArtistPreferenceScope.ARTIST.key && it.normalizedKey == artistKey
    }?.sentiment ?: 0
    val folderSentiment = artistPrefs.find {
        it.scopeType == ArtistPreferenceScope.FOLDER.key && it.normalizedKey == folderKey
    }?.sentiment ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.glassSurfaceElevated,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist.ifBlank { "Unknown" }} • ${track.folderName.ifBlank { track.sourceLabel }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("track_taste_ban_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Quick Taste Signals",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.primaryAccent
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onToggleLike,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sheet_like_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbUpOffAlt,
                            contentDescription = null,
                            tint = if (isLiked) Color(0xFF34D399) else tokens.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isLiked) "Liked" else "Like")
                    }
                    OutlinedButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            tint = if (isFavorite) Color(0xFFF472B6) else tokens.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isFavorite) "Favourited" else "Favourite")
                    }
                    OutlinedButton(
                        onClick = onToggleDislike,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Rounded.ThumbDownOffAlt,
                            contentDescription = null,
                            tint = if (isDisliked) Color(0xFFF87171) else tokens.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isDisliked) "Disliked" else "Dislike")
                    }
                }

                if (onPlayNext != null || onAddToQueue != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onPlayNext != null) {
                            OutlinedButton(
                                onClick = {
                                    onPlayNext()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sheet_play_next_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play Next", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (onAddToQueue != null) {
                            OutlinedButton(
                                onClick = {
                                    onAddToQueue()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sheet_add_queue_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Queue", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onMoreLikeThis()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sheet_more_like_this_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.secondaryAccent,
                        contentColor = Color.Black
                    )
                ) {
                    Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("More Like This Radio", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        onAddToPlaylist()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add to Playlist")
                }

                HorizontalDivider(color = tokens.glassBorder.copy(alpha = 0.4f))

                if (meaningfulArtist) {
                    Text(
                        text = "Artist Preference: ${track.artist}",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.secondaryAccent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSubscribeArtist(track.artist, if (artistSentiment > 0) 0 else 1) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sheet_subscribe_artist_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = if (artistSentiment > 0) tokens.primaryAccent else tokens.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (artistSentiment > 0) "Subscribed" else "Subscribe Artist")
                        }
                        OutlinedButton(
                            onClick = { onSubscribeArtist(track.artist, if (artistSentiment < 0) 0 else -1) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sheet_dislike_artist_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.Rounded.PersonOff,
                                contentDescription = null,
                                tint = if (artistSentiment < 0) Color(0xFFF87171) else tokens.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (artistSentiment < 0) "Artist Muted" else "Dislike Artist")
                        }
                    }
                } else {
                    Text(
                        text = "Folder Preference (Untagged Track): $folderName",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.secondaryAccent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onBoostFolder(folderName, if (folderSentiment > 0) 0 else 1) },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (folderSentiment > 0) "Folder Boosted" else "Boost Folder")
                        }
                        OutlinedButton(
                            onClick = { onBoostFolder(folderName, if (folderSentiment < 0) 0 else -1) },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(if (folderSentiment < 0) "Folder Cooled" else "Cool Down Folder")
                        }
                    }
                }

                HorizontalDivider(color = tokens.glassBorder.copy(alpha = 0.4f))

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Block / Ban Without Deleting File",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFFF87171)
                    )
                    Text(
                        text = "Hidden only from this profile's library & ColeShuffle. Original audio files stay untouched on storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onBanTarget(BlockTargetType.TRACK)
                                onDismiss()
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sheet_ban_track_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Ban Song")
                        }
                        if (meaningfulAlbum) {
                            OutlinedButton(
                                onClick = {
                                    onBanTarget(BlockTargetType.ALBUM)
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("sheet_ban_album_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Ban Album")
                            }
                        }
                        if (meaningfulArtist) {
                            OutlinedButton(
                                onClick = {
                                    onBanTarget(BlockTargetType.ARTIST)
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("sheet_ban_artist_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Ban Artist")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = tokens.primaryAccent)
            }
        }
    )
}
