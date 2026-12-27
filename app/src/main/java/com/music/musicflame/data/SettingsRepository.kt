package com.music.musicflame.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Configuración ya resuelta del fondo propio del reproductor expandido
 * (Ajustes > Apariencia > "Fondo del reproductor"). Solo existe cuando el modo es
 * "custom" Y el archivo interno sigue existiendo; en cualquier otro caso
 * [SettingsRepository.loadFullPlayerBg] devuelve null (= "Sin fondo").
 */
data class FullPlayerBgConfig(
    val uri: String,
    val isGif: Boolean,
    val brightness: Float
)

class SettingsRepository(context: Context) {
    private val prefs = SettingsStore.get(context)
    private val appContext: Context = context.applicationContext

    fun getSystemPrompt(): String = prefs.getString("system_prompt", "") ?: ""
    fun saveSystemPrompt(prompt: String) = prefs.edit().putString("system_prompt", prompt).apply()

    // --- MANEJO DE CANCIONES ---

    fun getDurationFilterMin(): Int = prefs.getInt("duration_filter_min", 0)
    fun saveDurationFilterMin(seconds: Int) = prefs.edit().putInt("duration_filter_min", seconds).apply()

    fun getDurationFilterMax(): Int = prefs.getInt("duration_filter_max", Int.MAX_VALUE)
    fun saveDurationFilterMax(seconds: Int) = prefs.edit().putInt("duration_filter_max", seconds).apply()

    fun getDurationFilterMode(): String = prefs.getString("duration_filter_mode", "only") ?: "only"
    fun saveDurationFilterMode(mode: String) = prefs.edit().putString("duration_filter_mode", mode).apply()

    // --- GUARDAR ETIQUETAS Y CARÁTULA REALES EN EL ARCHIVO (RealTagWriter) ---
    // Si está activado, al editar título/artista/álbum/carátula desde "Editar
    // etiquetas y carátula" también se escribe de verdad en los tags ID3 del
    // archivo .mp3 en disco (no solo en SongCustomizationRepository). Requiere
    // el acceso de escritura que concede el usuario con MediaStore.createWriteRequest al guardar.
    // Apagado por defecto: modifica archivos reales del usuario, es opt-in.
    fun isRealTagWritingEnabled(): Boolean = prefs.getBoolean("real_tag_writing_enabled", false)
    fun saveRealTagWritingEnabled(enabled: Boolean) = prefs.edit().putBoolean("real_tag_writing_enabled", enabled).apply()

    // --- FORMATOS DE AUDIO A ESCUCHAR (Ajustes > Canciones) ---
    // Conjunto de extensiones (canónicas, ver AudioFormatCatalog) que el
    // usuario decidió OCULTAR de su biblioteca. Un formato ausente de este
    // set se considera visible/activado. loadSongsFromDevice() lo aplica en
    // el punto de carga, así que las pantallas que leen de SongLibraryHolder
    // (SongScreen, AlbumScreen, búsquedas, etc.) nunca ven canciones de un
    // formato oculto. La primera vez que se lee (sin nada guardado todavía)
    // se usa AudioFormatCatalog.DEFAULT_HIDDEN_EXTENSIONS, que hoy solo
    // oculta por defecto los formatos marcados como "no usables" (.aac
    // crudo) — el resto de formatos detectados empieza visible.
    fun getHiddenAudioFormats(): Set<String> {
        val json = prefs.getString("hidden_audio_formats", null) ?: return com.music.musicflame.data.AudioFormatCatalog.DEFAULT_HIDDEN_EXTENSIONS
        return try {
            val array = org.json.JSONArray(json)
            val result = mutableSetOf<String>()
            for (i in 0 until array.length()) {
                result.add(array.getString(i))
            }
            result
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            com.music.musicflame.data.AudioFormatCatalog.DEFAULT_HIDDEN_EXTENSIONS
        }
    }

    fun saveHiddenAudioFormats(hidden: Set<String>) {
        val array = org.json.JSONArray()
        hidden.forEach { array.put(it) }
        prefs.edit().putString("hidden_audio_formats", array.toString()).apply()
    }

    // --- DESPLEGABLE "PLAYLISTS PREDETERMINADAS" (PlaylistsScreen) ---
    // Recuerda si el usuario dejó expandido o colapsado el grupo de
    // Favoritos/Lo Más Sonado/Por Descubrir, ya que PlaylistsScreen se
    // recompone desde cero cada vez que se vuelve de ver una playlist.
    fun isDefaultPlaylistsExpanded(): Boolean = prefs.getBoolean("default_playlists_expanded", true)
    fun saveDefaultPlaylistsExpanded(expanded: Boolean) = prefs.edit().putBoolean("default_playlists_expanded", expanded).apply()

    // --- APARIENCIA ---
    fun getAppTheme(): String = prefs.getString("app_theme", "Siguiendo al sistema") ?: "Siguiendo al sistema"
    fun saveAppTheme(theme: String) = prefs.edit().putString("app_theme", theme).apply()

    fun saveAmoledMode(enabled: Boolean) {
        prefs.edit().putBoolean("amoled_mode", enabled).apply()
    }

    fun isAmoledModeEnabled(): Boolean {
        return prefs.getBoolean("amoled_mode", false)
    }

    fun getUseRoundCorners(): Boolean = prefs.getBoolean("use_round_corners", true)
    fun saveUseRoundCorners(enabled: Boolean) = prefs.edit().putBoolean("use_round_corners", enabled).apply()

    // Estilo de la barra inferior (CLASSIC / GLASS_NOTCH / GLASS_BUBBLE). Por defecto: vidrio con muesca.
    fun getNavBarStyle(): com.music.musicflame.ui.components.NavBarStyle =
        com.music.musicflame.ui.components.NavBarStyle.fromName(prefs.getString("nav_bar_style", null))
    fun saveNavBarStyle(style: com.music.musicflame.ui.components.NavBarStyle) =
        prefs.edit().putString("nav_bar_style", style.name).apply()

    // Estilo del mini reproductor (CLASSIC / CAPSULE / COVER_LINE / COVER_BACKGROUND / COMPACT / VINYL). Por defecto: clásico.
    fun getMiniPlayerStyle(): com.music.musicflame.ui.screens.MiniPlayerStyle =
        com.music.musicflame.ui.screens.MiniPlayerStyle.fromName(prefs.getString("mini_player_style", null))
    fun saveMiniPlayerStyle(style: com.music.musicflame.ui.screens.MiniPlayerStyle) =
        prefs.edit().putString("mini_player_style", style.name).apply()

    // Estilo del reproductor expandido (CLASSIC / PULSO / ACORDE / FULL_COVER / RETRO / VINYL). Por defecto: clásico.
    fun getPlayerStyle(): com.music.musicflame.ui.screens.PlayerStyle =
        com.music.musicflame.ui.screens.PlayerStyle.fromName(prefs.getString("player_style", null))
    fun savePlayerStyle(style: com.music.musicflame.ui.screens.PlayerStyle) =
        prefs.edit().putString("player_style", style.name).apply()

    // Modo de fondo del reproductor expandido (CLASSIC / BLUR). Por defecto: clásico.
    fun getPlayerBackgroundMode(): com.music.musicflame.ui.components.PlayerBackgroundMode =
        com.music.musicflame.ui.components.PlayerBackgroundMode.fromName(prefs.getString("player_background_mode", null))
    fun savePlayerBackgroundMode(mode: com.music.musicflame.ui.components.PlayerBackgroundMode) =
        prefs.edit().putString("player_background_mode", mode.name).apply()

    // --- COLORES DE LA APP (Ajustes > Apariencia > Colores de la app) ---
    // Modo (MATERIAL_YOU / CUSTOM), id del preset aplicado, color base (ARGB) y ranuras por elemento (JSON).
    // Por defecto: Material You, que es lo que la app usaba siempre. Se guardan en UNA sola edición para
    // que los listeners (Theme.kt) vean el conjunto completo.
    fun getPaletteConfig(): com.music.musicflame.ui.palette.PaletteConfig =
        com.music.musicflame.ui.palette.PaletteConfig(
            mode = com.music.musicflame.ui.palette.PaletteMode.fromName(prefs.getString("palette_mode", null)),
            presetId = prefs.getString("palette_preset_id", "") ?: "",
            seed = prefs.getInt("palette_seed", com.music.musicflame.ui.palette.PaletteConfig.DEFAULT_SEED),
            slots = com.music.musicflame.ui.palette.PaletteSlots.fromJson(prefs.getString("palette_slots", null))
        )

    /** Última paleta hecha a mano (estilo "Custom"), o null si nunca hubo una. */
    fun getCustomPalette(): com.music.musicflame.ui.palette.PaletteConfig? {
        val seed = if (prefs.contains("palette_custom_seed")) prefs.getInt("palette_custom_seed", 0) else null
        if (seed == null) return getPaletteConfig().takeIf { it.isHandMade() }
        return com.music.musicflame.ui.palette.PaletteConfig(
            mode = com.music.musicflame.ui.palette.PaletteMode.CUSTOM,
            seed = seed,
            slots = com.music.musicflame.ui.palette.PaletteSlots.fromJson(prefs.getString("palette_custom_slots", null))
        )
    }

    private fun saveCustomPalette(config: com.music.musicflame.ui.palette.PaletteConfig) {
        if (!config.isHandMade()) return
        prefs.edit()
            .putInt("palette_custom_seed", config.seed)
            .putString("palette_custom_slots", config.slots.toJson())
            .apply()
    }

    fun savePaletteConfig(config: com.music.musicflame.ui.palette.PaletteConfig) {
        // Primero la que había (usuarios que ya tenían su paleta antes de existir "Custom") y luego la nueva
        saveCustomPalette(getPaletteConfig())
        saveCustomPalette(config)
        prefs.edit()
            .putString("palette_mode", config.mode.name)
            .putString("palette_preset_id", config.presetId)
            .putInt("palette_seed", config.seed)
            .putString("palette_slots", config.slots.toJson())
            .apply()
    }

    // Opacidad del fondo gris del widget de home screen (0f = transparente, 1f = opaco)
    fun getWidgetBackgroundOpacity(): Float = prefs.getFloat("widget_bg_opacity", 0.8f)
    fun saveWidgetBackgroundOpacity(value: Float) = prefs.edit().putFloat("widget_bg_opacity", value).apply()

    // Widget de amigos: opacidad del fondo (1f = opaco, como era antes) y color del texto
    // ("Adaptativo" = color de texto de la paleta de la app, o "Personalizado" con el hex de abajo).
    fun getFriendsWidgetBackgroundOpacity(): Float = prefs.getFloat("friends_widget_bg_opacity", 1f)
    fun saveFriendsWidgetBackgroundOpacity(value: Float) = prefs.edit().putFloat("friends_widget_bg_opacity", value).apply()
    fun getFriendsWidgetTextColorMode(): String = prefs.getString("friends_widget_text_color_mode", "Adaptativo") ?: "Adaptativo"
    fun saveFriendsWidgetTextColorMode(mode: String) = prefs.edit().putString("friends_widget_text_color_mode", mode).apply()
    fun getFriendsWidgetTextCustomColorHex(): String = prefs.getString("friends_widget_text_custom_color_hex", "#FFFFFF") ?: "#FFFFFF"
    fun saveFriendsWidgetTextCustomColorHex(value: String) = prefs.edit().putString("friends_widget_text_custom_color_hex", value).apply()

    // --- FORMA DE LA CARÁTULA: SQUARE, CIRCLE, HEXAGON, VINYL, SQUIRCLE o CUSTOM (diseño propio) ---
    fun getAlbumArtShape(): com.music.musicflame.AlbumArtShapeType {
        val name = prefs.getString("album_art_shape", com.music.musicflame.AlbumArtShapeType.SQUARE.name)
            ?: com.music.musicflame.AlbumArtShapeType.SQUARE.name
        return try {
            com.music.musicflame.AlbumArtShapeType.valueOf(name)
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            com.music.musicflame.AlbumArtShapeType.SQUARE
        }
    }
    fun saveAlbumArtShape(shape: com.music.musicflame.AlbumArtShapeType) = prefs.edit().putString("album_art_shape", shape.name).apply()

    // Cuadro flotante de música sobre otras apps (opcional, apagado por defecto) y su posición en pantalla.
    fun isFloatingPlayerEnabled(): Boolean = prefs.getBoolean("floating_player_enabled", false)
    fun setFloatingPlayerEnabled(enabled: Boolean) = prefs.edit().putBoolean("floating_player_enabled", enabled).apply()
    fun getFloatingPlayerX(): Int = prefs.getInt("floating_player_x", -1)
    fun getFloatingPlayerY(): Int = prefs.getInt("floating_player_y", -1)
    fun saveFloatingPlayerPosition(x: Int, y: Int) = prefs.edit().putInt("floating_player_x", x).putInt("floating_player_y", y).apply()

    // --- DISEÑOS DE CARÁTULA PERSONALIZADOS (Ajustes > Apariencia > Forma de la carátula > "+ Crear diseño") ---
    // Se guardan como un JSON en el mismo archivo de prefs "settings", así que
    // ConfigExportRepository los exporta/importa junto con el resto de ajustes sin
    // código extra. getCoverDesigns() valida y recorta cada valor al leer, por si el
    // JSON vino de un archivo importado o editado a mano.
    fun getCoverDesigns(): List<com.music.musicflame.data.CoverDesign> =
        com.music.musicflame.data.CoverDesign.listFromJson(prefs.getString("cover_designs", null))

    fun saveCoverDesigns(designs: List<com.music.musicflame.data.CoverDesign>) =
        prefs.edit().putString("cover_designs", com.music.musicflame.data.CoverDesign.listToJson(designs)).apply()

    // Id del diseño en uso cuando la forma elegida es CUSTOM.
    fun getActiveCoverDesignId(): String? = prefs.getString("active_cover_design_id", null)

    fun saveActiveCoverDesignId(id: String?) =
        prefs.edit().apply { if (id == null) remove("active_cover_design_id") else putString("active_cover_design_id", id) }.apply()

    /** El diseño activo, o null si no hay (o si el id guardado ya no existe en la lista). */
    fun getActiveCoverDesign(): com.music.musicflame.data.CoverDesign? {
        val id = getActiveCoverDesignId() ?: return null
        return getCoverDesigns().firstOrNull { it.id == id }
    }

    fun getCarouselStyle(): String = prefs.getString("carousel_style", "Desactivar") ?: "Desactivar"
    fun saveCarouselStyle(style: String) = prefs.edit().putString("carousel_style", style).apply()

    // --- ICONO DE LA APP ---
    fun getSelectedAppIcon(): String = prefs.getString("selected_app_icon", "default") ?: "default"
    fun saveSelectedAppIcon(key: String) = prefs.edit().putString("selected_app_icon", key).apply()

    // --- COLOR DE TEXTO GLOBAL ---
    // Valores posibles: "Negro" o "Blanco". Controla LocalAppTextColor en toda la app.
    fun getAppTextColor(): String = prefs.getString("app_text_color", "Negro") ?: "Negro"
    fun saveAppTextColor(color: String) = prefs.edit().putString("app_text_color", color).apply()

    // Color de texto personalizado (hex "#RRGGBB"/"#AARRGGBB" o "r,g,b"/"r,g,b,a")
    fun getCustomTextColorHex(): String = prefs.getString("custom_text_color_hex", "#FFFFFF") ?: "#FFFFFF"
    fun saveCustomTextColorHex(value: String) = prefs.edit().putString("custom_text_color_hex", value).apply()

    // --- TIPO DE LETRA GLOBAL (catálogo, ideas de fuentes) ---
    // Guarda el AppFont.id (ver ui/theme/AppFonts.kt), aplicado a TODA la app
    // (no solo al título de la canción) vía MusicFlameTheme. Se guarda como
    // String plano (no el enum) para no acoplar este repo a la capa de UI,
    // mismo criterio que el resto de las claves de este archivo.
    fun getAppFont(): String = prefs.getString("app_font", "roboto") ?: "roboto"
    fun saveAppFont(id: String) = prefs.edit().putString("app_font", id).apply()

    // --- TAMAÑO DE LETRA GLOBAL ---
    // Valor de referencia en sp para bodyLarge (16f = tamaño original de M3,
    // sin cambios). appTypographyFor() en Type.kt escala los 15 estilos de
    // Material 3 proporcionalmente a partir de este número. Rango sugerido
    // en el diálogo: 12f a 22f.
    fun getAppFontSizeSp(): Float = prefs.getFloat("app_font_size_sp", 16f)
    fun saveAppFontSizeSp(value: Float) = prefs.edit().putFloat("app_font_size_sp", value).apply()

    // --- REPRODUCCIÓN Y CUENTA ---
    fun getPlayInBackground(): Boolean = prefs.getBoolean("play_in_background", true)
    fun savePlayInBackground(enabled: Boolean) = prefs.edit().putBoolean("play_in_background", enabled).apply()

    // Pausar automáticamente al desconectar Bluetooth/auriculares
    fun getPauseOnDisconnect(): Boolean = prefs.getBoolean("pause_on_disconnect", true)
    fun savePauseOnDisconnect(enabled: Boolean) = prefs.edit().putBoolean("pause_on_disconnect", enabled).apply()

    // Normalizar volumen entre canciones (gratis). Default apagado: la primera vez analiza el
    // audio de cada canción en segundo plano y gasta un poco de CPU/batería.
    fun getVolumeNormalizationEnabled(): Boolean = prefs.getBoolean("volume_normalization_enabled", false)
    fun saveVolumeNormalizationEnabled(enabled: Boolean) = prefs.edit().putBoolean("volume_normalization_enabled", enabled).apply()

    // Crossfade (fundido entre canciones). Default apagado. La duración va de 5 a 12 segundos.
    fun getCrossfadeEnabled(): Boolean = prefs.getBoolean("crossfade_enabled", false)
    fun saveCrossfadeEnabled(enabled: Boolean) = prefs.edit().putBoolean("crossfade_enabled", enabled).apply()
    fun getCrossfadeSeconds(): Int = prefs.getInt("crossfade_seconds", 5).coerceIn(5, 12)
    fun saveCrossfadeSeconds(seconds: Int) = prefs.edit().putInt("crossfade_seconds", seconds.coerceIn(5, 12)).apply()

    // AutoMix (dentro del crossfade): iguala tempo y beat al hacer el fundido. Default apagado.
    fun getAutomixEnabled(): Boolean = prefs.getBoolean("automix_enabled", false)
    fun saveAutomixEnabled(enabled: Boolean) = prefs.edit().putBoolean("automix_enabled", enabled).apply()

    /** AUTOMIX: segundos de audio que se analizan por canción (mitad inicio, mitad final). Ver AutomixAnalyzer. */
    fun getAutomixAnalysisSeconds(): Int =
        prefs.getInt("automix_analysis_seconds", 60).coerceIn(40, 240)
    fun saveAutomixAnalysisSeconds(seconds: Int) =
        prefs.edit().putInt("automix_analysis_seconds", seconds.coerceIn(40, 240)).apply()

    // --- ECUALIZADOR Y AUDIO PRO ---
    fun getEqPresetSelected(): String = prefs.getString("eq_preset_selected", "Flat") ?: "Flat"
    fun saveEqPresetSelected(preset: String) = prefs.edit().putString("eq_preset_selected", preset).apply()

    fun getEqBand(index: Int): Float = prefs.getFloat("eq_band_$index", 0.5f)
    fun saveEqBand(index: Int, value: Float) = prefs.edit().putFloat("eq_band_$index", value).apply()

    fun getBassBoost(): Float = prefs.getFloat("bass_boost", 20f)
    fun saveBassBoost(value: Float) = prefs.edit().putFloat("bass_boost", value).apply()

    fun getVirtualizer(): Float = prefs.getFloat("virtualizer", 10f)
    fun saveVirtualizer(value: Float) = prefs.edit().putFloat("virtualizer", value).apply()

    fun getEqVolume(): Float = prefs.getFloat("eq_volume", 80f)
    fun saveEqVolume(value: Float) = prefs.edit().putFloat("eq_volume", value).apply()

    // Nuevos Efectos Pro
    fun getLoudnessEnhancer(): Float = prefs.getFloat("loudness_enhancer", 0f)
    fun saveLoudnessEnhancer(value: Float) = prefs.edit().putFloat("loudness_enhancer", value).apply()

    fun getReverbPreset(): Int = prefs.getInt("reverb_preset", 0)
    fun saveReverbPreset(value: Int) = prefs.edit().putInt("reverb_preset", value).apply()

    // --- IMAGEN DE FONDO ---
    fun getBackgroundImageUri(): String? = prefs.getString("background_image_uri", null)
    fun saveBackgroundImageUri(uri: String) = prefs.edit().putString("background_image_uri", uri).apply()
    fun removeBackgroundImage() = prefs.edit().remove("background_image_uri").apply()

    fun saveBackgroundBrightness(value: Float) = prefs.edit().putFloat("bg_brightness", value).apply()
    fun getBackgroundBrightness(): Float = prefs.getFloat("bg_brightness", 0f)

    // Cantidad de carátulas por renglón en la pantalla de Álbumes.
    // 2 = carátulas grandes (default), 4 = carátulas chicas (más por renglón).
    fun saveAlbumGridColumns(columns: Int) = prefs.edit().putInt("album_grid_columns", columns).apply()
    fun getAlbumGridColumns(): Int = prefs.getInt("album_grid_columns", 2)

    // Cantidad de barras del ecualizador gráfico animado del reproductor a pantalla
    // completa. 32 = estándar (default), 6 = mínimo, 64 = máximo.
    fun saveEqualizerBarCount(count: Int) = prefs.edit().putInt("equalizer_bar_count", count).apply()
    fun getEqualizerBarCount(): Int = prefs.getInt("equalizer_bar_count", 32)

    fun getPlayerGifUri(): String? = prefs.getString("player_gif_uri", null)
    fun savePlayerGifUri(uri: String) = prefs.edit().putString("player_gif_uri", uri).apply()
    fun removePlayerGifUri() = prefs.edit().remove("player_gif_uri").apply()

    // --- FONDO PROPIO DEL REPRODUCTOR EXPANDIDO (independiente del fondo global) ---
    // Ajustes > Apariencia > "Fondo del reproductor". Solo lo usa FullScreenPlayer.
    // NO comparte claves con background_image_uri / player_gif_uri / bg_brightness.
    //   fullplayer_bg_mode: "none" (default) | "custom"
    //   fullplayer_bg_uri: Uri file:// de la COPIA interna (files/fullplayer_bg/)
    //   fullplayer_bg_is_gif: si el archivo copiado es un GIF
    //   fullplayer_bg_brightness: -1f..1f, 0f = sin cambio (misma convención que el global)
    fun getFullPlayerBgMode(): String = prefs.getString("fullplayer_bg_mode", "none") ?: "none"
    fun saveFullPlayerBgMode(mode: String) = prefs.edit().putString("fullplayer_bg_mode", mode).apply()

    fun getFullPlayerBgUri(): String? = prefs.getString("fullplayer_bg_uri", null)
    fun saveFullPlayerBgUri(uri: String?) {
        val editor = prefs.edit()
        if (uri == null) editor.remove("fullplayer_bg_uri") else editor.putString("fullplayer_bg_uri", uri)
        editor.apply()
    }

    fun isFullPlayerBgGif(): Boolean = prefs.getBoolean("fullplayer_bg_is_gif", false)
    fun saveFullPlayerBgIsGif(isGif: Boolean) = prefs.edit().putBoolean("fullplayer_bg_is_gif", isGif).apply()

    fun getFullPlayerBgBrightness(): Float = prefs.getFloat("fullplayer_bg_brightness", 0f)
    fun saveFullPlayerBgBrightness(value: Float) = prefs.edit().putFloat("fullplayer_bg_brightness", value).apply()

    /** Guarda las 4 claves juntas en una sola escritura (lo usa el botón "Guardar" del diálogo). */
    fun saveFullPlayerBgAll(mode: String, uri: String?, isGif: Boolean, brightness: Float) {
        val editor = prefs.edit()
        editor.putString("fullplayer_bg_mode", mode)
        if (uri == null) editor.remove("fullplayer_bg_uri") else editor.putString("fullplayer_bg_uri", uri)
        editor.putBoolean("fullplayer_bg_is_gif", isGif)
        editor.putFloat("fullplayer_bg_brightness", brightness)
        editor.apply()
    }

    /**
     * Lee el fondo propio ya validado. Devuelve null ("Sin fondo") si el modo no es
     * "custom", si no hay Uri o si el archivo interno ya no existe. Pensado para
     * llamarse UNA vez (dentro de un remember) al abrir el reproductor.
     */
    fun loadFullPlayerBg(): FullPlayerBgConfig? {
        if (getFullPlayerBgMode() != "custom") return null
        val uriString = getFullPlayerBgUri() ?: return null
        val file = fullPlayerBgFileFromUri(uriString) ?: return null
        val exists = try { file.isFile && file.length() > 0L } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); false }
        if (!exists) return null
        return FullPlayerBgConfig(
            uri = uriString,
            isGif = isFullPlayerBgGif(),
            brightness = getFullPlayerBgBrightness().coerceIn(-1f, 1f)
        )
    }

    private fun fullPlayerBgDir(): File = File(appContext.filesDir, "fullplayer_bg")

    /** Convierte un "file://..." a File, SOLO si vive dentro de files/fullplayer_bg/. */
    private fun fullPlayerBgFileFromUri(uriString: String): File? {
        return try {
            val path = Uri.parse(uriString).path ?: return null
            val file = File(path)
            val dirPath = fullPlayerBgDir().canonicalPath
            if (file.canonicalFile.parentFile?.canonicalPath == dirPath) file else null
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            null
        }
    }

    /**
     * Copia el archivo elegido por el usuario (content://) a almacenamiento interno
     * (files/fullplayer_bg/) para no depender del permiso de la Uri original.
     * Usa un nombre único en cada copia, así Coil nunca muestra una imagen vieja
     * cuando se reemplaza. Devuelve (Uri file:// de la copia, esGif) o null si falló.
     */
    fun importFullPlayerBgFile(source: Uri): Pair<String, Boolean>? {
        return try {
            val dir = fullPlayerBgDir()
            if (!dir.exists() && !dir.mkdirs()) return null
            val mime = appContext.contentResolver.getType(source)?.lowercase()
            val ext = when {
                mime == "image/gif" -> "gif"
                mime == "image/png" -> "png"
                mime == "image/webp" -> "webp"
                mime == "image/jpeg" || mime == "image/jpg" -> "jpg"
                else -> "img"
            }
            val dest = File(dir, "fullplayer_bg_${System.currentTimeMillis()}.$ext")
            val input = appContext.contentResolver.openInputStream(source) ?: return null
            input.use { ins ->
                FileOutputStream(dest).use { out -> ins.copyTo(out) }
            }
            if (!dest.isFile || dest.length() <= 0L) {
                dest.delete()
                return null
            }
            // Detección real de GIF por los primeros bytes ("GIF87a"/"GIF89a"), no solo por mime.
            val header = ByteArray(3)
            val read = dest.inputStream().use { it.read(header) }
            val gifByMagic = read == 3 && header[0] == 'G'.code.toByte() &&
                header[1] == 'I'.code.toByte() && header[2] == 'F'.code.toByte()
            Pair(Uri.fromFile(dest).toString(), gifByMagic || mime == "image/gif")
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            null
        }
    }

    /** Borra una copia interna del fondo del reproductor (ignora cualquier otra ruta). */
    fun deleteFullPlayerBgFile(uriString: String?) {
        if (uriString == null) return
        try {
            fullPlayerBgFileFromUri(uriString)?.delete()
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            // Si no se puede borrar, no pasa nada: queda un archivo huérfano, nunca un crash.
        }
    }

    // --- ESTILO DE ECUALIZADOR GRÁFICO (catálogo de personalizaciones estéticas) ---
    // Estilo elegido en Ajustes > Apariencia > "Estilo de ecualizador gráfico":
    // barras clásicas, doble espejado, ondas de agua, círculo pulsante,
    // partículas, barras finas o VU meter retro. Ver EqualizerStyle.kt.
    fun getEqualizerStyle(): com.music.musicflame.ui.components.EqualizerStyle {
        val name = prefs.getString("equalizer_style", com.music.musicflame.ui.components.EqualizerStyle.BARS.name)
        return com.music.musicflame.ui.components.EqualizerStyle.fromNameOrDefault(name)
    }
    fun saveEqualizerStyle(style: com.music.musicflame.ui.components.EqualizerStyle) =
        prefs.edit().putString("equalizer_style", style.name).apply()

    // --- COLOR PROPIO DEL ECUALIZADOR GRÁFICO (punto 1 del catálogo) ---
    // Modo "Adaptativo" (default, sin cambios de comportamiento): blanco o
    // negro según luminancia del fondo/imagen, tal cual funcionaba antes.
    // Modo "Personalizado": usa equalizer_custom_color_hex, mismo formato
    // (#RRGGBB o r,g,b,a) que ya soporta parseCustomTextColor. Ortogonal al
    // estilo (BARS, MIRRORED_BARS, etc.) — aplica sea cual sea el estilo
    // elegido arriba.
    fun getEqualizerColorMode(): String = prefs.getString("equalizer_color_mode", "Adaptativo") ?: "Adaptativo"
    fun saveEqualizerColorMode(mode: String) = prefs.edit().putString("equalizer_color_mode", mode).apply()

    fun getEqualizerCustomColorHex(): String = prefs.getString("equalizer_custom_color_hex", "#FFFFFF") ?: "#FFFFFF"
    fun saveEqualizerCustomColorHex(value: String) = prefs.edit().putString("equalizer_custom_color_hex", value).apply()

    // Color de las franjas de Momentos sobre la barra de progreso del reproductor:
    // "Adaptativo" (color terciario Material You, como hasta ahora), "Personalizado" o Arcoíris.
    fun getMomentsColorMode(): String = prefs.getString("moments_color_mode", "Adaptativo") ?: "Adaptativo"
    fun saveMomentsColorMode(mode: String) = prefs.edit().putString("moments_color_mode", mode).apply()

    fun getMomentsCustomColorHex(): String = prefs.getString("moments_custom_color_hex", "#FFC107") ?: "#FFC107"
    fun saveMomentsCustomColorHex(value: String) = prefs.edit().putString("moments_custom_color_hex", value).apply()

    // Color de acento de la pantalla "En compañía" (botones, código de sala, tarjeta, etc.):
    // "Adaptativo" (color primario del tema, como hasta ahora), "Personalizado" o Arcoíris.
    fun getTogetherColorMode(): String = prefs.getString("together_color_mode", "Adaptativo") ?: "Adaptativo"
    fun saveTogetherColorMode(mode: String) = prefs.edit().putString("together_color_mode", mode).apply()

    fun getTogetherCustomColorHex(): String = prefs.getString("together_custom_color_hex", "#2196F3") ?: "#2196F3"
    fun saveTogetherCustomColorHex(value: String) = prefs.edit().putString("together_custom_color_hex", value).apply()

    // Color de TEXTO de la pantalla "En compañía" (encabezado, botones y chat): "Adaptativo" = el mismo
    // color de texto que ya usa la app, "Personalizado" o Arcoíris. Aparte del color de acento de arriba.
    fun getTogetherTextColorMode(): String = prefs.getString("together_text_color_mode", "Adaptativo") ?: "Adaptativo"
    fun saveTogetherTextColorMode(mode: String) = prefs.edit().putString("together_text_color_mode", mode).apply()

    fun getTogetherTextCustomColorHex(): String = prefs.getString("together_text_custom_color_hex", "#FFFFFF") ?: "#FFFFFF"
    fun saveTogetherTextCustomColorHex(value: String) = prefs.edit().putString("together_text_custom_color_hex", value).apply()

    // --- COLOR ÚNICO DEL "NOW PLAYING" INDICATOR (punto 3 del catálogo) ---
    // Mismo patrón que el color del ecualizador (punto 1): "Adaptativo" (default,
    // blanco/negro según luminancia del fondo, tal cual funcionaba antes) o
    // "Personalizado" (now_playing_custom_color_hex, mismo formato #RRGGBB o
    // r,g,b,a). Aplica al indicador animado de "reproduciendo ahora" en listas
    // de canciones, cola y playlists (NowPlayingIndicator).
    fun getNowPlayingColorMode(): String = prefs.getString("now_playing_color_mode", "Adaptativo") ?: "Adaptativo"
    fun saveNowPlayingColorMode(mode: String) = prefs.edit().putString("now_playing_color_mode", mode).apply()

    fun getNowPlayingCustomColorHex(): String = prefs.getString("now_playing_custom_color_hex", "#FFFFFF") ?: "#FFFFFF"
    fun saveNowPlayingCustomColorHex(value: String) = prefs.edit().putString("now_playing_custom_color_hex", value).apply()

    companion object {
        // NOTA PARA SESIÓN POSTERIOR: este catálogo (estilos de ecualizador, y
        // en el futuro colores custom del ecualizador/letra/now-playing y el
        // widget de disco giratorio) todavía NO está atado a
        // LicenseRepository.isProUnlocked(). Por ahora queda libre para poder
        // probar todo; cuando se decida cómo se va a vender, esta constante es
        // el único lugar que hay que tocar para "cerrar la llave" de nuevo
        // (reemplazar `true` por `licenseRepository.isProUnlocked()` donde se
        // use, o convertirla en función).
        const val EQUALIZER_STYLES_UNLOCKED_FOR_TESTING = true
    }

    // --- PERSISTENCIA DEL MIX DIARIO ---
    fun getLastMixDate(): String {
        return prefs.getString("last_mix_date", "") ?: ""
    }

    fun saveLastMixDate(date: String) {
        prefs.edit().putString("last_mix_date", date).apply()
    }

    fun getMixSongs(): List<Long> {
        val json = prefs.getString("mix_songs", "[]") ?: "[]"
        return try {
            val array = org.json.JSONArray(json)
            val result = mutableListOf<Long>()
            for (i in 0 until array.length()) {
                result.add(array.getLong(i))
            }
            result
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            emptyList()
        }
    }

    fun saveMixSongs(songIds: List<Long>) {
        val array = org.json.JSONArray()
        songIds.forEach { array.put(it) }
        prefs.edit().putString("mix_songs", array.toString()).apply()
    }

    // --- LYRICS (letra sincronizada) ---
    // Velocidad de la animación entre líneas: 0.5 (lenta) a 2.0 (rápida). 1.0 = normal.
    fun getLyricsSpeed(): Float = prefs.getFloat("lyrics_speed", 1.0f)
    fun saveLyricsSpeed(value: Float) = prefs.edit().putFloat("lyrics_speed", value).apply()

    // Tipo de animación entre líneas: "Deslizar", "Desvanecer" o "Rebote".
    fun getLyricsAnimationType(): String = prefs.getString("lyrics_animation_type", "Deslizar") ?: "Deslizar"
    fun saveLyricsAnimationType(type: String) = prefs.edit().putString("lyrics_animation_type", type).apply()

    // Color del texto de la letra: "Adaptativo" (Material You), "Blanco", "Negro" o "Personalizado".
    fun getLyricsTextColorMode(): String = prefs.getString("lyrics_text_color_mode", "Adaptativo") ?: "Adaptativo"
    fun saveLyricsTextColorMode(mode: String) {
        prefs.edit().putString("lyrics_text_color_mode", mode).apply()
        // Elegir un modo en Apariencia reemplaza al color de letra puesto en el editor de la paleta
        val config = getPaletteConfig()
        val slot = com.music.musicflame.ui.palette.PaletteSlot.LYRICS_TEXT
        if (slot in config.slots.light || slot in config.slots.dark) {
            savePaletteConfig(config.copy(presetId = "", slots = config.slots.with(false, slot, null).with(true, slot, null)))
        }
    }

    /** Color de letra puesto en el editor de la paleta (solo en modo Personalizado), o null. */
    fun getLyricsPaletteColor(isDark: Boolean): Int? {
        val config = getPaletteConfig()
        if (config.mode != com.music.musicflame.ui.palette.PaletteMode.CUSTOM) return null
        return config.slots.forMode(isDark)[com.music.musicflame.ui.palette.PaletteSlot.LYRICS_TEXT]
    }

    fun getLyricsCustomColorHex(): String = prefs.getString("lyrics_custom_color_hex", "#FFFFFF") ?: "#FFFFFF"
    fun saveLyricsCustomColorHex(value: String) = prefs.edit().putString("lyrics_custom_color_hex", value).apply()

    // Letra en vivo dentro del widget de home screen: reemplaza la línea de
    // artista por la línea de letra sincronizada activa mientras suena la
    // canción. Activado por defecto; el usuario puede apagarlo si prefiere
    // ver siempre el nombre del artista en el widget.
    fun isLyricsInWidgetEnabled(): Boolean = prefs.getBoolean("lyrics_in_widget_enabled", true)
    fun saveLyricsInWidgetEnabled(enabled: Boolean) = prefs.edit().putBoolean("lyrics_in_widget_enabled", enabled).apply()

    // Widget cuadrado de letra completa (180x180dp): toggle SEPARADO del de
    // arriba. Uno controla si hay letra en el widget en general; este controla
    // si además se ofrece la variante cuadrada sin recorte. Por defecto
    // desactivado (opt-in), a diferencia del anterior.
    fun isFullLyricsSquareWidgetEnabled(): Boolean = prefs.getBoolean("full_lyrics_square_widget_enabled", false)
    fun saveFullLyricsSquareWidgetEnabled(enabled: Boolean) = prefs.edit().putBoolean("full_lyrics_square_widget_enabled", enabled).apply()

    // --- ONBOARDING DE PRIMER USO ---
    // Nombre o apodo opcional que el usuario escribe en el asistente de primer uso (vacío = no puso ninguno).
    fun getUserDisplayName(): String = prefs.getString("user_display_name", "") ?: ""
    fun saveUserDisplayName(name: String) = prefs.edit().putString("user_display_name", name.trim().take(24)).apply()
    fun isOnboardingCompleted(): Boolean = prefs.getBoolean("onboarding_completed", false)
    fun setOnboardingCompleted(completed: Boolean) = prefs.edit().putBoolean("onboarding_completed", completed).apply()

    // --- CARÁTULA PERSONALIZADA DE LAS PLAYLISTS INTELIGENTES ---
    // "Lo Más Sonado" y "Por Descubrir" no son playlists guardadas (se
    // recalculan solas, ver buildMostPlayedPlaylist/buildNeverPlayedPlaylist
    // en PlaylistRepository.kt), así que su carátula no puede vivir en el
    // JSON de playlists normales. Mismo patrón que favorites_cover_uri de
    // FavoritesRepository, una key plana en este mismo archivo de prefs.
    fun getMostPlayedCoverUri(): String? = prefs.getString("most_played_cover_uri", null)
    fun saveMostPlayedCoverUri(uri: String) {
        prefs.edit().putString("most_played_cover_uri", if (uri.isBlank()) null else uri).apply()
    }

    fun getNeverPlayedCoverUri(): String? = prefs.getString("never_played_cover_uri", null)
    fun saveNeverPlayedCoverUri(uri: String) {
        prefs.edit().putString("never_played_cover_uri", if (uri.isBlank()) null else uri).apply()
    }

    // --- FASE 1: ESTILO DE ACCESO A CONFIGURACIÓN ---
    // ACTUAL  → abre SettingsScreen como pantalla completa (comportamiento de siempre).
    // BARRA_LATERAL_VIDRIO → abre GlassSettingsSidebar en lugar de la pantalla.
    // En la Fase 3 esto se moverá a StyleConfig; por ahora vive aquí como ajuste temporal.
    fun getSettingsAccessStyle(): String =
        prefs.getString("settings_access_style", SettingsAccessStyle.ACTUAL.name)
            ?: SettingsAccessStyle.ACTUAL.name

    fun saveSettingsAccessStyle(style: SettingsAccessStyle) =
        prefs.edit().putString("settings_access_style", style.name).apply()
}

/** Estilos de acceso al menú de configuración. */
enum class SettingsAccessStyle {
    /** Pantalla completa de siempre. */
    ACTUAL,
    /** Panel flotante de vidrio anclado al borde derecho. */
    BARRA_LATERAL_VIDRIO;

    companion object {
        fun fromName(name: String?): SettingsAccessStyle =
            values().firstOrNull { it.name == name } ?: ACTUAL
    }
}