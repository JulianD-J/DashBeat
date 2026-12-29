package com.example.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class BluetoothDeviceKind(val label: String) {
    SMART_BAND("Smart Band / Watch"),
    PHONE("Phone (MAC Randomized)"),
    AUDIO_HEADSET("Headset / Earbuds"),
    BEACON("Car Tag / Beacon"),
    OTHER("Bluetooth Device")
}

enum class BluetoothMatchMode(val label: String, val hint: String) {
    EXACT_MAC("Exact MAC (Best for Bands)", "Matches static hardware MAC address — ideal for Mi Band, Garmin, watches & tags"),
    NAME_AND_DEVICE_ID("Name & Device ID (Best for Phones)", "Ignores randomized phone MACs; matches Bluetooth name, alias & class ID"),
    MAC_OR_NAME("Hybrid (MAC or Name)", "Matches either static MAC address or Bluetooth device name")
}

enum class ConditionOperator(val label: String, val badge: String, val description: String) {
    SINGLE("Single Event", "A", "Fires whenever Condition A is true"),
    AND("AND (Both A + B)", "A & B", "Fires ONLY when BOTH Condition A and Condition B are true"),
    OR("OR (A or B)", "A | B", "Fires when EITHER Condition A OR Condition B (or both) is true"),
    EITHER("EITHER (XOR Only)", "A ^ B", "Exclusive OR: fires when Condition A OR Condition B is true, NOT both")
}

enum class BluetoothTriggerEvent(
    val label: String,
    val shortTag: String,
    val requiresDevice: Boolean
) {
    ON_CONNECT("BT Device Connects", "BT Connected", true),
    ON_NEARBY_RSSI("BT Band/Beacon Nearby (RSSI)", "BT Nearby RSSI", true),
    ON_DISCONNECT("BT Device Disconnects", "BT Disconnected", true),
    ON_IGNITION_WAKE("Car Ignition / Screen Wake", "Ignition Wake", false),
    ON_USB_MOUNTED("USB Flash Drive Mounted", "USB Mounted", false),
    ON_USB_REMOVED("USB Drive Unmounted", "USB Removed", false),
    ON_HEADLIGHTS_ON("Headlights / Night Dimmer ON", "Headlights ON", false),
    ON_NIGHT_TIME("Night Drive Window (20:00–06:00)", "Night Hours", false),
    ON_MORNING_COMMUTE("Morning Commute (06:00–10:30)", "Morning Drive", false),
    ON_AUDIO_FOCUS_GAIN("Audio Focus Returned (After GPS/Reverse)", "Focus Regained", false),
    ON_TRACK_SKIP_TRIPLE("Steering Wheel Triple-Next Gesture", "3x Next Key", false),
    ON_AERODASH_COMMAND("AeroDash Launcher Wakeup Command", "AeroDash Wake", false);

    companion object {
        fun fromKey(raw: String?): BluetoothTriggerEvent {
            return entries.find { it.name.equals(raw, ignoreCase = true) } ?: ON_CONNECT
        }
    }
}

enum class ActionCategory(val label: String) {
    PROFILE("Profile & Routing"),
    PLAYBACK("Playback & Queue"),
    AUDIO_FX("EQ, Speed & Timer"),
    COCKPIT_UI("Cockpit & AeroDash")
}

enum class BluetoothAction(
    val label: String,
    val summary: String,
    val category: ActionCategory
) {
    // Profile & Routing
    SWITCH_PROFILE("Switch Driver/Seat Profile", "Activates the assigned profile & loads their queue", ActionCategory.PROFILE),
    DISMISS_STARTUP_OVERLAY("Dismiss 'Who's Listening?'", "Clears the startup overlay hands-free", ActionCategory.PROFILE),
    PLAY_BOUND_PLAYLIST("Play Startup Playlist", "Jumps straight to the profile's bound startup mix", ActionCategory.PROFILE),
    SHUFFLE_FAVORITES("Shuffle Favourites", "Shuffles & plays this profile's hearted tracks", ActionCategory.PROFILE),
    PLAY_TOP_FAVORITE("Play Top Favourite Now", "Instant-plays the newest hearted song for this seat", ActionCategory.PROFILE),
    SHUFFLE_USB_FOLDER("Shuffle Bound USB Folder", "Plays tracks from the profile's USB folder", ActionCategory.PROFILE),

    // Playback & Queue
    AUTO_PLAY_RESUME("Auto-Play / Resume", "Immediately begins or resumes audio playback", ActionCategory.PLAYBACK),
    PAUSE_PLAYBACK("Pause Music", "Cleanly pauses active playback", ActionCategory.PLAYBACK),
    SKIP_NEXT_TRACK("Skip to Next Track", "Advances to the next track in queue", ActionCategory.PLAYBACK),
    ENABLE_SHUFFLE("Enable Shuffle Mode", "Turns queue shuffle ON", ActionCategory.PLAYBACK),
    ENABLE_COLE_SHUFFLE("Enable ColeShuffle Mode", "Activates smart adaptive ColeShuffle queueing", ActionCategory.PLAYBACK),
    DISABLE_SHUFFLE("Disable Shuffle (Ordered)", "Plays tracks in clean album/folder order", ActionCategory.PLAYBACK),
    SET_REPEAT_ONE("Loop Track (Repeat One)", "Repeats the current song continuously", ActionCategory.PLAYBACK),
    RESCAN_USB_LIBRARY("Rescan Connected USB", "Refreshes tracks & folders from attached USB root", ActionCategory.PLAYBACK),

    // EQ, Speed & Timer
    SET_MEDIA_VOLUME("Set Media Volume %", "Adjusts car head-unit media stream volume", ActionCategory.AUDIO_FX),
    APPLY_EQ_BASS_BOOST("Subwoofer Bass EQ (+80%)", "Loads punchy Bass Boost EQ + 80% cabin bass", ActionCategory.AUDIO_FX),
    APPLY_EQ_VOCAL_CLARITY("Podcast / Vocal Clarity EQ", "Boosts speech clarity & reduces muddy rumble", ActionCategory.AUDIO_FX),
    APPLY_EQ_NIGHT_LOUNGE("Late Night Smooth EQ (+25%)", "Warm low-glare acoustics for sleepy passengers", ActionCategory.AUDIO_FX),
    APPLY_EQ_ROAD_TRIP("Road Trip Punch EQ (+55%)", "Balanced highway energy EQ + 55% bass boost", ActionCategory.AUDIO_FX),
    SET_SPEED_CHILL("Chill Cruise Speed (0.85x)", "Slows tempo slightly for relaxed cruising", ActionCategory.AUDIO_FX),
    SET_SPEED_NORMAL("Normal Speed (1.0x)", "Resets playback tempo to 1.0x", ActionCategory.AUDIO_FX),
    SET_SPEED_PODCAST("Fast Talk Speed (1.25x)", "Speeds up podcasts and audiobooks to 1.25x", ActionCategory.AUDIO_FX),
    START_SLEEP_TIMER_30("Start 30-Min Sleep Timer", "Auto-pauses music cleanly after 30 minutes", ActionCategory.AUDIO_FX),
    START_SLEEP_TIMER_60("Start 60-Min Roadtrip Timer", "Auto-pauses music cleanly after 60 minutes", ActionCategory.AUDIO_FX),

    // Cockpit UI, Visualizer, TTS & AeroDash
    ENABLE_NIGHT_DIMMER("Enable Night Dimmer", "Dims cockpit glow for tunnel or night driving", ActionCategory.COCKPIT_UI),
    DISABLE_NIGHT_DIMMER("Daytime Bright Mode", "Disables low-glare night dimmer", ActionCategory.COCKPIT_UI),
    FOCUS_NOW_PLAYING("Focus Now Playing Stage", "Opens the full player + real-time visualizer", ActionCategory.COCKPIT_UI),
    SET_VISUALIZER_ORBITAL("Visualizer: Orbital Halo", "Switches audio halo to Orbital Frequency Glow", ActionCategory.COCKPIT_UI),
    SET_VISUALIZER_WAVE("Visualizer: Oscilloscope Wave", "Switches audio halo to live waveform sweep", ActionCategory.COCKPIT_UI),
    SET_VISUALIZER_SPECTRUM("Visualizer: Dual Spectrum", "Switches audio halo to twin FFT spectrum bars", ActionCategory.COCKPIT_UI),
    ANNOUNCE_TTS_GREETING("Speak Voice Greeting", "Speaks custom welcome message via offline TTS", ActionCategory.COCKPIT_UI),
    SHOW_TELEMETRY_BANNER("Show Cockpit Alert", "Displays matched rule & logic badge telemetry", ActionCategory.COCKPIT_UI),
    PUSH_AERODASH_STATE("Push Live State to AeroDash", "Immediately syncs track, profile & art to launcher", ActionCategory.COCKPIT_UI)
}

data class CockpitContextSnapshot(
    val incomingEvent: BluetoothTriggerEvent,
    val incomingDevice: BluetoothDeviceCandidate? = null,
    val isUsbMounted: Boolean = false,
    val isNightDimmerOn: Boolean = false,
    val hourOfDay: Int = 12
)

data class BluetoothDeviceCandidate(
    val name: String,
    val alias: String?,
    val macAddress: String,
    val deviceSignatureId: String,
    val deviceKind: BluetoothDeviceKind,
    val isPaired: Boolean,
    val isConnectedNow: Boolean,
    val rssiDbm: Int? = null,
    val isMacRandomizedHint: Boolean = false,
    val btClassHex: String = "0000",
    val lastSeenMs: Long = System.currentTimeMillis()
)

data class BluetoothProfileRule(
    val profileId: Long,
    val deviceNameMatch: String,
    val macAddress: String? = null
)

data class BluetoothProfileMatch(
    val ruleId: Long = 0L,
    val ruleName: String = "",
    val profileId: Long,
    val connectedDeviceName: String,
    val macAddress: String?,
    val matchedBy: String = "MAC",
    val logicSummary: String = "SINGLE",
    val rssiDbm: Int? = null,
    val actions: List<BluetoothAction> = listOf(BluetoothAction.SWITCH_PROFILE),
    val targetVolumePercent: Int = 70,
    val ttsGreetingTemplate: String = "Welcome aboard {profile}."
)

data class BluetoothScanState(
    val isAdapterAvailable: Boolean = false,
    val isAdapterEnabled: Boolean = false,
    val hasConnectPermission: Boolean = false,
    val hasScanPermission: Boolean = false,
    val isScanning: Boolean = false,
    val statusText: String = "Bluetooth Ready"
)

data class BluetoothTriggerLogEntry(
    val id: Long = System.currentTimeMillis(),
    val timestampMs: Long = System.currentTimeMillis(),
    val ruleName: String,
    val deviceName: String,
    val matchedBy: String,
    val actionsSummary: String
)

interface BluetoothProfileDetector {
    val scanState: StateFlow<BluetoothScanState>
    val discoveredDevices: StateFlow<List<BluetoothDeviceCandidate>>
    val triggerLog: StateFlow<List<BluetoothTriggerLogEntry>>

    fun refreshPairedDevices()
    fun startTrainingScan(durationMs: Long = 15_000L)
    fun stopTrainingScan()
    suspend fun detectConnectedDriverProfile(): BluetoothProfileMatch?
    suspend fun evaluateContextTrigger(snapshot: CockpitContextSnapshot): List<BluetoothProfileMatch>
    fun observeIncomingDeviceConnections(): Flow<BluetoothProfileMatch>
    fun recordTriggerExecution(entry: BluetoothTriggerLogEntry)
}
