# Readium nutzt Reflection für Publication-Services und JSON-Serialisierung.
-keep class org.readium.r2.** { *; }
-keep class org.readium.adapter.** { *; }

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }

# Readiums Navigator injiziert JavaScript-Bridges in die WebView.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
