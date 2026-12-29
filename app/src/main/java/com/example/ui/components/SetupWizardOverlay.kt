package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CockpitSettings
import com.example.data.local.ColeShufflePreset
import com.example.data.local.DiscoveredFolder
import com.example.data.local.ProfileWithPlaylists
import com.example.data.local.SeatPosition
import com.example.data.local.ShuffleMode
import com.example.media.ScanProgress
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapeToken
import com.example.ui.theme.LocalCockpitTokens
import com.example.ui.theme.expressiveBouncyTap
import com.example.ui.theme.expressiveGroupedShape
import com.example.ui.theme.expressiveSpringScale
import com.example.ui.theme.profileShapeToken
import com.example.ui.theme.rememberExpressiveMorphShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupWizardOverlay(
    profiles: List<ProfileWithPlaylists>,
    activeProfileId: Long,
    discoveredFolders: List<DiscoveredFolder>,
    settings: CockpitSettings,
    scanProgress: ScanProgress,
    totalTracksCount: Int,
    onSelectProfile: (ProfileWithPlaylists) -> Unit,
    onCreateNewProfile: () -> Unit,
    onRestoreThreeSeats: () -> Unit,
    onScanUsbNow: () -> Unit,
    onScanDeviceAudio: () -> Unit,
    onPickFolderForProfile: (Long?) -> Unit,
    onCreateSampleSynths: () -> Unit,
    onAssignFolderToProfile: (DiscoveredFolder, Long) -> Unit,
    onToggleFolderOwner: (DiscoveredFolder, Long) -> Unit = { _, _ -> },
    onUnassignFolder: (DiscoveredFolder) -> Unit,
    onToggleStrictIsolation: (Boolean) -> Unit,
    onSelectShuffleMode: (ShuffleMode) -> Unit,
    onSelectColeShufflePreset: (ColeShufflePreset) -> Unit,
    onSetAskStartup: (Boolean) -> Unit,
    onSetAutoPlayProfile: (Boolean) -> Unit,
    onCompleteWizard: () -> Unit,
    onSkipWizard: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    var step by remember { mutableIntStateOf(0) }
    val stepTitles = listOf("1. Cabin", "2. Folders", "3. Drive Mix", "4. Ready")
    val selectedProfile = profiles.find { it.profile.id == activeProfileId } ?: profiles.firstOrNull()

    BackHandler(enabled = true) {
        if (step > 0) step -= 1 else onSkipWizard()
    }

    val progressFraction by animateFloatAsState(
        targetValue = (step + 1) / stepTitles.size.toFloat(),
        animationSpec = ExpressiveMotion.SpatialSuperBouncy,
        label = "wizardProgress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        tokens.primaryAccent.copy(alpha = 0.24f),
                        tokens.deepBackdrop.copy(alpha = 0.97f)
                    )
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
        ) {
            val isCompact = maxWidth < 600.dp
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "DASHBEAT COCKPIT SETUP",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.secondaryAccent
                        )
                        Text(
                            text = when (step) {
                                0 -> "Cabin Seat Profiles"
                                1 -> "Assign Exclusive Folders"
                                2 -> "Shuffle & Old-File Mode"
                                else -> "Ready to Roll"
                            },
                            style = if (isCompact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                            color = tokens.textPrimary
                        )
                    }
                    TextButton(
                        onClick = onSkipWizard,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("wizard_skip_button")
                    ) {
                        Text("Skip", color = tokens.textSecondary, fontWeight = FontWeight.SemiBold)
                    }
                }

                // Step pills (morphing & bouncy)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    stepTitles.forEachIndexed { idx, label ->
                        val active = idx == step
                        val done = idx < step
                        val pillShape = rememberExpressiveMorphShape(
                            from = ExpressiveShapeToken.PILL,
                            to = ExpressiveShapeToken.COOKIE_7,
                            morphedToTarget = active,
                            label = "wizardPill_$idx"
                        )
                        Surface(
                            shape = if (active) RoundedCornerShape(18.dp) else RoundedCornerShape(50),
                            color = when {
                                active -> tokens.primaryAccent
                                done -> tokens.secondaryAccent.copy(alpha = 0.22f)
                                else -> Color.White.copy(alpha = 0.08f)
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = when {
                                    active -> tokens.primaryAccent
                                    done -> tokens.secondaryAccent
                                    else -> tokens.glassBorder
                                }
                            ),
                            modifier = Modifier
                                .height(42.dp)
                                .expressiveSpringScale(active = active, activeScale = 1.07f)
                                .clickable { step = idx }
                                .testTag("wizard_step_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (done) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = tokens.secondaryAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(pillShape)
                                            .background(if (active) Color(0xFF080C14) else tokens.textSecondary)
                                    )
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) Color(0xFF080C14) else tokens.textPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = tokens.primaryAccent,
                    trackColor = Color.White.copy(alpha = 0.14f)
                )

                // Animated Wizard Step Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AnimatedContent(
                        targetState = step,
                        transitionSpec = {
                            val forward = targetState >= initialState
                            (slideInHorizontally(animationSpec = ExpressiveMotion.PlacementSpring) { width ->
                                if (forward) width / 3 else -width / 3
                            } + scaleIn(initialScale = 0.92f, animationSpec = ExpressiveMotion.SpatialSuperBouncy) + fadeIn())
                                .togetherWith(
                                    slideOutHorizontally(animationSpec = ExpressiveMotion.PlacementSpring) { width ->
                                        if (forward) -width / 3 else width / 3
                                    } + scaleOut(targetScale = 0.94f) + fadeOut()
                                )
                        },
                        label = "wizardStepBody"
                    ) { currentStep ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            when (currentStep) {
                                0 -> WizardStepCabinProfiles(
                                    profiles = profiles,
                                    activeProfileId = activeProfileId,
                                    onSelectProfile = onSelectProfile,
                                    onRestoreThreeSeats = onRestoreThreeSeats,
                                    onCreateNewProfile = onCreateNewProfile
                                )

                                1 -> WizardStepFolderOwnership(
                                    profiles = profiles,
                                    selectedProfile = selectedProfile,
                                    discoveredFolders = discoveredFolders,
                                    strictIsolation = settings.strictFolderOwnership,
                                    allowFullDeviceLibraryScan = settings.allowFullDeviceLibraryScan,
                                    scanProgress = scanProgress,
                                    totalTracksCount = totalTracksCount,
                                    onScanUsbNow = onScanUsbNow,
                                    onScanDeviceAudio = onScanDeviceAudio,
                                    onPickFolderForProfile = onPickFolderForProfile,
                                    onCreateSampleSynths = onCreateSampleSynths,
                                    onAssignFolderToProfile = onAssignFolderToProfile,
                                    onToggleFolderOwner = onToggleFolderOwner,
                                    onUnassignFolder = onUnassignFolder,
                                    onToggleStrictIsolation = onToggleStrictIsolation
                                )

                                2 -> WizardStepDriveMix(
                                    settings = settings,
                                    onSelectShuffleMode = onSelectShuffleMode,
                                    onSelectColeShufflePreset = onSelectColeShufflePreset,
                                    onSetAskStartup = onSetAskStartup,
                                    onSetAutoPlayProfile = onSetAutoPlayProfile
                                )

                                else -> WizardStepReadySummary(
                                    profiles = profiles,
                                    activeProfileId = activeProfileId,
                                    discoveredFolders = discoveredFolders,
                                    settings = settings,
                                    totalTracksCount = totalTracksCount
                                )
                            }
                        }
                    }
                }

                // Bottom Navigation Footer
                CockpitGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    elevated = true
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val backInteraction = remember { MutableInteractionSource() }
                        if (step > 0) {
                            OutlinedButton(
                                onClick = { step -= 1 },
                                interactionSource = backInteraction,
                                modifier = Modifier
                                    .height(54.dp)
                                    .expressiveBouncyTap(backInteraction)
                                    .testTag("wizard_back_button"),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Back")
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        val nextInteraction = remember { MutableInteractionSource() }
                        if (step < stepTitles.lastIndex) {
                            Button(
                                onClick = { step += 1 },
                                interactionSource = nextInteraction,
                                modifier = Modifier
                                    .height(54.dp)
                                    .expressiveBouncyTap(nextInteraction)
                                    .testTag("wizard_next_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primaryAccent,
                                    contentColor = Color(0xFF080C14)
                                )
                            ) {
                                Text("Next: ${stepTitles[step + 1].substringAfter(". ")}", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                            }
                        } else {
                            Button(
                                onClick = onCompleteWizard,
                                interactionSource = nextInteraction,
                                modifier = Modifier
                                    .height(54.dp)
                                    .expressiveBouncyTap(nextInteraction)
                                    .testTag("wizard_launch_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.secondaryAccent,
                                    contentColor = Color(0xFF080C14)
                                )
                            ) {
                                Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Launch DashBeat", fontWeight = FontWeight.Bold)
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
private fun WizardStepCabinProfiles(
    profiles: List<ProfileWithPlaylists>,
    activeProfileId: Long,
    onSelectProfile: (ProfileWithPlaylists) -> Unit,
    onRestoreThreeSeats: () -> Unit,
    onCreateNewProfile: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    CockpitGlassCard(shape = RoundedCornerShape(24.dp), elevated = true) {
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
                        text = "Who rides in the car?",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Tap your active seat profile. Each seat gets its own folders, mixes, favorites, and AeroDash voice scope.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRestoreThreeSeats,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Restore 3 Seats")
                }
                Button(
                    onClick = onCreateNewProfile,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp),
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

    profiles.forEachIndexed { index, item ->
        val prof = item.profile
        val isActive = prof.id == activeProfileId
        val accent = Color(prof.accentColorArgb)
        val seat = SeatPosition.fromKey(prof.seatPosition)
        val scale by animateFloatAsState(
            targetValue = if (isActive) 1.02f else 1f,
            animationSpec = ExpressiveMotion.SpatialSuperBouncy,
            label = "wizardProfileScale"
        )
        val avatarShape = rememberExpressiveMorphShape(
            from = profileShapeToken(prof.iconKey, prof.name),
            to = ExpressiveShapeToken.SOFT_BURST,
            morphedToTarget = isActive,
            label = "wizardAvatar_${prof.id}"
        )

        CockpitGlassCard(
            shape = expressiveGroupedShape(index, profiles.size, outerRadius = 24.dp, innerRadius = 10.dp),
            elevated = isActive,
            accentBorderColor = if (isActive) accent else accent.copy(alpha = 0.38f),
            modifier = Modifier
                .fillMaxWidth()
                .scale(scale)
                .testTag("wizard_profile_${prof.id}"),
            onClick = { onSelectProfile(item) }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(avatarShape)
                        .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.58f))))
                        .border(1.5.dp, Color.White.copy(alpha = 0.4f), avatarShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = profileIconForKey(prof.iconKey),
                        contentDescription = prof.name,
                        tint = Color(0xFF080C14),
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = prof.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${seat.shortLabel} • ${prof.tagline}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isActive) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, accent)
                    ) {
                        Text(
                            text = "ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WizardStepFolderOwnership(
    profiles: List<ProfileWithPlaylists>,
    selectedProfile: ProfileWithPlaylists?,
    discoveredFolders: List<DiscoveredFolder>,
    strictIsolation: Boolean,
    allowFullDeviceLibraryScan: Boolean,
    scanProgress: ScanProgress,
    totalTracksCount: Int,
    onScanUsbNow: () -> Unit,
    onScanDeviceAudio: () -> Unit,
    onPickFolderForProfile: (Long?) -> Unit,
    onCreateSampleSynths: () -> Unit,
    onAssignFolderToProfile: (DiscoveredFolder, Long) -> Unit,
    onToggleFolderOwner: (DiscoveredFolder, Long) -> Unit,
    onUnassignFolder: (DiscoveredFolder) -> Unit,
    onToggleStrictIsolation: (Boolean) -> Unit
) {
    val tokens = LocalCockpitTokens.current

    CockpitGlassCard(shape = RoundedCornerShape(24.dp), elevated = true) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = tokens.primaryAccent)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "One-Tap Folder Isolation",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Keep Mom & Dad's music strictly separated from JulianD's folder — zero mix-ups.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
                Switch(
                    checked = strictIsolation,
                    onCheckedChange = onToggleStrictIsolation,
                    modifier = Modifier.testTag("wizard_strict_isolation_switch")
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onPickFolderForProfile(selectedProfile?.profile?.id) },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = Color(0xFF080C14)
                    )
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = selectedProfile?.let { "Pick USB / Folder for ${it.profile.name}" } ?: "Pick USB / Folder",
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onScanUsbNow,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Usb, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan USB Drive")
                }
                if (allowFullDeviceLibraryScan) {
                    OutlinedButton(
                        onClick = onScanDeviceAudio,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.LibraryMusic, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scan Device Audio")
                    }
                }
                OutlinedButton(
                    onClick = onCreateSampleSynths,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("3 Sample Synths")
                }
            }

            if (scanProgress.isScanning) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50)),
                    color = tokens.secondaryAccent
                )
                Text(
                    text = "${scanProgress.statusText}: ${scanProgress.scannedCount} files…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.secondaryAccent
                )
            }
        }
    }

    if (discoveredFolders.isEmpty()) {
        CockpitGlassCard(shape = RoundedCornerShape(22.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = tokens.textSecondary, modifier = Modifier.size(36.dp))
                Text(
                    text = if (totalTracksCount == 0) "No folders indexed yet" else "All tracks are in root storage",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Plug in your USB drive or tap \"Pick USB / Folder\" above to browse JulianD's or Mom & Dad's folders.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
            }
        }
    } else {
        discoveredFolders.forEachIndexed { index, folder ->
            val ownerAccent = folder.ownerAccentColorArgb?.let { Color(it) } ?: tokens.glassBorder
            val hasOwners = folder.ownerProfileIds.isNotEmpty()
            CockpitGlassCard(
                shape = expressiveGroupedShape(index, discoveredFolders.size, outerRadius = 22.dp, innerRadius = 10.dp),
                elevated = hasOwners,
                accentBorderColor = ownerAccent,
                modifier = Modifier.fillMaxWidth()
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = if (hasOwners) ownerAccent else tokens.primaryAccent)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${folder.trackCount} tracks • ${folder.ownerProfileName?.let { "Only: $it" } ?: "Shared / Unassigned"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        profiles.forEach { pwp ->
                            val prof = pwp.profile
                            val owned = prof.id in folder.ownerProfileIds
                            val pColor = Color(prof.accentColorArgb)
                            FilterChip(
                                selected = owned,
                                onClick = { onToggleFolderOwner(folder, prof.id) },
                                label = { Text(prof.name, fontWeight = if (owned) FontWeight.Bold else FontWeight.Medium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = pColor,
                                    selectedLabelColor = Color(0xFF080C14)
                                ),
                                modifier = Modifier
                                    .height(42.dp)
                                    .expressiveSpringScale(active = owned, activeScale = 1.08f)
                            )
                        }
                        FilterChip(
                            selected = !hasOwners,
                            onClick = { onUnassignFolder(folder) },
                            label = { Text("Shared") },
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WizardStepDriveMix(
    settings: CockpitSettings,
    onSelectShuffleMode: (ShuffleMode) -> Unit,
    onSelectColeShufflePreset: (ColeShufflePreset) -> Unit,
    onSetAskStartup: (Boolean) -> Unit,
    onSetAutoPlayProfile: (Boolean) -> Unit
) {
    val tokens = LocalCockpitTokens.current
    CockpitGlassCard(shape = RoundedCornerShape(24.dp), elevated = true) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = tokens.primaryAccent)
                Column {
                    Text(
                        text = "Default Shuffle & ColeShuffle",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Spotify-style 3-mode cycle: Off -> Standard -> ColeShuffle",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShuffleMode.entries.forEach { mode ->
                    val selected = settings.shuffleMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectShuffleMode(mode) },
                        label = {
                            Text(
                                text = when (mode) {
                                    ShuffleMode.OFF -> "Shuffle Off"
                                    ShuffleMode.STANDARD -> "Standard Shuffle"
                                    ShuffleMode.COLE_SHUFFLE -> "ColeShuffle"
                                },
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        leadingIcon = if (mode == ShuffleMode.COLE_SHUFFLE) {
                            { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (mode == ShuffleMode.COLE_SHUFFLE) tokens.secondaryAccent else tokens.primaryAccent,
                            selectedLabelColor = Color(0xFF080C14)
                        ),
                        modifier = Modifier
                            .height(44.dp)
                            .expressiveSpringScale(active = selected, activeScale = 1.07f)
                    )
                }
            }

            Text(
                text = "ColeShuffle Tuning Preset",
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ColeShufflePreset.entries.forEach { preset ->
                    val selected = settings.coleShufflePreset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectColeShufflePreset(preset) },
                        label = { Text(preset.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = tokens.secondaryAccent,
                            selectedLabelColor = Color(0xFF080C14)
                        ),
                        modifier = Modifier
                            .height(44.dp)
                            .expressiveSpringScale(active = selected, activeScale = 1.06f)
                    )
                }
            }
        }
    }

    CockpitGlassCard(shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = tokens.secondaryAccent)
                Column {
                    Text(
                        text = "Old & Untagged MP3 Resilience",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Enabled automatically! DashBeat cleans track filenames (e.g. \"01 - Artist - Title.mp3\"), keeps tracks without ID3 duration until playback, and groups folders cleanly without \"Unknown Artist\" clutter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Ask \"Who's Listening?\" on Startup", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                    Text("6-second non-blocking seat selector after >45 min parked", style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                }
                Switch(checked = settings.askWhoIsListeningOnStartup, onCheckedChange = onSetAskStartup)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Auto-Play on Seat Tap", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                    Text("Immediately start playing when switching driver or back-seat profile", style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                }
                Switch(checked = settings.autoPlayOnProfileSelect, onCheckedChange = onSetAutoPlayProfile)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WizardStepReadySummary(
    profiles: List<ProfileWithPlaylists>,
    activeProfileId: Long,
    discoveredFolders: List<DiscoveredFolder>,
    settings: CockpitSettings,
    totalTracksCount: Int
) {
    val tokens = LocalCockpitTokens.current
    CockpitGlassCard(
        shape = RoundedCornerShape(24.dp),
        elevated = true,
        accentBorderColor = tokens.secondaryAccent
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Cockpit Summary",
                style = MaterialTheme.typography.titleLarge,
                color = tokens.textPrimary
            )
            Text(
                text = "Isolation: ${if (settings.strictFolderOwnership) "Strict (Zero Mix-Ups)" else "Shared Library"} • Mode: ${settings.shuffleMode.name} (${settings.coleShufflePreset.label}) • $totalTracksCount total indexed tracks",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
        }
    }

    profiles.forEachIndexed { index, item ->
        val prof = item.profile
        val accent = Color(prof.accentColorArgb)
        val ownedFolders = discoveredFolders.filter { prof.id in it.ownerProfileIds }
        val ownedTrackTotal = ownedFolders.sumOf { it.trackCount }
        val isActive = prof.id == activeProfileId

        CockpitGlassCard(
            shape = expressiveGroupedShape(index, profiles.size, outerRadius = 22.dp, innerRadius = 10.dp),
            elevated = isActive,
            accentBorderColor = accent.copy(alpha = if (isActive) 0.85f else 0.40f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = profileIconForKey(prof.iconKey),
                            contentDescription = prof.name,
                            tint = Color(0xFF080C14),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = prof.name + if (isActive) " (Active)" else "",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (ownedFolders.isNotEmpty()) {
                                "${ownedFolders.size} exclusive folder(s) • $ownedTrackTotal tracks"
                            } else {
                                "No exclusive folders assigned yet (uses shared/unclaimed folders)"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }
                if (ownedFolders.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ownedFolders.forEach { folder ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "${folder.displayName} (${folder.trackCount})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
