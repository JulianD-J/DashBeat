package com.example

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import com.example.bluetooth.RealBluetoothEngine
import com.example.data.local.BluetoothProfileDetector
import com.example.data.local.CockpitPreferences
import com.example.data.local.DashBeatDatabase
import com.example.data.local.DashBeatRepository
import com.example.data.local.ProfilePlaybackStateStore
import com.example.diagnostics.CrashAndAeroLogStore
import com.example.diagnostics.StartupPerformanceTracker
import com.example.media.AlbumArtCache
import com.example.media.DeviceCapabilities
import com.example.media.LibraryScanner
import com.example.media.UsbStorageResolver
import com.example.playback.AeroDashBridge
import com.example.playback.AudioFxEngine
import com.example.playback.CarSpeedMonitor
import com.example.playback.PlaybackController
import com.example.playback.PlayerVolumeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow

enum class CockpitSystemEvent {
    AUDIO_FOCUS_GAINED,
    AERODASH_COMMAND_RECEIVED,
    TRIPLE_SKIP_GESTURE
}

class AppContainer(application: Application) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val crashAndAeroLogStore: CrashAndAeroLogStore by lazy {
        CrashAndAeroLogStore(application)
    }
    val database: DashBeatDatabase by lazy { DashBeatDatabase.build(application) }
    val preferences: CockpitPreferences by lazy { CockpitPreferences(application) }
    val profileStateStore: ProfilePlaybackStateStore by lazy {
        ProfilePlaybackStateStore(application)
    }
    val usbStorageResolver: UsbStorageResolver by lazy { UsbStorageResolver(application) }
    val repository: DashBeatRepository by lazy {
        DashBeatRepository(database.dashBeatDao(), preferences, profileStateStore)
    }
    val bluetoothDetector: BluetoothProfileDetector by lazy {
        RealBluetoothEngine(application, repository)
    }
    val audioFxEngine: AudioFxEngine by lazy { AudioFxEngine(application) }
    val albumArtCache: AlbumArtCache by lazy { AlbumArtCache(application) }
    val carSpeedMonitor: CarSpeedMonitor by lazy { CarSpeedMonitor(application) }
    val volumeController: PlayerVolumeController by lazy {
        PlayerVolumeController(profileStateStore)
    }
    val aeroDashBridge: AeroDashBridge by lazy {
        AeroDashBridge(application, albumArtCache) { volumeController.nonDuckedVolume }
    }
    val systemEventFlow = MutableSharedFlow<CockpitSystemEvent>(extraBufferCapacity = 16)
    val libraryScanner: LibraryScanner by lazy { LibraryScanner(application, repository) }
    val playbackController: PlaybackController by lazy {
        PlaybackController(
            context = application,
            repository = repository,
            profileStateStore = profileStateStore,
            usbStorageResolver = usbStorageResolver,
            audioFxEngine = audioFxEngine,
            albumArtCache = albumArtCache,
            aeroDashBridge = aeroDashBridge,
            carSpeedMonitor = carSpeedMonitor,
            systemEventFlow = systemEventFlow,
            volumeController = volumeController
        )
    }
}

class DashBeatApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        val startElapsed = StartupPerformanceTracker.markAppStart()
        super.onCreate()
        container = AppContainer(this)

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("DashBeatCrashGuard", "Uncaught exception on ${thread.name}", throwable)
            runCatching { container.crashAndAeroLogStore.recordCrash(thread.name, throwable) }
            defaultHandler?.uncaughtException(thread, throwable)
        }
        StartupPerformanceTracker.markAppOnCreateFinished(startElapsed)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        runCatching {
            StartupPerformanceTracker.markTrimMemory(level, container.crashAndAeroLogStore)
        }
    }
}
