#pragma once

#include "DspMath.h"
#include <array>
#include <cmath>
#include <cstddef>

namespace vocalcore {

/**
 * ITU-R BS.1770-4 Stereo Loudness Meter (48kHz K-Weighting + Momentary / Short-Term / Integrated LUFS).
 */
class LufsMeter {
public:
    static constexpr size_t kBlockSamples = 4800; // 100 ms @ 48kHz
    static constexpr size_t kShortTermBlocks = 30; // 3.0 seconds
    static constexpr size_t kMomentaryBlocks = 4;  // 400 ms
    static constexpr size_t kMaxIntegratedBlocks = 1800; // 3 minutes rolling gated history

    void init(float sampleRate = kDefaultSampleRate) {
        sampleRate_ = sampleRate;
        blockTargetSamples_ = static_cast<size_t>(sampleRate * 0.1f);
        if (blockTargetSamples_ < 256) blockTargetSamples_ = kBlockSamples;
        configureKWeighting(sampleRate);
        reset();
    }

    void reset() {
        preL_.reset(); preR_.reset();
        rlbL_.reset(); rlbR_.reset();
        accumSq_ = 0.0;
        accumCount_ = 0;
        blockHistory_.fill(-120.0f);
        blockWrite_ = 0;
        totalBlocks_ = 0;
        momentaryLufs_ = -70.0f;
        shortTermLufs_ = -70.0f;
        integratedLufs_ = -70.0f;
    }

    inline void processStereoSample(float left, float right) {
        const float kl = rlbL_.process(preL_.process(left));
        const float kr = rlbR_.process(preR_.process(right));
        accumSq_ += static_cast<double>(kl * kl + kr * kr);
        accumCount_++;

        if (accumCount_ >= blockTargetSamples_) {
            const double meanEnergy = accumSq_ / static_cast<double>(accumCount_);
            const float blockLufs = (meanEnergy > 1e-12)
                ? static_cast<float>(-0.691 + 10.0 * std::log10(meanEnergy))
                : -96.0f;
            pushBlock(blockLufs);
            accumSq_ = 0.0;
            accumCount_ = 0;
        }
    }

    float momentaryLufs() const { return momentaryLufs_; }
    float shortTermLufs() const { return shortTermLufs_; }
    float integratedLufs() const { return integratedLufs_; }

private:
    void configureKWeighting(float sr) {
        // ITU-R BS.1770-4 Stage 1: High-shelf +4dB @ ~1681.97 Hz
        // Exact coefficients at 48kHz, and general RBJ fallback if different SR
        if (std::fabs(sr - 48000.0f) < 10.0f) {
            preL_.b0 = 1.53512485958697f;
            preL_.b1 = -2.69169618940638f;
            preL_.b2 = 1.19839281085285f;
            preL_.a1 = -1.69065929318241f;
            preL_.a2 = 0.73248077421585f;

            rlbL_.b0 = 1.0f;
            rlbL_.b1 = -2.0f;
            rlbL_.b2 = 1.0f;
            rlbL_.a1 = -1.99004745483398f;
            rlbL_.a2 = 0.99007225036621f;
        } else {
            preL_.setHighShelf(1681.97f, 0.7071f, 4.0f, sr);
            rlbL_.setHighPass(38.13f, 0.5003f, sr);
        }
        preR_ = preL_;
        rlbR_ = rlbL_;
        preR_.reset();
        rlbR_.reset();
    }

    void pushBlock(float lufs) {
        blockHistory_[blockWrite_] = lufs;
        blockWrite_ = (blockWrite_ + 1) % kMaxIntegratedBlocks;
        if (totalBlocks_ < kMaxIntegratedBlocks) totalBlocks_++;

        // Momentary (400ms = 4 x 100ms blocks)
        momentaryLufs_ = averageEnergyLufs(kMomentaryBlocks);
        // Short-term (3.0s = 30 x 100ms blocks)
        shortTermLufs_ = averageEnergyLufs(kShortTermBlocks);
        // Integrated with ITU-R BS.1770-4 absolute (-70 LKFS) & relative (-10 LU) gating
        integratedLufs_ = computeGatedIntegrated();
    }

    float averageEnergyLufs(size_t count) const {
        const size_t n = (totalBlocks_ < count) ? totalBlocks_ : count;
        if (n == 0) return -70.0f;
        double sumPower = 0.0;
        for (size_t i = 0; i < n; ++i) {
            const size_t idx = (blockWrite_ + kMaxIntegratedBlocks - 1 - i) % kMaxIntegratedBlocks;
            const float b = blockHistory_[idx];
            if (b > -90.0f) {
                sumPower += std::pow(10.0, (b + 0.691) * 0.1);
            }
        }
        if (sumPower <= 1e-12) return -70.0f;
        return clampf(static_cast<float>(-0.691 + 10.0 * std::log10(sumPower / static_cast<double>(n))), -70.0f, 3.0f);
    }

    float computeGatedIntegrated() const {
        if (totalBlocks_ == 0) return -70.0f;
        double absPowerSum = 0.0;
        size_t absCount = 0;
        for (size_t i = 0; i < totalBlocks_; ++i) {
            const float b = blockHistory_[i];
            if (b >= -70.0f) {
                absPowerSum += std::pow(10.0, (b + 0.691) * 0.1);
                absCount++;
            }
        }
        if (absCount == 0 || absPowerSum <= 1e-12) return -70.0f;
        const float ungated = static_cast<float>(-0.691 + 10.0 * std::log10(absPowerSum / static_cast<double>(absCount)));
        const float relGate = ungated - 10.0f;

        double relPowerSum = 0.0;
        size_t relCount = 0;
        for (size_t i = 0; i < totalBlocks_; ++i) {
            const float b = blockHistory_[i];
            if (b >= -70.0f && b >= relGate) {
                relPowerSum += std::pow(10.0, (b + 0.691) * 0.1);
                relCount++;
            }
        }
        if (relCount == 0 || relPowerSum <= 1e-12) return ungated;
        return clampf(static_cast<float>(-0.691 + 10.0 * std::log10(relPowerSum / static_cast<double>(relCount))), -70.0f, 3.0f);
    }

    float sampleRate_ = kDefaultSampleRate;
    size_t blockTargetSamples_ = kBlockSamples;
    BiquadFilter preL_, preR_, rlbL_, rlbR_;
    double accumSq_ = 0.0;
    size_t accumCount_ = 0;
    std::array<float, kMaxIntegratedBlocks> blockHistory_{};
    size_t blockWrite_ = 0;
    size_t totalBlocks_ = 0;
    float momentaryLufs_ = -70.0f;
    float shortTermLufs_ = -70.0f;
    float integratedLufs_ = -70.0f;
};

} // namespace vocalcore
