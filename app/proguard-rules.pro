# Add project specific ProGuard rules here.
# Keep source file and line numbers for readable crash diagnostics in release builds
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Preserve VoxCare data models for Firebase Firestore reflection/serialization
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** { *; }

# Keep @Keep annotated classes and members
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * {*;}
-keepclasseswithmembers class * {
    @androidx.annotation.Keep <methods>;
}
-keepclasseswithmembers class * {
    @androidx.annotation.Keep <fields>;
}

# Moshi & Kotlin codegen / reflection
-keepclasseswithmembers class * {
    @com.squareup.moshi.JsonClass <methods>;
}
-keep class com.squareup.moshi.** { *; }
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement

# Retrofit & OkHttp
-keepattributes Signature,Exceptions
-keepclassmembers class * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# Jetpack Credential Manager / Google Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# ZXing QR Code generation
-keep class com.google.zxing.** { *; }

# Firebase & Coroutines
-dontwarn com.google.firebase.**
-dontwarn kotlinx.coroutines.**
