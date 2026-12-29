package com.example.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import com.example.data.local.BluetoothAction
import com.example.data.local.BluetoothDeviceCandidate
import com.example.data.local.BluetoothDeviceKind
import com.example.data.local.BluetoothMatchMode
import com.example.data.local.BluetoothProfileDetector
import com.example.data.local.BluetoothProfileMatch
import com.example.data.local.BluetoothTriggerEvent
import com.example.data.local.BluetoothTriggerLogEntry
import com.example.data.local.BluetoothTriggerRuleEntity
import com.example.data.local.CockpitContextSnapshot
import com.example.data.local.ConditionOperator
import com.example.data.local.DashBeatRepository
import com.example.media.DeviceCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Real Android Bluetooth Classic + BLE engine built for API 29 head units & API 31+ test phones.
 * Captures both static MAC addresses (fitness bands/smartwatches/beacons) and device name/ID
 * signatures (phones with randomized MACs), and evaluates prioritized multi-consequence rules.
 */
class RealBluetoothEngine(
    private val context: Context,
    private val repository: DashBeatRepository
) : BluetoothProfileDetector {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _scanState = MutableStateFlow(BluetoothScanStateSnapshot())
    override val scanState: StateFlow<com.example.data.local.BluetoothScanState> = _scanState.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<BluetoothDeviceCandidate>>(emptyList())
    override val discoveredDevices: StateFlow<List<BluetoothDeviceCandidate>> = _discoveredDevices.asStateFlow()

    private val _triggerLog = MutableStateFlow<List<BluetoothTriggerLogEntry>>(emptyList())
    override val triggerLog: StateFlow<List<BluetoothTriggerLogEntry>> = _triggerLog.asStateFlow()

    private var scanStopJob: Job? = null
    private var scanReceiverRegistered = false
    private var bleCallback: ScanCallback? = null

    private fun BluetoothScanStateSnapshot(): com.example.data.local.BluetoothScanState {
        val bt = adapter
        return com.example.data.local.BluetoothScanState(
            isAdapterAvailable = bt != null,
            isAdapterEnabled = runCatching { bt?.isEnabled == true }.getOrDefault(false),
            hasConnectPermission = DeviceCapabilities.hasBluetoothConnectPermission(context),
            hasScanPermission = DeviceCapabilities.hasBluetoothScanPermission(context),
            isScanning = false,
            statusText = when {
                bt == null -> "No Bluetooth hardware reported"
                !DeviceCapabilities.hasBluetoothConnectPermission(context) -> "Grant Bluetooth permission to scan & pair triggers"
                runCatching { !bt.isEnabled }.getOrDefault(true) -> "Bluetooth is OFF — enable to scan devices"
                else -> "Ready for Training Scan"
            }
        )
    }

    @SuppressLint("MissingPermission")
    override fun refreshPairedDevices() {
        val bt = adapter
        val hasConnect = DeviceCapabilities.hasBluetoothConnectPermission(context)
        val hasScan = DeviceCapabilities.hasBluetoothScanPermission(context)
        val isEnabled = runCatching { bt?.isEnabled == true }.getOrDefault(false)

        _scanState.update {
            it.copy(
                isAdapterAvailable = bt != null,
                isAdapterEnabled = isEnabled,
                hasConnectPermission = hasConnect,
                hasScanPermission = hasScan,
                statusText = when {
                    bt == null -> "No Bluetooth hardware found"
                    !hasConnect -> "Tap Grant Bluetooth to read paired bands & phones"
                    !isEnabled -> "Enable Bluetooth on head unit"
                    it.isScanning -> "Scanning Classic + BLE devices..."
                    else -> "Bluetooth Ready • ${(_discoveredDevices.value).size} devices cached"
                }
            )
        }

        if (bt == null || !hasConnect || !isEnabled) return

        val merged = LinkedHashMap<String, BluetoothDeviceCandidate>()
        _discoveredDevices.value.forEach { merged[it.macAddress.ifBlank { it.deviceSignatureId }] = it }

        // 1. Read paired / bonded devices
        runCatching {
            bt.bondedDevices?.forEach { device ->
                val candidate = buildCandidate(device = device, isPaired = true, rssi = null)
                val key = candidate.macAddress.ifBlank { candidate.deviceSignatureId }
                val existing = merged[key]
                merged[key] = if (existing != null) {
                    candidate.copy(rssiDbm = existing.rssiDbm)
                } else {
                    candidate
                }
            }
        }

        // 2. Check actively connected GATT devices (smart bands / wearables)
        runCatching {
            bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT)?.forEach { device ->
                val candidate = buildCandidate(device = device, isPaired = false, rssi = null)
                    .copy(isConnectedNow = true)
                val key = candidate.macAddress.ifBlank { candidate.deviceSignatureId }
                merged[key] = candidate
            }
        }

        val sorted = merged.values.sortedWith(
            compareByDescending<BluetoothDeviceCandidate> { it.isConnectedNow }
                .thenByDescending { it.isPaired }
                .thenByDescending { it.rssiDbm ?: -999 }
                .thenBy { it.name.lowercase() }
        )
        _discoveredDevices.value = sorted
        _scanState.update {
            if (!it.isScanning) {
                it.copy(statusText = "Ready • ${sorted.size} paired/nearby devices")
            } else it
        }
    }

    private val classicScanReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device = extractBluetoothDevice(intent) ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    upsertCandidate(buildCandidate(device, isPaired = isBondedSafe(device), rssi = rssi))
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _scanState.update {
                        it.copy(
                            isScanning = false,
                            statusText = "Scan complete • ${_discoveredDevices.value.size} devices captured"
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun startTrainingScan(durationMs: Long) {
        refreshPairedDevices()
        val bt = adapter ?: return
        if (!DeviceCapabilities.hasBluetoothScanPermission(context) ||
            !DeviceCapabilities.hasBluetoothConnectPermission(context)
        ) {
            _scanState.update { it.copy(statusText = "Grant Bluetooth & Scan permissions first") }
            return
        }
        if (runCatching { !bt.isEnabled }.getOrDefault(true)) {
            _scanState.update { it.copy(statusText = "Turn Bluetooth ON to scan") }
            return
        }

        stopTrainingScan()
        _scanState.update {
            it.copy(isScanning = true, statusText = "Training Scan active (Classic BT + BLE Bands)...")
        }

        // Classic BT discovery
        runCatching {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(classicScanReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(classicScanReceiver, filter)
            }
            scanReceiverRegistered = true
            bt.cancelDiscovery()
            bt.startDiscovery()
        }.onFailure { Log.w(TAG, "Classic BT discovery failed", it) }

        // BLE scan for Smart Bands / Fitness Trackers / Beacons (static MAC + RSSI!)
        runCatching {
            val leScanner = bt.bluetoothLeScanner
            if (leScanner != null) {
                val callback = object : ScanCallback() {
                    override fun onScanResult(callbackType: Int, result: ScanResult?) {
                        val res = result ?: return
                        val device = res.device ?: return
                        val recordName = res.scanRecord?.deviceName
                        val candidate = buildCandidate(
                            device = device,
                            isPaired = isBondedSafe(device),
                            rssi = res.rssi,
                            overrideName = recordName,
                            isBleResult = true
                        )
                        upsertCandidate(candidate)
                    }

                    override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                        results?.forEach { onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, it) }
                    }
                }
                bleCallback = callback
                val settings = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build()
                leScanner.startScan(null, settings, callback)
            }
        }.onFailure { Log.w(TAG, "BLE scan failed", it) }

        scanStopJob = scope.launch {
            delay(durationMs)
            stopTrainingScan()
        }
    }

    @SuppressLint("MissingPermission")
    override fun stopTrainingScan() {
        scanStopJob?.cancel()
        scanStopJob = null

        if (scanReceiverRegistered) {
            runCatching { context.unregisterReceiver(classicScanReceiver) }
            scanReceiverRegistered = false
        }
        if (DeviceCapabilities.hasBluetoothScanPermission(context)) {
            runCatching { adapter?.cancelDiscovery() }
            bleCallback?.let { cb ->
                runCatching { adapter?.bluetoothLeScanner?.stopScan(cb) }
            }
        }
        bleCallback = null
        _scanState.update {
            it.copy(
                isScanning = false,
                statusText = "Scan finished • ${_discoveredDevices.value.size} devices captured"
            )
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun detectConnectedDriverProfile(): BluetoothProfileMatch? {
        refreshPairedDevices()
        val cal = java.util.Calendar.getInstance()
        val snapshot = CockpitContextSnapshot(
            incomingEvent = BluetoothTriggerEvent.ON_CONNECT,
            incomingDevice = null,
            isUsbMounted = false,
            isNightDimmerOn = false,
            hourOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY)
        )
        return evaluateContextTrigger(snapshot).firstOrNull()
    }

    override suspend fun evaluateContextTrigger(snapshot: CockpitContextSnapshot): List<BluetoothProfileMatch> {
        val rules = repository.getBluetoothRulesSnapshot()
            .filter { it.isEnabled }
            .sortedByDescending { it.priority }
        if (rules.isEmpty()) return emptyList()

        val matches = mutableListOf<BluetoothProfileMatch>()
        val cachedDevices = _discoveredDevices.value

        for (rule in rules) {
            val op = runCatching {
                com.example.data.local.ConditionOperator.valueOf(rule.logicOperator)
            }.getOrDefault(com.example.data.local.ConditionOperator.SINGLE)

            val primaryEvent = BluetoothTriggerEvent.fromKey(rule.triggerEvent)
            val secondaryEvent = BluetoothTriggerEvent.fromKey(rule.secondaryEvent)

            // Only evaluate rules relevant to the incoming event (or passive startup connection checks)
            val involvesIncoming = primaryEvent == snapshot.incomingEvent ||
                (op != com.example.data.local.ConditionOperator.SINGLE && secondaryEvent == snapshot.incomingEvent)
            if (!involvesIncoming) continue

            val condA = evaluateSingleCondition(
                event = primaryEvent,
                ruleDeviceName = rule.deviceName,
                ruleMac = rule.macAddress,
                ruleSigId = rule.deviceSignatureId,
                ruleMatchMode = rule.matchMode,
                minRssiDbm = rule.minRssiDbm,
                snapshot = snapshot,
                cachedDevices = cachedDevices
            )
            val condB = if (op == com.example.data.local.ConditionOperator.SINGLE) {
                false
            } else {
                val secName = rule.secondaryDeviceName.ifBlank { rule.deviceName }
                val secMac = rule.secondaryMacAddress.ifBlank { rule.macAddress }
                val secSig = rule.secondarySignatureId.ifBlank { rule.deviceSignatureId }
                evaluateSingleCondition(
                    event = secondaryEvent,
                    ruleDeviceName = secName,
                    ruleMac = secMac,
                    ruleSigId = secSig,
                    ruleMatchMode = rule.matchMode,
                    minRssiDbm = rule.minRssiDbm,
                    snapshot = snapshot,
                    cachedDevices = cachedDevices
                )
            }

            if (evaluateRuleConditions(condA, op, condB)) {
                val matchedCandidate = snapshot.incomingDevice ?: cachedDevices.firstOrNull {
                    it.isConnectedNow && matchesTargetDevice(rule.deviceName, rule.macAddress, rule.deviceSignatureId, rule.matchMode, it)
                }
                matches.add(
                    buildMatch(
                        rule = rule,
                        candidate = matchedCandidate,
                        condA = condA,
                        condB = condB,
                        operator = op,
                        triggerLabel = snapshot.incomingEvent.shortTag
                    )
                )
            }
        }
        return matches
    }

    private fun evaluateSingleCondition(
        event: BluetoothTriggerEvent,
        ruleDeviceName: String,
        ruleMac: String,
        ruleSigId: String,
        ruleMatchMode: String,
        minRssiDbm: Int,
        snapshot: CockpitContextSnapshot,
        cachedDevices: List<BluetoothDeviceCandidate>
    ): Boolean {
        return when (event) {
            BluetoothTriggerEvent.ON_CONNECT -> {
                val incomingMatch = snapshot.incomingEvent == BluetoothTriggerEvent.ON_CONNECT &&
                    snapshot.incomingDevice?.let {
                        it.isConnectedNow && matchesTargetDevice(ruleDeviceName, ruleMac, ruleSigId, ruleMatchMode, it)
                    } == true
                incomingMatch || cachedDevices.any {
                    it.isConnectedNow && matchesTargetDevice(ruleDeviceName, ruleMac, ruleSigId, ruleMatchMode, it)
                }
            }
            BluetoothTriggerEvent.ON_NEARBY_RSSI -> {
                val incomingNear = snapshot.incomingDevice?.let {
                    matchesTargetDevice(ruleDeviceName, ruleMac, ruleSigId, ruleMatchMode, it) &&
                        (it.rssiDbm == null || it.rssiDbm >= minRssiDbm)
                } == true
                incomingNear || cachedDevices.any {
                    matchesTargetDevice(ruleDeviceName, ruleMac, ruleSigId, ruleMatchMode, it) &&
                        (it.rssiDbm != null && it.rssiDbm >= minRssiDbm)
                }
            }
            BluetoothTriggerEvent.ON_DISCONNECT -> {
                snapshot.incomingEvent == BluetoothTriggerEvent.ON_DISCONNECT &&
                    snapshot.incomingDevice?.let {
                        matchesTargetDevice(ruleDeviceName, ruleMac, ruleSigId, ruleMatchMode, it)
                    } == true
            }
            BluetoothTriggerEvent.ON_IGNITION_WAKE ->
                snapshot.incomingEvent == BluetoothTriggerEvent.ON_IGNITION_WAKE
            BluetoothTriggerEvent.ON_USB_MOUNTED ->
                snapshot.isUsbMounted || snapshot.incomingEvent == BluetoothTriggerEvent.ON_USB_MOUNTED
            BluetoothTriggerEvent.ON_USB_REMOVED ->
                snapshot.incomingEvent == BluetoothTriggerEvent.ON_USB_REMOVED
            BluetoothTriggerEvent.ON_HEADLIGHTS_ON ->
                snapshot.isNightDimmerOn || snapshot.incomingEvent == BluetoothTriggerEvent.ON_HEADLIGHTS_ON
            BluetoothTriggerEvent.ON_NIGHT_TIME ->
                snapshot.hourOfDay >= 20 || snapshot.hourOfDay < 6 || snapshot.incomingEvent == BluetoothTriggerEvent.ON_NIGHT_TIME
            BluetoothTriggerEvent.ON_MORNING_COMMUTE ->
                snapshot.hourOfDay in 6..10 || snapshot.incomingEvent == BluetoothTriggerEvent.ON_MORNING_COMMUTE
            BluetoothTriggerEvent.ON_AUDIO_FOCUS_GAIN ->
                snapshot.incomingEvent == BluetoothTriggerEvent.ON_AUDIO_FOCUS_GAIN
            BluetoothTriggerEvent.ON_TRACK_SKIP_TRIPLE ->
                snapshot.incomingEvent == BluetoothTriggerEvent.ON_TRACK_SKIP_TRIPLE
            BluetoothTriggerEvent.ON_AERODASH_COMMAND ->
                snapshot.incomingEvent == BluetoothTriggerEvent.ON_AERODASH_COMMAND
        }
    }

    override fun observeIncomingDeviceConnections(): Flow<BluetoothProfileMatch> = callbackFlow {
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
        }

        val receiver = object : BroadcastReceiver() {
            @SuppressLint("MissingPermission")
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                val device = extractBluetoothDevice(intent) ?: return
                val eventType = when (action) {
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> BluetoothTriggerEvent.ON_DISCONNECT
                    BluetoothDevice.ACTION_ACL_CONNECTED -> BluetoothTriggerEvent.ON_CONNECT
                    BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED -> {
                        val state = intent.getIntExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, -1)
                        when (state) {
                            BluetoothAdapter.STATE_CONNECTED -> BluetoothTriggerEvent.ON_CONNECT
                            BluetoothAdapter.STATE_DISCONNECTED -> BluetoothTriggerEvent.ON_DISCONNECT
                            else -> return
                        }
                    }
                    else -> return
                }

                val candidate = buildCandidate(device, isPaired = isBondedSafe(device), rssi = null)
                    .copy(isConnectedNow = eventType == BluetoothTriggerEvent.ON_CONNECT)
                upsertCandidate(candidate)

                scope.launch {
                    val cal = java.util.Calendar.getInstance()
                    val results = evaluateContextTrigger(
                        CockpitContextSnapshot(
                            incomingEvent = eventType,
                            incomingDevice = candidate,
                            isUsbMounted = false,
                            isNightDimmerOn = false,
                            hourOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY)
                        )
                    )
                    results.firstOrNull()?.let { trySend(it) }
                }
            }
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(receiver, filter)
            }
        }

        awaitClose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    override fun recordTriggerExecution(entry: BluetoothTriggerLogEntry) {
        _triggerLog.update { current ->
            (listOf(entry) + current).take(25)
        }
    }

    private fun upsertCandidate(candidate: BluetoothDeviceCandidate) {
        _discoveredDevices.update { existingList ->
            val key = candidate.macAddress.ifBlank { candidate.deviceSignatureId }
            val map = LinkedHashMap<String, BluetoothDeviceCandidate>()
            existingList.forEach { map[it.macAddress.ifBlank { it.deviceSignatureId }] = it }
            val prev = map[key]
            map[key] = if (prev != null) {
                candidate.copy(
                    name = if (candidate.name.startsWith("Unknown")) prev.name else candidate.name,
                    alias = candidate.alias ?: prev.alias,
                    rssiDbm = candidate.rssiDbm ?: prev.rssiDbm,
                    isConnectedNow = candidate.isConnectedNow || prev.isConnectedNow
                )
            } else {
                candidate
            }
            map.values.sortedWith(
                compareByDescending<BluetoothDeviceCandidate> { it.isConnectedNow }
                    .thenByDescending { it.isPaired }
                    .thenByDescending { it.rssiDbm ?: -999 }
                    .thenBy { it.name.lowercase() }
            )
        }
    }

    private fun matchesTargetDevice(
        deviceName: String,
        macAddress: String,
        deviceSignatureId: String,
        matchMode: String,
        candidate: BluetoothDeviceCandidate
    ): Boolean {
        val mode = runCatching { BluetoothMatchMode.valueOf(matchMode) }
            .getOrDefault(BluetoothMatchMode.MAC_OR_NAME)
        val macMatches = macAddress.isNotBlank() &&
            macAddress.equals(candidate.macAddress, ignoreCase = true)
        val nameOrIdMatches = (deviceName.isNotBlank() &&
            (candidate.name.contains(deviceName, ignoreCase = true) ||
                candidate.alias?.contains(deviceName, ignoreCase = true) == true)) ||
            (deviceSignatureId.isNotBlank() &&
                deviceSignatureId.equals(candidate.deviceSignatureId, ignoreCase = true))

        return when (mode) {
            BluetoothMatchMode.EXACT_MAC -> macMatches
            BluetoothMatchMode.NAME_AND_DEVICE_ID -> nameOrIdMatches
            BluetoothMatchMode.MAC_OR_NAME -> macMatches || nameOrIdMatches
        }
    }

    private fun buildMatch(
        rule: BluetoothTriggerRuleEntity,
        candidate: BluetoothDeviceCandidate?,
        condA: Boolean,
        condB: Boolean,
        operator: com.example.data.local.ConditionOperator,
        triggerLabel: String
    ): BluetoothProfileMatch {
        val actions = rule.actionsCsv
            .split(',')
            .mapNotNull { raw ->
                runCatching { BluetoothAction.valueOf(raw.trim()) }.getOrNull()
            }
            .ifEmpty { listOf(BluetoothAction.SWITCH_PROFILE) }

        val deviceLabel = candidate?.name ?: rule.deviceName.ifBlank { triggerLabel }
        val modeLabel = when {
            candidate != null && rule.macAddress.equals(candidate.macAddress, ignoreCase = true) && rule.macAddress.isNotBlank() ->
                "Static MAC (${candidate.macAddress})"
            candidate != null && rule.deviceSignatureId.equals(candidate.deviceSignatureId, ignoreCase = true) ->
                "Device ID (${candidate.deviceSignatureId})"
            candidate != null -> "Device (${candidate.name})"
            else -> "Context ($triggerLabel)"
        }
        val logicSummary = "${operator.badge} [A=$condA, B=$condB]"
        return BluetoothProfileMatch(
            ruleId = rule.id,
            ruleName = rule.ruleName,
            profileId = rule.profileId,
            connectedDeviceName = deviceLabel,
            macAddress = candidate?.macAddress ?: rule.macAddress,
            matchedBy = "$modeLabel • ${operator.badge}",
            logicSummary = logicSummary,
            rssiDbm = candidate?.rssiDbm,
            actions = actions,
            targetVolumePercent = rule.targetVolumePercent,
            ttsGreetingTemplate = rule.ttsGreetingTemplate
        )
    }

    @SuppressLint("MissingPermission")
    private fun buildCandidate(
        device: BluetoothDevice,
        isPaired: Boolean,
        rssi: Int?,
        overrideName: String? = null,
        isBleResult: Boolean = false
    ): BluetoothDeviceCandidate {
        val hasPerm = DeviceCapabilities.hasBluetoothConnectPermission(context)
        val rawName = if (hasPerm) {
            runCatching { device.name }.getOrNull()
        } else null
        val resolvedName = overrideName?.takeIf { it.isNotBlank() }
            ?: rawName?.takeIf { it.isNotBlank() }
            ?: "Unknown Device (${device.address.takeLast(5)})"

        val alias = if (hasPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { device.alias }.getOrNull()
        } else {
            null
        }

        val btClass = if (hasPerm) runCatching { device.bluetoothClass }.getOrNull() else null
        val majorClass = btClass?.majorDeviceClass ?: 0
        val deviceClassInt = btClass?.deviceClass ?: 0
        val btClassHex = Integer.toHexString(deviceClassInt).uppercase().padStart(4, '0')
        val mac = device.address.orEmpty()
        val isBleOrWearable = isBleResult ||
            majorClass == BluetoothClass.Device.Major.WEARABLE ||
            resolvedName.contains("band", ignoreCase = true) ||
            resolvedName.contains("watch", ignoreCase = true) ||
            resolvedName.contains("mi ", ignoreCase = true) ||
            resolvedName.contains("garmin", ignoreCase = true) ||
            resolvedName.contains("fit", ignoreCase = true)

        val kind = when {
            isBleOrWearable -> BluetoothDeviceKind.SMART_BAND
            majorClass == BluetoothClass.Device.Major.PHONE -> BluetoothDeviceKind.PHONE
            majorClass == BluetoothClass.Device.Major.AUDIO_VIDEO -> BluetoothDeviceKind.AUDIO_HEADSET
            resolvedName.contains("tag", ignoreCase = true) || resolvedName.contains("tile", ignoreCase = true) ->
                BluetoothDeviceKind.BEACON
            else -> BluetoothDeviceKind.OTHER
        }

        val isConnected = if (hasPerm) {
            runCatching {
                val method = BluetoothDevice::class.java.getMethod("isConnected")
                method.invoke(device) as? Boolean ?: false
            }.getOrDefault(false)
        } else {
            false
        }

        // IEEE 802 locally-administered MAC bit (0x02) in the first octet indicates MAC randomization
        val isRandomizedBit = isLocallyAdministeredMac(mac)

        // Stable device signature ID useful even when phone MAC rotates
        val cleanName = (alias ?: resolvedName).trim()
        val deviceSignatureId = buildSignatureId(cleanName, btClassHex)

        return BluetoothDeviceCandidate(
            name = resolvedName,
            alias = alias,
            macAddress = mac,
            deviceSignatureId = deviceSignatureId,
            deviceKind = kind,
            isPaired = isPaired,
            isConnectedNow = isConnected,
            rssiDbm = rssi,
            isMacRandomizedHint = isRandomizedBit && kind == BluetoothDeviceKind.PHONE,
            btClassHex = btClassHex
        )
    }

    @SuppressLint("MissingPermission")
    private fun isBondedSafe(device: BluetoothDevice): Boolean {
        if (!DeviceCapabilities.hasBluetoothConnectPermission(context)) return false
        return runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
    }

    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    companion object {
        private const val TAG = "DashBeatBluetooth"

        fun isLocallyAdministeredMac(mac: String): Boolean {
            val firstOctet = mac.substringBefore(':').toIntOrNull(16) ?: return false
            return (firstOctet and 0x02) != 0
        }

        fun buildSignatureId(cleanName: String, deviceClassInt: Int): String {
            val btClassHex = Integer.toHexString(deviceClassInt).uppercase().padStart(4, '0')
            return buildSignatureId(cleanName, btClassHex)
        }

        fun buildSignatureId(cleanName: String, btClassHex: String): String {
            val sigHash = (cleanName.trim().lowercase() + ":" + btClassHex)
                .hashCode()
                .toUInt()
                .toString(16)
                .uppercase()
                .take(6)
            return "ID-$btClassHex-$sigHash"
        }

        fun evaluateRuleConditions(
            condA: Boolean,
            operator: ConditionOperator,
            condB: Boolean
        ): Boolean {
            return when (operator) {
                ConditionOperator.SINGLE -> condA
                ConditionOperator.AND -> condA && condB
                ConditionOperator.OR -> condA || condB
                ConditionOperator.EITHER -> condA xor condB
            }
        }
    }
}
