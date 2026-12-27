package com.music.musicflame.ui.palette

import androidx.annotation.StringRes
import com.music.musicflame.R

/**
 * Estilo predefinido: un color base y, opcionalmente, ranuras ya rellenadas. Al elegirlo se COPIA a la
 * configuración (modo Personalizado + seed + slots), así el usuario puede ajustar solo lo que quiera.
 */
data class PalettePreset(
    val id: String,
    @StringRes val nameRes: Int,
    val seed: Int,
    val slots: PaletteSlots = PaletteSlots()
) {
    fun toConfig(): PaletteConfig = PaletteConfig(PaletteMode.CUSTOM, id, seed, slots)
}

object PalettePresets {

    private fun c(rgb: Long): Int = (0xFF000000L or rgb).toInt()

    private fun slots(
        light: Map<PaletteSlot, Int> = emptyMap(),
        dark: Map<PaletteSlot, Int> = emptyMap()
    ) = PaletteSlots(light, dark)

    val all: List<PalettePreset> = listOf(
        // Rojo punto + neutros grises puros, fondo negro/blanco roto (estilo Nothing OS)
        PalettePreset(
            id = "nothing_os", nameRes = R.string.paleta_preset_nothing_os, seed = c(0xD71921),
            slots = slots(
                light = mapOf(
                    PaletteSlot.PRIMARY to c(0xD71921), PaletteSlot.BACKGROUND to c(0xF2F2F2), PaletteSlot.SURFACE to c(0xFFFFFF)
                ),
                dark = mapOf(
                    PaletteSlot.PRIMARY to c(0xFF3B3B), PaletteSlot.BACKGROUND to c(0x000000), PaletteSlot.SURFACE to c(0x161616)
                )
            )
        ),
        // Monocromo: acento blanco/negro, sin ningún tinte
        PalettePreset(
            id = "black_white", nameRes = R.string.paleta_preset_blanco_negro, seed = c(0x808080),
            slots = slots(
                light = mapOf(
                    PaletteSlot.PRIMARY to c(0x000000), PaletteSlot.BACKGROUND to c(0xFFFFFF), PaletteSlot.SURFACE to c(0xF0F0F0)
                ),
                dark = mapOf(
                    PaletteSlot.PRIMARY to c(0xFFFFFF), PaletteSlot.BACKGROUND to c(0x000000), PaletteSlot.SURFACE to c(0x141414)
                )
            )
        ),
        PalettePreset("oceano", R.string.paleta_preset_oceano, c(0x1E88E5)),
        PalettePreset("bosque", R.string.paleta_preset_bosque, c(0x2E7D32)),
        PalettePreset("atardecer", R.string.paleta_preset_atardecer, c(0xF4511E)),
        PalettePreset("lavanda", R.string.paleta_preset_lavanda, c(0x7E57C2)),
        PalettePreset("sakura", R.string.paleta_preset_sakura, c(0xEC407A)),
        PalettePreset("cafe", R.string.paleta_preset_cafe, c(0x8D6E63))
    )

    const val CUSTOM_ID = "custom"

    /** Estilo "Custom": la última paleta hecha a mano por el usuario. */
    fun custom(saved: PaletteConfig): PalettePreset =
        PalettePreset(CUSTOM_ID, R.string.paleta_preset_custom, saved.seed, saved.slots)

    fun byId(id: String): PalettePreset? = all.firstOrNull { it.id == id }
}
