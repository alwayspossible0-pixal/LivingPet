# ALWAYS POSSIBLE Universal R8 Hardening & Performance Rules
-renamesourcefileattribute "Powered by ALWAYS POSSIBLE"
-repackageclasses 'alwayspossible.core'
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-allowaccessmodification

# Strip noisy debug logs in Release for faster execution
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Preserve Ownership Guard & Runtime Annotations
-keep class com.alwayspossible.guard.** { *; }
-keep @interface com.alwayspossible.guard.** { *; }
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * { @androidx.annotation.Keep *; }

# Preserve WebView JavascriptInterface Bridges (.riv / HTML UI)
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve JNI / Native Bridges (llama.cpp, Cactus, Rive, WebRTC)
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keep class app.rive.** { *; }
-keep class com.cactus.** { *; }
-keep class io.cactus.** { *; }
-keep class android.llama.** { *; }
-keep class de.kherud.** { *; }
-keep class org.webrtc.** { *; }
-keep class com.topjohnwu.superuser.** { *; }

# Preserve Android Core Entry Points, Widgets & Services
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Application
-keep public class * extends android.app.Service
-keep public class * extends android.accessibilityservice.AccessibilityService
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.appwidget.AppWidgetProvider
-keep public class * extends android.content.ContentProvider
-keepclasseswithmembers class * {
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Preserve Room, Gson, Kotlinx Serialization & Firebase Models
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
    @com.google.firebase.database.PropertyName <methods>;
    @com.google.firebase.database.PropertyName <fields>;
}
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class **$$serializer { *; }
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Silence harmless R8 Full Mode optional-dependency warnings
-dontwarn kotlin.**
-dontwarn kotlinx.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.webrtc.**
-dontwarn app.rive.**
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn javax.annotation.**
-dontwarn sun.misc.Unsafe
