package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AirlineSeatReclineNormal
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.ModelTraining
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BluetoothTriggerLogEntry
import com.example.data.local.BluetoothTriggerRuleEntity
import com.example.data.local.CockpitSettings
import com.example.data.local.ColeShufflePreset
import com.example.data.local.DiscoveredFolder
import com.example.data.local.DriverProfileEntity
import com.example.data.local.GlassBlurMode
import com.example.data.local.ProfileWithPlaylists
import com.example.data.local.SeatPosition
import com.example.data.local.TrackEntity
import com.example.data.local.TrainingSessionProgress
import com.example.data.local.VisualizerStyle
import com.example.media.HeadUnitDiagnostics
import com.example.media.UsbMountState
import com.example.playback.AeroDashBridge
import com.example.playback.AeroDashSyncSnapshot
import com.example.playback.AudioFxStatus
import com.example.playback.SpeedTelemetrySnapshot
import com.example.playback.VisualizerFrame
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.LockedSettingsBanner
import com.example.ui.components.SettingsUnlockedStatusBar
import com.example.ui.components.profileIconForKey
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapeToken
import com.example.ui.theme.LocalCockpitTokens
import com.example.ui.theme.expressiveGroupedShape
import com.example.ui.theme.expressiveSpringScale
import com.example.ui.theme.profileShapeToken
import com.example.ui.theme.rememberExpressiveMorphShape
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FavoritesScreen(
    favoriteTracks: List<TrackEntity>,
    activeProfileName: String,
    currentTrackUri: String?,
    onPlayTracks: (List<TrackEntity>, Int, String) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    loadBitmap: (TrackEntity, (Bitmap?) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    likedIds: Set<Long> = emptySet(),
    onTrackOptions: (TrackEntity) -> Unit = {},
    onColeShuffleMix: ((List<TrackEntity>, String) -> Unit)? = null
) {
    val tokens = LocalCockpitTokens.current

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrow = maxWidth < 520.dp
            if (isNarrow) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column {
                        Text(
                            text = "Favoritos de $activeProfileName",
                            style = MaterialTheme.typography.headlineSmall,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "${favoriteTracks.size} canciones favoritas",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                    if (favoriteTracks.isNotEmpty()) {
                        val favActionHeight = if (tokens.drivingModeActive) 58.dp else 48.dp
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onColeShuffleMix != null) {
                                OutlinedButton(
                                    onClick = { onColeShuffleMix(favoriteTracks, "Favoritos") },
                                    modifier = Modifier
                                        .height(favActionHeight)
                                        .testTag("cole_shuffle_favorites_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(
                                        if (tokens.drivingModeActive) 1.8.dp else 1.2.dp,
                                        tokens.secondaryAccent
                                    )
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = tokens.secondaryAccent)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ColeShuffle", color = tokens.secondaryAccent, fontWeight = FontWeight.Bold)
                                }
                            }
                            OutlinedButton(
                                onClick = { onPlayTracks(favoriteTracks.shuffled(), 0, "Favoritos Aleatorio") },
                                modifier = Modifier.height(favActionHeight),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(if (tokens.drivingModeActive) 1.8.dp else 1.dp, tokens.glassBorder)
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = tokens.textPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Aleatorio", color = tokens.textPrimary, fontWeight = if (tokens.drivingModeActive) FontWeight.Bold else FontWeight.Medium)
                            }
                            Button(
                                onClick = { onPlayTracks(favoriteTracks, 0, "Favoritos de $activeProfileName") },
                                modifier = Modifier.height(favActionHeight),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primaryAccent,
                                    contentColor = Color.Black
                                )
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reproducir todo", color = Color.Black, fontWeight = FontWeight.Bold)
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
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Favoritos de $activeProfileName",
                            style = MaterialTheme.typography.headlineMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "${favoriteTracks.size} canciones favoritas",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                    if (favoriteTracks.isNotEmpty()) {
                        val wideFavHeight = if (tokens.drivingModeActive) 62.dp else 54.dp
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onColeShuffleMix != null) {
                                OutlinedButton(
                                    onClick = { onColeShuffleMix(favoriteTracks, "Favoritos") },
                                    modifier = Modifier
                                        .height(wideFavHeight)
                                        .testTag("cole_shuffle_favorites_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(
                                        if (tokens.drivingModeActive) 1.8.dp else 1.2.dp,
                                        tokens.secondaryAccent
                                    )
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = tokens.secondaryAccent)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ColeShuffle", color = tokens.secondaryAccent, fontWeight = FontWeight.Bold)
                                }
                            }
                            OutlinedButton(
                                onClick = { onPlayTracks(favoriteTracks.shuffled(), 0, "Favoritos Aleatorio") },
                                modifier = Modifier.height(wideFavHeight),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(if (tokens.drivingModeActive) 1.8.dp else 1.dp, tokens.glassBorder)
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = tokens.textPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Aleatorio", color = tokens.textPrimary, fontWeight = if (tokens.drivingModeActive) FontWeight.Bold else FontWeight.Medium)
                            }
                            Button(
                                onClick = { onPlayTracks(favoriteTracks, 0, "Favoritos de $activeProfileName") },
                                modifier = Modifier.height(wideFavHeight),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primaryAccent,
                                    contentColor = Color.Black
                                )
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reproducir todo", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (favoriteTracks.isEmpty()) {
            CockpitGlassCard(shape = RoundedCornerShape(24.dp), elevated = true) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "No Favourites Yet",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Tap the heart button on any track or in the Now Playing cockpit to save favourites for $activeProfileName.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        } else {
            var draggedIdx by remember { mutableStateOf<Int?>(null) }
            var draggedIntensity by remember { mutableFloatStateOf(0f) }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                itemsIndexed(favoriteTracks, key = { _, t -> t.id }) { index, track ->
                    TrackRowItem(
                        track = track,
                        isCurrent = track.uri == currentTrackUri,
                        isFavorite = true,
                        isLiked = track.id in likedIds,
                        onPlay = { onPlayTracks(favoriteTracks, index, "$activeProfileName's Favourites") },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onTrackOptions = { onTrackOptions(track) },
                        loadBitmap = loadBitmap,
                        shape = expressiveGroupedShape(index, favoriteTracks.size),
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen(
    profiles: List<ProfileWithPlaylists>,
    bluetoothRules: List<BluetoothTriggerRuleEntity>,
    activeProfileId: Long,
    onSelectProfile: (ProfileWithPlaylists) -> Unit,
    onEditProfile: (ProfileWithPlaylists) -> Unit,
    onCreateProfile: () -> Unit,
    onDeleteProfile: (DriverProfileEntity) -> Unit,
    onDeleteDefaultProfiles: () -> Unit,
    onRestoreFourSeats: () -> Unit,
    onOpenWhosListening: () -> Unit,
    onOpenBluetoothTraining: () -> Unit,
    modifier: Modifier = Modifier,
    discoveredFolders: List<DiscoveredFolder> = emptyList(),
    onPickFolderForProfile: (Long) -> Unit = {},
    onOpenSetupWizard: () -> Unit = {}
) {
    val tokens = LocalCockpitTokens.current
    val hasDefaultProfiles = remember(profiles) { profiles.any { it.profile.isDefaultProfile } }

    val orderedProfiles = remember(profiles) {
        val seatOrder = listOf(
            SeatPosition.FRONT_CABIN,
            SeatPosition.PILOT,
            SeatPosition.COPILOT,
            SeatPosition.REAR_LEFT,
            SeatPosition.REAR_RIGHT,
            SeatPosition.UNASSIGNED
        )
        profiles.sortedWith(
            compareBy<ProfileWithPlaylists> { item ->
                seatOrder.indexOf(SeatPosition.fromKey(item.profile.seatPosition))
            }.thenBy { it.profile.createdAt }
        )
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Adaptive Header — prevents horizontal squeeze on portrait Android 12 phones
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrow = maxWidth < 560.dp
            if (isNarrow) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column {
                        Text(
                            text = "Cabin Profiles & Seats",
                            style = MaterialTheme.typography.headlineSmall,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "${profiles.size} profile(s) • Mom & Dad Front Row + Back-Seat bindings",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenWhosListening,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("launch_whos_listening_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.SwitchAccount, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Startup View")
                        }
                        OutlinedButton(
                            onClick = onOpenSetupWizard,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("profiles_setup_wizard_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Setup Wizard")
                        }
                        OutlinedButton(
                            onClick = onOpenBluetoothTraining,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("profiles_bt_training_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("BT Training")
                        }
                        Button(
                            onClick = onCreateProfile,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_driver_profile_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryAccent,
                                contentColor = Color(0xFF080C14)
                            )
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Profile", fontWeight = FontWeight.Bold)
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
                            text = "Cabin Profiles & Seats",
                            style = MaterialTheme.typography.headlineMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "${profiles.size} profile(s) • Mom & Dad Front Row + Back-Seat bindings",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenWhosListening,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("launch_whos_listening_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.SwitchAccount, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Startup View")
                        }
                        OutlinedButton(
                            onClick = onOpenSetupWizard,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("profiles_setup_wizard_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Setup Wizard")
                        }
                        OutlinedButton(
                            onClick = onOpenBluetoothTraining,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("profiles_bt_training_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("BT Training")
                        }
                        Button(
                            onClick = onCreateProfile,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("add_driver_profile_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryAccent,
                                contentColor = Color(0xFF080C14)
                            )
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Profile", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("profiles_list")
        ) {
            // 2x2 Cabin Seat Layout Card
            item(key = "cabin_seat_map") {
                CabinSeatMapCard(
                    profiles = orderedProfiles,
                    activeProfileId = activeProfileId,
                    hasDefaultProfiles = hasDefaultProfiles,
                    onSelectProfile = onSelectProfile,
                    onDeleteDefaultProfiles = onDeleteDefaultProfiles,
                    onRestoreFourSeats = onRestoreFourSeats
                )
            }

            if (orderedProfiles.isEmpty()) {
                item(key = "empty_profiles_card") {
                    CockpitGlassCard(
                        shape = RoundedCornerShape(24.dp),
                        elevated = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsCar,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "No Cabin Profiles Configured",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Default profiles are cleared. Create your own custom listener or restore Mom & Dad (Front Row), JulianD & Ivan.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onRestoreFourSeats,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Restore 3 Seats")
                                }
                                Button(
                                    onClick = onCreateProfile,
                                    modifier = Modifier.height(48.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.primaryAccent,
                                        contentColor = Color(0xFF080C14)
                                    )
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Create Profile", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(orderedProfiles, key = { _, item -> item.profile.id }) { index, item ->
                    val profile = item.profile
                    val isActive = profile.id == activeProfileId
                    val accent = Color(profile.accentColorArgb)
                    val seat = SeatPosition.fromKey(profile.seatPosition)
                    val linkedRules = bluetoothRules.filter { it.profileId == profile.id }
                    val avatarShape = rememberExpressiveMorphShape(
                        from = profileShapeToken(profile.iconKey, profile.name),
                        to = ExpressiveShapeToken.SOFT_BURST,
                        morphedToTarget = isActive,
                        label = "profileScreenAvatarMorph_${profile.id}"
                    )

                    CockpitGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(placementSpec = ExpressiveMotion.PlacementSpring)
                            .expressiveSpringScale(active = isActive, activeScale = 1.02f)
                            .testTag("profile_card_${profile.id}"),
                        shape = expressiveGroupedShape(index, orderedProfiles.size),
                        elevated = isActive,
                        accentBorderColor = if (isActive) accent else accent.copy(alpha = 0.35f),
                        onClick = { onSelectProfile(item) }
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
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(avatarShape)
                                        .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.55f))))
                                        .border(2.dp, Color.White.copy(alpha = 0.35f), avatarShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = profileIconForKey(profile.iconKey),
                                        contentDescription = profile.name,
                                        tint = Color(0xFF080C14),
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = profile.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isActive) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Active profile",
                                                tint = accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${seat.shortLabel} • ${seat.cabinSlot} • ${profile.tagline}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(
                                    onClick = { onEditProfile(item) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("edit_profile_${profile.id}")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit profile", tint = tokens.textPrimary)
                                }
                                IconButton(
                                    onClick = { onDeleteProfile(profile) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("delete_profile_${profile.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete profile",
                                        tint = tokens.textSecondary
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = accent.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AirlineSeatReclineNormal,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = seat.shortLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = accent
                                        )
                                    }
                                }

                                val ownedFolders = discoveredFolders.filter { profile.id in it.ownerProfileIds }
                                if (ownedFolders.isNotEmpty()) {
                                    ownedFolders.forEach { folder ->
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = accent.copy(alpha = 0.22f),
                                            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Folder,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = "${folder.displayName} (${folder.trackCount})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = accent,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                } else if (profile.boundFolderHint.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(1.dp, tokens.glassBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Folder,
                                                contentDescription = null,
                                                tint = tokens.textSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "Hint: ${profile.boundFolderHint}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.textPrimary
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = accent.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .clickable { onPickFolderForProfile(profile.id) }
                                        .testTag("pick_folder_for_${profile.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Assign Folder",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = accent
                                        )
                                    }
                                }

                                linkedRules.forEach { rule ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = tokens.secondaryAccent.copy(alpha = if (rule.isEnabled) 0.18f else 0.06f),
                                        border = BorderStroke(1.dp, tokens.secondaryAccent.copy(alpha = 0.45f)),
                                        modifier = Modifier.clickable(onClick = onOpenBluetoothTraining)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Bluetooth,
                                                contentDescription = null,
                                                tint = tokens.secondaryAccent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = rule.deviceName,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.secondaryAccent
                                            )
                                        }
                                    }
                                }

                                item.boundPlaylists.forEach { pl ->
                                    val isDefault = pl.id == profile.defaultPlaylistId
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isDefault) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(1.dp, if (isDefault) accent else tokens.glassBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                                contentDescription = null,
                                                tint = if (isDefault) accent else tokens.textSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = if (isDefault) "${pl.name} (Startup)" else pl.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isDefault) accent else tokens.textPrimary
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CabinSeatMapCard(
    profiles: List<ProfileWithPlaylists>,
    activeProfileId: Long,
    hasDefaultProfiles: Boolean,
    onSelectProfile: (ProfileWithPlaylists) -> Unit,
    onDeleteDefaultProfiles: () -> Unit,
    onRestoreFourSeats: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    val frontDuo = profiles.find { SeatPosition.fromKey(it.profile.seatPosition) == SeatPosition.FRONT_CABIN }
    val pilot = profiles.find { SeatPosition.fromKey(it.profile.seatPosition) == SeatPosition.PILOT }
    val copilot = profiles.find { SeatPosition.fromKey(it.profile.seatPosition) == SeatPosition.COPILOT }
    val rearLeft = profiles.find { SeatPosition.fromKey(it.profile.seatPosition) == SeatPosition.REAR_LEFT }
    val rearRight = profiles.find { SeatPosition.fromKey(it.profile.seatPosition) == SeatPosition.REAR_RIGHT }

    CockpitGlassCard(shape = RoundedCornerShape(22.dp), elevated = true) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = tokens.primaryAccent)
                    Text(
                        text = "Cabin Seat Map",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (hasDefaultProfiles) {
                        OutlinedButton(
                            onClick = onDeleteDefaultProfiles,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("delete_default_profiles_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Delete Defaults", style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onRestoreFourSeats,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("restore_four_seats_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Restore 3 Seats", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Front Row: United Mom & Dad (Front Duo) or separate Pilot/Copilot if customized
            if (frontDuo != null || (pilot == null && copilot == null)) {
                CabinSeatTile(
                    seat = SeatPosition.FRONT_CABIN,
                    occupant = frontDuo,
                    isActive = frontDuo?.profile?.id == activeProfileId,
                    onClick = { frontDuo?.let(onSelectProfile) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CabinSeatTile(
                        seat = SeatPosition.PILOT,
                        occupant = pilot,
                        isActive = pilot?.profile?.id == activeProfileId,
                        onClick = { pilot?.let(onSelectProfile) },
                        modifier = Modifier.weight(1f)
                    )
                    CabinSeatTile(
                        seat = SeatPosition.COPILOT,
                        occupant = copilot,
                        isActive = copilot?.profile?.id == activeProfileId,
                        onClick = { copilot?.let(onSelectProfile) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Back Row: JulianD & Ivan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CabinSeatTile(
                    seat = SeatPosition.REAR_LEFT,
                    occupant = rearLeft,
                    isActive = rearLeft?.profile?.id == activeProfileId,
                    onClick = { rearLeft?.let(onSelectProfile) },
                    modifier = Modifier.weight(1f)
                )
                CabinSeatTile(
                    seat = SeatPosition.REAR_RIGHT,
                    occupant = rearRight,
                    isActive = rearRight?.profile?.id == activeProfileId,
                    onClick = { rearRight?.let(onSelectProfile) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CabinSeatTile(
    seat: SeatPosition,
    occupant: ProfileWithPlaylists?,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCockpitTokens.current
    val accent = occupant?.profile?.accentColorArgb?.let { Color(it) } ?: tokens.glassBorder

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = when {
            isActive -> accent.copy(alpha = 0.24f)
            occupant != null -> Color.White.copy(alpha = 0.06f)
            else -> Color.White.copy(alpha = 0.02f)
        },
        border = BorderStroke(
            width = if (isActive) 1.6.dp else 1.dp,
            color = if (isActive) accent else tokens.glassBorder
        ),
        modifier = modifier
            .heightIn(min = 60.dp)
            .clickable(enabled = occupant != null, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = seat.shortLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = if (occupant != null) accent else tokens.textSecondary
            )
            Text(
                text = occupant?.profile?.name ?: "Open Seat",
                style = MaterialTheme.typography.titleMedium,
                color = if (occupant != null) tokens.textPrimary else tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
            )
            Text(
                text = seat.cabinSlot,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CockpitSettingsScreen(
    settings: CockpitSettings,
    diagnostics: HeadUnitDiagnostics,
    usbMountState: UsbMountState,
    elapsedSinceLastActiveMs: Long,
    hasRecordAudioPermission: Boolean,
    hasBluetoothPermissions: Boolean,
    fxStatus: AudioFxStatus,
    visualizerFrame: VisualizerFrame,
    bluetoothRulesCount: Int,
    aeroDashSyncStatus: AeroDashSyncSnapshot,
    speedTelemetry: SpeedTelemetrySnapshot = SpeedTelemetrySnapshot(),
    dislikedCount: Int = 0,
    acousticTaggedCount: Int = 0,
    totalTracksCount: Int = 0,
    lastHardwareKeyLabel: String?,
    lastBluetoothTrigger: BluetoothTriggerLogEntry?,
    onSetAskStartup: (Boolean) -> Unit,
    onSetAutoPlayProfile: (Boolean) -> Unit,
    onSetNightDimmer: (Boolean) -> Unit,
    onSetDrivingMode: (Boolean) -> Unit = {},
    onSetGlassBlurMode: (GlassBlurMode) -> Unit,
    onSetVisualizerEnabled: (Boolean) -> Unit,
    onSetVisualizerStyle: (VisualizerStyle) -> Unit,
    onSetEqPreset: (Int) -> Unit,
    onSetBassBoost: (Int) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetBluetoothAutoTrigger: (Boolean) -> Unit,
    onCycleShuffleMode: () -> Unit = {},
    onSetColeShufflePreset: (ColeShufflePreset) -> Unit = {},
    onEnrichAcousticTags: () -> Unit = {},
    onResetSmartShuffleCooldowns: () -> Unit = {},
    onRequestRecordAudioPermission: () -> Unit,
    onRequestBluetoothPermissions: () -> Unit,
    onOpenBluetoothTraining: () -> Unit,
    onPushAeroDashState: () -> Unit,
    onTestAeroDashCommand: (String) -> Unit,
    onDeleteDefaultProfiles: () -> Unit,
    onRestoreFourSeats: () -> Unit,
    onScanUsbRoot: () -> Unit,
    onRefreshDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
    onSetStrictFolderOwnership: (Boolean) -> Unit = {},
    onSetAllowFullDeviceScan: (Boolean) -> Unit = {},
    onOpenSetupWizard: () -> Unit = {},
    trainingProgress: TrainingSessionProgress? = null,
    blockedCount: Int = 0,
    onSetCrossfadeSeconds: (Int) -> Unit = {},
    onSetReplayGainEnabled: (Boolean) -> Unit = {},
    onSetAmbientEdgeGlowEnabled: (Boolean) -> Unit = {},
    onOpenTasteAndTrainingManager: () -> Unit = {},
    onOpenWrappedStats: () -> Unit = {},
    onOpenDuplicateCleaner: () -> Unit = {},
    onExportBrainJson: () -> Unit = {},
    onImportBrainJson: () -> Unit = {},
    settingsUnlocked: Boolean = false,
    diagnosticLogsCount: Int = 0,
    crashCount: Int = 0,
    startupMetrics: com.example.diagnostics.StartupMetricsSnapshot = com.example.diagnostics.StartupMetricsSnapshot(),
    onSetAppLanguageCode: (String) -> Unit = {},
    onSetCarFastModeEnabled: (Boolean) -> Unit = {},
    onRequestUnlockSettings: () -> Unit = {},
    onLockSettingsNow: () -> Unit = {},
    onOpenCrashLogViewer: () -> Unit = {}
) {
    val tokens = LocalCockpitTokens.current
    val currentLang = LocalAppLanguage.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = tr("Ajustes de DashBeat", "DashBeat Settings"),
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.textPrimary,
            modifier = Modifier.padding(bottom = 2.dp)
        )

        // Language, Car Fast Mode & On-Device Diagnostics (ALWAYS UNLOCKED for quick help & troubleshooting)
        CockpitGlassCard(
            shape = RoundedCornerShape(26.dp),
            elevated = true,
            accentBorderColor = tokens.primaryAccent.copy(alpha = 0.55f)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = tokens.primaryAccent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Idioma, Rendimiento y Diagnóstico", "Language, Speed & Diagnostics"),
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = tr(
                                "Español por defecto • Inicio ${startupMetrics.firstFrameTotalMs}ms • RAM ${startupMetrics.availRamMb}/${startupMetrics.totalRamMb} MB",
                                "Spanish default • Startup ${startupMetrics.firstFrameTotalMs}ms • RAM ${startupMetrics.availRamMb}/${startupMetrics.totalRamMb} MB"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = currentLang == lang,
                            onClick = { onSetAppLanguageCode(lang.code) },
                            label = {
                                Text(
                                    text = "${lang.shortBadge} • ${lang.label}",
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.primaryAccent,
                                selectedLabelColor = Color.Black,
                                labelColor = tokens.textPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("language_chip_${lang.code}")
                        )
                    }
                }

                SettingToggleRow(
                    title = tr("Modo rápido para auto (Android 10)", "Car Fast Mode (Android 10)"),
                    subtitle = tr(
                        "Desactiva animaciones pesadas de fondo para que el estéreo responda al instante",
                        "Disables heavy backdrop animations so 4GB head units respond instantaneously"
                    ),
                    checked = settings.carFastModeEnabled,
                    onCheckedChange = onSetCarFastModeEnabled,
                    modifier = Modifier.testTag("settings_car_fast_mode_toggle")
                )

                Button(
                    onClick = onOpenCrashLogViewer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("open_crash_aero_log_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (crashCount > 0) Color(0xFFEF4444) else tokens.secondaryAccent,
                        contentColor = Color.Black
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (crashCount > 0) {
                            tr(
                                "Ver fallos y AeroDash ($crashCount fallos • $diagnosticLogsCount eventos)",
                                "Crash Log & AeroDash ($crashCount crashes • $diagnosticLogsCount events)"
                            )
                        } else {
                            tr(
                                "Ver registro de fallos y AeroDash ($diagnosticLogsCount)",
                                "Open Crash Log & AeroDash ($diagnosticLogsCount)"
                            )
                        },
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Visible PIN Lock Status Bar (protects grandfather from accidentally changing advanced settings)
        if (!settingsUnlocked) {
            LockedSettingsBanner(
                title = tr("Ajustes avanzados bloqueados", "Advanced Settings Locked"),
                subtitle = tr(
                    "Protegido con PIN para evitar cambios accidentales. Toca aquí para desbloquear.",
                    "Protected with a 4-digit PIN to prevent accidental changes. Tap to unlock."
                ),
                onUnlockClick = onRequestUnlockSettings
            )
        } else {
            SettingsUnlockedStatusBar(onLockNow = onLockSettingsNow)
        }

        if (settingsUnlocked) {
        // 0. Folder Isolation & Cabin Setup Wizard (Grouped card 0/9)
        CockpitGlassCard(
            shape = expressiveGroupedShape(0, 9, outerRadius = 28.dp, innerRadius = 10.dp),
            elevated = true,
            accentBorderColor = tokens.primaryAccent.copy(alpha = 0.55f)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = tokens.primaryAccent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Carpetas por perfil y Asistente", "Folder Ownership & Setup Wizard"),
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = tr(
                                "Mantén separada la música de cada persona en el auto",
                                "Keep each person's folders strictly separated"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }
                SettingToggleRow(
                    title = tr("Aislamiento estricto por perfil", "Strict Per-Profile Folder Isolation"),
                    subtitle = tr(
                        "Cada perfil solo ve y mezcla sus propias carpetas",
                        "Each cabin profile only sees, shuffles, and voice-searches its own folders"
                    ),
                    checked = settings.strictFolderOwnership,
                    onCheckedChange = onSetStrictFolderOwnership
                )
                SettingToggleRow(
                    title = tr("Escaneo completo del dispositivo (opcional)", "Scan Entire Device Media Library (Opt-In)"),
                    subtitle = tr(
                        "Opcional para mantener la biblioteca ordenada por carpetas",
                        "Off by default so DashBeat only plays your explicitly bound folders"
                    ),
                    checked = settings.allowFullDeviceLibraryScan,
                    onCheckedChange = onSetAllowFullDeviceScan,
                    modifier = Modifier.testTag("settings_opt_in_full_scan_toggle")
                )
                Button(
                    onClick = onOpenSetupWizard,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("settings_open_setup_wizard_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = Color(0xFF080C14)
                    )
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFF080C14), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("Abrir asistente", "Open Cabin Setup Wizard"), color = Color(0xFF080C14), fontWeight = FontWeight.Bold)
                }
            }
        }

        // 1. ColeShuffle Smart Engine & Telemetry (Grouped card 1/9)
        CockpitGlassCard(
            shape = expressiveGroupedShape(1, 9, outerRadius = 28.dp, innerRadius = 10.dp),
            elevated = true,
            accentBorderColor = tokens.secondaryAccent.copy(alpha = 0.60f)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = tokens.secondaryAccent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ColeShuffle Smart Engine",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Offline SQLite weighted queue • ${settings.shuffleMode.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = onCycleShuffleMode,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(settings.shuffleMode.shortBadge)
                    }
                }

                Text(
                    text = "ColeShuffle Driving Preset",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ColeShufflePreset.entries.forEach { preset ->
                        val icon = when (preset) {
                            ColeShufflePreset.AUTO_DRIVE -> Icons.Rounded.DirectionsCar
                            ColeShufflePreset.VIBE_LOCK -> Icons.Rounded.GraphicEq
                            ColeShufflePreset.FORGOTTEN_GEMS -> Icons.Rounded.Explore
                            ColeShufflePreset.CROWD_PLEASER -> Icons.Rounded.Groups
                        }
                        FilterChip(
                            selected = settings.coleShufflePreset == preset,
                            onClick = { onSetColeShufflePreset(preset) },
                            leadingIcon = {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(preset.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.secondaryAccent,
                                selectedLabelColor = Color(0xFF080C14),
                                selectedLeadingIconColor = Color(0xFF080C14)
                            ),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                DiagnosticLine(
                    icon = Icons.Rounded.Speed,
                    label = "Offline GPS Speed Context",
                    value = speedTelemetry.statusLabel
                )
                DiagnosticLine(
                    icon = Icons.Rounded.Psychology,
                    label = "ID3 Acoustic Metadata & Telemetry",
                    value = "$acousticTaggedCount / $totalTracksCount tracks tagged (BPM/Genre/Year) • $dislikedCount hidden"
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onEnrichAcousticTags,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("enrich_acoustic_tags_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.secondaryAccent,
                            contentColor = Color(0xFF080C14)
                        )
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Analyze ID3 Tags", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onResetSmartShuffleCooldowns,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reset_cooldowns_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset 4-Day Cooldowns")
                    }
                }
            }
        }

        // 2. ColeShuffle Brain, Training Mode, Wrapped Stats & Cleaner Tools (Grouped card 2/9)
        CockpitGlassCard(
            shape = expressiveGroupedShape(2, 9, outerRadius = 28.dp, innerRadius = 10.dp),
            elevated = true,
            accentBorderColor = tokens.primaryAccent.copy(alpha = 0.55f)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.ModelTraining, contentDescription = null, tint = tokens.primaryAccent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Taste Training, Stats & Cleaner",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        val trainText = if (trainingProgress != null && trainingProgress.totalTracks > 0) {
                            "Training ${trainingProgress.reviewedCount}/${trainingProgress.totalTracks} • $blockedCount blocked"
                        } else {
                            "Sequential Training Mode • Offline JSON • $blockedCount blocked"
                        }
                        Text(
                            text = trainText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenTasteAndTrainingManager,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("settings_open_taste_manager_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.secondaryAccent,
                            contentColor = Color(0xFF080C14)
                        )
                    ) {
                        Icon(Icons.Rounded.ModelTraining, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Training & Blocklist", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenWrappedStats,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("settings_open_wrapped_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.BarChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("DashBeat Wrapped")
                    }
                    OutlinedButton(
                        onClick = onOpenDuplicateCleaner,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("settings_open_cleaner_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Duplicate & Corrupt Cleaner")
                    }
                    OutlinedButton(
                        onClick = onExportBrainJson,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export Brain JSON")
                    }
                    OutlinedButton(
                        onClick = onImportBrainJson,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import Brain JSON")
                    }
                }
            }
        }

        // 3. Bluetooth Training Studio & Multi-Action Triggers (Grouped card 3/9)
        CockpitGlassCard(
            shape = expressiveGroupedShape(3, 9, outerRadius = 28.dp, innerRadius = 10.dp),
            elevated = true,
            accentBorderColor = tokens.secondaryAccent.copy(alpha = 0.55f)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.BluetoothConnected, contentDescription = null, tint = tokens.secondaryAccent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bluetooth Training Mode & Actions",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "$bluetoothRulesCount active rule(s) • Randomized Phone Names + Static Band MACs",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }

                SettingToggleRow(
                    title = "Enable Automatic Bluetooth Triggers",
                    subtitle = "Automatically executes trained consequences when a phone or fitness band connects",
                    checked = settings.bluetoothAutoTriggerEnabled,
                    onCheckedChange = onSetBluetoothAutoTrigger
                )

                if (lastBluetoothTrigger != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.secondaryAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, tokens.secondaryAccent.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Last Fired: ${lastBluetoothTrigger.ruleName} (${lastBluetoothTrigger.deviceName})",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.secondaryAccent
                            )
                            Text(
                                text = "${lastBluetoothTrigger.matchedBy} -> ${lastBluetoothTrigger.actionsSummary}",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!hasBluetoothPermissions) {
                        OutlinedButton(
                            onClick = onRequestBluetoothPermissions,
                            modifier = Modifier.height(50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Grant Bluetooth Access")
                        }
                    }
                    Button(
                        onClick = onOpenBluetoothTraining,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("open_bluetooth_training_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.secondaryAccent,
                            contentColor = Color(0xFF080C14)
                        )
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Training Studio", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. AeroDash Car Launcher Bridge Integration (Grouped card 4/9)
        CockpitGlassCard(
            shape = expressiveGroupedShape(4, 9, outerRadius = 28.dp, innerRadius = 10.dp),
            elevated = true,
            accentBorderColor = tokens.primaryAccent.copy(alpha = 0.50f)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = tokens.primaryAccent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AeroDash Car Launcher Bridge",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Target: ${AeroDashBridge.AERODASH_PACKAGE} • Media3 + Explicit Broadcasts",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }

                DiagnosticLine(
                    icon = Icons.Rounded.SwitchAccount,
                    label = "Synced Active Profile (\"active_profile\")",
                    value = aeroDashSyncStatus.lastActiveProfile.ifBlank { "None active" }
                )
                DiagnosticLine(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "Last Broadcast Track & Count",
                    value = "${aeroDashSyncStatus.lastTrackTitle.ifBlank { "Idle / Standby" }} • ${aeroDashSyncStatus.broadcastCount} packet(s)"
                )
                DiagnosticLine(
                    icon = Icons.Rounded.Keyboard,
                    label = "Last AeroDash Command Received",
                    value = aeroDashSyncStatus.lastCommandReceived ?: "Awaiting ACTION_MUSIC_COMMAND"
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPushAeroDashState,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("aerodash_push_state_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = Color(0xFF080C14)
                        )
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Push State Now", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onTestAeroDashCommand(AeroDashBridge.CMD_REQUEST_STATE) },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Test REQUEST_STATE")
                    }
                    OutlinedButton(
                        onClick = { onTestAeroDashCommand(AeroDashBridge.CMD_PLAY_PAUSE) },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Test PLAY_PAUSE")
                    }
                }
            }
        }

        // 5. Real-Time Audio Visualizer, Gapless Crossfade, ReplayGain & DSP EQ (Grouped card 5/9)
        CockpitGlassCard(
            shape = expressiveGroupedShape(5, 9, outerRadius = 28.dp, innerRadius = 10.dp),
            elevated = true
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = tokens.primaryAccent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Real-Time Visualizer & AudioFX",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "2D FFT spectrum & waveform hooked to ExoPlayer audio session",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }

                if (!hasRecordAudioPermission) {
                    OutlinedButton(
                        onClick = onRequestRecordAudioPermission,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("grant_visualizer_permission_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Allow Live Audio Visualizer (RECORD_AUDIO)")
                    }
                }

                SettingToggleRow(
                    title = "Bass-Reactive Album Art Halo",
                    subtitle = if (visualizerFrame.isHardwareActive) "Live Android Visualizer active" else "Animates smoothly when music plays",
                    checked = settings.visualizerEnabled,
                    onCheckedChange = onSetVisualizerEnabled
                )

                Text(
                    text = "Visualizer Style",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VisualizerStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.visualizerStyle == style,
                            onClick = { onSetVisualizerStyle(style) },
                            label = { Text(style.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.primaryAccent,
                                selectedLabelColor = Color(0xFF080C14)
                            ),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = tokens.secondaryAccent)
                    Text(
                        text = "Head-Unit EQ Preset",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                }
                val eqNames = fxStatus.eqPresetNames.ifEmpty {
                    listOf("Flat", "Bass Boost", "Road Trip", "Vocal Clarity", "Late Night")
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    eqNames.forEachIndexed { idx, presetName ->
                        FilterChip(
                            selected = settings.eqPresetIndex == idx,
                            onClick = { onSetEqPreset(idx) },
                            label = { Text(presetName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.secondaryAccent,
                                selectedLabelColor = Color(0xFF080C14)
                            ),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                Text(
                    text = "Cabin Bass Boost: ${(settings.bassBoostStrength / 10f).roundToInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                Slider(
                    value = settings.bassBoostStrength.toFloat(),
                    onValueChange = { onSetBassBoost(it.roundToInt()) },
                    valueRange = 0f..1000f,
                    colors = SliderDefaults.colors(
                        thumbColor = tokens.primaryAccent,
                        activeTrackColor = tokens.primaryAccent
                    )
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = tokens.primaryAccent)
                    Text(
                        text = "Playback Speed",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { spd ->
                        val selected = kotlin.math.abs(settings.playbackSpeed - spd) < 0.05f
                        FilterChip(
                            selected = selected,
                            onClick = { onSetPlaybackSpeed(spd) },
                            label = { Text("${spd}x") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.primaryAccent,
                                selectedLabelColor = Color(0xFF080C14)
                            ),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                // [1.3] Gapless & Smooth Crossfade
                Text(
                    text = "Transition & Crossfade",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "Off (Gapless)", 2 to "2s", 4 to "4s", 6 to "6s").forEach { (sec, label) ->
                        FilterChip(
                            selected = settings.crossfadeSeconds == sec,
                            onClick = { onSetCrossfadeSeconds(sec) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.secondaryAccent,
                                selectedLabelColor = Color(0xFF080C14)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("crossfade_chip_$sec")
                        )
                    }
                }

                // [1.4] Offline ReplayGain Loudness Normalization
                SettingToggleRow(
                    title = "ReplayGain Loudness Normalization",
                    subtitle = "Balances quiet acoustic tracks and loud masters using ID3 / Vorbis / iTunes ReplayGain tags",
                    checked = settings.replayGainEnabled,
                    onCheckedChange = onSetReplayGainEnabled,
                    modifier = Modifier.testTag("settings_replaygain_toggle")
                )
            }
        }

        // 6. Ignition & Startup Behavior + Seat Defaults (Grouped card 6/9)
        CockpitGlassCard(
            shape = expressiveGroupedShape(6, 9, outerRadius = 28.dp, innerRadius = 10.dp),
            elevated = true
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Ignition, 45-Min Timer & Cabin Defaults",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                SettingToggleRow(
                    title = "Show 6s \"Who's Listening?\" on Fresh Sessions",
                    subtitle = "Skips automatically on errand stops under 45 minutes; auto-dismisses in 6s on fresh starts",
                    checked = settings.askWhoIsListeningOnStartup,
                    onCheckedChange = onSetAskStartup
                )
                SettingToggleRow(
                    title = "Auto-Play Bound Mix on Profile Tap",
                    subtitle = "Starts the seat profile's queue or folder mix immediately",
                    checked = settings.autoPlayOnProfileSelect,
                    onCheckedChange = onSetAutoPlayProfile
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDeleteDefaultProfiles,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Borrar perfiles", "Delete Default Profiles"))
                    }
                    OutlinedButton(
                        onClick = onRestoreFourSeats,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Restaurar perfiles", "Restore 3 Cabin Seats"))
                    }
                }
            }
        }
        } // end if (settingsUnlocked)

        // 7. Display, Driving Mode & Night Drive (Grouped card 7/9 — safe daily controls always available)
        CockpitGlassCard(
            shape = expressiveGroupedShape(7, 9, outerRadius = 28.dp, innerRadius = 10.dp),
            elevated = true,
            accentBorderColor = if (settings.drivingModeEnabled) tokens.primaryAccent else null
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (settings.drivingModeEnabled) Icons.Rounded.DirectionsCar else Icons.Rounded.NightlightRound,
                        contentDescription = null,
                        tint = if (settings.drivingModeEnabled) tokens.primaryAccent else tokens.secondaryAccent
                    )
                    Text(
                        text = "Driving Mode, Glass & Night Drive",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                }

                SettingToggleRow(
                    title = "Driving Mode (High-Contrast Large UI)",
                    subtitle = "Switches to pure black high-contrast borders and oversized buttons for safe visibility while in transit",
                    checked = settings.drivingModeEnabled,
                    onCheckedChange = onSetDrivingMode,
                    modifier = Modifier.testTag("settings_driving_mode_toggle")
                )

                SettingToggleRow(
                    title = "Night Drive Low-Glare Dimmer",
                    subtitle = "Dims ambient glow and deepens glass panels for tunnel & night driving",
                    checked = settings.nightDimmerEnabled,
                    onCheckedChange = onSetNightDimmer
                )

                SettingToggleRow(
                    title = "Bass-Reactive Ambient Edge Glow",
                    subtitle = "Pulses a soft dynamic accent border around the cockpit perimeter with bass beats",
                    checked = settings.ambientEdgeGlowEnabled,
                    onCheckedChange = onSetAmbientEdgeGlowEnabled,
                    modifier = Modifier.testTag("settings_ambient_edge_glow_toggle")
                )

                Text(
                    text = "GPU Glassmorphism Pipeline",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassBlurMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.glassBlurMode == mode,
                            onClick = { onSetGlassBlurMode(mode) },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.primaryAccent,
                                selectedLabelColor = Color(0xFF080C14)
                            ),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }
        }

        // 8. CarDev Manual Hardware, Steering Wheel Keys & USB Diagnostics (Grouped card 8/9 bottom cap)
        CockpitGlassCard(shape = expressiveGroupedShape(8, 9, outerRadius = 28.dp, innerRadius = 10.dp)) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = tokens.primaryAccent)
                        Text(
                            text = "Head-Unit & Hardware Telemetry",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onScanUsbRoot,
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan USB")
                        }
                        IconButton(onClick = onRefreshDiagnostics, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh telemetry", tint = tokens.textPrimary)
                        }
                    }
                }

                DiagnosticLine(
                    icon = Icons.Rounded.Shield,
                    label = "Target OS & Verified SDK_INT (Anti-Spoof)",
                    value = "${diagnostics.targetOsLabel} • API ${diagnostics.sdkInt} • ${diagnostics.manufacturerModel}"
                )
                DiagnosticLine(
                    icon = Icons.Rounded.Keyboard,
                    label = "Steering Wheel Key Monitor",
                    value = lastHardwareKeyLabel ?: "Listening for KEYCODE_MEDIA_* hardware events"
                )
                DiagnosticLine(
                    icon = Icons.Rounded.GraphicEq,
                    label = "AudioFX & Visualizer Engine",
                    value = "Session #${visualizerFrame.audioSessionId} • Visualizer ${if (visualizerFrame.isHardwareActive) "LIVE" else if (hasRecordAudioPermission) "Standby" else "Needs RECORD_AUDIO"} • Bass ${(fxStatus.bassBoostStrength / 10)}%"
                )
                DiagnosticLine(
                    icon = Icons.Rounded.Usb,
                    label = "USB Mount Status",
                    value = when (usbMountState) {
                        is UsbMountState.Mounted -> "Mounted: ${usbMountState.rootPaths.joinToString(", ")}"
                        is UsbMountState.WaitingForUsb -> usbMountState.statusText
                        is UsbMountState.LocalFallback -> usbMountState.reason
                        UsbMountState.Idle -> "Ready"
                    }
                )
                DiagnosticLine(
                    icon = Icons.Rounded.Timer,
                    label = "Fresh Session Timer (45m Threshold)",
                    value = if (elapsedSinceLastActiveMs == Long.MAX_VALUE) {
                        "First launch / Fresh session"
                    } else {
                        val mins = elapsedSinceLastActiveMs / 60_000L
                        "$mins min since last heartbeat"
                    }
                )
                DiagnosticLine(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "GPU RenderEffect Blur",
                    value = when {
                        diagnostics.spoofSuspected -> "Bypassed (Spoofed SDK Detected — Crisp Glass Active)"
                        diagnostics.hardwareBlurSupported -> "Hardware GPU Supported"
                        else -> "Crisp Tinted Glass Fallback (SDK < 31 / API 29)"
                    }
                )
                DiagnosticLine(
                    icon = Icons.Rounded.Memory,
                    label = "JVM Heap Budget (Target <= 250 MB)",
                    value = "${diagnostics.usedHeapMb} MB used / ${diagnostics.maxHeapMb} MB max"
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCockpitTokens.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DiagnosticLine(
    icon: ImageVector,
    label: String,
    value: String
) {
    val tokens = LocalCockpitTokens.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(icon, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(20.dp))
        Column {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
            Text(text = value, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
        }
    }
}
