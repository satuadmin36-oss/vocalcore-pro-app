package com.vocalcore.console.audio

import android.content.Context
import android.hardware.usb.UsbManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class UsbAudioRouteState(
    val usbConnected: Boolean = false,
    val deviceName: String = "Built-in Audio (Connect USB OTG)",
    val inputDeviceId: Int = 0,
    val outputDeviceId: Int = 0,
    val reconnectCount: Int = 0
)

class UsbOtgAudioRouter(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onRouteChanged: (UsbAudioRouteState) -> Unit
) {
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val usbManager: UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val _routeState = MutableStateFlow(UsbAudioRouteState())
    val routeState: StateFlow<UsbAudioRouteState> = _routeState.asStateFlow()

    private var watchdogJob: Job? = null
    private var started = false
    @Volatile
    private var enginePowered = true

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            evaluateAndRoute(forceRestart = enginePowered)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            evaluateAndRoute(forceRestart = enginePowered)
        }
    }

    fun setEnginePowered(powered: Boolean) {
        enginePowered = powered
    }

    fun startWatchdog() {
        if (started) return
        started = true
        runCatching {
            audioManager?.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        }
        evaluateAndRoute(forceRestart = true)

        watchdogJob = scope.launch(Dispatchers.Default) {
            val probeBuf = FloatArray(229)
            while (isActive) {
                delay(750L)
                if (!enginePowered || !NativeDspBridge.isLoaded) continue
                if (NativeDspBridge.safeReadTelemetry(probeBuf)) {
                    val disconnected = probeBuf[26] > 0.5f
                    val running = probeBuf[24] > 0.5f
                    if (disconnected || !running) {
                        evaluateAndRoute(forceRestart = true)
                    }
                }
            }
        }
    }

    fun stopWatchdog() {
        if (!started) return
        started = false
        watchdogJob?.cancel()
        watchdogJob = null
        runCatching {
            audioManager?.unregisterAudioDeviceCallback(deviceCallback)
        }
    }

    fun forceReconnect() {
        evaluateAndRoute(forceRestart = true)
    }

    private fun isUsbAudioDevice(info: AudioDeviceInfo): Boolean {
        return when (info.type) {
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> true
            else -> false
        }
    }

    @Synchronized
    private fun evaluateAndRoute(forceRestart: Boolean) {
        val mgr = audioManager
        if (mgr == null) {
            val fallback = UsbAudioRouteState(
                usbConnected = false,
                deviceName = "Default Audio Route",
                inputDeviceId = 0,
                outputDeviceId = 0,
                reconnectCount = _routeState.value.reconnectCount
            )
            _routeState.value = fallback
            if (forceRestart) onRouteChanged(fallback)
            return
        }

        val inputs: Array<AudioDeviceInfo> = runCatching {
            mgr.getDevices(AudioManager.GET_DEVICES_INPUTS)
        }.getOrDefault(emptyArray())

        val outputs: Array<AudioDeviceInfo> = runCatching {
            mgr.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrDefault(emptyArray())

        val usbIn = inputs.firstOrNull { isUsbAudioDevice(it) }
        val usbOut = outputs.firstOrNull { isUsbAudioDevice(it) }

        val hasUsbDeviceAttached = runCatching {
            (usbManager?.deviceList?.isNotEmpty() == true)
        }.getOrDefault(false)

        val usbReady = (usbIn != null || usbOut != null)
        val selectedInId = usbIn?.id ?: inputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC
        }?.id ?: 0

        val selectedOutId = usbOut?.id ?: outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        }?.id ?: 0

        val usbLabel = when {
            usbOut != null && usbIn != null ->
                usbOut.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB OTG Soundcard"
            usbOut != null -> "${usbOut.productName ?: "USB Audio Out"} (OTG)"
            usbIn != null -> "${usbIn.productName ?: "USB Mic In"} (OTG)"
            hasUsbDeviceAttached -> "USB Device Connected (Audio Ready)"
            else -> "Built-in Audio (No USB OTG)"
        }

        // Safely set communication device only if the USB output is actually eligible
        if (usbOut != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val eligible = mgr.availableCommunicationDevices.any { it.id == usbOut.id }
                if (eligible) {
                    mgr.setCommunicationDevice(usbOut)
                }
            }
        }

        val prev = _routeState.value
        val changed = prev.inputDeviceId != selectedInId ||
            prev.outputDeviceId != selectedOutId ||
            prev.usbConnected != usbReady

        if (changed || forceRestart) {
            val next = UsbAudioRouteState(
                usbConnected = usbReady,
                deviceName = usbLabel,
                inputDeviceId = selectedInId,
                outputDeviceId = selectedOutId,
                reconnectCount = prev.reconnectCount + (if (forceRestart) 1 else 0)
            )
            _routeState.value = next
            if (enginePowered) {
                onRouteChanged(next)
            }
        }
    }
}
