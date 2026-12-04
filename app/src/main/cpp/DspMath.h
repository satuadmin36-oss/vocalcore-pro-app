#pragma once

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <complex>

namespace vocalcore {

constexpr float kPi = 3.14159265358979323846f;
constexpr float kTwoPi = 6.28318530717958647692f;
constexpr float kDefaultSampleRate = 48000.0f;
constexpr float kMinLin = 1e-6f; // -120 dBFS floor

inline float clampf(float v, float lo, float hi) {
    return (v < lo) ? lo : ((v > hi) ? hi : v);
}

inline float dbToLin(float db) {
    return std::pow(10.0f, db * 0.05f);
}

inline float linToDb(float lin) {
    const float safe = (lin > kMinLin) ? lin : kMinLin;
    return 20.0f * std::log10(safe);
}

inline float fastTanh(float x) {
    const float x2 = x * x;
    return x * (27.0f + x2) / (27.0f + 9.0f * x2);
}

struct OnePoleSmoother {
    float current = 0.0f;
    float coeff = 0.01f;

    void configure(float timeMs, float sampleRate) {
        const float samples = (timeMs * 0.001f) * sampleRate;
        coeff = (samples > 1.0f) ? (1.0f - std::exp(-1.0f / samples)) : 1.0f;
    }

    void snap(float value) {
        current = value;
    }

    inline float process(float target) {
        current += coeff * (target - current);
        return current;
    }
};

struct BiquadFilter {
    float b0 = 1.0f, b1 = 0.0f, b2 = 0.0f;
    float a1 = 0.0f, a2 = 0.0f;
    float z1 = 0.0f, z2 = 0.0f;

    void reset() {
        z1 = 0.0f;
        z2 = 0.0f;
    }

    inline float process(float in) {
        const float out = b0 * in + z1;
        z1 = b1 * in - a1 * out + z2 + 1e-24f;
        z2 = b2 * in - a2 * out;
        // Flush denormals
        if (std::fabs(z1) < 1e-20f) z1 = 0.0f;
        if (std::fabs(z2) < 1e-20f) z2 = 0.0f;
        return out;
    }

    void setBypass() {
        b0 = 1.0f; b1 = 0.0f; b2 = 0.0f;
        a1 = 0.0f; a2 = 0.0f;
    }

    void setHighPass(float freqHz, float q, float sampleRate) {
        freqHz = clampf(freqHz, 20.0f, sampleRate * 0.45f);
        q = clampf(q, 0.3f, 12.0f);
        const float w0 = kTwoPi * freqHz / sampleRate;
        const float cosW0 = std::cos(w0);
        const float alpha = std::sin(w0) / (2.0f * q);
        const float invA0 = 1.0f / (1.0f + alpha);

        b0 = ((1.0f + cosW0) * 0.5f) * invA0;
        b1 = (-(1.0f + cosW0)) * invA0;
        b2 = ((1.0f + cosW0) * 0.5f) * invA0;
        a1 = (-2.0f * cosW0) * invA0;
        a2 = (1.0f - alpha) * invA0;
    }

    void setBandPass(float freqHz, float q, float sampleRate) {
        freqHz = clampf(freqHz, 40.0f, sampleRate * 0.45f);
        q = clampf(q, 0.3f, 20.0f);
        const float w0 = kTwoPi * freqHz / sampleRate;
        const float cosW0 = std::cos(w0);
        const float alpha = std::sin(w0) / (2.0f * q);
        const float invA0 = 1.0f / (1.0f + alpha);

        b0 = alpha * invA0;
        b1 = 0.0f;
        b2 = -alpha * invA0;
        a1 = (-2.0f * cosW0) * invA0;
        a2 = (1.0f - alpha) * invA0;
    }

    void setLowPass(float freqHz, float q, float sampleRate) {
        freqHz = clampf(freqHz, 40.0f, sampleRate * 0.45f);
        q = clampf(q, 0.3f, 12.0f);
        const float w0 = kTwoPi * freqHz / sampleRate;
        const float cosW0 = std::cos(w0);
        const float alpha = std::sin(w0) / (2.0f * q);
        const float invA0 = 1.0f / (1.0f + alpha);

        b0 = ((1.0f - cosW0) * 0.5f) * invA0;
        b1 = (1.0f - cosW0) * invA0;
        b2 = ((1.0f - cosW0) * 0.5f) * invA0;
        a1 = (-2.0f * cosW0) * invA0;
        a2 = (1.0f - alpha) * invA0;
    }

    void setPeakEq(float freqHz, float q, float gainDb, float sampleRate) {
        if (std::fabs(gainDb) < 0.02f) {
            setBypass();
            return;
        }
        freqHz = clampf(freqHz, 20.0f, sampleRate * 0.45f);
        q = clampf(q, 0.3f, 24.0f);
        const float A = std::pow(10.0f, gainDb * 0.025f);
        const float w0 = kTwoPi * freqHz / sampleRate;
        const float cosW0 = std::cos(w0);
        const float alpha = std::sin(w0) / (2.0f * q);
        const float invA0 = 1.0f / (1.0f + alpha / A);

        b0 = (1.0f + alpha * A) * invA0;
        b1 = (-2.0f * cosW0) * invA0;
        b2 = (1.0f - alpha * A) * invA0;
        a1 = (-2.0f * cosW0) * invA0;
        a2 = (1.0f - alpha / A) * invA0;
    }

    void setLowShelf(float freqHz, float slope, float gainDb, float sampleRate) {
        if (std::fabs(gainDb) < 0.02f) {
            setBypass();
            return;
        }
        freqHz = clampf(freqHz, 20.0f, sampleRate * 0.45f);
        const float A = std::pow(10.0f, gainDb * 0.025f);
        const float w0 = kTwoPi * freqHz / sampleRate;
        const float cosW0 = std::cos(w0);
        const float sinW0 = std::sin(w0);
        const float alpha = sinW0 * 0.5f * std::sqrt((A + 1.0f / A) * (1.0f / slope - 1.0f) + 2.0f);
        const float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;
        const float invA0 = 1.0f / ((A + 1.0f) + (A - 1.0f) * cosW0 + twoSqrtAAlpha);

        b0 = (A * ((A + 1.0f) - (A - 1.0f) * cosW0 + twoSqrtAAlpha)) * invA0;
        b1 = (2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosW0)) * invA0;
        b2 = (A * ((A + 1.0f) - (A - 1.0f) * cosW0 - twoSqrtAAlpha)) * invA0;
        a1 = (-2.0f * ((A - 1.0f) + (A + 1.0f) * cosW0)) * invA0;
        a2 = ((A + 1.0f) + (A - 1.0f) * cosW0 - twoSqrtAAlpha) * invA0;
    }

    void setHighShelf(float freqHz, float slope, float gainDb, float sampleRate) {
        if (std::fabs(gainDb) < 0.02f) {
            setBypass();
            return;
        }
        freqHz = clampf(freqHz, 20.0f, sampleRate * 0.45f);
        const float A = std::pow(10.0f, gainDb * 0.025f);
        const float w0 = kTwoPi * freqHz / sampleRate;
        const float cosW0 = std::cos(w0);
        const float sinW0 = std::sin(w0);
        const float alpha = sinW0 * 0.5f * std::sqrt((A + 1.0f / A) * (1.0f / slope - 1.0f) + 2.0f);
        const float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;
        const float invA0 = 1.0f / ((A + 1.0f) - (A - 1.0f) * cosW0 + twoSqrtAAlpha);

        b0 = (A * ((A + 1.0f) + (A - 1.0f) * cosW0 + twoSqrtAAlpha)) * invA0;
        b1 = (-2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosW0)) * invA0;
        b2 = (A * ((A + 1.0f) + (A - 1.0f) * cosW0 - twoSqrtAAlpha)) * invA0;
        a1 = (2.0f * ((A - 1.0f) - (A + 1.0f) * cosW0)) * invA0;
        a2 = ((A + 1.0f) - (A - 1.0f) * cosW0 - twoSqrtAAlpha) * invA0;
    }

    void setNotch(float freqHz, float q, float sampleRate) {
        freqHz = clampf(freqHz, 40.0f, sampleRate * 0.45f);
        q = clampf(q, 1.0f, 40.0f);
        const float w0 = kTwoPi * freqHz / sampleRate;
        const float cosW0 = std::cos(w0);
        const float alpha = std::sin(w0) / (2.0f * q);
        const float invA0 = 1.0f / (1.0f + alpha);

        b0 = invA0;
        b1 = (-2.0f * cosW0) * invA0;
        b2 = invA0;
        a1 = (-2.0f * cosW0) * invA0;
        a2 = (1.0f - alpha) * invA0;
    }

    float magnitudeDb(float freqHz, float sampleRate) const {
        const float w = kTwoPi * freqHz / sampleRate;
        const std::complex<float> z1c(std::cos(-w), std::sin(-w));
        const std::complex<float> z2c = z1c * z1c;
        const std::complex<float> num = b0 + b1 * z1c + b2 * z2c;
        const std::complex<float> den = 1.0f + a1 * z1c + a2 * z2c;
        const float mag = std::abs(num) / std::max(1e-9f, std::abs(den));
        return linToDb(mag);
    }
};

template <typename T, size_t Capacity>
class SpscRingBuffer {
    static_assert((Capacity & (Capacity - 1)) == 0, "Capacity must be power of two");

public:
    bool push(const T& item) {
        const size_t w = writeIdx_.load(std::memory_order_relaxed);
        const size_t next = (w + 1) & (Capacity - 1);
        if (next == readIdx_.load(std::memory_order_acquire)) {
            return false; // full
        }
        buffer_[w] = item;
        writeIdx_.store(next, std::memory_order_release);
        return true;
    }

    size_t pushBatch(const T* items, size_t count) {
        const size_t w = writeIdx_.load(std::memory_order_relaxed);
        const size_t r = readIdx_.load(std::memory_order_acquire);
        const size_t freeSpace = (r - w - 1) & (Capacity - 1);
        const size_t toWrite = (count < freeSpace) ? count : freeSpace;
        for (size_t i = 0; i < toWrite; ++i) {
            buffer_[(w + i) & (Capacity - 1)] = items[i];
        }
        writeIdx_.store((w + toWrite) & (Capacity - 1), std::memory_order_release);
        return toWrite;
    }

    bool pop(T& item) {
        const size_t r = readIdx_.load(std::memory_order_relaxed);
        if (r == writeIdx_.load(std::memory_order_acquire)) {
            return false;
        }
        item = buffer_[r];
        readIdx_.store((r + 1) & (Capacity - 1), std::memory_order_release);
        return true;
    }

    size_t popBatch(T* out, size_t maxCount) {
        const size_t r = readIdx_.load(std::memory_order_relaxed);
        const size_t w = writeIdx_.load(std::memory_order_acquire);
        const size_t avail = (w - r) & (Capacity - 1);
        const size_t toRead = (avail < maxCount) ? avail : maxCount;
        for (size_t i = 0; i < toRead; ++i) {
            out[i] = buffer_[(r + i) & (Capacity - 1)];
        }
        readIdx_.store((r + toRead) & (Capacity - 1), std::memory_order_release);
        return toRead;
    }

    void clear() {
        readIdx_.store(0, std::memory_order_release);
        writeIdx_.store(0, std::memory_order_release);
    }

private:
    T buffer_[Capacity]{};
    std::atomic<size_t> writeIdx_{0};
    std::atomic<size_t> readIdx_{0};
};

} // namespace vocalcore
