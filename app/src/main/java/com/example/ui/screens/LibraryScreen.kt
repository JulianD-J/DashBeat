package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DiscoveredFolder
import com.example.data.local.ProfileWithPlaylists
import com.example.data.local.TrackEntity
import com.example.media.FilenameMetadataParser
import com.example.media.ScanProgress
import com.example.ui.LibraryFilter
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.FolderCollageArtwork
import com.example.ui.components.TrackArtworkThumb
import com.example.ui.components.formatAudioBadge
import com.example.ui.components.formatTrackDurationLabel
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.localizedLabel
import com.example.ui.i18n.tr
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapeToken
import com.example.ui.theme.LocalCockpitTokens
import com.example.ui.theme.expressiveGroupedShape
import com.example.ui.theme.expressiveNeighborMomentum
import com.example.ui.theme.expressiveSpringScale
import com.example.ui.theme.rememberExpressiveMorphShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    tracks: List<TrackEntity>,
    currentTrackUri: String?,
    favoriteIds: Set<Long>,
    filter: LibraryFilter,
    searchQuery: String,
    scanProgress: ScanProgress,
    hasAudioPermission: Boolean,
    onFilterChange: (LibraryFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onScanDevice: () -> Unit,
    onImportFolderOrUsb: () -> Unit,
    onGenerateSampleSynths: () -> Unit,
    onPlayTrackList: (List<TrackEntity>, Int, String) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    loadBitmap: (TrackEntity, (Bitmap?) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    activeProfile: ProfileWithPlaylists? = null,
    allProfiles: List<ProfileWithPlaylists> = emptyList(),
    discoveredFolders: List<DiscoveredFolder> = emptyList(),
    strictFolderOwnership: Boolean = true,
    allowFullDeviceLibraryScan: Boolean = false,
    totalUnscopedTrackCount: Int = tracks.size,
    onAssignFolderToProfile: (DiscoveredFolder, Long) -> Unit = { _, _ -> },
    onToggleFolderOwner: (DiscoveredFolder, Long) -> Unit = { _, _ -> },
    onUnassignFolder: (DiscoveredFolder) -> Unit = {},
    onOpenSetupWizard: () -> Unit = {},
    onToggleStrictIsolation: (Boolean) -> Unit = {},
    likedIds: Set<Long> = emptySet(),
    onTrackOptions: (TrackEntity) -> Unit = {},
    onColeShuffleMix: ((List<TrackEntity>, String) -> Unit)? = null
) {
    val tokens = LocalCockpitTokens.current
    val drivingMode = tokens.drivingModeActive

    val debouncedQuery by produceState(initialValue = searchQuery, key1 = searchQuery) {
        if (searchQuery.isEmpty()) {
            value = ""
        } else {
            delay(120L)
            value = searchQuery
        }
    }

    val filteredTracks by produceState(
        initialValue = tracks,
        key1 = tracks,
        key2 = debouncedQuery
    ) {
        val q = debouncedQuery.trim()
        value = if (q.isEmpty()) {
            tracks
        } else {
            withContext(Dispatchers.Default) {
                tracks.filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.artist.contains(q, ignoreCase = true) ||
                        it.album.contains(q, ignoreCase = true) ||
                        it.folderName.contains(q, ignoreCase = true)
                }
            }
        }
    }

    val groupedAlbums by produceState<List<Map.Entry<String, List<TrackEntity>>>>(
        initialValue = emptyList(),
        key1 = filteredTracks,
        key2 = filter
    ) {
        value = if (filter != LibraryFilter.ALBUMS) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                filteredTracks.groupBy {
                    FilenameMetadataParser.displayAlbum(it).ifBlank { it.folderName.ifBlank { "Audio USB" } }
                }.entries.sortedBy { it.key.lowercase() }
            }
        }
    }

    val groupedArtists by produceState<List<Map.Entry<String, List<TrackEntity>>>>(
        initialValue = emptyList(),
        key1 = filteredTracks,
        key2 = filter
    ) {
        value = if (filter != LibraryFilter.ARTISTS) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                filteredTracks.groupBy {
                    FilenameMetadataParser.displayArtist(it).ifBlank { "Carpeta: ${it.folderName.ifBlank { "USB" }}" }
                }.entries.sortedBy { it.key.lowercase() }
            }
        }
    }

    val filteredFolders by produceState(
        initialValue = discoveredFolders,
        key1 = discoveredFolders,
        key2 = debouncedQuery
    ) {
        val q = debouncedQuery.trim()
        value = if (q.isEmpty()) {
            discoveredFolders
        } else {
            withContext(Dispatchers.Default) {
                discoveredFolders.filter {
                    it.displayName.contains(q, ignoreCase = true) ||
                        it.relativePathPrefix.contains(q, ignoreCase = true) ||
                        (it.ownerProfileName?.contains(q, ignoreCase = true) == true)
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Adaptive Header + Collapsible Profile/Folder Panel (maximizes song list on phones)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactPhone = maxWidth < 560.dp
            val actionHeight = if (drivingMode) 56.dp else 48.dp
            var folderPanelExpanded by remember(isCompactPhone) { mutableStateOf(!isCompactPhone) }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Biblioteca",
                            style = if (drivingMode || !isCompactPhone) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = if (activeProfile != null && isCompactPhone) {
                                "${tracks.size} canciones • ${activeProfile.profile.name}"
                            } else {
                                "${tracks.size} canciones listas sin internet"
                            },
                            style = if (drivingMode) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onScanDevice,
                            modifier = Modifier
                                .heightIn(min = actionHeight)
                                .testTag("scan_device_button"),
                            contentPadding = PaddingValues(horizontal = if (isCompactPhone) 12.dp else 14.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(if (drivingMode) 1.8.dp else 1.2.dp, tokens.primaryAccent.copy(alpha = 0.65f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Buscar música",
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            if (!isCompactPhone || !hasAudioPermission) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (hasAudioPermission) "Buscar música" else "Permitir audio",
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        Button(
                            onClick = onImportFolderOrUsb,
                            modifier = Modifier
                                .heightIn(min = actionHeight)
                                .testTag("import_usb_folder_button"),
                            contentPadding = PaddingValues(horizontal = if (isCompactPhone) 12.dp else 16.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryAccent,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CreateNewFolder,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isCompactPhone) "USB / Carpeta" else "Agregar USB / Carpeta",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (activeProfile != null) {
                    val activeAccent = Color(activeProfile.profile.accentColorArgb)
                    val ownedCount = discoveredFolders.count { activeProfile.profile.id in it.ownerProfileIds }

                    if (isCompactPhone) {
                        // Sleek 1-line bar on phones: tap to expand folder & isolation tools when needed
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = tokens.glassSurfaceElevated.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.40f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { folderPanelExpanded = !folderPanelExpanded }
                                .testTag("library_folder_panel_toggle")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (strictFolderOwnership) Icons.Rounded.Lock else Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = activeAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "${activeProfile.profile.name} • $ownedCount carpeta(s) • ${if (strictFolderOwnership) "Separado" else "Compartido"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = tokens.secondaryAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (folderPanelExpanded) "Ocultar" else "Carpetas",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.secondaryAccent
                                    )
                                    Icon(
                                        imageVector = if (folderPanelExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = if (folderPanelExpanded) "Contraer carpetas" else "Expandir carpetas",
                                        tint = tokens.secondaryAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = !isCompactPhone || folderPanelExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        CockpitGlassCard(
                            shape = RoundedCornerShape(18.dp),
                            elevated = true,
                            accentBorderColor = activeAccent.copy(alpha = 0.50f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = activeAccent.copy(alpha = 0.22f)
                                ) {
                                    Text(
                                        text = "${activeProfile.profile.name} • ${tracks.size} canciones • $ownedCount carpeta(s)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = activeAccent,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                                FilterChip(
                                    selected = strictFolderOwnership,
                                    onClick = { onToggleStrictIsolation(!strictFolderOwnership) },
                                    label = {
                                        Text(if (strictFolderOwnership) "Solo perfil: SÍ" else "Solo perfil: NO")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = if (strictFolderOwnership) tokens.secondaryAccent else tokens.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = tokens.secondaryAccent.copy(alpha = 0.22f),
                                        selectedLabelColor = tokens.secondaryAccent,
                                        labelColor = tokens.textPrimary
                                    ),
                                    modifier = Modifier.heightIn(min = 42.dp)
                                )
                                FilterChip(
                                    selected = filter == LibraryFilter.FOLDERS,
                                    onClick = { onFilterChange(LibraryFilter.FOLDERS) },
                                    label = { Text("Carpetas (${discoveredFolders.size})") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = if (filter == LibraryFilter.FOLDERS) Color(0xFF080C14) else tokens.primaryAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = tokens.primaryAccent,
                                        selectedLabelColor = Color(0xFF080C14),
                                        labelColor = tokens.textPrimary
                                    ),
                                    modifier = Modifier.heightIn(min = 42.dp)
                                )
                                OutlinedButton(
                                    onClick = onOpenSetupWizard,
                                    modifier = Modifier.heightIn(min = 42.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tr("Asistente", "Wizard"), color = tokens.textPrimary, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (scanProgress.isScanning) {
            CockpitGlassCard(shape = RoundedCornerShape(18.dp), elevated = true) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = scanProgress.statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.primaryAccent
                    )
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = tokens.primaryAccent,
                        trackColor = Color.White.copy(alpha = 0.14f)
                    )
                }
            }
        }

        // Search & Filter Row
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(tr("Buscar canción, artista, álbum o carpeta...", "Search song, artist, album or folder...")) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = tr("Buscar", "Search"), tint = tokens.primaryAccent) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("library_search_input")
        )

        // Filter & Shuffle Row
        val currentLang = LocalAppLanguage.current
        val selectedFilterIndex = LibraryFilter.entries.indexOf(filter).takeIf { it >= 0 }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(LibraryFilter.entries) { index, item ->
                val isSelected = filter == item
                FilterChip(
                    selected = isSelected,
                    onClick = { onFilterChange(item) },
                    label = {
                        Text(
                            text = item.localizedLabel(currentLang),
                            style = if (drivingMode) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    shape = RoundedCornerShape(if (isSelected) 12.dp else 24.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = tokens.primaryAccent,
                        selectedLabelColor = Color.Black
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = tokens.glassBorder,
                        borderWidth = if (drivingMode) 1.6.dp else 1.dp
                    ),
                    modifier = Modifier
                        .height(if (drivingMode) 52.dp else 40.dp)
                        .expressiveNeighborMomentum(
                            index = index,
                            activeIndex = selectedFilterIndex,
                            intensity = 0.7f,
                            maxShiftPx = 6f,
                            verticalAxis = false
                        )
                        .expressiveSpringScale(active = isSelected, activeScale = 1.07f)
                )
            }

            if (filteredTracks.isNotEmpty()) {
                if (onColeShuffleMix != null) {
                    item {
                        Button(
                            onClick = {
                                onColeShuffleMix(filteredTracks, "Library")
                            },
                            modifier = Modifier
                                .height(if (drivingMode) 52.dp else 40.dp)
                                .testTag("cole_shuffle_library_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.secondaryAccent.copy(alpha = 0.22f),
                                contentColor = tokens.secondaryAccent
                            ),
                            border = BorderStroke(
                                width = if (drivingMode) 1.8.dp else 1.2.dp,
                                color = tokens.secondaryAccent.copy(alpha = 0.85f)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = tokens.secondaryAccent,
                                modifier = Modifier.size(if (drivingMode) 20.dp else 16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ColeShuffle", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            onPlayTrackList(filteredTracks.shuffled(), 0, "Shuffled Library")
                        },
                        modifier = Modifier
                            .height(if (drivingMode) 52.dp else 40.dp)
                            .testTag("shuffle_library_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(if (drivingMode) 1.8.dp else 1.dp, tokens.secondaryAccent.copy(alpha = if (drivingMode) 0.90f else 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = tokens.secondaryAccent,
                            modifier = Modifier.size(if (drivingMode) 20.dp else 16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Aleatorio", color = tokens.secondaryAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Content List or Empty State (weighted so the track list uses every remaining dp)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val showingAllCabinFolders = filter == LibraryFilter.FOLDERS && filteredFolders.isNotEmpty()
        if (filteredTracks.isEmpty() && !showingAllCabinFolders) {
            val isHiddenByIsolation = tracks.isEmpty() && totalUnscopedTrackCount > 0 && activeProfile != null
            CockpitGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                elevated = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (isHiddenByIsolation) Icons.Rounded.Folder else Icons.Rounded.LibraryMusic,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(52.dp)
                    )
                    Text(
                        text = when {
                            isHiddenByIsolation -> "Faltan carpetas para ${activeProfile?.profile?.name}"
                            tracks.isEmpty() -> "Aún no hay música cargada"
                            else -> "Sin resultados"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = when {
                            isHiddenByIsolation ->
                                "Hay $totalUnscopedTrackCount canciones en otras carpetas. Toca «Asignar carpetas» para elegir cuáles pertenecen a ${activeProfile?.profile?.name}."
                            tracks.isEmpty() ->
                                "Toca «Buscar música» para indexar todo el almacenamiento interno o «Agregar USB / Carpeta» para elegir una carpeta."
                            else -> "Prueba borrando la búsqueda."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                    if (isHiddenByIsolation) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            Button(
                                onClick = { onFilterChange(LibraryFilter.FOLDERS) },
                                modifier = Modifier.height(52.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primaryAccent,
                                    contentColor = Color(0xFF080C14)
                                )
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = Color(0xFF080C14))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Asignar carpetas", color = Color(0xFF080C14), fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onImportFolderOrUsb,
                                modifier = Modifier.height(52.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("Elegir USB / Carpeta", color = tokens.textPrimary)
                            }
                            OutlinedButton(
                                onClick = onOpenSetupWizard,
                                modifier = Modifier.height(52.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Asistente", color = tokens.textPrimary)
                            }
                        }
                    } else if (tracks.isEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            Button(
                                onClick = onScanDevice,
                                modifier = Modifier.height(54.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primaryAccent,
                                    contentColor = Color(0xFF080C14)
                                )
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color(0xFF080C14))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Buscar música", color = Color(0xFF080C14), fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onImportFolderOrUsb,
                                modifier = Modifier.height(54.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("Elegir USB / Carpeta", color = tokens.textPrimary)
                            }
                            Button(
                                onClick = onGenerateSampleSynths,
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("generate_sample_synths_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.secondaryAccent,
                                    contentColor = Color(0xFF080C14)
                                )
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color(0xFF080C14))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Crear 3 pistas de prueba", color = Color(0xFF080C14), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else {
            var draggedRowIndex by remember { mutableStateOf<Int?>(null) }
            var draggedRowIntensity by remember { mutableFloatStateOf(0f) }

            when (filter) {
                LibraryFilter.TRACKS -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(filteredTracks, key = { _, t -> t.id }) { index, track ->
                            TrackRowItem(
                                track = track,
                                isCurrent = track.uri == currentTrackUri,
                                isFavorite = track.id in favoriteIds,
                                isLiked = track.id in likedIds,
                                onPlay = { onPlayTrackList(filteredTracks, index, "Local Library") },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onTrackOptions = { onTrackOptions(track) },
                                loadBitmap = loadBitmap,
                                shape = expressiveGroupedShape(index, filteredTracks.size),
                                rowIndex = index,
                                activeDraggedIndex = draggedRowIndex,
                                activeDragIntensity = draggedRowIntensity,
                                onRowDragStateChanged = { idx, intensity ->
                                    draggedRowIndex = idx
                                    draggedRowIntensity = intensity
                                },
                                modifier = Modifier.animateItem(placementSpec = ExpressiveMotion.PlacementSpring)
                            )
                        }
                    }
                }

                LibraryFilter.ALBUMS -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(groupedAlbums, key = { _, entry -> entry.key }) { index, (albumName, albumTracks) ->
                            val firstArtist = albumTracks.firstOrNull()?.let { FilenameMetadataParser.displayArtist(it) }.orEmpty()
                            val sub = if (firstArtist.isNotBlank()) "$firstArtist • ${albumTracks.size} canciones" else "${albumTracks.size} canciones"
                            GroupSummaryCard(
                                title = albumName,
                                subtitle = sub,
                                icon = Icons.Rounded.Folder,
                                shape = expressiveGroupedShape(index, groupedAlbums.size),
                                onPlay = { onPlayTrackList(albumTracks, 0, albumName) },
                                modifier = Modifier.animateItem(placementSpec = ExpressiveMotion.PlacementSpring)
                            )
                        }
                    }
                }

                LibraryFilter.ARTISTS -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(groupedArtists, key = { _, entry -> entry.key }) { index, (artistName, artistTracks) ->
                            GroupSummaryCard(
                                title = artistName,
                                subtitle = "${artistTracks.size} canciones • ${artistTracks.map { it.folderName }.distinct().size} carpeta(s)",
                                icon = Icons.Rounded.Person,
                                shape = expressiveGroupedShape(index, groupedArtists.size),
                                onPlay = { onPlayTrackList(artistTracks, 0, artistName) },
                                modifier = Modifier.animateItem(placementSpec = ExpressiveMotion.PlacementSpring)
                            )
                        }
                    }
                }

                LibraryFilter.FOLDERS -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(filteredFolders, key = { _, f -> f.folderKey }) { index, folder ->
                            val isAccessible = !strictFolderOwnership ||
                                folder.ownerProfileIds.isEmpty() ||
                                activeProfile?.profile?.id in folder.ownerProfileIds
                            FolderOwnershipCard(
                                folder = folder,
                                allProfiles = allProfiles,
                                isAccessible = isAccessible,
                                loadBitmap = loadBitmap,
                                shape = expressiveGroupedShape(index, filteredFolders.size),
                                onPlayFolder = {
                                    onPlayTrackList(folder.tracks, 0, folder.displayName)
                                },
                                onAssignOwner = { profileId ->
                                    onToggleFolderOwner(folder, profileId)
                                },
                                onUnassign = {
                                    onUnassignFolder(folder)
                                },
                                modifier = Modifier.animateItem(placementSpec = ExpressiveMotion.PlacementSpring)
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
fun TrackRowItem(
    track: TrackEntity,
    isCurrent: Boolean,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    loadBitmap: (TrackEntity, (Bitmap?) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    isLiked: Boolean = false,
    onTrackOptions: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(20.dp),
    rowIndex: Int = 0,
    activeDraggedIndex: Int? = null,
    activeDragIntensity: Float = 0f,
    onRowDragStateChanged: ((Int?, Float) -> Unit)? = null
) {
    val tokens = LocalCockpitTokens.current
    val drivingMode = tokens.drivingModeActive
    val scope = rememberCoroutineScope()
    val swipeOffsetX = remember { Animatable(0f) }
    val swipeThresholdPx = 150f

    val heartScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.24f else 1f,
        animationSpec = ExpressiveMotion.SpatialFast,
        label = "rowHeartScale"
    )
    val badgeShape = rememberExpressiveMorphShape(
        from = ExpressiveShapeToken.CIRCLE,
        to = ExpressiveShapeToken.HEART,
        morphedToTarget = isFavorite,
        label = "rowHeartMorph"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .expressiveNeighborMomentum(
                index = rowIndex,
                activeIndex = activeDraggedIndex,
                intensity = activeDragIntensity,
                maxShiftPx = 10f,
                verticalAxis = true
            )
    ) {
        // Colorful background cue when swiping track row left/right
        if (abs(swipeOffsetX.value) > 6f) {
            val isRightSwipe = swipeOffsetX.value > 0f
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(
                        if (isRightSwipe) tokens.primaryAccent.copy(alpha = 0.28f)
                        else Color(0xFFF472B6).copy(alpha = 0.28f)
                    )
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isRightSwipe) Arrangement.Start else Arrangement.End
            ) {
                Icon(
                    imageVector = if (isRightSwipe) Icons.Rounded.PlayArrow else Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = if (isRightSwipe) tokens.primaryAccent else Color(0xFFF472B6),
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRightSwipe) "Reproducir" else if (isFavorite) "Quitar fav." else "Favorito",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textPrimary
                )
            }
        }

        CockpitGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (drivingMode) 94.dp else 76.dp)
                .graphicsLayer {
                    translationX = swipeOffsetX.value
                    rotationZ = (swipeOffsetX.value / 110f).coerceIn(-3.5f, 3.5f)
                }
                .then(
                    if (onRowDragStateChanged != null) {
                        Modifier.draggable(
                            orientation = Orientation.Horizontal,
                            state = rememberDraggableState { delta ->
                                scope.launch {
                                    val next = (swipeOffsetX.value + delta).coerceIn(-210f, 210f)
                                    swipeOffsetX.snapTo(next)
                                    onRowDragStateChanged(
                                        rowIndex,
                                        (abs(next) / swipeThresholdPx).coerceIn(0f, 1f)
                                    )
                                }
                            },
                            onDragStopped = {
                                scope.launch {
                                    val current = swipeOffsetX.value
                                    if (current > swipeThresholdPx * 0.72f) {
                                        onPlay()
                                    } else if (current < -swipeThresholdPx * 0.72f) {
                                        onToggleFavorite()
                                    }
                                    onRowDragStateChanged(null, 0f)
                                    swipeOffsetX.animateTo(0f, ExpressiveMotion.SpatialPlayful)
                                }
                            }
                        )
                    } else {
                        Modifier
                    }
                )
                .testTag("track_row_${track.id}"),
            shape = shape,
            elevated = isCurrent,
            accentBorderColor = if (isCurrent) tokens.primaryAccent else null,
            onClick = onPlay
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = if (drivingMode) 14.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TrackArtworkThumb(
                    track = track,
                    loadBitmap = loadBitmap,
                    size = if (drivingMode) 64.dp else 56.dp,
                    isCurrent = isCurrent
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = track.title,
                        style = if (drivingMode) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                        fontWeight = if (drivingMode) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isCurrent) tokens.primaryAccent else tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = FilenameMetadataParser.formatTrackSubtitle(track),
                        style = if (drivingMode) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isLiked) {
                            Icon(
                                imageVector = Icons.Rounded.ThumbUp,
                                contentDescription = "Liked",
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = "${formatAudioBadge(track)} • ${formatTrackDurationLabel(track.durationMs)}",
                            style = if (drivingMode) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary.copy(alpha = if (drivingMode) 0.95f else 0.85f),
                            maxLines = 1
                        )
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .size(if (drivingMode) 56.dp else 48.dp)
                        .clip(badgeShape)
                        .scale(heartScale)
                        .testTag("track_fav_${track.id}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Marcar como favorito",
                        tint = if (isFavorite) Color(0xFFF472B6) else tokens.textSecondary,
                        modifier = Modifier.size(if (drivingMode) 26.dp else 22.dp)
                    )
                }

                if (onTrackOptions != null) {
                    IconButton(
                        onClick = onTrackOptions,
                        modifier = Modifier
                            .size(if (drivingMode) 56.dp else 48.dp)
                            .testTag("track_options_${track.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Más opciones de la canción",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(if (drivingMode) 26.dp else 22.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onAddToPlaylist,
                        modifier = Modifier
                            .size(if (drivingMode) 56.dp else 48.dp)
                            .testTag("track_add_pl_${track.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Agregar a lista",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(if (drivingMode) 26.dp else 22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupSummaryCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp)
) {
    val tokens = LocalCockpitTokens.current
    val drivingMode = tokens.drivingModeActive
    CockpitGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (drivingMode) 92.dp else 76.dp),
        shape = shape,
        onClick = onPlay
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = if (drivingMode) 16.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.primaryAccent.copy(alpha = if (drivingMode) 0.24f else 0.16f),
                modifier = Modifier.size(if (drivingMode) 58.dp else 50.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.primaryAccent,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = if (drivingMode) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = if (drivingMode) FontWeight.Bold else FontWeight.SemiBold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = if (drivingMode) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Play group",
                tint = tokens.primaryAccent,
                modifier = Modifier.size(if (drivingMode) 36.dp else 30.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FolderOwnershipCard(
    folder: DiscoveredFolder,
    allProfiles: List<ProfileWithPlaylists>,
    isAccessible: Boolean,
    onPlayFolder: () -> Unit,
    onAssignOwner: (Long) -> Unit,
    onUnassign: () -> Unit,
    modifier: Modifier = Modifier,
    loadBitmap: ((TrackEntity, (Bitmap?) -> Unit) -> Unit)? = null,
    shape: Shape = RoundedCornerShape(22.dp)
) {
    val tokens = LocalCockpitTokens.current
    val hasOwners = folder.ownerProfileIds.isNotEmpty()
    val ownerColor = folder.ownerAccentColorArgb?.let { Color(it) } ?: tokens.glassBorder

    CockpitGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("folder_ownership_card_${folder.folderKey}"),
        shape = shape,
        elevated = hasOwners,
        accentBorderColor = if (hasOwners) ownerColor.copy(alpha = 0.65f) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (loadBitmap != null && isAccessible) {
                    FolderCollageArtwork(
                        tracks = folder.tracks,
                        loadBitmap = loadBitmap,
                        titleFallback = folder.displayName,
                        size = 54.dp,
                        accentColor = if (hasOwners) ownerColor else tokens.primaryAccent
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (hasOwners) ownerColor.copy(alpha = 0.22f) else tokens.primaryAccent.copy(alpha = 0.14f),
                        modifier = Modifier.size(54.dp)
                    ) {
                        Icon(
                            imageVector = if (isAccessible) Icons.Rounded.Folder else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (hasOwners) ownerColor else tokens.primaryAccent,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${folder.trackCount} archivos • ${folder.relativePathPrefix} • ${folder.ownerProfileName?.let { "Solo: $it" } ?: "Compartido"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasOwners) ownerColor else tokens.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isAccessible) {
                    IconButton(
                        onClick = onPlayFolder,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Reproducir carpeta ${folder.displayName}",
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            if (allProfiles.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allProfiles.forEach { profWithPl ->
                        val prof = profWithPl.profile
                        val isOwner = prof.id in folder.ownerProfileIds
                        val profColor = Color(prof.accentColorArgb)
                        FilterChip(
                            selected = isOwner,
                            onClick = { onAssignOwner(prof.id) },
                            label = { Text(prof.name, fontWeight = if (isOwner) FontWeight.Bold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = profColor,
                                selectedLabelColor = Color(0xFF080C14)
                            ),
                            modifier = Modifier
                                .height(42.dp)
                                .expressiveSpringScale(active = isOwner, activeScale = 1.06f)
                                .testTag("assign_folder_${folder.folderKey}_to_${prof.id}")
                        )
                    }
                    FilterChip(
                        selected = !hasOwners,
                        onClick = onUnassign,
                        label = { Text("Compartido") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White.copy(alpha = 0.20f),
                            selectedLabelColor = tokens.textPrimary
                        ),
                        modifier = Modifier.height(42.dp)
                    )
                }
            }
        }
    }
}
