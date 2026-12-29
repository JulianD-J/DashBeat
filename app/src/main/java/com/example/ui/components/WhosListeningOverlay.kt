package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AirlineSeatReclineNormal
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.example.data.local.ProfileWithPlaylists
import com.example.data.local.SeatPosition
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapeToken
import com.example.ui.theme.LocalCockpitTokens
import com.example.ui.theme.profileShapeToken
import com.example.ui.theme.rememberExpressiveMorphShape
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhosListeningOverlay(
    profiles: List<ProfileWithPlaylists>,
    activeProfileId: Long,
    autoDismissSeconds: Int = 6,
    onSelectProfile: (ProfileWithPlaylists) -> Unit,
    onCreateNewProfile: () -> Unit,
    onRestoreFourSeats: () -> Unit,
    onDismissKeepPlaying: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    var secondsRemaining by remember { mutableIntStateOf(autoDismissSeconds) }
    var countdownPaused by remember { mutableStateOf(false) }

    val activeProfile = profiles.find { it.profile.id == activeProfileId } ?: profiles.firstOrNull()

    // Order profiles cleanly by Car Cabin Seat Position (Mom & Dad Front Duo -> Pilot -> Copilot -> Back Left -> Back Right -> Custom)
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

    // 6-second non-blocking auto-dismiss countdown
    LaunchedEffect(countdownPaused) {
        if (countdownPaused) return@LaunchedEffect
        secondsRemaining = autoDismissSeconds
        while (secondsRemaining > 0) {
            delay(1000L)
            secondsRemaining--
        }
        onDismissKeepPlaying()
    }

    val progress by animateFloatAsState(
        targetValue = secondsRemaining.toFloat() / autoDismissSeconds.toFloat().coerceAtLeast(1f),
        label = "autoDismissProgress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        tokens.primaryAccent.copy(alpha = 0.22f),
                        tokens.deepBackdrop.copy(alpha = 0.96f)
                    )
                )
            )
            // Tapping background scrim dismisses immediately without blocking driving
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismissKeepPlaying
            )
            .safeDrawingPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            val isNarrowPortrait = maxWidth < 580.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Responsive header: stacks cleanly on portrait phones so buttons NEVER overlap!
                if (isNarrowPortrait) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OverlayHeaderTitle(activeProfile = activeProfile, countdownPaused = countdownPaused, secondsRemaining = secondsRemaining)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    countdownPaused = true
                                    onCreateNewProfile()
                                },
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("startup_add_profile_button"),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, tokens.glassBorder)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = tokens.textPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Nuevo", color = tokens.textPrimary)
                            }
                            FilledTonalButton(
                                onClick = onDismissKeepPlaying,
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("skip_whos_listening_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = tokens.primaryAccent,
                                    contentColor = Color(0xFF080C14)
                                )
                            ) {
                                Text("Seguir escuchando (${secondsRemaining}s)", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.Rounded.Close, contentDescription = "Cerrar selector", tint = Color(0xFF080C14))
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            OverlayHeaderTitle(
                                activeProfile = activeProfile,
                                countdownPaused = countdownPaused,
                                secondsRemaining = secondsRemaining
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    countdownPaused = true
                                    onCreateNewProfile()
                                },
                                modifier = Modifier
                                    .height(60.dp)
                                    .testTag("startup_add_profile_button"),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, tokens.glassBorder)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = tokens.textPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Nuevo", color = tokens.textPrimary)
                            }
                            FilledTonalButton(
                                onClick = onDismissKeepPlaying,
                                modifier = Modifier
                                    .height(60.dp)
                                    .testTag("skip_whos_listening_button"),
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = tokens.primaryAccent,
                                    contentColor = Color(0xFF080C14)
                                )
                            ) {
                                Text("Seguir escuchando (${secondsRemaining}s)", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.Rounded.Close, contentDescription = "Cerrar selector", tint = Color(0xFF080C14))
                            }
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = tokens.primaryAccent,
                    trackColor = Color.White.copy(alpha = 0.14f)
                )

                if (orderedProfiles.isEmpty()) {
                    // Explicit empty-state if defaults were deleted
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CockpitGlassCard(
                            shape = RoundedCornerShape(26.dp),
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
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = "Sin perfiles activos",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = "Crea un perfil nuevo o restaura los perfiles de la familia.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            countdownPaused = true
                                            onRestoreFourSeats()
                                        },
                                        modifier = Modifier.height(54.dp),
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = tokens.textPrimary)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Restaurar perfiles", color = tokens.textPrimary)
                                    }
                                    Button(
                                        onClick = {
                                            countdownPaused = true
                                            onCreateNewProfile()
                                        },
                                        modifier = Modifier.height(54.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.primaryAccent,
                                            contentColor = Color(0xFF080C14)
                                        )
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color(0xFF080C14))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Crear perfil", color = Color(0xFF080C14), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val columns = if (isNarrowPortrait) 1 else 2
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("whos_listening_grid")
                    ) {
                        items(orderedProfiles, key = { it.profile.id }) { item ->
                            val isActive = item.profile.id == activeProfileId
                            val profileColor = Color(item.profile.accentColorArgb)
                            val seat = SeatPosition.fromKey(item.profile.seatPosition)
                            val defaultPlaylist = item.boundPlaylists.find { it.id == item.profile.defaultPlaylistId }
                                ?: item.boundPlaylists.firstOrNull()
                            val folderLabel = defaultPlaylist?.name
                                ?: item.profile.boundFolderHint.takeIf { it.isNotBlank() }?.let { "Folder: $it" }
                                ?: "Car Library"

                            val pulseScale by animateFloatAsState(
                                targetValue = if (isActive) 1.05f else 1f,
                                animationSpec = ExpressiveMotion.SpatialPlayful,
                                label = "profileScale"
                            )
                            val avatarShape = rememberExpressiveMorphShape(
                                from = profileShapeToken(item.profile.iconKey, item.profile.name),
                                to = ExpressiveShapeToken.SOFT_BURST,
                                morphedToTarget = isActive,
                                label = "avatarMorph_${item.profile.id}"
                            )

                            // Huge >= 120dp touch target for zero-distraction automotive tapping
                            CockpitGlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 128.dp)
                                    .animateItem(placementSpec = ExpressiveMotion.PlacementSpring)
                                    .scale(pulseScale)
                                    .testTag("startup_profile_card_${item.profile.id}"),
                                shape = RoundedCornerShape(if (isActive) 28.dp else 20.dp),
                                elevated = isActive,
                                accentBorderColor = if (isActive) profileColor else profileColor.copy(alpha = 0.45f),
                                onClick = { onSelectProfile(item) }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(58.dp)
                                                .clip(avatarShape)
                                                .background(
                                                    Brush.linearGradient(
                                                        colors = listOf(profileColor, profileColor.copy(alpha = 0.55f))
                                                    )
                                                )
                                                .border(2.dp, Color.White.copy(alpha = 0.40f), avatarShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = profileIconForKey(item.profile.iconKey),
                                                contentDescription = item.profile.name,
                                                tint = Color(0xFF080C14),
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = item.profile.name,
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    color = tokens.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (seat != SeatPosition.UNASSIGNED) {
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = profileColor.copy(alpha = 0.16f)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = if (seat == SeatPosition.FRONT_CABIN || seat == SeatPosition.PILOT) {
                                                                    Icons.Rounded.DirectionsCar
                                                                } else {
                                                                    Icons.Rounded.AirlineSeatReclineNormal
                                                                },
                                                                contentDescription = null,
                                                                tint = profileColor,
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                            Text(
                                                                text = seat.shortLabel.uppercase(),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = profileColor
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Text(
                                                text = item.profile.tagline,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = tokens.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        if (isActive) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = profileColor.copy(alpha = 0.22f),
                                                border = BorderStroke(1.dp, profileColor)
                                            ) {
                                                Text(
                                                    text = "ACTIVO",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = profileColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White.copy(alpha = 0.06f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Folder,
                                                contentDescription = null,
                                                tint = profileColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = folderLabel,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = tokens.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                contentDescription = null,
                                                tint = profileColor,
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
}

@Composable
private fun OverlayHeaderTitle(
    activeProfile: ProfileWithPlaylists?,
    countdownPaused: Boolean,
    secondsRemaining: Int
) {
    val tokens = LocalCockpitTokens.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "SELECTOR DE PERFIL • ${activeProfile?.profile?.name?.uppercase() ?: "LISTO"}",
            style = MaterialTheme.typography.labelMedium,
            color = tokens.secondaryAccent
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "¿Quién escucha hoy?",
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.textPrimary
        )
        Text(
            text = if (countdownPaused) {
                "Cuenta pausada — toca un perfil para cambiar"
            } else {
                "Continuando como ${activeProfile?.profile?.name ?: "Conductor"} en ${secondsRemaining}s"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textSecondary
        )
    }
}
