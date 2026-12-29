package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistWithTracks
import com.example.data.local.ProfileWithPlaylists
import com.example.data.local.SmartAutoPlaylist
import com.example.data.local.TrackEntity
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.FolderCollageArtwork
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalCockpitTokens
import com.example.ui.theme.expressiveGroupedShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistWithTracks>,
    profiles: List<ProfileWithPlaylists>,
    activeProfile: ProfileWithPlaylists?,
    currentTrackUri: String?,
    favoriteIds: Set<Long>,
    onPlayPlaylist: (PlaylistWithTracks, Boolean) -> Unit,
    onPlayTrackInPlaylist: (List<TrackEntity>, Int, String) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onImportFolderOrUsbClick: () -> Unit,
    onResyncFolderPlaylist: (PlaylistEntity) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    onToggleBindToActiveProfile: (Long, Boolean) -> Unit,
    onSetAsStartupDefault: (Long) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    loadBitmap: (TrackEntity, (Bitmap?) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    strictFolderOwnership: Boolean = true,
    smartAutoPlaylists: List<SmartAutoPlaylist> = emptyList(),
    onPlaySmartAutoPlaylist: (SmartAutoPlaylist, Boolean) -> Unit = { _, _ -> },
    onTrackOptions: (TrackEntity) -> Unit = {}
) {
    val tokens = LocalCockpitTokens.current
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showAllCabin by remember(strictFolderOwnership) { mutableStateOf(!strictFolderOwnership) }

    val displayedPlaylists = remember(playlists, activeProfile, showAllCabin) {
        val activeId = activeProfile?.profile?.id
        if (showAllCabin || activeId == null) {
            playlists
        } else {
            val activeBoundIds = activeProfile.boundPlaylists.map { it.id }.toSet()
            val otherBoundIds = profiles
                .filter { it.profile.id != activeId }
                .flatMap { it.boundPlaylists }
                .map { it.id }
                .toSet()
            playlists.filter { pwt ->
                val pid = pwt.playlist.id
                pid in activeBoundIds || pid !in otherBoundIds
            }
        }
    }
    val selectedPlaylist = playlists.find { it.playlist.id == selectedPlaylistId }

    if (selectedPlaylist != null) {
        Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = { selectedPlaylistId = null },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Volver a listas",
                        tint = tokens.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedPlaylist.playlist.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${selectedPlaylist.tracks.size} canciones • ${formatDurationMs(selectedPlaylist.tracks.sumOf { it.durationMs })}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
                Button(
                    onClick = { onPlayPlaylist(selectedPlaylist, false) },
                    modifier = Modifier.height(54.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = Color(0xFF080C14)
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF080C14))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reproducir", color = Color(0xFF080C14), fontWeight = FontWeight.Bold)
                }
            }

            var draggedIdx by remember { mutableStateOf<Int?>(null) }
            var draggedIntensity by remember { mutableFloatStateOf(0f) }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                itemsIndexed(selectedPlaylist.tracks, key = { idx, t -> "${t.id}_$idx" }) { index, track ->
                    TrackRowItem(
                        track = track,
                        isCurrent = track.uri == currentTrackUri,
                        isFavorite = track.id in favoriteIds,
                        onPlay = {
                            onPlayTrackInPlaylist(selectedPlaylist.tracks, index, selectedPlaylist.playlist.name)
                        },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onTrackOptions = { onTrackOptions(track) },
                        loadBitmap = loadBitmap,
                        shape = expressiveGroupedShape(index, selectedPlaylist.tracks.size),
                        rowIndex = index,
                        activeDraggedIndex = draggedIdx,
                        activeDragIntensity = draggedIntensity,
                        onRowDragStateChanged = { i, ratio ->
                            draggedIdx = i
                            draggedIntensity = ratio
                        },
                        modifier = Modifier.animateItem(placementSpec = ExpressiveMotion.PlacementSpring)
                    )
                }
            }
        }
        return
    }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrow = maxWidth < 540.dp
            if (isNarrow) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column {
                        Text(
                            text = "Listas y Mezclas USB",
                            style = MaterialTheme.typography.headlineSmall,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Asigna listas a cada perfil para reproducir al instante",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCreatePlaylistClick,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("create_playlist_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Nueva", color = tokens.textPrimary)
                        }
                        Button(
                            onClick = onImportFolderOrUsbClick,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("playlists_import_usb_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryAccent,
                                contentColor = Color(0xFF080C14)
                            )
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = Color(0xFF080C14), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Importar USB", color = Color(0xFF080C14), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Listas y Mezclas USB",
                            style = MaterialTheme.typography.headlineMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Asigna listas a cada perfil para reproducir al instante",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onCreatePlaylistClick,
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("create_playlist_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = tokens.primaryAccent)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Nueva", color = tokens.textPrimary)
                        }
                        Button(
                            onClick = onImportFolderOrUsbClick,
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("playlists_import_usb_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryAccent,
                                contentColor = Color(0xFF080C14)
                            )
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = Color(0xFF080C14))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Importar USB", color = Color(0xFF080C14), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (activeProfile != null && playlists.isNotEmpty()) {
            val activeAccent = Color(activeProfile.profile.accentColorArgb)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = !showAllCabin,
                    onClick = { showAllCabin = false },
                    label = { Text("${activeProfile.profile.name}'s Mixes (${displayedPlaylists.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = activeAccent,
                        selectedLabelColor = Color(0xFF080C14)
                    ),
                    modifier = Modifier.height(42.dp)
                )
                FilterChip(
                    selected = showAllCabin,
                    onClick = { showAllCabin = true },
                    label = { Text("All Cabin (${playlists.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = tokens.secondaryAccent.copy(alpha = 0.25f),
                        selectedLabelColor = tokens.secondaryAccent
                    ),
                    modifier = Modifier.height(42.dp)
                )
            }
        }

        // [3.3] Smart Auto-Playlists Row
        if (smartAutoPlaylists.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = tokens.secondaryAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Smart Auto-Mixes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("smart_auto_playlists_row")
                ) {
                    items(smartAutoPlaylists, key = { it.kind.name }) { autoPl ->
                        CockpitGlassCard(
                            shape = RoundedCornerShape(20.dp),
                            elevated = true,
                            accentBorderColor = tokens.secondaryAccent.copy(alpha = 0.45f),
                            onClick = { onPlaySmartAutoPlaylist(autoPl, false) },
                            modifier = Modifier
                                .width(220.dp)
                                .testTag("smart_auto_${autoPl.kind.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FolderCollageArtwork(
                                    tracks = autoPl.tracks,
                                    loadBitmap = loadBitmap,
                                    titleFallback = autoPl.kind.title,
                                    size = 52.dp,
                                    accentColor = tokens.secondaryAccent
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = autoPl.kind.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${autoPl.tracks.size} tracks",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.secondaryAccent
                                    )
                                }
                                IconButton(
                                    onClick = { onPlaySmartAutoPlaylist(autoPl, true) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Shuffle ${autoPl.kind.title}",
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (displayedPlaylists.isEmpty()) {
            CockpitGlassCard(shape = RoundedCornerShape(24.dp), elevated = true) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = if (playlists.isEmpty()) "No Playlists Yet" else "No Mixes Bound to ${activeProfile?.profile?.name ?: "This Profile"}",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = if (playlists.isEmpty()) {
                            "Create a custom playlist or import an entire USB drive / local folder (including .m3u files) and bind it to a driver profile."
                        } else {
                            "Import a USB folder for ${activeProfile?.profile?.name} or tap All Cabin to inspect other seats' mixes."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(displayedPlaylists, key = { _, item -> item.playlist.id }) { index, pwt ->
                    val pl = pwt.playlist
                    val activeId = activeProfile?.profile?.id
                    val isBoundToActive = activeProfile?.boundPlaylists?.any { it.id == pl.id } == true
                    val isStartupDefault = activeProfile?.profile?.defaultPlaylistId == pl.id
                    val boundProfiles = profiles.filter { prof ->
                        prof.boundPlaylists.any { it.id == pl.id }
                    }

                    CockpitGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(placementSpec = ExpressiveMotion.PlacementSpring)
                            .testTag("playlist_card_${pl.id}"),
                        shape = expressiveGroupedShape(index, displayedPlaylists.size),
                        accentBorderColor = if (isStartupDefault) tokens.primaryAccent else null,
                        onClick = { selectedPlaylistId = pl.id }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FolderCollageArtwork(
                                    tracks = pwt.tracks,
                                    loadBitmap = loadBitmap,
                                    titleFallback = pl.name,
                                    size = 56.dp
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${pwt.tracks.size} tracks • ${pl.sourceType.replace('_', ' ')}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textSecondary
                                    )
                                }

                                IconButton(
                                    onClick = { onPlayPlaylist(pwt, false) },
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play playlist",
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { onPlayPlaylist(pwt, true) },
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Shuffle playlist",
                                        tint = tokens.secondaryAccent
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (activeId != null) {
                                    FilterChip(
                                        selected = isBoundToActive,
                                        onClick = { onToggleBindToActiveProfile(pl.id, !isBoundToActive) },
                                        label = {
                                            Text(
                                                if (isBoundToActive) "Bound to ${activeProfile?.profile?.name}"
                                                else "Bind to ${activeProfile?.profile?.name}"
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = tokens.secondaryAccent.copy(alpha = 0.25f),
                                            selectedLabelColor = tokens.secondaryAccent
                                        )
                                    )
                                }

                                if (isBoundToActive) {
                                    FilterChip(
                                        selected = isStartupDefault,
                                        onClick = { onSetAsStartupDefault(pl.id) },
                                        label = {
                                            Text(if (isStartupDefault) "Startup Auto-Mix" else "Set Startup Mix")
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.25f),
                                            selectedLabelColor = tokens.primaryAccent
                                        )
                                    )
                                }

                                if (pl.sourceTreeUri != null && (pl.sourceType == PlaylistEntity.SOURCE_FOLDER_IMPORT || pl.sourceType == PlaylistEntity.SOURCE_USB_IMPORT)) {
                                    OutlinedButton(
                                        onClick = { onResyncFolderPlaylist(pl) },
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, tokens.glassBorder)
                                    ) {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Re-sync")
                                    }
                                }

                                boundProfiles.filter { it.profile.id != activeId }.forEach { other ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(other.profile.accentColorArgb).copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = other.profile.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(other.profile.accentColorArgb),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { onDeletePlaylist(pl) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete playlist",
                                        tint = tokens.textSecondary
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
