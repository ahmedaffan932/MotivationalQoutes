# R8 keep rules for the release build (minifyEnabled true, shrinkResources true).
# Libraries that ship their own consumer rules (AndroidX, Room, Hilt, Firebase, Play Billing,
# Google Mobile Ads, UMP, Lottie) need nothing here.

# Readable Crashlytics stack traces: keep line numbers, hide the source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Gson 2.9 has no bundled rules. It reads field names and generic signatures by reflection.
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
-dontwarn sun.misc.**
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Models parsed with Gson (quotes.json from assets, notification and intent extras) and stored
# with Room: their field names are the JSON keys and the column names, so keep them as they are.
-keep class com.example.motivational.qoutes.database.QuotModel { *; }
-keep class com.example.motivational.qoutes.database.Category { *; }

# Room type converters (Gson inside).
-keep class com.example.motivational.qoutes.database.CustomObjectConverter { *; }

# Picasso's optional OkHttp 3 downloader is not used.
-dontwarn com.squareup.okhttp.**
-dontwarn okhttp3.**
-dontwarn okio.**
