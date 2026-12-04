#pragma once

#include "DspMath.h"
#include <array>
#include <cmath>
#include <cstddef>

namespace vocalcore {

class Radix2Fft1024 {
public:
    static constexpr size_t kSize = 1024;
    static constexpr size_t kBins = kSize / 2;
    static constexpr size_t kDisplayBands = 64;

    void init(float sampleRate = kDefaultSampleRate) {
        sampleRate_ = sampleRate;
        for (size_t i = 0; i < kSize; ++i) {
            hannWindow_[i] = 0.5f * (1.0f - std::cos(kTwoPi * static_cast<float>(i) / static_cast<float>(kSize - 1)));
            // Bit-reversal index for 10-bit FFT
            size_t x = i;
            size_t r = 0;
            for (int b = 0; b < 10; ++b) {
                r = (r << 1) | (x & 1u);
                x >>= 1;
            }
            bitRev_[i] = r;
        }
        for (size_t k = 0; k < kBins; ++k) {
            const float angle = -kTwoPi * static_cast<float>(k) / static_cast<float>(kSize);
            twiddleRe_[k] = std::cos(angle);
            twiddleIm_[k] = std::sin(angle);
        }
        // Precompute log-spaced center frequencies (20Hz -> 20kHz)
        const float minF = 20.0f;
        const float maxF = 20000.0f;
        const float ratio = std::pow(maxF / minF, 1.0f / static_cast<float>(kDisplayBands - 1));
        for (size_t b = 0; b < kDisplayBands; ++b) {
            bandFreqs_[b] = minF * std::pow(ratio, static_cast<float>(b));
        }
        initialized_ = true;
    }

    void computeSpectrum(const float* timeDomainSamples,
                         float* outMagDb512,
                         float* outDisplayBands64) const {
        if (!initialized_) return;

        std::array<float, kSize> re{};
        std::array<float, kSize> im{};

        for (size_t i = 0; i < kSize; ++i) {
            re[bitRev_[i]] = timeDomainSamples[i] * hannWindow_[i];
            im[bitRev_[i]] = 0.0f;
        }

        // Iterative Cooley-Tukey Radix-2 DIT FFT
        for (size_t step = 1; step < kSize; step <<= 1) {
            const size_t jump = step << 1;
            const size_t twiddleStep = kSize / jump;
            for (size_t group = 0; group < step; ++group) {
                const float wr = twiddleRe_[group * twiddleStep];
                const float wi = twiddleIm_[group * twiddleStep];
                for (size_t pair = group; pair < kSize; pair += jump) {
                    const size_t match = pair + step;
                    const float tr = wr * re[match] - wi * im[match];
                    const float ti = wr * im[match] + wi * re[match];
                    re[match] = re[pair] - tr;
                    im[match] = im[pair] - ti;
                    re[pair] += tr;
                    im[pair] += ti;
                }
            }
        }

        // Compensate for Hann coherent gain (0.5) * N/2
        const float norm = 4.0f / static_cast<float>(kSize);
        for (size_t k = 0; k < kBins; ++k) {
            const float mag = std::sqrt(re[k] * re[k] + im[k] * im[k]) * norm;
            outMagDb512[k] = clampf(linToDb(mag), -96.0f, 6.0f);
        }

        const float binHz = sampleRate_ / static_cast<float>(kSize);
        for (size_t b = 0; b < kDisplayBands; ++b) {
            const float fLow = (b == 0) ? 20.0f : std::sqrt(bandFreqs_[b - 1] * bandFreqs_[b]);
            const float fHigh = (b + 1 == kDisplayBands) ? 20000.0f : std::sqrt(bandFreqs_[b] * bandFreqs_[b + 1]);
            const size_t kStart = clampIndex(static_cast<size_t>(std::floor(fLow / binHz)), 1, kBins - 1);
            const size_t kEnd = clampIndex(static_cast<size_t>(std::ceil(fHigh / binHz)), kStart, kBins - 1);
            float maxDb = -96.0f;
            for (size_t k = kStart; k <= kEnd; ++k) {
                if (outMagDb512[k] > maxDb) maxDb = outMagDb512[k];
            }
            outDisplayBands64[b] = maxDb;
        }
    }

    const std::array<float, kDisplayBands>& displayFrequencies() const {
        return bandFreqs_;
    }

private:
    static size_t clampIndex(size_t v, size_t lo, size_t hi) {
        return (v < lo) ? lo : ((v > hi) ? hi : v);
    }

    float sampleRate_ = kDefaultSampleRate;
    bool initialized_ = false;
    std::array<float, kSize> hannWindow_{};
    std::array<size_t, kSize> bitRev_{};
    std::array<float, kBins> twiddleRe_{};
    std::array<float, kBins> twiddleIm_{};
    std::array<float, kDisplayBands> bandFreqs_{};
};

} // namespace vocalcore
