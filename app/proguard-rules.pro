# kotlinx.serialization — keep the serializers generated for @Serializable classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class io.github.frado0.rinaproxy.**$$serializer { *; }
-keepclassmembers class io.github.frado0.rinaproxy.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.frado0.rinaproxy.** {
    kotlinx.serialization.KSerializer serializer(...);
}
