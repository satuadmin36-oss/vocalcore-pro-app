#include "OboeAudioEngine.h"
#include <android/log.h>
#include <chrono>
#include <algorithm>

#define LOG_TAG "VocalCoreOboe"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace vocalcore {

OboeAudioEngine::OboeAudioEngine() {
    inputScratch_.resize(4096 * 2, 0.0f);
    monoScratch_.resize(4096, 0.0f);
    dspChain_.init(48000.0f);
    soundboard_.init(48000.0f);
}

OboeAudioEngine::~OboeAudioEngine() {
    stop();
}

bool OboeAudioEngine::start(int32_t inputDeviceId, int32_t outputDeviceId) {
    std::lock_guard<std::mutex> lock(streamLock_);
    closeStreams();
    streamDisconnected_.store(false, std::memory_order_release);

    if (!openStreams(inputDeviceId, outputDeviceId)) {
        closeStreams();
        return false;
    }

    isRunning_.store(true, std::memory_order_release);
    return true;
}

void OboeAudioEngine::stop() {
    std::lock_guard<std::mutex> lock(streamLock_);
    isRunning_.store(false, std::memory_order_release);
    closeStreams();
}

bool OboeAudioEngine::restart(int32_t inputDeviceId, int32_t outputDeviceId) {
    return start(inputDeviceId, outputDeviceId);
}

bool OboeAudioEngine::openStreams(int32_t inputDeviceId, int32_t outputDeviceId) {
    // 1. Open Output Stream at 48kHz, Float, LowLatency, Exclusive (fallback Shared)
    oboe::AudioStreamBuilder outBuilder;
    outBuilder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setFormat(oboe::AudioFormat::Float)
        ->setSampleRate(48000)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setUsage(oboe::Usage::Media)
        ->setContentType(oboe::ContentType::Music)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    if (outputDeviceId > 0) {
        outBuilder.setDeviceId(outputDeviceId);
    }

    oboe::Result outRes = outBuilder.openStream(outputStream_);
    if (outRes != oboe::Result::OK) {
        LOGI("Exclusive output failed (%s), falling back to Shared", oboe::convertToText(outRes));
        outBuilder.setSharingMode(oboe::SharingMode::Shared);
        outRes = outBuilder.openStream(outputStream_);
        if (outRes != oboe::Result::OK) {
            LOGE("Failed to open output stream: %s", oboe::convertToText(outRes));
            return false;
        }
    }

    sampleRate_ = outputStream_->getSampleRate();
    outputChannels_ = outputStream_->getChannelCount();
    framesPerBurst_ = outputStream_->getFramesPerBurst();
    if (framesPerBurst_ <= 0) framesPerBurst_ = 96;
    outputStream_->setBufferSizeInFrames(framesPerBurst_ * 2);
    isExclusive_ = (outputStream_->getSharingMode() == oboe::SharingMode::Exclusive);

    // 2. Open Input Stream matching output sample rate
    oboe::AudioStreamBuilder inBuilder;
    inBuilder.setDirection(oboe::Direction::Input)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(isExclusive_ ? oboe::SharingMode::Exclusive : oboe::SharingMode::Shared)
        ->setFormat(oboe::AudioFormat::Float)
        ->setSampleRate(sampleRate_)
        ->setChannelCount(oboe::ChannelCount::Unspecified)
        ->setInputPreset(oboe::InputPreset::Unprocessed);

    if (inputDeviceId > 0) {
        inBuilder.setDeviceId(inputDeviceId);
    }

    oboe::Result inRes = inBuilder.openStream(inputStream_);
    if (inRes != oboe::Result::OK) {
        LOGI("Exclusive/Unprocessed input failed (%s), retrying Shared/VoicePerformance", oboe::convertToText(inRes));
        inBuilder.setSharingMode(oboe::SharingMode::Shared)
                 ->setInputPreset(oboe::InputPreset::VoicePerformance);
        inRes = inBuilder.openStream(inputStream_);
        if (inRes != oboe::Result::OK) {
            LOGE("Failed to open input stream: %s", oboe::convertToText(inRes));
            return false;
        }
    }

    inputChannels_ = std::max(1, inputStream_->getChannelCount());
    const int32_t maxReqFrames = std::max(4096, framesPerBurst_ * 16);
    inputScratch_.assign(static_cast<size_t>(maxReqFrames * inputChannels_), 0.0f);
    monoScratch_.assign(static_cast<size_t>(maxReqFrames), 0.0f);

    dspChain_.init(static_cast<float>(sampleRate_));
    soundboard_.init(static_cast<float>(sampleRate_));

    inputPrimed_ = false;

    // Start input first, then output
    oboe::Result startIn = inputStream_->requestStart();
    if (startIn != oboe::Result::OK) {
        LOGE("Input requestStart failed: %s", oboe::convertToText(startIn));
        return false;
    }

    oboe::Result startOut = outputStream_->requestStart();
    if (startOut != oboe::Result::OK) {
        LOGE("Output requestStart failed: %s", oboe::convertToText(startOut));
        return false;
    }

    // Measure initial hardware latency
    auto latOut = outputStream_->calculateLatencyMillis();
    auto latIn = inputStream_->calculateLatencyMillis();
    float rtt = 0.0f;
    if (latOut) rtt += static_cast<float>(latOut.value());
    if (latIn) rtt += static_cast<float>(latIn.value());
    if (rtt <= 0.1f) {
        rtt = (static_cast<float>(framesPerBurst_ * 2) / static_cast<float>(sampleRate_)) * 1000.0f;
    }
    roundTripLatencyMs_.store(rtt, std::memory_order_relaxed);

    LOGI("Oboe started: SR=%d burst=%d inCh=%d outCh=%d exclusive=%d rtt=%.2fms",
         sampleRate_, framesPerBurst_, inputChannels_, outputChannels_, isExclusive_ ? 1 : 0, rtt);
    return true;
}

void OboeAudioEngine::closeStreams() {
    if (outputStream_) {
        outputStream_->stop();
        outputStream_->close();
        outputStream_.reset();
    }
    if (inputStream_) {
        inputStream_->stop();
        inputStream_->close();
        inputStream_.reset();
    }
}

void OboeAudioEngine::setControlParams(const DspControlParams& params) {
    dspChain_.updateControlParams(params);
}

void OboeAudioEngine::getTelemetry(TelemetrySnapshot& outSnap, EngineHardwareStats& outStats) const {
    dspChain_.copyTelemetry(outSnap);
    outStats.sampleRate = sampleRate_;
    outStats.bufferFrames = framesPerBurst_;
    outStats.roundTripLatencyMs = roundTripLatencyMs_.load(std::memory_order_relaxed);
    outStats.cpuDspLoadPercent = cpuLoadPercent_.load(std::memory_order_relaxed);
    outStats.isRunning = isRunning_.load(std::memory_order_relaxed);
    outStats.isExclusiveMode = isExclusive_;
    outStats.streamDisconnected = streamDisconnected_.load(std::memory_order_relaxed);
}

bool OboeAudioEngine::popActionEvent(ActionEvent& outEvent) {
    return dspChain_.popActionEvent(outEvent);
}

oboe::DataCallbackResult OboeAudioEngine::onAudioReady(oboe::AudioStream* audioStream,
                                                       void* audioData,
                                                       int32_t numFrames) {
    const auto tStart = std::chrono::steady_clock::now();
    float* outBuffer = static_cast<float*>(audioData);

    if (!inputStream_ || numFrames <= 0) {
        std::fill(outBuffer, outBuffer + numFrames * outputChannels_, 0.0f);
        return oboe::DataCallbackResult::Continue;
    }

    const int32_t safeFrames = std::min<int32_t>(numFrames, static_cast<int32_t>(monoScratch_.size()));

    // Prime / flush stale input frames on the very first callback to minimize latency
    if (!inputPrimed_) {
        inputPrimed_ = true;
        int32_t drained = 0;
        while (drained < 8) {
            auto r = inputStream_->read(inputScratch_.data(), safeFrames, 0);
            if (!r || r.value() <= 0) break;
            drained++;
        }
    }

    auto readResult = inputStream_->read(inputScratch_.data(), safeFrames, 0);
    int32_t framesRead = readResult ? readResult.value() : 0;

    for (int32_t i = 0; i < safeFrames; ++i) {
        if (i < framesRead) {
            if (inputChannels_ == 1) {
                monoScratch_[i] = inputScratch_[i];
            } else {
                // Take Ch 0 (or sum stereo USB soundcard mic channels cleanly)
                const float ch0 = inputScratch_[i * inputChannels_];
                const float ch1 = inputScratch_[i * inputChannels_ + 1];
                monoScratch_[i] = (std::fabs(ch0) > 1e-5f && std::fabs(ch1) > 1e-5f)
                    ? 0.5f * (ch0 + ch1)
                    : (ch0 + ch1);
            }
        } else {
            monoScratch_[i] = 0.0f;
        }
    }

    dspChain_.processBlock(monoScratch_.data(), outBuffer, safeFrames, soundboard_, recorder_);

    if (safeFrames < numFrames) {
        std::fill(outBuffer + safeFrames * outputChannels_,
                  outBuffer + numFrames * outputChannels_,
                  0.0f);
    }

    // Update RTT latency periodically
    static uint32_t latencyPollCounter = 0;
    if ((++latencyPollCounter & 31u) == 0u && outputStream_ && inputStream_) {
        auto latOut = outputStream_->calculateLatencyMillis();
        auto latIn = inputStream_->calculateLatencyMillis();
        if (latOut && latIn) {
            roundTripLatencyMs_.store(static_cast<float>(latOut.value() + latIn.value()),
                                      std::memory_order_relaxed);
        }
    }

    const auto tEnd = std::chrono::steady_clock::now();
    const double procNs = static_cast<double>(
        std::chrono::duration_cast<std::chrono::nanoseconds>(tEnd - tStart).count());
    const double budgetNs = (static_cast<double>(safeFrames) / static_cast<double>(sampleRate_)) * 1e9;
    const float instantLoad = static_cast<float>((procNs / std::max(1.0, budgetNs)) * 100.0);
    const float prevLoad = cpuLoadPercent_.load(std::memory_order_relaxed);
    cpuLoadPercent_.store(prevLoad * 0.85f + instantLoad * 0.15f, std::memory_order_relaxed);

    return oboe::DataCallbackResult::Continue;
}

void OboeAudioEngine::onErrorAfterClose(oboe::AudioStream* oboeStream, oboe::Result error) {
    LOGE("Oboe stream error after close: %s", oboe::convertToText(error));
    isRunning_.store(false, std::memory_order_release);
    streamDisconnected_.store(true, std::memory_order_release);
}

} // namespace vocalcore
