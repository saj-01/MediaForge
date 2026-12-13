# Keep FFmpegKit native JNI hooks, callbacks, and model classes
-keep class com.arthenica.ffmpegkit.** { *; }
-keepclassmembers class com.arthenica.ffmpegkit.** { *; }
-dontwarn com.arthenica.ffmpegkit.**

# Keep Smart Exception classes used by FFmpegKit
-keep class com.arthenica.smartexception.** { *; }
-dontwarn com.arthenica.smartexception.**

# Keep DataStore / JSON template & settings data models
-keep class com.mediaforge.app.templates.CommandTemplate { *; }
-keep class com.mediaforge.app.templates.TemplateJsonCodec { *; }
-keep class com.mediaforge.app.settings.ThemeMode { *; }
-keep class com.mediaforge.app.settings.ColorPalette { *; }
-keep class com.mediaforge.app.settings.UserThemePreferences { *; }
-keep class com.mediaforge.app.converter.EncodeSettings { *; }
-keep class com.mediaforge.app.converter.SelectedMediaItem { *; }

# Keep JNI native methods across the app
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
