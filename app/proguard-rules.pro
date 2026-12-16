# Keep NewPipeExtractor Rhino JS engine classes (required for YouTube stream extraction)
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**

# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.dontlistenufeel.app.**$$serializer { *; }
-keepclassmembers class com.dontlistenufeel.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.dontlistenufeel.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
