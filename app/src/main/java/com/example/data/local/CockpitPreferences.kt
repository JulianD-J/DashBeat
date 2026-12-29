package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class GlassBlurMode(val label: String) {
    AUTO("Auto (Safe GPU)"),
    HARDWARE_BLUR("Hardware Blur"),
    CRISP_TINTED("Crisp Tinted Glass (Max FPS)")
}

enum class VisualizerStyle(val label: String) {
    ORBITAL_GLOW("Orbital Bass Glow"),
    OSCILLOSCOPE_WAVE("Smooth Waveform"),
    DUAL_SPECTRUM("Dual Spectrum Halo"),
    MINIMAL_PULSE("Minimal Pulse")
}

data class CockpitSettings(
    val activeProfileId: Long = 1L,
    val askWhoIsListeningOnStartup: Boolean = true,
    val autoPlayOnProfileSelect: Boolean = true,
    val nightDimmerEnabled: Boolean = false,
    val glassBlurMode: GlassBlurMode = GlassBlurMode.AUTO,
    val visualizerEnabled: Boolean = true,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.ORBITAL_GLOW,
    val eqPresetIndex: Int = 0,
    val bassBoostStrength: Int = 350,
    val playbackSpeed: Float = 1.0f,
    val bluetoothAutoTriggerEnabled: Boolean = true,
    val lastPlayedTrackUri: String? = null,
    val lastPlayedPositionMs: Long = 0L,
    val lastPlayedPlaylistId: Long? = null,
    val shuffleEnabled: Boolean = false,
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val coleShufflePreset: ColeShufflePreset = ColeShufflePreset.AUTO_DRIVE,
    val repeatMode: Int = 0,
    val setupWizardCompleted: Boolean = false,
    val strictFolderOwnership: Boolean = true,
    val drivingModeEnabled: Boolean = false,
    val allowFullDeviceLibraryScan: Boolean = false,
    val crossfadeSeconds: Int = 0,
    val replayGainEnabled: Boolean = true,
    val ambientEdgeGlowEnabled: Boolean = true,
    val appLanguageCode: String = "es",
    val carFastModeEnabled: Boolean = (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q)
)

private val Context.cockpitDataStore: DataStore<Preferences> by preferencesDataStore(name = "dashbeat_prefs")

class CockpitPreferences(private val context: Context) {

    private object Keys {
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val ASK_STARTUP = booleanPreferencesKey("ask_whos_listening_startup")
        val AUTO_PLAY_PROFILE = booleanPreferencesKey("auto_play_profile")
        val NIGHT_DIMMER = booleanPreferencesKey("night_dimmer")
        val GLASS_BLUR_MODE = stringPreferencesKey("glass_blur_mode")
        val VISUALIZER_ENABLED = booleanPreferencesKey("visualizer_enabled")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val EQ_PRESET_INDEX = intPreferencesKey("eq_preset_index")
        val BASS_BOOST_STRENGTH = intPreferencesKey("bass_boost_strength")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val BT_AUTO_TRIGGER = booleanPreferencesKey("bt_auto_trigger")
        val LAST_TRACK_URI = stringPreferencesKey("last_track_uri")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val LAST_PLAYLIST_ID = longPreferencesKey("last_playlist_id")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val SHUFFLE_MODE = stringPreferencesKey("shuffle_mode")
        val COLE_SHUFFLE_PRESET = stringPreferencesKey("cole_shuffle_preset")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val SETUP_WIZARD_COMPLETED = booleanPreferencesKey("setup_wizard_completed")
        val STRICT_FOLDER_OWNERSHIP = booleanPreferencesKey("strict_folder_ownership")
        val DRIVING_MODE_ENABLED = booleanPreferencesKey("driving_mode_enabled")
        val ALLOW_FULL_DEVICE_SCAN = booleanPreferencesKey("allow_full_device_scan")
        val CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        val REPLAY_GAIN_ENABLED = booleanPreferencesKey("replay_gain_enabled")
        val AMBIENT_EDGE_GLOW_ENABLED = booleanPreferencesKey("ambient_edge_glow_enabled")
        val APP_LANGUAGE_CODE = stringPreferencesKey("app_language_code")
        val CAR_FAST_MODE_ENABLED = booleanPreferencesKey("car_fast_mode_enabled")
    }

    val settingsFlow: Flow<CockpitSettings> = context.cockpitDataStore.data.map { prefs ->
        val blurModeStr = prefs[Keys.GLASS_BLUR_MODE] ?: GlassBlurMode.AUTO.name
        val blurMode = runCatching { GlassBlurMode.valueOf(blurModeStr) }.getOrDefault(GlassBlurMode.AUTO)
        val vizStyleStr = prefs[Keys.VISUALIZER_STYLE] ?: VisualizerStyle.ORBITAL_GLOW.name
        val vizStyle = runCatching { VisualizerStyle.valueOf(vizStyleStr) }.getOrDefault(VisualizerStyle.ORBITAL_GLOW)
        val legacyShuffle = prefs[Keys.SHUFFLE_ENABLED] ?: false
        val shuffleMode = ShuffleMode.fromKey(prefs[Keys.SHUFFLE_MODE], legacyShuffle)
        val colePreset = ColeShufflePreset.fromKey(prefs[Keys.COLE_SHUFFLE_PRESET])
        CockpitSettings(
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: 1L,
            askWhoIsListeningOnStartup = prefs[Keys.ASK_STARTUP] ?: true,
            autoPlayOnProfileSelect = prefs[Keys.AUTO_PLAY_PROFILE] ?: true,
            nightDimmerEnabled = prefs[Keys.NIGHT_DIMMER] ?: false,
            glassBlurMode = blurMode,
            visualizerEnabled = prefs[Keys.VISUALIZER_ENABLED] ?: true,
            visualizerStyle = vizStyle,
            eqPresetIndex = prefs[Keys.EQ_PRESET_INDEX] ?: 0,
            bassBoostStrength = prefs[Keys.BASS_BOOST_STRENGTH] ?: 350,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            bluetoothAutoTriggerEnabled = prefs[Keys.BT_AUTO_TRIGGER] ?: true,
            lastPlayedTrackUri = prefs[Keys.LAST_TRACK_URI],
            lastPlayedPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            lastPlayedPlaylistId = prefs[Keys.LAST_PLAYLIST_ID],
            shuffleEnabled = shuffleMode.isEnabled,
            shuffleMode = shuffleMode,
            coleShufflePreset = colePreset,
            repeatMode = prefs[Keys.REPEAT_MODE] ?: 0,
            setupWizardCompleted = prefs[Keys.SETUP_WIZARD_COMPLETED] ?: false,
            strictFolderOwnership = prefs[Keys.STRICT_FOLDER_OWNERSHIP] ?: true,
            drivingModeEnabled = prefs[Keys.DRIVING_MODE_ENABLED] ?: false,
            allowFullDeviceLibraryScan = prefs[Keys.ALLOW_FULL_DEVICE_SCAN] ?: false,
            crossfadeSeconds = (prefs[Keys.CROSSFADE_SECONDS] ?: 0).coerceIn(0, 6),
            replayGainEnabled = prefs[Keys.REPLAY_GAIN_ENABLED] ?: true,
            ambientEdgeGlowEnabled = prefs[Keys.AMBIENT_EDGE_GLOW_ENABLED] ?: true,
            appLanguageCode = prefs[Keys.APP_LANGUAGE_CODE] ?: "es",
            carFastModeEnabled = prefs[Keys.CAR_FAST_MODE_ENABLED]
                ?: (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q)
        )
    }

    suspend fun setActiveProfileId(profileId: Long) {
        context.cockpitDataStore.edit { it[Keys.ACTIVE_PROFILE_ID] = profileId }
    }

    suspend fun setAskWhoIsListeningOnStartup(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.ASK_STARTUP] = enabled }
    }

    suspend fun setAutoPlayOnProfileSelect(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.AUTO_PLAY_PROFILE] = enabled }
    }

    suspend fun setNightDimmerEnabled(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.NIGHT_DIMMER] = enabled }
    }

    suspend fun setGlassBlurMode(mode: GlassBlurMode) {
        context.cockpitDataStore.edit { it[Keys.GLASS_BLUR_MODE] = mode.name }
    }

    suspend fun setVisualizerEnabled(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.VISUALIZER_ENABLED] = enabled }
    }

    suspend fun setVisualizerStyle(style: VisualizerStyle) {
        context.cockpitDataStore.edit { it[Keys.VISUALIZER_STYLE] = style.name }
    }

    suspend fun setEqPresetIndex(index: Int) {
        context.cockpitDataStore.edit { it[Keys.EQ_PRESET_INDEX] = index }
    }

    suspend fun setBassBoostStrength(strength: Int) {
        context.cockpitDataStore.edit { it[Keys.BASS_BOOST_STRENGTH] = strength.coerceIn(0, 1000) }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.cockpitDataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setBluetoothAutoTriggerEnabled(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.BT_AUTO_TRIGGER] = enabled }
    }

    suspend fun saveLastPlaybackState(trackUri: String?, positionMs: Long, playlistId: Long? = null) {
        context.cockpitDataStore.edit { prefs ->
            if (trackUri != null) prefs[Keys.LAST_TRACK_URI] = trackUri
            prefs[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
            if (playlistId != null) prefs[Keys.LAST_PLAYLIST_ID] = playlistId
        }
    }

    suspend fun setShuffleAndRepeat(shuffle: Boolean, repeatMode: Int) {
        val currentMode = if (shuffle) ShuffleMode.STANDARD else ShuffleMode.OFF
        setShuffleModeAndRepeat(currentMode, repeatMode)
    }

    suspend fun setShuffleModeAndRepeat(shuffleMode: ShuffleMode, repeatMode: Int) {
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.SHUFFLE_ENABLED] = shuffleMode.isEnabled
            prefs[Keys.SHUFFLE_MODE] = shuffleMode.name
            prefs[Keys.REPEAT_MODE] = repeatMode
        }
    }

    suspend fun setColeShufflePreset(preset: ColeShufflePreset) {
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.COLE_SHUFFLE_PRESET] = preset.name
        }
    }

    suspend fun setSetupWizardCompleted(completed: Boolean) {
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.SETUP_WIZARD_COMPLETED] = completed
        }
    }

    suspend fun setStrictFolderOwnership(enabled: Boolean) {
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.STRICT_FOLDER_OWNERSHIP] = enabled
        }
    }

    suspend fun setDrivingModeEnabled(enabled: Boolean) {
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.DRIVING_MODE_ENABLED] = enabled
        }
    }

    suspend fun setAllowFullDeviceLibraryScan(enabled: Boolean) {
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.ALLOW_FULL_DEVICE_SCAN] = enabled
        }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(0, 6)
        }
    }

    suspend fun setReplayGainEnabled(enabled: Boolean) {
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.REPLAY_GAIN_ENABLED] = enabled
        }
    }

    suspend fun setAmbientEdgeGlowEnabled(enabled: Boolean) {
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.AMBIENT_EDGE_GLOW_ENABLED] = enabled
        }
    }

    suspend fun setAppLanguageCode(code: String) {
        val safeCode = if (code.equals("en", ignoreCase = true)) "en" else "es"
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE_CODE] = safeCode
        }
    }

    suspend fun setCarFastModeEnabled(enabled: Boolean) {
        context.cockpitDataStore.edit { prefs ->
            prefs[Keys.CAR_FAST_MODE_ENABLED] = enabled
        }
    }
}
