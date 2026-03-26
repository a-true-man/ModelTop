# Add project specific ProGuard rules here.

# ── ModelTop ──────────────────────────────────────────────────────────────────

# Keep Xposed module entry point (must not be renamed/removed)
-keep class iam699030.gmail.modeltop.xposed.ModuleEntry { *; }
-keep class iam699030.gmail.modeltop.xposed.HookStatusReceiver { *; }

# Keep Blockly JS interface methods (called via WebView.addJavascriptInterface)
-keepclassmembers class iam699030.gmail.modeltop.ui.screen.appeditor.BlocklyJsInterface {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep data models for Gson serialisation
-keep class iam699030.gmail.modeltop.data.model.** { *; }

# Gson TypeToken
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# libsu
-keep class com.topjohnwu.superuser.** { *; }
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

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile