package com.music.musicflame.api

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Consulta rápida: ¿el sistema reporta una red con salida a internet? (no garantiza que YouTube responda). */
object NetworkStatus {
    fun isOnline(ctx: Context): Boolean {
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);
            true // si no se puede saber, no culpamos a la red
        }
    }
}
