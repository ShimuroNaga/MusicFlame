package com.music.musicflame.data

/** Claves de los textos que Jarvis le muestra o le dice al usuario (acciones, avisos y preguntas). */
enum class Msg {
    // Reproducción y cola
    NOTHING_TO_PLAY, NO_PLAYER, YOUR_SELECTION, PLAYING_SONG, PLAYING_SELECTION, SONGS_COUNT,
    QUEUE_STARTED, QUEUE_NEXT, QUEUE_ADDED,
    // Favoritos y playlists
    FAV_TAIL, FAV_ADDED, FAV_REMOVED,
    PLAYLIST_CREATED, PLAYLIST_ADDED, PLAYLIST_REMOVED, PLAYLIST_RENAMED,
    // Transporte
    PAUSED, NOTHING_LOADED, PLAYING, NEXT_SONG, PREV_SONG, SLEEP_SET, SLEEP_CANCELLED,
    SHUFFLE_ON, SHUFFLE_OFF, REPEAT_ONE, REPEAT_ALL, REPEAT_OFF,
    // Ecualizador, título/carátula y volumen
    EQ_PRESET_SET, EQ_PRESET_SET_PRO, EQ_PRESET_ASK, EQ_BAND_UP, EQ_BAND_DOWN,
    TITLE_RESTORED, TITLE_RENAMED, COVER_RESTORED, COVER_NONE, COVER_COPIED, VOLUME_AT,
    ACTION_FAILED,
    // Problemas al resolver el pedido
    NOT_FOUND, NOT_EXACT, NO_SONGS_FOR_THAT, NO_PLAYLIST_NAMED, PLAYLIST_EMPTY, NO_SONGS_TO_BUILD,
    PLAYLIST_NOT_EDITABLE, PLAYLIST_NOT_RENAMEABLE, ASK_NEW_NAME, ASK_NEW_TITLE,
    EQ_PRESET_UNKNOWN, EQ_BAND_ASK, NOTHING_NOW_PLAYING,
    // Confirmación de cambios grandes
    CONFIRM_UNFAV, CONFIRM_REMOVE, CONFIRM_FAV, CONFIRM_WRAP,
    // Nombres por defecto de playlists creadas por Jarvis
    PLAYLIST_NAME_PICKS, PLAYLIST_NAME_RANDOM
}

/**
 * Textos de Jarvis por idioma. Cada texto vive UNA vez por idioma en [TABLES], con huecos {0}, {1}...
 * (así el orden de las palabras puede cambiar entre idiomas).
 *
 * Para añadir un idioma (p. ej. francés): crear su tabla `FR` y registrarla en [TABLES]. Las claves que
 * falten caen al español, así que se puede traducir de a poco. JarvisStringsTest avisa si en/pt se
 * quedan sin alguna clave o si cambian los huecos respecto al español.
 */
class JarvisStrings(lang: String) {
    private val table: Map<Msg, String> = TABLES[lang] ?: ES

    operator fun invoke(msg: Msg, vararg args: Any?): String {
        val template = table[msg] ?: ES.getValue(msg)
        // Una sola pasada: si un argumento contiene "{1}" (p. ej. el título de una canción) NO se vuelve a sustituir.
        return RE_SLOT.replace(template) { m -> args.getOrNull(m.groupValues[1].toInt())?.toString() ?: m.value }
    }

    companion object {
        internal val RE_SLOT = Regex("\\{(\\d)\\}")

        internal val ES: Map<Msg, String> = mapOf(
            Msg.NOTHING_TO_PLAY to "No hay nada que reproducir.",
            Msg.NO_PLAYER to "No pude acceder al reproductor.",
            Msg.YOUR_SELECTION to "tu selección",
            Msg.PLAYING_SONG to "Reproduciendo «{0}» de {1}",
            Msg.PLAYING_SELECTION to "Reproduciendo {0} ({1} canciones)",
            Msg.SONGS_COUNT to "{0} canciones",
            Msg.QUEUE_STARTED to "No sonaba nada, así que puse {0}",
            Msg.QUEUE_NEXT to "{0} sonará después",
            Msg.QUEUE_ADDED to "Agregué {0} a la cola",
            Msg.FAV_TAIL to " ({0} ya estaban así)",
            Msg.FAV_ADDED to "Marqué {0} canción(es) como favoritas{1}",
            Msg.FAV_REMOVED to "Quité {0} canción(es) de favoritos{1}",
            Msg.PLAYLIST_CREATED to "Creé «{0}» con {1} canciones",
            Msg.PLAYLIST_ADDED to "Agregué {0} canción(es) a «{1}»",
            Msg.PLAYLIST_REMOVED to "Quité {0} canción(es) de «{1}» (los archivos no se tocan)",
            Msg.PLAYLIST_RENAMED to "La renombré a «{0}»",
            Msg.PAUSED to "En pausa",
            Msg.NOTHING_LOADED to "Aún no hay nada cargado. Dime qué reproducir.",
            Msg.PLAYING to "Reproduciendo",
            Msg.NEXT_SONG to "Siguiente canción",
            Msg.PREV_SONG to "Canción anterior",
            Msg.SLEEP_SET to "Me apago en {0} min",
            Msg.SLEEP_CANCELLED to "Temporizador cancelado",
            Msg.SHUFFLE_ON to "Mezclar activado",
            Msg.SHUFFLE_OFF to "Mezclar desactivado",
            Msg.REPEAT_ONE to "Repitiendo esta canción",
            Msg.REPEAT_ALL to "Repitiendo la lista",
            Msg.REPEAT_OFF to "Repetir desactivado",
            Msg.EQ_PRESET_SET to "Ecualizador en {0}",
            Msg.EQ_PRESET_SET_PRO to "Ecualizador PRO en {0}",
            Msg.EQ_PRESET_ASK to "¿Qué preset quieres? Tengo: {0}.",
            Msg.EQ_BAND_UP to "Subí la banda {0}",
            Msg.EQ_BAND_DOWN to "Bajé la banda {0}",
            Msg.TITLE_RESTORED to "Restauré el título original de «{0}»",
            Msg.TITLE_RENAMED to "Renombré «{0}» a «{1}»",
            Msg.COVER_RESTORED to "Restauré la carátula original de «{0}»",
            Msg.COVER_NONE to "«{0}» no tiene carátula para copiar.",
            Msg.COVER_COPIED to "Le puse a «{0}» la carátula de «{1}»",
            Msg.VOLUME_AT to "Volumen al {0}%",
            Msg.ACTION_FAILED to "Algo falló con esa acción ({0}).",
            Msg.NOT_FOUND to "No encontré «{0}» en tu biblioteca.",
            Msg.NOT_EXACT to "No encontré exactamente «{0}». ¿Será alguna de estas?",
            Msg.NO_SONGS_FOR_THAT to "No encontré canciones para eso en tu biblioteca.",
            Msg.NO_PLAYLIST_NAMED to "No veo una playlist llamada «{0}».",
            Msg.PLAYLIST_EMPTY to "«{0}» aún no tiene canciones para reproducir.",
            Msg.NO_SONGS_TO_BUILD to "No encontré canciones para armar «{0}».",
            Msg.PLAYLIST_NOT_EDITABLE to "«{0}» no se puede editar a mano.",
            Msg.PLAYLIST_NOT_RENAMEABLE to "«{0}» no se puede renombrar.",
            Msg.ASK_NEW_NAME to "¿Cómo quieres que se llame?",
            Msg.ASK_NEW_TITLE to "¿Cómo quieres que se llame?",
            Msg.EQ_PRESET_UNKNOWN to "No tengo un preset de ecualizador llamado «{0}».",
            Msg.EQ_BAND_ASK to "¿Qué banda: graves, medios graves, medios, medios agudos o agudos?",
            Msg.NOTHING_NOW_PLAYING to "Ahora mismo no suena nada.",
            Msg.CONFIRM_UNFAV to "quitar {0} canciones de favoritos",
            Msg.CONFIRM_REMOVE to "quitar {0} canciones de «{1}»",
            Msg.CONFIRM_FAV to "marcar {0} canciones como favoritas",
            Msg.CONFIRM_WRAP to "Esto cambia varias cosas a la vez: {0}. ¿Lo hago?",
            Msg.PLAYLIST_NAME_PICKS to "Mi selección",
            Msg.PLAYLIST_NAME_RANDOM to "Mezcla aleatoria"
        )

        internal val EN: Map<Msg, String> = mapOf(
            Msg.NOTHING_TO_PLAY to "Nothing to play.",
            Msg.NO_PLAYER to "I couldn't reach the player.",
            Msg.YOUR_SELECTION to "your selection",
            Msg.PLAYING_SONG to "Playing «{0}» by {1}",
            Msg.PLAYING_SELECTION to "Playing {0} ({1} songs)",
            Msg.SONGS_COUNT to "{0} songs",
            Msg.QUEUE_STARTED to "Nothing was playing, so I started {0}",
            Msg.QUEUE_NEXT to "{0} will play next",
            Msg.QUEUE_ADDED to "Added {0} to the queue",
            Msg.FAV_TAIL to " ({0} already were)",
            Msg.FAV_ADDED to "Marked {0} song(s) as favorites{1}",
            Msg.FAV_REMOVED to "Removed {0} song(s) from favorites{1}",
            Msg.PLAYLIST_CREATED to "Created «{0}» with {1} songs",
            Msg.PLAYLIST_ADDED to "Added {0} song(s) to «{1}»",
            Msg.PLAYLIST_REMOVED to "Removed {0} song(s) from «{1}» (the files stay untouched)",
            Msg.PLAYLIST_RENAMED to "Renamed it to «{0}»",
            Msg.PAUSED to "Paused",
            Msg.NOTHING_LOADED to "Nothing is loaded yet. Tell me what to play.",
            Msg.PLAYING to "Playing",
            Msg.NEXT_SONG to "Next song",
            Msg.PREV_SONG to "Previous song",
            Msg.SLEEP_SET to "I'll stop the music in {0} min",
            Msg.SLEEP_CANCELLED to "Sleep timer cancelled",
            Msg.SHUFFLE_ON to "Shuffle on",
            Msg.SHUFFLE_OFF to "Shuffle off",
            Msg.REPEAT_ONE to "Repeating this song",
            Msg.REPEAT_ALL to "Repeating the list",
            Msg.REPEAT_OFF to "Repeat off",
            Msg.EQ_PRESET_SET to "Equalizer set to {0}",
            Msg.EQ_PRESET_SET_PRO to "PRO equalizer set to {0}",
            Msg.EQ_PRESET_ASK to "Which preset do you want? I have: {0}.",
            Msg.EQ_BAND_UP to "Raised the {0} band",
            Msg.EQ_BAND_DOWN to "Lowered the {0} band",
            Msg.TITLE_RESTORED to "Restored the original title of «{0}»",
            Msg.TITLE_RENAMED to "Renamed «{0}» to «{1}»",
            Msg.COVER_RESTORED to "Restored the original cover of «{0}»",
            Msg.COVER_NONE to "«{0}» has no cover to copy.",
            Msg.COVER_COPIED to "Gave «{0}» the cover of «{1}»",
            Msg.VOLUME_AT to "Volume at {0}%",
            Msg.ACTION_FAILED to "Something failed with that action ({0}).",
            Msg.NOT_FOUND to "I couldn't find «{0}» in your library.",
            Msg.NOT_EXACT to "I couldn't find exactly «{0}». Maybe one of these?",
            Msg.NO_SONGS_FOR_THAT to "I found no songs for that in your library.",
            Msg.NO_PLAYLIST_NAMED to "I don't see a playlist called «{0}».",
            Msg.PLAYLIST_EMPTY to "«{0}» has no playable songs yet.",
            Msg.NO_SONGS_TO_BUILD to "I found no songs to build «{0}».",
            Msg.PLAYLIST_NOT_EDITABLE to "«{0}» can't be edited by hand.",
            Msg.PLAYLIST_NOT_RENAMEABLE to "«{0}» can't be renamed.",
            Msg.ASK_NEW_NAME to "What should the new name be?",
            Msg.ASK_NEW_TITLE to "What should the new title be?",
            Msg.EQ_PRESET_UNKNOWN to "I don't have an equalizer preset called «{0}».",
            Msg.EQ_BAND_ASK to "Which band: bass, low mids, mids, high mids or treble?",
            Msg.NOTHING_NOW_PLAYING to "Nothing is playing right now.",
            Msg.CONFIRM_UNFAV to "remove {0} songs from favorites",
            Msg.CONFIRM_REMOVE to "remove {0} songs from «{1}»",
            Msg.CONFIRM_FAV to "mark {0} songs as favorites",
            Msg.CONFIRM_WRAP to "That changes a lot at once: {0}. Shall I go ahead?",
            Msg.PLAYLIST_NAME_PICKS to "My picks",
            Msg.PLAYLIST_NAME_RANDOM to "Random mix"
        )

        internal val PT: Map<Msg, String> = mapOf(
            Msg.NOTHING_TO_PLAY to "Não há nada para tocar.",
            Msg.NO_PLAYER to "Não consegui acessar o player.",
            Msg.YOUR_SELECTION to "sua seleção",
            Msg.PLAYING_SONG to "Tocando «{0}» de {1}",
            Msg.PLAYING_SELECTION to "Tocando {0} ({1} músicas)",
            Msg.SONGS_COUNT to "{0} músicas",
            Msg.QUEUE_STARTED to "Não estava tocando nada, então coloquei {0}",
            Msg.QUEUE_NEXT to "{0} toca em seguida",
            Msg.QUEUE_ADDED to "Adicionei {0} à fila",
            Msg.FAV_TAIL to " ({0} já estavam assim)",
            Msg.FAV_ADDED to "Marquei {0} música(s) como favorita(s){1}",
            Msg.FAV_REMOVED to "Removi {0} música(s) dos favoritos{1}",
            Msg.PLAYLIST_CREATED to "Criei «{0}» com {1} músicas",
            Msg.PLAYLIST_ADDED to "Adicionei {0} música(s) a «{1}»",
            Msg.PLAYLIST_REMOVED to "Removi {0} música(s) de «{1}» (os arquivos não são mexidos)",
            Msg.PLAYLIST_RENAMED to "Renomeei para «{0}»",
            Msg.PAUSED to "Em pausa",
            Msg.NOTHING_LOADED to "Ainda não há nada carregado. Diga o que tocar.",
            Msg.PLAYING to "Tocando",
            Msg.NEXT_SONG to "Próxima música",
            Msg.PREV_SONG to "Música anterior",
            Msg.SLEEP_SET to "Vou desligar em {0} min",
            Msg.SLEEP_CANCELLED to "Timer cancelado",
            Msg.SHUFFLE_ON to "Aleatório ativado",
            Msg.SHUFFLE_OFF to "Aleatório desativado",
            Msg.REPEAT_ONE to "Repetindo esta música",
            Msg.REPEAT_ALL to "Repetindo a lista",
            Msg.REPEAT_OFF to "Repetição desativada",
            Msg.EQ_PRESET_SET to "Equalizador em {0}",
            Msg.EQ_PRESET_SET_PRO to "Equalizador PRO em {0}",
            Msg.EQ_PRESET_ASK to "Qual preset você quer? Tenho: {0}.",
            Msg.EQ_BAND_UP to "Aumentei a banda {0}",
            Msg.EQ_BAND_DOWN to "Diminuí a banda {0}",
            Msg.TITLE_RESTORED to "Restaurei o título original de «{0}»",
            Msg.TITLE_RENAMED to "Renomeei «{0}» para «{1}»",
            Msg.COVER_RESTORED to "Restaurei a capa original de «{0}»",
            Msg.COVER_NONE to "«{0}» não tem capa para copiar.",
            Msg.COVER_COPIED to "Coloquei em «{0}» a capa de «{1}»",
            Msg.VOLUME_AT to "Volume em {0}%",
            Msg.ACTION_FAILED to "Algo deu errado com essa ação ({0}).",
            Msg.NOT_FOUND to "Não encontrei «{0}» na sua biblioteca.",
            Msg.NOT_EXACT to "Não encontrei exatamente «{0}». Será que é alguma destas?",
            Msg.NO_SONGS_FOR_THAT to "Não encontrei músicas para isso na sua biblioteca.",
            Msg.NO_PLAYLIST_NAMED to "Não vejo uma playlist chamada «{0}».",
            Msg.PLAYLIST_EMPTY to "«{0}» ainda não tem músicas para tocar.",
            Msg.NO_SONGS_TO_BUILD to "Não encontrei músicas para montar «{0}».",
            Msg.PLAYLIST_NOT_EDITABLE to "«{0}» não pode ser editada manualmente.",
            Msg.PLAYLIST_NOT_RENAMEABLE to "«{0}» não pode ser renomeada.",
            Msg.ASK_NEW_NAME to "Como você quer que se chame?",
            Msg.ASK_NEW_TITLE to "Como você quer que se chame?",
            Msg.EQ_PRESET_UNKNOWN to "Não tenho um preset de equalizador chamado «{0}».",
            Msg.EQ_BAND_ASK to "Qual banda: graves, médios graves, médios, médios agudos ou agudos?",
            Msg.NOTHING_NOW_PLAYING to "Agora não está tocando nada.",
            Msg.CONFIRM_UNFAV to "remover {0} músicas dos favoritos",
            Msg.CONFIRM_REMOVE to "remover {0} músicas de «{1}»",
            Msg.CONFIRM_FAV to "marcar {0} músicas como favoritas",
            Msg.CONFIRM_WRAP to "Isso muda várias coisas de uma vez: {0}. Posso fazer?",
            Msg.PLAYLIST_NAME_PICKS to "Minha seleção",
            Msg.PLAYLIST_NAME_RANDOM to "Mix aleatório"
        )

        /** Idiomas disponibles. "es" es la base y el respaldo de cualquier clave o idioma que falte. */
        internal val TABLES: Map<String, Map<Msg, String>> = mapOf("es" to ES, "en" to EN, "pt" to PT)
    }
}
