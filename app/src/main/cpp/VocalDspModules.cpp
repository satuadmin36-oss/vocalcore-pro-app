#include "VocalDspModules.h"
#include <algorithm>
#include <cmath>

namespace vocalcore {

// ===================== StereoReverb =====================
void StereoReverb::init(float sampleRate) {
    const float srScale = sampleRate / 48000.0f;
    static constexpr size_t kCombLengthsL[kNumCombs] = {1213, 1307, 1399, 1483, 1559, 1621, 1693, 1777};
    static constexpr size_t kAllpassLengthsL[kNumAllpass] = {241, 359, 479, 599};

    preDelaySamples_ = static_cast<size_t>(clampf(0.030f * sampleRate, 1.0f, static_cast<float>(kMaxPreDelay - 1)));
    for (size_t i = 0; i < kNumCombs; ++i) {
        const size_t lenL = static_cast<size_t>(kCombLengthsL[i] * srScale);
        const size_t lenR = static_cast<size_t>((kCombLengthsL[i] + 29) * srScale);
        combsL_[i].size = (lenL < 4096) ? lenL : 4095;
        combsR_[i].size = (lenR < 4096) ? lenR : 4095;
    }
    for (size_t i = 0; i < kNumAllpass; ++i) {
        const size_t lenL = static_cast<size_t>(kAllpassLengthsL[i] * srScale);
        const size_t lenR = static_cast<size_t>((kAllpassLengthsL[i] + 23) * srScale);
        allpassL_[i].size = (lenL < 1536) ? lenL : 1535;
        allpassR_[i].size = (lenR < 1536) ? lenR : 1535;
    }
    wetHpfL_.setHighPass(140.0f, 0.707f, sampleRate);
    wetHpfR_.setHighPass(140.0f, 0.707f, sampleRate);
    reset();
}

void StereoReverb::reset() {
    preDelayBuf_.fill(0.0f);
    preDelayWrite_ = 0;
    for (auto& c : combsL_) { c.buf.fill(0.0f); c.idx = 0; c.filterStore = 0.0f; }
    for (auto& c : combsR_) { c.buf.fill(0.0f); c.idx = 0; c.filterStore = 0.0f; }
    for (auto& a : allpassL_) { a.buf.fill(0.0f); a.idx = 0; }
    for (auto& a : allpassR_) { a.buf.fill(0.0f); a.idx = 0; }
    wetHpfL_.reset();
    wetHpfR_.reset();
}

void StereoReverb::process(float inMono, float& outL, float& outR, float roomSize, float damping) {
    const size_t readIdx = (preDelayWrite_ + kMaxPreDelay - preDelaySamples_) % kMaxPreDelay;
    const float preDelayed = preDelayBuf_[readIdx];
    preDelayBuf_[preDelayWrite_] = inMono;
    preDelayWrite_ = (preDelayWrite_ + 1) % kMaxPreDelay;

    const float feedback = clampf(0.72f + roomSize * 0.22f, 0.65f, 0.94f);
    const float damp = clampf(damping, 0.10f, 0.70f);
    const float inputScaled = preDelayed * 0.085f;

    float sumL = 0.0f;
    float sumR = 0.0f;
    for (size_t i = 0; i < kNumCombs; ++i) {
        sumL += combsL_[i].process(inputScaled, feedback, damp);
        sumR += combsR_[i].process(inputScaled, feedback, damp);
    }
    for (size_t i = 0; i < kNumAllpass; ++i) {
        sumL = allpassL_[i].process(sumL);
        sumR = allpassR_[i].process(sumR);
    }
    outL = wetHpfL_.process(sumL);
    outR = wetHpfR_.process(sumR);
}

// ===================== TempoStereoDelay =====================
void TempoStereoDelay::init(float sampleRate) {
    sampleRate_ = sampleRate;
    fbLowpassL_.setLowPass(3800.0f, 0.707f, sampleRate);
    fbLowpassR_.setLowPass(3200.0f, 0.707f, sampleRate);
    delaySmoother_.configure(60.0f, sampleRate);
    delaySmoother_.snap(0.25f * sampleRate); // 1/8 note @ 120bpm
    reset();
}

void TempoStereoDelay::reset() {
    bufL_.fill(0.0f);
    bufR_.fill(0.0f);
    writeIdx_ = 0;
    fbLowpassL_.reset();
    fbLowpassR_.reset();
}

void TempoStereoDelay::process(float inMono, float bpm, float& outL, float& outR) {
    const float safeBpm = clampf(bpm, 60.0f, 200.0f);
    // 1/4 note L, dotted-1/8 R ping-pong feel
    const float quarterSamples = clampf((60.0f / safeBpm) * sampleRate_, 2000.0f, static_cast<float>(kMaxDelaySamples - 4));
    const float smoothedDelay = delaySmoother_.process(quarterSamples);

    const size_t delayL = static_cast<size_t>(smoothedDelay);
    const size_t delayR = static_cast<size_t>(smoothedDelay * 0.75f);

    const size_t idxL = (writeIdx_ + kMaxDelaySamples - delayL) % kMaxDelaySamples;
    const size_t idxR = (writeIdx_ + kMaxDelaySamples - delayR) % kMaxDelaySamples;

    const float tapL = bufL_[idxL];
    const float tapR = bufR_[idxR];

    const float fbL = fbLowpassL_.process(tapR) * 0.28f;
    const float fbR = fbLowpassR_.process(tapL) * 0.26f;

    bufL_[writeIdx_] = inMono + fbL;
    bufR_[writeIdx_] = inMono * 0.85f + fbR;
    writeIdx_ = (writeIdx_ + 1) % kMaxDelaySamples;

    outL = tapL;
    outR = tapR;
}

// ===================== StereoVocalDoubler =====================
void StereoVocalDoubler::init(float sampleRate) {
    sampleRate_ = sampleRate;
    reset();
}

void StereoVocalDoubler::reset() {
    buf_.fill(0.0f);
    writeIdx_ = 0;
    lfoPhase_ = 0.0f;
}

void StereoVocalDoubler::process(float inMono, float& outL, float& outR) {
    buf_[writeIdx_] = inMono;

    lfoPhase_ += kTwoPi * 0.85f / sampleRate_;
    if (lfoPhase_ >= kTwoPi) lfoPhase_ -= kTwoPi;

    const float modL = std::sin(lfoPhase_);
    const float modR = std::sin(lfoPhase_ + 2.094f);

    const float delaySamplesL = (0.014f + 0.003f * modL) * sampleRate_; // ~14ms +/- 3ms
    const float delaySamplesR = (0.021f + 0.003f * modR) * sampleRate_; // ~21ms +/- 3ms

    auto readInterp = [&](float d) -> float {
        const float pos = static_cast<float>(writeIdx_) - d;
        const float wrapped = (pos < 0.0f) ? (pos + static_cast<float>(kMaxBuf)) : pos;
        const size_t i0 = static_cast<size_t>(wrapped) % kMaxBuf;
        const size_t i1 = (i0 + 1) % kMaxBuf;
        const float frac = wrapped - std::floor(wrapped);
        return buf_[i0] * (1.0f - frac) + buf_[i1] * frac;
    };

    outL = readInterp(delaySamplesL);
    outR = readInterp(delaySamplesR);
    writeIdx_ = (writeIdx_ + 1) % kMaxBuf;
}

// ===================== VocalDspChain =====================
void VocalDspChain::init(float sampleRate) {
    sampleRate_ = sampleRate;
    fft_.init(sampleRate);
    lufsMeter_.init(sampleRate);
    reverb_.init(sampleRate);
    delay_.init(sampleRate);
    doubler_.init(sampleRate);

    activeHpfHz_ = 90.0f;
    hpf_.setHighPass(activeHpfHz_, 0.707f, sampleRate);
    deEssSidechainBp_.setBandPass(6800.0f, 1.8f, sampleRate);
    deEssVocalBp_.setBandPass(1400.0f, 0.8f, sampleRate);
    deEssAttenFilter_.setBypass();

    for (size_t i = 0; i < 4; ++i) {
        notchFilters_[i].setBypass();
        notchActive_[i] = false;
        notchFreqs_[i] = 0.0f;
        notchHoldSec_[i] = 0.0f;
    }

    targetEqDb_.fill(0.0f);
    currentEqDb_.fill(0.0f);
    for (size_t i = 0; i < 6; ++i) {
        eqBands_[i].setBypass();
    }

    reverbMixSmoother_.configure(180.0f, sampleRate);
    delayMixSmoother_.configure(180.0f, sampleRate);
    doublerMixSmoother_.configure(120.0f, sampleRate);
    masterGainSmoother_.configure(25.0f, sampleRate);
    muteSmoother_.configure(15.0f, sampleRate);

    reverbMixSmoother_.snap(0.24f);
    delayMixSmoother_.snap(0.10f);
    doublerMixSmoother_.snap(0.18f);
    masterGainSmoother_.snap(0.90f);
    muteSmoother_.snap(1.0f);

    reset();
}

void VocalDspChain::reset() {
    hpf_.reset();
    for (auto& n : notchFilters_) n.reset();
    for (auto& eq : eqBands_) eq.reset();
    deEssSidechainBp_.reset();
    deEssVocalBp_.reset();
    deEssAttenFilter_.reset();
    reverb_.reset();
    delay_.reset();
    doubler_.reset();
    lufsMeter_.reset();
    rawRing_.fill(0.0f);
    procRing_.fill(0.0f);
    rawMag512_.fill(-96.0f);
    procMag512_.fill(-96.0f);
    rawDisplay64_.fill(-96.0f);
    procDisplay64_.fill(-96.0f);
    eqCurve64_.fill(0.0f);
    feedbackPersistCount_.fill(0);
    analysisWrite_ = 0;
    hopCounter_ = 0;
    noiseFloorLin_ = 0.0003f;
    gateEnvLin_ = 0.0f;
    gateGain_ = 0.0f;
    agcGainLin_ = 1.0f;
    compEnvDb_ = -60.0f;
    compGrDb_ = 0.0f;
    limiterGain_ = 1.0f;
    actionQueue_.clear();
}

void VocalDspChain::updateControlParams(const DspControlParams& params) {
    params_ = params;
}

void VocalDspChain::pushAction(ActionCode code, float a, float b) {
    ActionEvent evt;
    evt.code = static_cast<int32_t>(code);
    evt.valueA = a;
    evt.valueB = b;
    evt.seq = ++actionSeq_;
    actionQueue_.push(evt);
}

bool VocalDspChain::popActionEvent(ActionEvent& out) {
    return actionQueue_.pop(out);
}

void VocalDspChain::processBlock(const float* monoIn,
                                 float* stereoOutInterleaved,
                                 int32_t numFrames,
                                 SoundboardMixer& soundboard,
                                 WavRecorderRing& recorder) {
    const float trimLin = dbToLin(params_.inputTrimDb);
    const float gateAttCoeff = 1.0f - std::exp(-1.0f / (0.0025f * sampleRate_));
    const float gateRelCoeff = 1.0f - std::exp(-1.0f / (0.145f * sampleRate_));
    const float envFastCoeff = 1.0f - std::exp(-1.0f / (0.005f * sampleRate_));
    const float envSlowCoeff = 1.0f - std::exp(-1.0f / (0.080f * sampleRate_));
    const float agcSpeed = 1.0f - std::exp(-1.0f / (0.650f * sampleRate_));
    const float compAtt = 1.0f - std::exp(-1.0f / (0.008f * sampleRate_));
    const float compRel = 1.0f - std::exp(-1.0f / (0.110f * sampleRate_));
    const float duckAtt = 1.0f - std::exp(-1.0f / (0.015f * sampleRate_));
    const float duckRel = 1.0f - std::exp(-1.0f / (0.280f * sampleRate_));
    const float limRel = 1.0f - std::exp(-1.0f / (0.045f * sampleRate_));
    const float brickwallCeiling = dbToLin(-0.5f); // -0.5 dBFS

    float blockInPeak = 0.0f;
    float blockOutPeak = 0.0f;

    const float blockDurSec = static_cast<float>(numFrames) / sampleRate_;
    if (inputClipHoldSec_ > 0.0f) inputClipHoldSec_ = std::max(0.0f, inputClipHoldSec_ - blockDurSec);
    if (feedbackBannerHoldSec_ > 0.0f) feedbackBannerHoldSec_ = std::max(0.0f, feedbackBannerHoldSec_ - blockDurSec);

    for (int32_t i = 0; i < numFrames; ++i) {
        const float rawSample = monoIn[i] * trimLin;
        const float absRaw = std::fabs(rawSample);
        if (absRaw > blockInPeak) blockInPeak = absRaw;
        if (absRaw >= 0.97f) {
            if (inputClipHoldSec_ <= 0.1f) {
                pushAction(ActionCode::InputClippingWarn, linToDb(absRaw), 0.0f);
            }
            inputClipHoldSec_ = 2.0f;
        }

        // Write raw sample to FFT analysis ring
        rawRing_[analysisWrite_] = rawSample;

        // Track ZCR for speech/singing feature
        if ((rawSample >= 0.0f && prevSample_ < 0.0f) || (rawSample < 0.0f && prevSample_ >= 0.0f)) {
            zcrSmooth_ += 0.002f * (1.0f - zcrSmooth_);
        } else {
            zcrSmooth_ += 0.002f * (0.0f - zcrSmooth_);
        }
        prevSample_ = rawSample;

        // 1. HPF (80Hz - 110Hz adaptive or manual)
        float x = hpf_.process(rawSample);

        // 2. Anti-Feedback Surgical Notch Filters (up to 4)
        for (int n = 0; n < 4; ++n) {
            if (notchActive_[n]) {
                x = notchFilters_[n].process(x);
            }
        }

        // 3. Adaptive Noise Floor & Gate
        const float absX = std::fabs(x);
        gateEnvLin_ += ((absX > gateEnvLin_) ? envFastCoeff : envSlowCoeff) * (absX - gateEnvLin_);
        // Downward fast, upward ultra-slow noise floor estimator when signal is low
        if (gateEnvLin_ < noiseFloorLin_ * 2.5f) {
            if (gateEnvLin_ < noiseFloorLin_) {
                noiseFloorLin_ += 0.002f * (gateEnvLin_ - noiseFloorLin_);
            } else {
                noiseFloorLin_ += 0.00004f * (gateEnvLin_ - noiseFloorLin_);
            }
            noiseFloorLin_ = clampf(noiseFloorLin_, dbToLin(-84.0f), dbToLin(-36.0f));
        }

        const float noiseDb = linToDb(noiseFloorLin_);
        activeGateThreshDb_ = params_.autopilotEnabled
            ? clampf(noiseDb + 4.0f, -66.0f, -26.0f)
            : params_.manualGateThresholdDb;
        const float gateThreshLin = dbToLin(activeGateThreshDb_);

        if (gateEnvLin_ >= gateThreshLin) {
            gateHoldSamples_ = static_cast<int32_t>(0.050f * sampleRate_);
        } else if (gateHoldSamples_ > 0) {
            gateHoldSamples_--;
        }
        const float gateTarget = (gateHoldSamples_ > 0) ? 1.0f : 0.04f; // -28dB gentle floor rather than hard cut
        gateGain_ += ((gateTarget > gateGain_) ? gateAttCoeff : gateRelCoeff) * (gateTarget - gateGain_);
        x *= gateGain_;

        // 4. 6-Band Parametric EQ (bypassed when FX/EQ switch is OFF)
        if (params_.fxEqEnabled) {
            for (size_t b = 0; b < 6; ++b) {
                x = eqBands_[b].process(x);
            }
        }

        // 5. Self-Tuning Dynamic De-Esser (5.5kHz - 8.5kHz)
        const float sibSample = std::fabs(deEssSidechainBp_.process(x));
        const float vocSample = std::fabs(deEssVocalBp_.process(x));
        deEssSibilanceEnv_ += 0.015f * (sibSample - deEssSibilanceEnv_);
        deEssVocalEnv_ += 0.004f * (vocSample - deEssVocalEnv_);

        float targetDeEssCutDb = 0.0f;
        if (gateHoldSamples_ > 0 && deEssSibilanceEnv_ > 0.003f) {
            const float ratio = deEssSibilanceEnv_ / std::max(0.001f, deEssVocalEnv_);
            const float sensitivity = params_.autopilotEnabled ? 0.42f : clampf(0.85f - params_.manualDeEsserAmount * 0.6f, 0.2f, 0.9f);
            if (ratio > sensitivity) {
                const float excess = (ratio - sensitivity) * 14.0f;
                const float strength = params_.autopilotEnabled ? 1.0f : params_.manualDeEsserAmount;
                targetDeEssCutDb = -clampf(excess * strength, 0.0f, 9.5f);
            }
        }
        deEssCurrentCutDb_ += 0.04f * (targetDeEssCutDb - deEssCurrentCutDb_);
        if (std::fabs(deEssCurrentCutDb_) > 0.25f) {
            // Update filter periodically (every 32 samples) in run loop
            if ((i & 31) == 0) {
                deEssAttenFilter_.setPeakEq(6800.0f, 2.6f, deEssCurrentCutDb_, sampleRate_);
            }
            x = deEssAttenFilter_.process(x);
        }

        // 6. Auto-Gain Staging toward -14 LUFS + Vocal Compressor
        if (params_.autopilotEnabled && gateHoldSamples_ > 0) {
            const float shortLufs = lufsMeter_.shortTermLufs();
            if (shortLufs > -45.0f) {
                const float lufsErr = clampf(-14.0f - shortLufs, -10.0f, 12.0f);
                const float desiredAgc = clampf(dbToLin(lufsErr * 0.55f), 0.35f, 4.0f);
                agcGainLin_ += agcSpeed * (desiredAgc - agcGainLin_);
            }
        } else if (!params_.autopilotEnabled) {
            agcGainLin_ += agcSpeed * (1.0f - agcGainLin_);
        }
        x *= agcGainLin_;

        // Program-Dependent Soft-Knee Vocal Compressor
        const float xDb = linToDb(std::fabs(x));
        compEnvDb_ += ((xDb > compEnvDb_) ? compAtt : compRel) * (xDb - compEnvDb_);

        const float compThresh = params_.autopilotEnabled ? -18.0f : (-8.0f - params_.manualCompAmount * 22.0f);
        const float compRatio = params_.autopilotEnabled ? 3.2f : (1.5f + params_.manualCompAmount * 4.5f);
        const float knee = 6.0f;
        float grDb = 0.0f;
        const float over = compEnvDb_ - compThresh;
        if (over > -knee * 0.5f) {
            if (over < knee * 0.5f) {
                const float k = over + knee * 0.5f;
                grDb = ((1.0f / compRatio) - 1.0f) * (k * k) / (2.0f * knee);
            } else {
                grDb = over * ((1.0f / compRatio) - 1.0f);
            }
        }
        compGrDb_ = grDb;
        const float makeupDb = params_.autopilotEnabled ? 3.5f : (params_.manualCompAmount * 4.5f);
        x *= dbToLin(grDb + makeupDb);

        // 7. Context-Aware Smart Reverb, Tempo Delay & Stereo Vocal Doubler
        // Reverb ducking: loud dry vocal suppresses reverb tail so fast lyrics stay articulate
        const float dryLevel = std::fabs(x);
        reverbDuckEnv_ += ((dryLevel > reverbDuckEnv_) ? duckAtt : duckRel) * (dryLevel - reverbDuckEnv_);
        const float duckFactor = clampf(1.0f - reverbDuckEnv_ * 1.65f, 0.28f, 1.0f);

        float targetRevMix = 0.0f;
        float targetDelMix = 0.0f;
        if (params_.fxEqEnabled) {
            if (params_.autopilotEnabled) {
                // Singing (score ~1.0) -> rich Studio Reverb + subtle Delay
                // Speech (score ~0.0) -> 90% ducked Auto-Dry Host Mode
                const float singScale = clampf((speechSingingScore_ - 0.25f) / 0.65f, 0.0f, 1.0f);
                targetRevMix = 0.025f + singScale * 0.26f;
                targetDelMix = 0.008f + singScale * 0.11f;
            } else {
                targetRevMix = params_.manualReverbMix;
                targetDelMix = params_.manualDelayMix;
            }
        }

        const float activeRevMix = reverbMixSmoother_.process(targetRevMix) * duckFactor;
        const float activeDelMix = delayMixSmoother_.process(targetDelMix) * duckFactor;
        const float manualDblTarget = clampf(params_.manualDoublerAmount * 0.40f, 0.0f, 0.40f);
        const float activeDblMix = doublerMixSmoother_.process(
            (params_.fxEqEnabled && params_.vocalDoublerEnabled)
                ? (params_.autopilotEnabled ? (0.04f + 0.16f * speechSingingScore_) : manualDblTarget)
                : 0.0f
        );

        float revL = 0.0f, revR = 0.0f;
        reverb_.process(x, revL, revR, 0.72f, 0.36f);

        float delL = 0.0f, delR = 0.0f;
        delay_.process(x, params_.delayBpm, delL, delR);

        float dblL = 0.0f, dblR = 0.0f;
        doubler_.process(x, dblL, dblR);

        const float vocalMuteGain = muteSmoother_.process(params_.vocalMute ? 0.0f : 1.0f);
        const float masterGain = masterGainSmoother_.process(params_.masterOutputGain);

        float outL = (x * (1.0f - activeDblMix * 0.35f) + dblL * activeDblMix + revL * activeRevMix + delL * activeDelMix) * vocalMuteGain * masterGain;
        float outR = (x * (1.0f - activeDblMix * 0.35f) + dblR * activeDblMix + revR * activeRevMix + delR * activeDelMix) * vocalMuteGain * masterGain;

        // 8. Mix 8-Pad Stereo Soundboard & BGM Loop Deck cleanly into USB Stereo Output
        soundboard.mixSample(outL, outR);

        // 9. -0.5 dB Brickwall True-Peak Limiter
        const float stereoPeak = std::max(std::fabs(outL), std::fabs(outR));
        if (stereoPeak > brickwallCeiling) {
            const float needed = brickwallCeiling / stereoPeak;
            if (needed < limiterGain_) {
                limiterGain_ = needed;
            }
            if ((i & 127) == 0 && needed < 0.90f) {
                pushAction(ActionCode::PeakLimited, -0.5f, linToDb(needed));
            }
        } else {
            limiterGain_ += limRel * (1.0f - limiterGain_);
        }

        outL = fastTanh(outL * limiterGain_ / brickwallCeiling) * brickwallCeiling;
        outR = fastTanh(outR * limiterGain_ / brickwallCeiling) * brickwallCeiling;

        const float finalPeak = std::max(std::fabs(outL), std::fabs(outR));
        if (finalPeak > blockOutPeak) blockOutPeak = finalPeak;

        stereoOutInterleaved[i * 2] = outL;
        stereoOutInterleaved[i * 2 + 1] = outR;

        // LUFS + Post-DSP FFT Ring + Lock-Free Recorder
        lufsMeter_.processStereoSample(outL, outR);
        procRing_[analysisWrite_] = 0.5f * (outL + outR);
        recorder.pushStereoFrame(outL, outR);

        analysisWrite_ = (analysisWrite_ + 1) % Radix2Fft1024::kSize;
        if (++hopCounter_ >= 512) {
            hopCounter_ = 0;
            runAnalysisFrame();
        }
    }

    inPeakLin_ = std::max(blockInPeak, inPeakLin_ * 0.85f);
    outPeakLin_ = std::max(blockOutPeak, outPeakLin_ * 0.85f);

    // Update Telemetry Snapshot lock-safely
    if (!telemetryLock_.test_and_set(std::memory_order_acquire)) {
        snapshot_.inputPeakDbfs = clampf(linToDb(inPeakLin_), -96.0f, 3.0f);
        snapshot_.outputPeakDbfs = clampf(linToDb(outPeakLin_), -96.0f, 0.0f);
        snapshot_.noiseFloorDbfs = clampf(linToDb(noiseFloorLin_), -90.0f, -20.0f);
        snapshot_.activeGateThreshDb = activeGateThreshDb_;
        snapshot_.activeHpfHz = activeHpfHz_;
        snapshot_.compGainReductionDb = compGrDb_;
        snapshot_.deEsserGainReductionDb = deEssCurrentCutDb_;
        snapshot_.agcGainDb = linToDb(agcGainLin_);
        snapshot_.momentaryLufs = lufsMeter_.momentaryLufs();
        snapshot_.shortTermLufs = lufsMeter_.shortTermLufs();
        snapshot_.integratedLufs = lufsMeter_.integratedLufs();
        snapshot_.singingConfidence = speechSingingScore_;
        snapshot_.reverbDuckFactor = reverbDuckEnv_;
        snapshot_.activeReverbMix = reverbMixSmoother_.current;
        snapshot_.activeDelayMix = delayMixSmoother_.current;
        snapshot_.gateOpen = (gateHoldSamples_ > 0);
        snapshot_.isFemaleTimbre = isFemaleTimbre_;
        snapshot_.soundboardPlayingMask = soundboard.getPlayingMask();

        int32_t nCount = 0;
        for (int n = 0; n < 4; ++n) {
            if (notchActive_[n]) {
                snapshot_.activeNotchFreqs[nCount++] = notchFreqs_[n];
            }
        }
        snapshot_.activeNotchCount = nCount;

        if (inputClipHoldSec_ > 0.0f) {
            snapshot_.healthStatus = static_cast<int32_t>(HealthStatus::InputClipping);
        } else if (feedbackBannerHoldSec_ > 0.0f || nCount > 0) {
            snapshot_.healthStatus = static_cast<int32_t>(HealthStatus::FeedbackSuppressed);
        } else {
            snapshot_.healthStatus = static_cast<int32_t>(HealthStatus::CrystalClear);
        }

        for (size_t b = 0; b < Radix2Fft1024::kDisplayBands; ++b) {
            snapshot_.rawFftBands[b] = rawDisplay64_[b];
            snapshot_.procFftBands[b] = procDisplay64_[b];
            snapshot_.eqCurveBands[b] = eqCurve64_[b];
        }
        for (size_t b = 0; b < 6; ++b) {
            snapshot_.eqBandGainsDb[b] = currentEqDb_[b];
        }
        telemetryLock_.clear(std::memory_order_release);
    }
}

void VocalDspChain::runAnalysisFrame() {
    std::array<float, Radix2Fft1024::kSize> linearRaw{};
    std::array<float, Radix2Fft1024::kSize> linearProc{};

    for (size_t i = 0; i < Radix2Fft1024::kSize; ++i) {
        const size_t idx = (analysisWrite_ + i) % Radix2Fft1024::kSize;
        linearRaw[i] = rawRing_[idx];
        linearProc[i] = procRing_[idx];
    }

    fft_.computeSpectrum(linearRaw.data(), rawMag512_.data(), rawDisplay64_.data());
    fft_.computeSpectrum(linearProc.data(), procMag512_.data(), procDisplay64_.data());

    analysisCounter_++;

    // Singing vs. Speech Classifier
    const float pitchStability = estimatePitchStability();
    const float gateActive = (gateHoldSamples_ > 0) ? 1.0f : 0.0f;
    activeEnergyRatio_ += 0.05f * (gateActive - activeEnergyRatio_);
    // Singing has stronger pitch stability and longer sustained vowel frames with moderate ZCR
    const float instantScore = clampf(pitchStability * 0.72f + activeEnergyRatio_ * 0.35f - zcrSmooth_ * 0.65f, 0.0f, 1.0f);
    speechSingingScore_ += 0.045f * (instantScore - speechSingingScore_);

    if (params_.autopilotEnabled) {
        if (!lastWasSinging_ && speechSingingScore_ > 0.62f) {
            lastWasSinging_ = true;
            pushAction(ActionCode::SingingDetectedWet, speechSingingScore_ * 100.0f, 0.0f);
        } else if (lastWasSinging_ && speechSingingScore_ < 0.36f) {
            lastWasSinging_ = false;
            pushAction(ActionCode::SpeechDetectedDry, 90.0f, 0.0f);
        }

        // Autonomous Anti-Feedback Notch Hunter (<15ms detection)
        runFeedbackHunter();

        // Autonomous Spectral-Balance Auto-EQ + Adaptive HPF (every ~53ms)
        if ((analysisCounter_ % 5) == 0) {
            updateAutonomousEq();
        }
    } else {
        for (size_t b = 0; b < 6; ++b) {
            targetEqDb_[b] = params_.manualEqDb[b];
            currentEqDb_[b] += 0.35f * (targetEqDb_[b] - currentEqDb_[b]);
            eqBands_[b].setPeakEq(kEqFreqs[b], kEqQs[b], currentEqDb_[b], sampleRate_);
        }
        if (std::fabs(activeHpfHz_ - params_.manualHpfHz) > 0.5f) {
            activeHpfHz_ = params_.manualHpfHz;
            hpf_.setHighPass(activeHpfHz_, 0.707f, sampleRate_);
        }
    }

    // Recompute combined EQ curve across 64 display frequencies
    const auto& freqs = fft_.displayFrequencies();
    for (size_t d = 0; d < Radix2Fft1024::kDisplayBands; ++d) {
        float db = hpf_.magnitudeDb(freqs[d], sampleRate_);
        if (params_.fxEqEnabled) {
            for (size_t b = 0; b < 6; ++b) {
                db += eqBands_[b].magnitudeDb(freqs[d], sampleRate_);
            }
        }
        for (int n = 0; n < 4; ++n) {
            if (notchActive_[n]) {
                db += notchFilters_[n].magnitudeDb(freqs[d], sampleRate_);
            }
        }
        eqCurve64_[d] = clampf(db, -18.0f, 12.0f);
    }
}

float VocalDspChain::estimatePitchStability() {
    if (gateHoldSamples_ <= 0) return 0.25f;
    // Normalized autocorrelation over vocal pitch range: 75Hz (lag 640) to 480Hz (lag 100)
    // Downsample by 2 for ultra-fast O(N) CPU budget inside audio callback
    constexpr size_t kStep = 2;
    float bestCorr = 0.0f;
    float bestLag = 240.0f;

    for (size_t lag = 100; lag <= 540; lag += 4) {
        float num = 0.0f;
        float denA = 0.0f;
        float denB = 0.0f;
        for (size_t i = 0; i < 420; i += kStep) {
            const float a = rawRing_[(analysisWrite_ + i) % Radix2Fft1024::kSize];
            const float b = rawRing_[(analysisWrite_ + i + lag) % Radix2Fft1024::kSize];
            num += a * b;
            denA += a * a;
            denB += b * b;
        }
        const float den = std::sqrt(denA * denB) + 1e-9f;
        const float corr = num / den;
        if (corr > bestCorr) {
            bestCorr = corr;
            bestLag = static_cast<float>(lag);
        }
    }

    if (bestCorr > 0.65f) {
        const float estF0 = sampleRate_ / bestLag;
        isFemaleTimbre_ = (estF0 > 165.0f);
    }
    return clampf((bestCorr - 0.35f) / 0.55f, 0.0f, 1.0f);
}

void VocalDspChain::updateAutonomousEq() {
    const float binHz = sampleRate_ / static_cast<float>(Radix2Fft1024::kSize);

    auto avgBandDb = [&](float fLo, float fHi) -> float {
        const size_t k0 = std::max<size_t>(1, static_cast<size_t>(fLo / binHz));
        const size_t k1 = std::min<size_t>(Radix2Fft1024::kBins - 1, static_cast<size_t>(fHi / binHz));
        float sum = 0.0f;
        size_t count = 0;
        for (size_t k = k0; k <= k1; ++k) {
            sum += rawMag512_[k];
            count++;
        }
        return (count > 0) ? (sum / static_cast<float>(count)) : -80.0f;
    };

    // 1. Adaptive HPF (80Hz - 110Hz) based on sub-100Hz rumble energy
    const float rumbleDb = avgBandDb(30.0f, 95.0f);
    const float midRefDb = avgBandDb(350.0f, 1800.0f);
    if (gateHoldSamples_ > 0 || rumbleDb > -52.0f) {
        const float rumbleExcess = clampf((rumbleDb - (midRefDb - 14.0f)) * 1.5f, 0.0f, 30.0f);
        const float desiredHpf = clampf(80.0f + rumbleExcess + (isFemaleTimbre_ ? 10.0f : 0.0f), 80.0f, 110.0f);
        if (std::fabs(desiredHpf - activeHpfHz_) > 2.5f) {
            activeHpfHz_ += 0.25f * (desiredHpf - activeHpfHz_);
            hpf_.setHighPass(activeHpfHz_, 0.707f, sampleRate_);
        }
    }

    if (gateHoldSamples_ <= 0) {
        if ((analysisCounter_ % 60) == 0) {
            pushAction(ActionCode::AutoGateLocked, activeGateThreshDb_, activeHpfHz_);
        }
        return;
    }

    // 2. Spectral Balance EQ calculation
    const float mudDb = avgBandDb(200.0f, 400.0f);
    const float nasalDb = avgBandDb(550.0f, 900.0f);
    const float presDb = avgBandDb(2500.0f, 4000.0f);
    const float airDb = avgBandDb(8500.0f, 13000.0f);

    // Target curve balances male/female voice + speech intelligibility
    const float speechTighten = (speechSingingScore_ < 0.42f) ? 1.0f : 0.0f;
    targetEqDb_[0] = isFemaleTimbre_ ? -1.0f : 1.2f - speechTighten * 1.2f; // 110Hz Warmth
    targetEqDb_[1] = -clampf((mudDb - (midRefDb - 3.5f)) * 0.55f + speechTighten * 1.5f, 0.5f, 5.5f); // 290Hz Mud Cut
    targetEqDb_[2] = -clampf((nasalDb - (midRefDb - 2.0f)) * 0.35f, 0.0f, 3.0f); // 650Hz Nasal
    targetEqDb_[3] = 0.8f; // 1.8kHz Body
    targetEqDb_[4] = clampf(((midRefDb - 7.5f) - presDb) * 0.45f + 1.5f + speechTighten * 1.2f, 0.5f, 4.5f); // 3.2kHz Presence
    targetEqDb_[5] = clampf(((midRefDb - 14.0f) - airDb) * 0.30f + 1.8f, 0.0f, 4.0f); // 10.5kHz Air

    const float prevMud = currentEqDb_[1];
    for (size_t b = 0; b < 6; ++b) {
        currentEqDb_[b] += 0.22f * (targetEqDb_[b] - currentEqDb_[b]);
        eqBands_[b].setPeakEq(kEqFreqs[b], kEqQs[b], currentEqDb_[b], sampleRate_);
    }

    if (std::fabs(currentEqDb_[1] - prevMud) > 0.35f && (analysisCounter_ % 25) == 0) {
        pushAction(ActionCode::AutoEqMudCut, 290.0f, currentEqDb_[1]);
    }
    if ((analysisCounter_ % 45) == 0) {
        pushAction(ActionCode::AutoEqPresenceBoost, 3200.0f, currentEqDb_[4]);
    }
}

void VocalDspChain::runFeedbackHunter() {
    const float binHz = sampleRate_ / static_cast<float>(Radix2Fft1024::kSize);
    const size_t kMin = static_cast<size_t>(450.0f / binHz);
    const size_t kMax = static_cast<size_t>(10000.0f / binHz);

    // Decay existing notch hold timers
    for (int n = 0; n < 4; ++n) {
        if (notchActive_[n]) {
            notchHoldSec_[n] -= 0.01067f;
            if (notchHoldSec_[n] <= 0.0f) {
                notchActive_[n] = false;
                notchFilters_[n].setBypass();
            }
        }
    }

    // Scan for narrow spectral spikes > +11dB over 4-bin shoulders
    size_t peakBin = 0;
    float peakProminence = 0.0f;

    for (size_t k = kMin; k <= kMax; ++k) {
        const float center = procMag512_[k];
        if (center < -36.0f) {
            feedbackPersistCount_[k] = 0;
            continue;
        }
        const float neighborAvg = 0.25f * (procMag512_[k - 3] + procMag512_[k - 2] + procMag512_[k + 2] + procMag512_[k + 3]);
        const float prom = center - neighborAvg;
        if (prom > 11.5f) {
            if (feedbackPersistCount_[k] < 10) feedbackPersistCount_[k]++;
            if (feedbackPersistCount_[k] >= 1 && prom > peakProminence) {
                peakProminence = prom;
                peakBin = k;
            }
        } else {
            feedbackPersistCount_[k] = 0;
        }
    }

    if (peakBin > 0) {
        const float fbFreq = static_cast<float>(peakBin) * binHz;
        // Check if already covered by an active notch
        int targetSlot = -1;
        for (int n = 0; n < 4; ++n) {
            if (notchActive_[n] && std::fabs(notchFreqs_[n] - fbFreq) < fbFreq * 0.08f) {
                notchHoldSec_[n] = 10.0f;
                return;
            }
            if (!notchActive_[n] && targetSlot < 0) {
                targetSlot = n;
            }
        }
        if (targetSlot < 0) targetSlot = 0;

        notchFreqs_[targetSlot] = fbFreq;
        notchHoldSec_[targetSlot] = 12.0f;
        notchActive_[targetSlot] = true;
        // Surgical -12dB high-Q notch within 10.7ms (<15ms requirement)
        notchFilters_[targetSlot].setPeakEq(fbFreq, 18.0f, -12.0f, sampleRate_);
        feedbackBannerHoldSec_ = 2.5f;
        pushAction(ActionCode::FeedbackNotchDeployed, fbFreq, -12.0f);
    }
}

void VocalDspChain::copyTelemetry(TelemetrySnapshot& out) const {
    while (telemetryLock_.test_and_set(std::memory_order_acquire)) {}
    out = snapshot_;
    telemetryLock_.clear(std::memory_order_release);
}

} // namespace vocalcore
