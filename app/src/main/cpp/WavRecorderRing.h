#pragma once

#include "DspMath.h"
#include <atomic>
#include <cstdint>
#include <cstdio>

namespace vocalcore {

/**
 * Lock-free ring buffer transferring processed stereo float32 samples from Oboe's real-time
 * callback to Kotlin's 24-bit WAV / M4A session recorder thread without blocking DSP,
 * plus C++ 24-bit WAV RIFF/data chunk header writer and finalizer.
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
        const size_t aligned = maxFloats & ~static_cast<size_t>(1);
        if (aligned == 0) return 0;
        return ring_.popBatch(outBuffer, aligned);
    }

    uint64_t recordedFrames() const {
        return recordedFrames_.load(std::memory_order_relaxed);
    }

    static bool finalizeWav24Header(const char* filePath, uint32_t sampleRate = 48000, uint16_t channels = 2) {
        if (filePath == nullptr) return false;
        std::FILE* fp = std::fopen(filePath, "r+b");
        if (fp == nullptr) return false;

        if (std::fseek(fp, 0, SEEK_END) != 0) {
            std::fclose(fp);
            return false;
        }
        const long fileSize = std::ftell(fp);
        if (fileSize < 44L) {
            std::fclose(fp);
            return false;
        }

        const uint64_t rawDataBytes = static_cast<uint64_t>(fileSize - 44L);
        const uint32_t dataSize = (rawDataBytes > 0xFFFFFF00ULL)
            ? 0xFFFFFF00U
            : static_cast<uint32_t>(rawDataBytes);
        const uint32_t riffSize = 36U + dataSize;
        const uint16_t bitsPerSample = 24;
        const uint16_t blockAlign = static_cast<uint16_t>(channels * (bitsPerSample / 8));
        const uint32_t byteRate = sampleRate * blockAlign;

        uint8_t hdr[44]{};
        auto putLe32 = [&](size_t off, uint32_t v) {
            hdr[off + 0] = static_cast<uint8_t>(v & 0xFFU);
            hdr[off + 1] = static_cast<uint8_t>((v >> 8) & 0xFFU);
            hdr[off + 2] = static_cast<uint8_t>((v >> 16) & 0xFFU);
            hdr[off + 3] = static_cast<uint8_t>((v >> 24) & 0xFFU);
        };
        auto putLe16 = [&](size_t off, uint16_t v) {
            hdr[off + 0] = static_cast<uint8_t>(v & 0xFFU);
            hdr[off + 1] = static_cast<uint8_t>((v >> 8) & 0xFFU);
        };

        hdr[0] = 'R'; hdr[1] = 'I'; hdr[2] = 'F'; hdr[3] = 'F';
        putLe32(4, riffSize);
        hdr[8] = 'W'; hdr[9] = 'A'; hdr[10] = 'V'; hdr[11] = 'E';
        hdr[12] = 'f'; hdr[13] = 'm'; hdr[14] = 't'; hdr[15] = ' ';
        putLe32(16, 16U);
        putLe16(20, 1U); // PCM
        putLe16(22, channels);
        putLe32(24, sampleRate);
        putLe32(28, byteRate);
        putLe16(32, blockAlign);
        putLe16(34, bitsPerSample);
        hdr[36] = 'd'; hdr[37] = 'a'; hdr[38] = 't'; hdr[39] = 'a';
        putLe32(40, dataSize);

        std::fseek(fp, 0, SEEK_SET);
        const size_t written = std::fwrite(hdr, 1, 44, fp);
        std::fflush(fp);
        std::fclose(fp);
        return written == 44;
    }

private:
    SpscRingBuffer<float, kBufferFloats> ring_;
    std::atomic<bool> recording_{false};
    std::atomic<uint64_t> recordedFrames_{0};
    std::atomic<uint64_t> droppedSamples_{0};
};

} // namespace vocalcore
