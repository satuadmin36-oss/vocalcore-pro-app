package com.vocalcore.console.audio

enum class HealthStatus(val code: Int, val label: String) {
    CRYSTAL_CLEAR(0, "CRYSTAL CLEAR - OPTIMAL"),
    INPUT_CLIPPING(1, "INPUT CLIPPING - LOWER SOUNDCARD MIC"),
    FEEDBACK_SUPPRESSED(2, "FEEDBACK SUPPRESSED");

    companion object {
        fun fromCode(code: Int): HealthStatus =
            entries.firstOrNull { it.code == code } ?: CRYSTAL_CLEAR
    }
}

data class DspTelemetrySnapshot(
    val inputPeakDbfs: Float = -96f,
    val outputPeakDbfs: Float = -96f,
    val noiseFloorDbfs: Float = -72f,
    val activeGateThreshDb: Float = -52f,
    val activeHpfHz: Float = 90f,
    val compGainReductionDb: Float = 0f,
    val deEsserGainReductionDb: Float = 0f,
    val agcGainDb: Float = 0f,
    val momentaryLufs: Float = -70f,
    val shortTermLufs: Float = -70f,
    val integratedLufs: Float = -70f,
    val singingConfidence: Float = 0.35f,
    val reverbDuckFactor: Float = 0f,
    val activeReverbMix: Float = 0.24f,
    val activeDelayMix: Float = 0.10f,
    val activeNotchCount: Int = 0,
    val activeNotchFreqs: List<Float> = emptyList(),
    val healthStatus: HealthStatus = HealthStatus.CRYSTAL_CLEAR,
    val gateOpen: Boolean = false,
    val isFemaleTimbre: Boolean = false,
    val soundboardPlayingMask: Int = 0,
    val sampleRate: Int = 48000,
    val bufferFrames: Int = 96,
    val roundTripLatencyMs: Float = 4.2f,
    val cpuDspLoadPercent: Float = 0f,
    val isRunning: Boolean = false,
    val isExclusiveMode: Boolean = false,
    val streamDisconnected: Boolean = false,
    val eqBandGainsDb: FloatArray = FloatArray(6),
    val rawFftBands: FloatArray = FloatArray(64) { -96f },
    val procFftBands: FloatArray = FloatArray(64) { -96f },
    val eqCurveBands: FloatArray = FloatArray(64)
)

data class DspActionTickerItem(
    val id: Long,
    val timestamp: String,
    val message: String,
    val category: ActionCategory
)

enum class ActionCategory {
    GATE, EQ, MODE, FEEDBACK, DYNAMICS, SYSTEM
}

object NativeDspBridge {
    @Volatile
    var isLoaded: Boolean = false
        private set

    @Volatile
    var loadError: String? = null
        private set

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (isLoaded) return true
        return try {
            runCatching { System.loadLibrary("c++_shared") }
            System.loadLibrary("vocalcore_dsp")
            isLoaded = true
            loadError = null
            true
        } catch (t: Throwable) {
            isLoaded = false
            loadError = t.localizedMessage ?: t::class.java.simpleName
            false
        }
    }

    external fun nativeCreate()
    external fun nativeDestroy()
    external fun nativeStart(inputDeviceId: Int, outputDeviceId: Int): Boolean
    external fun nativeStop()

    external fun nativeUpdateControls(
        autopilotEnabled: Boolean,
        fxEqEnabled: Boolean,
        vocalMute: Boolean,
        vocalDoublerEnabled: Boolean,
        inputTrimDb: Float,
        masterOutputGain: Float,
        manualGateThreshDb: Float,
        manualHpfHz: Float,
        manualDeEsserAmount: Float,
        manualCompAmount: Float,
        manualReverbMix: Float,
        manualDelayMix: Float,
        manualDoublerAmount: Float,
        delayBpm: Float,
        manualEqDbArray: FloatArray
    )

    external fun nativeLoadSoundboardPad(
        padIndex: Int,
        stereoPcmInterleaved: FloatArray?,
        numFrames: Int
    )

    external fun nativeTriggerPad(padIndex: Int)
    external fun nativeStopPad(padIndex: Int)
    external fun nativeFadeOutAllPads()
    external fun nativeSetPadLoop(padIndex: Int, loop: Boolean)
    external fun nativeSetPadGain(padIndex: Int, gain: Float)
    external fun nativeSetSoundboardMasterGain(gain: Float)

    external fun nativeSetRecording(active: Boolean)
    external fun nativeDrainRecordedAudio(outBuffer: FloatArray): Int
    external fun nativeFinalizeWavFile(filePath: String): Boolean

    external fun nativeReadTelemetry(outPacked: FloatArray)
    external fun nativePopActionEvent(outEvent: FloatArray): Boolean

    fun safeCreate(): Boolean = try {
        if (!ensureLoaded()) false else {
            nativeCreate()
            true
        }
    } catch (t: Throwable) {
        loadError = t.localizedMessage ?: t::class.java.simpleName
        false
    }

    fun safeDestroy() {
        if (!isLoaded) return
        try {
            nativeDestroy()
        } catch (_: Throwable) {
        }
    }

    fun safeStart(inputDeviceId: Int, outputDeviceId: Int): Boolean = try {
        if (!ensureLoaded()) false else nativeStart(inputDeviceId, outputDeviceId)
    } catch (t: Throwable) {
        loadError = t.localizedMessage ?: t::class.java.simpleName
        false
    }

    fun safeStop() {
        if (!isLoaded) return
        try {
            nativeStop()
        } catch (_: Throwable) {
        }
    }

    fun safeUpdateControls(
        autopilotEnabled: Boolean,
        fxEqEnabled: Boolean,
        vocalMute: Boolean,
        vocalDoublerEnabled: Boolean,
        inputTrimDb: Float,
        masterOutputGain: Float,
        manualGateThreshDb: Float,
        manualHpfHz: Float,
        manualDeEsserAmount: Float,
        manualCompAmount: Float,
        manualReverbMix: Float,
        manualDelayMix: Float,
        manualDoublerAmount: Float,
        delayBpm: Float,
        manualEqDbArray: FloatArray
    ) {
        if (!isLoaded) return
        try {
            nativeUpdateControls(
                autopilotEnabled,
                fxEqEnabled,
                vocalMute,
                vocalDoublerEnabled,
                inputTrimDb,
                masterOutputGain,
                manualGateThreshDb,
                manualHpfHz,
                manualDeEsserAmount,
                manualCompAmount,
                manualReverbMix,
                manualDelayMix,
                manualDoublerAmount,
                delayBpm,
                manualEqDbArray
            )
        } catch (_: Throwable) {
        }
    }

    fun safeLoadSoundboardPad(padIndex: Int, stereoPcmInterleaved: FloatArray?, numFrames: Int) {
        if (!isLoaded) return
        try {
            nativeLoadSoundboardPad(padIndex, stereoPcmInterleaved, numFrames)
        } catch (_: Throwable) {
        }
    }

    fun safeTriggerPad(padIndex: Int) {
        if (!isLoaded) return
        try {
            nativeTriggerPad(padIndex)
        } catch (_: Throwable) {
        }
    }

    fun safeStopPad(padIndex: Int) {
        if (!isLoaded) return
        try {
            nativeStopPad(padIndex)
        } catch (_: Throwable) {
        }
    }

    fun safeFadeOutAllPads() {
        if (!isLoaded) return
        try {
            nativeFadeOutAllPads()
        } catch (_: Throwable) {
        }
    }

    fun safeSetPadLoop(padIndex: Int, loop: Boolean) {
        if (!isLoaded) return
        try {
            nativeSetPadLoop(padIndex, loop)
        } catch (_: Throwable) {
        }
    }

    fun safeSetPadGain(padIndex: Int, gain: Float) {
        if (!isLoaded) return
        try {
            nativeSetPadGain(padIndex, gain)
        } catch (_: Throwable) {
        }
    }

    fun safeSetSoundboardMasterGain(gain: Float) {
        if (!isLoaded) return
        try {
            nativeSetSoundboardMasterGain(gain)
        } catch (_: Throwable) {
        }
    }

    fun safeSetRecording(active: Boolean) {
        if (!isLoaded) return
        try {
            nativeSetRecording(active)
        } catch (_: Throwable) {
        }
    }

    fun safeDrainRecordedAudio(outBuffer: FloatArray): Int {
        if (!isLoaded) return 0
        return try {
            nativeDrainRecordedAudio(outBuffer)
        } catch (_: Throwable) {
            0
        }
    }

    fun safeFinalizeWavFile(filePath: String): Boolean {
        if (!isLoaded) return false
        return try {
            nativeFinalizeWavFile(filePath)
        } catch (_: Throwable) {
            false
        }
    }

    fun safeReadTelemetry(outPacked: FloatArray): Boolean {
        if (!isLoaded) return false
        return try {
            nativeReadTelemetry(outPacked)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun safePopActionEvent(outEvent: FloatArray): Boolean {
        if (!isLoaded) return false
        return try {
            nativePopActionEvent(outEvent)
        } catch (_: Throwable) {
            false
        }
    }

    fun unpackTelemetry(buf: FloatArray): DspTelemetrySnapshot {
        val notches = mutableListOf<Float>()
        val nCount = buf[15].toInt().coerceIn(0, 4)
        for (i in 0 until nCount) {
            if (buf[27 + i] > 0f) notches.add(buf[27 + i])
        }
        return DspTelemetrySnapshot(
            inputPeakDbfs = buf[0],
            outputPeakDbfs = buf[1],
            noiseFloorDbfs = buf[2],
            activeGateThreshDb = buf[3],
            activeHpfHz = buf[4],
            compGainReductionDb = buf[5],
            deEsserGainReductionDb = buf[6],
            agcGainDb = buf[7],
            momentaryLufs = buf[8],
            shortTermLufs = buf[9],
            integratedLufs = buf[10],
            singingConfidence = buf[11],
            reverbDuckFactor = buf[12],
            activeReverbMix = buf[13],
            activeDelayMix = buf[14],
            activeNotchCount = nCount,
            activeNotchFreqs = notches,
            healthStatus = HealthStatus.fromCode(buf[16].toInt()),
            gateOpen = buf[17] > 0.5f,
            isFemaleTimbre = buf[18] > 0.5f,
            soundboardPlayingMask = buf[19].toInt(),
            sampleRate = buf[20].toInt().takeIf { it > 0 } ?: 48000,
            bufferFrames = buf[21].toInt().takeIf { it > 0 } ?: 96,
            roundTripLatencyMs = buf[22],
            cpuDspLoadPercent = buf[23],
            isRunning = buf[24] > 0.5f,
            isExclusiveMode = buf[25] > 0.5f,
            streamDisconnected = buf[26] > 0.5f,
            eqBandGainsDb = buf.copyOfRange(31, 37),
            rawFftBands = buf.copyOfRange(37, 101),
            procFftBands = buf.copyOfRange(101, 165),
            eqCurveBands = buf.copyOfRange(165, 229)
        )
    }

    fun formatActionEvent(evt: FloatArray): Pair<String, ActionCategory> {
        val code = evt[0].toInt()
        val a = evt[1]
        val b = evt[2]
        return when (code) {
            1 -> "Auto-Gate locked at ${a.toInt()}dB (HPF ${b.toInt()}Hz)" to ActionCategory.GATE
            2 -> "Auto-HPF tuned to ${a.toInt()}Hz" to ActionCategory.GATE
            3 -> "Auto-EQ: Cut ${a.toInt()}Hz ${String.format("%.1f", b)}dB" to ActionCategory.EQ
            4 -> "Auto-EQ: Boost ${a.toInt()}Hz +${String.format("%.1f", b)}dB" to ActionCategory.EQ
            5 -> "Speech Detected: Reverb Ducked ${a.toInt()}% (Auto-Dry)" to ActionCategory.MODE
            6 -> "Singing Detected (${a.toInt()}%): Studio Reverb Engaged" to ActionCategory.MODE
            7 -> "Feedback ${a.toInt()}Hz Notch ${b.toInt()}dB (<15ms)" to ActionCategory.FEEDBACK
            8 -> "De-Esser: Tamed 6.8kHz ${String.format("%.1f", a)}dB" to ActionCategory.DYNAMICS
            9 -> "Peak Limited -0.5dB (GR ${String.format("%.1f", b)}dB)" to ActionCategory.DYNAMICS
            10 -> "AGC Target Locked at -14 LUFS" to ActionCategory.DYNAMICS
            11 -> "Input Clipping (${String.format("%.1f", a)}dBFS) - Lower Mic Gain" to ActionCategory.FEEDBACK
            else -> "DSP Engine Calibrated" to ActionCategory.SYSTEM
        }
    }
}
