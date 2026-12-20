package com.music.musicflame.together

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.music.musicflame.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Cliente de archivos de las salas (modo "En compañía").
 *
 * La clave publishable de Supabase NO tiene acceso al bucket "salas" (el bucket no tiene políticas
 * para anon/authenticated). Todo pasa por Edge Functions que verifican el ID token de Firebase del
 * usuario y comprueban en Firebase RTDB si es anfitrión (subir/borrar) o miembro (descargar):
 *   - salas-upload-url   -> URL firmada de subida (la ruta la elige el servidor)
 *   - salas-download-url -> URL firmada de descarga (TTL corto)
 *   - salas-delete       -> borra archivos de la sala
 *   - salas-usage        -> espacio usado (solo totales)
 * Los archivos se suben/descargan directo a las URLs firmadas, así que no pasan por la función.
 *
 * Rutas de objeto: "{CODIGO_SALA}/{uuid-v4}.{ext}" (generadas por el servidor).
 *
 * Cómo verificar el cierre: con la clave publishable, estas tres llamadas deben dar 4xx:
 *   curl -i -X POST "$SUPABASE_URL/storage/v1/object/list/salas" -H "apikey: $KEY" \
 *        -H "Content-Type: application/json" -d '{"prefix":"","limit":10}'
 *   curl -i -X POST "$SUPABASE_URL/storage/v1/object/salas/ABC234/x.mp3" -H "apikey: $KEY" \
 *        -H "Content-Type: audio/mpeg" --data-binary @x.mp3
 *   curl -i -X DELETE "$SUPABASE_URL/storage/v1/object/salas/ABC234/x.mp3" -H "apikey: $KEY"
 */
object SupabaseSalas {
    private val BASE_URL: String get() = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val API_KEY: String get() = BuildConfig.SUPABASE_KEY

    /** Tope por archivo (el mismo que file_size_limit del bucket). */
    const val MAX_BYTES = 25L * 1024L * 1024L

    /** Extensiones permitidas (la misma lista blanca que salas-upload-url). */
    val EXTENSIONS = setOf("mp3", "flac", "ogg", "wav", "m4a", "wma", "aiff", "dsf", "opus")

    fun mimeFor(ext: String): String = when (ext.lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "flac" -> "audio/flac"
        "ogg", "opus" -> "audio/ogg"
        "wav" -> "audio/wav"
        "wma" -> "audio/x-ms-wma"
        "aiff" -> "audio/aiff"
        "dsf" -> "audio/x-dsf"
        else -> "application/octet-stream"
    }

    private fun errorText(conn: HttpURLConnection): String =
        try { conn.errorStream?.bufferedReader()?.use { it.readText() }?.take(300).orEmpty() } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err); "" }

    /** Código de sala = carpeta de la ruta ("ABC234/uuid.mp3" -> "ABC234"). */
    private fun roomOf(objectPath: String): String = objectPath.substringBefore('/')

    /** ID token de Firebase del usuario actual (Firebase lo renueva solo; [force] lo fuerza). */
    private fun idToken(force: Boolean): String {
        val user = FirebaseAuth.getInstance().currentUser ?: throw IOException("Sin sesión de Firebase")
        val t = Tasks.await(user.getIdToken(force), 15, TimeUnit.SECONDS)
        return t.token ?: throw IOException("Sin ID token")
    }

    /**
     * Llama a una Edge Function con { id_token, ...fields }. Si responde 401 reintenta una vez con
     * un token renovado. Devuelve el JSON de respuesta.
     */
    private fun callFunction(name: String, fields: Map<String, String>): JSONObject {
        if (BASE_URL.isBlank() || API_KEY.isBlank()) {
            throw IOException("Faltan SUPABASE_URL y SUPABASE_KEY en local.properties")
        }
        for (attempt in 0..1) {
            val body = JSONObject().put("id_token", idToken(force = attempt == 1))
            for ((k, v) in fields) body.put(k, v)
            val conn = URL("$BASE_URL/functions/v1/$name").openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("apikey", API_KEY)
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code == 401 && attempt == 0) continue
                if (code !in 200..299) throw IOException("Supabase respondió $code ${errorText(conn)}")
                return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("No autorizado")
    }

    /**
     * Sube [file] a la sala [roomCode] y devuelve la ruta de objeto que eligió el servidor.
     * [onProgress] recibe (bytes enviados, bytes totales) mientras sube.
     */
    suspend fun upload(
        context: android.content.Context,
        roomCode: String,
        file: File,
        ext: String,
        onProgress: (sent: Long, total: Long) -> Unit = { _, _ -> }
    ): String = withContext(Dispatchers.IO) {
        if (file.length() > MAX_BYTES) throw IOException(context.getString(com.music.musicflame.R.string.sb_file_too_big, MAX_BYTES / (1024L * 1024L)))
        val signed = callFunction("salas-upload-url", mapOf("room_code" to roomCode, "ext" to ext.lowercase()))
        val path = signed.getString("path")
        val conn = URL(signed.getString("signed_url")).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "PUT"
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(file.length())
            conn.setRequestProperty("Content-Type", mimeFor(ext))
            conn.setRequestProperty("x-upsert", "false")
            val total = file.length()
            onProgress(0L, total)
            file.inputStream().use { input ->
                conn.outputStream.use { out ->
                    val buf = ByteArray(16 * 1024)
                    var sent = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        sent += n
                        onProgress(sent, total)
                    }
                }
            }
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Supabase respondió $code ${errorText(conn)}")
        } finally {
            conn.disconnect()
        }
        path
    }

    /**
     * Descarga "{objectPath}" en [dest] (escribe a .part y renombra al terminar).
     * [onProgress] recibe (bytes recibidos, bytes totales); el total es -1 si el servidor no lo dice.
     */
    suspend fun download(
        context: android.content.Context,
        objectPath: String,
        dest: File,
        onProgress: (received: Long, total: Long) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        val signed = callFunction("salas-download-url", mapOf("room_code" to roomOf(objectPath), "path" to objectPath))
        val conn = URL(signed.getString("signed_url")).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        val part = File(dest.parentFile, dest.name + ".part")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Supabase respondió $code ${errorText(conn)}")
            val total = conn.contentLengthLong
            onProgress(0L, total)
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    var received = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        received += n
                        onProgress(received, total)
                    }
                }
            }
            if (dest.exists()) dest.delete()
            if (!part.renameTo(dest)) throw IOException(context.getString(com.music.musicflame.R.string.sb_save_failed))
        } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
            part.delete()
            throw t
        } finally {
            conn.disconnect()
        }
    }

    /** Espacio ocupado en el bucket "salas" (solo archivos que hay AHORA en el bucket). */
    data class Usage(val usedBytes: Long, val files: Int) {
        val remainingBytes: Long get() = (PLAN_BYTES - usedBytes).coerceAtLeast(0L)
        val fraction: Float get() = (usedBytes.toFloat() / PLAN_BYTES).coerceIn(0f, 1f)
    }

    /** Almacenamiento del plan gratis de Supabase (1 GB para todo el proyecto). */
    const val PLAN_BYTES = 1024L * 1024L * 1024L

    fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L * 1024L -> "%.2f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        else -> "${bytes / 1024L} KB"
    }

    /** Totales del bucket, calculados por la Edge Function salas-usage (el cliente ya no lista nada). */
    suspend fun usage(): Usage = withContext(Dispatchers.IO) {
        val r = callFunction("salas-usage", emptyMap())
        Usage(r.optLong("bytes", 0L), r.optInt("files", 0))
    }

    /**
     * Borra objetos del bucket vía salas-delete (un archivo por llamada; el servidor exige ser
     * anfitrión de la sala). Los errores se ignoran (best-effort).
     */
    suspend fun delete(objectPaths: Collection<String>) = withContext(Dispatchers.IO) {
        for (p in objectPaths) {
            try { callFunction("salas-delete", mapOf("room_code" to roomOf(p), "path" to p)) } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
        }
    }
}
