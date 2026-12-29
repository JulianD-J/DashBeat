package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.diagnostics.DiagnosticLogCategory
import com.example.diagnostics.DiagnosticLogEntry
import com.example.diagnostics.StartupMetricsSnapshot
import com.example.ui.i18n.SettingsPinGuard
import com.example.ui.i18n.tr
import com.example.ui.theme.LocalCockpitTokens

@Composable
fun LockedSettingsBanner(
    title: String,
    subtitle: String,
    onUnlockClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCockpitTokens.current
    CockpitGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("locked_settings_banner"),
        shape = RoundedCornerShape(22.dp),
        elevated = true,
        accentBorderColor = Color(0xFFF59E0B).copy(alpha = 0.72f),
        onClick = onUnlockClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFFF59E0B).copy(alpha = 0.22f),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = tr("Bloqueado con PIN", "Locked with PIN"),
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFFF59E0B).copy(alpha = 0.18f),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.65f))
            ) {
                Text(
                    text = tr("PIN", "PIN"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFBBF24),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun SettingsPinLockDialog(
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    var enteredPin by remember { mutableStateOf("") }
    var wrongPinError by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .widthIn(max = 420.dp)
                .testTag("settings_pin_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF0E1422),
            border = BorderStroke(1.4.dp, tokens.primaryAccent.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(26.dp)
                        )
                        Column {
                            Text(
                                text = tr("Ajustes protegidos", "Protected Settings"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = tr("Ingresa el PIN de 4 dígitos", "Enter the 4-digit PIN"),
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("Cerrar", "Close"),
                            tint = tokens.textPrimary
                        )
                    }
                }

                // 4-dot PIN display
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    repeat(SettingsPinGuard.PIN_LENGTH) { idx ->
                        val filled = idx < enteredPin.length
                        val dotColor = when {
                            wrongPinError -> Color(0xFFEF4444)
                            filled -> tokens.primaryAccent
                            else -> Color.White.copy(alpha = 0.18f)
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }

                if (wrongPinError) {
                    Text(
                        text = tr("PIN incorrecto. Intenta de nuevo.", "Incorrect PIN. Try again."),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFFF87171),
                        modifier = Modifier.testTag("pin_error_text")
                    )
                }

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("C", "0", "⌫")
                )

                fun handleDigit(key: String) {
                    wrongPinError = false
                    when (key) {
                        "C" -> enteredPin = ""
                        "⌫" -> if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                        else -> {
                            if (enteredPin.length < SettingsPinGuard.PIN_LENGTH) {
                                val next = enteredPin + key
                                enteredPin = next
                                if (next.length == SettingsPinGuard.PIN_LENGTH) {
                                    if (SettingsPinGuard.verify(next)) {
                                        onUnlocked()
                                    } else {
                                        wrongPinError = true
                                        enteredPin = ""
                                    }
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            row.forEach { key ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (key == "C" || key == "⌫") Color.White.copy(alpha = 0.08f) else Color(0xFF182235),
                                    border = BorderStroke(1.dp, tokens.glassBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(58.dp)
                                        .clickable { handleDigit(key) }
                                        .testTag("pin_key_$key")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (key == "⌫") {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                                contentDescription = tr("Borrar", "Backspace"),
                                                tint = tokens.textPrimary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        } else {
                                            Text(
                                                text = key,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (key == "C") Color(0xFFFBBF24) else tokens.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(tr("Cancelar", "Cancel"), color = tokens.textPrimary)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrashAndAeroLogViewerDialog(
    logs: List<DiagnosticLogEntry>,
    metrics: StartupMetricsSnapshot,
    trackCount: Int,
    onCopyReport: () -> Unit,
    onShareReport: () -> Unit,
    onClearLogs: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current
    var selectedCategory by remember { mutableStateOf<DiagnosticLogCategory?>(null) }

    val filtered = remember(logs, selectedCategory) {
        if (selectedCategory == null) logs else logs.filter { it.category == selectedCategory }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 18.dp)
                .widthIn(max = 780.dp)
                .testTag("crash_aero_log_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF0C121F),
            border = BorderStroke(1.2.dp, tokens.secondaryAccent.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = tokens.secondaryAccent,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = tr("Registro de fallos y AeroDash", "Crash Log & AeroDash Diagnostics"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = tr(
                                    "${logs.size} eventos guardados localmente (sin internet)",
                                    "${logs.size} events stored offline on this device"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("Cerrar", "Close"),
                            tint = tokens.textPrimary
                        )
                    }
                }

                // Live Startup & RAM metrics summary strip
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF141E30),
                    border = BorderStroke(1.dp, tokens.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                            Text(
                                text = tr(
                                    "Inicio: ${metrics.firstFrameTotalMs}ms (app ${metrics.appOnCreateMs}ms)",
                                    "Startup: ${metrics.firstFrameTotalMs}ms (app ${metrics.appOnCreateMs}ms)"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textPrimary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Memory, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(18.dp))
                            Text(
                                text = tr(
                                    "RAM: ${metrics.availRamMb} MB libres / ${metrics.totalRamMb} MB • $trackCount pistas",
                                    "RAM: ${metrics.availRamMb} MB free / ${metrics.totalRamMb} MB • $trackCount tracks"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textPrimary
                            )
                        }
                    }
                }

                // Category filter chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text(tr("Todos (${logs.size})", "All (${logs.size})")) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = tokens.primaryAccent,
                            selectedLabelColor = Color.Black,
                            labelColor = tokens.textPrimary
                        ),
                        modifier = Modifier.heightIn(min = 42.dp)
                    )
                    DiagnosticLogCategory.entries.forEach { cat ->
                        val count = logs.count { it.category == cat }
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text("${cat.badge} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (cat == DiagnosticLogCategory.CRASH) Color(0xFFEF4444) else tokens.secondaryAccent,
                                selectedLabelColor = Color.Black,
                                labelColor = tokens.textPrimary
                            ),
                            modifier = Modifier.heightIn(min = 42.dp)
                        )
                    }
                }

                // Actions row
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onCopyReport,
                        modifier = Modifier.height(48.dp).testTag("copy_diag_report_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Copiar reporte", "Copy Report"), color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onShareReport,
                        modifier = Modifier.height(48.dp).testTag("share_diag_report_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Compartir", "Share"), color = tokens.textPrimary)
                    }
                    OutlinedButton(
                        onClick = onClearLogs,
                        modifier = Modifier.height(48.dp).testTag("clear_diag_logs_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Limpiar", "Clear"), color = Color(0xFFF87171))
                    }
                }

                // Log list
                if (filtered.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White.copy(alpha = 0.04f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(36.dp))
                            Text(
                                text = tr("Sin errores registrados", "No events recorded"),
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 6.dp)
                    ) {
                        items(filtered, key = { it.id }) { entry ->
                            val badgeColor = when {
                                entry.category == DiagnosticLogCategory.CRASH -> Color(0xFFEF4444)
                                entry.isError -> Color(0xFFF59E0B)
                                entry.category == DiagnosticLogCategory.AERODASH -> tokens.secondaryAccent
                                else -> tokens.primaryAccent
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF141D2D),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = badgeColor.copy(alpha = 0.20f)
                                        ) {
                                            Text(
                                                text = entry.category.badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = badgeColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = entry.formattedTime(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textSecondary
                                        )
                                    }
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (entry.details.isNotBlank()) {
                                        Text(
                                            text = entry.details,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = tokens.textSecondary,
                                            maxLines = 8,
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
}

@Composable
fun SettingsUnlockedStatusBar(
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCockpitTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF10B981).copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
                Text(
                    text = tr("Ajustes avanzados desbloqueados", "Advanced settings unlocked"),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFF6EE7B7),
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                onClick = onLockNow,
                modifier = Modifier.height(44.dp).testTag("lock_settings_now_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.65f))
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(tr("Bloquear", "Lock"), color = Color(0xFF6EE7B7))
            }
        }
    }
}
