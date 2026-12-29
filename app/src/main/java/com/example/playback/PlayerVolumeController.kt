package com.example.playback

import com.example.data.local.ProfilePlaybackStateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Direct ExoPlayer volume & non-destructive ducking state machine.
 *
 * Designed for aftermarket Android 10 (API 29) head units where native AudioManager stream volume
 * is often ignored by the MCU hardware amplifier, so DashBeat controls and persists ExoPlayer
 * gain (0.0f..1.0f) directly while reporting the non-ducked user volume to AeroDash.
 */
class PlayerVolumeController(
    private val stateStore: ProfilePlaybackStateStore,
    private val smoothStepDelayMs: Long = 35L
) {
    @Volatile
    private var userVolume: Float = stateStore.getPlayerVolume(DEFAULT_VOLUME)

    @Volatile
    private var preMuteVolume: Float = stateStore.getPreMuteVolume(DEFAULT_UNMUTE_VOLUME)
        .let { if (it <= EPSILON) DEFAULT_UNMUTE_VOLUME else it }

    @Volatile
    private var isMuted: Boolean = stateStore.isPlayerMuted()

    @Volatile
    private var isVoiceDucked: Boolean = false

    @Volatile
    private var preDuckVolume: Float = userVolume

    @Volatile
    private var activeVoiceDuckLevel: Float = DEFAULT_VOICE_DUCK_LEVEL

    @Volatile
    private var isFocusDucked: Boolean = false

    @Volatile
    private var focusDuckLevel: Float = 0.25f

    @Volatile
    private var replayGainEnabled: Boolean = true

    @Volatile
    private var currentReplayGainDb: Float? = null

    @Volatile
    private var crossfadeMultiplier: Float = 1.0f

    private var unduckJob: Job? = null

    /**
     * Current non-ducked user volume in 0.0f..1.0f (0.0f if muted).
     * This is the value reported in `ACTION_MUSIC_STATE` `"volume_level"`.
     */
    val nonDuckedVolume: Float
        @Synchronized get() = (if (isVoiceDucked) preDuckVolume else userVolume).coerceIn(0f, 1f)

    val muted: Boolean
        @Synchronized get() = isMuted

    val voiceDucked: Boolean
        @Synchronized get() = isVoiceDucked

    @Synchronized
    fun setReplayGainState(enabled: Boolean, gainDb: Float?): Float {
        replayGainEnabled = enabled
        currentReplayGainDb = gainDb
        return currentPlaybackVolume()
    }

    @Synchronized
    fun setCrossfadeMultiplier(multiplier: Float): Float {
        crossfadeMultiplier = multiplier.coerceIn(0.05f, 1.0f)
        return currentPlaybackVolume()
    }

    fun computeReplayGainLinear(enabled: Boolean, gainDb: Float?): Float {
        if (!enabled || gainDb == null) return 1.0f
        val clampedDb = gainDb.coerceIn(-18f, 12f)
        return Math.pow(10.0, clampedDb / 20.0).toFloat().coerceIn(0.25f, 1.8f)
    }

    @Synchronized
    fun currentPlaybackVolume(): Float {
        var effective = nonDuckedVolume
        if (isVoiceDucked) {
            effective = minOf(effective, activeVoiceDuckLevel)
        }
        if (isFocusDucked) {
            effective = minOf(effective, focusDuckLevel)
        }
        val gainMult = computeReplayGainLinear(replayGainEnabled, currentReplayGainDb)
        return (effective * gainMult * crossfadeMultiplier).coerceIn(0f, 1f)
    }

    @Synchronized
    fun setVolume(level: Float): Float {
        unduckJob?.cancel()
        unduckJob = null
        val clamped = level.coerceIn(0f, 1f)
        userVolume = clamped
        isMuted = clamped <= EPSILON
        if (clamped > EPSILON) {
            preMuteVolume = clamped
        }
        if (isVoiceDucked) {
            preDuckVolume = clamped
        }
        persistSync()
        return currentPlaybackVolume()
    }

    @Synchronized
    fun volumeUp(deltaSteps: Int = 1): Float {
        unduckJob?.cancel()
        unduckJob = null
        val steps = deltaSteps.coerceAtLeast(1)
        val base = nonDuckedVolume
        val next = (base + steps * STEP_SIZE).coerceIn(0f, 1f)
        userVolume = next
        isMuted = false
        if (next > EPSILON) {
            preMuteVolume = next
        }
        if (isVoiceDucked) {
            preDuckVolume = next
        }
        persistSync()
        return currentPlaybackVolume()
    }

    @Synchronized
    fun volumeDown(deltaSteps: Int = 1): Float {
        unduckJob?.cancel()
        unduckJob = null
        val steps = deltaSteps.coerceAtLeast(1)
        val base = nonDuckedVolume
        val next = (base - steps * STEP_SIZE).coerceIn(0f, 1f)
        userVolume = next
        if (next > EPSILON) {
            preMuteVolume = next
            isMuted = false
        } else {
            isMuted = true
        }
        if (isVoiceDucked) {
            preDuckVolume = next
        }
        persistSync()
        return currentPlaybackVolume()
    }

    @Synchronized
    fun mute(): Float {
        unduckJob?.cancel()
        unduckJob = null
        val current = nonDuckedVolume
        if (current > EPSILON) {
            preMuteVolume = current
        }
        isMuted = true
        userVolume = 0f
        if (isVoiceDucked) {
            preDuckVolume = 0f
        }
        persistSync()
        return 0f
    }

    @Synchronized
    fun unmute(): Float {
        unduckJob?.cancel()
        unduckJob = null
        val restored = if (preMuteVolume > EPSILON) preMuteVolume else DEFAULT_UNMUTE_VOLUME
        isMuted = false
        userVolume = restored
        if (isVoiceDucked) {
            preDuckVolume = restored
        }
        persistSync()
        return currentPlaybackVolume()
    }

    /**
     * Non-destructive temporary voice ducking: stores non-ducked volume on initial entry
     * without altering persisted user volume.
     */
    @Synchronized
    fun voiceDuck(duckLevel: Float = DEFAULT_VOICE_DUCK_LEVEL): Float {
        unduckJob?.cancel()
        unduckJob = null
        val clampedDuck = duckLevel.coerceIn(0f, 1f)
        if (!isVoiceDucked) {
            preDuckVolume = userVolume
            isVoiceDucked = true
        }
        activeVoiceDuckLevel = clampedDuck
        return currentPlaybackVolume()
    }

    /**
     * Smoothly restores playback volume back to the pre-duck volume without altering
     * saved user volume.
     */
    fun voiceUnduckSmooth(
        scope: CoroutineScope,
        currentPlayerVolume: Float,
        applyVolume: (Float) -> Unit
    ) {
        val target: Float
        val startVolume: Float
        synchronized(this) {
            unduckJob?.cancel()
            unduckJob = null
            if (isVoiceDucked) {
                userVolume = preDuckVolume
                isVoiceDucked = false
            }
            target = currentPlaybackVolume()
            startVolume = currentPlayerVolume.coerceIn(0f, 1f)
        }

        if (smoothStepDelayMs <= 0L || abs(target - startVolume) < 0.015f) {
            applyVolume(target)
            return
        }

        val steps = 6
        unduckJob = scope.launch {
            for (i in 1..steps) {
                if (!isActive || isVoiceDucked) break
                val fraction = i.toFloat() / steps.toFloat()
                // Smooth ease-out interpolation so car audio swells cleanly back to user level
                val eased = 1f - (1f - fraction) * (1f - fraction)
                val stepVol = synchronized(this@PlayerVolumeController) {
                    if (isVoiceDucked) return@launch
                    val liveTarget = currentPlaybackVolume()
                    (startVolume + (liveTarget - startVolume) * eased).coerceIn(0f, 1f)
                }
                applyVolume(stepVol)
                if (i < steps) {
                    delay(smoothStepDelayMs)
                }
            }
        }
    }

    @Synchronized
    fun setFocusDucked(ducked: Boolean, level: Float = 0.25f): Float {
        isFocusDucked = ducked
        focusDuckLevel = level.coerceIn(0f, 1f)
        return currentPlaybackVolume()
    }

    private fun persistSync() {
        stateStore.savePlayerVolume(
            volume = userVolume,
            preMuteVolume = preMuteVolume,
            isMuted = isMuted,
            commitSync = true
        )
    }

    companion object {
        const val DEFAULT_VOLUME = 1.0f
        const val DEFAULT_UNMUTE_VOLUME = 0.7f
        const val DEFAULT_VOICE_DUCK_LEVEL = 0.15f
        const val STEP_SIZE = 0.08f
        private const val EPSILON = 0.0001f
    }
}
