package com.music.musicflame.widget

import android.content.Context

/**
 * Repinta TODOS los widgets de MusicFlame (clásico, Vinilo y Amigos). Se llama cuando cambia la paleta, el tema
 * claro/oscuro o el modo AMOLED, para que los widgets coincidan con la app. Si no hay widgets añadidos
 * al inicio, ambas llamadas salen de inmediato.
 */
object WidgetRefresh {
    fun refreshAll(context: Context) {
        MusicFlameWidgetProvider.refreshAllWidgets(context)
        MusicFlameVinylWidgetProvider.refreshAllWidgets(context)
        com.music.musicflame.friends.FriendWidgetProvider.refreshAsync(context)
    }
}
