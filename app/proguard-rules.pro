-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.pawviewer.app.data.network.**$$serializer { *; }
-keepclassmembers class io.pawviewer.app.data.network.** {
    *** Companion;
}
-keepclasseswithmembers class io.pawviewer.app.data.network.** {
    kotlinx.serialization.KSerializer serializer(...);
}
