-keep class jp.wasabeef.blurry.** { *; }
-keepnames class com.netmusiclite.** { *; }
-keepattributes SourceFile,LineNumberTable

# cnwearoverlay HapticConstants reflection support
-keep,allowshrinking,allowoptimization class androidx.wear.compose.foundation.rotary.HapticConstants {}
-keepclassmembers class androidx.wear.compose.foundation.rotary.HapticConstants {
    java.lang.Integer scrollFocus;
    java.lang.Integer scrollTick;
    java.lang.Integer scrollLimit;
}
-if class cc.star0.wear.lib.cnwearoverlay.runtime.CnWearOverlay {
    public static java.lang.Object rotaryConstants(java.lang.Class);
}
-keep,allowoptimization class androidx.wear.compose.foundation.rotary.HapticConstants$Wear4RotaryHapticConstants {
    <init>();
}
