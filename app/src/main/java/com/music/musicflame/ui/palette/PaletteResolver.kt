package com.music.musicflame.ui.palette

import android.content.Context
import android.content.res.Configuration
import com.music.musicflame.data.SettingsRepository

/**
 * Paleta ya resuelta, en enteros ARGB y SIN depender de Compose. La consumen:
 *  - Theme.kt (la convierte a ColorScheme con [toColorScheme]).
 *  - Los widgets de la pantalla de inicio (RemoteViews), para que coincidan con la app.
 */
data class ResolvedPalette(
    val isDark: Boolean,
    val primary: Int, val onPrimary: Int, val primaryContainer: Int, val onPrimaryContainer: Int,
    val secondary: Int, val onSecondary: Int, val secondaryContainer: Int, val onSecondaryContainer: Int,
    val tertiary: Int, val onTertiary: Int, val tertiaryContainer: Int, val onTertiaryContainer: Int,
    val background: Int, val onBackground: Int,
    val surface: Int, val onSurface: Int,
    val surfaceVariant: Int, val onSurfaceVariant: Int,
    val surfaceDim: Int, val surfaceBright: Int,
    val surfaceContainerLowest: Int, val surfaceContainerLow: Int, val surfaceContainer: Int,
    val surfaceContainerHigh: Int, val surfaceContainerHighest: Int,
    val outline: Int, val outlineVariant: Int,
    val inverseSurface: Int, val inverseOnSurface: Int, val inversePrimary: Int,
    val error: Int, val onError: Int, val errorContainer: Int, val onErrorContainer: Int,
    // Extras que no existen en ColorScheme (ranuras propias de MusicFlame)
    val navBar: Int,
    val widgetBackground: Int, val widgetText: Int, val widgetButton: Int, val widgetOnButton: Int
)

object PaletteResolver {

    /**
     * Resuelve la paleta del momento: modo guardado en ajustes, tema claro/oscuro efectivo y AMOLED.
     * Pensado para código fuera de Compose (widgets). No usa ningún estado de Compose.
     */
    fun resolveCurrent(context: Context, settingsRepo: SettingsRepository = SettingsRepository(context)): ResolvedPalette =
        resolve(
            context = context,
            config = settingsRepo.getPaletteConfig(),
            isDark = isDarkThemeNow(context, settingsRepo),
            amoled = settingsRepo.isAmoledModeEnabled()
        )

    /** Mismo criterio que MusicFlameTheme: "Fondo oscuro" / "Fondo blanco" / seguir al sistema. */
    fun isDarkThemeNow(context: Context, settingsRepo: SettingsRepository): Boolean =
        when (settingsRepo.getAppTheme()) {
            "Fondo oscuro" -> true
            "Fondo blanco" -> false
            else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }

    fun resolve(context: Context, config: PaletteConfig, isDark: Boolean, amoled: Boolean): ResolvedPalette =
        if (config.mode == PaletteMode.MATERIAL_YOU) fromSystem(context, isDark, amoled)
        else fromSeed(config, isDark, amoled)

    // ------------------------------------------------------------------------------------------
    //  Material You (colores del sistema leídos de recursos: sirve en widgets, sin Compose)
    // ------------------------------------------------------------------------------------------

    /**
     * En API 31+ el sistema publica el wallpaper como recursos de color (android.R.color.system_accent1_*,
     * system_accent2_*, system_accent3_*, system_neutral1_*, system_neutral2_*) en tonos 0..1000. Se leen
     * con context.getColor, que NO necesita Compose. Es lo mismo que hace dynamicDarkColorScheme /
     * dynamicLightColorScheme por dentro; se replica su mapeo de tonos. Los contenedores de superficie
     * (surfaceContainer*) los afina Compose en cada versión, aquí son una aproximación cercana (solo la usan
     * los widgets: la app sigue usando directamente dynamic*ColorScheme en Material You).
     * minSdk = 31, así que estos recursos siempre existen.
     */
    private fun fromSystem(context: Context, isDark: Boolean, amoled: Boolean): ResolvedPalette {
        fun c(res: Int) = context.getColor(res)
        val a1 = { t: Int -> c(accent1(t)) }
        val a2 = { t: Int -> c(accent2(t)) }
        val a3 = { t: Int -> c(accent3(t)) }
        val n1 = { t: Int -> c(neutral1(t)) }
        val n2 = { t: Int -> c(neutral2(t)) }
        val err = errorColors(isDark)
        var p = if (isDark) {
            ResolvedPalette(
                isDark = true,
                primary = a1(200), onPrimary = a1(800), primaryContainer = a1(700), onPrimaryContainer = a1(100),
                secondary = a2(200), onSecondary = a2(800), secondaryContainer = a2(700), onSecondaryContainer = a2(100),
                tertiary = a3(200), onTertiary = a3(800), tertiaryContainer = a3(700), onTertiaryContainer = a3(100),
                background = n1(900), onBackground = n1(100),
                surface = n1(900), onSurface = n1(100),
                surfaceVariant = n2(700), onSurfaceVariant = n2(200),
                surfaceDim = n1(900), surfaceBright = n1(700),
                surfaceContainerLowest = n1(1000), surfaceContainerLow = n1(900), surfaceContainer = n1(800),
                surfaceContainerHigh = ColorMath.mix(n1(800), n1(700), 0.5f), surfaceContainerHighest = n1(700),
                outline = n2(400), outlineVariant = n2(700),
                inverseSurface = n1(100), inverseOnSurface = n1(800), inversePrimary = a1(600),
                error = err[0], onError = err[1], errorContainer = err[2], onErrorContainer = err[3],
                navBar = 0, widgetBackground = 0, widgetText = 0, widgetButton = 0, widgetOnButton = 0
            )
        } else {
            ResolvedPalette(
                isDark = false,
                primary = a1(600), onPrimary = a1(0), primaryContainer = a1(100), onPrimaryContainer = a1(900),
                secondary = a2(600), onSecondary = a2(0), secondaryContainer = a2(100), onSecondaryContainer = a2(900),
                tertiary = a3(600), onTertiary = a3(0), tertiaryContainer = a3(100), onTertiaryContainer = a3(900),
                background = n1(10), onBackground = n1(900),
                surface = n1(10), onSurface = n1(900),
                surfaceVariant = n2(100), onSurfaceVariant = n2(700),
                surfaceDim = n1(200), surfaceBright = n1(10),
                surfaceContainerLowest = n1(0), surfaceContainerLow = n1(50), surfaceContainer = n1(100),
                surfaceContainerHigh = ColorMath.mix(n1(100), n1(200), 0.5f), surfaceContainerHighest = n1(200),
                outline = n2(500), outlineVariant = n2(200),
                inverseSurface = n1(800), inverseOnSurface = n1(50), inversePrimary = a1(200),
                error = err[0], onError = err[1], errorContainer = err[2], onErrorContainer = err[3],
                navBar = 0, widgetBackground = 0, widgetText = 0, widgetButton = 0, widgetOnButton = 0
            )
        }
        // Mismo AMOLED que Theme.kt aplicaba antes: solo fondo y superficies principales a negro puro
        if (isDark && amoled) p = p.copy(background = BLACK, surface = BLACK, surfaceContainer = BLACK)
        // En Material You no hay ranuras: los extras salen de la propia paleta
        return withExtras(p, emptyMap())
    }

    private fun accent1(t: Int) = when (t) {
        0 -> android.R.color.system_accent1_0; 10 -> android.R.color.system_accent1_10; 50 -> android.R.color.system_accent1_50
        100 -> android.R.color.system_accent1_100; 200 -> android.R.color.system_accent1_200; 300 -> android.R.color.system_accent1_300
        400 -> android.R.color.system_accent1_400; 500 -> android.R.color.system_accent1_500; 600 -> android.R.color.system_accent1_600
        700 -> android.R.color.system_accent1_700; 800 -> android.R.color.system_accent1_800; 900 -> android.R.color.system_accent1_900
        else -> android.R.color.system_accent1_1000
    }
    private fun accent2(t: Int) = when (t) {
        0 -> android.R.color.system_accent2_0; 10 -> android.R.color.system_accent2_10; 50 -> android.R.color.system_accent2_50
        100 -> android.R.color.system_accent2_100; 200 -> android.R.color.system_accent2_200; 300 -> android.R.color.system_accent2_300
        400 -> android.R.color.system_accent2_400; 500 -> android.R.color.system_accent2_500; 600 -> android.R.color.system_accent2_600
        700 -> android.R.color.system_accent2_700; 800 -> android.R.color.system_accent2_800; 900 -> android.R.color.system_accent2_900
        else -> android.R.color.system_accent2_1000
    }
    private fun accent3(t: Int) = when (t) {
        0 -> android.R.color.system_accent3_0; 10 -> android.R.color.system_accent3_10; 50 -> android.R.color.system_accent3_50
        100 -> android.R.color.system_accent3_100; 200 -> android.R.color.system_accent3_200; 300 -> android.R.color.system_accent3_300
        400 -> android.R.color.system_accent3_400; 500 -> android.R.color.system_accent3_500; 600 -> android.R.color.system_accent3_600
        700 -> android.R.color.system_accent3_700; 800 -> android.R.color.system_accent3_800; 900 -> android.R.color.system_accent3_900
        else -> android.R.color.system_accent3_1000
    }
    private fun neutral1(t: Int) = when (t) {
        0 -> android.R.color.system_neutral1_0; 10 -> android.R.color.system_neutral1_10; 50 -> android.R.color.system_neutral1_50
        100 -> android.R.color.system_neutral1_100; 200 -> android.R.color.system_neutral1_200; 300 -> android.R.color.system_neutral1_300
        400 -> android.R.color.system_neutral1_400; 500 -> android.R.color.system_neutral1_500; 600 -> android.R.color.system_neutral1_600
        700 -> android.R.color.system_neutral1_700; 800 -> android.R.color.system_neutral1_800; 900 -> android.R.color.system_neutral1_900
        else -> android.R.color.system_neutral1_1000
    }
    private fun neutral2(t: Int) = when (t) {
        0 -> android.R.color.system_neutral2_0; 10 -> android.R.color.system_neutral2_10; 50 -> android.R.color.system_neutral2_50
        100 -> android.R.color.system_neutral2_100; 200 -> android.R.color.system_neutral2_200; 300 -> android.R.color.system_neutral2_300
        400 -> android.R.color.system_neutral2_400; 500 -> android.R.color.system_neutral2_500; 600 -> android.R.color.system_neutral2_600
        700 -> android.R.color.system_neutral2_700; 800 -> android.R.color.system_neutral2_800; 900 -> android.R.color.system_neutral2_900
        else -> android.R.color.system_neutral2_1000
    }

    // ------------------------------------------------------------------------------------------
    //  Paleta propia: color base + ranuras. PURO (sin Context): se puede probar en JVM.
    // ------------------------------------------------------------------------------------------

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    /** [error, onError, errorContainer, onErrorContainer]: fijos, igual que Material 3 base. */
    private fun errorColors(isDark: Boolean): IntArray =
        if (isDark) intArrayOf(0xFFFFB4AB.toInt(), 0xFF690005.toInt(), 0xFF93000A.toInt(), 0xFFFFDAD6.toInt())
        else intArrayOf(0xFFBA1A1A.toInt(), WHITE, 0xFFFFDAD6.toInt(), 0xFF410002.toInt())

    /** Color de contenido legible sobre [bg]: casi negro o blanco según el contraste. */
    private fun onColor(bg: Int): Int {
        val lch = ColorMath.toLch(bg)
        // Croma bajo y limitado: con un fondo gris el texto oscuro también es gris (sin tinte)
        val dark = ColorMath.fromTone(lch[2], minOf(4.0, lch[1]), 10.0)
        val effective = ColorMath.opaque(bg)
        return if (ColorMath.contrast(effective, WHITE) >= ColorMath.contrast(effective, dark)) WHITE else dark
    }

    /** Tres colores de un acento: principal, su "on", contenedor y "on" del contenedor. */
    private class Accent(val main: Int, val on: Int, val container: Int, val onContainer: Int)

    private fun accent(hue: Double, chroma: Double, slot: Int?, isDark: Boolean): Accent {
        // Con color propio se toma el matiz y el croma de ESE color (el acento sigue al color elegido)
        val (h, c) = if (slot != null) {
            val lch = ColorMath.toLch(slot); lch[2] to lch[1]
        } else hue to chroma
        val main = if (slot != null) ColorMath.opaque(slot) else ColorMath.fromTone(h, c, if (isDark) 80.0 else 40.0)
        val container = ColorMath.fromTone(h, minOf(c, 48.0), if (isDark) 30.0 else 90.0)
        val onContainer = ColorMath.fromTone(h, minOf(c, 40.0), if (isDark) 90.0 else 10.0)
        return Accent(main, onColor(main), container, onContainer)
    }

    fun fromSeed(config: PaletteConfig, isDark: Boolean, amoled: Boolean): ResolvedPalette {
        val slots = config.slots.forMode(isDark)
        val lch = ColorMath.toLch(config.seed)
        val hue = lch[2]
        val achromatic = ColorMath.isAchromatic(config.seed)
        // Croma de cada familia tonal (escala TonalSpot de M3). Seed gris => todo gris (p. ej. "Blanco y negro")
        val a1c = if (achromatic) 0.0 else lch[1].coerceIn(36.0, 90.0)
        val a2c = if (achromatic) 0.0 else a1c * 0.45
        val a3c = if (achromatic) 0.0 else a1c * 0.67
        val tint = if (achromatic) 0.0 else (lch[1] / 20.0).coerceIn(0.0, 1.0)
        val n1c = 4.0 * tint
        val n2c = 8.0 * tint

        fun n1(t: Double) = ColorMath.fromTone(hue, n1c, t)
        fun n2(t: Double) = ColorMath.fromTone(hue, n2c, t)

        val pri = accent(hue, a1c, slots[PaletteSlot.PRIMARY], isDark)
        val sec = accent(hue, a2c, slots[PaletteSlot.SECONDARY], isDark)
        val ter = accent((hue + 60.0) % 360.0, a3c, slots[PaletteSlot.TERTIARY], isDark)
        val inversePrimary = ColorMath.fromTone(hue, a1c, if (isDark) 40.0 else 80.0)

        // ---- fondo ----
        val bgSlot = slots[PaletteSlot.BACKGROUND]?.let { ColorMath.opaque(it) }
        val background = bgSlot ?: n1(if (isDark) 6.0 else 98.0)
        // Texto sobre el fondo: si el fondo es propio, se elige por contraste (no por el tema claro/oscuro)
        val bgIsDark = ColorMath.luminance(background) < 0.4
        val onBgHue = if (bgSlot != null) ColorMath.toLch(bgSlot)[2] else hue
        val onBgChroma = if (bgSlot != null) minOf(ColorMath.toLch(bgSlot)[1], 4.0) else n1c
        val onBackground = ColorMath.fromTone(onBgHue, onBgChroma, if (bgIsDark) 90.0 else 10.0)
        val surface = if (bgSlot != null) bgSlot else n1(if (isDark) 6.0 else 98.0)

        // ---- tarjetas / superficies ----
        val cardSlot = slots[PaletteSlot.SURFACE]
        val container: Int
        val low: Int
        val lowest: Int
        val high: Int
        val highest: Int
        val onSurfaceVariant: Int
        val surfaceVariant: Int
        if (cardSlot != null) {
            val a = ColorMath.alpha(cardSlot)
            val s = ColorMath.opaque(cardSlot)
            container = cardSlot
            low = ColorMath.withAlpha(ColorMath.mix(s, background, 0.5f), a)
            lowest = ColorMath.withAlpha(ColorMath.mix(s, background, 0.8f), a)
            high = ColorMath.withAlpha(ColorMath.mix(s, onBackground, 0.06f), a)
            highest = ColorMath.withAlpha(ColorMath.mix(s, onBackground, 0.12f), a)
            surfaceVariant = highest
            onSurfaceVariant = ColorMath.mix(onBackground, background, 0.25f)
        } else {
            lowest = n1(if (isDark) 4.0 else 100.0)
            low = n1(if (isDark) 10.0 else 96.0)
            container = n1(if (isDark) 12.0 else 94.0)
            high = n1(if (isDark) 17.0 else 92.0)
            highest = n1(if (isDark) 22.0 else 90.0)
            surfaceVariant = n2(if (isDark) 30.0 else 90.0)
            onSurfaceVariant = n2(if (isDark) 80.0 else 30.0)
        }
        // Con fondo propio, los "on" de variante/contorno siguen al texto del fondo
        val outline = if (bgSlot != null) ColorMath.mix(onBackground, background, 0.5f) else n2(if (isDark) 60.0 else 50.0)
        val outlineVariant = if (bgSlot != null) ColorMath.mix(onBackground, background, 0.75f) else n2(if (isDark) 30.0 else 80.0)

        val err = errorColors(isDark)
        var p = ResolvedPalette(
            isDark = isDark,
            primary = pri.main, onPrimary = pri.on, primaryContainer = pri.container, onPrimaryContainer = pri.onContainer,
            secondary = sec.main, onSecondary = sec.on, secondaryContainer = sec.container, onSecondaryContainer = sec.onContainer,
            tertiary = ter.main, onTertiary = ter.on, tertiaryContainer = ter.container, onTertiaryContainer = ter.onContainer,
            background = background, onBackground = onBackground,
            surface = surface, onSurface = onBackground,
            surfaceVariant = surfaceVariant, onSurfaceVariant = onSurfaceVariant,
            surfaceDim = if (bgSlot != null) ColorMath.mix(background, BLACK, 0.06f) else n1(if (isDark) 6.0 else 87.0),
            surfaceBright = if (bgSlot != null) ColorMath.mix(background, onBackground, 0.08f) else n1(if (isDark) 24.0 else 98.0),
            surfaceContainerLowest = lowest, surfaceContainerLow = low, surfaceContainer = container,
            surfaceContainerHigh = high, surfaceContainerHighest = highest,
            outline = outline, outlineVariant = outlineVariant,
            inverseSurface = n1(if (isDark) 90.0 else 20.0), inverseOnSurface = n1(if (isDark) 20.0 else 95.0),
            inversePrimary = inversePrimary,
            error = err[0], onError = err[1], errorContainer = err[2], onErrorContainer = err[3],
            navBar = 0, widgetBackground = 0, widgetText = 0, widgetButton = 0, widgetOnButton = 0
        )
        // AMOLED gana sobre fondo/tarjetas propios, igual que antes (solo en tema oscuro)
        if (isDark && amoled) p = p.copy(background = BLACK, surface = BLACK, surfaceContainer = BLACK)
        return withExtras(p, slots)
    }

    /** Rellena navBar y los colores de widget: ranura propia o, si no hay, derivados de la paleta. */
    private fun withExtras(p: ResolvedPalette, slots: Map<PaletteSlot, Int>): ResolvedPalette {
        // Sin ranura propia la barra es opaca: cada estilo de barra le aplica su propia opacidad (no hereda la de las tarjetas)
        val nav = slots[PaletteSlot.NAV_BAR] ?: ColorMath.opaque(p.surfaceContainer)
        val wBg = slots[PaletteSlot.WIDGET_BG] ?: p.surfaceContainer
        val wText = slots[PaletteSlot.WIDGET_TEXT] ?: onColor(wBg)
        val wBtn = slots[PaletteSlot.WIDGET_BUTTON] ?: p.primary
        return p.copy(
            navBar = nav,
            widgetBackground = wBg,
            widgetText = wText,
            widgetButton = wBtn,
            widgetOnButton = onColor(wBtn)
        )
    }
}
