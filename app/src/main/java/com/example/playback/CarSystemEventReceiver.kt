package com.example.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Build

/**
 * CarDev Manual Sections 2.1 & 5.3:
 * Listens safely for ignition screen-wake events, USB storage attach events,
 * and common aftermarket head-unit headlight illumination broadcasts.
 */
class CarSystemEventReceiver(
    private val onIgnitionWake: () -> Unit,
    private val onUsbAttached: (String) -> Unit,
    private val onHeadlightChanged: (Boolean) -> Unit
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> onIgnitionWake()
            UsbManager.ACTION_USB_DEVICE_ATTACHED, Intent.ACTION_MEDIA_MOUNTED -> {
                val label = intent.data?.lastPathSegment ?: "USB Drive"
                onUsbAttached(label)
            }
            "com.android.headlight.on", "com.car.illumination.on" -> onHeadlightChanged(true)
            "com.android.headlight.off", "com.car.illumination.off" -> onHeadlightChanged(false)
        }
    }

    companion object {
        fun registerSafely(
            context: Context,
            receiver: CarSystemEventReceiver
        ) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction("com.android.headlight.on")
                addAction("com.android.headlight.off")
                addAction("com.car.illumination.on")
                addAction("com.car.illumination.off")
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    context.registerReceiver(receiver, filter)
                }
            }
        }
    }
}
