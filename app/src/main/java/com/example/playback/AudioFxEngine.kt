package com.example.playback

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Visualizer
import android.util.Log
import com.example.media.DeviceCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.hypot
import kotlin.math.log10

data class VisualizerFrame(
    val waveform: FloatArray = FloatArray(48),
    val fftBands: FloatArray = FloatArray(24),
    val bassEnergy: Float = 0f,
    val midEnergy: Float = 0f,
    val highEnergy: Float = 0f,
    val isHardwareActive: Boolean = false,
    val hasPermission: Boolean = false,
    val audioSessionId: Int = 0
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VisualizerFrame) return false
        return bassEnergy == other.bassEnergy &&
            midEnergy == other.midEnergy &&
            highEnergy == other.highEnergy &&
            isHardwareActive == other.isHardwareActive &&
            hasPermission == other.hasPermission &&
            audioSessionId == other.audioSessionId &&
            waveform.contentEquals(other.waveform) &&
            fftBands.contentEquals(other.fftBands)
    }

    override fun hashCode(): Int {
        var result = waveform.contentHashCode()
        result = 31 * result + fftBands.contentHashCode()
        result = 31 * result + bassEnergy.hashCode()
        result = 31 * result + isHardwareActive.hashCode()
        return result
    }
}

data class AudioFxStatus(
    val eqPresetIndex: Int = 0,
    val eqPresetNames: List<String> = DEFAULT_EQ_PRESETS,
    val bassBoostStrength: Int = 350,
    val eqSupported: Boolean = false,
    val bassBoostSupported: Boolean = false
) {
    companion object {
        val DEFAULT_EQ_PRESETS = listOf("Flat", "Car Bass", "Roadtrip Vocal", "Night Jazz", "Electronic")
    }
}

/**
 * Hooks directly into android.media.audiofx.Visualizer, Equalizer, and BassBoost
 * using ExoPlayer's active audioSessionId.
 * Designed to fail gracefully on aftermarket Android 10 MCUs or before RECORD_AUDIO is granted.
 */
class AudioFxEngine(private val context: Context) {

    private var visualizer: Visualizer? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    private var currentSessionId: Int = 0
    private var visualizerEnabledSetting: Boolean = true
    private var isPlayingNow: Boolean = false
    private var pendingEqPresetIndex: Int = 0
    private var pendingBassBoost: Int = 350

    private var smoothBass = 0f
    private var smoothMid = 0f
    private var smoothHigh = 0f
    private val smoothBands = FloatArray(24)

    private val _visualizerFrame = MutableStateFlow(
        VisualizerFrame(hasPermission = DeviceCapabilities.hasRecordAudioPermission(context))
    )
    val visualizerFrame: StateFlow<VisualizerFrame> = _visualizerFrame.asStateFlow()

    private val _fxStatus = MutableStateFlow(AudioFxStatus())
    val fxStatus: StateFlow<AudioFxStatus> = _fxStatus.asStateFlow()

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        if (currentSessionId == audioSessionId && equalizer != null) {
            refreshVisualizerBinding()
            return
        }
        releaseAllEffects()
        currentSessionId = audioSessionId

        runCatching {
            equalizer = Equalizer(0, audioSessionId).apply {
                enabled = true
            }
        }.onFailure { Log.w(TAG, "Equalizer init skipped on this MCU", it) }

        runCatching {
            bassBoost = BassBoost(0, audioSessionId).apply {
                enabled = true
            }
        }.onFailure { Log.w(TAG, "BassBoost init skipped on this MCU", it) }

        applyEqPreset(pendingEqPresetIndex)
        applyBassBoost(pendingBassBoost)

        _fxStatus.update {
            it.copy(
                eqSupported = equalizer != null,
                bassBoostSupported = bassBoost?.strengthSupported == true
            )
        }
        refreshVisualizerBinding()
    }

    fun setPlaying(isPlaying: Boolean) {
        isPlayingNow = isPlaying
        if (!isPlaying) {
            pauseVisualizerCapture()
        } else {
            refreshVisualizerBinding()
        }
    }

    fun setVisualizerEnabled(enabled: Boolean) {
        visualizerEnabledSetting = enabled
        if (!enabled) {
            pauseVisualizerCapture()
        } else {
            refreshVisualizerBinding()
        }
    }

    fun onRecordAudioPermissionChanged() {
        refreshVisualizerBinding()
    }

    fun applyEqPreset(presetIndex: Int) {
        pendingEqPresetIndex = presetIndex.coerceIn(0, AudioFxStatus.DEFAULT_EQ_PRESETS.lastIndex)
        _fxStatus.update { it.copy(eqPresetIndex = pendingEqPresetIndex) }
        val eq = equalizer ?: return
        runCatching {
            val numBands = eq.numberOfBands.toInt().coerceAtLeast(1)
            val range = eq.bandLevelRange
            val minLv = range[0].toInt()
            val maxLv = range[1].toInt()
            val curves = listOf(
                listOf(0, 0, 0, 0, 0),            // Flat
                listOf(550, 350, 0, 180, 320),    // Car Bass
                listOf(-150, 120, 420, 320, 140), // Roadtrip Vocal
                listOf(220, 140, -80, 200, 280),  // Night Jazz
                listOf(480, 260, -120, 260, 450)  // Electronic
            )
            val targetCurve = curves[pendingEqPresetIndex]
            for (band in 0 until numBands) {
                val mappedIdx = ((band.toFloat() / numBands) * targetCurve.size).toInt()
                    .coerceIn(0, targetCurve.lastIndex)
                val targetMb = targetCurve[mappedIdx].coerceIn(minLv, maxLv).toShort()
                eq.setBandLevel(band.toShort(), targetMb)
            }
        }
    }

    fun applyBassBoost(strength: Int) {
        pendingBassBoost = strength.coerceIn(0, 1000)
        _fxStatus.update { it.copy(bassBoostStrength = pendingBassBoost) }
        val boost = bassBoost ?: return
        runCatching {
            if (boost.strengthSupported) {
                boost.setStrength(pendingBassBoost.toShort())
                boost.enabled = pendingBassBoost > 0
            }
        }
    }

    fun refreshVisualizerBinding() {
        val hasPerm = DeviceCapabilities.hasRecordAudioPermission(context)
        _visualizerFrame.update {
            it.copy(hasPermission = hasPerm, audioSessionId = currentSessionId)
        }
        if (!hasPerm || !visualizerEnabledSetting || !isPlayingNow || currentSessionId <= 0) {
            pauseVisualizerCapture()
            return
        }
        if (visualizer != null) {
            runCatching {
                if (visualizer?.enabled == false) {
                    visualizer?.enabled = true
                }
            }
            return
        }

        runCatching {
            val captureSizes = Visualizer.getCaptureSizeRange()
            val targetSize = 1024.coerceIn(captureSizes[0], captureSizes[1])
            val maxRate = Visualizer.getMaxCaptureRate()
            val captureRate = if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q) {
                (maxRate / 3).coerceAtLeast(8_000)
            } else {
                (maxRate / 2).coerceAtLeast(10_000)
            }

            val viz = Visualizer(currentSessionId).apply {
                enabled = false
                captureSize = targetSize
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) {
                            runCatching {
                                if (waveform == null || waveform.isEmpty()) return
                                val downsampled = downsampleWaveform(waveform, 48)
                                _visualizerFrame.update { prev ->
                                    prev.copy(
                                        waveform = downsampled,
                                        isHardwareActive = true,
                                        hasPermission = true,
                                        audioSessionId = currentSessionId
                                    )
                                }
                            }
                        }

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            runCatching {
                                if (fft == null || fft.size < 8) return
                                processFftData(fft)
                            }
                        }
                    },
                    captureRate,
                    true,
                    true
                )
                enabled = true
            }
            visualizer = viz
            _visualizerFrame.update {
                it.copy(isHardwareActive = true, hasPermission = true, audioSessionId = currentSessionId)
            }
        }.onFailure { err ->
            Log.w(TAG, "Hardware Visualizer unavailable on this device/session", err)
            releaseVisualizerOnly()
        }
    }

    private fun downsampleWaveform(raw: ByteArray, outSize: Int): FloatArray {
        val out = FloatArray(outSize)
        val step = (raw.size.toFloat() / outSize).coerceAtLeast(1f)
        for (i in 0 until outSize) {
            val idx = (i * step).toInt().coerceIn(0, raw.lastIndex)
            // Unsigned byte centered at 128 in Android Visualizer
            val unsigned = raw[idx].toInt() and 0xFF
            out[i] = ((unsigned - 128) / 128f).coerceIn(-1f, 1f)
        }
        return out
    }

    private fun processFftData(fft: ByteArray) {
        val bins = fft.size / 2
        if (bins <= 2) return
        val magnitudes = FloatArray(bins)
        magnitudes[0] = kotlin.math.abs(fft[0].toFloat())
        for (k in 1 until bins) {
            val re = fft[2 * k].toFloat()
            val im = fft[2 * k + 1].toFloat()
            val mag = hypot(re.toDouble(), im.toDouble()).toFloat()
            // Log compression for smooth visual response
            magnitudes[k] = (log10(1.0 + mag.toDouble()).toFloat() / 2.2f).coerceIn(0f, 1f)
        }

        val bands = FloatArray(24)
        for (b in 0 until 24) {
            val start = ((b.toFloat() / 24f) * (bins * 0.55f)).toInt().coerceIn(1, bins - 1)
            val end = (((b + 1).toFloat() / 24f) * (bins * 0.55f)).toInt().coerceIn(start + 1, bins)
            var peak = 0f
            for (k in start until end) {
                if (magnitudes[k] > peak) peak = magnitudes[k]
            }
            smoothBands[b] = smoothBands[b] * 0.62f + peak * 0.38f
            bands[b] = smoothBands[b].coerceIn(0f, 1f)
        }

        val rawBass = (bands.slice(0..4).average().toFloat()).coerceIn(0f, 1f)
        val rawMid = (bands.slice(5..14).average().toFloat()).coerceIn(0f, 1f)
        val rawHigh = (bands.slice(15..23).average().toFloat()).coerceIn(0f, 1f)

        smoothBass = smoothBass * 0.55f + rawBass * 0.45f
        smoothMid = smoothMid * 0.60f + rawMid * 0.40f
        smoothHigh = smoothHigh * 0.65f + rawHigh * 0.35f

        _visualizerFrame.update { prev ->
            prev.copy(
                fftBands = bands,
                bassEnergy = smoothBass,
                midEnergy = smoothMid,
                highEnergy = smoothHigh,
                isHardwareActive = true,
                hasPermission = true,
                audioSessionId = currentSessionId
            )
        }
    }

    private fun pauseVisualizerCapture() {
        releaseVisualizerOnly()
        smoothBass = 0f
        smoothMid = 0f
        smoothHigh = 0f
        smoothBands.fill(0f)
        _visualizerFrame.update {
            it.copy(
                waveform = FloatArray(48),
                fftBands = FloatArray(24),
                bassEnergy = 0f,
                midEnergy = 0f,
                highEnergy = 0f,
                isHardwareActive = false
            )
        }
    }

    private fun releaseVisualizerOnly() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
    }

    fun releaseAllEffects() {
        releaseVisualizerOnly()
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        currentSessionId = 0
    }

    companion object {
        private const val TAG = "DashBeatAudioFx"
    }
}
