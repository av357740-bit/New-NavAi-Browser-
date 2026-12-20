# Room Database keep rules
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# WebView & JavaScript interface rules
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Domain & Entity models serialization
-keep class com.jestk.browser.domain.model.** { *; }
-keep class com.jestk.browser.data.local.entity.** { *; }

# Coil image loader
-keep class coil.** { *; }
-dontwarn coil.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**

# AI Form Automation engine
-keep class com.jestk.browser.ai.** { *; }

# Optional Readability / ML Kit hooks (Part 2 safe)
-dontwarn com.google.mlkit.**
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
