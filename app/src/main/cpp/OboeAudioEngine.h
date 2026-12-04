#pragma once

#include <oboe/Oboe.h>
#include "VocalDspModules.h"
#include "SoundboardMixer.h"
#include "WavRecorderRing.h"
#include <atomic>
#include <memory>
#include <mutex>
#include <vector>

namespace vocalcore {

struct EngineHardwareStats {
    int32_t sampleRate = 48000;
    int32_t bufferFrames = 96;
    float roundTripLatencyMs = 0.0f;
    float cpuDspLoadPercent = 0.0f;
    bool isRunning = false;
    bool isExclusiveMode = false;
    bool streamDisconnected = false;
};

class OboeAudioEngine : public oboe::AudioStreamDataCallback,
                        public oboe::AudioStreamErrorCallback {
public:
    OboeAudioEngine();
    ~OboeAudioEngine() override;

    bool start(int32_t inputDeviceId, int32_t outputDeviceId);
    void stop();
    bool restart(int32_t inputDeviceId, int32_t outputDeviceId);

    void setControlParams(const DspControlParams& params);
    SoundboardMixer& soundboard() { return soundboard_; }
    WavRecorderRing& recorder() { return recorder_; }

    void getTelemetry(TelemetrySnapshot& outSnap, EngineHardwareStats& outStats) const;
    bool popActionEvent(ActionEvent& outEvent);

    // oboe::AudioStreamDataCallback
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* audioStream,
                                          void* audioData,
                                          int32_t numFrames) override;

    // oboe::AudioStreamErrorCallback
    void onErrorAfterClose(oboe::AudioStream* oboeStream, oboe::Result error) override;

private:
    bool openStreams(int32_t inputDeviceId, int32_t outputDeviceId);
    void closeStreams();

    std::mutex streamLock_;
    std::shared_ptr<oboe::AudioStream> inputStream_;
    std::shared_ptr<oboe::AudioStream> outputStream_;

    VocalDspChain dspChain_;
    SoundboardMixer soundboard_;
    WavRecorderRing recorder_;

    std::vector<float> inputScratch_;
    std::vector<float> monoScratch_;

    int32_t inputChannels_ = 1;
    int32_t outputChannels_ = 2;
    int32_t sampleRate_ = 48000;
    int32_t framesPerBurst_ = 96;
    bool isExclusive_ = false;
    bool inputPrimed_ = false;

    std::atomic<bool> isRunning_{false};
    std::atomic<bool> streamDisconnected_{false};
    std::atomic<float> roundTripLatencyMs_{4.2f};
    std::atomic<float> cpuLoadPercent_{0.0f};
};

} // namespace vocalcore
