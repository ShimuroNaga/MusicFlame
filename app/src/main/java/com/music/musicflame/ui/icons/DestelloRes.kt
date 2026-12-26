package com.music.musicflame.ui.icons

import android.content.Context
import androidx.annotation.DrawableRes
import com.music.musicflame.R

/** Devuelve el drawable del estilo elegido (para widgets, accesos rápidos y notificaciones). */
@DrawableRes
fun styledRes(context: Context, @DrawableRes classic: Int): Int {
    if (!IconStyle.isDestello(context)) return classic
    return when (classic) {
        R.drawable.ic_autoplay -> R.drawable.ic_autoplay_destello
        R.drawable.ic_autorenew -> R.drawable.ic_autorenew_destello
        R.drawable.ic_autorenew_shuffle -> R.drawable.ic_autorenew_shuffle_destello
        R.drawable.ic_favorite_on -> R.drawable.ic_favorite_on_destello
        R.drawable.ic_favorite_off -> R.drawable.ic_favorite_off_destello
        R.drawable.ic_shuffle -> R.drawable.ic_shuffle_destello
        R.drawable.ic_straight_arrow -> R.drawable.ic_straight_arrow_destello
        R.drawable.ic_tile_play_pause -> R.drawable.ic_tile_play_pause_destello
        R.drawable.ic_tile_shuffle -> R.drawable.ic_tile_shuffle_destello
        R.drawable.ic_tile_voice -> R.drawable.ic_tile_voice_destello
        R.drawable.ic_together_notif -> R.drawable.ic_together_notif_destello
        R.drawable.ic_widget_play -> R.drawable.ic_widget_play_destello
        R.drawable.ic_widget_pause -> R.drawable.ic_widget_pause_destello
        R.drawable.ic_widget_skip_next -> R.drawable.ic_widget_skip_next_destello
        R.drawable.ic_widget_skip_previous -> R.drawable.ic_widget_skip_previous_destello
        R.drawable.ic_widget_music_placeholder -> R.drawable.ic_widget_music_placeholder_destello
        else -> classic
    }
}
