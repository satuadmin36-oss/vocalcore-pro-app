package com.vocalcore.console

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vocalcore.console.audio.ActionCategory
import com.vocalcore.console.audio.AudioDecoderHelper
import com.vocalcore.console.audio.BatteryTempMonitor
import com.vocalcore.console.audio.DspActionTickerItem
import com.vocalcore.console.audio.DspForegroundService
import com.vocalcore.console.audio.DspTelemetrySnapshot
import com.vocalcore.console.audio.NativeDspBridge
import com.vocalcore.console.audio.RecorderUiState
import com.vocalcore.console.audio.RecordingFormat
import com.vocalcore.console.audio.SessionRecorder
import com.vocalcore.console.audio.UsbAudioRouteState
import com.vocalcore.console.audio.UsbOtgAudioRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ConsoleViewModel(application: Application) : AndroidViewModel(application) {

    private val _telemetry = MutableStateFlow(DspTelemetrySnapshot())
    val telemetry: StateFlow<DspTelemetrySnapshot> = _telemetry.asStateFlow()

    private val _nativeStatusMessage = MutableStateFlow<String?>(null)
    val nativeStatusMessage: StateFlow<String?> = _nativeStatusMessage.asStateFlow()

    private val _actionFeed = MutableStateFlow<List<DspActionTickerItem>>(
        listOf(
            DspActionTickerItem(0L, "BOOT", "Waiting for Audio Permission", ActionCategory.SYSTEM)
        )
    )
    val actionFeed: StateFlow<List<DspActionTickerItem>> = _actionFeed.asStateFlow()

    private val _sceneParams = MutableStateFlow(ConsolePresets.StudioCrystal)
    val sceneParams: StateFlow<DspSceneParams> = _sceneParams.asStateFlow()

    private val _sceneA = MutableStateFlow(ConsolePresets.StudioCrystal)
    val sceneA: StateFlow<DspSceneParams> = _sceneA.asStateFlow()

    private val _sceneB = MutableStateFlow(ConsolePresets.BalladHall)
    val sceneB: StateFlow<DspSceneParams> = _sceneB.asStateFlow()

    private val _morphRatio = MutableStateFlow(0f)
    val morphRatio: StateFlow<Float> = _morphRatio.asStateFlow()

    private val _masterOutputGain = MutableStateFlow(0.90f)
    val masterOutputGain: StateFlow<Float> = _masterOutputGain.asStateFlow()

    private val _vocalMute = MutableStateFlow(false)
    val vocalMute: StateFlow<Boolean> = _vocalMute.asStateFlow()

    private val _controlsLocked = MutableStateFlow(false)
    val controlsLocked: StateFlow<Boolean> = _controlsLocked.asStateFlow()

    private val _soundboardMasterGain = MutableStateFlow(0.78f)
    val soundboardMasterGain: StateFlow<Float> = _soundboardMasterGain.asStateFlow()

    private val _pads = MutableStateFlow(DefaultSoundboardPads.initial)
    val pads: StateFlow<List<SoundboardPadConfig>> = _pads.asStateFlow()

    private val _manualDrawerOpen = MutableStateFlow(false)
    val manualDrawerOpen: StateFlow<Boolean> = _manualDrawerOpen.asStateFlow()

    private val _recordingsDialogOpen = MutableStateFlow(false)
    val recordingsDialogOpen: StateFlow<Boolean> = _recordingsDialogOpen.asStateFlow()

    private val batteryMonitor = BatteryTempMonitor(application)
    val batteryTempC: StateFlow<Float> = batteryMonitor.tempCelsius

    private val sessionRecorder = SessionRecorder(application, viewModelScope)
    val recorderState: StateFlow<RecorderUiState> = sessionRecorder.state

    private val usbRouter = UsbOtgAudioRouter(application, viewModelScope) { route ->
        if (!hasMicPermission) return@UsbOtgAudioRouter
        val started = NativeDspBridge.safeStart(route.inputDeviceId, route.outputDeviceId)
        if (!started) {
            _nativeStatusMessage.value = NativeDspBridge.loadError
                ?: "Audio stream unavailable on ${route.deviceName}; retrying..."
        } else {
            _nativeStatusMessage.value = null
            syncControlsToNative()
            pushLocalTicker(
                if (route.usbConnected) "USB OTG Locked: ${route.deviceName}" else "Audio Route: ${route.deviceName}",
                ActionCategory.SYSTEM
            )
        }
    }
    val usbRouteState: StateFlow<UsbAudioRouteState> = usbRouter.routeState

    private var hasMicPermission = false
    private var telemetryJob: Job? = null
    private val tapTimestamps = ArrayDeque<Long>(6)
    private var nextActionId = 1L

    init {
        batteryMonitor.start()
    }

    fun onMicPermissionGranted() {
        val ctx = getApplication<Application>()
        val granted = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted || hasMicPermission) return
        hasMicPermission = true

        val nativeReady = NativeDspBridge.safeCreate()
        if (!nativeReady) {
            _nativeStatusMessage.value = "DSP Engine Error: ${NativeDspBridge.loadError ?: "Failed to load libvocalcore_dsp.so"}"
            pushLocalTicker("DSP load failed: ${NativeDspBridge.loadError ?: "unknown"}", ActionCategory.FEEDBACK)
            return
        }

        _nativeStatusMessage.value = null
        pushLocalTicker("Autopilot DSP Initialized · 48kHz Float32", ActionCategory.SYSTEM)

        runCatching {
            val intent = Intent(ctx, DspForegroundService::class.java)
            ContextCompat.startForegroundService(ctx, intent)
        }

        loadDefaultSoundboardAudio()
        usbRouter.startWatchdog()
        startTelemetryPolling()
        syncControlsToNative()
    }

    private fun loadDefaultSoundboardAudio() {
        viewModelScope.launch(Dispatchers.Default) {
            for (pad in DefaultSoundboardPads.initial) {
                runCatching {
                    val (pcm, frames) = AudioDecoderHelper.generateDefaultPadAudio(pad.index)
                    NativeDspBridge.safeLoadSoundboardPad(pad.index, pcm, frames)
                    NativeDspBridge.safeSetPadLoop(pad.index, pad.loopEnabled)
                    NativeDspBridge.safeSetPadGain(pad.index, pad.gain)
                }
            }
            NativeDspBridge.safeSetSoundboardMasterGain(_soundboardMasterGain.value)
        }
    }

    private fun startTelemetryPolling() {
        if (telemetryJob != null) return
        telemetryJob = viewModelScope.launch(Dispatchers.Default) {
            val packed = FloatArray(229)
            val evt = FloatArray(4)
            val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

            while (isActive) {
                if (NativeDspBridge.safeReadTelemetry(packed)) {
                    _telemetry.value = NativeDspBridge.unpackTelemetry(packed)
                    var popped = 0
                    while (popped < 4 && NativeDspBridge.safePopActionEvent(evt)) {
                        val (msg, cat) = NativeDspBridge.formatActionEvent(evt)
                        val stamp = timeFmt.format(Date())
                        val item = DspActionTickerItem(nextActionId++, stamp, msg, cat)
                        _actionFeed.value = (listOf(item) + _actionFeed.value).take(20)
                        popped++
                    }
                }
                delay(16L)
            }
        }
    }

    private fun pushLocalTicker(message: String, category: ActionCategory) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val item = DspActionTickerItem(nextActionId++, stamp, message, category)
        _actionFeed.value = (listOf(item) + _actionFeed.value).take(20)
    }

    private fun syncControlsToNative() {
        val p = _sceneParams.value
        NativeDspBridge.safeUpdateControls(
            autopilotEnabled = p.autopilotEnabled,
            vocalMute = _vocalMute.value,
            vocalDoublerEnabled = p.vocalDoublerEnabled,
            inputTrimDb = p.inputTrimDb,
            masterOutputGain = _masterOutputGain.value,
            manualGateThreshDb = p.manualGateThreshDb,
            manualHpfHz = p.manualHpfHz,
            manualDeEsserAmount = p.manualDeEsserAmount,
            manualCompAmount = p.manualCompAmount,
            manualReverbMix = p.manualReverbMix,
            manualDelayMix = p.manualDelayMix,
            delayBpm = p.delayBpm,
            manualEqDbArray = p.manualEqDb.toFloatArray()
        )
    }

    fun dismissNativeStatusMessage() {
        _nativeStatusMessage.value = null
    }

    fun toggleControlsLocked() {
        _controlsLocked.value = !_controlsLocked.value
    }

    fun toggleAutopilot() {
        if (_controlsLocked.value) return
        val next = !_sceneParams.value.autopilotEnabled
        _sceneParams.value = _sceneParams.value.copy(autopilotEnabled = next)
        syncControlsToNative()
        pushLocalTicker(if (next) "AUTOPILOT: ACTIVE" else "Manual Override Active", ActionCategory.SYSTEM)
    }

    fun toggleVocalMute() {
        if (_controlsLocked.value) return
        _vocalMute.value = !_vocalMute.value
        syncControlsToNative()
        pushLocalTicker(if (_vocalMute.value) "Vocal Channel MUTED" else "Vocal Channel LIVE", ActionCategory.SYSTEM)
    }

    fun toggleVocalDoubler() {
        if (_controlsLocked.value) return
        val next = !_sceneParams.value.vocalDoublerEnabled
        _sceneParams.value = _sceneParams.value.copy(vocalDoublerEnabled = next)
        syncControlsToNative()
    }

    fun setMasterOutputGain(gain: Float) {
        if (_controlsLocked.value) return
        _masterOutputGain.value = gain.coerceIn(0f, 1.35f)
        syncControlsToNative()
    }

    fun tapTempo() {
        if (_controlsLocked.value) return
        val now = System.currentTimeMillis()
        if (tapTimestamps.isNotEmpty() && now - tapTimestamps.last() > 2200L) {
            tapTimestamps.clear()
        }
        tapTimestamps.addLast(now)
        if (tapTimestamps.size > 5) tapTimestamps.removeFirst()

        if (tapTimestamps.size >= 2) {
            val intervals = tapTimestamps.zipWithNext { a, b -> (b - a).toFloat() }
            val avgMs = intervals.average().toFloat()
            val bpm = (60_000f / avgMs).coerceIn(60f, 200f)
            _sceneParams.value = _sceneParams.value.copy(delayBpm = bpm)
            syncControlsToNative()
            pushLocalTicker("Tap Tempo Locked: ${bpm.toInt()} BPM", ActionCategory.SYSTEM)
        }
    }

    fun applyPreset(preset: DspSceneParams) {
        if (_controlsLocked.value) return
        _sceneParams.value = preset
        syncControlsToNative()
        pushLocalTicker("Preset Loaded: ${preset.name}", ActionCategory.SYSTEM)
    }

    fun saveSceneA() {
        if (_controlsLocked.value) return
        _sceneA.value = _sceneParams.value
        _morphRatio.value = 0f
        pushLocalTicker("Saved Current State to Scene A", ActionCategory.SYSTEM)
    }

    fun saveSceneB() {
        if (_controlsLocked.value) return
        _sceneB.value = _sceneParams.value
        _morphRatio.value = 1f
        pushLocalTicker("Saved Current State to Scene B", ActionCategory.SYSTEM)
    }

    fun setMorphRatio(t: Float) {
        if (_controlsLocked.value) return
        val clamped = t.coerceIn(0f, 1f)
        _morphRatio.value = clamped
        val a = _sceneA.value
        val b = _sceneB.value
        fun lerp(x: Float, y: Float) = x + (y - x) * clamped
        val morphedEq = List(6) { idx -> lerp(a.manualEqDb[idx], b.manualEqDb[idx]) }

        _sceneParams.value = _sceneParams.value.copy(
            name = if (clamped < 0.5f) a.name else b.name,
            autopilotEnabled = if (clamped < 0.05f) a.autopilotEnabled else if (clamped > 0.95f) b.autopilotEnabled else false,
            vocalDoublerEnabled = if (clamped < 0.5f) a.vocalDoublerEnabled else b.vocalDoublerEnabled,
            inputTrimDb = lerp(a.inputTrimDb, b.inputTrimDb),
            manualGateThreshDb = lerp(a.manualGateThreshDb, b.manualGateThreshDb),
            manualHpfHz = lerp(a.manualHpfHz, b.manualHpfHz),
            manualDeEsserAmount = lerp(a.manualDeEsserAmount, b.manualDeEsserAmount),
            manualCompAmount = lerp(a.manualCompAmount, b.manualCompAmount),
            manualReverbMix = lerp(a.manualReverbMix, b.manualReverbMix),
            manualDelayMix = lerp(a.manualDelayMix, b.manualDelayMix),
            delayBpm = lerp(a.delayBpm, b.delayBpm),
            manualEqDb = morphedEq
        )
        syncControlsToNative()
    }

    fun updateManualParams(transform: (DspSceneParams) -> DspSceneParams) {
        if (_controlsLocked.value) return
        _sceneParams.value = transform(_sceneParams.value)
        syncControlsToNative()
    }

    fun setManualDrawerOpen(open: Boolean) {
        _manualDrawerOpen.value = open
    }

    fun setRecordingsDialogOpen(open: Boolean) {
        _recordingsDialogOpen.value = open
    }

    fun triggerOrStopPad(padIndex: Int) {
        if (_controlsLocked.value) return
        val isPlaying = (_telemetry.value.soundboardPlayingMask and (1 shl padIndex)) != 0
        if (isPlaying && _pads.value[padIndex].loopEnabled) {
            NativeDspBridge.safeStopPad(padIndex)
        } else {
            NativeDspBridge.safeTriggerPad(padIndex)
        }
    }

    fun togglePadLoop(padIndex: Int) {
        if (_controlsLocked.value) return
        val updated = _pads.value.map { pad ->
            if (pad.index == padIndex) {
                val nextLoop = !pad.loopEnabled
                NativeDspBridge.safeSetPadLoop(padIndex, nextLoop)
                pad.copy(loopEnabled = nextLoop)
            } else pad
        }
        _pads.value = updated
    }

    fun updatePadCustomization(padIndex: Int, label: String, colorHex: Long) {
        if (_controlsLocked.value) return
        _pads.value = _pads.value.map { pad ->
            if (pad.index == padIndex) pad.copy(label = label.take(14), colorHex = colorHex) else pad
        }
    }

    fun importPadAudio(padIndex: Int, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val ctx = getApplication<Application>()
                val displayName = ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
                } ?: "Custom Audio"

                val (pcm, frames) = AudioDecoderHelper.decodeUriToStereo48k(ctx, uri)
                NativeDspBridge.safeLoadSoundboardPad(padIndex, pcm, frames)
                _pads.value = _pads.value.map { pad ->
                    if (pad.index == padIndex) {
                        val cleanLabel = displayName.substringBeforeLast('.').uppercase().take(12)
                        pad.copy(label = cleanLabel, customFileName = displayName)
                    } else pad
                }
                pushLocalTicker("Pad ${padIndex + 1} Loaded: $displayName", ActionCategory.SYSTEM)
            }.onFailure { err ->
                pushLocalTicker("Import Failed: ${err.localizedMessage ?: "Unsupported file"}", ActionCategory.FEEDBACK)
            }
        }
    }

    fun fadeOutAllPads() {
        if (_controlsLocked.value) return
        NativeDspBridge.safeFadeOutAllPads()
    }

    fun setSoundboardMasterGain(gain: Float) {
        if (_controlsLocked.value) return
        val g = gain.coerceIn(0f, 1.35f)
        _soundboardMasterGain.value = g
        NativeDspBridge.safeSetSoundboardMasterGain(g)
    }

    fun toggleRecording() {
        if (_controlsLocked.value) return
        sessionRecorder.toggleRecording()
    }

    fun setRecordingFormat(format: RecordingFormat) {
        if (_controlsLocked.value) return
        sessionRecorder.setFormat(format)
    }

    fun deleteRecording(path: String) {
        sessionRecorder.deleteRecording(path)
    }

    fun reconnectUsb() {
        if (hasMicPermission) {
            usbRouter.forceReconnect()
        }
    }

    override fun onCleared() {
        super.onCleared()
        telemetryJob?.cancel()
        sessionRecorder.stopRecording()
        usbRouter.stopWatchdog()
        batteryMonitor.stop()
        NativeDspBridge.safeDestroy()
    }
}
