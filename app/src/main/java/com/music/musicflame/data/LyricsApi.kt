package com.music.musicflame.data

import com.music.musicflame.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Resultado devuelto por lrclib.net. `syncedLyrics` viene en formato LRC
 * (con marcas de tiempo por línea); `plainLyrics` es texto plano sin sincronizar.
 *
 * `lyricsfile` es el formato nuevo de LRCLIB (YAML) y, cuando `hasWordSync` es true, trae
 * los tiempos de cada palabra. Ver [LyricsfileConverter] y [bestLyricsText].
 */
data class LrcLibResult(
    val id: Long? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val hasWordSync: Boolean? = null,
    val lyricsfile: String? = null
)

/**
 * Mejor texto de letra disponible en el resultado, listo para guardar y para
 * [LyricsParser.parse]: palabra por palabra (Lyricsfile) > LRC por línea > texto plano.
 * Si el Lyricsfile no se puede leer, cae a lo de siempre.
 */
fun LrcLibResult.bestLyricsText(): String? {
    if (hasWordSync == true && !lyricsfile.isNullOrBlank()) {
        LyricsfileConverter.toEnhancedLrc(lyricsfile)?.let { return it }
    }
    return syncedLyrics?.takeIf { it.isNotBlank() } ?: plainLyrics?.takeIf { it.isNotBlank() }
}

interface LyricsApiService {
    // Búsqueda exacta: usada cuando conocemos título + artista + duración aproximada.
    @GET("api/get")
    suspend fun get(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String,
        @Query("album_name") albumName: String? = null,
        @Query("duration") durationSeconds: Int? = null
    ): retrofit2.Response<LrcLibResult>

    // Búsqueda libre: usada cuando el usuario escribe manualmente qué buscar.
    @GET("api/search")
    suspend fun search(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String? = null
    ): retrofit2.Response<List<LrcLibResult>>
}

object LyricsApi {
    // Identificador público de la app en LRCLIB (tipo client-side). No es un secreto: va
    // dentro de la app a propósito y sube los límites de peticiones.
    private const val LRCLIB_APP_ID = "VJM75TiMEVdx_8xg4vPOtti0uNsFhGQ2cwZpOPFfd9E"
    private val USER_AGENT = "MusicFlame v${BuildConfig.VERSION_NAME} (https://github.com/ShimuroNaga/MusicFlame)"

    // Si LRCLIB responde 429 (demasiadas peticiones) se respeta Retry-After: las peticiones
    // siguientes esperan (o fallan rápido si la espera es larga) en vez de insistir y arriesgar un bloqueo.
    @Volatile private var blockedUntilMs = 0L
    private const val MAX_WAIT_MS = 15_000L

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val wait = blockedUntilMs - System.currentTimeMillis()
                if (wait > MAX_WAIT_MS) throw java.io.IOException("LRCLIB pidió esperar; se reintenta más tarde")
                if (wait > 0) Thread.sleep(wait)

                val response = chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .header("Lrclib-App-Id", LRCLIB_APP_ID)
                        .build()
                )
                if (response.code == 429) {
                    val seconds = response.header("Retry-After")?.trim()?.toLongOrNull() ?: 30L
                    blockedUntilMs = System.currentTimeMillis() + seconds.coerceIn(1L, 120L) * 1000L
                }
                response
            }
            .build()
    }

    val service: LyricsApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://lrclib.net/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(LyricsApiService::class.java)
    }
}
