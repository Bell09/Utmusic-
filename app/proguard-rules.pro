-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.usic.player.**$$serializer { *; }
-keepclassmembers class com.usic.player.** {
    *** Companion;
}
