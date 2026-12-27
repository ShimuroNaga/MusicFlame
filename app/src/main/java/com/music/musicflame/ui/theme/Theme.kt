package com.music.musicflame.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.data.SettingsStore

@Composable
fun MusicFlameTheme(
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val settingsRepo = remember { SettingsRepository(context) }

    // Estados reactivos que almacenan las preferencias actuales del usuario
    val appThemeState = remember { mutableStateOf(settingsRepo.getAppTheme()) }
    val isAmoledState = remember { mutableStateOf(settingsRepo.isAmoledModeEnabled()) }
    // Colores de la app (modo Material You / Personalizado + color base + ranuras). Ver ui/palette.
    val paletteConfigState = remember { mutableStateOf(settingsRepo.getPaletteConfig()) }
    val appTextColorState = remember { mutableStateOf(settingsRepo.getAppTextColor()) }
    val customTextColorHexState = remember { mutableStateOf(settingsRepo.getCustomTextColorHex()) }
    // Color único del "Now Playing" indicator (catálogo, punto 3). Mismo
    // patrón "Adaptativo"/"Personalizado" que el color del ecualizador.
    val nowPlayingColorModeState = remember { mutableStateOf(settingsRepo.getNowPlayingColorMode()) }
    val nowPlayingCustomColorHexState = remember { mutableStateOf(settingsRepo.getNowPlayingCustomColorHex()) }
    // Tipo de letra global (ver AppFonts.kt, SettingsRepository.getAppFont).
    // Se guarda como AppFont.id (String); se resuelve a AppFont más abajo.
    val appFontIdState = remember { mutableStateOf(settingsRepo.getAppFont()) }
    // Tamaño de letra global en sp (referencia bodyLarge, ver appTypographyFor).
    val appFontSizeState = remember { mutableStateOf(settingsRepo.getAppFontSizeSp()) }
    // Blinda el RENDERIZADO global (texto de la app y "Now Playing"): si el
    // valor guardado es una opción de pago y el usuario no está desbloqueado,
    // se ignora acá abajo y se cae al comportamiento gratis de siempre, en
    // vez de seguir mostrando la personalización sin haber pagado.
    //
    // Reactivo (ver ProStatusHolder): antes esto quedaba fijo con
    // remember{} desde que arrancaba la app, así que iniciar sesión con la
    // cuenta dueña o activar una license key no se reflejaba en el Arcoíris
    // hasta cerrar y reabrir la app por completo.
    //
    // CAMBIO DE ARQUITECTURA (venta por ítem separado, ver PaymentCatalog):
    // ya no hay un solo "isProUnlocked" global — cada ítem se compra (y por
    // lo tanto se desbloquea) por separado. Acá abajo se consulta
    // ProStatusHolder.unlockedIds directo (Set<String>) donde antes se
    // comparaba contra el booleano único.
    val unlockedIds = com.music.musicflame.data.ProStatusHolder.unlockedIds

    // Primer chequeo al entrar en composición (por si esta instancia de
    // MusicFlameTheme se crea antes de que MainActivity haya corrido su
    // propio refresh de arranque).
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.music.musicflame.data.ProStatusHolder.refresh(context)
    }

    // Registrar listeners para detectar cambios en SharedPreferences en tiempo real
    DisposableEffect(context) {
        val settingsStore = SettingsStore.get(context)
        val listener = SettingsStore.OnChangeListener { key ->
            when (key) {
                "app_theme" -> appThemeState.value = settingsRepo.getAppTheme()
                // Nota: Asegúrate de que "amoled_mode" sea exactamente el nombre
                // de la clave que usas en tu SettingsRepository para guardar esta opción.
                "amoled_mode" -> isAmoledState.value = settingsRepo.isAmoledModeEnabled()
                // PaletteConfig es un data class: si el valor leído es igual, no se recompone nada
                "palette_mode", "palette_preset_id", "palette_seed", "palette_slots" ->
                    paletteConfigState.value = settingsRepo.getPaletteConfig()
                "app_text_color" -> appTextColorState.value = settingsRepo.getAppTextColor()
                "custom_text_color_hex" -> customTextColorHexState.value = settingsRepo.getCustomTextColorHex()
                "now_playing_color_mode" -> nowPlayingColorModeState.value = settingsRepo.getNowPlayingColorMode()
                "now_playing_custom_color_hex" -> nowPlayingCustomColorHexState.value = settingsRepo.getNowPlayingCustomColorHex()
                "app_font" -> appFontIdState.value = settingsRepo.getAppFont()
                "app_font_size_sp" -> appFontSizeState.value = settingsRepo.getAppFontSizeSp()
            }
        }
        settingsStore.registerOnChangeListener(listener)

        // NUEVO: mismo patrón pero para el archivo de preferencias de la
        // licencia (pago). Así, si se activa/revoca/quita la license key
        // desde Ajustes, el tema global se entera al instante.
        val licensePrefs = context.getSharedPreferences("license", Context.MODE_PRIVATE)
        val licenseListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "license_status" || key == "license_key") {
                com.music.musicflame.data.ProStatusHolder.refresh(context)
            }
        }
        licensePrefs.registerOnSharedPreferenceChangeListener(licenseListener)

        onDispose {
            settingsStore.unregisterOnChangeListener(listener)
            licensePrefs.unregisterOnSharedPreferenceChangeListener(licenseListener)
        }
    }

    // Determinar si debemos aplicar el modo oscuro según la opción seleccionada
    val isDarkTheme = when (appThemeState.value) {
        "Fondo oscuro" -> true
        "Fondo blanco" -> false
        else -> isSystemInDarkTheme() // "Siguiendo al sistema"
    }

    // Configuración del esquema de colores base (Soporta colores dinámicos Material You desde Android 12).
    //
    // NOTA DE RENDIMIENTO (lag del Arcoíris): esto va envuelto en remember(isDarkTheme,
    // isAmoledState.value) a propósito. Antes se recalculaba en CADA recomposición de
    // MusicFlameTheme sin importar el motivo — y como el Arcoíris de texto/Now Playing
    // (más abajo) lee rainbowPhase.value acá mismo, esta función entera se recomponía
    // ~18 veces por segundo mientras ese modo estuviera activo, reconstruyendo
    // dynamicDarkColorScheme/dynamicLightColorScheme (relee los colores del wallpaper)
    // cada vez, aunque el tema real (claro/oscuro/AMOLED) no hubiera cambiado para nada.
    // Con remember, solo se recalcula si isDarkTheme o el modo AMOLED cambian de verdad.
    // El armado vive en buildAppColorScheme (AppColorScheme.kt), compartido con resolveIsDarkBackground.
    // paletteConfigState.value entra en la clave del remember: solo se reconstruye si cambia la paleta.
    val finalColorScheme = remember(isDarkTheme, isAmoledState.value, paletteConfigState.value) {
        buildAppColorScheme(context, paletteConfigState.value, isDarkTheme, isAmoledState.value)
    }

    // Extras (barra inferior, cards de Playlists): se recalculan solo si cambia el esquema o la paleta
    val paletteExtras = remember(finalColorScheme, isDarkTheme, isAmoledState.value, paletteConfigState.value) {
        buildAppPaletteExtras(context, paletteConfigState.value, isDarkTheme, isAmoledState.value, finalColorScheme)
    }

    // Los widgets de inicio son RemoteViews y no leen este tema: se repintan cuando cambia la paleta, el
    // tema claro/oscuro o el AMOLED (y al abrir la app, por si cambió el fondo de pantalla en Material You)
    androidx.compose.runtime.LaunchedEffect(paletteConfigState.value, isDarkTheme, isAmoledState.value) {
        com.music.musicflame.widget.WidgetRefresh.refreshAll(context)
    }

    val isDarkBackground = finalColorScheme.background.luminance() < 0.5f

    // Fase animada del modo "Arcoíris" (catálogo, punto 6). Se calcula una
    // sola vez acá arriba y se reusa en texto y Now Playing para que ambos
    // (si los dos están en Arcoíris) queden sincronizados entre sí.
    //
    // OJO: antes esto se llamaba SIEMPRE, sin importar si algo estaba
    // realmente en modo Arcoiris. rememberRainbowPhase() arranca una
    // animación infinita (rememberInfiniteTransition) que pide frames sin
    // parar — como MusicFlameTheme envuelve TODA la app, eso corría todo el
    // tiempo en segundo plano (gastando batería/CPU) aunque nadie estuviera
    // usando Arcoiris, y era la causa real de la lentitud reportada en
    // SongScreen y las demás pantallas (nada que ver con la carátula).
    // Ahora solo se arranca la animación si de verdad hace falta: cuando el
    // usuario está desbloqueado Y tiene Arcoiris elegido en el color de
    // texto o en el de "Now Playing". Si no, queda un valor fijo sin costo.
    val rainbowNeeded =
        (unlockedIds.contains("text_color_rainbow") && appTextColorState.value == COLOR_MODE_RAINBOW) ||
        (unlockedIds.contains("now_playing_rainbow") && nowPlayingColorModeState.value == COLOR_MODE_RAINBOW)
    val rainbowPhase = if (rainbowNeeded) rememberRainbowPhase() else remember { mutableStateOf(0f) }

    val appTextColor = when {
        appTextColorState.value == COLOR_MODE_RAINBOW && !unlockedIds.contains("text_color_rainbow") ->
            if (isDarkBackground) Color.White else Color.Black // Arcoíris es de pago: cae al default
        appTextColorState.value == "Personalizado" -> parseCustomTextColor(customTextColorHexState.value)
        appTextColorState.value == COLOR_MODE_RAINBOW -> rainbowColorAt(rainbowPhase.value)
        else -> if (isDarkBackground) Color.White else Color.Black // "Negro", "Blanco" o cualquier default
    }
    val nowPlayingIndicatorColor = when {
        nowPlayingColorModeState.value == "Personalizado" && !unlockedIds.contains("now_playing_custom") ->
            if (isDarkBackground) Color.White else Color.Black // Personalizado es de pago: cae al default
        nowPlayingColorModeState.value == COLOR_MODE_RAINBOW && !unlockedIds.contains("now_playing_rainbow") ->
            if (isDarkBackground) Color.White else Color.Black // Arcoíris es de pago: cae al default
        nowPlayingColorModeState.value == "Personalizado" -> parseCustomTextColor(nowPlayingCustomColorHexState.value)
        nowPlayingColorModeState.value == COLOR_MODE_RAINBOW -> rainbowColorAt(rainbowPhase.value)
        else -> if (isDarkBackground) Color.White else Color.Black // "Adaptativo": mismo default histórico del componente
    }

    // Todas las fuentes son gratis: se usa la guardada tal cual (o Roboto si el id no existe).
    val effectiveFont = AppFont.fromId(appFontIdState.value)
    // La elección se conserva: al volver a un idioma compatible se usa de nuevo
    val fontAvailable = effectiveFont.isAvailableFor(androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language)
    // 16sp es el tamaño original de bodyLarge en M3 (sin cambios = escala 1f).
    val fontScale = appFontSizeState.value / 16f
    // Mismo motivo que finalColorScheme arriba: remember para no reconstruir los 15
    // estilos de Typography de M3 en cada tick del Arcoíris de texto/Now Playing.
    val appTypography = remember(effectiveFont, fontAvailable, fontScale) {
        appTypographyFor(if (fontAvailable) effectiveFont.fontFamily else androidx.compose.ui.text.font.FontFamily.Default, fontScale)
    }

    MaterialTheme(
        colorScheme = finalColorScheme,
        typography = appTypography
    ) {
        CompositionLocalProvider(
            LocalAppTextColor provides appTextColor,
            LocalNowPlayingIndicatorColor provides nowPlayingIndicatorColor,
            LocalAppPalette provides paletteExtras
        ) {
            content()
        }
    }
}

/**
 * Calcula si el fondo REAL que va a usar la app en este momento es oscuro o claro,
 * con la MISMA lógica que usa MusicFlameTheme (arriba) para elegir texto blanco/negro
 * automáticamente: tema elegido, colores dinámicos Material You, y modo AMOLED.
 *
 * Por qué existe: los presets "Negro"/"Blanco" ya NO determinan el color real (ver
 * appTextColor arriba: siempre se auto-corrigen contra la luminancia del fondo). Pero
 * pantallas como el wizard de bienvenida o Ajustes mostraban el string CRUDO guardado
 * ("Negro" por defecto de fábrica) como si fuera el que se está aplicando de verdad,
 * aunque el texto que realmente se ve en pantalla fuera blanco (por la
 * auto-corrección). Con esta función, esas pantallas pueden preguntar "¿qué color se
 * está usando DE VERDAD ahora mismo?" en vez de confiar en el string guardado.
 */
@Composable
fun resolveIsDarkBackground(settingsRepo: SettingsRepository): Boolean {
    val context = LocalContext.current
    val isDarkTheme = when (settingsRepo.getAppTheme()) {
        "Fondo oscuro" -> true
        "Fondo blanco" -> false
        else -> isSystemInDarkTheme()
    }
    // Misma función que usa MusicFlameTheme: ya no se duplica la lógica de armar el esquema
    val finalBackground = buildAppColorScheme(
        context = context,
        config = settingsRepo.getPaletteConfig(),
        isDark = isDarkTheme,
        amoled = settingsRepo.isAmoledModeEnabled()
    ).background
    return finalBackground.luminance() < 0.5f
}