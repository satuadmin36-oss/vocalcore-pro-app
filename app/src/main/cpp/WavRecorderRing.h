#pragma once

#include "DspMath.h"
#include <atomic>
#include <cstdint>

namespace vocalcore {

/**
 * Lock-free ring buffer transferring processed stereo float32 samples from Oboe's real-time
 * callback to Kotlin's 24-bit WAV / M4A session recorder thread without blocking DSP.
 */
class WavRecorderRing {
public:
    // 262,144 floats = 131,072 stereo frames (~2.73 seconds buffer @ 48kHz)
    static constexpr size_t kBufferFloats = 262144;

    void setRecording(bool active) {
        if (active) {
            ring_.clear();
            recordedFrames_.store(0, std::memory_order_relaxed);
            droppedSamples_.store(0, std::memory_order_relaxed);
        }
        recording_.store(active, std::memory_order_release);
    }

    bool isRecording() const {
        return recording_.load(std::memory_order_acquire);
    }

    inline void pushStereoFrame(float left, float right) {
        if (!recording_.load(std::memory_order_relaxed)) return;
        float pair[2] = {left, right};
        if (ring_.pushBatch(pair, 2) == 2) {
            recordedFrames_.fetch_add(1, std::memory_order_relaxed);
        } else {
            droppedSamples_.fetch_add(1, std::memory_order_relaxed);
        }
    }

    size_t drainInterleaved(float* outBuffer, size_t maxFloats) {
        return ring_.popBatch(outBuffer, maxFloats);
    }

    uint64_t recordedFrames() const {
        return recordedFrames_.load(std::memory_order_relaxed);
    }

private:
    SpscRingBuffer<float, kBufferFloats> ring_;
    std::atomic<bool> recording_{false};
    std::atomic<uint64_t> recordedFrames_{0};
    std::atomic<uint64_t> droppedSamples_{0};
};

} // namespace vocalcore
