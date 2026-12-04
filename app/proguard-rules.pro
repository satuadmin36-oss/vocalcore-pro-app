-keep class com.vocalcore.console.audio.NativeDspBridge { *; }
-keep class com.vocalcore.console.audio.DspTelemetrySnapshot { *; }
-keepclassmembers class com.vocalcore.console.audio.NativeDspBridge {
    native <methods>;
}
