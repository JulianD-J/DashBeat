package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Watch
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.local.ActionCategory
import com.example.data.local.BluetoothAction
import com.example.data.local.BluetoothDeviceCandidate
import com.example.data.local.BluetoothDeviceKind
import com.example.data.local.BluetoothMatchMode
import com.example.data.local.BluetoothScanState
import com.example.data.local.BluetoothTriggerEvent
import com.example.data.local.BluetoothTriggerLogEntry
import com.example.data.local.BluetoothTriggerRuleEntity
import com.example.data.local.ConditionOperator
import com.example.data.local.ProfileWithPlaylists
import com.example.data.local.SeatPosition
import com.example.ui.components.CockpitGlassCard
import com.example.ui.theme.LocalCockpitTokens
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BluetoothTrainingStudioDialog(
    scanState: BluetoothScanState,
    devices: List<BluetoothDeviceCandidate>,
    rules: List<BluetoothTriggerRuleEntity>,
    triggerLog: List<BluetoothTriggerLogEntry>,
    profiles: List<ProfileWithPlaylists>,
    onRequestPermissions: () -> Unit,
    onRefreshPaired: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onSaveRule: (
        existingId: Long?,
        profileId: Long,
        ruleName: String,
        device: BluetoothDeviceCandidate?,
        manualName: String,
        manualMac: String,
        manualSigId: String,
        matchMode: BluetoothMatchMode,
        triggerEvent: BluetoothTriggerEvent,
        logicOperator: ConditionOperator,
        secondaryEvent: BluetoothTriggerEvent,
        secondaryDeviceName: String,
        secondaryMacAddress: String,
        secondarySignatureId: String,
        minRssiDbm: Int,
        priority: Int,
        actions: List<BluetoothAction>,
        targetVolumePercent: Int,
        ttsGreetingTemplate: String
    ) -> Unit,
    onToggleRuleEnabled: (BluetoothTriggerRuleEntity, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onTestFireRule: (BluetoothTriggerRuleEntity, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalCockpitTokens.current

    var selectedDevice by remember { mutableStateOf<BluetoothDeviceCandidate?>(null) }
    var editingRuleId by remember { mutableStateOf<Long?>(null) }
    var showRuleBuilder by remember { mutableStateOf(false) }

    var ruleName by remember { mutableStateOf("") }
    var manualName by remember { mutableStateOf("") }
    var manualMac by remember { mutableStateOf("") }
    var manualSigId by remember { mutableStateOf("") }
    var targetProfileId by remember(profiles) {
        mutableStateOf(profiles.firstOrNull()?.profile?.id ?: 1L)
    }
    var matchMode by remember { mutableStateOf(BluetoothMatchMode.EXACT_MAC) }
    var triggerEvent by remember { mutableStateOf(BluetoothTriggerEvent.ON_CONNECT) }
    var logicOperator by remember { mutableStateOf(ConditionOperator.SINGLE) }
    var secondaryEvent by remember { mutableStateOf(BluetoothTriggerEvent.ON_NIGHT_TIME) }
    var secondaryDeviceName by remember { mutableStateOf("") }
    var secondaryMacAddress by remember { mutableStateOf("") }
    var secondarySignatureId by remember { mutableStateOf("") }
    var lastInspectedAction by remember { mutableStateOf<BluetoothAction?>(null) }
    var minRssiDbm by remember { mutableIntStateOf(-76) }
    var priority by remember { mutableIntStateOf(80) }
    var targetVolumePercent by remember { mutableIntStateOf(70) }
    var ttsGreeting by remember { mutableStateOf("Welcome aboard {profile}. Playing your drive mix.") }
    val selectedActions = remember {
        mutableStateListOf(
            BluetoothAction.SWITCH_PROFILE,
            BluetoothAction.AUTO_PLAY_RESUME,
            BluetoothAction.DISMISS_STARTUP_OVERLAY,
            BluetoothAction.SHOW_TELEMETRY_BANNER
        )
    }

    fun startBuilderFromDevice(device: BluetoothDeviceCandidate?) {
        editingRuleId = null
        selectedDevice = device
        manualName = device?.name ?: ""
        manualMac = device?.macAddress ?: ""
        manualSigId = device?.deviceSignatureId ?: ""
        ruleName = device?.let { "${it.name} Trigger" } ?: "Cockpit Automation Rule"
        matchMode = if (device != null && !device.isMacRandomizedHint && device.deviceKind != BluetoothDeviceKind.PHONE) {
            BluetoothMatchMode.EXACT_MAC
        } else {
            BluetoothMatchMode.NAME_AND_DEVICE_ID
        }
        triggerEvent = if (device?.deviceKind == BluetoothDeviceKind.SMART_BAND || device?.deviceKind == BluetoothDeviceKind.BEACON) {
            BluetoothTriggerEvent.ON_NEARBY_RSSI
        } else {
            BluetoothTriggerEvent.ON_CONNECT
        }
        logicOperator = ConditionOperator.SINGLE
        secondaryEvent = BluetoothTriggerEvent.ON_NIGHT_TIME
        secondaryDeviceName = ""
        secondaryMacAddress = ""
        secondarySignatureId = ""
        val activeProf = profiles.find { it.profile.id == targetProfileId } ?: profiles.firstOrNull()
        targetProfileId = activeProf?.profile?.id ?: 1L
        priority = activeProf?.let { SeatPosition.fromKey(it.profile.seatPosition).defaultPriority } ?: 80
        showRuleBuilder = true
    }

    fun startBuilderFromRule(rule: BluetoothTriggerRuleEntity) {
        editingRuleId = rule.id
        selectedDevice = null
        ruleName = rule.ruleName
        manualName = rule.deviceName
        manualMac = rule.macAddress
        manualSigId = rule.deviceSignatureId
        targetProfileId = rule.profileId
        matchMode = runCatching { BluetoothMatchMode.valueOf(rule.matchMode) }.getOrDefault(BluetoothMatchMode.MAC_OR_NAME)
        triggerEvent = BluetoothTriggerEvent.fromKey(rule.triggerEvent)
        logicOperator = runCatching { ConditionOperator.valueOf(rule.logicOperator) }.getOrDefault(ConditionOperator.SINGLE)
        secondaryEvent = BluetoothTriggerEvent.fromKey(rule.secondaryEvent)
        secondaryDeviceName = rule.secondaryDeviceName
        secondaryMacAddress = rule.secondaryMacAddress
        secondarySignatureId = rule.secondarySignatureId
        minRssiDbm = rule.minRssiDbm
        priority = rule.priority
        targetVolumePercent = rule.targetVolumePercent
        ttsGreeting = rule.ttsGreetingTemplate
        selectedActions.clear()
        rule.actionsCsv.split(',').mapNotNull { runCatching { BluetoothAction.valueOf(it.trim()) }.getOrNull() }
            .forEach { selectedActions.add(it) }
        if (selectedActions.isEmpty()) selectedActions.add(BluetoothAction.SWITCH_PROFILE)
        showRuleBuilder = true
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.deepBackdrop.copy(alpha = 0.96f))
                .safeDrawingPadding()
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            CockpitGlassCard(
                elevated = true,
                shape = RoundedCornerShape(28.dp),
                accentBorderColor = tokens.secondaryAccent.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1040.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header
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
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(tokens.secondaryAccent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Radar,
                                    contentDescription = null,
                                    tint = tokens.secondaryAccent
                                )
                            }
                            Column {
                                Text(
                                    text = "Bluetooth Training Studio",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = scanState.statusText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close studio", tint = tokens.textPrimary)
                        }
                    }

                    if (scanState.isScanning) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = tokens.secondaryAccent,
                            trackColor = Color.White.copy(alpha = 0.14f)
                        )
                    }

                    // Action Bar
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!scanState.hasConnectPermission || !scanState.hasScanPermission) {
                            Button(
                                onClick = onRequestPermissions,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primaryAccent,
                                    contentColor = Color(0xFF080C14)
                                ),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Bluetooth, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Grant BT Permissions", fontWeight = FontWeight.Bold)
                            }
                        }

                        Button(
                            onClick = { if (scanState.isScanning) onStopScan() else onStartScan() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (scanState.isScanning) Color(0xFFEF4444) else tokens.secondaryAccent,
                                contentColor = Color(0xFF080C14)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("bt_training_scan_button")
                        ) {
                            Icon(
                                imageVector = if (scanState.isScanning) Icons.Rounded.Stop else Icons.Rounded.Radar,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (scanState.isScanning) "Stop Scan" else "Start Training Scan (Classic + BLE)",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = onRefreshPaired,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh Paired")
                        }

                        OutlinedButton(
                            onClick = { startBuilderFromDevice(null) },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Manual Rule")
                        }
                    }

                    // Scrollable Body
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Info note explaining randomized phone MAC vs static band MAC
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = tokens.secondaryAccent.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, tokens.secondaryAccent.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Smart Bands & Watches advertise a static MAC + BLE RSSI (use Exact MAC). Phones randomize MACs over BLE (use Name & Device ID Signature).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        // Rule Builder Panel (when opened)
                        if (showRuleBuilder) {
                            CockpitGlassCard(
                                shape = RoundedCornerShape(22.dp),
                                elevated = true,
                                accentBorderColor = tokens.primaryAccent
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (editingRuleId == null) "Train Device & Consequences" else "Edit Trained Rule",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = tokens.primaryAccent
                                        )
                                        TextButton(onClick = { showRuleBuilder = false }) { Text("Hide") }
                                    }

                                    OutlinedTextField(
                                        value = ruleName,
                                        onValueChange = { ruleName = it },
                                        label = { Text("Rule Name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = manualName,
                                            onValueChange = { manualName = it },
                                            label = { Text("Device Name / Alias") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = manualMac,
                                            onValueChange = { manualMac = it },
                                            label = { Text("MAC (Bands)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    OutlinedTextField(
                                        value = manualSigId,
                                        onValueChange = { manualSigId = it },
                                        label = { Text("Device ID / Signature (Phones w/ Randomized MAC)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    // Target Seat / Profile Picker
                                    Text(
                                        text = "Assign Seat / Profile",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.textPrimary
                                    )
                                    if (profiles.isEmpty()) {
                                        Text(
                                            text = "No profiles created yet — create a profile first!",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = tokens.textSecondary
                                        )
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            profiles.forEach { p ->
                                                val seat = SeatPosition.fromKey(p.profile.seatPosition)
                                                val selected = targetProfileId == p.profile.id
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = {
                                                        targetProfileId = p.profile.id
                                                        priority = seat.defaultPriority
                                                    },
                                                    label = {
                                                        Text("${p.profile.name} (${seat.shortLabel})")
                                                    },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = Color(p.profile.accentColorArgb),
                                                        selectedLabelColor = Color(0xFF080C14)
                                                    ),
                                                    modifier = Modifier.height(48.dp)
                                                )
                                            }
                                        }
                                    }

                                    // Match Mode
                                    Text(
                                        text = "Identity Match Mode",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.textPrimary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        BluetoothMatchMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = matchMode == mode,
                                                onClick = { matchMode = mode },
                                                label = { Text(mode.label) },
                                                modifier = Modifier.height(48.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = matchMode.hint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textSecondary
                                    )

                                    // Trigger Event Condition A
                                    Text(
                                        text = "Condition A (Primary Trigger)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.textPrimary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        BluetoothTriggerEvent.entries.forEach { ev ->
                                            FilterChip(
                                                selected = triggerEvent == ev,
                                                onClick = { triggerEvent = ev },
                                                label = { Text(ev.label) },
                                                modifier = Modifier.height(46.dp)
                                            )
                                        }
                                    }

                                    // Logic Gate Operator (SINGLE / AND / OR / EITHER)
                                    Text(
                                        text = "Logic Gate Operator",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.secondaryAccent
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ConditionOperator.entries.forEach { op ->
                                            FilterChip(
                                                selected = logicOperator == op,
                                                onClick = { logicOperator = op },
                                                label = { Text(op.label) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = tokens.secondaryAccent.copy(alpha = 0.25f),
                                                    selectedLabelColor = tokens.secondaryAccent
                                                ),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("logic_op_${op.name.lowercase()}")
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${logicOperator.badge}: ${logicOperator.description}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textSecondary
                                    )

                                    if (logicOperator != ConditionOperator.SINGLE) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = tokens.secondaryAccent.copy(alpha = 0.08f),
                                            border = BorderStroke(1.dp, tokens.secondaryAccent.copy(alpha = 0.35f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = "Condition B (Secondary Condition)",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = tokens.secondaryAccent
                                                )
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    BluetoothTriggerEvent.entries.forEach { ev ->
                                                        FilterChip(
                                                            selected = secondaryEvent == ev,
                                                            onClick = { secondaryEvent = ev },
                                                            label = { Text(ev.label) },
                                                            modifier = Modifier.height(44.dp)
                                                        )
                                                    }
                                                }
                                                if (secondaryEvent.requiresDevice) {
                                                    if (devices.isNotEmpty()) {
                                                        Text(
                                                            text = "Quick-Pick Condition B Device (e.g. second spouse band):",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = tokens.textSecondary
                                                        )
                                                        FlowRow(
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            devices.take(5).forEach { cand ->
                                                                FilterChip(
                                                                    selected = secondaryMacAddress == cand.macAddress && cand.macAddress.isNotBlank(),
                                                                    onClick = {
                                                                        secondaryDeviceName = cand.name
                                                                        secondaryMacAddress = cand.macAddress
                                                                        secondarySignatureId = cand.deviceSignatureId
                                                                    },
                                                                    label = { Text(cand.name) },
                                                                    modifier = Modifier.height(40.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        OutlinedTextField(
                                                            value = secondaryDeviceName,
                                                            onValueChange = { secondaryDeviceName = it },
                                                            label = { Text("2nd Device Name") },
                                                            singleLine = true,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        OutlinedTextField(
                                                            value = secondaryMacAddress,
                                                            onValueChange = { secondaryMacAddress = it },
                                                            label = { Text("2nd MAC") },
                                                            singleLine = true,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (triggerEvent == BluetoothTriggerEvent.ON_NEARBY_RSSI ||
                                        (logicOperator != ConditionOperator.SINGLE && secondaryEvent == BluetoothTriggerEvent.ON_NEARBY_RSSI)
                                    ) {
                                        Column {
                                            Text(
                                                text = "Proximity RSSI Threshold: $minRssiDbm dBm",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = tokens.secondaryAccent
                                            )
                                            Slider(
                                                value = minRssiDbm.toFloat(),
                                                onValueChange = { minRssiDbm = it.roundToInt() },
                                                valueRange = -95f..-45f,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = tokens.secondaryAccent,
                                                    activeTrackColor = tokens.secondaryAccent
                                                )
                                            )
                                        }
                                    }

                                    Column {
                                        Text(
                                            text = "Seat Priority: $priority (Mom & Dad Front=100, Back Seats=60–65)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = tokens.textPrimary
                                        )
                                        Slider(
                                            value = priority.toFloat(),
                                            onValueChange = { priority = it.roundToInt() },
                                            valueRange = 10f..100f
                                        )
                                    }

                                    // Multi-Consequence Action Picker (32 actions grouped by category!)
                                    Text(
                                        text = "Consequences = Actions to Execute (${selectedActions.size} of ${BluetoothAction.entries.size} selected)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.primaryAccent
                                    )
                                    lastInspectedAction?.let { act ->
                                        Text(
                                            text = "${act.label}: ${act.summary}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.secondaryAccent
                                        )
                                    }
                                    ActionCategory.entries.forEach { category ->
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = category.label.uppercase(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.textSecondary
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                BluetoothAction.entries.filter { it.category == category }.forEach { action ->
                                                    val checked = action in selectedActions
                                                    FilterChip(
                                                        selected = checked,
                                                        onClick = {
                                                            lastInspectedAction = action
                                                            if (checked) selectedActions.remove(action)
                                                            else selectedActions.add(action)
                                                        },
                                                        leadingIcon = if (checked) {
                                                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                                        } else null,
                                                        label = { Text(action.label) },
                                                        colors = FilterChipDefaults.filterChipColors(
                                                            selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.25f),
                                                            selectedLabelColor = tokens.primaryAccent
                                                        ),
                                                        modifier = Modifier.height(44.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (BluetoothAction.SET_MEDIA_VOLUME in selectedActions) {
                                        Column {
                                            Text(
                                                text = "Target Media Volume: $targetVolumePercent%",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = tokens.secondaryAccent
                                            )
                                            Slider(
                                                value = targetVolumePercent.toFloat(),
                                                onValueChange = { targetVolumePercent = it.roundToInt() },
                                                valueRange = 10f..100f
                                            )
                                        }
                                    }

                                    if (BluetoothAction.ANNOUNCE_TTS_GREETING in selectedActions) {
                                        OutlinedTextField(
                                            value = ttsGreeting,
                                            onValueChange = { ttsGreeting = it },
                                            label = { Text("Voice Greeting ({profile}, {seat}, {playlist}, {device})") },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { showRuleBuilder = false }) { Text("Cancel") }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        val canSaveRule = profiles.isNotEmpty() && (
                                            !triggerEvent.requiresDevice ||
                                                manualName.isNotBlank() ||
                                                manualMac.isNotBlank()
                                            )
                                        Button(
                                            enabled = canSaveRule,
                                            onClick = {
                                                onSaveRule(
                                                    editingRuleId,
                                                    targetProfileId,
                                                    ruleName,
                                                    selectedDevice,
                                                    manualName,
                                                    manualMac,
                                                    manualSigId,
                                                    matchMode,
                                                    triggerEvent,
                                                    logicOperator,
                                                    secondaryEvent,
                                                    secondaryDeviceName,
                                                    secondaryMacAddress,
                                                    secondarySignatureId,
                                                    minRssiDbm,
                                                    priority,
                                                    selectedActions.toList(),
                                                    targetVolumePercent,
                                                    ttsGreeting
                                                )
                                                showRuleBuilder = false
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.primaryAccent,
                                                contentColor = Color(0xFF080C14)
                                            ),
                                            modifier = Modifier
                                                .height(52.dp)
                                                .testTag("save_bt_rule_button")
                                        ) {
                                            Text("Save Trained Rule", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        // Discovered & Paired Bluetooth Devices
                        Text(
                            text = "Captured & Paired Devices (${devices.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )

                        if (devices.isEmpty()) {
                            CockpitGlassCard(shape = RoundedCornerShape(20.dp)) {
                                Text(
                                    text = "Tap \"Start Training Scan\" to discover nearby Smart Bands, Watches, Beacons, and Phones, or tap \"Manual Rule\" to pre-configure a trigger.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                devices.forEach { dev ->
                                    CockpitGlassCard(
                                        shape = RoundedCornerShape(20.dp),
                                        accentBorderColor = if (dev.isConnectedNow) tokens.secondaryAccent else null,
                                        onClick = { startBuilderFromDevice(dev) }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = tokens.secondaryAccent.copy(alpha = 0.16f),
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                val devIcon = when (dev.deviceKind) {
                                                    BluetoothDeviceKind.SMART_BAND -> Icons.Rounded.Watch
                                                    BluetoothDeviceKind.PHONE -> Icons.Rounded.PhoneAndroid
                                                    BluetoothDeviceKind.AUDIO_HEADSET -> Icons.Rounded.Headphones
                                                    BluetoothDeviceKind.BEACON -> Icons.Rounded.Sensors
                                                    BluetoothDeviceKind.OTHER -> Icons.Rounded.Bluetooth
                                                }
                                                Icon(
                                                    imageVector = devIcon,
                                                    contentDescription = dev.deviceKind.label,
                                                    tint = tokens.secondaryAccent,
                                                    modifier = Modifier.padding(11.dp)
                                                )
                                            }

                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = dev.name,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = tokens.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (dev.isConnectedNow) {
                                                        Surface(
                                                            shape = RoundedCornerShape(50),
                                                            color = tokens.secondaryAccent.copy(alpha = 0.22f)
                                                        ) {
                                                            Text(
                                                                text = "CONNECTED",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = tokens.secondaryAccent,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = "MAC: ${dev.macAddress} • ${dev.deviceSignatureId}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = tokens.textSecondary
                                                )
                                                Text(
                                                    text = buildString {
                                                        append(dev.deviceKind.label)
                                                        append(if (dev.isMacRandomizedHint) " • MAC Randomized (Use Name/ID)" else " • Static MAC Safe")
                                                        dev.rssiDbm?.let { append(" • $it dBm") }
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (dev.isMacRandomizedHint) tokens.primaryAccent else tokens.secondaryAccent
                                                )
                                            }

                                            Button(
                                                onClick = { startBuilderFromDevice(dev) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = tokens.primaryAccent,
                                                    contentColor = Color(0xFF080C14)
                                                ),
                                                modifier = Modifier.height(44.dp)
                                            ) {
                                                Text("Train", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Saved Trained Rules
                        Text(
                            text = "Trained Rules & Consequences (${rules.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )

                        if (rules.isEmpty()) {
                            CockpitGlassCard(shape = RoundedCornerShape(20.dp)) {
                                Text(
                                    text = "No trained Bluetooth rules yet. Tap any device above to assign a seat and build multi-action consequences.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                rules.forEach { rule ->
                                    val profile = profiles.find { it.profile.id == rule.profileId }
                                    val seat = profile?.let { SeatPosition.fromKey(it.profile.seatPosition) }
                                    val actionLabels = rule.actionsCsv.split(',')
                                        .mapNotNull { runCatching { BluetoothAction.valueOf(it.trim()).label }.getOrNull() }

                                    CockpitGlassCard(
                                        shape = RoundedCornerShape(22.dp),
                                        accentBorderColor = if (rule.isEnabled) {
                                            (profile?.profile?.accentColorArgb?.let { Color(it) } ?: tokens.primaryAccent).copy(alpha = 0.6f)
                                        } else null
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            val op = runCatching { ConditionOperator.valueOf(rule.logicOperator) }
                                                .getOrDefault(ConditionOperator.SINGLE)
                                            val primEv = BluetoothTriggerEvent.fromKey(rule.triggerEvent)
                                            val secEv = BluetoothTriggerEvent.fromKey(rule.secondaryEvent)
                                            val logicSummaryText = if (op == ConditionOperator.SINGLE) {
                                                "SINGLE [${primEv.shortTag}]"
                                            } else {
                                                val secDesc = if (secEv.requiresDevice && rule.secondaryDeviceName.isNotBlank()) {
                                                    "${secEv.shortTag}: ${rule.secondaryDeviceName}"
                                                } else secEv.shortTag
                                                "${op.label}: (${primEv.shortTag}) ${op.badge} ($secDesc)"
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = rule.ruleName,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = tokens.textPrimary
                                                    )
                                                    Text(
                                                        text = "${rule.deviceName} • ${profile?.profile?.name ?: "Profile"} (${seat?.shortLabel ?: "Seat"}) • Priority ${rule.priority}",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = tokens.textSecondary
                                                    )
                                                    Text(
                                                        text = "$logicSummaryText | Match: ${rule.matchMode} | MAC: ${rule.macAddress.ifBlank { "Any" }}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = tokens.secondaryAccent
                                                    )
                                                }
                                                Switch(
                                                    checked = rule.isEnabled,
                                                    onCheckedChange = { onToggleRuleEnabled(rule, it) }
                                                )
                                            }

                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                actionLabels.forEach { lbl ->
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = Color.White.copy(alpha = 0.08f)
                                                    ) {
                                                        Text(
                                                            text = lbl,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = tokens.textPrimary,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End,
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (op == ConditionOperator.SINGLE) {
                                                    OutlinedButton(
                                                        onClick = { onTestFireRule(rule, true, false) },
                                                        modifier = Modifier.height(42.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Test Fire")
                                                    }
                                                } else {
                                                    OutlinedButton(
                                                        onClick = { onTestFireRule(rule, true, false) },
                                                        modifier = Modifier.height(42.dp)
                                                    ) {
                                                        Text("Test A✓ B✗")
                                                    }
                                                    OutlinedButton(
                                                        onClick = { onTestFireRule(rule, true, true) },
                                                        modifier = Modifier.height(42.dp)
                                                    ) {
                                                        Text("Test A✓ B✓")
                                                    }
                                                    OutlinedButton(
                                                        onClick = { onTestFireRule(rule, false, true) },
                                                        modifier = Modifier.height(42.dp)
                                                    ) {
                                                        Text("Test A✗ B✓")
                                                    }
                                                }
                                                IconButton(onClick = { startBuilderFromRule(rule) }) {
                                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit rule", tint = tokens.textPrimary)
                                                }
                                                IconButton(onClick = { onDeleteRule(rule.id) }) {
                                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete rule", tint = tokens.textSecondary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Trigger Log
                        if (triggerLog.isNotEmpty()) {
                            Text(
                                text = "Recent Trigger Executions",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                triggerLog.take(6).forEach { entry ->
                                    CockpitGlassCard(shape = RoundedCornerShape(14.dp)) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(
                                                text = "${entry.ruleName} • ${entry.matchedBy}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = tokens.secondaryAccent
                                            )
                                            Text(
                                                text = entry.actionsSummary,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = tokens.textSecondary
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
