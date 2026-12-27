package com.music.musicflame.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.music.musicflame.R

/**
 * Catálogo de tipos de letra para toda la app (título de canción, letras,
 * menús, todo). Cada fuente viene empaquetada como recurso en res/font/
 * (ver res/font/, archivos .ttf de Google Fonts).
 *
 * Todas son gratis: ya no se venden en Ko-fi ni están en PaymentCatalog.
 */
enum class AppFont(
    val id: String,
    val displayName: String,
    val fontFamily: FontFamily
) {
    ROBOTO(
        id = "roboto",
        displayName = "Roboto",
        fontFamily = FontFamily(
            Font(R.font.roboto_regular, FontWeight.Normal),
            Font(R.font.roboto_medium, FontWeight.Medium)
        )
    ),
    GOOGLE_SANS(
        id = "google_sans",
        displayName = "Google Sans",
        fontFamily = FontFamily(
            Font(R.font.googlesans_regular, FontWeight.Normal)
        )
    );

    /**
     * Ninguna de las fuentes incluidas trae glifos para chino, devanagari (hindi) ni árabe.
     * [language] es el código de idioma ("zh", "hi", "ar"...).
     */
    fun isAvailableFor(language: String): Boolean = language !in setOf("zh", "hi", "ar")

    companion object {
        val DEFAULT: AppFont = ROBOTO

        fun fromId(id: String): AppFont = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}