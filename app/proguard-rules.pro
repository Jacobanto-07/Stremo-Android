# STREMO Production R8 / ProGuard Rules

# Preserve line numbers and anonymized source names for readable crash traces
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# Kotlinx Serialization (Navigation Compose @Serializable routes, manifests, provider catalogs)
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class com.example.**$$serializer {
    *;
}
-keep @kotlinx.serialization.Serializable class com.example.** { *; }

# Moshi & Kotlin reflection (TMDB DTO parsing)
-keep class kotlin.Metadata { *; }
-keep class com.squareup.moshi.** { *; }
-keep class com.example.data.remote.tmdb.** { *; }
-keepclassmembers class com.example.data.remote.tmdb.** { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}

# Retrofit & OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn retrofit2.**
-keepattributes Signature,Exceptions
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# Room Database Entities & DAOs
-keep class com.example.database.** { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Media3 ExoPlayer (adaptive HLS/DASH extractors & track selection)
-dontwarn androidx.media3.**
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.common.** { *; }
-keep class androidx.media3.ui.** { *; }

# Coil Image Loading
-dontwarn coil.**

# Domain models & BuildConfig diagnostics
-keep class com.example.domain.model.** { *; }
-keep class com.example.BuildConfig { *; }
