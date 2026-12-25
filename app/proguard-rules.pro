# =============================================================================
# MusicFlame — ProGuard / R8 rules
# Activa con: isMinifyEnabled = true en app/build.gradle.kts (bloque release)
# =============================================================================

# Conserva números de línea en stack traces (útil para crash reports)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Conserva anotaciones en general (Compose, Retrofit, etc.)
-keepattributes *Annotation*

# =============================================================================
# 1. MODELOS DE DATOS PROPIOS (JSON / Firebase / Gson)
#    R8 cambia el nombre de los campos y Gson / Firebase los busca por nombre
# =============================================================================

# Todos los data class / POJO del paquete data y together que se
# serializan o se mandan a Firebase como Map
-keep class com.music.musicflame.data.** { *; }
-keep class com.music.musicflame.together.** { *; }

# Modelos de la API de YouTube (Retrofit + Gson los instancia por reflexión)
-keep class com.music.musicflame.api.** { *; }

# =============================================================================
# 2. RETROFIT — las interfaces se crean por Proxy dinámico (reflexión pura)
# =============================================================================
-keep,allowobfuscation interface * {
    @retrofit2.http.GET <methods>;
    @retrofit2.http.POST <methods>;
    @retrofit2.http.PUT <methods>;
    @retrofit2.http.DELETE <methods>;
    @retrofit2.http.HEAD <methods>;
    @retrofit2.http.PATCH <methods>;
    @retrofit2.http.OPTIONS <methods>;
    @retrofit2.http.HTTP <methods>;
}
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn retrofit2.**

# =============================================================================
# 3. GSON — necesita los nombres de campo tal cual
# =============================================================================
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# =============================================================================
# 4. OKHTTP — Kotlin extension functions y clases internas
# =============================================================================
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# =============================================================================
# 5. FIREBASE REALTIME DATABASE
#    getValue(SomeClass::class.java) usa reflexión sobre los campos de la clase
# =============================================================================
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# =============================================================================
# 6. GOOGLE SIGN-IN / AUTH
# =============================================================================
-keep class com.google.android.gms.auth.** { *; }
-keep class com.google.android.gms.common.** { *; }

# =============================================================================
# 7. JAUDIOTAGGER — carga clases de formato por nombre (AudioFileIO.read)
# =============================================================================
-keep class org.jaudiotagger.** { *; }
# jaudiotagger lee MP4/M4A con jcodec, que crea cada caja por reflexión
-keep class org.jcodec.** { *; }
-dontwarn org.jcodec.**
-dontwarn org.jaudiotagger.**

# =============================================================================
# 8. ANDROIDX SECURITY (EncryptedSharedPreferences / Android Keystore)
#    Usa reflexión interna para el esquema de cifrado
# =============================================================================
-keep class androidx.security.crypto.** { *; }
-dontwarn androidx.security.crypto.**

# =============================================================================
# 9. LITERT-LM (IA local — Gemma 4 E2B)
#    El runtime JNI busca clases Java por nombre desde C++
# =============================================================================
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# =============================================================================
# 10. ONNX RUNTIME (wake word — WakeFeatureExtractor)
# =============================================================================
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# =============================================================================
# 11. SERVICIOS, RECEIVERS Y PROVIDERS DE ANDROID
#     Android los instancia por nombre desde el Manifest; R8 no los toca si
#     están en el Manifest, pero lo declaramos explícito por si acaso
# =============================================================================
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.app.Application
-keep public class * extends androidx.work.Worker
-keep public class * extends androidx.work.CoroutineWorker

# Quick Settings Tiles
-keep class com.music.musicflame.** extends android.service.quicksettings.TileService { *; }

# =============================================================================
# 12. COIL (cargador de imágenes) — Fetchers personalizados registrados
#     por nombre de clase
# =============================================================================
-keep class com.music.musicflame.data.EmbeddedAlbumArtFetcher { *; }
-keep class com.music.musicflame.data.SongArtBitmapLoader { *; }

# =============================================================================
# 13. ENUMS PROPIOS
#     R8 puede inline-ear enums; los que se guardan como String en SharedPrefs
#     (ej. AppFont, AppLanguage, AiModel, ArtworkSource) deben mantener name()
# =============================================================================
-keepclassmembers enum com.music.musicflame.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    public final java.lang.String name();
    public final int ordinal();
}

# =============================================================================
# 14. KOTLIN COROUTINES / METADATA
# =============================================================================
-keepattributes RuntimeVisibleAnnotations
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**
-dontwarn kotlinx.**

# =============================================================================
# 15. REGLAS DE ADVERTENCIA — librerías que referencian APIs opcionales
# =============================================================================
-dontwarn javax.annotation.**
-dontwarn sun.misc.Unsafe
-dontwarn java.lang.invoke.**

# =============================================================================
# 16. ROOM — entidades, DAOs y la clase AppDatabase
#     Room genera código en tiempo de compilación pero la reflexión de Android
#     puede buscar las entidades por nombre al abrir la base de datos
# =============================================================================
-keep class com.music.musicflame.data.db.** { *; }
-keep @androidx.room.Database class * { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# =============================================================================
# 17. WORKMANAGER — AutomixLibraryWorker
#     WorkManager instancia Workers por nombre de clase (className en la DB interna)
# =============================================================================
-keep class com.music.musicflame.audio.AutomixLibraryWorker { *; }

# =============================================================================
# 18. VIEWMODEL — WrappedViewModel
#     AndroidViewModel se instancia por reflexión vía ViewModelProvider.Factory
# =============================================================================
-keep class com.music.musicflame.wrapped.WrappedViewModel { *; }

# =============================================================================
# 19. ENUMS GUARDADOS POR .name EN SHAREDPREFS — clases específicas
#     AnomalyType.valueOf(), ArtworkSource.valueOf(), PlaylistKind.valueOf(),
#     AlbumArtShapeType.valueOf() — refuerzo explícito además de la regla 13
# =============================================================================
-keepnames class com.music.musicflame.data.AnomalyType
-keepnames class com.music.musicflame.data.ArtworkSource
-keepnames class com.music.musicflame.data.PlaybackContextTracker$PlaylistKind
-keepnames class com.music.musicflame.AlbumArtShapeType

# =============================================================================
# 20. WEBVIEW — YoutubeVerifyWebView / YoutubePlayerScreen
#     Sin @JavascriptInterface pero WebViewClient se subclasea: conservar métodos
# =============================================================================
-keepclassmembers class * extends android.webkit.WebViewClient {
    public void onPageStarted(android.webkit.WebView, java.lang.String, android.graphics.Bitmap);
    public void onPageFinished(android.webkit.WebView, java.lang.String);
    public boolean shouldOverrideUrlLoading(android.webkit.WebView, android.webkit.WebResourceRequest);
}

# =============================================================================
# 21. YOUTUBE (descarga M4A) — Python llama a ProgressListener.onProgress por nombre
# =============================================================================
-keep class com.music.musicflame.data.YoutubeDownloader$ProgressListener { *; }
-keepclassmembers class * implements com.music.musicflame.data.YoutubeDownloader$ProgressListener { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**

-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
-keep class org.apache.commons.io.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class org.tukaani.xz.** { *; }
-keep class com.fasterxml.jackson.annotation.** { *; }
-keepclassmembers class * { @com.fasterxml.jackson.annotation.* *; }
-dontwarn org.apache.commons.**


# =============================================================================
# LOGS (Ajustes > Logs): nombres legibles en las pilas que se envian por correo
#    Sin esto R8 renombra las clases de la app y la pila llega ilegible.
#    -keepnames conserva el nombre solo de lo que R8 deja vivo: no impide quitar codigo sin usar.
# =============================================================================
-keepnames class com.music.musicflame.** { *; }

# MP3: los métodos nativos se enlazan por nombre de clase y método
-keep class com.music.musicflame.audio.Mp3Encoder { *; }
