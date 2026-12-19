-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.example.data.model.** { *; }
-keep class com.example.engine.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
