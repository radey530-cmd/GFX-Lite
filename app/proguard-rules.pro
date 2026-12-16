# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Keep Shizuku API, Provider, and Binder interfaces
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-keep class moe.shizuku.** { *; }
-dontwarn moe.shizuku.**

# Keep GFX Lite AIDL and UserService instantiated reflectively by Shizuku server
-keep class com.example.shizuku.GfxShellUserService {
    public <init>(...);
    *;
}
-keep class com.example.shizuku.IGfxShellService { *; }
-keep class com.example.shizuku.IGfxShellService$* { *; }
-keepclassmembers class com.example.shizuku.IGfxShellService$Stub { *; }

# Keep Hilt & ViewModels
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * {
    @javax.inject.Inject <init>(...);
}

# Keep Kotlinx Serialization models & routes
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.example.domain.model.** { *; }
-keepclassmembers class com.example.data.texture.** { *; }
-keepclassmembers class com.example.data.preferences.SettingsExportBundle { *; }
-keepclassmembers class com.example.ui.navigation.** { *; }
-keep,includedescriptorclasses class com.example.domain.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.data.texture.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.data.preferences.SettingsExportBundle$$serializer { *; }
-keep,includedescriptorclasses class com.example.ui.navigation.**$$serializer { *; }

# Keep Booster & Quick Settings Tile services
-keep class com.example.service.GameBoosterService { *; }
-keep class com.example.service.GfxQuickSettingsTileService { *; }

