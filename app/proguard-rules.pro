# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.esf.calisthenics.core.model.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.esf.calisthenics.core.model.**$$serializer { *; }

# v8 growth models (growth.json) use kotlinx.serialization like the rest of core.model (kept above).
# Play Billing, AdMob/UMP and Media3 ship their own consumer R8 rules.

# MediaPipe (camera rep counting) ships no R8 rules. Its native code looks classes up by name, protobuf-lite reads
# the fields of its messages by reflection, and Flogger finds its logging backend by name.
-keep class com.google.mediapipe.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
-keep class com.google.common.flogger.** { *; }
# Referenced by the library's profiler and graph templates, which the app doesn't use, and not shipped in its AAR.
-dontwarn com.google.mediapipe.proto.CalculatorProfileProto$CalculatorProfile
-dontwarn com.google.mediapipe.proto.GraphTemplateProto$CalculatorGraphTemplate
