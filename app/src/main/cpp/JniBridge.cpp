#include <jni.h>
#include "OboeAudioEngine.h"
#include <memory>
#include <vector>

namespace {
std::unique_ptr<vocalcore::OboeAudioEngine> gEngine;
}

extern "C" {

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeCreate(JNIEnv*, jobject) {
    if (!gEngine) {
        gEngine = std::make_unique<vocalcore::OboeAudioEngine>();
    }
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeDestroy(JNIEnv*, jobject) {
    if (gEngine) {
        gEngine->stop();
        gEngine.reset();
    }
}

JNIEXPORT jboolean JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeStart(JNIEnv*,
                                                             jobject,
                                                             jint inputDeviceId,
                                                             jint outputDeviceId) {
    if (!gEngine) {
        gEngine = std::make_unique<vocalcore::OboeAudioEngine>();
    }
    return gEngine->start(inputDeviceId, outputDeviceId) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeStop(JNIEnv*, jobject) {
    if (gEngine) {
        gEngine->stop();
    }
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeUpdateControls(
        JNIEnv* env,
        jobject,
        jboolean autopilotEnabled,
        jboolean fxEqEnabled,
        jboolean vocalMute,
        jboolean vocalDoublerEnabled,
        jfloat inputTrimDb,
        jfloat masterOutputGain,
        jfloat manualGateThreshDb,
        jfloat manualHpfHz,
        jfloat manualDeEsserAmount,
        jfloat manualCompAmount,
        jfloat manualReverbMix,
        jfloat manualDelayMix,
        jfloat manualDoublerAmount,
        jfloat delayBpm,
        jfloatArray manualEqDbArray) {
    if (!gEngine) return;

    vocalcore::DspControlParams p;
    p.autopilotEnabled = (autopilotEnabled == JNI_TRUE);
    p.fxEqEnabled = (fxEqEnabled == JNI_TRUE);
    p.vocalMute = (vocalMute == JNI_TRUE);
    p.vocalDoublerEnabled = (vocalDoublerEnabled == JNI_TRUE);
    p.inputTrimDb = inputTrimDb;
    p.masterOutputGain = masterOutputGain;
    p.manualGateThresholdDb = manualGateThreshDb;
    p.manualHpfHz = manualHpfHz;
    p.manualDeEsserAmount = manualDeEsserAmount;
    p.manualCompAmount = manualCompAmount;
    p.manualReverbMix = manualReverbMix;
    p.manualDelayMix = manualDelayMix;
    p.manualDoublerAmount = manualDoublerAmount;
    p.delayBpm = delayBpm;

    if (manualEqDbArray != nullptr && env->GetArrayLength(manualEqDbArray) >= 6) {
        jfloat* eqPtr = env->GetFloatArrayElements(manualEqDbArray, nullptr);
        if (eqPtr != nullptr) {
            for (int i = 0; i < 6; ++i) {
                p.manualEqDb[i] = eqPtr[i];
            }
            env->ReleaseFloatArrayElements(manualEqDbArray, eqPtr, JNI_ABORT);
        }
    }
    gEngine->setControlParams(p);
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeLoadSoundboardPad(
        JNIEnv* env,
        jobject,
        jint padIndex,
        jfloatArray stereoPcmInterleaved,
        jint numFrames) {
    if (!gEngine) return;
    if (stereoPcmInterleaved == nullptr || numFrames <= 0) {
        gEngine->soundboard().setPadBuffer(padIndex, nullptr, 0);
        return;
    }
    jfloat* ptr = env->GetFloatArrayElements(stereoPcmInterleaved, nullptr);
    if (ptr != nullptr) {
        gEngine->soundboard().setPadBuffer(padIndex, ptr, static_cast<size_t>(numFrames));
        env->ReleaseFloatArrayElements(stereoPcmInterleaved, ptr, JNI_ABORT);
    }
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeTriggerPad(JNIEnv*, jobject, jint padIndex) {
    if (gEngine) gEngine->soundboard().triggerPad(padIndex);
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeStopPad(JNIEnv*, jobject, jint padIndex) {
    if (gEngine) gEngine->soundboard().stopPad(padIndex);
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeFadeOutAllPads(JNIEnv*, jobject) {
    if (gEngine) gEngine->soundboard().fadeOutAll();
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeSetPadLoop(JNIEnv*, jobject, jint padIndex, jboolean loop) {
    if (gEngine) gEngine->soundboard().setPadLoop(padIndex, loop == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeSetPadGain(JNIEnv*, jobject, jint padIndex, jfloat gain) {
    if (gEngine) gEngine->soundboard().setPadGain(padIndex, gain);
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeSetSoundboardMasterGain(JNIEnv*, jobject, jfloat gain) {
    if (gEngine) gEngine->soundboard().setMasterGain(gain);
}

JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeSetRecording(JNIEnv*, jobject, jboolean active) {
    if (gEngine) gEngine->recorder().setRecording(active == JNI_TRUE);
}

JNIEXPORT jint JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeDrainRecordedAudio(JNIEnv* env,
                                                                          jobject,
                                                                          jfloatArray outBuffer) {
    if (!gEngine || outBuffer == nullptr) return 0;
    const jsize len = env->GetArrayLength(outBuffer);
    if (len <= 0) return 0;
    jfloat* ptr = env->GetFloatArrayElements(outBuffer, nullptr);
    if (!ptr) return 0;
    const size_t drained = gEngine->recorder().drainInterleaved(ptr, static_cast<size_t>(len));
    env->ReleaseFloatArrayElements(outBuffer, ptr, 0);
    return static_cast<jint>(drained);
}

JNIEXPORT jboolean JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeFinalizeWavFile(JNIEnv* env,
                                                                       jobject,
                                                                       jstring filePath) {
    if (filePath == nullptr) return JNI_FALSE;
    const char* pathChars = env->GetStringUTFChars(filePath, nullptr);
    if (pathChars == nullptr) return JNI_FALSE;
    const bool ok = vocalcore::WavRecorderRing::finalizeWav24Header(pathChars, 48000, 2);
    env->ReleaseStringUTFChars(filePath, pathChars);
    return ok ? JNI_TRUE : JNI_FALSE;
}

/**
 * Packs scalars + 64 raw FFT + 64 proc FFT + 64 EQ curve + 6 band gains + 4 notch freqs into a single
 * preallocated FloatArray (224 floats total) for zero-allocation 60fps UI polling.
 */
JNIEXPORT void JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativeReadTelemetry(JNIEnv* env,
                                                                     jobject,
                                                                     jfloatArray outPacked) {
    if (!gEngine || outPacked == nullptr) return;
    if (env->GetArrayLength(outPacked) < 226) return;

    vocalcore::TelemetrySnapshot snap;
    vocalcore::EngineHardwareStats hw;
    gEngine->getTelemetry(snap, hw);

    jfloat* p = env->GetFloatArrayElements(outPacked, nullptr);
    if (!p) return;

    // Scalars [0..23]
    p[0] = snap.inputPeakDbfs;
    p[1] = snap.outputPeakDbfs;
    p[2] = snap.noiseFloorDbfs;
    p[3] = snap.activeGateThreshDb;
    p[4] = snap.activeHpfHz;
    p[5] = snap.compGainReductionDb;
    p[6] = snap.deEsserGainReductionDb;
    p[7] = snap.agcGainDb;
    p[8] = snap.momentaryLufs;
    p[9] = snap.shortTermLufs;
    p[10] = snap.integratedLufs;
    p[11] = snap.singingConfidence;
    p[12] = snap.reverbDuckFactor;
    p[13] = snap.activeReverbMix;
    p[14] = snap.activeDelayMix;
    p[15] = static_cast<float>(snap.activeNotchCount);
    p[16] = static_cast<float>(snap.healthStatus);
    p[17] = snap.gateOpen ? 1.0f : 0.0f;
    p[18] = snap.isFemaleTimbre ? 1.0f : 0.0f;
    p[19] = static_cast<float>(snap.soundboardPlayingMask);
    p[20] = static_cast<float>(hw.sampleRate);
    p[21] = static_cast<float>(hw.bufferFrames);
    p[22] = hw.roundTripLatencyMs;
    p[23] = hw.cpuDspLoadPercent;
    p[24] = hw.isRunning ? 1.0f : 0.0f;
    p[25] = hw.isExclusiveMode ? 1.0f : 0.0f;
    p[26] = hw.streamDisconnected ? 1.0f : 0.0f;

    // 4 Notch freqs [27..30]
    for (int i = 0; i < 4; ++i) p[27 + i] = snap.activeNotchFreqs[i];
    // 6 EQ band gains [31..36]
    for (int i = 0; i < 6; ++i) p[31 + i] = snap.eqBandGainsDb[i];
    // 64 Raw FFT [37..100]
    for (int i = 0; i < 64; ++i) p[37 + i] = snap.rawFftBands[i];
    // 64 Proc FFT [101..164]
    for (int i = 0; i < 64; ++i) p[101 + i] = snap.procFftBands[i];
    // 64 EQ Curve [165..228] -> total 229 if needed; check length safely
    const jsize len = env->GetArrayLength(outPacked);
    if (len >= 229) {
        for (int i = 0; i < 64; ++i) p[165 + i] = snap.eqCurveBands[i];
    }

    env->ReleaseFloatArrayElements(outPacked, p, 0);
}

JNIEXPORT jboolean JNICALL
Java_com_vocalcore_console_audio_NativeDspBridge_nativePopActionEvent(JNIEnv* env,
                                                                      jobject,
                                                                      jfloatArray outEvent) {
    if (!gEngine || outEvent == nullptr || env->GetArrayLength(outEvent) < 4) return JNI_FALSE;
    vocalcore::ActionEvent evt;
    if (!gEngine->popActionEvent(evt)) return JNI_FALSE;
    jfloat* p = env->GetFloatArrayElements(outEvent, nullptr);
    if (!p) return JNI_FALSE;
    p[0] = static_cast<float>(evt.code);
    p[1] = evt.valueA;
    p[2] = evt.valueB;
    p[3] = static_cast<float>(evt.seq & 0xFFFFFF);
    env->ReleaseFloatArrayElements(outEvent, p, 0);
    return JNI_TRUE;
}

} // extern "C"
