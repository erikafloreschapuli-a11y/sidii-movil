# kotlinx.serialization: conservar los serializadores generados.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class mx.edu.utpuebla.sidii.** {
    *** Companion;
}
-keepclasseswithmembers class mx.edu.utpuebla.sidii.** {
    kotlinx.serialization.KSerializer serializer(...);
}
# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# WorkManager usa Room por reflexión: conservar los constructores de las bases generadas
-keep class * extends androidx.room.RoomDatabase { <init>(); }
# Los workers se crean por reflexión con (Context, WorkerParameters)
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
