# Keep Kotlinx Serialization generated serializers for Stream Catalog & offline datasets
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.clockapp.**$$serializer { *; }
-keepclassmembers class com.clockapp.** {
    *** Companion;
}
-keepclasseswithmembers class com.clockapp.** {
    kotlinx.serialization.KSerializer serializer(...);
}
