# ALWAYS POSSIBLE Tight Single-Pass R8 Rules
-renamesourcefileattribute Powered_by_ALWAYS_POSSIBLE
-repackageclasses 'alwayspossible.core'
-keepattributes *Annotation*,Signature,SourceFile,LineNumberTable
-allowaccessmodification

# Strip debug logs in Release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Keep Ownership Guard & Explicit @Keep
-keep class com.alwayspossible.guard.AlwaysPossibleGuard {
    public static final java.lang.String POWERED_BY;
    public static final java.lang.String OWNER_ENTITY;
    public static void verifyAsync(android.content.Context);
}
-keep class com.alwayspossible.guard.AlwaysPossibleInitProvider { <init>(); }
-keep @interface com.alwayspossible.guard.** { *; }
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * { @androidx.annotation.Keep *; }

# Keep only @JavascriptInterface methods (WebView bridge)
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep JNI native entry points only
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Keep core Android components & custom Views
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

# Keep Room & Serialization models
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

# Silence optional dependency warnings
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
