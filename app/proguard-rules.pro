# NewPipeExtractor is reflection-heavy and is loaded through StreamingService.
-keep class org.schabi.newpipe.extractor.** { *; }
-keep interface org.schabi.newpipe.extractor.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-keep class com.grack.nanojson.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.schabi.newpipe.extractor.**
-dontwarn javax.annotation.**
-dontwarn com.grack.nanojson.**
-dontwarn org.jsoup.**
-dontwarn okhttp3.**
-dontwarn okio.**

# Kotlin serialization (backup/restore DTOs)
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.akita.app.**$$serializer { *; }
-keepclassmembers class com.akita.app.** { *** Companion; }
-keepclasseswithmembers class com.akita.app.** { kotlinx.serialization.KSerializer serializer(...); }
