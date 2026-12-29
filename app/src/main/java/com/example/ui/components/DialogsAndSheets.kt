package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.DiscoveredFolder
import com.example.data.local.PlaylistWithTracks
import com.example.data.local.ProfileWithPlaylists
import com.example.data.local.SeatPosition
import com.example.data.local.TrackEntity
import com.example.media.FilenameMetadataParser
import com.example.ui.PendingFolderImport
import com.example.ui.theme.LocalCockpitTokens
import com.example.ui.theme.ProfileSwatchPalette
import com.example.ui.theme.expressiveSpringScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FolderImportDialog(
    pending: PendingFolderImport,
    activeProfileName: String?,
    profiles: List<ProfileWithPlaylists> = emptyList(),
    preselectedOwnerProfileId: Long? = null,
    onConfirm: (name: String, isUsbDrive: Boolean, targetProfileIds: Set<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    var playlistName by remember(pending) { mutableStateOf(pending.suggestedName) }
    var isUsbDrive by remember(pending) { mutableStateOf(pending.isUsbLikely) }
    val initialOwnerId = remember(pending, profiles, preselectedOwnerProfileId) {
        preselectedOwnerProfileId
            ?: profiles.find {
                it.profile.name.equals(pending.suggestedName, ignoreCase = true) ||
                    (it.profile.boundFolderHint.isNotBlank() &&
                        it.profile.boundFolderHint.equals(pending.suggestedName, ignoreCase = true))
            }?.profile?.id
            ?: profiles.find { it.profile.name == activeProfileName }?.profile?.id
    }
    var selectedOwnerIds by remember(pending, preselectedOwnerProfileId) {
        mutableStateOf(listOfNotNull(initialOwnerId).toSet())
    }

    Dialog(onDismissRequest = onDismiss) {
        CockpitGlassCard(
            elevated = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (isUsbDrive) Icons.Rounded.Usb else Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(32.dp)
                    )
                    Column {
                        Text(
                            text = "Import Folder / USB Mix",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Bind folder strictly to selected user(s)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }

                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text("Folder / Mix Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_playlist_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilterChip(
                        selected = isUsbDrive,
                        onClick = { isUsbDrive = true },
                        label = { Text("USB Drive") },
                        leadingIcon = { Icon(Icons.Rounded.Usb, contentDescription = null) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    )
                    FilterChip(
                        selected = !isUsbDrive,
                        onClick = { isUsbDrive = false },
                        label = { Text("Local Folder") },
                        leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    )
                }

                if (profiles.isNotEmpty()) {
                    Text(
                        text = "Allowed User(s) Only (Tap 1 or More)",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        profiles.forEach { pwp ->
                            val prof = pwp.profile
                            val selected = prof.id in selectedOwnerIds
                            val accent = Color(prof.accentColorArgb)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedOwnerIds = if (selected) {
                                        selectedOwnerIds - prof.id
                                    } else {
                                        selectedOwnerIds + prof.id
                                    }
                                },
                                label = { Text(prof.name, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = Color(0xFF080C14)
                                ),
                                modifier = Modifier
                                    .height(44.dp)
                                    .expressiveSpringScale(active = selected, activeScale = 1.06f)
                            )
                        }
                        FilterChip(
                            selected = selectedOwnerIds.isEmpty(),
                            onClick = { selectedOwnerIds = emptySet() },
                            label = { Text("Shared / All") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White.copy(alpha = 0.20f),
                                selectedLabelColor = tokens.textPrimary
                            ),
                            modifier = Modifier.height(44.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.height(52.dp)
                    ) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onConfirm(
                                playlistName.trim().ifEmpty { pending.suggestedName },
                                isUsbDrive,
                                selectedOwnerIds
                            )
                        },
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("confirm_folder_import_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = Color(0xFF080C14)
                        )
                    ) {
                        Text("Import Mix", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditorDialog(
    editingProfile: ProfileWithPlaylists?,
    allPlaylists: List<PlaylistWithTracks>,
    discoveredFolders: List<DiscoveredFolder> = emptyList(),
    onAssignFolderToThisProfile: (DiscoveredFolder, Long) -> Unit = { _, _ -> },
    onToggleFolderForProfile: (DiscoveredFolder, Long) -> Unit = { _, _ -> },
    onUnassignFolder: (DiscoveredFolder) -> Unit = {},
    onPickNewFolderForProfile: (Long) -> Unit = {},
    onSave: (
        existingId: Long?,
        name: String,
        tagline: String,
        iconKey: String,
        accentColorArgb: Long,
        boundFolderHint: String,
        defaultPlaylistId: Long?,
        boundPlaylistIds: List<Long>,
        autoPlayOnSelect: Boolean,
        seatPosition: SeatPosition
    ) -> Unit,
    onOpenBluetoothTraining: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    var name by remember(editingProfile) { mutableStateOf(editingProfile?.profile?.name ?: "") }
    var tagline by remember(editingProfile) { mutableStateOf(editingProfile?.profile?.tagline ?: "Roadtrip Mix") }
    var boundFolderHint by remember(editingProfile) {
        mutableStateOf(editingProfile?.profile?.boundFolderHint ?: "")
    }
    var iconKey by remember(editingProfile) { mutableStateOf(editingProfile?.profile?.iconKey ?: "steering") }
    var accentArgb by remember(editingProfile) {
        mutableLongStateOf(editingProfile?.profile?.accentColorArgb ?: ProfileSwatchPalette.first())
    }
    var seatPosition by remember(editingProfile) {
        mutableStateOf(SeatPosition.fromKey(editingProfile?.profile?.seatPosition))
    }
    var autoPlayOnSelect by remember(editingProfile) {
        mutableStateOf(editingProfile?.profile?.autoPlayOnSelect ?: true)
    }
    var defaultPlaylistId by remember(editingProfile) {
        mutableStateOf(editingProfile?.profile?.defaultPlaylistId)
    }
    val selectedBoundIds = remember(editingProfile) {
        mutableStateListOf<Long>().apply {
            editingProfile?.boundPlaylists?.forEach { add(it.id) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CockpitGlassCard(
            elevated = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 620.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = if (editingProfile == null) "Create Driver Profile" else "Edit ${editingProfile.profile.name}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.textPrimary
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Driver Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )

                OutlinedTextField(
                    value = tagline,
                    onValueChange = { tagline = it },
                    label = { Text("Playful Vibe / Tagline") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = boundFolderHint,
                    onValueChange = { boundFolderHint = it },
                    label = { Text("USB Folder Name Binding (e.g. Mom, JulianD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Car Cabin Seat Position",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SeatPosition.entries.forEach { seat ->
                        val selected = seatPosition == seat
                        FilterChip(
                            selected = selected,
                            onClick = {
                                seatPosition = seat
                                if (tagline.isBlank() || tagline == "Roadtrip Mix") {
                                    tagline = "${seat.shortLabel} Seat Mix"
                                }
                            },
                            label = { Text("${seat.shortLabel} (${seat.cabinSlot})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(accentArgb).copy(alpha = 0.28f),
                                selectedLabelColor = tokens.textPrimary
                            ),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                if (editingProfile != null && discoveredFolders.isNotEmpty()) {
                    val profId = editingProfile.profile.id
                    Text(
                        text = "Owned USB / Local Folders (1-Tap Assignment)",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        discoveredFolders.forEach { folder ->
                            val isOwnedByThis = profId in folder.ownerProfileIds
                            FilterChip(
                                selected = isOwnedByThis,
                                onClick = {
                                    onToggleFolderForProfile(folder, profId)
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = {
                                    val ownerSuffix = if (!isOwnedByThis && folder.ownerProfileName != null) {
                                        " (${folder.ownerProfileName})"
                                    } else {
                                        " (${folder.trackCount})"
                                    }
                                    Text("${folder.displayName}$ownerSuffix")
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(accentArgb),
                                    selectedLabelColor = Color(0xFF080C14)
                                ),
                                modifier = Modifier
                                    .height(44.dp)
                                    .expressiveSpringScale(active = isOwnedByThis, activeScale = 1.05f)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onPickNewFolderForProfile(profId)
                            },
                            modifier = Modifier.height(44.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("+ Pick USB Folder")
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.secondaryAccent.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, tokens.secondaryAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onOpenBluetoothTraining()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            tint = tokens.secondaryAccent
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bluetooth Training & Auto-Trigger",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Bind this seat's phone or fitness band & configure multi-actions",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                        Text(
                            text = "Open",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.secondaryAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = "Avatar & Signature Accent",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    profileIconChoices.forEach { (key, label) ->
                        FilterChip(
                            selected = iconKey == key,
                            onClick = { iconKey = key },
                            label = { Text(label) },
                            leadingIcon = {
                                Icon(profileIconForKey(key), contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(accentArgb).copy(alpha = 0.28f),
                                selectedLabelColor = tokens.textPrimary
                            )
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileSwatchPalette.forEach { argb ->
                        val selected = accentArgb == argb
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.3f),
                                    shape = CircleShape
                                )
                                .clickable { accentArgb = argb },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected color",
                                    tint = Color(0xFF080C14)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Play Startup Playlist",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Immediately start music when this driver is tapped",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                    Switch(checked = autoPlayOnSelect, onCheckedChange = { autoPlayOnSelect = it })
                }

                if (allPlaylists.isNotEmpty()) {
                    Text(
                        text = "Bound Playlists (Tap button to set Startup Default)",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        allPlaylists.forEach { pwt ->
                            val pid = pwt.playlist.id
                            val isBound = pid in selectedBoundIds
                            val isDefault = defaultPlaylistId == pid
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White.copy(alpha = if (isBound) 0.08f else 0.03f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isDefault) Color(accentArgb) else tokens.glassBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isBound) {
                                            selectedBoundIds.remove(pid)
                                            if (defaultPlaylistId == pid) defaultPlaylistId = null
                                        } else {
                                            selectedBoundIds.add(pid)
                                            if (defaultPlaylistId == null) defaultPlaylistId = pid
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isBound,
                                        onCheckedChange = { checked ->
                                            if (checked && !isBound) {
                                                selectedBoundIds.add(pid)
                                                if (defaultPlaylistId == null) defaultPlaylistId = pid
                                            } else if (!checked) {
                                                selectedBoundIds.remove(pid)
                                                if (defaultPlaylistId == pid) defaultPlaylistId = null
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pwt.playlist.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = "${pwt.tracks.size} tracks",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = tokens.textSecondary
                                        )
                                    }
                                    if (isBound) {
                                        OutlinedButton(
                                            onClick = { defaultPlaylistId = pid },
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isDefault) Color(accentArgb) else tokens.glassBorder
                                            )
                                        ) {
                                            Text(
                                                text = if (isDefault) "Startup Default" else "Set Startup",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isDefault) Color(accentArgb) else tokens.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.height(52.dp)) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            onSave(
                                editingProfile?.profile?.id,
                                name.trim(),
                                tagline.trim(),
                                iconKey,
                                accentArgb,
                                boundFolderHint.trim().ifEmpty { name.trim() },
                                defaultPlaylistId,
                                selectedBoundIds.toList(),
                                autoPlayOnSelect,
                                seatPosition
                            )
                        },
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("save_profile_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(accentArgb),
                            contentColor = Color(0xFF080C14)
                        )
                    ) {
                        Text("Save Profile", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    activeProfileName: String?,
    onCreate: (name: String, description: String, bindToProfile: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var bindToProfile by remember { mutableStateOf(true) }

    Dialog(onDismissRequest = onDismiss) {
        CockpitGlassCard(elevated = true, shape = RoundedCornerShape(28.dp)) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "New Car Playlist",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_playlist_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Vibe / Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (activeProfileName != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Bind to $activeProfileName",
                            style = MaterialTheme.typography.bodyLarge,
                            color = tokens.textPrimary
                        )
                        Switch(checked = bindToProfile, onCheckedChange = { bindToProfile = it })
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, modifier = Modifier.height(52.dp)) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = name.isNotBlank(),
                        onClick = { onCreate(name.trim(), description.trim(), bindToProfile) },
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("confirm_create_playlist_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = Color(0xFF080C14)
                        )
                    ) {
                        Text("Create", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    track: TrackEntity,
    playlists: List<PlaylistWithTracks>,
    onSelectPlaylist: (PlaylistWithTracks) -> Unit,
    onCreateNewPlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    Dialog(onDismissRequest = onDismiss) {
        CockpitGlassCard(elevated = true, shape = RoundedCornerShape(28.dp)) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Add to Playlist",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                val sub = FilenameMetadataParser.formatTrackSubtitle(track)
                Text(
                    text = "${track.title} • $sub",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (playlists.isEmpty()) {
                    Text(
                        text = "No playlists yet. Create one first!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(playlists, key = { it.playlist.id }) { pwt ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, tokens.glassBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable { onSelectPlaylist(pwt) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = pwt.playlist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = "${pwt.tracks.size} tracks",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onCreateNewPlaylist, modifier = Modifier.height(52.dp)) {
                        Text("+ New Playlist")
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.height(52.dp)) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
fun QueueOverlayDialog(
    queue: List<TrackEntity>,
    currentIndex: Int,
    playlistName: String?,
    onSelectIndex: (Int) -> Unit,
    onDismiss: () -> Unit,
    likedIds: Set<Long> = emptySet(),
    favoriteIds: Set<Long> = emptySet(),
    isColeShuffleActive: Boolean = false,
    onReshuffleUpcoming: (() -> Unit)? = null,
    onRemoveIndex: ((Int) -> Unit)? = null
) {
    val tokens = LocalCockpitTokens.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CockpitGlassCard(
            elevated = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 580.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Up Next Queue",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "${playlistName ?: "Active Mix"} • ${queue.size} tracks",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (onReshuffleUpcoming != null && queue.size > 1) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isColeShuffleActive) tokens.secondaryAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isColeShuffleActive) tokens.secondaryAccent else tokens.glassBorder
                                ),
                                modifier = Modifier
                                    .height(44.dp)
                                    .clickable { onReshuffleUpcoming() }
                                    .testTag("queue_reshuffle_coleshuffle_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "Remix upcoming tracks",
                                        tint = tokens.secondaryAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isColeShuffleActive) "Remix" else "ColeShuffle",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary
                                    )
                                }
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close queue", tint = tokens.textPrimary)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(queue, key = { idx, t -> "${t.id}_$idx" }) { index, track ->
                        val active = index == currentIndex
                        val isLiked = track.id in likedIds
                        val isFav = track.id in favoriteIds
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) tokens.primaryAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f),
                            border = BorderStroke(1.dp, if (active) tokens.primaryAccent else tokens.glassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .clickable {
                                    onSelectIndex(index)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) tokens.primaryAccent else tokens.textSecondary,
                                    modifier = Modifier.width(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (active) tokens.primaryAccent else tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isLiked) {
                                            Icon(
                                                imageVector = Icons.Rounded.ThumbUp,
                                                contentDescription = "Liked",
                                                tint = Color(0xFF34D399),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        if (isFav) {
                                            Icon(
                                                imageVector = Icons.Rounded.Favorite,
                                                contentDescription = "Favourite",
                                                tint = Color(0xFFF472B6),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = FilenameMetadataParser.formatTrackSubtitle(track),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formatTrackDurationLabel(track.durationMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textSecondary
                                )
                                if (onRemoveIndex != null && !active) {
                                    IconButton(
                                        onClick = { onRemoveIndex(index) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove ${track.title} from queue",
                                            tint = tokens.textSecondary,
                                            modifier = Modifier.size(18.dp)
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
