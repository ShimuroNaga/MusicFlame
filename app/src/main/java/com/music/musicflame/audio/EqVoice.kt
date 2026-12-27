package com.music.musicflame.audio

import android.content.Context
import android.content.Intent
import android.util.Log
import com.music.musicflame.data.LicenseRepository
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.data.SettingsStore
import java.text.Normalizer

/**
 * Ecualizador de 5 bandas controlado por voz. SOLO acepta una lista cerrada: los presets del EQ (los de la app
 * y los que guardó el usuario) y subir/bajar una de las 5 bandas. Guarda y avisa al servicio igual que el botón
 * "Aplicar" de Ajustes > Studio Pro EQ. Los presets base se repiten aquí porque en Ajustes viven dentro de la UI.
 *
 * Hay DOS ecualizadores y solo uno suena a la vez (ver MusicPlaybackService.isProExclusiveModeActive):
 *  - Studio Pro EQ (nativo de Android, 5 bandas): el de siempre.
 *  - EQ PRO (biquad de 10 bandas): si está desbloqueado Y en "modo exclusivo" (por defecto), el servicio APAGA el nativo.
 * Jarvis aplica el preset al que está sonando; si no, el cambio se guardaría sin oírse (la causa de "ecualizador pop" mudo).
 * Logs de diagnóstico con el tag "JarvisEQ".
 */
object EqVoice {
    private const val TAG = "JarvisEQ"

    /** Estado del EQ PRO de 10 bandas (mismas claves que ProEqualizerDialog). */
    class ProState(val bands: List<Float>, val preamp: Float, val bypass: Boolean)

    class Snapshot(
        val preset: String, val bands: List<Float>, val bass: Float, val virt: Float, val loud: Float, val reverb: Int,
        val pro: ProState? = null
    )

    /** [pro] = true si el cambio se aplicó al EQ PRO de 10 bandas; false = al Studio Pro EQ de 5 bandas. */
    class Result(val name: String, val pro: Boolean)

    // Presets que el diálogo del EQ PRO define a mano (no están en EqPresets.PRO).
    private val PRO_EXTRA: Map<String, List<Float>> = mapOf(
        "Flat" to List(10) { 0f },
        "Super Bass" to List(10) { i -> if (i in 0..2) 9f else 0f },
        "Vocal Clarity" to List(10) { i -> if (i in 5..6) 6f else 0f },
        "Treble Boost" to List(10) { i -> if (i in 8..9) 8f else 0f }
    )

    // Presets de 5 bandas que en el EQ PRO se llaman distinto.
    private val PRO_ALIAS = mapOf(
        "Classical" to "Classic", "Refuerzo de graves" to "Super Bass",
        "Refuerzo de agudos" to "Treble Boost", "Vocales" to "Vocal Clarity"
    )

    // Cómo lo dice la gente -> nombre real del preset.
    private val SYNONYMS = mapOf(
        "plano" to "Flat", "neutro" to "Flat", "normal" to "Flat", "sin ecualizar" to "Flat", "off" to "Flat",
        "clasica" to "Classical", "clasico" to "Classical", "classic" to "Classical",
        "hiphop" to "Hip hop", "rap" to "Hip hop", "electronica" to "Electronico", "electronic" to "Electronico", "edm" to "Electronico",
        "graves" to "Refuerzo de graves", "bajos" to "Refuerzo de graves", "mas graves" to "Refuerzo de graves", "bass boost" to "Refuerzo de graves",
        "agudos" to "Refuerzo de agudos", "mas agudos" to "Refuerzo de agudos", "treble boost" to "Refuerzo de agudos",
        "voces" to "Vocales", "voz" to "Vocales", "vocal" to "Vocales", "vocals" to "Vocales"
    )
    private val RE_LEADWORDS = Regex("^(?:(?:el|la|un|una|de|en|a|to|the|estilo|preset|modo|mode|style|perfil|tipo)\\s+)+")

    private val BASE: Map<String, List<Float>> = mapOf(
        "Flat" to listOf(0f, 0f, 0f, 0f, 0f),
        "Rock" to listOf(0.5f, 0.3f, -0.1f, 0.3f, 0.5f),
        "Pop" to listOf(-0.1f, 0.2f, 0.4f, 0.2f, -0.1f),
        "Hip hop" to listOf(0.7f, 0.4f, 0f, 0.2f, 0.4f),
        "Jazz" to listOf(0.3f, 0.2f, -0.1f, 0.2f, 0.4f),
        "Classical" to listOf(0.4f, 0.3f, -0.1f, 0.3f, 0.4f),
        "Electronico" to listOf(0.6f, 0.4f, -0.1f, 0.4f, 0.6f),
        "Refuerzo de graves" to listOf(0.9f, 0.5f, 0f, 0f, 0f),
        "Refuerzo de agudos" to listOf(0f, 0f, 0f, 0.5f, 0.9f),
        "Vocales" to listOf(-0.2f, 0f, 0.6f, 0.4f, -0.1f)
    ) + EqPresets.FREE_BANDS

    /** Nombres de bandas que puede usar la IA, de graves a agudos. */
    val BAND_IDS = listOf("bass", "low_mid", "mid", "high_mid", "treble")
    const val STEP = 0.2f

    private val RE_MARKS = Regex("\\p{M}+")
    private fun fold(s: String) = RE_MARKS.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), "").filter { it.isLetterOrDigit() || it == ' ' }.trim()

    private fun customNames(ctx: Context): List<String> =
        (SettingsStore.get(ctx).getString("custom_preset_names", "") ?: "").split(",").filter { it.isNotBlank() }

    /** Presets que Jarvis ofrece (los de la app y los que guardó el usuario), para elegirlos en vez de escribir el nombre. */
    fun presetNames(ctx: Context): List<String> = (BASE.keys.toList() + customNames(ctx)).distinct()

    /** Empareja lo que dijo el usuario con un preset real (exacto y luego contenido). null = no existe. */
    fun findPreset(ctx: Context, query: String?): String? {
        val raw = fold(query ?: return null)
        com.music.musicflame.data.JarvisIntl.presetId(query)?.let { return it }   // nombres en zh, hi, ar
        val q = RE_LEADWORDS.replace(raw, "").trim().ifEmpty { raw }
        if (q.isEmpty()) return null
        val all = BASE.keys.toList() + customNames(ctx)
        all.firstOrNull { fold(it) == q }?.let { Log.d(TAG, "findPreset \"$query\" -> \"$it\" (exacto)"); return it }
        SYNONYMS[q]?.takeIf { it in all }?.let { Log.d(TAG, "findPreset \"$query\" -> \"$it\" (sinónimo)"); return it }
        val hit = all.filter { fold(it).let { n -> n.contains(q) || q.contains(n) } }.maxByOrNull { fold(it).length }
        Log.d(TAG, "findPreset \"$query\" -> ${hit?.let { "\"$it\" (contenido)" } ?: "NO EXISTE"}")
        return hit
    }

    /** true si el que SUENA es el EQ PRO de 10 bandas (el servicio apaga el nativo en ese caso). */
    fun proActive(ctx: Context): Boolean = try {
        LicenseRepository(ctx).isItemUnlocked("pro_eq_10band") && SettingsStore.get(ctx).getBoolean("pro_eq_exclusive", true)
    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); Log.w(TAG, "No pude leer la licencia del EQ PRO", e); false }

    private fun readPro(ctx: Context): ProState {
        val p = SettingsStore.get(ctx)
        return ProState(List(10) { p.getFloat("pro_eq_band_$it", 0f) }, p.getFloat("pro_eq_preamp", 0f), p.getBoolean("pro_eq_bypass", false))
    }

    /** 5 bandas (-1..1, a 60/230/910/3600/14000 Hz) -> 10 bandas en dB, interpolando por frecuencia (en log). */
    private fun to10Bands(b5: List<Float>): List<Float> {
        val f5 = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
        return ProBiquadEqualizerAudioProcessor.BAND_CENTER_FREQUENCIES_HZ.map { hz ->
            val v = when {
                hz <= f5[0] -> b5[0]
                hz >= f5[4] -> b5[4]
                else -> {
                    val i = (0 until 4).first { hz <= f5[it + 1] }
                    val t = (kotlin.math.ln(hz) - kotlin.math.ln(f5[i])) / (kotlin.math.ln(f5[i + 1]) - kotlin.math.ln(f5[i]))
                    b5[i] + (b5[i + 1] - b5[i]) * t
                }
            }
            (v * 12f).coerceIn(ProBiquadEqualizerAudioProcessor.MIN_BAND_GAIN_DB, ProBiquadEqualizerAudioProcessor.MAX_BAND_GAIN_DB)
        }
    }

    private fun proGainsFor(ctx: Context, name: String): List<Float> {
        val key = PRO_ALIAS[name] ?: name
        PRO_EXTRA[key]?.let { return it }
        EqPresets.PRO.firstOrNull { it.first == key }?.let { return it.second.toList() }
        val p = SettingsStore.get(ctx)
        val free = BASE[name] ?: (p.getString("preset_${name}_bands", "") ?: "").split(",").mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 5 }
        return free?.let { to10Bands(it) } ?: List(10) { 0f }
    }

    fun snapshot(ctx: Context): Snapshot {
        val p = SettingsStore.get(ctx)
        return Snapshot(
            SettingsRepository(ctx).getEqPresetSelected(), List(5) { p.getFloat("eq_band_$it", 0f) },
            p.getFloat("bass_boost", 0f), p.getFloat("virtualizer", 0f), p.getFloat("loudness_enhancer", 0f), p.getInt("reverb_preset", 0),
            readPro(ctx)
        )
    }

    /** Guarda todo y avisa al servicio de reproducción (mismo broadcast que el botón "Aplicar"). */
    fun apply(ctx: Context, s: Snapshot) {
        val repo = SettingsRepository(ctx)
        repo.saveEqPresetSelected(s.preset)
        for (i in 0 until 5) repo.saveEqBand(i, s.bands[i])
        repo.saveBassBoost(s.bass); repo.saveVirtualizer(s.virt)
        val ed = SettingsStore.get(ctx).edit().putFloat("loudness_enhancer", s.loud).putInt("reverb_preset", s.reverb)
        s.pro?.let { pr ->
            for (i in 0 until 10) ed.putFloat("pro_eq_band_$i", pr.bands[i])
            ed.putFloat("pro_eq_preamp", pr.preamp).putBoolean("pro_eq_bypass", pr.bypass)
        }
        ed.apply()
        Log.d(TAG, "apply: preset=${s.preset} nativo=${s.bands} pro=${s.pro?.bands} bypassPro=${s.pro?.bypass} -> broadcast UPDATE_EQ")
        ctx.sendBroadcast(Intent("com.music.musicflame.UPDATE_EQ").apply {
            setPackage(ctx.packageName)
            putExtra("bass_boost", s.bass); putExtra("virtualizer", s.virt)
            putExtra("loudness", s.loud); putExtra("reverb", s.reverb)
            for (i in 0 until 5) putExtra("eq_band_$i", s.bands[i])
        })
    }

    /**
     * Aplica un preset al ecualizador que está sonando (EQ PRO de 10 bandas si es el activo; si no, el de 5 bandas).
     * Devuelve null si el preset no existe.
     */
    fun applyPreset(ctx: Context, query: String?): Result? {
        val name = findPreset(ctx, query)
        if (name == null) { Log.w(TAG, "applyPreset: \"$query\" no coincide con ningún preset"); return null }
        val cur = snapshot(ctx)
        if (proActive(ctx)) {
            val pro = ProState(proGainsFor(ctx, name), cur.pro?.preamp ?: 0f, bypass = false)   // bypass=false: que se oiga
            Log.d(TAG, "applyPreset: \"$name\" -> EQ PRO 10 bandas (licencia + modo exclusivo; el nativo está apagado). Bypass A/B previo=${cur.pro?.bypass}")
            apply(ctx, Snapshot(name, cur.bands, cur.bass, cur.virt, cur.loud, cur.reverb, pro))
            return Result(name, pro = true)
        }
        val base = BASE[name]
        val next = if (base != null) {
            val flat = name == "Flat"
            Snapshot(
                name, base,
                bass = when { flat -> 0f; name == "Refuerzo de graves" -> 100f; else -> EqPresets.FREE_BASS[name] ?: cur.bass },
                virt = if (flat) 0f else cur.virt, loud = if (flat) 0f else cur.loud, reverb = if (flat) 0 else cur.reverb
            )
        } else {
            val p = SettingsStore.get(ctx)
            val saved = (p.getString("preset_${name}_bands", "") ?: "").split(",").mapNotNull { it.toFloatOrNull() }
            Snapshot(
                name, if (saved.size == 5) saved else cur.bands,
                p.getFloat("preset_${name}_bass", 0f), p.getFloat("preset_${name}_virt", 0f),
                p.getFloat("preset_${name}_loud", 0f), p.getInt("preset_${name}_reverb", 0)
            )
        }
        Log.d(TAG, "applyPreset: \"$name\" -> Studio Pro EQ 5 bandas")
        apply(ctx, next)
        return Result(name, pro = false)
    }

    /** Sube o baja una banda un paso. Devuelve su índice (0..4), o null si el nombre no es de la lista. */
    fun nudgeBand(ctx: Context, bandId: String?, up: Boolean): Int? {
        val idx = BAND_IDS.indexOf(bandId?.trim()?.lowercase())
        if (idx < 0) { Log.w(TAG, "nudgeBand: banda \"$bandId\" no es de la lista"); return null }
        val cur = snapshot(ctx)
        if (proActive(ctx)) {
            // Cada banda de 5 corresponde a 2 de las 10 del EQ PRO (graves = 0 y 1, ... agudos = 8 y 9).
            val g = (cur.pro?.bands ?: List(10) { 0f }).toMutableList()
            val step = if (up) 2f else -2f
            for (i in idx * 2..idx * 2 + 1) g[i] = (g[i] + step).coerceIn(ProBiquadEqualizerAudioProcessor.MIN_BAND_GAIN_DB, ProBiquadEqualizerAudioProcessor.MAX_BAND_GAIN_DB)
            Log.d(TAG, "nudgeBand: $bandId ${if (up) "+" else "-"} -> EQ PRO 10 bandas")
            apply(ctx, Snapshot("Customizar", cur.bands, cur.bass, cur.virt, cur.loud, cur.reverb, ProState(g, cur.pro?.preamp ?: 0f, bypass = false)))
            return idx
        }
        val bands = cur.bands.toMutableList()
        bands[idx] = (bands[idx] + if (up) STEP else -STEP).coerceIn(-1f, 1f)
        Log.d(TAG, "nudgeBand: $bandId ${if (up) "+" else "-"} -> Studio Pro EQ 5 bandas")
        apply(ctx, Snapshot("Customizar", bands, cur.bass, cur.virt, cur.loud, cur.reverb))
        return idx
    }
}