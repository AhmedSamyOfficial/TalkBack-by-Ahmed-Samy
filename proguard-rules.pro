# R8 rules for the release measurement build.
#
# This is a first cut, not a shipped configuration. TalkBack reaches a lot of its classes by
# reflection; the @UsedByReflection and @UsedByNative markers in the :proguard module exist for
# exactly that reason. A release built only with these rules has not been run on a device, so
# treat the size it produces as a lower bound.

-keepattributes *Annotation*

-keep @com.google.android.apps.common.proguard.UsedByReflection class * { *; }
-keep @com.google.android.apps.common.proguard.UsedByNative class * { *; }
-keepclassmembers class * {
    @com.google.android.apps.common.proguard.UsedByReflection <init>(...);
    @com.google.android.apps.common.proguard.UsedByReflection <fields>;
    @com.google.android.apps.common.proguard.UsedByReflection <methods>;
    @com.google.android.apps.common.proguard.UsedByNative <methods>;
}

# Accessibility services, preference screens and the OCR factory are all created from names in
# XML or by the flavor split rather than from a direct reference.
-keep class * extends android.accessibilityservice.AccessibilityService { *; }
-keep class * extends androidx.preference.PreferenceFragmentCompat { *; }
-keep class com.ahmed.ocr.DefaultEngineFactory { *; }

# This fork leaves out optional pieces TalkBack refers to. AGP 8 turns R8 missing-class warnings
# into a build failure, so this measurement build allows them. Narrow this before anything ships.
-dontwarn **
