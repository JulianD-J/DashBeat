package com.example.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import com.example.data.local.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

sealed class UsbMountState {
    data object Idle : UsbMountState()
    data class WaitingForUsb(
        val elapsedMs: Long,
        val maxWaitMs: Long,
        val statusText: String
    ) : UsbMountState()
    data class Mounted(
        val rootPaths: List<String>,
        val primaryRoot: String
    ) : UsbMountState()
    data class LocalFallback(
        val reason: String
    ) : UsbMountState()
}

/**
 * Resolves dynamically changing USB flash drive mount roots (e.g. /storage/udisk1 vs /storage/1234-5678)
 * and handles the 3-10 second car ignition boot mount delay using Intent.ACTION_MEDIA_MOUNTED
 * plus a 500ms coroutine retry loop up to 12 seconds.
 */
class UsbStorageResolver(private val context: Context) {

    fun discoverMountedUsbRoots(): List<String> {
        val candidates = linkedSetOf<String>()

        // 1. Query Android StorageManager removable volumes (API 26+)
        val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        storageManager?.storageVolumes?.forEach { volume ->
            if (volume.isRemovable) {
                extractVolumePath(volume)?.let { path ->
                    val dir = File(path)
                    if (dir.exists() && dir.isDirectory && dir.canRead()) {
                        candidates.add(dir.absolutePath)
                    }
                }
            }
        }

        // 2. Scan common aftermarket head-unit mount roots
        val knownStaticPaths = listOf(
            "/storage/udisk1",
            "/storage/udisk2",
            "/storage/udisk0",
            "/storage/usb1",
            "/storage/usb2",
            "/storage/usb_disk",
            "/mnt/usb_storage",
            "/mnt/udisk"
        )
        knownStaticPaths.forEach { path ->
            val dir = File(path)
            if (dir.exists() && dir.isDirectory && dir.canRead()) {
                candidates.add(dir.absolutePath)
            }
        }

        // 3. Scan /storage/* and /mnt/media_rw/* for UUID-named removable mounts (e.g. /storage/1234-5678)
        listOf("/storage", "/mnt/media_rw").forEach { parentPath ->
            val parent = File(parentPath)
            parent.listFiles()?.forEach { child ->
                if (child.isDirectory &&
                    child.name != "emulated" &&
                    child.name != "self" &&
                    child.canRead()
                ) {
                    candidates.add(child.absolutePath)
                }
            }
        }

        return candidates.toList()
    }

    fun hasPersistedSafTrees(): Boolean {
        return runCatching {
            context.contentResolver.persistedUriPermissions.any { it.isReadPermission }
        }.getOrDefault(false)
    }

    /**
     * Combines an Intent.ACTION_MEDIA_MOUNTED BroadcastReceiver with a 500ms coroutine retry loop
     * up to 12 seconds. Never wipes the cached queue while waiting.
     */
    fun awaitUsbReady(
        expectsUsbDrive: Boolean,
        maxWaitMs: Long = 12_000L,
        pollIntervalMs: Long = 500L
    ): Flow<UsbMountState> = flow {
        val initialRoots = discoverMountedUsbRoots()
        if (initialRoots.isNotEmpty()) {
            emit(UsbMountState.Mounted(initialRoots, initialRoots.first()))
            return@flow
        }

        if (!expectsUsbDrive && !hasPersistedSafTrees()) {
            emit(UsbMountState.LocalFallback("Using local storage"))
            return@flow
        }

        val mediaMountedSignal = AtomicBoolean(false)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                if (action == Intent.ACTION_MEDIA_MOUNTED ||
                    action == UsbManager.ACTION_USB_DEVICE_ATTACHED
                ) {
                    mediaMountedSignal.set(true)
                }
            }
        }

        val mediaFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addDataScheme("file")
        }
        val usbFilter = IntentFilter(UsbManager.ACTION_USB_DEVICE_ATTACHED)

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, mediaFilter, Context.RECEIVER_NOT_EXPORTED)
                context.registerReceiver(receiver, usbFilter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(receiver, mediaFilter)
                @Suppress("DEPRECATION")
                context.registerReceiver(receiver, usbFilter)
            }
        }

        try {
            var elapsed = 0L
            while (elapsed <= maxWaitMs) {
                val roots = discoverMountedUsbRoots()
                if (roots.isNotEmpty()) {
                    emit(UsbMountState.Mounted(roots, roots.first()))
                    return@flow
                }
                val secondsLeft = ((maxWaitMs - elapsed) / 1000L).coerceAtLeast(1L)
                emit(
                    UsbMountState.WaitingForUsb(
                        elapsedMs = elapsed,
                        maxWaitMs = maxWaitMs,
                        statusText = "Waiting for USB drive... (${secondsLeft}s)"
                    )
                )
                delay(pollIntervalMs)
                elapsed += pollIntervalMs
                if (mediaMountedSignal.getAndSet(false)) {
                    val mountedNow = discoverMountedUsbRoots()
                    if (mountedNow.isNotEmpty()) {
                        emit(UsbMountState.Mounted(mountedNow, mountedNow.first()))
                        return@flow
                    }
                }
            }
            emit(UsbMountState.LocalFallback("USB drive not detected yet — queue preserved"))
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Dynamically resolves a track's stored relativePath or URI against active USB mount root(s),
     * internal storage, and URL-decoded local file paths.
     */
    fun resolvePlayableUri(
        track: TrackEntity,
        activeUsbRoots: List<String>,
        verifyDiskAccess: Boolean = true
    ): Uri {
        val rawUri = track.uri.trim()
        val cleanRel = track.relativePath.trim().trimStart('/')

        // Fast path for non-verifying bulk queue prep (avoids 10k File.exists() syscalls)
        if (!verifyDiskAccess) {
            if (rawUri.startsWith("/")) {
                return Uri.fromFile(File(rawUri))
            }
            if (rawUri.isNotBlank()) {
                return Uri.parse(rawUri)
            }
        }

        // 1. Direct raw absolute file path stored in uri or relativePath
        if (rawUri.startsWith("/")) {
            val rawFile = File(rawUri)
            if (rawFile.exists() && rawFile.canRead()) return Uri.fromFile(rawFile)
        }
        if (track.relativePath.startsWith("/")) {
            val relAbsFile = File(track.relativePath)
            if (relAbsFile.exists() && relAbsFile.canRead()) return Uri.fromFile(relAbsFile)
        }

        // 2. USB / relative path resolution across active USB roots + app filesDir
        if (cleanRel.isNotBlank()) {
            val decodedRel = runCatching { Uri.decode(cleanRel) }.getOrDefault(cleanRel)
            val candidates = if (decodedRel != cleanRel) listOf(cleanRel, decodedRel) else listOf(cleanRel)

            for (root in activeUsbRoots) {
                for (rel in candidates) {
                    val candidate = File(root, rel)
                    if (candidate.exists() && candidate.canRead()) {
                        return Uri.fromFile(candidate)
                    }
                }
            }

            // Internal storage fallback (crucial on Android 10 when MediaStore URI goes stale)
            if (!track.isUsbRelative || rawUri.startsWith("content://media/")) {
                val extRoot = runCatching { android.os.Environment.getExternalStorageDirectory() }.getOrNull()
                if (extRoot != null) {
                    for (rel in candidates) {
                        val extFile = File(extRoot, rel)
                        if (extFile.exists() && extFile.canRead()) {
                            return Uri.fromFile(extFile)
                        }
                    }
                }
            }

            for (rel in candidates) {
                val localCandidate = File(context.filesDir, rel)
                if (localCandidate.exists() && localCandidate.canRead()) {
                    return Uri.fromFile(localCandidate)
                }
            }
        }

        // 3. file:// URI with spaces/accents fallback
        if (rawUri.startsWith("file://")) {
            val parsed = Uri.parse(rawUri)
            val directPath = parsed.path
            if (!directPath.isNullOrBlank()) {
                val directFile = File(directPath)
                if (directFile.exists() && directFile.canRead()) return Uri.fromFile(directFile)
                val decodedFile = File(runCatching { Uri.decode(directPath) }.getOrDefault(directPath))
                if (decodedFile.exists() && decodedFile.canRead()) return Uri.fromFile(decodedFile)
            }
            return parsed
        }

        // 4. Default content:// URI (and fallback check if readable when MediaStore URI goes stale)
        val parsedUri = Uri.parse(rawUri)
        if (verifyDiskAccess && rawUri.startsWith("content://media/")) {
            val canOpen = runCatching {
                context.contentResolver.openAssetFileDescriptor(parsedUri, "r")?.use { true } ?: false
            }.getOrDefault(false)
            if (!canOpen && cleanRel.isNotBlank()) {
                val extRoot = runCatching { android.os.Environment.getExternalStorageDirectory() }.getOrNull()
                if (extRoot != null) {
                    val decodedRel = runCatching { Uri.decode(cleanRel) }.getOrDefault(cleanRel)
                    val extFile = File(extRoot, decodedRel)
                    if (extFile.exists() && extFile.canRead()) return Uri.fromFile(extFile)
                }
            }
        }
        return parsedUri
    }

    private fun extractVolumePath(volume: StorageVolume): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return volume.directory?.absolutePath
        }
        // On Android 8-10 (API 26-29), StorageVolume.getPath() exists in framework for USB mounts
        return runCatching {
            val method = StorageVolume::class.java.getMethod("getPath")
            method.invoke(volume) as? String
        }.getOrNull()
    }
}
