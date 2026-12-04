# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class il.co.pharmradar.**$$serializer { *; }
-keepclassmembers class il.co.pharmradar.** {
    *** Companion;
}
-keepclasseswithmembers class il.co.pharmradar.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep osmdroid classes
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
