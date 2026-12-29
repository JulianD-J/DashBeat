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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ModelTraining
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.data.local.CleanupScanResult
import com.example.data.local.DashBeatWrappedStats
import com.example.data.local.ProfileArtistPreferenceEntity
import com.example.data.local.ProfileBlockRuleEntity
import com.example.data.local.TrainingSessionProgress
import com.example.ui.theme.LocalCockpitTokens

/**
 * Resumable Sequential Training Mode, JSON Brain Export/Import, Subscribed/Muted Artists, and Unban Manager.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasteAndTrainingManagerDialog(
    profileName: String,
    trainingProgress: TrainingSessionProgress?,
    artistPreferences: List<ProfileArtistPreferenceEntity>,
    blocklistRules: List<ProfileBlockRuleEntity>,
    onStartOrResumeTraining: (preview30s: Boolean, forceRestart: Boolean) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onClearArtistPref: (scopeType: String, normalizedKey: String) -> Unit,
    onUnbanRule: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    var preview30s by remember(trainingProgress?.previewSeconds) {
        mutableStateOf((trainingProgress?.previewSeconds ?: 0) >= 30)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.glassSurfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.ModelTraining, contentDescription = null, tint = tokens.secondaryAccent)
                Text("ColeShuffle Brain • $profileName", color = tokens.textPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("taste_training_manager_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Resumable Training Mode Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = tokens.secondaryAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, tokens.secondaryAccent.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Sequential Training Mode",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Plays every track in order & remembers skips, likes, and dislikes across drives so you never restart from zero.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                        if (trainingProgress != null && trainingProgress.totalTracks > 0) {
                            val pct = (trainingProgress.completionFraction * 100f).toInt()
                            Text(
                                text = "Progress: ${trainingProgress.reviewedCount} / ${trainingProgress.totalTracks} tracks ($pct%) • 👍 ${trainingProgress.likedCount} • 👎 ${trainingProgress.dislikedCount} • ⏭ ${trainingProgress.skippedCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.primaryAccent
                            )
                            LinearProgressIndicator(
                                progress = { trainingProgress.completionFraction },
                                color = tokens.secondaryAccent,
                                trackColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        FilterChip(
                            selected = preview30s,
                            onClick = { preview30s = !preview30s },
                            label = { Text("30-Second Auto-Preview Timer") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.primaryAccent,
                                selectedLabelColor = Color.Black
                            ),
                            modifier = Modifier.height(42.dp)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onStartOrResumeTraining(preview30s, false) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("start_resume_training_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.secondaryAccent,
                                    contentColor = Color.Black
                                )
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (trainingProgress?.hasResumableProgress == true) "Resume Training" else "Start Full Order",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (trainingProgress != null && trainingProgress.totalTracks > 0) {
                                OutlinedButton(
                                    onClick = { onStartOrResumeTraining(preview30s, true) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Restart")
                                }
                            }
                        }
                    }
                }

                // 2. Portable JSON Export / Import
                Text(
                    text = "Portable Brain JSON Backup",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.primaryAccent
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportJson,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("export_brain_json_button")
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = onImportJson,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("import_brain_json_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import JSON")
                    }
                }

                // 3. Artist & Folder Preferences
                if (artistPreferences.isNotEmpty()) {
                    HorizontalDivider(color = tokens.glassBorder.copy(alpha = 0.4f))
                    Text(
                        text = "Artist & Folder Preferences (${artistPreferences.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.secondaryAccent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        artistPreferences.forEach { pref ->
                            val isBoost = pref.sentiment > 0
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isBoost) tokens.primaryAccent.copy(alpha = 0.16f) else Color(0xFFF87171).copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, if (isBoost) tokens.primaryAccent else Color(0xFFF87171))
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${if (isBoost) "★" else "✕"} ${pref.displayName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.textPrimary
                                    )
                                    IconButton(
                                        onClick = { onClearArtistPref(pref.scopeType, pref.normalizedKey) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove preference", modifier = Modifier.size(14.dp), tint = tokens.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Non-destructive Blocklist
                HorizontalDivider(color = tokens.glassBorder.copy(alpha = 0.4f))
                Text(
                    text = "Blocked Without Deleting (${blocklistRules.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFF87171)
                )
                if (blocklistRules.isEmpty()) {
                    Text(
                        text = "No songs, albums, or artists blocked in this profile.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                } else {
                    blocklistRules.forEach { rule ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.05f),
                            border = BorderStroke(1.dp, tokens.glassBorder.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rule.displayLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = rule.targetType,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textSecondary
                                    )
                                }
                                TextButton(onClick = { onUnbanRule(rule.id) }) {
                                    Text("Unban", color = tokens.primaryAccent)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = tokens.primaryAccent)
            }
        }
    )
}

/**
 * [6.1] DashBeat Wrapped: Offline listening summary per profile.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashBeatWrappedDialog(
    stats: DashBeatWrappedStats,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.glassSurfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.BarChart, contentDescription = null, tint = tokens.primaryAccent)
                Text("DashBeat Wrapped • ${stats.profileName}", color = tokens.textPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("dashbeat_wrapped_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WrappedPill("Tracks", "${stats.totalScopedTracks}", tokens.primaryAccent)
                    WrappedPill("Plays", "${stats.totalPlays}", tokens.secondaryAccent)
                    WrappedPill("Skips", "${stats.totalSkips}", Color(0xFFFBBF24))
                    WrappedPill("Completion", "${stats.completionRatePercent}%", Color(0xFF34D399))
                    WrappedPill("Likes 👍", "${stats.likedTracksCount}", Color(0xFF34D399))
                    WrappedPill("Subscribed", "${stats.subscribedArtistsCount}", tokens.primaryAccent)
                    WrappedPill("Blocked", "${stats.blockedRulesCount}", Color(0xFFF87171))
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, tokens.glassBorder.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Drive Time & Speed Context", style = MaterialTheme.typography.labelLarge, color = tokens.secondaryAccent)
                        Text(
                            text = "Morning: ${stats.morningPlays} • Afternoon: ${stats.afternoonPlays} • Night: ${stats.nightPlays}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Highway (>70 km/h) Plays: ${stats.highSpeedPlays} • Training: ${stats.trainingReviewedCount}/${stats.trainingTotalCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }

                if (stats.topFolders.isNotEmpty()) {
                    Text("Top Folders", style = MaterialTheme.typography.labelLarge, color = tokens.primaryAccent)
                    stats.topFolders.forEach { folder ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(folder.folderName, color = tokens.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${folder.playCount} plays", color = tokens.secondaryAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (stats.topTracks.isNotEmpty()) {
                    Text("Top Cabin Anthems", style = MaterialTheme.typography.labelLarge, color = tokens.primaryAccent)
                    stats.topTracks.forEachIndexed { idx, summary ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${idx + 1}. ${summary.track.title}",
                                color = tokens.textPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text("${summary.playCount}x", color = tokens.primaryAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = Color.Black)
            ) {
                Text("Awesome", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun WrappedPill(label: String, value: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
            Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
    }
}

/**
 * [6.2] Duplicate & Corrupted Track Cleaner — ALWAYS read-only scan first, explicit review checklist,
 * and requires user confirmation before modifying database or storage files.
 */
@Composable
fun DuplicateAndCorruptCleanerDialog(
    isScanning: Boolean,
    scanResult: CleanupScanResult?,
    onConfirmRemoval: (selectedIds: List<Long>, deleteDiskFiles: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    val selectedMap = remember(scanResult) {
        mutableStateMapOf<Long, Boolean>().apply {
            scanResult?.corruptedTracks?.forEach { put(it.track.id, true) }
            scanResult?.duplicateGroups?.forEach { grp ->
                grp.duplicateTracks.forEach { put(it.id, true) }
            }
        }
    }
    var deleteDiskFiles by remember(scanResult) { mutableStateOf(false) }
    val selectedIds = selectedMap.filterValues { it }.keys.toList()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.glassSurfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = tokens.primaryAccent)
                Text("Duplicate & Corrupted Cleaner", color = tokens.textPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("duplicate_cleaner_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isScanning || scanResult == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = tokens.primaryAccent)
                        Text("Running read-only library health check...", color = tokens.textPrimary)
                    }
                } else if (scanResult.totalIssueCount == 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF34D399))
                        Text(
                            text = "Scanned ${scanResult.scannedTrackCount} tracks. Library is clean — 0 duplicates and 0 corrupted files found.",
                            color = tokens.textPrimary
                        )
                    }
                } else {
                    Text(
                        text = "Read-only scan complete (${scanResult.scannedTrackCount} tracks). Review before removing anything:",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )

                    if (scanResult.corruptedTracks.isNotEmpty()) {
                        Text(
                            text = "Unreadable / Zero-Byte Tracks (${scanResult.corruptedTracks.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFF87171)
                        )
                        scanResult.corruptedTracks.forEach { issue ->
                            val checked = selectedMap[issue.track.id] == true
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFF87171).copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.40f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { selectedMap[issue.track.id] = it }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(issue.track.title, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${issue.reason} • ${issue.track.relativePath}", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                                    }
                                }
                            }
                        }
                    }

                    if (scanResult.duplicateGroups.isNotEmpty()) {
                        Text(
                            text = "Duplicate Audio Groups (${scanResult.duplicateGroups.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.secondaryAccent
                        )
                        scanResult.duplicateGroups.forEach { group ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.05f),
                                border = BorderStroke(1.dp, tokens.glassBorder.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "KEEP: ${group.keepTrack.title} (${formatAudioBadge(group.keepTrack)})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF34D399)
                                    )
                                    group.duplicateTracks.forEach { dup ->
                                        val checked = selectedMap[dup.id] == true
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { selectedMap[dup.id] = it }
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(dup.title, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${formatAudioBadge(dup)} • ${dup.relativePath}", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = tokens.glassBorder.copy(alpha = 0.4f))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFBBF24).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = deleteDiskFiles,
                                onCheckedChange = { deleteDiskFiles = it },
                                modifier = Modifier.testTag("cleaner_delete_disk_checkbox")
                            )
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Also delete selected files from USB/device storage (irreversible)",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = tokens.textSecondary)
            }
        },
        confirmButton = {
            if (!isScanning && scanResult != null && scanResult.totalIssueCount > 0) {
                Button(
                    onClick = { onConfirmRemoval(selectedIds, deleteDiskFiles) },
                    enabled = selectedIds.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF87171), contentColor = Color.Black),
                    modifier = Modifier.testTag("cleaner_confirm_button")
                ) {
                    Text("Confirm & Remove Selected (${selectedIds.size})", fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Close", color = tokens.primaryAccent)
                }
            }
        }
    )
}
