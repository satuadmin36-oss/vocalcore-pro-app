#pragma once

#include "DspMath.h"
#include <array>
#include <atomic>
#include <vector>

namespace vocalcore {

/**
 * Real-time lock-safe 8-Pad Stereo Soundboard & BGM Loop Deck Mixer.
 * Pads are loaded from JNI as 48kHz interleaved float32 stereo PCM.
 */
class SoundboardMixer {
public:
    static constexpr size_t kNumPads = 8;

    struct PadSlot {
        std::vector<float> stereoPcm; // interleaved L,R at 48kHz
        size_t numFrames = 0;
        size_t playCursor = 0;
        bool playing = false;
        bool looping = false;
        bool fadingOut = false;
        float fadeGain = 1.0f;
        float padGain = 1.0f;
    };

    void init(float sampleRate = kDefaultSampleRate) {
        sampleRate_ = sampleRate;
        masterGainSmoother_.configure(15.0f, sampleRate);
        masterGainSmoother_.snap(0.78f);
    }

    void setPadBuffer(int padIndex, const float* interleavedStereo, size_t numFrames) {
        if (padIndex < 0 || padIndex >= static_cast<int>(kNumPads)) return;
        std::atomic_flag& lock = slotLocks_[padIndex];
        while (lock.test_and_set(std::memory_order_acquire)) {}
        auto& pad = pads_[padIndex];
        pad.playing = false;
        pad.playCursor = 0;
        pad.fadingOut = false;
        pad.fadeGain = 1.0f;
        pad.numFrames = numFrames;
        if (interleavedStereo && numFrames > 0) {
            pad.stereoPcm.assign(interleavedStereo, interleavedStereo + numFrames * 2);
        } else {
            pad.stereoPcm.clear();
        }
        lock.clear(std::memory_order_release);
    }

    void triggerPad(int padIndex) {
        if (padIndex < 0 || padIndex >= static_cast<int>(kNumPads)) return;
        pendingTriggers_[padIndex].store(1, std::memory_order_release);
    }

    void stopPad(int padIndex) {
        if (padIndex < 0 || padIndex >= static_cast<int>(kNumPads)) return;
        pendingTriggers_[padIndex].store(2, std::memory_order_release);
    }

    void fadeOutAll() {
        fadeOutAllRequested_.store(true, std::memory_order_release);
    }

    void setPadLoop(int padIndex, bool loop) {
        if (padIndex < 0 || padIndex >= static_cast<int>(kNumPads)) return;
        padLoops_[padIndex].store(loop, std::memory_order_relaxed);
    }

    void setPadGain(int padIndex, float gain) {
        if (padIndex < 0 || padIndex >= static_cast<int>(kNumPads)) return;
        padGains_[padIndex].store(clampf(gain, 0.0f, 1.5f), std::memory_order_relaxed);
    }

    void setMasterGain(float gain) {
        masterGain_.store(clampf(gain, 0.0f, 1.5f), std::memory_order_relaxed);
    }

    uint8_t getPlayingMask() const {
        return playingMask_.load(std::memory_order_relaxed);
    }

    inline void mixSample(float& outL, float& outR) {
        const float master = masterGainSmoother_.process(masterGain_.load(std::memory_order_relaxed));
        const bool globalFade = fadeOutAllRequested_.exchange(false, std::memory_order_acquire);
        const float fadeStep = 1.0f / (sampleRate_ * 0.85f); // 850ms smooth broadcast fade-out

        uint8_t mask = 0;
        float sumL = 0.0f;
        float sumR = 0.0f;

        for (size_t i = 0; i < kNumPads; ++i) {
            auto& pad = pads_[i];
            if (slotLocks_[i].test_and_set(std::memory_order_acquire)) {
                continue; // skip frame if UI thread is swapping buffer
            }

            const int trig = pendingTriggers_[i].exchange(0, std::memory_order_acquire);
            if (trig == 1 && pad.numFrames > 0) {
                pad.playCursor = 0;
                pad.playing = true;
                pad.fadingOut = false;
                pad.fadeGain = 1.0f;
            } else if (trig == 2) {
                pad.playing = false;
                pad.fadingOut = false;
            }

            if (globalFade && pad.playing) {
                pad.fadingOut = true;
            }

            pad.looping = padLoops_[i].load(std::memory_order_relaxed);
            pad.padGain = padGains_[i].load(std::memory_order_relaxed);

            if (pad.playing && pad.numFrames > 0) {
                const size_t idx = pad.playCursor * 2;
                const float g = pad.padGain * pad.fadeGain;
                sumL += pad.stereoPcm[idx] * g;
                sumR += pad.stereoPcm[idx + 1] * g;

                pad.playCursor++;
                if (pad.playCursor >= pad.numFrames) {
                    if (pad.looping && !pad.fadingOut) {
                        pad.playCursor = 0;
                    } else {
                        pad.playing = false;
                        pad.playCursor = 0;
                    }
                }

                if (pad.fadingOut) {
                    pad.fadeGain -= fadeStep;
                    if (pad.fadeGain <= 0.0f) {
                        pad.fadeGain = 0.0f;
                        pad.playing = false;
                        pad.fadingOut = false;
                    }
                }
                if (pad.playing) {
                    mask |= static_cast<uint8_t>(1u << i);
                }
            }
            slotLocks_[i].clear(std::memory_order_release);
        }

        playingMask_.store(mask, std::memory_order_relaxed);
        outL += sumL * master;
        outR += sumR * master;
    }

private:
    float sampleRate_ = kDefaultSampleRate;
    std::array<PadSlot, kNumPads> pads_{};
    std::array<std::atomic_flag, kNumPads> slotLocks_{};
    std::array<std::atomic<int>, kNumPads> pendingTriggers_{};
    std::array<std::atomic<bool>, kNumPads> padLoops_{};
    std::array<std::atomic<float>, kNumPads> padGains_{};
    std::atomic<float> masterGain_{0.78f};
    std::atomic<bool> fadeOutAllRequested_{false};
    std::atomic<uint8_t> playingMask_{0};
    OnePoleSmoother masterGainSmoother_;
};

} // namespace vocalcore
