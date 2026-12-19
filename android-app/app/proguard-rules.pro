# SpendWise Android Production R8 / ProGuard Rules

# Preserve generic signatures, annotations, and inner classes needed by Retrofit, Gson, and Room
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# Keep all SpendWise API DTOs and Retrofit service interfaces
-keep class com.spendwise.app.data.remote.** { *; }
-keepclassmembers class com.spendwise.app.data.remote.** { *; }

# Keep Room entities, SQLCipher JNI, and database classes
-keep class com.spendwise.app.data.local.entity.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep class net.zetetic.** { *; }
-dontwarn net.zetetic.**
-dontwarn androidx.room.paging.**

# Keep WorkManager workers & NotificationListenerService instantiated via reflection
-keep class com.spendwise.app.sync.FinanceSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.spendwise.app.notifications.DailySummaryWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.spendwise.app.detection.BankNotificationListener { *; }

# Gson serialization rules
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Retrofit / OkHttp standard R8 rules
-dontwarn retrofit2.**
-keep class retrofit2.** { *; }
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn com.google.errorprone.annotations.**

# Strip debug/verbose Log calls in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
