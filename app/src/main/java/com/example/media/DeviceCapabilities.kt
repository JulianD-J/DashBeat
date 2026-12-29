package com.example.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

data class HeadUnitDiagnostics(
    val sdkInt: Int,
    val targetOsLabel: String,
    val hardwareBlurSupported: Boolean,
    val spoofSuspected: Boolean,
    val usedHeapMb: Int,
    val maxHeapMb: Int,
    val manufacturerModel: String
)

object DeviceCapabilities {

    /**
     * Anti-Spoofing Policy:
     * Never rely on Build.VERSION.RELEASE (aftermarket head units frequently spoof "Android 15").
     * Gate modern APIs strictly with Build.VERSION.SDK_INT and verify actual runtime classes.
     */
    val supportsHardwareBlur: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            false
        } else {
            runCatching {
                Class.forName("android.graphics.RenderEffect")
                true
            }.getOrDefault(false)
        }
    }

    val isSpoofSuspected: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !supportsHardwareBlur
    }

    fun audioReadPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun hasAudioReadPermission(context: Context): Boolean {
        val primary = ContextCompat.checkSelfPermission(context, audioReadPermission()) ==
            PackageManager.PERMISSION_GRANTED
        if (primary) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasRecordAudioPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun requiredBluetoothPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasBluetoothScanPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_ADMIN
            ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun collectDiagnostics(): HeadUnitDiagnostics {
        val runtime = Runtime.getRuntime()
        val usedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)).toInt()
        val maxMb = (runtime.maxMemory() / (1024L * 1024L)).toInt()
        val targetLabel = when (Build.VERSION.SDK_INT) {
            29 -> "Android 10 (API 29 Head Unit)"
            30 -> "Android 11 (API 30)"
            31, 32 -> "Android 12 (API ${Build.VERSION.SDK_INT})"
            33 -> "Android 13 (API 33)"
            else -> "Android API ${Build.VERSION.SDK_INT}"
        }
        return HeadUnitDiagnostics(
            sdkInt = Build.VERSION.SDK_INT,
            targetOsLabel = targetLabel,
            hardwareBlurSupported = supportsHardwareBlur,
            spoofSuspected = isSpoofSuspected,
            usedHeapMb = usedMb,
            maxHeapMb = maxMb,
            manufacturerModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        )
    }
}
