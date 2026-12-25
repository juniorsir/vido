# Vido R8 / ProGuard keep rules

# Preserve youtubedl-android native/process bridge classes
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**

# Preserve kotlinx.serialization generated serializers & route types
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class io.github.juniorsir.vido.** { *; }

# Preserve Room entities & converters
-keep class io.github.juniorsir.vido.data.local.** { *; }

# OkHttp optional dependency warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
