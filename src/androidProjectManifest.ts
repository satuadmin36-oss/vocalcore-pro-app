import rootSettings from '../settings.gradle.kts?raw';
import rootBuild from '../build.gradle.kts?raw';
import libsVersions from '../gradle/libs.versions.toml?raw';
import androidCi from '../.github/workflows/android-ci.yml?raw';
import appBuild from '../app/build.gradle.kts?raw';
import manifestXml from '../app/src/main/AndroidManifest.xml?raw';
import filePathsXml from '../app/src/main/res/xml/file_paths.xml?raw';
import cmakeLists from '../app/src/main/cpp/CMakeLists.txt?raw';
import dspMathH from '../app/src/main/cpp/DspMath.h?raw';
import radix2FftH from '../app/src/main/cpp/Radix2Fft.h?raw';
import lufsMeterH from '../app/src/main/cpp/LufsMeter.h?raw';
import soundboardMixerH from '../app/src/main/cpp/SoundboardMixer.h?raw';
import wavRecorderRingH from '../app/src/main/cpp/WavRecorderRing.h?raw';
import vocalDspH from '../app/src/main/cpp/VocalDspModules.h?raw';
import vocalDspCpp from '../app/src/main/cpp/VocalDspModules.cpp?raw';
import oboeEngineH from '../app/src/main/cpp/OboeAudioEngine.h?raw';
import oboeEngineCpp from '../app/src/main/cpp/OboeAudioEngine.cpp?raw';
import jniBridgeCpp from '../app/src/main/cpp/JniBridge.cpp?raw';
import nativeDspBridgeKt from '../app/src/main/java/com/vocalcore/console/audio/NativeDspBridge.kt?raw';
import usbRouterKt from '../app/src/main/java/com/vocalcore/console/audio/UsbOtgAudioRouter.kt?raw';
import audioDecoderKt from '../app/src/main/java/com/vocalcore/console/audio/AudioDecoderHelper.kt?raw';
import sessionRecorderKt from '../app/src/main/java/com/vocalcore/console/audio/SessionRecorder.kt?raw';
import fgServiceKt from '../app/src/main/java/com/vocalcore/console/audio/DspForegroundService.kt?raw';
import batteryMonitorKt from '../app/src/main/java/com/vocalcore/console/audio/BatteryTempMonitor.kt?raw';
import consoleModelsKt from '../app/src/main/java/com/vocalcore/console/ConsoleModels.kt?raw';
import consoleViewModelKt from '../app/src/main/java/com/vocalcore/console/ConsoleViewModel.kt?raw';
import consoleThemeKt from '../app/src/main/java/com/vocalcore/console/ui/theme/ConsoleTheme.kt?raw';
import spectrumCanvasKt from '../app/src/main/java/com/vocalcore/console/ui/components/SpectrumAnalyzerCanvas.kt?raw';
import broadcastMetersKt from '../app/src/main/java/com/vocalcore/console/ui/components/BroadcastMeters.kt?raw';
import soundboardPanelKt from '../app/src/main/java/com/vocalcore/console/ui/components/SoundboardPanel.kt?raw';
import manualDrawerKt from '../app/src/main/java/com/vocalcore/console/ui/components/ManualOverrideDrawer.kt?raw';
import hardwareControlsKt from '../app/src/main/java/com/vocalcore/console/ui/components/HardwareControls.kt?raw';
import consoleScreenKt from '../app/src/main/java/com/vocalcore/console/ui/ConsoleScreen.kt?raw';
import mainActivityKt from '../app/src/main/java/com/vocalcore/console/MainActivity.kt?raw';

export interface ProjectSourceFile {
  path: string;
  group: 'Build & CI' | 'C++ Oboe DSP' | 'Kotlin Audio Engine' | 'Jetpack Compose UI';
  content: string;
}

export const ANDROID_PROJECT_FILES: ProjectSourceFile[] = [
  { path: 'app/build.gradle.kts', group: 'Build & CI', content: appBuild },
  { path: 'app/src/main/cpp/CMakeLists.txt', group: 'Build & CI', content: cmakeLists },
  { path: 'gradle/libs.versions.toml', group: 'Build & CI', content: libsVersions },
  { path: 'settings.gradle.kts', group: 'Build & CI', content: rootSettings },
  { path: 'build.gradle.kts', group: 'Build & CI', content: rootBuild },
  { path: 'app/src/main/AndroidManifest.xml', group: 'Build & CI', content: manifestXml },
  { path: 'app/src/main/res/xml/file_paths.xml', group: 'Build & CI', content: filePathsXml },
  { path: '.github/workflows/android-ci.yml', group: 'Build & CI', content: androidCi },

  { path: 'app/src/main/cpp/OboeAudioEngine.h', group: 'C++ Oboe DSP', content: oboeEngineH },
  { path: 'app/src/main/cpp/OboeAudioEngine.cpp', group: 'C++ Oboe DSP', content: oboeEngineCpp },
  { path: 'app/src/main/cpp/VocalDspModules.h', group: 'C++ Oboe DSP', content: vocalDspH },
  { path: 'app/src/main/cpp/VocalDspModules.cpp', group: 'C++ Oboe DSP', content: vocalDspCpp },
  { path: 'app/src/main/cpp/Radix2Fft.h', group: 'C++ Oboe DSP', content: radix2FftH },
  { path: 'app/src/main/cpp/LufsMeter.h', group: 'C++ Oboe DSP', content: lufsMeterH },
  { path: 'app/src/main/cpp/DspMath.h', group: 'C++ Oboe DSP', content: dspMathH },
  { path: 'app/src/main/cpp/SoundboardMixer.h', group: 'C++ Oboe DSP', content: soundboardMixerH },
  { path: 'app/src/main/cpp/WavRecorderRing.h', group: 'C++ Oboe DSP', content: wavRecorderRingH },
  { path: 'app/src/main/cpp/JniBridge.cpp', group: 'C++ Oboe DSP', content: jniBridgeCpp },

  { path: 'app/src/main/java/com/vocalcore/console/audio/NativeDspBridge.kt', group: 'Kotlin Audio Engine', content: nativeDspBridgeKt },
  { path: 'app/src/main/java/com/vocalcore/console/audio/UsbOtgAudioRouter.kt', group: 'Kotlin Audio Engine', content: usbRouterKt },
  { path: 'app/src/main/java/com/vocalcore/console/audio/AudioDecoderHelper.kt', group: 'Kotlin Audio Engine', content: audioDecoderKt },
  { path: 'app/src/main/java/com/vocalcore/console/audio/SessionRecorder.kt', group: 'Kotlin Audio Engine', content: sessionRecorderKt },
  { path: 'app/src/main/java/com/vocalcore/console/audio/DspForegroundService.kt', group: 'Kotlin Audio Engine', content: fgServiceKt },
  { path: 'app/src/main/java/com/vocalcore/console/audio/BatteryTempMonitor.kt', group: 'Kotlin Audio Engine', content: batteryMonitorKt },

  { path: 'app/src/main/java/com/vocalcore/console/MainActivity.kt', group: 'Jetpack Compose UI', content: mainActivityKt },
  { path: 'app/src/main/java/com/vocalcore/console/ConsoleViewModel.kt', group: 'Jetpack Compose UI', content: consoleViewModelKt },
  { path: 'app/src/main/java/com/vocalcore/console/ConsoleModels.kt', group: 'Jetpack Compose UI', content: consoleModelsKt },
  { path: 'app/src/main/java/com/vocalcore/console/ui/ConsoleScreen.kt', group: 'Jetpack Compose UI', content: consoleScreenKt },
  { path: 'app/src/main/java/com/vocalcore/console/ui/components/SpectrumAnalyzerCanvas.kt', group: 'Jetpack Compose UI', content: spectrumCanvasKt },
  { path: 'app/src/main/java/com/vocalcore/console/ui/components/BroadcastMeters.kt', group: 'Jetpack Compose UI', content: broadcastMetersKt },
  { path: 'app/src/main/java/com/vocalcore/console/ui/components/HardwareControls.kt', group: 'Jetpack Compose UI', content: hardwareControlsKt },
  { path: 'app/src/main/java/com/vocalcore/console/ui/components/SoundboardPanel.kt', group: 'Jetpack Compose UI', content: soundboardPanelKt },
  { path: 'app/src/main/java/com/vocalcore/console/ui/components/ManualOverrideDrawer.kt', group: 'Jetpack Compose UI', content: manualDrawerKt },
  { path: 'app/src/main/java/com/vocalcore/console/ui/theme/ConsoleTheme.kt', group: 'Jetpack Compose UI', content: consoleThemeKt },
];
