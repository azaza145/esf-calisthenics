# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.esf.calisthenics.core.model.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.esf.calisthenics.core.model.**$$serializer { *; }

# v8 growth models (growth.json) use kotlinx.serialization like the rest of core.model (kept above).
# Play Billing, AdMob/UMP and Media3 ship their own consumer R8 rules.
