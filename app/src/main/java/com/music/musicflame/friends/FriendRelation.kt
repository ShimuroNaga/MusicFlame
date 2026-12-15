package com.music.musicflame.friends

import androidx.annotation.StringRes
import com.music.musicflame.R

/** Cómo llamas a esa persona. Se guarda solo en tu teléfono (cada quien le pone la etiqueta que quiera). */
enum class FriendRelation(val key: String, val emoji: String, @StringRes val label: Int) {
    FAMILY("family", "👪", R.string.friends_rel_family),
    PARTNER("partner", "❤️", R.string.friends_rel_partner),
    FRIEND("friend", "🤝", R.string.friends_rel_friend),
    BEST_FRIEND("best", "💛", R.string.friends_rel_best);

    companion object {
        fun of(key: String?): FriendRelation = values().firstOrNull { it.key == key } ?: FRIEND
    }
}
