package com.music.musicflame.friends

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.text.format.DateUtils
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.compose.ui.graphics.toArgb
import com.music.musicflame.R
import com.music.musicflame.data.LanguageManager
import com.music.musicflame.data.ProfileLook
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.ui.theme.parseCustomTextColor
import com.music.musicflame.widget.WidgetColors
import com.music.musicflame.widget.applyWidgetBackground
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Widget "Amigo": su icono y el tuyo, qué escucha, su frase, los días de amistad, cómo lo llamas
 * (familiar, pareja, amigo, mejores amigos) y la letra de la canción. Solo lectura: no reproduce nada.
 *
 * Se puede redimensionar de 1x2 a 3x4 (por defecto 2x2). Android 12+ deja mandar un layout por cada tamaño
 * (RemoteViews con mapa de tamaños): cada [Spec] dice qué layout se usa y qué cosas caben en ese tamaño.
 */
class FriendWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context)
        syncAsync(context, force = false)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            refresh(context)
            syncAsync(context, force = true)
        }
        if (intent.action == ACTION_NEXT) showNext(context)
    }

    /** Cambia de amigo desde el widget: repinta ya y luego trae la foto y la letra del nuevo. */
    private fun showNext(context: Context) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                com.music.musicflame.data.runLogged {
                    FriendsRepository.selectNext(app)
                    refresh(app)
                    withTimeoutOrNull(8_000) { if (FriendsRepository.warmCaches(app)) refresh(app) }
                }
            } finally {
                pending.finish()
            }
        }
    }

    /**
     * goAsync() mantiene vivo el proceso mientras baja la lista. Antes se lanzaba en un scope suelto
     * y MagicOS/Android congelaban el proceso al terminar el receiver: el widget se quedaba viejo.
     */
    private fun syncAsync(context: Context, force: Boolean) {
        val app = context.applicationContext
        if (!FriendsRepository.isEnrolled(app)) return
        // Desactivado y sin amigos En línea: no se gasta red en la sincronización periódica (lo pedido a mano sí sincroniza).
        if (!force && FriendsRepository.shouldSkipIdleSync(app)) return
        if (!FriendsRepository.hasNetwork(app)) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(9_000) { com.music.musicflame.data.runLogged { FriendsRepository.sync(app) } }
            } finally {
                pending.finish()
            }
        }
    }

    /** Qué layout se usa a partir de cierto tamaño (dp) y qué cosas se muestran en él. */
    private class Spec(
        val widthDp: Float,
        val heightDp: Float,
        @LayoutRes val layout: Int,
        val avatarDp: Int,
        val myAvatarDp: Int,
        val showMine: Boolean,
        val showStatus: Boolean,
        val showArtist: Boolean,
        val showDays: Boolean,
        val lyricLines: Int,
        val showRefresh: Boolean = true
    )

    /**
     * Colores del widget: el fondo sale de la paleta de la app con la opacidad elegida en Ajustes > Apariencia,
     * y el texto es el de la paleta ("Adaptativo") o el que eligió el usuario ("Personalizado").
     */
    private class Look(val colors: WidgetColors, val alpha: Int, val text: Int, val custom: Boolean) {
        val soft: Int get() = (text and 0x00FFFFFF) or ((android.graphics.Color.alpha(text) * 0.9f).toInt() shl 24)
        val accent: Int get() = text
        /** Fondo de la letra: el color del texto muy tenue, para que siempre contraste con él. */
        val lyricsBox: Int get() = (text and 0x00FFFFFF) or (0x26 shl 24)
    }

    /** Lo que se va a dibujar. Los iconos se arman una vez por tamaño de pixel (el mismo bitmap sirve a varios layouts). */
    private class State(
        val c: Context,
        val friend: Friend?,
        val relation: FriendRelation,
        val name: String,
        val live: Boolean,
        val status: String,
        val title: String,
        val artist: String,
        val note: String,
        val days: String,
        val lyrics: List<String>
    ) {
        private val friendBitmaps = HashMap<Int, Bitmap>()
        private val myBitmaps = HashMap<Int, Bitmap>()

        fun friendAvatar(px: Int): Bitmap = friendBitmaps.getOrPut(px) {
            // Sin amigos todavía: en su lugar va mi icono, para que el widget no se vea vacío.
            if (friend == null) FriendAvatars.bitmapOfMine(c, px)
            else FriendAvatars.ringed(FriendAvatars.bitmapOf(c, friend, px), ProfileLook.decode(friend.look).colors)
        }

        fun myAvatar(px: Int): Bitmap = myBitmaps.getOrPut(px) {
            FriendAvatars.ringed(FriendAvatars.bitmapOfMine(c, px), ProfileLook.load(c).colors)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.music.musicflame.friends.REFRESH"
        const val ACTION_NEXT = "com.music.musicflame.friends.NEXT"
        private const val CHANNEL = "friend_now"
        private const val NOTIFICATION_ID = 7301
        private const val STALE_MS = 15 * 60_000L

        /**
         * Tamaños en dp. Android elige, de estos, el más grande que quepa en el widget; por eso van un poco por debajo
         * del tamaño "de papel" de cada celda (1 celda ≈ 40 dp, 2 ≈ 110, 3 ≈ 180, 4 ≈ 250), que cambia según el launcher.
         */
        private val SPECS = listOf(
            // 1 columna (1x2 en adelante): mensaje, icono, nombre, canción y la relación.
            Spec(40f, 100f, R.layout.widget_friend_narrow, 40, 0, false, false, false, false, 0, showRefresh = false),
            // 2x2 (por defecto).
            Spec(100f, 100f, R.layout.widget_friend, 42, 26, true, true, false, false, 0),
            // 2x3: cabe una línea de letra.
            Spec(100f, 170f, R.layout.widget_friend_tall, 44, 28, true, false, false, false, 1),
            // 2x4: letra de 3 líneas y días de amistad.
            Spec(100f, 240f, R.layout.widget_friend_tall, 44, 28, true, true, false, true, 3),
            // 3x2: horizontal, con artista.
            Spec(170f, 100f, R.layout.widget_friend_wide, 52, 28, true, true, true, false, 0),
            // 3x3: letra de 3 líneas.
            Spec(170f, 170f, R.layout.widget_friend_large, 50, 28, true, true, true, false, 3),
            // 3x4: letra de 5 líneas y días.
            Spec(170f, 240f, R.layout.widget_friend_large, 50, 28, true, true, true, true, 5)
        )

        fun friendsSince(context: Context, since: String, relation: FriendRelation = FriendRelation.FRIEND): String {
            val days = com.music.musicflame.data.runLogged { ChronoUnit.DAYS.between(LocalDate.parse(since), LocalDate.now()) }
                .getOrNull()?.coerceAtLeast(0)?.toInt() ?: return ""
            val plural = when (relation) {
                FriendRelation.PARTNER -> R.plurals.friends_days_partner
                FriendRelation.FAMILY -> R.plurals.friends_days_family
                else -> R.plurals.friends_days
            }
            return context.resources.getQuantityString(plural, days, days)
        }

        fun refresh(context: Context) {
            val c = LanguageManager.wrap(context.applicationContext)
            val friend = FriendsRepository.shownFriend(c)
            val relation = friend?.let { FriendsRepository.relation(c, it.uid) } ?: FriendRelation.FRIEND

            val live = friend != null && friend.playing && System.currentTimeMillis() - friend.ts < STALE_MS
            val time = friend?.let { DateUtils.formatDateTime(c, it.ts, DateUtils.FORMAT_SHOW_TIME) }.orEmpty()
            val header: String
            val song: String
            if (friend == null) {
                header = c.getString(R.string.friends_title)
                song = c.getString(R.string.friends_widget_empty)
            } else {
                header = c.getString(if (live) R.string.friends_listening else R.string.friends_last_heard, friend.name, time)
                song = if (friend.title.isBlank()) c.getString(R.string.friends_nothing)
                else listOf(friend.title, friend.artist).filter { it.isNotBlank() }.joinToString(" – ")
            }
            val note = friend?.note.orEmpty()
            val days = friend?.let { friendsSince(c, it.since, relation) }.orEmpty()

            val open = PendingIntent.getActivity(
                c, 0, Intent(c, FriendsActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            val manager = AppWidgetManager.getInstance(c)
            val ids = manager.getAppWidgetIds(ComponentName(c, FriendWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val state = State(
                    c = c,
                    friend = friend,
                    relation = relation,
                    name = friend?.name?.ifBlank { null } ?: c.getString(R.string.friends_title),
                    live = live,
                    status = when {
                        friend == null -> ""
                        live -> c.getString(R.string.friends_status_live)
                        else -> c.getString(R.string.friends_status_last, time)
                    },
                    title = if (friend == null) c.getString(R.string.friends_widget_empty)
                    else friend.title.ifBlank { c.getString(R.string.friends_nothing) },
                    artist = friend?.artist.orEmpty(),
                    note = note,
                    days = days,
                    // Solo lee la caché (la letra se baja en segundo plano al llegar el aviso): aquí no hay red.
                    lyrics = friend?.let { FriendLyrics.lines(c, it, 5) }.orEmpty()
                )
                val refreshIntent = PendingIntent.getBroadcast(
                    c, 1,
                    Intent(c, FriendWidgetProvider::class.java).setAction(ACTION_REFRESH),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val look = look(c)
                val next = if (FriendsRepository.friends(c).count { it.accepted } < 2) null else PendingIntent.getBroadcast(
                    c, 2,
                    Intent(c, FriendWidgetProvider::class.java).setAction(ACTION_NEXT),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val bySize = LinkedHashMap<SizeF, RemoteViews>()
                SPECS.forEach { bySize[SizeF(it.widthDp, it.heightDp)] = build(c, it, state, look, open, refreshIntent, next) }
                manager.updateAppWidget(ids, RemoteViews(bySize))
            }
            notify(c, friend != null && FriendsRepository.lockNotification(c), header, song, note, days, open)
        }

        private fun look(c: Context): Look {
            val repo = SettingsRepository(c)
            val colors = WidgetColors.resolve(c, repo)
            val alpha = (repo.getFriendsWidgetBackgroundOpacity() * 255).toInt().coerceIn(0, 255)
            val custom = repo.getFriendsWidgetTextColorMode() == "Personalizado"
            val text = if (custom) parseCustomTextColor(repo.getFriendsWidgetTextCustomColorHex()).toArgb() else colors.text
            return Look(colors, alpha, text, custom)
        }

        /** Repinta fuera del hilo principal (armar los iconos de los 7 tamaños no debe trabar la pantalla). */
        fun refreshAsync(context: Context) {
            val app = context.applicationContext
            kotlin.concurrent.thread(name = "friend-widget-refresh") { com.music.musicflame.data.runLogged { refresh(app) } }
        }

        private fun px(c: Context, dp: Int, min: Int, max: Int) =
            (dp * c.resources.displayMetrics.density).toInt().coerceIn(min, max)

        private fun visibility(show: Boolean) = if (show) View.VISIBLE else View.GONE

        private fun build(
            c: Context, spec: Spec, s: State, look: Look, open: PendingIntent, refresh: PendingIntent, next: PendingIntent?
        ): RemoteViews =
            RemoteViews(c.packageName, spec.layout).apply {
                // En tamaños bajos la burbuja necesita sitio: se quita la relación y el artista pasa junto al título.
                val tight = spec.heightDp < 170f && s.note.isNotBlank()
                val showArtist = spec.showArtist && !tight
                setImageViewBitmap(R.id.friend_avatar, s.friendAvatar(px(c, spec.avatarDp, 48, 200)))
                val showMine = spec.showMine && s.friend != null
                setViewVisibility(R.id.my_avatar_ring, visibility(showMine))
                if (showMine) setImageViewBitmap(R.id.my_avatar, s.myAvatar(px(c, spec.myAvatarDp, 32, 120)))

                setTextViewText(R.id.friend_name, s.name)

                setViewVisibility(R.id.friend_status, visibility(spec.showStatus && s.status.isNotBlank()))
                setTextViewText(R.id.friend_status, s.status)
                setTextColor(
                    R.id.friend_status,
                    if (s.live && !look.custom) c.getColor(android.R.color.system_accent1_200) else look.soft
                )

                // Si el layout no tiene fila aparte para el artista, va junto al título ("título – artista").
                if (showArtist) {
                    setTextViewText(R.id.friend_song, s.title)
                    setViewVisibility(R.id.friend_artist, visibility(s.artist.isNotBlank() && s.friend != null))
                    setTextViewText(R.id.friend_artist, s.artist)
                } else {
                    setTextViewText(
                        R.id.friend_song,
                        if (s.friend == null) s.title else listOf(s.title, s.artist).filter { it.isNotBlank() }.joinToString(" – ")
                    )
                    setViewVisibility(R.id.friend_artist, View.GONE)
                }
                setInt(R.id.friend_song, "setMaxLines", if (tight) 1 else 2)

                setViewVisibility(R.id.friend_relation, visibility(s.friend != null && !tight))
                setTextViewText(R.id.friend_relation, c.getString(s.relation.label))

                setViewVisibility(R.id.friend_phrase, visibility(s.note.isNotBlank()))
                setTextViewText(R.id.friend_phrase, s.note)
                setColorStateList(R.id.friend_phrase, "setBackgroundTintList", ColorStateList.valueOf(look.lyricsBox))
                setViewVisibility(R.id.friend_days, visibility(spec.showDays && s.days.isNotBlank()))
                setTextViewText(R.id.friend_days, s.days)

                val lyricLines = s.lyrics.take(spec.lyricLines)
                setViewVisibility(R.id.friend_lyrics, visibility(lyricLines.isNotEmpty()))
                if (lyricLines.isNotEmpty()) {
                    setTextViewText(R.id.friend_lyrics, "♪ " + lyricLines.joinToString("\n"))
                    // El tope va en líneas ya dibujadas (no en versos): un verso largo que se parte en dos cuenta doble.
                    setInt(R.id.friend_lyrics, "setMaxLines", spec.lyricLines)
                }

                // Fondo (transparencia) y color de la letra, de Ajustes > Apariencia.
                applyWidgetBackground(R.id.friend_root, look.colors, look.alpha)
                setTextColor(R.id.friend_name, look.text)
                setTextColor(R.id.friend_song, look.text)
                setTextColor(R.id.friend_artist, look.soft)
                setTextColor(R.id.friend_phrase, look.text)
                setTextColor(R.id.friend_days, look.soft)
                setTextColor(R.id.friend_lyrics, look.text)
                setColorStateList(R.id.friend_lyrics, "setBackgroundTintList", ColorStateList.valueOf(look.lyricsBox))
                setTextColor(R.id.friend_refresh, look.accent)
                setTextColor(R.id.friend_next, look.accent)
                setViewVisibility(R.id.friend_next, visibility(next != null))
                setOnClickPendingIntent(R.id.friend_next, next ?: open)

                setViewVisibility(R.id.friend_refresh, visibility(spec.showRefresh))
                setOnClickPendingIntent(R.id.friend_root, open)
                setOnClickPendingIntent(R.id.friend_refresh, refresh)
                // Tocar el icono del amigo también cambia (en 1 columna no cabe el botón).
                setOnClickPendingIntent(R.id.friend_avatar, next ?: open)
            }

        private fun notify(
            c: Context, show: Boolean, header: String, song: String, note: String, days: String, open: PendingIntent
        ) {
            val manager = c.getSystemService(NotificationManager::class.java)
            val allowed = android.os.Build.VERSION.SDK_INT < 33 ||
                c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!show || !allowed) {
                manager.cancel(NOTIFICATION_ID)
                return
            }
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, c.getString(R.string.friends_title), NotificationManager.IMPORTANCE_LOW)
            )
            val extra = listOf(note, days).filter { it.isNotBlank() }.joinToString(" · ")
            manager.notify(
                NOTIFICATION_ID,
                Notification.Builder(c, CHANNEL)
                    .setSmallIcon(com.music.musicflame.ui.icons.styledRes(c, R.drawable.ic_tile_play_pause))
                    .setContentTitle(header)
                    .setContentText(song)
                    .setStyle(Notification.BigTextStyle().bigText(if (extra.isBlank()) song else "$song\n$extra"))
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(open)
                    .build()
            )
        }
    }
}
