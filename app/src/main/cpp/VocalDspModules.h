#pragma once

#include "DspMath.h"
#include "Radix2Fft.h"
#include "LufsMeter.h"
#include "SoundboardMixer.h"
#include "WavRecorderRing.h"
#include <array>
#include <atomic>
#include <cstdint>

namespace vocalcore {

enum class ActionCode : int32_t {
    AutoGateLocked = 1,
    AutoHpfAdjusted = 2,
    AutoEqMudCut = 3,
    AutoEqPresenceBoost = 4,
    SpeechDetectedDry = 5,
    SingingDetectedWet = 6,
    FeedbackNotchDeployed = 7,
    DeEsserEngaged = 8,
    PeakLimited = 9,
    AgcTargetLocked = 10,
    InputClippingWarn = 11,
    PresetLoaded = 12
};

enum class HealthStatus : int32_t {
    CrystalClear = 0,
    InputClipping = 1,
    FeedbackSuppressed = 2
};

struct ActionEvent {
    int32_t code = 0;
    float valueA = 0.0f;
    float valueB = 0.0f;
    uint64_t seq = 0;
};

struct DspControlParams {
    bool autopilotEnabled = true;
    bool fxEqEnabled = true;
    bool vocalMute = false;
    bool vocalDoublerEnabled = true;
    float inputTrimDb = 0.0f;
    float masterOutputGain = 0.90f;

    // Manual override values (used when autopilotEnabled == false or as offsets)
    float manualGateThresholdDb = -52.0f;
    float manualHpfHz = 90.0f;
    float manualDeEsserAmount = 0.55f;   // 0..1
    float manualCompAmount = 0.55f;      // 0..1
    float manualReverbMix = 0.28f;       // 0..1
    float manualDelayMix = 0.14f;        // 0..1
    float manualDoublerAmount = 0.55f;   // 0..1
    float delayBpm = 120.0f;
    std::array<float, 6> manualEqDb{};   // 110, 290, 650, 1800, 3200, 10500 Hz
};

struct TelemetrySnapshot {
    float inputPeakDbfs = -96.0f;
    float outputPeakDbfs = -96.0f;
    float noiseFloorDbfs = -72.0f;
    float activeGateThreshDb = -52.0f;
    float activeHpfHz = 90.0f;
    float compGainReductionDb = 0.0f;
    float deEsserGainReductionDb = 0.0f;
    float agcGainDb = 0.0f;
    float momentaryLufs = -70.0f;
    float shortTermLufs = -70.0f;
    float integratedLufs = -70.0f;
    float singingConfidence = 0.0f; // 0 = Speech, 1 = Singing
    float reverbDuckFactor = 0.0f;  // 0..1
    float activeReverbMix = 0.0f;
    float activeDelayMix = 0.0f;
    int32_t activeNotchCount = 0;
    float activeNotchFreqs[4]{0.0f, 0.0f, 0.0f, 0.0f};
    int32_t healthStatus = 0;
    bool gateOpen = false;
    bool isFemaleTimbre = false;
    uint8_t soundboardPlayingMask = 0;
    float rawFftBands[Radix2Fft1024::kDisplayBands]{};
    float procFftBands[Radix2Fft1024::kDisplayBands]{};
    float eqCurveBands[Radix2Fft1024::kDisplayBands]{};
    float eqBandGainsDb[6]{};
};

class StereoReverb {
public:
    static constexpr size_t kMaxPreDelay = 4800; // 100ms @ 48kHz
    static constexpr size_t kNumCombs = 8;
    static constexpr size_t kNumAllpass = 4;

    void init(float sampleRate);
    void reset();
    void process(float inMono, float& outL, float& outR, float roomSize, float damping);

private:
    struct Comb {
        std::array<float, 4096> buf{};
        size_t size = 1024;
        size_t idx = 0;
        float filterStore = 0.0f;

        inline float process(float input, float feedback, float damp) {
            const float output = buf[idx];
            filterStore = output * (1.0f - damp) + filterStore * damp;
            buf[idx] = input + filterStore * feedback + 1e-24f;
            if (++idx >= size) idx = 0;
            return output;
        }
    };

    struct Allpass {
        std::array<float, 1536> buf{};
        size_t size = 512;
        size_t idx = 0;

        inline float process(float input) {
            const float bufOut = buf[idx];
            const float output = -input + bufOut;
            buf[idx] = input + bufOut * 0.5f + 1e-24f;
            if (++idx >= size) idx = 0;
            return output;
        }
    };

    std::array<float, kMaxPreDelay> preDelayBuf_{};
    size_t preDelayWrite_ = 0;
    size_t preDelaySamples_ = 1440; // 30ms @ 48kHz
    std::array<Comb, kNumCombs> combsL_{};
    std::array<Comb, kNumCombs> combsR_{};
    std::array<Allpass, kNumAllpass> allpassL_{};
    std::array<Allpass, kNumAllpass> allpassR_{};
    BiquadFilter wetHpfL_, wetHpfR_;
};

class TempoStereoDelay {
public:
    static constexpr size_t kMaxDelaySamples = 96000; // 2.0s @ 48kHz

    void init(float sampleRate);
    void reset();
    void process(float inMono, float bpm, float& outL, float& outR);

private:
    float sampleRate_ = kDefaultSampleRate;
    std::array<float, kMaxDelaySamples> bufL_{};
    std::array<float, kMaxDelaySamples> bufR_{};
    size_t writeIdx_ = 0;
    BiquadFilter fbLowpassL_, fbLowpassR_;
    OnePoleSmoother delaySmoother_;
};

class StereoVocalDoubler {
public:
    static constexpr size_t kMaxBuf = 4096;

    void init(float sampleRate);
    void reset();
    void process(float inMono, float& outL, float& outR);

private:
    float sampleRate_ = kDefaultSampleRate;
    std::array<float, kMaxBuf> buf_{};
    size_t writeIdx_ = 0;
    float lfoPhase_ = 0.0f;
};

class VocalDspChain {
public:
    static constexpr std::array<float, 6> kEqFreqs = {110.0f, 290.0f, 650.0f, 1800.0f, 3200.0f, 10500.0f};
    static constexpr std::array<float, 6> kEqQs    = {0.85f,  1.45f,  1.30f, 1.15f,  1.35f,  0.75f};

    void init(float sampleRate = kDefaultSampleRate);
    void reset();

    void updateControlParams(const DspControlParams& params);

    // Processes one block of input samples into stereo output buffer (interleaved L, R)
    void processBlock(const float* monoIn,
                      float* stereoOutInterleaved,
                      int32_t numFrames,
                      SoundboardMixer& soundboard,
                      WavRecorderRing& recorder);

    void copyTelemetry(TelemetrySnapshot& out) const;
    bool popActionEvent(ActionEvent& out);

private:
    void runAnalysisFrame();
    void updateAutonomousEq();
    void runFeedbackHunter();
    float estimatePitchStability();
    void pushAction(ActionCode code, float a, float b);

    float sampleRate_ = kDefaultSampleRate;
    DspControlParams params_{};

    // DSP Filters
    BiquadFilter hpf_;
    BiquadFilter notchFilters_[4];
    float notchFreqs_[4]{0.0f, 0.0f, 0.0f, 0.0f};
    float notchHoldSec_[4]{0.0f, 0.0f, 0.0f, 0.0f};
    bool notchActive_[4]{false, false, false, false};

    std::array<BiquadFilter, 6> eqBands_{};
    std::array<float, 6> targetEqDb_{};
    std::array<float, 6> currentEqDb_{};

    // De-esser sidechain & attenuation filter
    BiquadFilter deEssSidechainBp_;
    BiquadFilter deEssVocalBp_;
    BiquadFilter deEssAttenFilter_;
    float deEssSibilanceEnv_ = 0.0f;
    float deEssVocalEnv_ = 0.0f;
    float deEssCurrentCutDb_ = 0.0f;

    // Noise Gate & Floor Estimator
    float noiseFloorLin_ = 0.0003f; // ~ -70 dBFS
    float gateEnvLin_ = 0.0f;
    float gateGain_ = 0.0f;
    int32_t gateHoldSamples_ = 0;
    float activeGateThreshDb_ = -52.0f;
    float activeHpfHz_ = 90.0f;

    // AGC + Vocal Compressor + Brickwall Limiter
    float agcGainLin_ = 1.0f;
    float compEnvDb_ = -60.0f;
    float compGrDb_ = 0.0f;
    float limiterGain_ = 1.0f;

    // Classifier (Singing vs Speech)
    float speechSingingScore_ = 0.35f; // smooth 0..1
    bool lastWasSinging_ = false;
    float activeEnergyRatio_ = 0.0f;
    float zcrSmooth_ = 0.0f;
    float prevSample_ = 0.0f;

    // Effects
    StereoReverb reverb_;
    TempoStereoDelay delay_;
    StereoVocalDoubler doubler_;
    OnePoleSmoother reverbMixSmoother_;
    OnePoleSmoother delayMixSmoother_;
    OnePoleSmoother doublerMixSmoother_;
    OnePoleSmoother masterGainSmoother_;
    OnePoleSmoother muteSmoother_;
    float reverbDuckEnv_ = 0.0f;

    // FFT & Analysis buffers
    Radix2Fft1024 fft_;
    std::array<float, Radix2Fft1024::kSize> rawRing_{};
    std::array<float, Radix2Fft1024::kSize> procRing_{};
    size_t analysisWrite_ = 0;
    size_t hopCounter_ = 0;
    std::array<float, Radix2Fft1024::kBins> rawMag512_{};
    std::array<float, Radix2Fft1024::kBins> procMag512_{};
    std::array<float, Radix2Fft1024::kDisplayBands> rawDisplay64_{};
    std::array<float, Radix2Fft1024::kDisplayBands> procDisplay64_{};
    std::array<float, Radix2Fft1024::kDisplayBands> eqCurve64_{};
    std::array<uint8_t, Radix2Fft1024::kBins> feedbackPersistCount_{};

    // LUFS
    LufsMeter lufsMeter_;

    // Metering & Health
    float inPeakLin_ = 0.0f;
    float outPeakLin_ = 0.0f;
    float inputClipHoldSec_ = 0.0f;
    float feedbackBannerHoldSec_ = 0.0f;
    bool isFemaleTimbre_ = false;

    // Telemetry lock-free copy & action queue
    mutable std::atomic_flag telemetryLock_ = ATOMIC_FLAG_INIT;
    TelemetrySnapshot snapshot_{};
    SpscRingBuffer<ActionEvent, 64> actionQueue_;
    uint64_t actionSeq_ = 0;
    uint32_t analysisCounter_ = 0;
};

} // namespace vocalcore
