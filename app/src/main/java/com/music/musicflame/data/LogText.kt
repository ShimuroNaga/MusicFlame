package com.music.musicflame.data

/**
 * Textos de Ajustes > Logs guardados como CÓDIGO + datos, no como frases ya escritas: así el registro
 * se muestra en el idioma que tenga la app en ese momento. Sin dependencias de Android.
 *
 * Formato: \u0001 id (\u0002 argumento)* \u0003. Los argumentos pueden contener otros códigos.
 * Si el texto llega cortado, se muestra lo que haya.
 */
object LogText {
    private const val START = '\u0001'
    private const val SEP = '\u0002'
    private const val END = '\u0003'
    private val PLACEHOLDER = Regex("%%|%(\\d)\\\$s")

    fun of(id: String, vararg args: Any?): String = buildString {
        append(START).append(id)
        for (a in args) append(SEP).append(a.toString())
        append(END)
    }

    /** [resolve] devuelve la plantilla de un id; si no lo conoce, se muestra el id y sus datos. */
    fun render(text: String, resolve: (String) -> String?): String {
        if (text.indexOf(START) < 0) return text
        var pos = 0
        fun read(nested: Boolean): String {
            val out = StringBuilder()
            while (pos < text.length) {
                val c = text[pos]
                if (nested && (c == SEP || c == END)) break
                pos++
                if (c == START) {
                    val from = pos
                    while (pos < text.length && text[pos] != SEP && text[pos] != END && text[pos] != START) pos++
                    val id = text.substring(from, pos)
                    val args = ArrayList<String>()
                    while (pos < text.length && text[pos] == SEP) { pos++; args += read(true) }
                    if (pos < text.length && text[pos] == END) pos++
                    val template = resolve(id)
                    out.append(
                        if (template == null) (listOf(id) + args).joinToString(" ")
                        else PLACEHOLDER.replace(template) { m ->
                            if (m.value == "%%") "%" else args.getOrElse(m.groupValues[1].toInt() - 1) { "" }
                        }
                    )
                } else if (c != SEP && c != END) out.append(c)
            }
            return out.toString()
        }
        return read(false)
    }
}
