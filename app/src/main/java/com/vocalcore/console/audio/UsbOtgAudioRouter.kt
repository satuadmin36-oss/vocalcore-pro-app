package com.vocalcore.console.audio

import android.content.Context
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
    val deviceName: String = "Internal Fallback Audio",
    val inputDeviceId: Int = 0,
    val outputDeviceId: Int = 0,
    val reconnectCount: Int = 0
)

class UsbOtgAudioRouter(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onRouteChanged: (UsbAudioRouteState) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val _routeState = MutableStateFlow(UsbAudioRouteState())
    val routeState: StateFlow<UsbAudioRouteState> = _routeState.asStateFlow()

    private var watchdogJob: Job? = null
    private var started = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            evaluateAndRoute(forceRestart = true)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            evaluateAndRoute(forceRestart = true)
        }
    }

    fun startWatchdog() {
        if (started) return
        started = true
        audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        evaluateAndRoute(forceRestart = true)

        watchdogJob = scope.launch(Dispatchers.Default) {
            val probeBuf = FloatArray(229)
            while (isActive) {
                delay(750L)
                NativeDspBridge.nativeReadTelemetry(probeBuf)
                val disconnected = probeBuf[26] > 0.5f
                val running = probeBuf[24] > 0.5f
                if (disconnected || !running) {
                    evaluateAndRoute(forceRestart = true)
                }
            }
        }
    }

    fun stopWatchdog() {
        if (!started) return
        started = false
        watchdogJob?.cancel()
        watchdogJob = null
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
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
        val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

        val usbIn = inputs.firstOrNull { isUsbAudioDevice(it) }
        val usbOut = outputs.firstOrNull { isUsbAudioDevice(it) }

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
            usbOut != null && usbIn != null -> usbOut.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB OTG Soundcard"
            usbOut != null -> "${usbOut.productName ?: "USB Audio Out"} (OTG)"
            usbIn != null -> "${usbIn.productName ?: "USB Mic In"} (OTG)"
            else -> "Built-in Audio (Connect USB OTG)"
        }

        // Enforce communication/media routing cleanly
        if (usbOut != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.setCommunicationDevice(usbOut)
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
            onRouteChanged(next)
        }
    }
}
