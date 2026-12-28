package com.music.musicflame.friends

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.Base64
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.music.musicflame.api.AppHttp
import com.music.musicflame.together.TogetherAvatar
import com.music.musicflame.together.TogetherManager
import com.music.musicflame.ui.blobatar.renderBlobatarBitmap
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/**
 * Iconos del widget de amigos: el tuyo y el de tu amigo.
 * Pueden ser la foto de tu cuenta de Google, el icono de "En compañía" o tu Blobatar.
 *
 * El widget (RemoteViews) solo muestra bitmaps, así que aquí se arma un bitmap redondo de cualquiera de los tres.
 * La foto de Google se baja una vez a la caché (nunca en el hilo del widget); mientras no esté se ve el Blobatar.
 */
object FriendAvatars {
    const val AUTO = "auto"
    const val GOOGLE = "google"
    const val ICON = "icon"
    const val BLOBATAR = "blobatar"

    /** El icono de En compañía se manda al amigo a 96 px (~3 KB); el original de 160 px no hace falta aquí. */
    private const val ICON_SEND_PX = 96
    private const val MAX_PHOTO_BYTES = 1_000_000L

    /** Lo que se publica de mí para que el widget de mis amigos me dibuje. */
    class Mine(val kind: String, val url: String, val icon: String, val seed: String)

    private fun googlePhoto(c: Context): String =
        com.music.musicflame.data.runLogged { GoogleSignIn.getLastSignedInAccount(c.applicationContext)?.photoUrl?.toString() }
            .getOrNull().orEmpty()

    /** Icono de En compañía reducido, en base64 ("" si no tengo). */
    private fun iconForFriends(c: Context): String {
        val source = TogetherAvatar.decode(TogetherAvatar.load(c)) ?: return ""
        val small = Bitmap.createScaledBitmap(source, ICON_SEND_PX, ICON_SEND_PX, true)
        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** Mi elección ya resuelta: si pedí algo que no tengo (ej. Google sin sesión), cae a Google > icono > Blobatar. */
    private fun resolveKind(pref: String, hasGoogle: Boolean, hasIcon: Boolean): String {
        val auto = when {
            hasGoogle -> GOOGLE
            hasIcon -> ICON
            else -> BLOBATAR
        }
        return when (pref) {
            GOOGLE -> if (hasGoogle) GOOGLE else auto
            ICON -> if (hasIcon) ICON else auto
            BLOBATAR -> BLOBATAR
            else -> auto
        }
    }

    /** Lo que publico de mí en cada sincronización (incluye el icono reducido en base64 si uso ese). */
    fun mine(c: Context): Mine {
        val app = c.applicationContext
        val google = googlePhoto(app)
        val icon = if (TogetherAvatar.load(app) != null) iconForFriends(app) else ""
        val kind = resolveKind(FriendsRepository.avatarPref(app), google.isNotEmpty(), icon.isNotEmpty())
        return Mine(
            kind = kind,
            url = if (kind == GOOGLE) google else "",
            icon = if (kind == ICON) icon else "",
            seed = TogetherManager.currentName(app)
        )
    }

    /** URL de mi foto de Google solo si es la que estoy usando (para bajarla a la caché); "" si no. */
    fun myPhotoUrlInUse(c: Context): String {
        val app = c.applicationContext
        val google = googlePhoto(app)
        val kind = resolveKind(FriendsRepository.avatarPref(app), google.isNotEmpty(), TogetherAvatar.load(app) != null)
        return if (kind == GOOGLE) google else ""
    }

    /** Mi icono ya redondo, listo para el widget (no codifica nada: es el que se pinta en pantalla). */
    fun bitmapOfMine(c: Context, px: Int): Bitmap {
        val app = c.applicationContext
        val google = googlePhoto(app)
        val iconB64 = TogetherAvatar.load(app).orEmpty()
        val kind = resolveKind(FriendsRepository.avatarPref(app), google.isNotEmpty(), iconB64.isNotEmpty())
        val seed = TogetherManager.currentName(app).ifBlank { "MusicFlame" }
        return render(app, kind, google, iconB64, seed, px)
    }

    fun bitmapOf(c: Context, f: Friend, px: Int): Bitmap =
        render(c, f.avatarKind, f.avatarUrl, f.avatarIcon, f.avatarSeed.ifBlank { f.name }.ifBlank { "MusicFlame" }, px)

    private fun render(c: Context, kind: String, url: String, icon: String, seed: String, px: Int): Bitmap {
        val raw: Bitmap? = when (kind) {
            GOOGLE -> cachedPhoto(c, url)
            ICON -> TogetherAvatar.decode(icon)
            else -> null
        }
        // Fondo del círculo con el color del tema (Material You) por si la figura deja huecos.
        val background = c.getColor(android.R.color.system_neutral2_700)
        return circle(raw ?: renderBlobatarBitmap(seed, px), px, background)
    }

    private fun circle(src: Bitmap, px: Int, background: Int): Bitmap {
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background }
        canvas.drawCircle(px / 2f, px / 2f, px / 2f, fill)
        val scale = px.toFloat() / minOf(src.width, src.height)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate((px - src.width * scale) / 2f, (px - src.height * scale) / 2f)
        }
        val shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
        canvas.drawCircle(px / 2f, px / 2f, px / 2f, paint)
        return out
    }

    /** El icono con el anillo de colores alrededor, igual que en la app. Sin colores, el icono tal cual. */
    fun ringed(avatar: Bitmap, colors: List<Int>): Bitmap {
        if (colors.isEmpty()) return avatar
        val size = avatar.width.toFloat()
        val stroke = size * 0.08f
        val inset = stroke + size * 0.04f
        val out = Bitmap.createBitmap(avatar.width, avatar.width, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            // Se repite el primero al final para que no haya corte donde cierra el círculo.
            shader = SweepGradient(size / 2f, size / 2f, (colors + colors.first()).toIntArray(), null)
        }
        canvas.drawCircle(size / 2f, size / 2f, (size - stroke) / 2f, ring)
        canvas.drawBitmap(avatar, null, RectF(inset, inset, size - inset, size - inset), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    // ---- Caché en disco de fotos de Google ----

    private fun dir(c: Context) = File(c.applicationContext.cacheDir, "friend_avatars").apply { mkdirs() }

    private fun fileFor(c: Context, url: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir(c), "$hash.jpg")
    }

    private fun cachedPhoto(c: Context, url: String): Bitmap? {
        if (url.isBlank()) return null
        val file = fileFor(c, url)
        return if (file.exists()) com.music.musicflame.data.runLogged { BitmapFactory.decodeFile(file.path) }.getOrNull() else null
    }

    /** Baja la foto si todavía no está. Usa red: llamar solo en segundo plano. true si guardó algo nuevo. */
    fun download(c: Context, url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val file = fileFor(c, url)
        if (file.exists()) return false
        return com.music.musicflame.data.runLogged {
            AppHttp.client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val body = response.body ?: return@use false
                if (!response.isSuccessful || body.contentLength() > MAX_PHOTO_BYTES) return@use false
                val bytes = body.bytes()
                if (bytes.size > MAX_PHOTO_BYTES) return@use false
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use false
                val side = minOf(bitmap.width, bitmap.height, 192)
                val square = Bitmap.createScaledBitmap(bitmap, side, side, true)
                file.outputStream().use { square.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                true
            }
        }.getOrDefault(false)
    }

    /** Borra las fotos que ya no se usan (por ejemplo, de un amigo quitado o con otra foto). */
    fun prune(c: Context, keepUrls: Set<String>) {
        val keep = keepUrls.map { fileFor(c, it).name }.toSet()
        dir(c).listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
    }

    fun clearAll(c: Context) {
        dir(c).listFiles()?.forEach { it.delete() }
    }
}
