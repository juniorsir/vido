# Vido R8 / ProGuard keep rules

# Preserve youtubedl-android native/process bridge classes & mapper models
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**

# Preserve Apache Commons Compress (uses reflection for zip extra fields when unpacking libpython.zip.so / libffmpeg.zip.so)
-keep class org.apache.commons.compress.** { *; }
-dontwarn org.apache.commons.compress.**

# Preserve Apache Commons IO (used by YoutubeDL & ZipUtils)
-keep class org.apache.commons.io.** { *; }
-dontwarn org.apache.commons.io.**

# Preserve Jackson annotations & ObjectMapper (used by youtubedl-android VideoInfo mapper)
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**

# Preserve kotlinx.serialization generated serializers & route types
-keepattributes *Annotation*, Signature, RuntimeVisibleAnnotations, InnerClasses, EnclosingMethod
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
